package com.example.minieditor

import org.luaj.vm2.Globals
import org.luaj.vm2.LoadState
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import org.luaj.vm2.Varargs
import org.luaj.vm2.compiler.LuaC
import org.luaj.vm2.lib.BaseLib
import org.luaj.vm2.lib.DebugLib
import org.luaj.vm2.lib.OneArgFunction
import org.luaj.vm2.lib.PackageLib
import org.luaj.vm2.lib.StringLib
import org.luaj.vm2.lib.TableLib
import org.luaj.vm2.lib.VarArgFunction
import org.luaj.vm2.lib.ZeroArgFunction
import org.luaj.vm2.lib.jse.JseMathLib
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Runs each object's Lua script. Scripts may define start() and update(dt).
 * Sandboxed: no io, os, require or Java access.
 */
class ScriptEngine(private val scene: Scene, private val log: (String) -> Unit) {
    private class Inst(val obj: SceneObject, val globals: Globals, val sethook: LuaValue?) {
        var failed = false
        var onCollide: LuaValue? = null
        var ns = 0L   // time spent in this script (for the speed readout)
    }

    private val tables = LinkedHashMap<SceneObject, LuaTable>()
    private val instances = ArrayList<Inst>()
    private val input = LuaTable()
    private val instByObj = HashMap<SceneObject, Inst>()
    private val pendingSpawn = ArrayList<SceneObject>()
    private val tableOwner = java.util.IdentityHashMap<LuaTable, SceneObject>()   // Lua table -> its object (destroy() finds it fast)
    private var waterObjs: List<SceneObject> = emptyList()   // the water surfaces, looked up once in a while instead of scanning every object
    private var waterStamp = -1000
    private var terrainObjs: List<SceneObject> = emptyList()
    private var terrainStamp = -1000
    private var frameNo = 0
    // the speed readout: where the time of one update goes (ms per frame), and which scripts are the slowest
    @Volatile var profile = ""
    private var profFrames = 0
    private var tLua = 0L
    private var tPre = 0L
    private var quietInit = false
    private var tLockWait = 0L
    private var tPull = 0L
    private var tRig = 0L
    private var tCollide = 0L
    private var tKeep = 0L
    private val snapBuf = ArrayList<Map.Entry<SceneObject, LuaTable>>()
    /** A copy of the object list that stays valid when scripts add or remove objects while we go through it (one list, reused). */
    private fun snapshot(): ArrayList<Map.Entry<SceneObject, LuaTable>> {
        snapBuf.clear()
        snapBuf.addAll(tables.entries)
        return snapBuf
    }
    private var pullNo = 0
    private var fired = false
    private val nameIndex = HashMap<String, SceneObject>()   // find() looks names up here first

    private val scriptSpawns = HashSet<SceneObject>()      // objects made by cloneRig(..., true): their script starts when they appear

    private fun flushSpawns() {
        if (pendingSpawn.isEmpty()) return
        val added = ArrayList(pendingSpawn)
        scene.objects.addAll(pendingSpawn)
        pendingSpawn.clear()
        for (o in added) {
            if (scriptSpawns.remove(o)) {
                val t = tables[o] ?: continue
                val inst = startInstance(o, t) ?: continue
                callFn(inst, "start", null)
            }
        }
    }
    private val prev = HashMap<SceneObject, FloatArray>()
    private val grounded = HashSet<SceneObject>()
    private val world = LuaTable()
    private val camera = LuaTable()
    private val buttonsT = LuaTable()
    private val pressedT = LuaTable()
    private val camPushed = FloatArray(2)
    private var fpPushed = false
    private val worldPushed = FloatArray(7)
    private var time = 0f
    private var spawnCount = 0
    private val maxObjects = 4500

    var touching = false
    var touchX = 0f
    var touchY = 0f
    var ax = 0f
    var ay = 0f
    var az = 0f
    var camYaw = 45f
    var joyX = 0f
    var joyY = 0f
    var joyActive = false
    var jump = false
    var jumpPressed = false
    var joyTap = false
    var joyRun = false
    var buttonsHeld: Map<String, Boolean> = emptyMap()
    var buttonsPressed: Map<String, Boolean> = emptyMap()
    var camPitch = 30f
    var fpOn = false
    var camTargetName = "Player"
    var camLift = 0f
    var joyFast = false
    /** Set by scripts with camera.dist = number (3rd person camera distance); the app takes it and clears it. */
    @Volatile var distOut: Float? = null
    private var distPushed = Float.NaN
    /** Set by scripts with camera.fov = degrees (zoom); the app takes it and clears it. */
    @Volatile var fovOut: Float? = null
    private var fovPushed = Float.NaN
    /** Set by scripts with camera.hit = 1 (body hit) or 2 (headshot / kill): the app flashes the crosshair red and clears it. */
    @Volatile var hitOut = 0
    /** The backpack screen: scripts set camera.bagText (the lines to draw) and camera.bagOpen; the app shows it. A tap on it comes back as input.bagTap. */
    @Volatile var bagText = ""
    @Volatile var bagOpen = false
    @Volatile var bagTapIn = ""
    /** Where the camera is (read only for scripts: camera.x, camera.y, camera.z). */
    var camX = 0f
    var camY = 0f
    var camZ = 0f
    var camFx = 0f
    var camFy = 0f
    var camFz = 0f
    var fpRequest: Boolean? = null
    var yawOut: Float? = null
    var pitchOut: Float? = null

    /** When the current script call began; the hook only stops a script that has really been running for a long time. */
    private var callStartNs = 0L

    private val hookFn: LuaValue = object : VarArgFunction() {
        override fun invoke(args: Varargs): Varargs {
            if (System.nanoTime() - callStartNs > 400_000_000L) {
                throw LuaError("script ran too long (infinite loop?)")
            }
            return LuaValue.NONE
        }
    }

    private val findFn = object : OneArgFunction() {
        override fun call(arg: LuaValue): LuaValue {
            val n = arg.tojstring()
            val known = nameIndex[n]
            if (known != null) {
                val kt = tables[known]
                if (kt != null && known.name == n) return kt
            }
            for ((o, t) in tables) if (o.name == n) return t
            return LuaValue.NIL
        }
    }

    /** findAll("text") gives a list of every object whose script contains the text - for example all the enemies, whatever their names. */
    private val findAllFn = object : OneArgFunction() {
        override fun call(arg: LuaValue): LuaValue {
            val key = arg.tojstring()
            val list = LuaTable()
            if (key.isEmpty()) return list
            var n = 0
            for ((o, t) in tables) {
                if (o.script.contains(key)) {
                    n++
                    list.set(n, t)
                }
            }
            return list
        }
    }

    /** Set by the app before start(); null means sounds are silently ignored. */
    var audio: Audio? = null

    private val playSoundFn = object : VarArgFunction() {
        override fun invoke(args: Varargs): Varargs {
            audio?.playSound(args.arg(1).tojstring(), args.optdouble(2, 1.0).toFloat(), args.optdouble(3, 1.0).toFloat(), args.optdouble(4, 0.0).toFloat())
            return LuaValue.NONE
        }
    }

    private val playMusicFn = object : VarArgFunction() {
        override fun invoke(args: Varargs): Varargs {
            audio?.playMusic(args.arg(1).tojstring(), args.optdouble(2, 1.0).toFloat(), args.optboolean(3, true))
            return LuaValue.NONE
        }
    }

    // ---- multiplayer on the same Wi-Fi: net.send(text), net.sendR(text) (must arrive), net.recv() = the messages "id|text" that came;
    // and the fields net.active, net.isHost, net.id, net.seed, net.players (see Lan.kt)
    private val netTable = LuaTable()
    /** the numbers for the screen (life, boost, remaining, kills, bag): the player script puts them in game.hud; null when the scene has none */
    fun hud(): LuaTable? {
        val h = gameTable.get("hud")
        return if (h.istable()) h.checktable() else null
    }
    // ads: a script writes game.showAd = "full" or "reward", and game.adButton = "text"; game.adReward is true after a reward ad
    fun takeAd(): String? {
        val v = gameTable.get("showAd")
        if (v.isnil()) return null
        gameTable.set("showAd", LuaValue.NIL)
        return v.tojstring()
    }
    fun adReward() { gameTable.set("adReward", LuaValue.TRUE) }
    fun adButton(): String? = gameTable.get("adButton").let { if (it.isnil()) null else it.tojstring() }
    /** game.mode = the game mode chosen in the menu at the start (0 = BATTLE ROYALE, 1 = HUNT) */
    private val gameTable = LuaTable()
    private val netSendFn = object : VarArgFunction() {
        override fun invoke(args: Varargs): Varargs { Lan.send(args.arg(1).tojstring()); return LuaValue.NONE }
    }
    private val netSendRFn = object : VarArgFunction() {
        override fun invoke(args: Varargs): Varargs { Lan.sendR(args.arg(1).tojstring()); return LuaValue.NONE }
    }
    private val netRecvFn = object : VarArgFunction() {
        override fun invoke(args: Varargs): Varargs {
            val t = LuaTable()
            var i = 0
            for (m in Lan.drain()) { i++; t.set(i, LuaValue.valueOf(m)) }
            return t
        }
    }

    private fun refreshNet() {
        if (netTable.get("send").isnil()) {
            netTable.set("send", netSendFn)
            netTable.set("sendR", netSendRFn)
            netTable.set("recv", netRecvFn)
        }
        netTable.set("active", LuaValue.valueOf(Lan.active))
        netTable.set("isHost", LuaValue.valueOf(Lan.isHost))
        netTable.set("id", LuaValue.valueOf(Lan.myId))
        netTable.set("seed", LuaValue.valueOf(Lan.seed))
        netTable.set("players", LuaValue.valueOf(Lan.players()))
        gameTable.set("mode", LuaValue.valueOf(GameSettings.gameMode))
        gameTable.set("puppet", LuaValue.valueOf(Lan.active && !Lan.isHost))      // in a multiplayer game the host runs the soldiers, the other phones only show them
        gameTable.set("revive", LuaValue.valueOf(GameSettings.revive))
        gameTable.set("killGoal", LuaValue.valueOf(GameSettings.killGoal))
        gameTable.set("bots", LuaValue.valueOf(if (GameSettings.botMax > 0) minOf(GameSettings.botCount, GameSettings.botMax) else 999))
    }

    private val stopMusicFn = object : VarArgFunction() {
        override fun invoke(args: Varargs): Varargs { audio?.stopMusic(); return LuaValue.NONE }
    }

    private val musicVolumeFn = object : VarArgFunction() {
        override fun invoke(args: Varargs): Varargs { audio?.setMusicVolume(args.optdouble(1, 1.0).toFloat()); return LuaValue.NONE }
    }

    private val logFn = object : VarArgFunction() {
        override fun invoke(args: Varargs): Varargs {
            val sb = StringBuilder()
            for (i in 1..args.narg()) {
                if (i > 1) sb.append('\t')
                sb.append(args.arg(i).tojstring())
            }
            log(sb.toString())
            return LuaValue.NONE
        }
    }

    private val spawnFn = object : VarArgFunction() {
        override fun invoke(args: Varargs): Varargs {
            val shape = when (args.arg(1).tojstring().lowercase()) {
                "cube" -> Shape.CUBE
                "pyramid" -> Shape.PYRAMID
                "sphere" -> Shape.SPHERE
                else -> throw LuaError("spawn: shape must be \"cube\", \"pyramid\" or \"sphere\"")
            }
            if (scene.objects.size + pendingSpawn.size >= maxObjects) throw LuaError("spawn: object limit reached")
            spawnCount++
            val o = SceneObject(
                shape, shape.label + " (spawned " + spawnCount + ")",
                args.optdouble(2, 0.0).toFloat(), args.optdouble(3, 0.0).toFloat(), args.optdouble(4, 0.0).toFloat(),
                color = floatArrayOf(0.8f, 0.8f, 0.8f)
            )
            val t = LuaTable()
            push(o, t)
            // joins the scene after the scripts have finished this frame, so a half-set-up object (default size 1)
            // is never seen by the renderer or the shadow system
            pendingSpawn.add(o)
            tables[o] = t
            tableOwner[t] = o
            return t
        }
    }

    /**
     * cloneRig(person, newName) copies a rigged person (the root object and everything attached to it, but not the first-person parts)
     * and returns the new root and a table of the new parts by name (the name without the root's name: "head", "armL" ...).
     * The copies have no script and no collider; the other players of a multiplayer game are made like this.
     */
    private val cloneRigFn = object : VarArgFunction() {
        override fun invoke(args: Varargs): Varargs {
            val src = tableOwner[args.arg(1).checktable()] ?: throw LuaError("cloneRig: give an object")
            val newName = args.optjstring(2, src.name + " copy")
            val withScript = args.optboolean(3, false)
            val list = ArrayList<SceneObject>()
            list.add(src)
            var i = 0
            while (i < list.size && list.size < 120) {
                val u = Rig.ensureUid(list[i])
                for (o in scene.objects) if (o.parentId == u && !o.hud && !list.contains(o)) list.add(o)
                i++
            }
            if (scene.objects.size + pendingSpawn.size + list.size >= maxObjects) throw LuaError("cloneRig: object limit reached")
            val map = HashMap<SceneObject, SceneObject>()
            val parts = LuaTable()
            var rootT: LuaTable = LuaTable()
            for (o in list) {
                spawnCount++
                val nm = if (o === src) newName else if (o.name.startsWith(src.name + " ")) newName + o.name.substring(src.name.length) else newName + " " + o.name
                val c = SceneObject(o.shape, nm, o.x, o.y, o.z, o.rx, o.ry, o.rz, o.sx, o.sy, o.sz, o.color.copyOf(), o.model)
                c.shadow = o.shadow
                c.spec = o.spec
                c.gloss = o.gloss
                c.emit = o.emit
                c.opacity = o.opacity
                c.pattern = o.pattern
                c.photo = o.photo
                c.collider = 0
                if (o === src && withScript) {
                    c.script = src.script      // a soldier that plays on his own: his script starts when he appears
                    c.collider = src.collider
                    scriptSpawns.add(c)
                }
                if (!nameIndex.containsKey(nm)) nameIndex[nm] = c
                Rig.ensureUid(c)
                if (o !== src) {
                    val par = list.firstOrNull { it.uid == o.parentId }?.let { map[it] }
                    if (par != null) {
                        c.parentId = par.uid
                        c.rel = o.rel?.copyOf()
                    }
                }
                map[o] = c
                val t = LuaTable()
                push(c, t)
                pendingSpawn.add(c)
                tables[c] = t
                tableOwner[t] = c
                if (o === src) rootT = t
                else parts.set(if (nm.startsWith(newName + " ")) nm.substring(newName.length + 1) else nm, t)
            }
            return LuaValue.varargsOf(rootT, parts)
        }
    }

    /**
     * attach(child, parent, lx, ly, lz) fastens the child to the parent at that spot (in the parent's own directions: right, up, back),
     * so it moves, turns and tilts with the parent exactly (the other players sit in a vehicle like this). detach(child) lets it go.
     */
    private val attachFn = object : VarArgFunction() {
        override fun invoke(args: Varargs): Varargs {
            val c = tableOwner[args.arg(1).checktable()] ?: return LuaValue.NIL
            val par = tableOwner[args.arg(2).checktable()] ?: return LuaValue.NIL
            if (c === par) return LuaValue.NIL
            val rel = FloatArray(16)
            android.opengl.Matrix.setIdentityM(rel, 0)
            android.opengl.Matrix.translateM(rel, 0, args.optdouble(3, 0.0).toFloat(), args.optdouble(4, 0.0).toFloat(), args.optdouble(5, 0.0).toFloat())
            c.parentId = Rig.ensureUid(par)
            c.rel = rel
            return LuaValue.NIL
        }
    }

    /** descendants(obj) = a list of everything that is fastened to the object (a soldier: all his parts), at any depth. */
    private val descendantsFn = object : OneArgFunction() {
        override fun call(arg: LuaValue): LuaValue {
            val src = tableOwner[arg.checktable()] ?: return LuaTable()
            val list = ArrayList<SceneObject>()
            list.add(src)
            var i = 0
            while (i < list.size && list.size < 200) {
                val u = Rig.ensureUid(list[i])
                for (o in scene.objects) if (o.parentId == u && !list.contains(o)) list.add(o)
                i++
            }
            val out = LuaTable()
            var n = 1
            for (j in 1 until list.size) {
                val t = tables[list[j]] ?: continue
                out.set(n++, t)
            }
            return out
        }
    }

    private val detachFn = object : OneArgFunction() {
        override fun call(arg: LuaValue): LuaValue {
            val c = tableOwner[arg.checktable()] ?: return LuaValue.NIL
            Rig.detach(c)
            return LuaValue.NIL
        }
    }

    /** groundHeight(x, z) = height of the terrain surface at that spot (0 if there is no terrain). */
    private val groundFn = object : VarArgFunction() {
        override fun invoke(args: Varargs): Varargs {
            val x = args.optdouble(1, 0.0).toFloat()
            val z = args.optdouble(2, 0.0).toFloat()
            var best: Float? = null
            // only the terrain objects are looked at (found again now and then), not every object in the scene
            if (frameNo - terrainStamp > 120) {
                terrainObjs = scene.objects.filter { it.shape == Shape.TERRAIN }
                terrainStamp = frameNo
            }
            for (o in terrainObjs) {
                val h = TerrainGen.heightAt(o, x, z) ?: continue
                best = if (best == null) h else maxOf(best, h)
            }
            return LuaValue.valueOf((best ?: 0f).toDouble())
        }
    }

    /** waterHeight(x, z) = height of the moving water surface there, or nil if there is no water. */
    private val waterFn = object : VarArgFunction() {
        override fun invoke(args: Varargs): Varargs {
            val y = surfaceAt(args.optdouble(1, 0.0).toFloat(), args.optdouble(2, 0.0).toFloat())
            return if (y == null) LuaValue.NIL else LuaValue.valueOf(y.toDouble())
        }
    }

    private val destroyFn = object : OneArgFunction() {
        override fun call(arg: LuaValue): LuaValue {
            val tt = arg as? LuaTable ?: return LuaValue.NIL
            val o = tableOwner.remove(tt) ?: return LuaValue.NIL
            tables.remove(o)
            pendingSpawn.remove(o)
            scene.objects.remove(o)
            if (scene.selected === o) scene.selected = null
            for (inst in instances) if (inst.obj === o) inst.failed = true
            return LuaValue.NIL
        }
    }

    private fun newGlobals(): Globals {
        val g = Globals()
        g.load(BaseLib())
        g.load(PackageLib())
        g.load(TableLib())
        g.load(StringLib())
        g.load(JseMathLib())
        g.load(DebugLib())
        LoadState.install(g)
        LuaC.install(g)
        g.set("dofile", LuaValue.NIL)
        g.set("require", LuaValue.NIL)
        g.set("package", LuaValue.NIL)
        g.set("loadfile", LuaValue.NIL)
        return g
    }

    private fun guard(inst: Inst) {
        val h = inst.sethook ?: return
        try {
            callStartNs = System.nanoTime()
            h.call(hookFn, LuaValue.valueOf(""), LuaValue.valueOf(50000))
        } catch (e: Throwable) {
        }
    }

    // what each object looked like when it was last copied into its Lua table; unchanged ones are skipped
    private val pushCache = HashMap<SceneObject, FloatArray>()

    /** Height of the highest water surface over (x, z), or null. Same as Water.surfaceAt, but only looks at the water objects. */
    private fun surfaceAt(x: Float, z: Float): Float? {
        if (frameNo - waterStamp > 120) {
            waterObjs = scene.objects.filter { it.shape == Shape.WATER }
            waterStamp = frameNo
        }
        var best: Float? = null
        for (o in waterObjs) {
            if (abs(x - o.x) > o.sx / 2f || abs(z - o.z) > o.sz / 2f) continue
            val h = Water.height(o, x, z)
            best = if (best == null) h else maxOf(best, h)
        }
        return best
    }

    private fun push(o: SceneObject, t: LuaTable) {
        val c = pushCache.getOrPut(o) { FloatArray(20) { if (it == 18) 0f else Float.NaN } }   // [18] = how many looks in a row found the object unchanged by scripts
        val scripted = instByObj.containsKey(o)
        var changed = false
        var moved = false
        fun chk(i: Int, v: Float) { if (c[i] != v) { c[i] = v; changed = true; if (i < 3) moved = true } }
        chk(0, o.x); chk(1, o.y); chk(2, o.z); chk(3, o.rx); chk(4, o.ry); chk(5, o.rz)
        chk(6, o.sx); chk(7, o.sy); chk(8, o.sz); chk(9, o.color[0]); chk(10, o.color[1]); chk(11, o.color[2])
        chk(12, o.collider.toFloat()); chk(13, o.opacity); chk(14, o.emit); chk(15, if (o.shadow) 1f else 0f); chk(16, o.swing); chk(17, if (o.hud) 1f else 0f); chk(19, o.tilt)
        if (changed) c[18] = 0f   // the engine moved it: not a quiet object
        if (!changed) {
            if (!scripted) return
            // a still scripted object only needs a refresh now and then (the water level under it can change)
            if (((frameNo + (System.identityHashCode(o) and 7)) and 3) != 0) return
        }
        t.set("name", o.name)
        t.set("x", o.x.toDouble()); t.set("y", o.y.toDouble()); t.set("z", o.z.toDouble())
        t.set("rx", o.rx.toDouble()); t.set("ry", o.ry.toDouble()); t.set("rz", o.rz.toDouble())
        t.set("sx", o.sx.toDouble()); t.set("sy", o.sy.toDouble()); t.set("sz", o.sz.toDouble())
        t.set("r", o.color[0].toDouble()); t.set("g", o.color[1].toDouble()); t.set("b", o.color[2].toDouble())
        t.set("collider", o.collider.toDouble())
        t.set("opacity", o.opacity.toDouble())
        t.set("emit", o.emit.toDouble())
        t.set("swing", o.swing.toDouble())
        t.set("tilt", o.tilt.toDouble())
        t.set("hud", LuaValue.valueOf(o.hud))
        t.set("shadow", LuaValue.valueOf(o.shadow))
        // water depth is only worked out for scripted objects and ones that just moved (it is the costly part)
        val wy = if (scripted || (o.collider != 0 && moved)) surfaceAt(o.x, o.z) else null
        t.set("inWater", LuaValue.valueOf(wy != null && o.y < wy))
        if (wy != null) t.set("waterY", wy.toDouble()) else t.set("waterY", LuaValue.NIL)
    }
    private fun num(t: LuaTable, k: String): Float? {
        val v = t.get(k)
        if (!v.isnumber()) return null
        val f = v.tofloat()
        return if (f.isNaN() || f.isInfinite()) null else f
    }

    /** Copies what scripts wrote in the table back into the object. Returns true when something really changed. */
    private fun pull(o: SceneObject, t: LuaTable): Boolean {
        var ch = false
        num(t, "x")?.let { if (it != o.x) { o.x = it; ch = true } }
        num(t, "y")?.let { if (it != o.y) { o.y = it; ch = true } }
        num(t, "z")?.let { if (it != o.z) { o.z = it; ch = true } }
        num(t, "rx")?.let { if (it != o.rx) { o.rx = it; ch = true } }
        num(t, "ry")?.let { if (it != o.ry) { o.ry = it; ch = true } }
        num(t, "rz")?.let { if (it != o.rz) { o.rz = it; ch = true } }
        num(t, "sx")?.let { val v = it.coerceIn(0.01f, 2000f); if (v != o.sx) { o.sx = v; ch = true } }
        num(t, "sy")?.let { val v = it.coerceIn(0.01f, 2000f); if (v != o.sy) { o.sy = v; ch = true } }
        num(t, "sz")?.let { val v = it.coerceIn(0.01f, 2000f); if (v != o.sz) { o.sz = v; ch = true } }
        num(t, "collider")?.let { val v = it.toInt().coerceIn(0, 2); if (v != o.collider) { o.collider = v; ch = true } }
        num(t, "opacity")?.let { val v = it.coerceIn(0f, 1f); if (v != o.opacity) { o.opacity = v; ch = true } }
        num(t, "emit")?.let { val v = it.coerceIn(0f, 1f); if (v != o.emit) { o.emit = v; ch = true } }
        num(t, "swing")?.let { val v = it.coerceIn(-170f, 170f); if (v != o.swing) { o.swing = v; ch = true } }
        num(t, "tilt")?.let { val v = it.coerceIn(-90f, 90f); if (v != o.tilt) { o.tilt = v; ch = true } }
        num(t, "pattern")?.let { val v = it.toInt().coerceIn(0, 40); if (v != o.pattern) { o.pattern = v; ch = true } }
        t.get("shadow").let { if (it.isboolean() && it.toboolean() != o.shadow) { o.shadow = it.toboolean(); ch = true } }
        t.get("hud").let { if (it.isboolean() && it.toboolean() != o.hud) { o.hud = it.toboolean(); ch = true } }
        val r = (num(t, "r") ?: o.color[0]).coerceIn(0f, 1f)
        val g = (num(t, "g") ?: o.color[1]).coerceIn(0f, 1f)
        val b = (num(t, "b") ?: o.color[2]).coerceIn(0f, 1f)
        if (r != o.color[0] || g != o.color[1] || b != o.color[2]) { o.color = floatArrayOf(r, g, b); ch = true }
        return ch
    }

    /**
     * Copies script changes into the objects. Scripted objects and ones scripts touched lately are read every time;
     * a quiet object (a wall, a still prop) is only looked at every 16th time, which saves most of the work in big scenes.
     */
    private fun pullAll() {
        pullNo++
        for ((o, t) in snapshot()) {
            val c = pushCache[o]
            if (c != null && c[18] >= 90f && !instByObj.containsKey(o) && ((pullNo + System.identityHashCode(o)) and 15) != 0) continue
            if (pull(o, t)) {
                if (c != null) c[18] = 0f
            } else if (c != null && c[18] < 1000f) {
                c[18] += 1f
            }
        }
    }

    /** Ignores tiny tilts so hand shake does not move things. */
    private fun deadZone(v: Float): Float {
        val a = abs(v)
        if (a < 0.06f) return 0f
        return (a - 0.06f) / 0.94f * (if (v < 0f) -1f else 1f)
    }

    private fun updateInput() {
        input.set("touching", LuaValue.valueOf(touching))
        input.set("autoPickup", LuaValue.valueOf(GameSettings.autoPickup))
        input.set("x", touchX.toDouble())
        input.set("y", touchY.toDouble())
        val g = 9.81f
        val tx = deadZone((-ax / g).coerceIn(-1f, 1f))
        val ty = deadZone((-ay / g).coerceIn(-1f, 1f))
        val yaw = Math.toRadians(camYaw.toDouble())
        val c = cos(yaw).toFloat()
        val s = sin(yaw).toFloat()
        input.set("ax", ax.toDouble()); input.set("ay", ay.toDouble()); input.set("az", az.toDouble())
        input.set("yaw", camYaw.toDouble())
        input.set("tiltX", tx.toDouble()); input.set("tiltY", ty.toDouble())
        input.set("moveX", (tx * c - ty * s).toDouble())
        input.set("moveZ", (-tx * s - ty * c).toDouble())
        input.set("joyX", joyX.toDouble()); input.set("joyY", joyY.toDouble())
        input.set("joyActive", LuaValue.valueOf(joyActive))
        input.set("jump", LuaValue.valueOf(jump))
        input.set("jumpPressed", LuaValue.valueOf(jumpPressed))
        input.set("joyMoveX", (joyX * c - joyY * s).toDouble())
        input.set("joyMoveZ", (-joyX * s - joyY * c).toDouble())
        input.set("joyTap", LuaValue.valueOf(joyTap))
        input.set("joyRun", LuaValue.valueOf(joyRun))
        input.set("joyFast", LuaValue.valueOf(joyFast))
        input.set("bagTap", bagTapIn)
        for ((k, v) in buttonsHeld) buttonsT.set(k, LuaValue.valueOf(v))
        for ((k, v) in buttonsPressed) pressedT.set(k, LuaValue.valueOf(v))
        input.set("buttons", buttonsT)
        input.set("buttonsPressed", pressedT)
        pushCamera()
    }

    private fun callFn(inst: Inst, name: String, dt: Double?) {
        if (inst.failed) return
        try {
            val f = inst.globals.get(name)
            if (!f.isfunction()) return
            guard(inst)
            if (dt == null) f.call() else f.call(LuaValue.valueOf(dt))
        } catch (e: Throwable) {
            inst.failed = true
            log(inst.obj.name + " (" + name + "): " + e.message)
        }
    }

    /** camera.firstPerson, camera.target (object name), camera.yaw, camera.pitch. Changes are applied after each frame. */
    private fun pushCamera() {
        camPushed[0] = camYaw
        camPushed[1] = camPitch
        fpPushed = fpOn
        camera.set("firstPerson", LuaValue.valueOf(fpOn))
        camera.set("target", camTargetName)
        camera.set("lift", camLift.toDouble())
        camera.set("yaw", camYaw.toDouble())
        camera.set("pitch", camPitch.toDouble())
        camera.set("x", camX.toDouble())
        camera.set("y", camY.toDouble())
        camera.set("z", camZ.toDouble())
        camera.set("fx", camFx.toDouble())
        camera.set("fy", camFy.toDouble())
        camera.set("fz", camFz.toDouble())
    }

    private fun pullCamera() {
        num(camera, "dist")?.let { if (it != distPushed) { distPushed = it; distOut = it } }
        num(camera, "lift")?.let { camLift = it }
        num(camera, "fov")?.let { if (it != fovPushed) { fovPushed = it; fovOut = it } }
        num(camera, "hit")?.let { if (it > 0f) { hitOut = it.toInt().coerceIn(1, 2); camera.set("hit", 0.0) } }
        val bt = camera.get("bagText")
        if (bt.isstring()) bagText = bt.tojstring()
        val bo = camera.get("bagOpen")
        if (bo.isboolean()) bagOpen = bo.toboolean()
        val f = camera.get("firstPerson")
        if (f.isboolean() && f.toboolean() != fpPushed) fpRequest = f.toboolean()
        val t = camera.get("target")
        if (t.isstring()) camTargetName = t.tojstring()
        num(camera, "yaw")?.let { if (it != camPushed[0]) yawOut = it }
        num(camera, "pitch")?.let { if (it != camPushed[1]) pitchOut = it }
    }

    private fun settingsObj() = scene.objects.firstOrNull { it.shape == Shape.SETTINGS }

    /** world.gravity, world.fog, world.ambient, world.timeScale mirror the Settings object (defaults if none). */
    private fun pushWorld() {
        val s = settingsObj()
        worldPushed[0] = s?.x ?: 9.8f
        worldPushed[1] = s?.y ?: 0f
        worldPushed[2] = s?.z ?: 0.3f
        worldPushed[3] = s?.sx ?: 1f
        world.set("gravity", worldPushed[0].toDouble())
        world.set("fog", worldPushed[1].toDouble())
        world.set("ambient", worldPushed[2].toDouble())
        world.set("timeScale", worldPushed[3].toDouble())
        worldPushed[4] = s?.wind ?: 0f
        worldPushed[5] = s?.windDir ?: 0f
        world.set("wind", worldPushed[4].toDouble())
        world.set("windDir", worldPushed[5].toDouble())
        worldPushed[6] = s?.viewDist ?: 380f
        world.set("viewDist", worldPushed[6].toDouble())
    }

    private fun pullWorld() {
        val s = settingsObj() ?: return
        num(world, "gravity")?.let { if (it != worldPushed[0]) s.x = it.coerceIn(0f, 100f) }
        num(world, "fog")?.let { if (it != worldPushed[1]) s.y = it.coerceIn(0f, 3000f) }
        num(world, "ambient")?.let { if (it != worldPushed[2]) s.z = it.coerceIn(0f, 1f) }
        num(world, "timeScale")?.let { if (it != worldPushed[3]) s.sx = it.coerceIn(0f, 5f) }
        num(world, "wind")?.let { if (it != worldPushed[4]) s.wind = it.coerceIn(0f, 1f) }
        num(world, "windDir")?.let { if (it != worldPushed[5]) s.windDir = it }
        num(world, "viewDist")?.let { if (it != worldPushed[6]) s.viewDist = it.coerceIn(50f, 3000f) }
    }

    /** Box overlap per axis (positive = penetration). null if any axis is separated by more than -eps. */
    private fun overlap(a: SceneObject, b: SceneObject, eps: Float): FloatArray? {
        val ox = 0.5f * (a.sx + b.sx) - abs(a.x - b.x)
        val oy = 0.5f * (a.sy + b.sy) - abs(a.y - b.y)
        val oz = 0.5f * (a.sz + b.sz) - abs(a.z - b.z)
        return if (ox > eps && oy > eps && oz > eps) floatArrayOf(ox, oy, oz) else null
    }

    private fun fire(a: SceneObject, b: SceneObject) {
        val inst = instByObj[a] ?: return
        val h = inst.onCollide ?: return
        val tb = tables[b] ?: return
        if (inst.failed) return
        fired = true
        try {
            guard(inst)
            h.call(tb)
        } catch (e: Throwable) {
            inst.failed = true
            log(a.name + " (oncollide): " + e.message)
        }
    }

    private val groundedPrev = HashSet<SceneObject>()

    private fun lowerBound(a: FloatArray, n: Int, v: Float): Int {
        var lo = 0
        var hi = n
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (a[mid] < v) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /** The moved solid i is pushed out of the solid j. */
    private fun resolvePair(cols: ArrayList<SceneObject>, moved: BooleanArray, i: Int, j: Int) {
        val a = cols[i]
        val b = cols[j]
        if (b.collider != 1) return
        val ov = overlap(a, b, 0f) ?: return
        val k = if (moved[j]) 0.5f else 1f
        val dx = a.x - b.x
        val dy = a.y - b.y
        val dz = a.z - b.z
        if (ov[0] <= ov[1] && ov[0] <= ov[2]) {
            a.x += (if (dx >= 0f) 1f else -1f) * ov[0] * k
        } else if (ov[1] <= ov[2]) {
            a.y += (if (dy >= 0f) 1f else -1f) * ov[1] * k
            if (dy >= 0f) grounded.add(a)
        } else {
            a.z += (if (dz >= 0f) 1f else -1f) * ov[2] * k
        }
    }

    /** A moved object i touches j: the collision scripts of both run. */
    private fun touchPair(cols: ArrayList<SceneObject>, moved: BooleanArray, i: Int, j: Int) {
        if (j == i) return
        if (moved[j] && j < i) return   // this pair was done when j was the moved one
        val lo = if (i < j) i else j
        val hi = if (i < j) j else i
        if (overlap(cols[lo], cols[hi], -0.002f) == null) return
        fire(cols[lo], cols[hi])
        fire(cols[hi], cols[lo])
    }

    /**
     * Solid objects that moved this frame are pushed out of other solid objects (axis-aligned boxes sized by scale;
     * rotation is ignored). Triggers and solids call oncollide(other). Sets self.grounded for objects standing on something.
     */
    private fun collide() {
        val st = settingsObj()
        if (st != null && st.sz < 0.5f) return
        fired = false
        val cols = ArrayList<SceneObject>()
        for (o in tables.keys) {
            if (o.collider != 0 && !o.shape.isScreen && !o.shape.isLight && o.shape != Shape.SETTINGS && o.shape != Shape.TERRAIN) cols.add(o)
        }
        val terrains = tables.keys.filter { it.shape == Shape.TERRAIN && it.collider == 1 && it.heights != null }
        val n = cols.size
        if (n < 2 && terrains.isEmpty()) return
        val moved = BooleanArray(n) { i ->
            val o = cols[i]
            val p = prev[o]
            p == null || abs(o.x - p[0]) > 1e-5f || abs(o.y - p[1]) > 1e-5f || abs(o.z - p[2]) > 1e-5f
        }
        grounded.clear()
        // broad phase: the solids sorted by x; an object that moved only meets the ones near it in x (the very big ones are always tested).
        // This keeps the cost low when a scene has thousands of walls.
        val big = ArrayList<Int>()
        val idxList = ArrayList<Int>(n)
        var maxHalf = 0f
        for (i in 0 until n) {
            val o = cols[i]
            if (o.sx > 16f) big.add(i) else {      // one very wide thing in the sorted list would make every search wide
                idxList.add(i)
                if (0.5f * o.sx > maxHalf) maxHalf = 0.5f * o.sx
            }
        }
        idxList.sortBy { cols[it].x }
        val m = idxList.size
        val order = IntArray(m) { idxList[it] }
        val xs = FloatArray(m) { cols[order[it]].x }
        repeat(2) {
            for (i in 0 until n) {
                val a = cols[i]
                if (a.collider != 1 || !moved[i]) continue
                val r = 0.5f * a.sx + maxHalf + 1f
                val hiX = a.x + r
                var p = lowerBound(xs, m, a.x - r)
                while (p < m && xs[p] <= hiX) {
                    val j = order[p]
                    p++
                    if (j != i) resolvePair(cols, moved, i, j)
                }
                for (j in big) if (j != i) resolvePair(cols, moved, i, j)
            }
        }
        // solid objects stand on the terrain surface
        for (i in 0 until n) {
            val a = cols[i]
            // only things that moved this frame are put back on the ground; still buildings (walls, floors) stay where they are
            if (a.collider != 1 || !moved[i]) continue
            for (tr in terrains) {
                val ex = 0.5f * a.sx * 0.7f
                val ez = 0.5f * a.sz * 0.7f
                val c = TerrainGen.heightAt(tr, a.x, a.z) ?: continue
                var top = c
                top = maxOf(top, TerrainGen.heightAt(tr, a.x + ex, a.z) ?: c)
                top = maxOf(top, TerrainGen.heightAt(tr, a.x - ex, a.z) ?: c)
                top = maxOf(top, TerrainGen.heightAt(tr, a.x, a.z + ez) ?: c)
                top = maxOf(top, TerrainGen.heightAt(tr, a.x, a.z - ez) ?: c)
                if (a.y - 0.5f * a.sy < top) {
                    a.y = top + 0.5f * a.sy
                    grounded.add(a)
                }
            }
        }
        // the objects the collision moved are written to their tables (the others did not change here)
        for (i in 0 until n) {
            if (!moved[i]) continue
            val o = cols[i]
            val t = tables[o] ?: continue
            push(o, t)
        }
        // "grounded" is only written when it changed
        for (o in grounded) if (!groundedPrev.contains(o)) tables[o]?.set("grounded", LuaValue.TRUE)
        for (o in groundedPrev) if (!grounded.contains(o)) tables[o]?.set("grounded", LuaValue.FALSE)
        groundedPrev.clear()
        groundedPrev.addAll(grounded)
        // only objects that moved can start a new contact: test those against the ones near them (not every pair)
        val mv = IntArray(n)
        var mc = 0
        for (i in 0 until n) if (moved[i]) mv[mc++] = i
        for (k in 0 until mc) {
            val i = mv[k]
            val a = cols[i]
            val r = 0.5f * a.sx + maxHalf + 1f
            val hiX = a.x + r
            var p = lowerBound(xs, m, a.x - r)
            while (p < m && xs[p] <= hiX) {
                val j = order[p]
                p++
                touchPair(cols, moved, i, j)
            }
            for (j in big) touchPair(cols, moved, i, j)
        }
        if (fired) pullAll()   // only when a collision script ran (it may have changed things)
    }

    /** starts the script of one object (at the start of the game, or when a soldier made by cloneRig(..., true) appears) */
    private fun startInstance(o: SceneObject, t: LuaTable): Inst? {
        if (o.script.isBlank()) return null
        try {
            val g = newGlobals()
            val sethook: LuaValue? = try { g.get("debug").get("sethook") } catch (e: Throwable) { null }
            g.set("debug", LuaValue.NIL)
            g.set("self", t)
            g.set("input", input)
            g.set("world", world)
            g.set("camera", camera)
            g.set("find", findFn)
            g.set("net", netTable)
            g.set("game", gameTable)
            g.set("findAll", findAllFn)
            g.set("spawn", spawnFn)
            g.set("cloneRig", cloneRigFn)
            g.set("attach", attachFn)
            g.set("detach", detachFn)
            g.set("descendants", descendantsFn)
            g.set("groundHeight", groundFn)
            g.set("waterHeight", waterFn)
            g.set("destroy", destroyFn)
            g.set("playSound", playSoundFn)
            g.set("playMusic", playMusicFn)
            g.set("stopMusic", stopMusicFn)
            g.set("setMusicVolume", musicVolumeFn)
            g.set("log", logFn)
            g.set("print", logFn)
            g.set("time", 0.0)
            g.set("dt", 0.0)
            val inst = Inst(o, g, sethook)
            guard(inst)
            g.load(o.script, o.name).call()
            inst.onCollide = g.get("oncollide").let { if (it.isfunction()) it else null }
            instByObj[o] = inst
            instances.add(inst)
            return inst
        } catch (e: Throwable) {
            log(o.name + ": " + e.message)
            return null
        }
    }

    companion object {
        /**
         * The game rules written in the editor: an object named "Game Rules" whose script sets a table RULES = { ... }.
         * They are read before the scripts of the scene start. With apply = true they also set the starting choice of the game menu
         * (mode, soldiers, revive, kill goal). The returned table is what the scripts read as game.cfg.
         */
        fun readRules(scene: Scene, apply: Boolean, log: (String) -> Unit): LuaTable? {
            val o = scene.objects.firstOrNull { it.name.equals("Game Rules", true) && it.script.isNotBlank() } ?: return null
            try {
                val g = Globals()
                g.load(BaseLib())
                g.load(PackageLib())
                g.load(TableLib())
                g.load(StringLib())
                g.load(JseMathLib())
                LoadState.install(g)
                LuaC.install(g)
                g.set("dofile", LuaValue.NIL)
                g.set("require", LuaValue.NIL)
                g.set("package", LuaValue.NIL)
                g.set("loadfile", LuaValue.NIL)
                g.load(o.script, "Game Rules").call()
                val r = g.get("RULES")
                if (!r.istable()) {
                    if (apply) log("Game Rules: the script must set a table RULES = { ... }")
                    return null
                }
                val cfg = copyRules(r.checktable(), 0)
                if (apply) {
                    val m = cfg.get("mode")
                    if (m.isnumber()) GameSettings.gameMode = m.toint().coerceIn(0, 3)
                    else if (m.isstring()) {
                        when (m.tojstring().trim().lowercase()) {
                            "royale", "br", "battle royale" -> GameSettings.gameMode = 0
                            "hunt" -> GameSettings.gameMode = 1
                            "teams", "team", "team battle" -> GameSettings.gameMode = 2
                            "free", "free fight" -> GameSettings.gameMode = 3
                        }
                    }
                    val s = cfg.get("soldiers")
                    if (s.isnumber()) GameSettings.botCount = s.toint().coerceIn(0, 999)
                    val rv = cfg.get("revive")
                    if (rv.isnumber()) GameSettings.revive = rv.toint().coerceIn(0, 99)
                    val kg = cfg.get("killGoal")
                    if (kg.isnumber()) GameSettings.killGoal = kg.toint().coerceIn(0, 9999)
                }
                return cfg
            } catch (e: Throwable) {
                if (apply) log("Game Rules error: " + e.message)
                return null
            }
        }

        private fun copyRules(t: LuaTable, depth: Int): LuaTable {
            val out = LuaTable()
            var k: LuaValue = LuaValue.NIL
            while (true) {
                val n = t.next(k)
                k = n.arg1()
                if (k.isnil()) break
                val v = n.arg(2)
                if (v.isnumber() || v.isboolean() || v.isstring()) out.set(k, v)
                else if (v.istable() && depth < 3) out.set(k, copyRules(v.checktable(), depth + 1))
            }
            return out
        }
    }

    fun start() {
        audio?.warn = log
        gameTable.set("cfg", readRules(scene, false, log) ?: LuaTable())
        for (o in scene.objects) {
            val t = LuaTable()
            push(o, t)
            tables[o] = t
            tableOwner[t] = o
            if (!nameIndex.containsKey(o.name)) nameIndex[o.name] = o
        }
        refreshNet()
        updateInput()
        pushWorld()
        for (t in tables.values) t.set("grounded", LuaValue.FALSE)
        for ((o, t) in snapshot()) startInstance(o, t)
        for (inst in instances.toList()) callFn(inst, "start", null)
        pullAll()
        pullWorld()
        pullCamera()
        flushSpawns()
        Rig.apply(scene)
    }

    fun update(rawDt: Float) {
        val dt = rawDt * (settingsObj()?.sx ?: 1f).coerceIn(0f, 5f)
        val tStart = System.nanoTime()
        time += dt
        frameNo++
        for ((o, _) in tables) {
            val p = prev.getOrPut(o) { FloatArray(3) }
            p[0] = o.x; p[1] = o.y; p[2] = o.z
        }
        if (watchFrame == 0) {
            for ((o, _) in tables) if (o.collider != 0 && o.shape == Shape.CUBE && !instByObj.containsKey(o)) watchPos[o] = floatArrayOf(o.x, o.y, o.z)
        }
        for ((o, t) in snapshot()) push(o, t)
        updateInput()
        pushWorld()
        if (!quietInit) {
            // the objects that exist at the start and have no script (walls, floors, props) are quiet at once: they are only looked at every 16th time.
            // (Before they needed 90 looks, which took many seconds on a slow phone, and the pull step was slow all that time.)
            quietInit = true
            for ((o, _) in tables) if (!instByObj.containsKey(o)) pushCache[o]?.let { it[18] = 90f }
        }
        val p0 = System.nanoTime()
        tPre += p0 - tStart
        refreshNet()
        for (inst in instances.toList()) {
            inst.globals.set("time", time.toDouble())
            inst.globals.set("dt", dt.toDouble())
            val s0 = System.nanoTime()
            callFn(inst, "update", dt.toDouble())
            inst.ns += System.nanoTime() - s0
        }
        val p1 = System.nanoTime()
        // everything that moves objects happens under the same lock the renderer holds while drawing,
        // so a frame is never drawn with the body moved but its parts still where they were
        val pw = System.nanoTime()
        var lw = 0L
        synchronized(scene.lock) {
            lw = System.nanoTime() - pw
            tLockWait += lw
            pullAll()
            pullWorld()
            pullCamera()
            flushSpawns()
            val p2 = System.nanoTime()
            Rig.apply(scene)
            val p3 = System.nanoTime()
            collide()
            val p4 = System.nanoTime()
            keepStill()
            val p5 = System.nanoTime()
            Rig.apply(scene)
            val p6 = System.nanoTime()
            tPull += (p2 - p1) - lw
            tRig += (p3 - p2) + (p6 - p5)
            tCollide += p4 - p3
            tKeep += p5 - p4
        }
        tLua += p1 - p0
        profFrames++
        if (profFrames >= 60) {
            val f = profFrames
            val sb = StringBuilder()
            sb.append("pre ").append(tPre / 1000000L / f).append(" lock ").append(tLockWait / 1000000L / f).append(" lua ").append(tLua / 1000000L / f).append(" pull ").append(tPull / 1000000L / f)
                .append(" rig ").append(tRig / 1000000L / f).append(" collide ").append(tCollide / 1000000L / f)
                .append(" keep ").append(tKeep / 1000000L / f).append(" ms. slowest scripts: ")
            for (i in instances.sortedByDescending { it.ns }.take(3)) sb.append(i.obj.name).append(' ').append(i.ns / 1000000L / f).append("  ")
            profile = sb.toString()
            for (i in instances) i.ns = 0L
            tLua = 0L; tPull = 0L; tRig = 0L; tCollide = 0L; tKeep = 0L; tPre = 0L; tLockWait = 0L
            profFrames = 0
        }
        watchFrame++
        if (watchFrame == 10) reportStill()
    }

    private val watchPos = HashMap<SceneObject, FloatArray>()
    private var watchFrame = 0

    /** One line in the log: did any still solid (wall, floor...) end up somewhere else than where the scene put it? */
    private fun reportStill() {
        var n = 0
        var m = 0
        var first = ""
        for ((o, p) in watchPos) {
            n++
            val d = maxOf(abs(o.x - p[0]), abs(o.y - p[1]), abs(o.z - p[2]))
            if (d > 0.01f) { m++; if (m <= 3) first += "  " + o.name + " moved " + (o.y - p[1]) + " up" }
        }
        log("Still check: " + n + " solids, " + m + " moved." + first)
    }

    private var stillNotes = 0

    /**
     * Solid objects without a script (walls, floors, roofs...) only move when a script moves them.
     * If the engine itself nudged one (pushing, terrain), put it straight back, so buildings never jump.
     */
    private fun keepStill() {
        for ((o, t) in tables.entries) {
            if (o.collider == 0 || o.script.isNotBlank() || instByObj.containsKey(o)) continue
            val c = pushCache[o] ?: continue
            if (o.x == c[0] && o.y == c[1] && o.z == c[2]) continue
            if (num(t, "x") != c[0] || num(t, "y") != c[1] || num(t, "z") != c[2]) continue   // a script moved it on purpose
            if (stillNotes < 4) { stillNotes++; log("Kept " + o.name + " in place (engine moved it " + (o.y - c[1]) + " up)") }
            o.x = c[0]; o.y = c[1]; o.z = c[2]
        }
    }
}
