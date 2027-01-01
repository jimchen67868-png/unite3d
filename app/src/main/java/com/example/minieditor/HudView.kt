package com.example.minieditor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import org.luaj.vm2.LuaTable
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
    /** helmet and vest: level (0 = none) and what is left of it, 0 to 100 */
    var helmet = 0
    var helmetDur = 0
    var vest = 0
    var vestDur = 0
    /** how many medkits and grenades (of the chosen kind) you have */
    var meds = 0
    var nades = 0
    private var slotTexts = listOf("", "", "")
    private var cur = 0
    private var guns = listOf("", "")
    private var mode = ""
    private var gunPlaces = ""
    private var pick = ""
    private var list = ""
    private var feed = ""
    var healName = ""
    var nadeName = ""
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
        val nm = t.get("meds").optint(0)
        val nn = t.get("nades").optint(0)
        val hn = t.get("healName").optjstring("")
        val gn = t.get("nadeName").optjstring("")
        if (nm != meds || nn != nades || hn != healName || gn != nadeName) {
            meds = nm; nades = nn; healName = hn; nadeName = gn
            postInvalidateOnAnimation()
        }
        val ns = (1..3).map { t.get("slot$it").optjstring("") }
        val nc = t.get("cur").optint(0)
        val np = t.get("pick").optjstring("")
        val nl = t.get("list").optjstring("")
        val nf = t.get("feed").optjstring("")
        if (ns != slotTexts || nc != cur || np != pick || nl != list || nf != feed) {
            slotTexts = ns; cur = nc; pick = np; list = nl; feed = nf
            postInvalidateOnAnimation()
        }
        val ngun = listOf(t.get("shape1").optjstring(""), t.get("shape2").optjstring(""))
        if (ngun != guns) {
            guns = ngun
            postInvalidateOnAnimation()
        }
        val nmode = t.get("mode").optjstring("")
        if (nmode != mode) {
            mode = nmode
            postInvalidateOnAnimation()
        }
        // the gun boxes follow their buttons: draw again when one was moved in the settings
        val places = listOf("Gun1", "Gun2", "GunMode").joinToString { GameSettings.pos(it)?.joinToString() ?: "" }
        if (places != gunPlaces) {
            gunPlaces = places
            postInvalidateOnAnimation()
        }
        val nhl = t.get("helmet").optint(0)
        val nhd = t.get("helmetDur").optint(0)
        val nvl = t.get("vest").optint(0)
        val nvd = t.get("vestDur").optint(0)
        if (nhl != helmet || nhd != helmetDur || nvl != vest || nvd != vestDur) {
            helmet = nhl; helmetDur = nhd; vest = nvl; vestDur = nvd
            postInvalidateOnAnimation()
        }
        if (nhp != hp || nb != boost || nr != remaining || nk != kills || ng != bag) {
            hp = nhp; boost = nb; remaining = nr; kills = nk; bag = ng
            postInvalidateOnAnimation()
        } else if (hp < 25f && hp > 0f) {
            postInvalidateOnAnimation()      // the bar blinks when the life is low
        }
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

        // the life as a number at the right end of the bar
        text.textAlign = Paint.Align.LEFT
        text.textSize = 15f * u
        text.color = 0xFFFFFFFF.toInt()
        text.setShadowLayer(3f * u, 0f, 0f, 0xFF000000.toInt())
        c.drawText(hp.toInt().coerceAtLeast(0).toString(), left + barW + 10f * u, bottom, text)
        text.clearShadowLayer()

        // the counts above the Heal and Grenade buttons, the two circles right of the life bar
        text.textAlign = Paint.Align.CENTER
        text.textSize = 16f * u
        text.color = 0xFFFFFFFF.toInt()
        text.setShadowLayer(3f * u, 0f, 0f, 0xFF000000.toInt())
        c.drawText("$healName x$meds", width * 0.31f, height * 0.73f, text)
        c.drawText("$nadeName x$nades", width * 0.69f, height * 0.73f, text)
        text.clearShadowLayer()

        // the two gun boxes, each with its own gun; the one in your hands has a yellow frame
        for (i in 0 until 2) {
            // the box goes where the player put the (unseen) button Gun1 or Gun2
            val at = GameSettings.pos("Gun${i + 1}")
            val k = at?.getOrNull(2) ?: 1f
            val cx = width * (at?.let { it[0] / 100f } ?: if (i == 0) 0.46f else 0.54f)
            val cy = height * (at?.let { it[1] / 100f } ?: 0.83f)
            drawGun(c, i, cx - width * 0.038f * k, cy - height * 0.05f * k, width * 0.076f * k, height * 0.10f * k, u * k)
        }
        // the fire mode of the gun in your hands, over the boxes (tap it to change)
        if (mode.isNotEmpty()) {
            val at = GameSettings.pos("GunMode")
            val k = at?.getOrNull(2) ?: 1f
            val cx = width * (at?.let { it[0] / 100f } ?: 0.5f)
            val cy = height * (at?.let { it[1] / 100f } ?: 0.74f)
            fill.color = 0xAA000000.toInt()
            rect.set(cx - width * 0.032f * k, cy - height * 0.025f * k, cx + width * 0.032f * k, cy + height * 0.025f * k)
            c.drawRect(rect, fill)
            label(c, mode, cx, cy + height * 0.013f * k, 17f * u * k, 0xFFFFFFFF.toInt())
        }
        // the list of the ^ arrow, going up from it
        if (pick.isNotEmpty()) {
            val x = width * (if (pick == "H") 0.31f else 0.69f)
            val rows = list.split("\n")
            for ((i, row) in rows.withIndex()) {
                val y = height * 0.68f - (rows.size - 1 - i) * 30f * u
                fill.color = 0x99000000.toInt()
                rect.set(x - 60f * u, y - 21f * u, x + 60f * u, y + 7f * u)
                c.drawRect(rect, fill)
                label(c, row, x, y, 16f * u, if (row.startsWith(">")) 0xFFFFD54F.toInt() else 0xFFFFFFFF.toInt())
            }
        }
        // kill messages at the left
        if (feed.isNotEmpty()) {
            text.textSize = 16f * u
            fill.color = 0x99000000.toInt()
            rect.set(8f * u, height * 0.40f, 28f * u + text.measureText(feed), height * 0.40f + 30f * u)
            c.drawRect(rect, fill)
            text.textAlign = Paint.Align.LEFT
            text.color = 0xFFFFFFFF.toInt()
            c.drawText(feed, 18f * u, height * 0.40f + 21f * u, text)
        }

        // helmet and vest, beside the bag
        drawArmor(c, width * 0.12f, py - 24f * u, u, true, helmet, helmetDur)
        drawArmor(c, width * 0.12f + 52f * u, py - 24f * u, u, false, vest, vestDur)

        // the bag (a small backpack) with the number of things in it
        val bx = width * 0.07f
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

    /** One armor box: the picture, its level, and a bar with what is left of it. Grey when you have none. */
    private fun drawArmor(c: Canvas, x: Float, y: Float, u: Float, isHelmet: Boolean, lvl: Int, dur: Int) {
        fill.color = 0x99000000.toInt()
        rect.set(x, y, x + 46f * u, y + 48f * u)
        c.drawRoundRect(rect, 6f * u, 6f * u, fill)
        fill.color = if (lvl > 0) 0xFFFFFFFF.toInt() else 0x55FFFFFF
        path.reset()
        if (isHelmet) {
            rect.set(x + 9f * u, y + 7f * u, x + 37f * u, y + 37f * u)
            path.arcTo(rect, 180f, 180f)
            path.lineTo(x + 37f * u, y + 31f * u)
            path.lineTo(x + 27f * u, y + 31f * u)
            path.lineTo(x + 24f * u, y + 23f * u)
            path.lineTo(x + 9f * u, y + 23f * u)
        } else {
            path.moveTo(x + 13f * u, y + 6f * u)
            path.lineTo(x + 19f * u, y + 6f * u)
            path.quadTo(x + 23f * u, y + 15f * u, x + 27f * u, y + 6f * u)
            path.lineTo(x + 33f * u, y + 6f * u)
            path.lineTo(x + 33f * u, y + 14f * u)
            path.lineTo(x + 38f * u, y + 18f * u)
            path.lineTo(x + 35f * u, y + 36f * u)
            path.lineTo(x + 11f * u, y + 36f * u)
            path.lineTo(x + 8f * u, y + 18f * u)
            path.lineTo(x + 13f * u, y + 14f * u)
        }
        path.close()
        c.drawPath(path, fill)
        if (lvl <= 0) return
        text.textAlign = Paint.Align.RIGHT
        text.textSize = 14f * u
        text.color = 0xFFFFD54F.toInt()
        text.setShadowLayer(3f * u, 0f, 0f, 0xFF000000.toInt())
        c.drawText(lvl.toString(), x + 43f * u, y + 37f * u, text)
        text.clearShadowLayer()
        fill.color = if (dur > 30) 0xFFFFFFFF.toInt() else 0xFFFF3B30.toInt()
        rect.set(x + 5f * u, y + 41f * u, x + 5f * u + 36f * u * (dur.coerceIn(0, 100) / 100f), y + 45f * u)
        c.drawRect(rect, fill)
    }

    private fun drawGun(c: Canvas, i: Int, x: Float, y: Float, w: Float, h: Float, u: Float) {
        val active = cur == i + 1
        fill.color = 0x88000000.toInt()
        rect.set(x, y, x + w, y + h)
        c.drawRect(rect, fill)
        if (active) {
            fill.color = 0xFFF2B722.toInt()
            val t = 2f * u
            rect.set(x, y, x + w, y + t); c.drawRect(rect, fill)
            rect.set(x, y + h - t, x + w, y + h); c.drawRect(rect, fill)
            rect.set(x, y, x + t, y + h); c.drawRect(rect, fill)
            rect.set(x + w - t, y, x + w, y + h); c.drawRect(rect, fill)
        }
        val parts = gunShape(guns[i])
        val k = w * 0.9f / 100f
        fill.color = if (active) 0xFFFFFFFF.toInt() else 0xFFA8ADB3.toInt()
        for (a in parts) {
            path.reset()
            path.moveTo(x + w * 0.05f + a[0] * k, y + h * 0.1f + a[1] * k)
            for (n in 2 until a.size step 2) path.lineTo(x + w * 0.05f + a[n] * k, y + h * 0.1f + a[n + 1] * k)
            path.close()
            c.drawPath(path, fill)
        }
        // bullets in the gun / in the bag (the text is "name  25/90")
        label(c, slotTexts[i].substringAfterLast("  "), x + w / 2f, y + h - 5f * u, 15f * u, fill.color)
    }

    private fun label(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int) {
        text.textAlign = Paint.Align.CENTER
        text.textSize = size
        text.color = color
        text.setShadowLayer(size / 5f, 0f, 0f, 0xFF000000.toInt())
        c.drawText(s, x, y, text)
        text.clearShadowLayer()
    }
}

/** A gun picture from the game's script: pieces "x,y,x,y..." parted by ";", in a 100 x 30 box. */
internal fun gunShape(s: String): List<FloatArray> = s.split(";").mapNotNull { piece ->
    val n = piece.split(",").mapNotNull { it.trim().toFloatOrNull() }
    if (n.size >= 6 && n.size % 2 == 0) n.toFloatArray() else null
}
