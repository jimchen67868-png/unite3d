package com.example.minieditor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View

/** One control on the screen (the stick or a button): its name in the scene and where it is in the window. */
class CtlBox(val name: String, val rect: RectF)

/**
 * The settings screen, drawn like the PUBG one: a panel with the tabs SOUND, SENSITIVITY, GRAPHICS and CONTROLS.
 * It opens when the player taps a button named "Settings" (a normal button of the scene: you add it yourself, like the joystick,
 * and you can move it, change its size and opacity). In CONTROLS you can also move the buttons: every button gets a frame, drag it where you want it.
 * The game stands still while the panel is open. This view takes no touches while it is closed.
 */
private const val PANEL_H = 130f      // the height of the panel (its width is 150)

class SettingsView(ctx: Context) : View(ctx) {
    /** the stick and the buttons now on the screen (window coordinates); the activity fills this in */
    var controls: () -> List<CtlBox> = { emptyList() }
    /** called when something changed (the activity places the buttons again and sets the volume) */
    var onApply: () -> Unit = { }

    private var open = false
    private var tab = 0
    private val tabNames = arrayOf("SOUND", "SENS.", "GRAPHICS", "CONTROLS", "ONLINE", "MODE")
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
    private val rect = RectF()
    private var scale = 1f
    private var ox = 0f
    private var oy = 0f
    private var downKey: String? = null
    private var dragSlider = -1
    private val dens = ctx.resources.displayMetrics.density
    private fun dp(v: Float) = v * dens

    // the panel is made in a 150 x 112 box and scaled to the screen
    private val closeR = RectF(136f, 3f, 147f, 14f)
    private fun tabR(i: Int) = RectF(6f + i * 23.8f, 17f, 6f + i * 23.8f + 22.8f, 27f)

    private class Item(val kind: Int, val label: String, val y: Float) {
        var min = 0f
        var max = 1f
        var get: () -> Float = { 0f }
        var set: (Float) -> Unit = { }
        var opts: Array<String> = emptyArray()
        var action: () -> Unit = { }
        var count = false      // a slider that counts things (shows 12, not 80%)
        val h: Float get() = when (kind) { 0 -> 19f; 1 -> 15f; 2 -> 24f; 3 -> 14f; else -> 9f }
    }

    /** a small box to type a text (the server address, the room code) */
    private fun ask(title: String, cur: String, done: (String) -> Unit) {
        try {
            val et = android.widget.EditText(context)
            et.setText(cur)
            et.setSingleLine(true)
            et.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            et.setSelection(et.text.length)
            android.app.AlertDialog.Builder(context).setTitle(title).setView(et)
                .setPositiveButton("OK") { _, _ ->
                    done(et.text.toString().trim())
                    GameSettings.save(context)
                    invalidate()
                }
                .setNegativeButton("Cancel", null)
                .show()
        } catch (e: Exception) {
        }
    }

    private fun items(): List<Item> {
        val l = ArrayList<Item>()
        var y = 33f
        fun add(m: Item) { l.add(m); y += m.h }
        fun slider(label: String, mn: Float, mx: Float, g: () -> Float, s: (Float) -> Unit, count: Boolean = false) {
            val m = Item(0, label, y); m.min = mn; m.max = mx; m.get = g; m.set = s; m.count = count; add(m)
        }
        fun toggle(label: String, g: () -> Float, s: (Float) -> Unit) {
            val m = Item(1, label, y); m.get = g; m.set = s; add(m)
        }
        fun seg(label: String, o: Array<String>, g: () -> Float, s: (Float) -> Unit) {
            val m = Item(2, label, y); m.opts = o; m.get = g; m.set = s; add(m)
        }
        fun button(label: String, a: () -> Unit) {
            val m = Item(3, label, y); m.action = a; add(m)
        }
        fun hint(label: String) { add(Item(4, label, y)) }
        when (tab) {
            0 -> {
                slider("Master volume", 0f, 1f, { GameSettings.master }, { GameSettings.master = it })
                slider("Effects (shots, steps, explosions)", 0f, 1f, { GameSettings.effects }, { GameSettings.effects = it })
                slider("Music", 0f, 1f, { GameSettings.music }, { GameSettings.music = it })
            }
            1 -> {
                slider("Look sensitivity", 0.3f, 2.5f, { GameSettings.lookSens }, { GameSettings.lookSens = it })
                slider("Scope sensitivity (when you zoom)", 0.3f, 2.5f, { GameSettings.scopeSens }, { GameSettings.scopeSens = it })
                hint("100% = the normal speed. Lower = slower, steadier aim.")
            }
            2 -> {
                toggle("Shadows", { if (GameSettings.shadows) 1f else 0f }, { GameSettings.shadows = it > 0.5f })
                seg("View distance", arrayOf("LOW", "MEDIUM", "HIGH", "ULTRA"), { GameSettings.viewLevel.toFloat() }, { GameSettings.viewLevel = it.toInt() })
                hint("Less shadow and a shorter view distance = more fps.")
            }
            5 -> {
                seg("Game mode", arrayOf("ROYALE", "HUNT", "TEAMS", "FREE"), { GameSettings.gameMode.toFloat() }, { GameSettings.gameMode = it.toInt() })
                when (GameSettings.gameMode) {
                    0 -> hint("ROYALE: all against all. The blue zone shrinks.")
                    1 -> hint("HUNT: the soldiers only hunt you.")
                    2 -> hint("TEAMS: blue against red. You are on the blue team.")
                    else -> hint("FREE FIGHT: like ROYALE, but with no blue zone.")
                }
                if (GameSettings.botMax > 0) {
                    slider("Soldiers in this game", 0f, GameSettings.botMax.toFloat(), { GameSettings.botCount.coerceAtMost(GameSettings.botMax).toFloat() }, { GameSettings.botCount = (it + 0.5f).toInt() }, true)
                }
                button(if (GameSettings.revive <= 0) "REVIVE: OFF   (tap to change)" else if (GameSettings.revive >= 99) "REVIVE: ALWAYS   (tap to change)" else "REVIVE: " + GameSettings.revive + " TIMES   (tap to change)") {
                    GameSettings.revive = if (GameSettings.revive < 3) 3 else if (GameSettings.revive < 99) 99 else 0
                    GameSettings.save(context)
                    invalidate()
                }
                button(if (GameSettings.killGoal <= 0) "FIRST TO KILLS: OFF   (tap to change)" else "FIRST TO " + GameSettings.killGoal + " KILLS WINS   (tap to change)") {
                    GameSettings.killGoal = if (GameSettings.killGoal < 10) 10 else if (GameSettings.killGoal < 20) 20 else if (GameSettings.killGoal < 50) 50 else 0
                    GameSettings.save(context)
                    invalidate()
                }
                button("START THE GAME") { setOpen(false) }
            }
            4 -> {
                // multiplayer: on the same Wi-Fi or hotspot, or on the internet through the relay server (both need the same game)
                hint(Lan.status)
                val me = android.os.Build.MODEL ?: "Player"
                if (Lan.connecting) {
                    button("CANCEL") { Lan.leave(); invalidate() }
                } else if (!Lan.active) {
                    button(if (GameSettings.onlineMode == 0) "MODE: SAME WI-FI  (tap: INTERNET)" else "MODE: INTERNET  (tap: SAME WI-FI)") {
                        GameSettings.onlineMode = 1 - GameSettings.onlineMode
                        GameSettings.save(context)
                        invalidate()
                    }
                    if (GameSettings.onlineMode == 0) {
                        button("HOST A GAME (this phone)") { Lan.startHost(me); invalidate() }
                        button(if (Lan.searching) "STOP LOOKING" else "LOOK FOR GAMES ON THIS WI-FI") { Lan.toggleSearch(me); invalidate() }
                        var shown = 0
                        for (h in Lan.hosts.values) {
                            if (shown >= 2) break
                            shown++
                            val hip = h.ip
                            button("JOIN: " + h.name) { Lan.join(hip, me); invalidate() }
                        }
                    } else {
                        button("SERVER: " + (if (GameSettings.serverUrl.isEmpty()) "(tap to set)" else GameSettings.serverUrl.take(24))) {
                            ask("Server address (for example my-relay.onrender.com)", GameSettings.serverUrl) { GameSettings.serverUrl = it }
                        }
                        button("ROOM CODE: " + (if (GameSettings.roomCode.isEmpty()) "(tap to set)" else GameSettings.roomCode.take(12))) {
                            ask("Room code (3 to 12 letters or numbers; the host and the friends use the same)", GameSettings.roomCode) { GameSettings.roomCode = it.uppercase() }
                        }
                        button("HOST ON THE INTERNET") { Lan.startHostOnline(me, GameSettings.serverUrl, GameSettings.roomCode); invalidate() }
                        button("JOIN ON THE INTERNET") { Lan.joinOnline(me, GameSettings.serverUrl, GameSettings.roomCode); invalidate() }
                    }
                } else {
                    hint("Players in the game: " + Lan.players() + (if (Lan.isHost) "  (you are the host)" else "  (you are player " + Lan.myId + ")"))
                    button("LEAVE THE GAME") { Lan.leave(); invalidate() }
                }
            }
            else -> {
                slider("Button size", 0.6f, 1.6f, { GameSettings.btnScale }, { GameSettings.btnScale = it })
                slider("Button opacity", 0.2f, 1f, { GameSettings.btnOpacity }, { GameSettings.btnOpacity = it })
                button("AUTO PICKUP: " + if (GameSettings.autoPickup) "ON" else "OFF") {
                    GameSettings.autoPickup = !GameSettings.autoPickup
                    GameSettings.save(context)
                    invalidate()
                }
                button("ADJUST BUTTON POSITIONS") { startLayout() }
                button("RESET BUTTON POSITIONS") { GameSettings.resetLayout(); onApply(); GameSettings.save(context) }
            }
        }
        return l
    }

    private fun sliderR(m: Item) = RectF(4f, m.y + 5f, 146f, m.y + 17f)
    private fun toggleR(m: Item) = RectF(110f, m.y - 1f, 142f, m.y + 9.5f)
    private fun segR(m: Item, j: Int): RectF {
        val w = 134f / m.opts.size
        return RectF(8f + j * w, m.y + 8f, 8f + (j + 1) * w - 1.5f, m.y + 19f)
    }
    private fun buttonR(m: Item) = RectF(8f, m.y, 142f, m.y + 11f)

    private fun measure() {
        val w = width.toFloat()
        val h = height.toFloat()
        scale = minOf(w * 0.92f / 150f, h * 0.9f / PANEL_H)
        ox = (w - 150f * scale) / 2f
        oy = (h - PANEL_H * scale) / 2f
    }

    private fun setOpen(v: Boolean) {
        open = v
        GameSettings.paused = v || GameSettings.layoutMode
        if (!v) GameSettings.save(context)
        invalidate()
    }

    /** closes everything (also the move-the-buttons mode) */
    fun closeAll() {
        open = false
        GameSettings.layoutMode = false
        GameSettings.paused = false
        onApply()
        invalidate()
    }

    private fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, align: Paint.Align = Paint.Align.LEFT) {
        tp.textSize = size
        tp.color = color
        tp.textAlign = align
        c.drawText(s, x, y, tp)
    }

    private fun box(c: Canvas, r: RectF, fill: Int, stroke: Int, sw: Float) {
        p.style = Paint.Style.FILL
        p.color = fill
        c.drawRoundRect(r, 2f, 2f, p)
        if (sw > 0f) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = sw
            p.color = stroke
            c.drawRoundRect(r, 2f, 2f, p)
        }
    }

    /** opens the panel (the activity calls this when the "Settings" button of the scene is tapped) */
    fun openPanel() {
        bringToFront()
        if (!open && !GameSettings.layoutMode) setOpen(true)
    }

    /** the menu at the start of a game: the panel opens on the MODE tab (the game waits until START THE GAME is tapped) */
    fun openMode() {
        bringToFront()
        tab = 5
        if (!open && !GameSettings.layoutMode) setOpen(true) else invalidate()
    }

    // ---------- the panel ----------
    private fun drawPanel(c: Canvas) {
        p.style = Paint.Style.FILL
        p.color = 0x88000000.toInt()
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
        measure()
        c.save()
        c.translate(ox, oy)
        c.scale(scale, scale)
        rect.set(0f, 0f, 150f, PANEL_H)
        box(c, rect, 0xF00E1217.toInt(), 0xFF3A424C.toInt(), 0.6f)
        text(c, "SETTINGS", 6f, 12f, 7f, 0xFFFFFFFF.toInt())
        box(c, closeR, 0xFF2A323B.toInt(), 0xFF566270.toInt(), 0.5f)
        text(c, "X", (closeR.left + closeR.right) / 2f, closeR.bottom - 3f, 6f, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
        for (i in 0 until 6) {
            val r = tabR(i)
            val on = i == tab
            box(c, r, if (on) 0xFF2A2418.toInt() else 0xFF1E252D.toInt(), if (on) 0xFFF5A623.toInt() else 0xFF3A424C.toInt(), if (on) 1f else 0.5f)
            text(c, tabNames[i], (r.left + r.right) / 2f, r.bottom - 3.2f, 3.5f, if (on) 0xFFF5A623.toInt() else 0xFFDDE3EA.toInt(), Paint.Align.CENTER)
        }
        for (m in items()) {
            when (m.kind) {
                0 -> {
                    val v = m.get()
                    val k = ((v - m.min) / (m.max - m.min)).coerceIn(0f, 1f)
                    text(c, m.label, 8f, m.y + 5f, 4.4f, 0xFFFFFFFF.toInt())
                    text(c, if (m.count) "${(v + 0.5f).toInt()}" else "${(v * 100f + 0.5f).toInt()}%", 142f, m.y + 5f, 4.6f, 0xFFF5A623.toInt(), Paint.Align.RIGHT)
                    rect.set(8f, m.y + 9f, 142f, m.y + 12f)
                    box(c, rect, 0xFF2A323B.toInt(), 0, 0f)
                    rect.set(8f, m.y + 9f, 8f + 134f * k, m.y + 12f)
                    box(c, rect, 0xFFF5A623.toInt(), 0, 0f)
                    p.style = Paint.Style.FILL
                    p.color = 0xFFFFFFFF.toInt()
                    c.drawCircle(8f + 134f * k, m.y + 10.5f, 3.4f, p)
                }
                1 -> {
                    val on = m.get() > 0.5f
                    text(c, m.label, 8f, m.y + 6f, 4.4f, 0xFFFFFFFF.toInt())
                    val r = toggleR(m)
                    box(c, r, if (on) 0xFF2E6B3A.toInt() else 0xFF3A1E1E.toInt(), if (on) 0xFF5DBB63.toInt() else 0xFFD9453A.toInt(), 0.6f)
                    text(c, if (on) "ON" else "OFF", (r.left + r.right) / 2f, r.bottom - 3f, 4.6f, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
                }
                2 -> {
                    text(c, m.label, 8f, m.y + 5f, 4.4f, 0xFFFFFFFF.toInt())
                    val cur = m.get().toInt()
                    for (j in m.opts.indices) {
                        val r = segR(m, j)
                        val on = j == cur
                        box(c, r, if (on) 0xFF2A2418.toInt() else 0xFF1E252D.toInt(), if (on) 0xFFF5A623.toInt() else 0xFF3A424C.toInt(), if (on) 1f else 0.5f)
                        text(c, m.opts[j], (r.left + r.right) / 2f, r.bottom - 3.6f, 3.8f, if (on) 0xFFF5A623.toInt() else 0xFFDDE3EA.toInt(), Paint.Align.CENTER)
                    }
                }
                3 -> {
                    val r = buttonR(m)
                    box(c, r, 0xFF2A323B.toInt(), 0xFF8A96A3.toInt(), 0.6f)
                    text(c, m.label, (r.left + r.right) / 2f, r.bottom - 3.6f, 4.4f, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
                }
                else -> text(c, m.label, 8f, m.y + 5f, 3.6f, 0xFF9AA4B0.toInt())
            }
        }
        c.restore()
        if (tab == 4) postInvalidateDelayed(500)      // the list of games and the status change by themselves
    }

    private fun hitKey(x: Float, y: Float): String? {
        if (closeR.contains(x, y)) return "close"
        if (x < 0f || y < 0f || x > 150f || y > PANEL_H) return "out"
        for (i in 0 until 6) if (tabR(i).contains(x, y)) return "tab$i"
        for ((idx, m) in items().withIndex()) {
            when (m.kind) {
                0 -> if (sliderR(m).contains(x, y)) return "sl$idx"
                1 -> if (toggleR(m).contains(x, y)) return "tg$idx"
                2 -> for (j in m.opts.indices) if (segR(m, j).contains(x, y)) return "sg$idx:$j"
                3 -> if (buttonR(m).contains(x, y)) return "bt$idx"
            }
        }
        return null
    }

    private fun setSlider(m: Item, x: Float) {
        val k = ((x - 8f) / 134f).coerceIn(0f, 1f)
        m.set(m.min + k * (m.max - m.min))
        onApply()
        invalidate()
    }

    private fun panelTouch(e: MotionEvent): Boolean {
        measure()
        val x = (e.x - ox) / scale
        val y = (e.y - oy) / scale
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val k = hitKey(x, y)
                downKey = k
                dragSlider = -1
                if (k != null && k.startsWith("sl")) {
                    dragSlider = k.substring(2).toInt()
                    items().getOrNull(dragSlider)?.let { setSlider(it, x) }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragSlider >= 0) items().getOrNull(dragSlider)?.let { setSlider(it, x) }
            }
            MotionEvent.ACTION_UP -> {
                val d = downKey
                downKey = null
                if (dragSlider >= 0) {
                    dragSlider = -1
                    GameSettings.save(context)
                } else if (d != null && d == hitKey(x, y)) {
                    when {
                        d == "close" || d == "out" -> setOpen(false)
                        d.startsWith("tab") -> { tab = d.substring(3).toInt(); invalidate() }
                        d.startsWith("tg") -> items().getOrNull(d.substring(2).toInt())?.let { m -> m.set(if (m.get() > 0.5f) 0f else 1f); onApply(); GameSettings.save(context); invalidate() }
                        d.startsWith("sg") -> {
                            val a = d.substring(2).split(":")
                            items().getOrNull(a[0].toInt())?.let { m -> m.set(a[1].toFloat()); onApply(); GameSettings.save(context); invalidate() }
                        }
                        d.startsWith("bt") -> items().getOrNull(d.substring(2).toInt())?.action?.invoke()
                    }
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                downKey = null
                dragSlider = -1
            }
        }
        return true
    }

    // ---------- moving the buttons ----------
    private var selName: String? = null
    private var dragging = false
    private var grabDx = 0f
    private var grabDy = 0f
    private var barDown = -1
    private val barNames = arrayOf("SIZE -", "SIZE +", "RESET", "DONE", "+ COPY")

    private fun startLayout() {
        bringToFront()      // buttons made later would sit above this view and take the touches
        open = false
        GameSettings.layoutMode = true
        GameSettings.paused = true
        selName = null
        onApply()
        invalidate()
    }

    private fun finishLayout() {
        GameSettings.layoutMode = false
        GameSettings.save(context)
        onApply()
        selName = null
        open = true
        tab = 3
        GameSettings.paused = true
        invalidate()
    }

    // the bar starts at the top of the screen; drag it anywhere to get it out of the way
    private var barDx = 0f
    private var barDy = 0f
    private var barHeld = false
    private var barMoving = false
    private var barFromX = 0f
    private var barFromY = 0f
    private var barStartDx = 0f
    private var barStartDy = 0f

    private fun barRect(): RectF {
        val w = minOf(width * 0.62f, dp(380f))
        val left = ((width - w) / 2f + barDx).coerceIn(0f, maxOf(0f, width - w))
        val top = (dp(8f) + barDy).coerceIn(0f, maxOf(0f, height - dp(72f)))
        return RectF(left, top, left + w, top + dp(52f))
    }
    private fun barBtn(i: Int): RectF {
        val b = barRect()
        val w = (b.right - b.left) / 5f
        return RectF(b.left + i * w + dp(3f), b.top + dp(4f), b.left + (i + 1) * w - dp(3f), b.bottom - dp(4f))
    }

    /** the button that is chosen, without the "+" of a second one */
    private fun copyBase(): String? = selName?.let { n -> GameSettings.EXTRA.firstOrNull { it.equals(n.removeSuffix("+"), true) } }

    /** adds a second copy of the chosen button, or takes the second one away */
    private fun toggleCopy() {
        val b = copyBase()
        if (b == null) {
            android.widget.Toast.makeText(context, "Tap Fire, Jump, Aim or Crouch first", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        if (b in GameSettings.extras) {
            GameSettings.extras.remove(b)
            selName = null
        } else GameSettings.extras.add(b)
        onApply()
        bringToFront()      // the new button must not sit above this screen
        GameSettings.save(context)
        postInvalidateDelayed(80)
    }

    private fun localBoxes(): List<CtlBox> {
        val l = IntArray(2)
        getLocationInWindow(l)
        return controls().map { CtlBox(it.name, RectF(it.rect.left - l[0], it.rect.top - l[1], it.rect.right - l[0], it.rect.bottom - l[1])) }
    }

    private fun drawLayout(c: Canvas) {
        p.style = Paint.Style.FILL
        p.color = 0x66000000.toInt()
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
        for (b in localBoxes()) {
            val sel = b.name == selName
            p.style = Paint.Style.STROKE
            p.strokeWidth = if (sel) dp(3f) else dp(1.5f)
            p.color = if (sel) 0xFFF5A623.toInt() else 0xFFFFFFFF.toInt()
            c.drawRect(b.rect, p)
            tp.textSize = dp(11f)
            tp.color = if (sel) 0xFFF5A623.toInt() else 0xFFFFFFFF.toInt()
            tp.textAlign = Paint.Align.CENTER
            c.drawText(b.name.uppercase().take(12), (b.rect.left + b.rect.right) / 2f, (b.rect.top + b.rect.bottom) / 2f + dp(4f), tp)
        }
        val bar = barRect()
        p.style = Paint.Style.FILL
        p.color = 0xEE0E1217.toInt()
        c.drawRoundRect(bar, dp(6f), dp(6f), p)
        for (i in 0 until 5) {
            val r = barBtn(i)
            p.style = Paint.Style.FILL
            p.color = if (i == 3) 0xFF2E6B3A.toInt() else 0xFF2A323B.toInt()
            c.drawRoundRect(r, dp(5f), dp(5f), p)
            tp.textSize = dp(13f)
            tp.color = 0xFFFFFFFF.toInt()
            tp.textAlign = Paint.Align.CENTER
            val name = if (i == 4 && copyBase() in GameSettings.extras) "- COPY" else barNames[i]
            c.drawText(name, (r.left + r.right) / 2f, (r.top + r.bottom) / 2f + dp(5f), tp)
        }
        tp.textSize = dp(11f)
        tp.color = 0xFFDDE3EA.toInt()
        tp.textAlign = Paint.Align.CENTER
        c.drawText("Drag buttons or this bar. Tap a button, then SIZE or + COPY.", bar.centerX(), bar.bottom + dp(16f), tp)
    }

    /** the stored place of a control, made from where it is now when there is none yet */
    private fun ensurePos(b: CtlBox): FloatArray {
        GameSettings.pos(b.name)?.let { return it }
        val v = floatArrayOf((b.rect.left + b.rect.right) / 2f / width * 100f, (b.rect.top + b.rect.bottom) / 2f / height * 100f, 1f)
        GameSettings.setPos(b.name, v)
        return v
    }

    private fun layoutTouch(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                barDown = -1
                dragging = false
                barHeld = barRect().contains(e.x, e.y)
                barMoving = false
                if (barHeld) {
                    for (i in 0 until 5) if (barBtn(i).contains(e.x, e.y)) barDown = i
                    barFromX = e.x
                    barFromY = e.y
                    val r = barRect()
                    barStartDx = r.left - (width - r.width()) / 2f
                    barStartDy = r.top - dp(8f)
                    return true
                }
                var best: CtlBox? = null
                for (b in localBoxes()) {
                    if (!b.rect.contains(e.x, e.y)) continue
                    if (best == null || b.rect.width() * b.rect.height() < best.rect.width() * best.rect.height()) best = b
                }
                if (best != null) {
                    selName = best.name
                    ensurePos(best)
                    grabDx = e.x - (best.rect.left + best.rect.right) / 2f
                    grabDy = e.y - (best.rect.top + best.rect.bottom) / 2f
                    dragging = true
                    invalidate()
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (barHeld) {
                    if (barMoving || kotlin.math.hypot(e.x - barFromX, e.y - barFromY) > dp(10f)) {
                        barMoving = true
                        barDown = -1      // a drag is not a press
                        barDx = barStartDx + e.x - barFromX
                        barDy = barStartDy + e.y - barFromY
                        invalidate()
                    }
                    return true
                }
                val n = selName
                if (dragging && n != null) {
                    val px = ((e.x - grabDx) / width * 100f).coerceIn(4f, 96f)
                    val py = ((e.y - grabDy) / height * 100f).coerceIn(4f, 96f)
                    val old = GameSettings.pos(n)
                    GameSettings.setPos(n, floatArrayOf(px, py, old?.get(2) ?: 1f))
                    onApply()
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP -> {
                barHeld = false
                if (barDown >= 0) {
                    if (barBtn(barDown).contains(e.x, e.y)) {
                        when (barDown) {
                            0, 1 -> {
                                val n = selName
                                val b = localBoxes().firstOrNull { it.name == n }
                                if (b != null) {
                                    val v = ensurePos(b)
                                    v[2] = (v[2] * (if (barDown == 1) 1.1f else 1f / 1.1f)).coerceIn(0.4f, 2.5f)
                                    onApply()
                                    GameSettings.save(context)
                                } else {
                                    android.widget.Toast.makeText(context, "Tap a button first", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                            2 -> { GameSettings.resetLayout(); onApply(); GameSettings.save(context) }
                            3 -> finishLayout()
                            else -> toggleCopy()
                        }
                    }
                    barDown = -1
                }
                if (dragging) {
                    dragging = false
                    GameSettings.save(context)
                }
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> { barDown = -1; dragging = false; barHeld = false }
        }
        return true
    }

    override fun onDraw(c: Canvas) {
        if (GameSettings.layoutMode) drawLayout(c)
        else if (open) drawPanel(c)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (GameSettings.layoutMode) return layoutTouch(e)
        if (open) return panelTouch(e)
        return false      // closed: the game gets every touch
    }
}
