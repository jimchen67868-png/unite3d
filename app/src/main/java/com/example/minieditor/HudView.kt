package com.example.minieditor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import org.luaj.vm2.LuaTable
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/**
 * The numbers on the screen, like PUBG: the life bar at the bottom (with a blue boost part), the bag with the number of things in it,
 * and "Remaining" and "Eliminations" at the top left. The values come from the script of the player (game.hud). It never takes touches.
 */
class HudView(ctx: Context) : View(ctx) {
    var hp = 100f
    var boost = 0f
    var remaining = 0
    var kills = 0
    var bag = 0
    /** the weapon in your hands: its name, the bullets in the magazine and the bullets in the bag (gun is empty when you have nothing in your hands) */
    var gun = ""
    var mag = 0
    var reserve = 0
    /** the way you look (degrees, as the scripts have it) and whether the compass strip is shown */
    var yaw = 0f
    var compass = false
    /** the scene (for the picture of the island) and what the mini map shows: where you are, the blue zone now and the next safe zone, friends */
    var scene: Scene? = null
    var minimap = false
    private var px = 0f
    private var pz = 0f
    private var zx = 0f
    private var zz = 0f
    private var zr = 0f
    private var nx = 0f
    private var nz = 0f
    private var nextR = 0f
    private var mates = ""
    private var mapBmp: Bitmap? = null
    private var mapLand: SceneObject? = null
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    /** pixels at the bottom that something else covers (the bar of the editor) */
    var bottomPad = 0

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
    private val rect = RectF()
    private val path = Path()

    init {
        isClickable = false
        isFocusable = false
    }

    /** Takes the numbers of the script (the table game.hud); draws again only when something changed. */
    fun sync(t: LuaTable) {
        val nhp = t.get("hp").optdouble(100.0).toFloat()
        val nb = t.get("boost").optdouble(0.0).toFloat()
        val nr = t.get("remaining").optint(0)
        val nk = t.get("kills").optint(0)
        val ng = t.get("bag").optint(0)
        val ny = t.get("yaw").optdouble(0.0).toFloat()
        val ngun = t.get("gun").optjstring("")
        val nmag = t.get("mag").optint(0)
        val nres = t.get("reserve").optint(0)
        if (ngun != gun || nmag != mag || nres != reserve) {
            gun = ngun; mag = nmag; reserve = nres
            postInvalidateOnAnimation()
        }
        compass = t.get("compass").optboolean(false)
        minimap = t.get("minimap").optboolean(false)
        var moved = false
        if (minimap) {
            val npx = t.get("px").optdouble(0.0).toFloat()
            val npz = t.get("pz").optdouble(0.0).toFloat()
            val nzr = t.get("zr").optdouble(0.0).toFloat()
            val nmates = t.get("mates").optjstring("")
            if (abs(npx - px) > 0.5f || abs(npz - pz) > 0.5f || abs(nzr - zr) > 0.3f || nmates != mates) moved = true
            px = npx; pz = npz; zr = nzr; mates = nmates
            zx = t.get("zx").optdouble(0.0).toFloat(); zz = t.get("zz").optdouble(0.0).toFloat()
            nx = t.get("nx").optdouble(0.0).toFloat(); nz = t.get("nz").optdouble(0.0).toFloat(); nextR = t.get("nr").optdouble(0.0).toFloat()
        }
        if (moved || nhp != hp || nb != boost || nr != remaining || nk != kills || ng != bag || ((compass || minimap) && abs(ny - yaw) > 0.4f)) {
            hp = nhp; boost = nb; remaining = nr; kills = nk; bag = ng; yaw = ny
            postInvalidateOnAnimation()
        } else if (hp < 25f && hp > 0f) {
            postInvalidateOnAnimation()      // the bar blinks when the life is low
        }
    }

    /** the island seen from above, made once: blue water (darker where deep), green low land, brown and grey hills */
    private fun buildMap(land: SceneObject, sea: SceneObject?): Bitmap {
        val m = 96
        val bmp = Bitmap.createBitmap(m, m, Bitmap.Config.ARGB_8888)
        val px = IntArray(m * m)
        val seaY = sea?.y ?: (land.y + land.sy * 0.3f)
        val top = land.y + land.sy
        fun mix(a: Int, b: Int, t: Float): Int {
            val k = t.coerceIn(0f, 1f)
            return Color.rgb(
                (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(),
                (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(),
                (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt()
            )
        }
        for (j in 0 until m) {
            for (i in 0 until m) {
                val x = land.x + ((i + 0.5f) / m - 0.5f) * land.sx
                val z = land.z + ((j + 0.5f) / m - 0.5f) * land.sz
                val hgt = TerrainGen.heightAt(land, x, z) ?: land.y
                px[j * m + i] = if (hgt <= seaY) {
                    mix(0xFF7FB8E8.toInt(), 0xFF2F66A8.toInt(), (seaY - hgt) / (seaY - land.y + 0.01f))
                } else {
                    val t = (hgt - seaY) / (top - seaY + 0.01f)
                    if (t < 0.5f) mix(0xFF5E9E4D.toInt(), 0xFFA39A66.toInt(), t * 2f) else mix(0xFFA39A66.toInt(), 0xFFE6E6E6.toInt(), (t - 0.5f) * 2f)
                }
            }
        }
        bmp.setPixels(px, 0, m, 0, 0, m, m)
        return bmp
    }

    /** the mini map in the top right corner: north is up; you are the white arrow; the blue part is outside the storm, the white circle the next safe zone */
    private fun drawMap(c: Canvas, w: Float, u: Float) {
        val sc = scene ?: return
        var l0 = mapLand
        if (l0 == null || mapBmp == null) {
            l0 = sc.objects.firstOrNull { it.shape == Shape.TERRAIN } ?: return
            mapLand = l0
            mapBmp = buildMap(l0, sc.objects.firstOrNull { it.shape == Shape.WATER })
        }
        val land: SceneObject = l0 ?: return
        val bmp = mapBmp ?: return
        val size = 150f * u
        val left = w - 10f * u - size
        val top = 146f * u
        rect.set(left, top, left + size, top + size)
        c.save()
        path.reset()
        path.addRoundRect(rect, 6f * u, 6f * u, Path.Direction.CW)
        c.clipPath(path)
        c.drawBitmap(bmp, null, rect, bmpPaint)
        fun mx(x: Float) = left + ((x - land.x) / land.sx + 0.5f) * size
        fun mz(z: Float) = top + ((z - land.z) / land.sz + 0.5f) * size
        val scalePx = size / land.sx
        // outside the blue zone: a blue veil
        if (zr > 1f && zr < land.sx * 2f) {
            val p2 = Path()
            p2.fillType = Path.FillType.EVEN_ODD
            p2.addRect(rect, Path.Direction.CW)
            p2.addCircle(mx(zx), mz(zz), zr * scalePx, Path.Direction.CW)
            fill.color = 0x663355FF
            c.drawPath(p2, fill)
            line.color = 0xFF3D6BFF.toInt()
            line.strokeWidth = 1.6f * u
            c.drawCircle(mx(zx), mz(zz), zr * scalePx, line)
        }
        if (nextR > 1f && nextR < land.sx * 2f && (abs(nx - zx) > 1f || abs(nz - zz) > 1f || abs(nextR - zr) > 1f)) {
            line.color = 0xFFFFFFFF.toInt()
            line.strokeWidth = 1.4f * u
            c.drawCircle(mx(nx), mz(nz), nextR * scalePx, line)
        }
        // friends (in the TEAMS game mode and for your own team)
        if (mates.isNotEmpty()) {
            fill.color = 0xFF4DA3FF.toInt()
            for (e in mates.split(";")) {
                val p = e.split(",")
                if (p.size >= 2) {
                    val ex = p[0].toFloatOrNull() ?: continue
                    val ez = p[1].toFloatOrNull() ?: continue
                    c.drawCircle(mx(ex), mz(ez), 3.2f * u, fill)
                }
            }
        }
        // you: a white arrow that points the way you look
        val ax = mx(px)
        val az = mz(pz)
        val bearing = Math.toRadians(((360f - yaw) % 360f + 360f) % 360f.toDouble())
        val sx = sin(bearing).toFloat()
        val cz = kotlin.math.cos(bearing).toFloat()
        path.reset()
        path.moveTo(ax + sx * 7f * u, az - cz * 7f * u)
        path.lineTo(ax - sx * 4f * u - cz * 4.5f * u, az + cz * 4f * u - sx * 4.5f * u)
        path.lineTo(ax - sx * 4f * u + cz * 4.5f * u, az + cz * 4f * u + sx * 4.5f * u)
        path.close()
        fill.color = 0xFF000000.toInt()
        c.drawPath(path, fill)
        fill.color = 0xFFFFFFFF.toInt()
        val ax2 = ax
        path.reset()
        path.moveTo(ax2 + sx * 5.5f * u, az - cz * 5.5f * u)
        path.lineTo(ax2 - sx * 3.3f * u - cz * 3.6f * u, az + cz * 3.3f * u - sx * 3.6f * u)
        path.lineTo(ax2 - sx * 3.3f * u + cz * 3.6f * u, az + cz * 3.3f * u + sx * 3.6f * u)
        path.close()
        c.drawPath(path, fill)
        c.restore()
        line.color = 0xFFFFFFFF.toInt()
        line.strokeWidth = 1.5f * u
        c.drawRoundRect(rect, 6f * u, 6f * u, line)
    }

    private val names = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")

    /** the strip at the top: the letters (N NE E SE S SW W NW) and the degrees move past a mark in the middle, like in PUBG */
    private fun drawCompass(c: Canvas, w: Float, u: Float) {
        // the way you look as a compass bearing: north is straight ahead at the start (towards -z), east is to the right
        val bearing = ((360f - yaw) % 360f + 360f) % 360f
        val stripW = w * 0.58f
        val cx = w / 2f
        val y0 = 52f * u
        val hh = 30f * u
        val ppd = stripW / 120f
        fill.color = 0x66000000
        rect.set(cx - stripW / 2f, y0, cx + stripW / 2f, y0 + hh)
        c.drawRoundRect(rect, 6f * u, 6f * u, fill)
        c.save()
        c.clipRect(rect)
        var d = (floor(((bearing - 62f) / 5f).toDouble()) * 5).toInt()
        while (d <= bearing + 62f) {
            val x = cx + (d - bearing) * ppd
            val dd = ((d % 360) + 360) % 360
            val far = abs(x - cx) / (stripW / 2f)
            val a = (255 * (1f - far * far)).toInt().coerceIn(40, 255)
            line.color = (a shl 24) or 0xFFFFFF
            val major = dd % 45 == 0
            val medium = dd % 15 == 0
            line.strokeWidth = (if (major) 2.5f else 1.5f) * u
            val tick = (if (major) 9f else if (medium) 6f else 3.5f) * u
            c.drawLine(x, y0 + hh - 3f * u, x, y0 + hh - 3f * u - tick, line)
            if (major || medium) {
                text.textSize = (if (major) 15f else 11f) * u
                text.textAlign = Paint.Align.CENTER
                text.color = (a shl 24) or (if (major) 0xFFFFFF else 0xCCCCCC)
                c.drawText(if (major) names[dd / 45] else dd.toString(), x, y0 + 13f * u, text)
            }
            d += 5
        }
        c.restore()
        // the mark in the middle, and the number of the way you look
        fill.color = 0xFFFFFFFF.toInt()
        path.reset()
        path.moveTo(cx - 6f * u, y0 - 7f * u)
        path.lineTo(cx + 6f * u, y0 - 7f * u)
        path.lineTo(cx, y0 + 1f * u)
        path.close()
        c.drawPath(path, fill)
        fill.color = 0x99000000.toInt()
        rect.set(cx - 22f * u, y0 + hh + 3f * u, cx + 22f * u, y0 + hh + 21f * u)
        c.drawRoundRect(rect, 5f * u, 5f * u, fill)
        text.textSize = 13f * u
        text.color = 0xFFFFFFFF.toInt()
        text.textAlign = Paint.Align.CENTER
        c.drawText(bearing.toInt().toString(), cx, y0 + hh + 17f * u, text)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val u = minOf(w, h) / 800f

        // ---- top left: how many are left, how many you got
        fun tag(label: String, value: String, x: Float, y: Float, wd: Float) {
            fill.color = 0x99000000.toInt()
            rect.set(x, y, x + wd, y + 30f * u)
            c.drawRoundRect(rect, 4f * u, 4f * u, fill)
            text.textSize = 15f * u
            text.color = 0xFFDDDDDD.toInt()
            text.textAlign = Paint.Align.LEFT
            c.drawText(label, x + 8f * u, y + 21f * u, text)
            text.color = 0xFFFFFFFF.toInt()
            text.textAlign = Paint.Align.RIGHT
            c.drawText(value, x + wd - 8f * u, y + 21f * u, text)
        }
        tag("Remaining", remaining.toString(), 10f * u, 12f * u, 150f * u)
        tag("Eliminations", kills.toString(), 168f * u, 12f * u, 170f * u)

        if (compass) drawCompass(c, w, u)
        if (minimap) drawMap(c, w, u)

        // ---- bottom middle: the bag, and the life bar
        val barW = 300f * u
        val barH = 14f * u
        val left = (w - barW) / 2f + 30f * u
        val bottom = h - bottomPad - 16f * u
        val top = bottom - barH
        // bar background
        fill.color = 0x99000000.toInt()
        rect.set(left - 3f * u, top - 3f * u, left + barW + 3f * u, bottom + 3f * u)
        c.drawRoundRect(rect, 8f * u, 8f * u, fill)
        // life
        val k = (hp / 100f).coerceIn(0f, 1f)
        val low = k < 0.25f
        var col = if (k >= 0.5f) 0xFFFFFFFF.toInt() else if (k >= 0.25f) 0xFFFFA726.toInt() else 0xFFFF3B30.toInt()
        if (low && hp > 0f) {
            val a = (170 + 85 * sin(SystemClock.uptimeMillis() / 140.0)).toInt().coerceIn(0, 255)
            col = (a shl 24) or (col and 0xFFFFFF)
        }
        fill.color = col
        if (k > 0f) {
            rect.set(left, top, left + barW * k, bottom)
            c.drawRoundRect(rect, 6f * u, 6f * u, fill)
        }
        // boost (painkiller): a thin blue part on top of the bar
        val bk = (boost / 100f).coerceIn(0f, 1f)
        if (bk > 0f) {
            fill.color = 0xFF4FC3F7.toInt()
            rect.set(left, top - 1f * u, left + barW * bk, top + 4f * u)
            c.drawRoundRect(rect, 3f * u, 3f * u, fill)
        }
        // a small plus at the left end of the bar
        line.color = 0xFFFFFFFF.toInt()
        line.strokeWidth = 3f * u
        val px = left - 16f * u
        val py = (top + bottom) / 2f
        c.drawLine(px - 6f * u, py, px + 6f * u, py, line)
        c.drawLine(px, py - 6f * u, px, py + 6f * u, line)

        // the weapon and its bullets, above the bar: "M416" and "30 | 90"
        if (gun.isNotEmpty()) {
            text.textAlign = Paint.Align.CENTER
            text.setShadowLayer(3f * u, 0f, 0f, 0xFF000000.toInt())
            text.textSize = 14f * u
            text.color = 0xFFDDDDDD.toInt()
            c.drawText(gun, left + barW / 2f, top - 36f * u, text)
            text.textSize = 24f * u
            text.color = if (mag <= 0) 0xFFFF5A4D.toInt() else 0xFFFFFFFF.toInt()
            val mt = mag.toString()
            val rt = " | " + reserve
            val mw = text.measureText(mt)
            text.textSize = 16f * u
            val rw = text.measureText(rt)
            val x0 = left + barW / 2f - (mw + rw) / 2f
            text.textAlign = Paint.Align.LEFT
            text.textSize = 24f * u
            c.drawText(mt, x0, top - 10f * u, text)
            text.textSize = 16f * u
            text.color = 0xFFBBBBBB.toInt()
            c.drawText(rt, x0 + mw, top - 10f * u, text)
            text.clearShadowLayer()
        }

        // the bag (a small backpack) with the number of things in it
        val bx = left - 78f * u
        val by = py - 20f * u
        fill.color = 0xCC3A3F44.toInt()
        rect.set(bx, by + 8f * u, bx + 30f * u, by + 40f * u)
        c.drawRoundRect(rect, 8f * u, 8f * u, fill)
        rect.set(bx + 6f * u, by, bx + 24f * u, by + 14f * u)      // the handle and the top
        c.drawRoundRect(rect, 7f * u, 7f * u, fill)
        fill.color = 0xFF8A949E.toInt()
        rect.set(bx + 5f * u, by + 24f * u, bx + 25f * u, by + 36f * u)      // the pocket
        c.drawRoundRect(rect, 4f * u, 4f * u, fill)
        line.color = 0xFFFFFFFF.toInt()
        line.strokeWidth = 2f * u
        path.reset()
        path.moveTo(bx + 4f * u, by + 20f * u)
        path.quadTo(bx + 15f * u, by + 26f * u, bx + 26f * u, by + 20f * u)      // the flap
        c.drawPath(path, line)
        text.textSize = 17f * u
        text.color = 0xFFFFFFFF.toInt()
        text.textAlign = Paint.Align.LEFT
        // a dark edge under the number so that it reads on any ground
        text.setShadowLayer(3f * u, 0f, 0f, 0xFF000000.toInt())
        c.drawText(bag.toString(), bx + 36f * u, by + 29f * u, text)
        text.clearShadowLayer()
    }
}
