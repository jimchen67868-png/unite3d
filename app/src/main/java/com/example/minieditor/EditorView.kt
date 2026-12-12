package com.example.minieditor

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import kotlin.math.abs
import kotlin.math.sqrt

enum class Mode { MOVE, ROTATE, SCALE }

@SuppressLint("ClickableViewAccessibility")
class EditorView(ctx: Context, val scene: Scene) : GLSurfaceView(ctx) {
    val renderer = SceneRenderer(scene)
    var mode = Mode.MOVE
    var axis = 0   // 0 = free, 1 = X, 2 = Y, 3 = Z
        set(v) { field = v; renderer.axisMode = v }
    var locked = false   // locked: the selected object is held; one-finger drag anywhere moves/rotates/scales it and taps never select another object. Unlocked: drag looks around, tap selects.
    var multiMode = false   // on: taps add / remove objects from the Multi selection (to group them); dragging only looks around
    var selectEnabled = true   // off: taps never select anything, so you can just move around
    var onChange: (() -> Unit)? = null
    var onTouchStart: (() -> Unit)? = null
    var onTouchEnd: (() -> Unit)? = null
    var sculpt = 0   // 0 off, 1 raise, 2 lower, 3 smooth, 4 flatten
    var brushRadius = 3f
    var brushStrength = 0.5f
    private var sculpting = false
    var playing: Boolean = false
        set(v) { field = v; renderer.playing = v }
    var touching = false
    var touchX = 0f
    var touchY = 0f

    private var lastX = 0f; private var lastY = 0f
    private var downX = 0f; private var downY = 0f
    private var moved = false
    private var dragging = false
    private var multi = false
    private var panValid = false
    private var panX = 0f
    private var panY = 0f
    private var offX = 0f; private var offZ = 0f
    private var axT0 = 0f
    private val axStart = FloatArray(3)
    private var pending: SceneObject? = null      // object under the finger, not selected until we know it is not a pinch
    private var pendingList: List<SceneObject> = emptyList()
    private var lastTapX = -999f
    private var lastTapY = -999f
    private var lastTapTime = 0L
    private var dragTarget: SceneObject? = null
    private var dragStartTime = 0L
    private val startVals = FloatArray(9)

    private val scaleDetector = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            if (!renderer.fpMode) {
                if (renderer.playing && renderer.tpFollow != null) renderer.tpDist = (renderer.tpDist / d.scaleFactor).coerceIn(1.8f, 9f)
                else renderer.dist = (renderer.dist / d.scaleFactor).coerceIn(2f, 1500f)
            }
            requestRender()
            return true
        }
    })

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(MsaaConfigChooser())
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun refresh() { Rig.apply(scene); requestRender(); onChange?.invoke() }

    /** Ray vs the bone's line from joint to tip (a thin capsule). */
    private fun boneHit(o: SceneObject, r: FloatArray): Float? {
        val m = FloatArray(16)
        Rig.worldMatrix(o, m)
        val tip = FloatArray(4)
        Matrix.multiplyMV(tip, 0, m, 0, floatArrayOf(0f, maxOf(o.sy, 0.2f), 0f, 1f), 0)
        val vx = tip[0] - o.x
        val vy = tip[1] - o.y
        val vz = tip[2] - o.z
        val wx = r[0] - o.x
        val wy = r[1] - o.y
        val wz = r[2] - o.z
        val b = r[3] * vx + r[4] * vy + r[5] * vz
        val c = vx * vx + vy * vy + vz * vz
        val dd = r[3] * wx + r[4] * wy + r[5] * wz
        val e = vx * wx + vy * wy + vz * wz
        val den = c - b * b
        var t = if (abs(den) < 1e-6f) 0f else (e - b * dd) / den
        t = t.coerceIn(0f, 1f)
        val s = maxOf(0f, t * b - dd)
        val qx = r[0] + r[3] * s - (o.x + t * vx)
        val qy = r[1] + r[4] * s - (o.y + t * vy)
        val qz = r[2] + r[5] * s - (o.z + t * vz)
        val dist = sqrt(qx * qx + qy * qy + qz * qz)
        return if (dist < maxOf(0.25f, o.sy * 0.12f, renderer.dist * 0.03f)) s else null
    }

    /** Ray vs an axis-aligned box (centre cx,cy,cz and half sizes), with a little extra reach. */
    private fun aabbHit(r: FloatArray, cx: Float, cy: Float, cz: Float, hx: Float, hy: Float, hz: Float, tol: Float): Float? {
        val c = floatArrayOf(cx, cy, cz)
        val h = floatArrayOf(hx + tol, hy + tol, hz + tol)
        var tmin = -Float.MAX_VALUE
        var tmax = Float.MAX_VALUE
        for (i in 0..2) {
            val d = r[3 + i]
            val p = r[i] - c[i]
            if (abs(d) < 1e-9f) {
                if (p < -h[i] || p > h[i]) return null
            } else {
                var t1 = (-h[i] - p) / d
                var t2 = (h[i] - p) / d
                if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
                tmin = maxOf(tmin, t1)
                tmax = minOf(tmax, t2)
                if (tmin > tmax) return null
            }
        }
        if (tmax < 0f) return null
        return if (tmin > 0f) tmin else 0f
    }

    private fun raySphere(r: FloatArray, cx: Float, cy: Float, cz: Float, rad: Float): Float? {
        val ox = r[0] - cx
        val oy = r[1] - cy
        val oz = r[2] - cz
        val b = ox * r[3] + oy * r[4] + oz * r[5]
        val c = ox * ox + oy * oy + oz * oz - rad * rad
        val disc = b * b - c
        if (disc < 0f) return null
        val sq = sqrt(disc)
        var t = -b - sq
        if (t < 0f) t = -b + sq
        return if (t > 0f) t else null
    }

    /** Ray vs the object's real (rotated, scaled) box or ellipsoid, with a little extra reach so small objects are easy to hit. */
    private fun hitT(o: SceneObject, r: FloatArray): Float? {
        val tol = renderer.dist * 0.02f
        if (o.shape == Shape.TERRAIN) return TerrainGen.rayHit(o, r)
        if (o.shape == Shape.BONE) return boneHit(o, r)
        if (o.shape.isEmitter) {
            return aabbHit(r, o.x, o.y + o.sy / 2f, o.z, 0.5f * o.sx + 0.2f, o.sy / 2f, 0.5f * o.sx + 0.2f, tol)
        }
        if (o.shape == Shape.TREE) {
            return aabbHit(r, o.x, o.y + o.sy / 2f, o.z, 0.38f * o.sx, o.sy / 2f, 0.38f * o.sz, tol)
        }
        if (o.shape == Shape.WATER || o.shape == Shape.GRASS) {
            if (abs(r[4]) < 1e-6f) return null
            val t = (o.y - r[1]) / r[4]
            if (t <= 0f) return null
            val px = r[0] + r[3] * t
            val pz = r[2] + r[5] * t
            return if (abs(px - o.x) <= o.sx / 2f && abs(pz - o.z) <= o.sz / 2f) t else null
        }
        if (o.shape.isLight || o.shape == Shape.CAMERA) return raySphere(r, o.x, o.y, o.z, maxOf(0.4f, renderer.dist * 0.04f))
        val m = FloatArray(16)
        Matrix.setIdentityM(m, 0)
        Matrix.translateM(m, 0, o.x, o.y, o.z)
        Matrix.rotateM(m, 0, o.ry, 0f, 1f, 0f)
        Matrix.rotateM(m, 0, o.rx, 1f, 0f, 0f)
        Matrix.rotateM(m, 0, o.rz, 0f, 0f, 1f)
        Matrix.scaleM(m, 0, o.sx, o.sy, o.sz)
        val inv = FloatArray(16)
        if (!Matrix.invertM(inv, 0, m, 0)) return null
        val lo = FloatArray(4)
        val ld = FloatArray(4)
        Matrix.multiplyMV(lo, 0, inv, 0, floatArrayOf(r[0], r[1], r[2], 1f), 0)
        Matrix.multiplyMV(ld, 0, inv, 0, floatArrayOf(r[3], r[4], r[5], 0f), 0)
        if (o.shape == Shape.SPHERE) {
            val rad = 0.5f + tol / maxOf((o.sx + o.sy + o.sz) / 3f, 0.01f)
            val a = ld[0] * ld[0] + ld[1] * ld[1] + ld[2] * ld[2]
            val b = lo[0] * ld[0] + lo[1] * ld[1] + lo[2] * ld[2]
            val c = lo[0] * lo[0] + lo[1] * lo[1] + lo[2] * lo[2] - rad * rad
            val disc = b * b - a * c
            if (disc < 0f || a < 1e-12f) return null
            val sq = sqrt(disc)
            var t = (-b - sq) / a
            if (t < 0f) t = (-b + sq) / a
            return if (t > 0f) t else null
        }
        val half = floatArrayOf(
            0.5f + tol / maxOf(o.sx, 0.01f),
            0.5f + tol / maxOf(o.sy, 0.01f),
            0.5f + tol / maxOf(o.sz, 0.01f)
        )
        var tmin = -Float.MAX_VALUE
        var tmax = Float.MAX_VALUE
        for (i in 0..2) {
            val d = ld[i]
            val p = lo[i]
            if (abs(d) < 1e-9f) {
                if (p < -half[i] || p > half[i]) return null
            } else {
                var t1 = (-half[i] - p) / d
                var t2 = (half[i] - p) / d
                if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
                tmin = maxOf(tmin, t1)
                tmax = minOf(tmax, t2)
                if (tmin > tmax) return null
            }
        }
        if (tmax < 0f) return null
        return if (tmin > 0f) tmin else 0f
    }

    /** Raises, lowers, smooths or flattens the selected terrain under the finger. */
    private fun applyBrush(x: Float, y: Float) {
        val o = scene.selected ?: return
        if (o.shape != Shape.TERRAIN) return
        val r = renderer.ray(x, y)
        val t = TerrainGen.rayHit(o, r) ?: return
        TerrainGen.brush(o, r[0] + r[3] * t, r[2] + r[5] * t, sculpt, brushRadius, brushStrength)
        refresh()
    }

    /** Everything under the finger, nearest first. */
    private fun pickAll(x: Float, y: Float): List<SceneObject> {
        val r = renderer.ray(x, y)
        val hits = ArrayList<Pair<Float, SceneObject>>()
        for (o in scene.objects) {
            if (o.shape.isScreen || o.shape == Shape.SETTINGS) continue
            val t = hitT(o, r) ?: continue
            // water is picked last, so things under or on it stay selectable
            hits.add(Pair(if (o.shape == Shape.WATER || o.shape == Shape.GRASS) t + 1000f else t, o))
        }
        hits.sortBy { it.first }
        return hits.map { it.second }
    }

    /** Intersect the touch ray with the horizontal plane y = planeY; returns (x, z). */
    private fun groundPoint(x: Float, y: Float, planeY: Float): FloatArray? {
        val r = renderer.ray(x, y)
        if (abs(r[4]) < 1e-5f) return null
        val t = (planeY - r[1]) / r[4]
        if (t < 0f) return null
        return floatArrayOf(r[0] + t * r[3], r[2] + t * r[5])
    }

    private fun saveVals(o: SceneObject) {
        startVals[0] = o.x; startVals[1] = o.y; startVals[2] = o.z
        startVals[3] = o.rx; startVals[4] = o.ry; startVals[5] = o.rz
        startVals[6] = o.sx; startVals[7] = o.sy; startVals[8] = o.sz
    }

    private fun restoreVals(o: SceneObject) {
        o.x = startVals[0]; o.y = startVals[1]; o.z = startVals[2]
        o.rx = startVals[3]; o.ry = startVals[4]; o.rz = startVals[5]
        o.sx = startVals[6]; o.sy = startVals[7]; o.sz = startVals[8]
    }

    /** A second finger arrived: this is a pinch, not an object touch. Undo any tiny accidental drag. */
    private fun cancelGesture(eventTime: Long) {
        val t = dragTarget
        if (dragging && t != null && eventTime - dragStartTime < 400) {
            restoreVals(t)
            refresh()
        }
        dragging = false
        dragTarget = null
        pending = null
        sculpting = false
        Rig.editing = null
    }

    /** Set by the activity: true if this window point is on the stick or a button (that finger is not a look finger). */
    var isControlAt: ((Float, Float) -> Boolean)? = null
    var onNote: ((String) -> Unit)? = null
    private var lookId = -1
    private var cancelAt = -10000L
    private val ignoredIds = HashSet<Int>()
    private val loc2 = IntArray(2)

    /** Play mode: every finger is tracked by id, so a finger on the stick never disturbs looking around. */
    private fun playTouch(e: MotionEvent): Boolean {
        val act = e.actionMasked
        getLocationInWindow(loc2)
        if (act == MotionEvent.ACTION_DOWN) {
            lookId = -1; ignoredIds.clear(); multi = false; touching = false
        }
        if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_POINTER_DOWN) {
            val i = e.actionIndex
            val id = e.getPointerId(i)
            val onControl = isControlAt?.invoke(e.getX(i) + loc2[0], e.getY(i) + loc2[1]) == true
            if (onControl) ignoredIds.add(id)
            else if (lookId == -1) {
                if (e.eventTime - cancelAt < 400) onNote?.invoke("Look: touch came back")
                lookId = id
                lastX = e.getX(i); lastY = e.getY(i)
                touchX = lastX; touchY = lastY
                touching = true
                onTouchStart?.invoke()
            }
        }
        // no pinch zoom in first person; in 3rd person only when no finger is on a control
        val usePinch = ignoredIds.isEmpty() && !renderer.fpMode
        if (usePinch) scaleDetector.onTouchEvent(e)
        val pinching = usePinch && scaleDetector.isInProgress
        when (act) {
            MotionEvent.ACTION_MOVE -> {
                if (lookId != -1 && !pinching) {
                    val i = e.findPointerIndex(lookId)
                    if (i >= 0) {
                        val x = e.getX(i)
                        val y = e.getY(i)
                        val dx = x - lastX
                        val dy = y - lastY
                        lastX = x; lastY = y
                        touchX = x; touchY = y
                        if (abs(dx) > 0f || abs(dy) > 0f) {
                            var sens = 0.4f * (renderer.fov / 50f).coerceIn(0.12f, 1f)
                            // the sensitivity of the settings screen (only while playing): one for the normal view, one for a scope / zoom
                            if (playing) sens *= if (renderer.fov < 45f) GameSettings.scopeSens else GameSettings.lookSens
                            renderer.yaw -= dx * sens
                            val fp = renderer.fpMode
                            renderer.pitch = (renderer.pitch + dy * sens).coerceIn(if (fp) -80f else -60f, if (fp) 80f else 70f)
                            requestRender()
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = e.getPointerId(e.actionIndex)
                ignoredIds.remove(id)
                val wasLook = id == lookId || act == MotionEvent.ACTION_UP
                if (id == lookId) { lookId = -1; touching = false }
                if (act == MotionEvent.ACTION_UP) { lookId = -1; ignoredIds.clear(); touching = false }
                if (wasLook) onTouchEnd?.invoke()
            }
            MotionEvent.ACTION_CANCEL -> {
                if (lookId != -1) onNote?.invoke("Look: touch cancelled by the phone")
                cancelAt = e.eventTime
                lookId = -1; ignoredIds.clear(); touching = false
                onTouchEnd?.invoke()
            }
        }
        return true
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (playing) return playTouch(e)
        scaleDetector.onTouchEvent(e)
        if (e.pointerCount > 1 || scaleDetector.isInProgress) {
            if (!multi) cancelGesture(e.eventTime)
            multi = true
            touching = false
            if (e.pointerCount == 2 && !renderer.fpMode && !playing && e.actionMasked != MotionEvent.ACTION_POINTER_UP) {
                val mx = (e.getX(0) + e.getX(1)) / 2f
                val my = (e.getY(0) + e.getY(1)) / 2f
                if (panValid && e.actionMasked == MotionEvent.ACTION_MOVE) {
                    val k = renderer.dist * 0.0015f
                    val yawR = Math.toRadians(renderer.yaw.toDouble())
                    val s = Math.sin(yawR).toFloat()
                    val c = Math.cos(yawR).toFloat()
                    val ddx = mx - panX
                    val ddy = my - panY
                    // right = (cos, 0, -sin), forward = (-sin, 0, -cos)
                    renderer.target[0] += -c * ddx * k + -s * ddy * k
                    renderer.target[2] += s * ddx * k + -c * ddy * k
                    requestRender()
                }
                panX = mx; panY = my; panValid = true
            } else {
                panValid = false
            }
            return true
        }
        panValid = false
        touchX = e.x; touchY = e.y
        touching = e.actionMasked != MotionEvent.ACTION_UP && e.actionMasked != MotionEvent.ACTION_CANCEL
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                multi = false; moved = false; dragging = false; dragTarget = null
                onTouchStart?.invoke()
                lastX = e.x; lastY = e.y; downX = e.x; downY = e.y
                val selNow = scene.selected
                sculpting = !playing && sculpt > 0 && selNow != null && selNow.shape == Shape.TERRAIN
                if (sculpting) {
                    moved = true
                    pendingList = emptyList()
                    pending = null
                    applyBrush(e.x, e.y)
                    return true
                }
                // Only remember what is under the finger. Selecting or moving waits until
                // the finger moves or lifts, so a pinch that starts on an object does nothing to it.
                val held = if (locked && !playing && !multiMode) scene.selected else null
                pendingList = if (playing || held != null) emptyList() else pickAll(e.x, e.y)
                val hit = held   // only a locked object can be dragged; unlocked drags just look around
                pending = hit
                if (hit != null) {
                    groundPoint(e.x, e.y, hit.y)?.let { offX = it[0] - hit.x; offZ = it[1] - hit.z }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (multi) return true
                if (sculpting) { applyBrush(e.x, e.y); lastX = e.x; lastY = e.y; return true }
                val dx = e.x - lastX
                val dy = e.y - lastY
                lastX = e.x; lastY = e.y
                if (!moved && (abs(e.x - downX) > 12f || abs(e.y - downY) > 12f)) {
                    moved = true
                    val p = pending
                    if (p != null) {
                        scene.selected = p
                        dragTarget = p
                        Rig.editing = p
                        dragging = true
                        dragStartTime = e.eventTime
                        saveVals(p)
                        axStart[0] = p.x; axStart[1] = p.y; axStart[2] = p.z
                        axT0 = axisParam(downX, downY, axis) ?: 0f
                        refresh()
                    }
                }
                val t = dragTarget
                if (dragging && t != null) {
                    if (moved) transform(t, e.x, e.y, dx, dy)
                } else if (moved) {
                    renderer.yaw -= dx * 0.4f
                    val fp = renderer.fpMode
                    renderer.pitch = (renderer.pitch + dy * 0.4f).coerceIn(if (fp) -80f else 5f, if (fp) 80f else 85f)
                    requestRender()
                }
            }
            MotionEvent.ACTION_UP -> {
                if (!moved && !multi && !playing && selectEnabled && !(locked && scene.selected != null)) {
                    // tap: select the front-most object under the finger, or deselect on empty space.
                    // Tapping the same spot again steps to the next object underneath (floor, walls, hidden blocks...).
                    val list = pendingList
                    var choice: SceneObject? = list.firstOrNull()
                    val sel = scene.selected
                    if (list.size > 1 && sel != null &&
                        abs(e.x - lastTapX) < 48f && abs(e.y - lastTapY) < 48f && e.eventTime - lastTapTime < 1500
                    ) {
                        val idx = list.indexOf(sel)
                        if (idx >= 0) choice = list[(idx + 1) % list.size]
                    }
                    lastTapX = e.x
                    lastTapY = e.y
                    lastTapTime = e.eventTime
                    if (multiMode) {
                        val c = choice
                        if (c != null && !scene.multi.remove(c)) scene.multi.add(c)
                        if (c != null) scene.selected = c
                    } else {
                        // grouped objects: the first tap picks the whole group; tapping a member of the picked group again picks that member
                        var pick = choice
                        val cur = scene.selected
                        if (pick != null) {
                            val root = scene.groupRoot(pick)
                            if (root !== pick && !(cur != null && (cur === root || scene.groupRoot(cur) === root))) pick = root
                        }
                        scene.selected = pick
                    }
                    refresh()
                }
                dragTarget?.let { Rig.rebind(scene, it) }
                Rig.editing = null
                dragging = false; dragTarget = null; pending = null; sculpting = false
                onTouchEnd?.invoke()
            }
            MotionEvent.ACTION_CANCEL -> {
                Rig.editing = null
                dragging = false; dragTarget = null; pending = null; sculpting = false
                onTouchEnd?.invoke()
            }
        }
        return true
    }

    /** Snaps a centre coordinate so the object's edges land on the grid. snap = 0 means off. */
    private fun snapV(v: Float, half: Float, snap: Float): Float =
        if (snap <= 0f) v else Math.round((v - half) / snap) * snap + half

    /** Distance along the chosen world axis (through axStart) of the point closest to the touch ray. */
    private fun axisParam(sx: Float, sy: Float, ax: Int): Float? {
        if (ax < 1 || ax > 3) return null
        val r = renderer.ray(sx, sy)
        val ux = if (ax == 1) 1f else 0f
        val uy = if (ax == 2) 1f else 0f
        val uz = if (ax == 3) 1f else 0f
        val wx = axStart[0] - r[0]
        val wy = axStart[1] - r[1]
        val wz = axStart[2] - r[2]
        val b = ux * r[3] + uy * r[4] + uz * r[5]
        val dd = ux * wx + uy * wy + uz * wz
        val e = r[3] * wx + r[4] * wy + r[5] * wz
        val den = 1f - b * b
        if (abs(den) < 1e-3f) return null
        return (b * e - dd) / den
    }

    private fun transform(o: SceneObject, x: Float, y: Float, dx: Float, dy: Float) {
        when (mode) {
            Mode.MOVE -> {
                val snap = scene.objects.firstOrNull { it.shape == Shape.SETTINGS }?.rx ?: 0f
                val lit = o.shape.isLight
                if (axis in 1..3) {
                    // move along exactly one world axis, following the finger
                    val t = axisParam(x, y, axis) ?: return
                    val delta = t - axT0
                    when (axis) {
                        1 -> o.x = snapV(axStart[0] + delta, if (lit) 0f else 0.5f * o.sx, snap)
                        2 -> o.y = snapV(axStart[1] + delta, if (lit) 0f else 0.5f * o.sy, snap)
                        else -> o.z = snapV(axStart[2] + delta, if (lit) 0f else 0.5f * o.sz, snap)
                    }
                } else {
                    groundPoint(x, y, o.y)?.let {
                        o.x = snapV(it[0] - offX, if (lit) 0f else 0.5f * o.sx, snap)
                        o.z = snapV(it[1] - offZ, if (lit) 0f else 0.5f * o.sz, snap)
                    }
                }
            }
            Mode.ROTATE -> when (axis) {
                1 -> o.rx += dy * 0.5f
                2 -> o.ry += dx * 0.5f
                3 -> o.rz += dx * 0.5f
                else -> { o.ry += dx * 0.5f; o.rx += dy * 0.5f }
            }
            Mode.SCALE -> {
                val f = 1f - dy * 0.005f
                if (o.shape.isLight) { o.sx = (o.sx * f).coerceIn(0.05f, 5f); refresh(); return }
                if (o.shape == Shape.CAMERA) { o.sx = (o.sx * f).coerceIn(20f, 120f); refresh(); return }
                if (o.shape == Shape.BONE) { o.sy = (o.sy * f).coerceIn(0.1f, 20f); refresh(); return }
                when (axis) {
                    1 -> o.sx = (o.sx * f).coerceIn(0.05f, 2000f)
                    2 -> o.sy = (o.sy * f).coerceIn(0.05f, 2000f)
                    3 -> o.sz = (o.sz * f).coerceIn(0.05f, 2000f)
                    else -> {
                        o.sx = (o.sx * f).coerceIn(0.05f, 2000f)
                        o.sy = (o.sy * f).coerceIn(0.05f, 2000f)
                        o.sz = (o.sz * f).coerceIn(0.05f, 2000f)
                    }
                }
            }
        }
        refresh()
    }
}
