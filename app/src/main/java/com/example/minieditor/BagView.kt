package com.example.minieditor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View

/**
 * The backpack screen, drawn like the PUBG bag: weapon slots, ammo, grenades and medkits, and a weight bar.
 * The script sends the data as text lines (camera.bagText). A tap on a weapon or the medkit is sent back (input.bagTap).
 * Below the medkits: flash grenades and painkillers (with the boost), and the three pieces of armor (helmet, vest, boots) with their durability.
 * The bottom row shows the six gun attachments: tap one to put it on or take it off the gun in your hands, DROP puts it on the ground.
 * Touches outside the panel go through to the game.
 */
class BagView(ctx: Context, private val onTap: (String) -> Unit) : View(ctx) {
    private var raw = ""
    private val rows = ArrayList<List<String>>()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
    private val rect = RectF()
    private var scale = 1f
    private var ox = 0f
    private var oy = 0f
    private var downKey: String? = null

    // the layout is made in a 150 x 168 box and scaled to the screen
    private fun weaponR(i: Int) = RectF(6f + i * 45f, 24f, 6f + i * 45f + 42f, 46f)
    private fun dropR(i: Int): RectF { val w = weaponR(i); return RectF(w.left + 25f, w.top + 15f, w.right - 2f, w.top + 21.5f) }
    private val filled = BooleanArray(3)
    private fun ammoDropR(i: Int): RectF { val x = 6f + i * 34.5f; return RectF(x + 18.5f, 56.8f, x + 31f, 62.2f) }
    private val gDropR = RectF(51f, 80.5f, 72.5f, 86.5f)
    private val mDropR = RectF(121f, 80.5f, 142.5f, 86.5f)
    private val medR = RectF(76f, 79f, 144f, 95f)
    private val grenR = RectF(6f, 79f, 74f, 95f)
    private val closeR = RectF(136f, 3f, 147f, 14f)
    // flash grenades and painkillers (the second row of items), then the armor
    private val flashR = RectF(6f, 98f, 74f, 114f)
    private val painR = RectF(76f, 98f, 144f, 114f)
    private val fDropR = RectF(51f, 99.5f, 72.5f, 105.5f)
    private val pDropR = RectF(121f, 99.5f, 142.5f, 105.5f)
    private fun armR(i: Int) = RectF(6f + i * 47f, 124f, 6f + i * 47f + 45f, 138f)
    private fun armDropR(i: Int): RectF { val a = armR(i); return RectF(a.left + 25f, a.top + 1.5f, a.right - 2f, a.top + 7f) }
    private val armHas = BooleanArray(3)
    private fun attR(i: Int) = RectF(6f + i * 23.5f, 148.5f, 6f + i * 23.5f + 22f, 159f)
    private fun attDropR(i: Int): RectF { val a = attR(i); return RectF(a.left, a.bottom + 0.8f, a.right, a.bottom + 6.8f) }

    fun setData(text: String) {
        if (text == raw) return
        raw = text
        rows.clear()
        for (line in text.split("\n")) if (line.isNotEmpty()) rows.add(line.split("|"))
        java.util.Arrays.fill(filled, false)
        java.util.Arrays.fill(armHas, false)
        var ai = 0
        for (r in rows) if (r[0] == "R") { if (ai < 3) armHas[ai] = (r.getOrNull(2)?.toIntOrNull() ?: 0) > 0 && (r.getOrNull(3)?.toIntOrNull() ?: 0) > 0; ai++ }
        var wi = 0
        for (r in rows) if (r[0] == "W" || r[0] == "E") { if (wi < 3) filled[wi] = r[0] == "W"; wi++ }
        invalidate()
    }

    private fun measure() {
        val w = width.toFloat()
        val h = height.toFloat()
        val pw = if (isCrate()) crateW() else 260f
        val ph = if (isCrate()) 168f else 150f
        scale = minOf(w * 0.94f / pw, h * 0.9f / ph)
        ox = if (isCrate()) (w - pw * scale) / 2f else w - pw * scale - w * 0.02f
        oy = (h - ph * scale) / 2f
    }

    /** What can be tapped in the backpack: filled while it is drawn, the small DROP tags first. */
    private val hits = ArrayList<Pair<String, RectF>>()

    /** What can be dragged. kind: 0 = item in the list, 1 = gun, 2 = armor you wear. */
    private class Drag(val r: RectF, val dropKey: String, val useKey: String, val label: String, val kind: Int)
    private val drags = ArrayList<Drag>()
    private var held: Drag? = null
    private var dragging = false
    private var downX = 0f
    private var downY = 0f
    private var dragX = 0f
    private var dragY = 0f
    private val guns = ArrayList<Pair<Int, RectF>>()

    /** What happens when the dragged thing is let go at (x, y); null = nothing, it goes back. */
    private fun dragResult(d: Drag, x: Float, y: Float): String? {
        val outside = x < 0f || y < 0f || x > 260f || y > 150f
        return when (d.kind) {
            0 -> {
                val gun = guns.firstOrNull { it.second.contains(x, y) }
                if (d.useKey.startsWith("t") && gun != null) "g" + gun.first + d.useKey.substring(1) else if (outside || x < 150f) d.dropKey else null
            }
            3 -> if (outside || x > 152f || x < 35f) d.dropKey else null
            1 -> if (outside || x < 35f) d.dropKey else null
            else -> if (outside || x > 152f) d.dropKey else null
        }
    }

    private fun hitKey(x: Float, y: Float): String? {
        if (closeR.contains(x, y)) return "close"
        if (isCrate()) {
            if (colsR.contains(x, y)) return "cols"
            val items = rows.filter { it[0] == "I" }
            for ((i, r) in items.withIndex()) if (crateR(i).contains(x, y)) return "k" + r.getOrElse(1) { "" }
            return null
        }
        return hits.firstOrNull { it.second.contains(x, y) }?.first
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

    private fun num(s: List<String>, i: Int): Int = s.getOrNull(i)?.toIntOrNull() ?: 0

    /** The loot window has 2 or 3 columns; the button beside the X switches. */
    private var cols = 2
    private val colsR = RectF()
    private fun crateW() = 8f + cols * 71f

    private fun isCrate() = rows.firstOrNull()?.get(0) == "K"
    private fun crateR(i: Int): RectF { val x = 5f + (i % cols) * 71f; val y = 19f + (i / cols) * 20f; return RectF(x, y, x + 69f, y + 18.5f) }

    /** The crate window: two columns, tap an item to take it. */
    private fun drawCrate(c: Canvas) {
        val items = rows.filter { it[0] == "I" }
        rect.set(0f, 0f, crateW(), 22f + ((items.size + cols - 1) / cols) * 20f)
        box(c, rect, 0xCC15181C.toInt(), 0xFF3A424C.toInt(), 0.6f)
        val title = rows[0].getOrElse(1) { "" }
        text(c, if (title.startsWith("*")) title.drop(1) else "$title's Crate", 6f, 12f, 6f, 0xFFFFFFFF.toInt())
        closeR.set(crateW() - 14f, 3f, crateW() - 3f, 14f)
        box(c, closeR, 0xFF2A323B.toInt(), 0xFF566270.toInt(), 0.5f)
        text(c, "X", (closeR.left + closeR.right) / 2f, closeR.bottom - 3f, 6f, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
        colsR.set(crateW() - 52f, 3f, crateW() - 17f, 14f)
        box(c, colsR, 0xFF2A323B.toInt(), 0xFF566270.toInt(), 0.5f)
        text(c, "${5 - cols}-Column", colsR.centerX(), colsR.bottom - 3f, 5f, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
        for ((i, r) in items.withIndex()) {
            val b = crateR(i)
            val key = r.getOrElse(1) { "" }
            val yellow = r.getOrElse(4) { "1" } == "1"      // yellow: room for it, grey: full
            box(c, b, if (yellow) 0xFFF2B722.toInt() else 0xFF8D9298.toInt(), 0, 0f)
            text(c, r.getOrElse(2) { "" }, b.left + 4f, b.top + 7.5f, 5f, 0xFF111111.toInt())
            text(c, r.getOrElse(3) { "" }, b.right - 3f, b.bottom - 3f, 5.5f, 0xFF111111.toInt(), Paint.Align.RIGHT)
        }
    }

    override fun onDraw(c: Canvas) {
        measure()
        c.save()
        c.translate(ox, oy)
        c.scale(scale, scale)
        if (isCrate()) {
            drawCrate(c)
            c.restore()
            return
        }
        drawBag(c)
        val d = held
        if (d != null && dragging) {
            val goes = dragResult(d, dragX, dragY)
            val b = RectF(dragX - 28f, dragY - 10f, dragX + 28f, dragY + 8f)
            box(c, b, if (goes == null) 0xCCD6D9DC.toInt() else if (goes == d.dropKey) 0xEEFF8A80.toInt() else 0xEEF2B722.toInt(), 0, 0f)
            text(c, d.label, b.centerX(), b.top + 7f, 4.6f, 0xFF111111.toInt(), Paint.Align.CENTER)
            val hint = if (goes == null) "" else if (goes.startsWith("h")) "let go: TAKE OFF" else if (goes == d.dropKey) "let go: DROP" else "let go: PUT ON GUN"
            text(c, hint, b.centerX(), b.top + 14.5f, 4.4f, 0xFF111111.toInt(), Paint.Align.CENTER)
        }
        c.restore()
    }

    private fun drop(c: Canvas, key: String, x: Float, y: Float) {
        val r = RectF(x, y, x + 15f, y + 7f)
        box(c, r, 0xFF4A2222.toInt(), 0, 0f)
        text(c, "DROP", r.centerX(), r.bottom - 1.8f, 3.6f, 0xFFFF8A80.toInt(), Paint.Align.CENTER)
        hits.add(0, key to r)
    }

    /** Like PUBG: what you wear at the left, the guns in the middle, the bag's list at the right. */
    private fun drawBag(c: Canvas) {
        hits.clear()
        drags.clear()
        guns.clear()
        val white = 0xFFFFFFFF.toInt()
        val grey = 0xFF9AA4B0.toInt()
        val yellow = 0xFFF2B722.toInt()
        rect.set(0f, 0f, 260f, 150f)
        box(c, rect, 0xE615181C.toInt(), 0, 0f)

        // helmet, vest, boots
        var ri = 0
        for (r in rows) {
            if (r[0] != "R" || ri > 2) continue
            val b = RectF(3f, 14f + ri * 34f, 33f, 45f + ri * 34f)
            val lvl = num(r, 2)
            val worn = lvl in 1..3 && num(r, 3) > 0
            box(c, b, 0xFF20252B.toInt(), 0xFF3A424C.toInt(), 0.5f)
            text(c, r.getOrElse(1) { "" }.uppercase(), b.left + 2f, b.top + 6f, 4f, if (worn) white else grey)
            if (worn) {
                text(c, "lv $lvl", b.left + 2f, b.top + 13f, 5f, yellow)
                val k = (num(r, 3).toFloat() / maxOf(1, num(r, 4))).coerceIn(0f, 1f)
                rect.set(b.left + 2f, b.top + 16f, b.left + 2f + 26f * k, b.top + 18f)
                box(c, rect, white, 0, 0f)
                drop(c, "dr" + (ri + 1), b.left + 7f, b.bottom - 9f)
                drags.add(Drag(b, "dr" + (ri + 1), "", r.getOrElse(1) { "" }, 2))
            }
            ri++
        }

        // the three guns
        var slot = 0
        for (r in rows) {
            if ((r[0] != "W" && r[0] != "E") || slot > 2) continue
            val b = RectF(37f, 3f + slot * 49f, 150f, 50f + slot * 49f)
            val active = r[0] == "W" && r.getOrNull(5) == "1"
            box(c, b, 0xFF20252B.toInt(), if (active) yellow else 0xFF3A424C.toInt(), if (active) 1f else 0.5f)
            if (r[0] == "W") {
                text(c, r.getOrElse(1) { "" }, b.left + 4f, b.top + 9f, 6.5f, white)
                text(c, r.getOrElse(4) { "" } + "  " + num(r, 2) + "/" + num(r, 3), b.right - 4f, b.top + 9f, 5f, grey, Paint.Align.RIGHT)
                // the gun itself
                p.style = Paint.Style.FILL
                p.color = if (active) white else grey
                for (a in GUN_SHAPES[r.getOrElse(6) { "" }].orEmpty()) {
                    val shape = android.graphics.Path()
                    shape.moveTo(b.left + 24f + a[0] * 0.66f, b.top + 13f + a[1] * 0.66f)
                    for (n in 2 until a.size step 2) shape.lineTo(b.left + 24f + a[n] * 0.66f, b.top + 13f + a[n + 1] * 0.66f)
                    shape.close()
                    c.drawPath(shape, p)
                }
                // its places for attachments: muzzle, grip, magazine, scope
                val on = r.getOrElse(7) { "" }
                val fit = r.getOrElse(8) { "" }
                val places = listOf("Muzzle" to "4", "Grip" to "6", "Mag" to "5", "Scope" to "123")
                for ((j, place) in places.withIndex()) {
                    if (fit.none { it in place.second }) continue
                    val a = RectF(b.left + 3f + j * 22f, b.bottom - 12f, b.left + 24f + j * 22f, b.bottom - 2f)
                    val k = on.firstOrNull { it in place.second }
                    box(c, a, if (k != null) 0xFF5A4A18.toInt() else 0xFF15181C.toInt(), 0xFF566270.toInt(), 0.4f)
                    val word = if (k == null) place.first else listOf("DOT", "2X", "4X", "SUPP", "MAG+", "GRIP")[k - '1']
                    text(c, word, a.centerX(), a.bottom - 3f, 4f, if (k != null) white else grey, Paint.Align.CENTER)
                    if (k != null) {
                        val key = "h" + (slot + 1) + k
                        hits.add(0, key to a)
                        drags.add(0, Drag(a, key, "", word, 3))
                    }
                }
                guns.add(slot + 1 to b)
                drop(c, "d" + (slot + 1), b.right - 19f, b.bottom - 10f)
                hits.add("w" + (slot + 1) to b)
                drags.add(Drag(b, "d" + (slot + 1), "", r.getOrElse(1) { "" }, 1))
            } else text(c, "EMPTY", b.centerX(), b.centerY() + 2f, 5f, grey, Paint.Align.CENTER)
            slot++
        }

        // the list: [name, count, tap key, drop key]
        val items = ArrayList<Array<String>>()
        var ai = 0
        var ti = 0
        var used = 0
        var total = 200
        for (r in rows) when (r[0]) {
            "A" -> { ai++; if (num(r, 2) > 0) items.add(arrayOf(r.getOrElse(1) { "" }, "" + num(r, 2), "", "da$ai")) }
            "G" -> if (num(r, 1) > 0) items.add(arrayOf("Frag Grenade", "" + num(r, 1), "", "dgren"))
            "F" -> if (num(r, 1) > 0) items.add(arrayOf("Flash Grenade", "" + num(r, 1), "", "dflash"))
            "M" -> if (num(r, 1) > 0) items.add(arrayOf("Medkit", "" + num(r, 1), "med", "dmed"))
            "P" -> if (num(r, 1) > 0) items.add(arrayOf("Painkiller", "" + num(r, 1), "pain", "dpain"))
            "T" -> {
                ti++
                val on = r.getOrNull(2) == "1"
                if (on || num(r, 3) > 0) items.add(arrayOf(r.getOrElse(1) { "" }, if (on) "ON" else "" + num(r, 3), "t$ti", "x$ti"))
            }
            "C" -> { used = num(r, 1); total = num(r, 2) }
        }
        text(c, "Backpack $used/$total", 154f, 10f, 6f, white)
        box(c, closeR.apply { set(246f, 2f, 257f, 13f) }, 0xFF2A323B.toInt(), 0, 0f)
        text(c, "X", closeR.centerX(), closeR.bottom - 3f, 6f, white, Paint.Align.CENTER)
        for ((i, it) in items.take(14).withIndex()) {
            val x = 154f + (i % 2) * 52f
            val y = 16f + (i / 2) * 19f
            val b = RectF(x, y, x + 51f, y + 18f)
            box(c, b, 0xFFD6D9DC.toInt(), 0, 0f)
            text(c, it[0], x + 2f, y + 7f, 4.6f, 0xFF111111.toInt())
            text(c, it[1], x + 2f, y + 15.5f, 6f, 0xFF111111.toInt())
            drop(c, it[3], b.right - 17f, b.bottom - 9f)
            if (it[2].isNotEmpty()) hits.add(it[2] to b)
            drags.add(Drag(b, it[3], it[2], it[0], 0))
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        measure()
        val lx = (e.x - ox) / scale
        val ly = (e.y - oy) / scale
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (lx < 0f || ly < 0f || lx > (if (isCrate()) crateW() else 260f) || ly > (if (isCrate()) 168f else 150f)) return false   // outside the panel: the game gets the touch
                downKey = hitKey(lx, ly)
                downX = lx
                downY = ly
                dragging = false
                held = if (isCrate()) null else drags.firstOrNull { it.r.contains(lx, ly) }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (held != null && (dragging || kotlin.math.hypot(lx - downX, ly - downY) > 6f)) {
                    dragging = true
                    dragX = lx
                    dragY = ly
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val d = downKey
                downKey = null
                val h = held
                held = null
                if (h != null && dragging) {
                    dragResult(h, lx, ly)?.let { onTap(it) }
                    invalidate()
                } else if (d != null && d == hitKey(lx, ly)) {
                    if (d == "cols") { cols = 5 - cols; invalidate() } else onTap(d)
                }
                dragging = false
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                held = null
                dragging = false
                invalidate()
                downKey = null
                return true
            }
        }
        return true
    }
}
