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
        scale = minOf(w * 0.9f / 150f, h * 0.88f / 168f)
        ox = (w - 150f * scale) / 2f
        oy = (h - 168f * scale) / 2f
    }

    private fun hitKey(x: Float, y: Float): String? {
        if (closeR.contains(x, y)) return "close"
        if (isCrate()) {
            val items = rows.filter { it[0] == "I" }
            for ((i, r) in items.withIndex()) if (crateR(i).contains(x, y)) return "k" + r.getOrElse(1) { "" }
            return null
        }
        for (i in 0 until 3) if (filled[i] && dropR(i).contains(x, y)) return "d" + (i + 1)
        for (i in 0 until 3) if (weaponR(i).contains(x, y)) return "w" + (i + 1)
        for (i in 0 until 4) if (ammoDropR(i).contains(x, y)) return "da" + (i + 1)
        if (gDropR.contains(x, y)) return "dgren"
        if (mDropR.contains(x, y)) return "dmed"
        if (fDropR.contains(x, y)) return "dflash"
        if (pDropR.contains(x, y)) return "dpain"
        for (i in 0 until 3) if (armHas[i] && armDropR(i).contains(x, y)) return "dr" + (i + 1)
        if (painR.contains(x, y)) return "pain"
        if (medR.contains(x, y)) return "med"
        for (i in 0 until 6) if (attDropR(i).contains(x, y)) return "x" + (i + 1)
        for (i in 0 until 6) if (attR(i).contains(x, y)) return "t" + (i + 1)
        return null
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

    private fun isCrate() = rows.firstOrNull()?.get(0) == "K"
    private fun crateR(i: Int): RectF { val x = 5f + (i % 2) * 71f; val y = 19f + (i / 2) * 20f; return RectF(x, y, x + 69f, y + 18.5f) }

    /** The crate window: two columns, tap an item to take it. */
    private fun drawCrate(c: Canvas) {
        val items = rows.filter { it[0] == "I" }
        rect.set(0f, 0f, 150f, 22f + ((items.size + 1) / 2) * 20f)
        box(c, rect, 0xCC15181C.toInt(), 0xFF3A424C.toInt(), 0.6f)
        text(c, rows[0].getOrElse(1) { "" } + "'s Crate", 6f, 12f, 6f, 0xFFFFFFFF.toInt())
        box(c, closeR, 0xFF2A323B.toInt(), 0xFF566270.toInt(), 0.5f)
        text(c, "X", (closeR.left + closeR.right) / 2f, closeR.bottom - 3f, 6f, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
        for ((i, r) in items.withIndex()) {
            val b = crateR(i)
            val key = r.getOrElse(1) { "" }
            val yellow = key.startsWith("a") && key != "att" || key == "gren" || key == "flash"
            box(c, b, if (yellow) 0xFFF2B722.toInt() else 0xFFD6D9DC.toInt(), 0, 0f)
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
        rect.set(0f, 0f, 150f, 168f)
        box(c, rect, 0xEE0E1217.toInt(), 0xFF3A424C.toInt(), 0.6f)
        text(c, "BACKPACK", 6f, 12f, 6.5f, 0xFFFFFFFF.toInt())

        var used = 0
        var total = 200
        for (r in rows) if (r[0] == "C") { used = num(r, 1); total = maxOf(1, num(r, 2)) }
        // weight bar
        rect.set(60f, 6.5f, 112f, 10.5f)
        box(c, rect, 0xFF1E252D.toInt(), 0, 0f)
        val k = (used.toFloat() / total).coerceIn(0f, 1f)
        rect.set(60f, 6.5f, 60f + 52f * k, 10.5f)
        box(c, rect, if (k > 0.85f) 0xFFE05A3A.toInt() else 0xFFF5A623.toInt(), 0, 0f)
        text(c, "$used / $total", 115f, 10.8f, 4f, 0xFFDDE3EA.toInt())
        // close button
        box(c, closeR, 0xFF2A323B.toInt(), 0xFF566270.toInt(), 0.5f)
        text(c, "X", (closeR.left + closeR.right) / 2f, closeR.bottom - 3f, 6f, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)

        // weapons
        text(c, "WEAPONS", 6f, 21.5f, 3.6f, 0xFF9AA4B0.toInt())
        var slot = 0
        for (r in rows) {
            if (r[0] != "W" && r[0] != "E") continue
            if (slot > 2) break
            val wr = weaponR(slot)
            if (r[0] == "W") {
                val active = r.getOrNull(5) == "1"
                box(c, wr, if (active) 0xFF2A2418.toInt() else 0xFF1E252D.toInt(), if (active) 0xFFF5A623.toInt() else 0xFF3A424C.toInt(), if (active) 1.2f else 0.5f)
                text(c, "${slot + 1}", wr.left + 3f, wr.top + 6f, 4.2f, 0xFF9AA4B0.toInt())
                if (active) text(c, "IN HANDS", wr.right - 3f, wr.top + 6f, 3.2f, 0xFFF5A623.toInt(), Paint.Align.RIGHT)
                text(c, r.getOrElse(1) { "" }, wr.left + 4f, wr.top + 14f, 6f, 0xFFFFFFFF.toInt())
                text(c, "${num(r, 2)} / ${num(r, 3)}", wr.left + 4f, wr.top + 20.5f, 4.4f, 0xFFDDE3EA.toInt())
                text(c, r.getOrElse(4) { "" }, wr.right - 3f, wr.top + 12.5f, 3.4f, 0xFF9AA4B0.toInt(), Paint.Align.RIGHT)
                val dr = dropR(slot)
                box(c, dr, 0xFF3A1E1E.toInt(), 0xFFD9453A.toInt(), 0.5f)
                text(c, "DROP", (dr.left + dr.right) / 2f, dr.bottom - 1.6f, 3.6f, 0xFFFF8A80.toInt(), Paint.Align.CENTER)
            } else {
                box(c, wr, 0xFF161B21.toInt(), 0xFF2A323B.toInt(), 0.5f)
                text(c, "EMPTY", (wr.left + wr.right) / 2f, (wr.top + wr.bottom) / 2f + 1.5f, 4.2f, 0xFF566270.toInt(), Paint.Align.CENTER)
            }
            slot++
        }
        while (slot < 3) {
            val wr = weaponR(slot)
            box(c, wr, 0xFF161B21.toInt(), 0xFF2A323B.toInt(), 0.5f)
            text(c, "EMPTY", (wr.left + wr.right) / 2f, (wr.top + wr.bottom) / 2f + 1.5f, 4.2f, 0xFF566270.toInt(), Paint.Align.CENTER)
            slot++
        }

        // ammo
        text(c, "AMMO", 6f, 53f, 3.6f, 0xFF9AA4B0.toInt())
        var ai = 0
        for (r in rows) {
            if (r[0] != "A" || ai > 3) continue
            val x = 6f + ai * 34.5f
            rect.set(x, 56f, x + 32f, 70f)
            box(c, rect, 0xFF1E252D.toInt(), 0xFF3A424C.toInt(), 0.5f)
            val col = (0xFF000000.toInt()) or (r.getOrElse(4) { "888888" }.toLongOrNull(16)?.toInt() ?: 0x888888)
            rect.set(x, 56f, x + 2.6f, 70f)
            box(c, rect, col, 0, 0f)
            text(c, r.getOrElse(1) { "" }, x + 5f, 62f, 4.4f, 0xFFFFFFFF.toInt())
            text(c, "${num(r, 2)}", x + 5f, 68.2f, 5.6f, col)
            text(c, "/${num(r, 3)}", x + 30f, 68.2f, 3f, 0xFF7A8592.toInt(), Paint.Align.RIGHT)
            val ad = ammoDropR(ai)
            box(c, ad, 0xFF3A1E1E.toInt(), 0xFFD9453A.toInt(), 0.4f)
            text(c, "DROP", (ad.left + ad.right) / 2f, ad.bottom - 1.4f, 3.2f, 0xFFFF8A80.toInt(), Paint.Align.CENTER)
            ai++
        }

        // items
        text(c, "ITEMS", 6f, 76f, 3.6f, 0xFF9AA4B0.toInt())
        var gn = 0; var gm = 5; var mn = 0; var mm = 4
        for (r in rows) {
            if (r[0] == "G") { gn = num(r, 1); gm = num(r, 2) }
            if (r[0] == "M") { mn = num(r, 1); mm = num(r, 2) }
        }
        box(c, grenR, 0xFF1E252D.toInt(), 0xFF3A424C.toInt(), 0.5f)
        p.style = Paint.Style.FILL
        p.color = 0xFF4E7A33.toInt()
        c.drawCircle(grenR.left + 8f, (grenR.top + grenR.bottom) / 2f, 4.5f, p)
        text(c, "GRENADES", grenR.left + 16f, grenR.top + 7f, 4.4f, 0xFFFFFFFF.toInt())
        text(c, "$gn / $gm", grenR.left + 16f, grenR.top + 13.5f, 5f, 0xFFDDE3EA.toInt())
        box(c, gDropR, 0xFF3A1E1E.toInt(), 0xFFD9453A.toInt(), 0.4f)
        text(c, "DROP", (gDropR.left + gDropR.right) / 2f, gDropR.bottom - 1.5f, 3.4f, 0xFFFF8A80.toInt(), Paint.Align.CENTER)
        val medOn = mn > 0
        box(c, medR, 0xFF1E252D.toInt(), if (medOn) 0xFFD9453A.toInt() else 0xFF3A424C.toInt(), if (medOn) 0.9f else 0.5f)
        p.style = Paint.Style.FILL
        p.color = 0xFFE23B3B.toInt()
        val my = (medR.top + medR.bottom) / 2f
        c.drawRect(medR.left + 3.5f, my - 1.3f, medR.left + 12.5f, my + 1.3f, p)
        c.drawRect(medR.left + 6.7f, my - 4.5f, medR.left + 9.3f, my + 4.5f, p)
        text(c, "MEDKITS", medR.left + 16f, medR.top + 7f, 4.4f, 0xFFFFFFFF.toInt())
        text(c, "$mn / $mm", medR.left + 16f, medR.top + 13.5f, 5f, 0xFFDDE3EA.toInt())
        if (medOn) text(c, "TAP TO USE", medR.right - 3f, medR.top + 13.5f, 3.4f, 0xFFD9453A.toInt(), Paint.Align.RIGHT)
        box(c, mDropR, 0xFF3A1E1E.toInt(), 0xFFD9453A.toInt(), 0.4f)
        text(c, "DROP", (mDropR.left + mDropR.right) / 2f, mDropR.bottom - 1.5f, 3.4f, 0xFFFF8A80.toInt(), Paint.Align.CENTER)
        // flash grenades (F|count|max) and painkillers (P|count|max|boost|1 = taking one now)
        var fn = 0; var fm = 5; var pn = 0; var pm = 4; var pb = 0; var pu = false
        for (r in rows) {
            if (r[0] == "F") { fn = num(r, 1); fm = num(r, 2) }
            if (r[0] == "P") { pn = num(r, 1); pm = num(r, 2); pb = num(r, 3); pu = r.getOrNull(4) == "1" }
        }
        box(c, flashR, 0xFF1E252D.toInt(), 0xFF3A424C.toInt(), 0.5f)
        p.style = Paint.Style.FILL
        p.color = 0xFFF2EBB0.toInt()
        c.drawCircle(flashR.left + 8f, (flashR.top + flashR.bottom) / 2f, 4.5f, p)
        text(c, "FLASH", flashR.left + 16f, flashR.top + 7f, 4.4f, 0xFFFFFFFF.toInt())
        text(c, "$fn / $fm", flashR.left + 16f, flashR.top + 13.5f, 5f, 0xFFDDE3EA.toInt())
        box(c, fDropR, 0xFF3A1E1E.toInt(), 0xFFD9453A.toInt(), 0.4f)
        text(c, "DROP", (fDropR.left + fDropR.right) / 2f, fDropR.bottom - 1.5f, 3.4f, 0xFFFF8A80.toInt(), Paint.Align.CENTER)
        val painOn = pn > 0
        box(c, painR, 0xFF1E252D.toInt(), if (pu) 0xFFF5A623.toInt() else if (painOn) 0xFF3DA5F5.toInt() else 0xFF3A424C.toInt(), if (painOn || pu) 0.9f else 0.5f)
        p.style = Paint.Style.FILL
        p.color = 0xFF3DA5F5.toInt()
        val py = (painR.top + painR.bottom) / 2f
        c.drawRoundRect(painR.left + 3.5f, py - 2.2f, painR.left + 12.5f, py + 2.2f, 2.2f, 2.2f, p)
        text(c, if (pu) "TAKING..." else "PAINKILLERS", painR.left + 16f, painR.top + 7f, 4.4f, 0xFFFFFFFF.toInt())
        text(c, "$pn / $pm   BOOST $pb", painR.left + 16f, painR.top + 13.5f, 4.2f, 0xFFDDE3EA.toInt())
        box(c, pDropR, 0xFF3A1E1E.toInt(), 0xFFD9453A.toInt(), 0.4f)
        text(c, "DROP", (pDropR.left + pDropR.right) / 2f, pDropR.bottom - 1.5f, 3.4f, 0xFFFF8A80.toInt(), Paint.Align.CENTER)
        // the armor: R|kind|level|durability|full durability (level 0 = none)
        text(c, "ARMOR (tap DROP to take it off)", 6f, 121.5f, 3.6f, 0xFF9AA4B0.toInt())
        val lvCol = intArrayOf(0xFF9FB09A.toInt(), 0xFF4A90F2.toInt(), 0xFFB06BFF.toInt())
        var ri = 0
        for (r in rows) {
            if (r[0] != "R" || ri > 2) continue
            val ar = armR(ri)
            val lvl = num(r, 2)
            val dur = num(r, 3)
            val mx = maxOf(1, num(r, 4))
            val worn = lvl in 1..3 && dur > 0
            val col = if (worn) lvCol[lvl - 1] else 0xFF3A424C.toInt()
            box(c, ar, 0xFF1E252D.toInt(), col, if (worn) 1f else 0.5f)
            text(c, r.getOrElse(1) { "" }.uppercase(), ar.left + 3f, ar.top + 5.2f, 4f, 0xFFFFFFFF.toInt())
            text(c, if (worn) "L$lvl   $dur / $mx" else if (lvl in 1..3) "BROKEN" else "NONE", ar.left + 3f, ar.top + 10.2f, 3.6f, if (worn) col else 0xFF6A7580.toInt())
            if (worn) {
                rect.set(ar.left + 3f, ar.bottom - 3.2f, ar.right - 3f, ar.bottom - 1.4f)
                box(c, rect, 0xFF161B21.toInt(), 0, 0f)
                val k2 = (dur.toFloat() / mx).coerceIn(0f, 1f)
                rect.set(ar.left + 3f, ar.bottom - 3.2f, ar.left + 3f + (ar.width() - 6f) * k2, ar.bottom - 1.4f)
                box(c, rect, if (k2 > 0.5f) 0xFF5DBB63.toInt() else if (k2 > 0.25f) 0xFFF5A623.toInt() else 0xFFE05A3A.toInt(), 0, 0f)
                val dr = armDropR(ri)
                box(c, dr, 0xFF3A1E1E.toInt(), 0xFFD9453A.toInt(), 0.4f)
                text(c, "DROP", (dr.left + dr.right) / 2f, dr.bottom - 1.3f, 3.2f, 0xFFFF8A80.toInt(), Paint.Align.CENTER)
            }
            ri++
        }
        // the gun attachments: T|kind|short name|1 = on the gun in your hands|how many in the bag|1 = it fits this gun|colour
        text(c, "ATTACHMENTS (gun in hands)", 6f, 146f, 3.6f, 0xFF9AA4B0.toInt())
        var ti = 0
        for (r in rows) {
            if (r[0] != "T" || ti > 5) continue
            val ar = attR(ti)
            val on = r.getOrNull(2) == "1"
            val have = num(r, 3)
            val fits = r.getOrNull(4) == "1"
            val col = (0xFF000000.toInt()) or (r.getOrElse(5) { "888888" }.toLongOrNull(16)?.toInt() ?: 0x888888)
            val usable = on || (have > 0 && fits)
            box(c, ar, if (on) 0xFF2A2418.toInt() else 0xFF1E252D.toInt(), if (on) 0xFFF5A623.toInt() else if (usable) 0xFF8A96A3.toInt() else 0xFF3A424C.toInt(), if (on) 1f else 0.5f)
            rect.set(ar.left, ar.top, ar.left + 2.2f, ar.bottom)
            box(c, rect, col, 0, 0f)
            text(c, r.getOrElse(1) { "" }, ar.left + 4f, ar.top + 4.6f, 3.8f, if (usable) 0xFFFFFFFF.toInt() else 0xFF6A7580.toInt())
            val st = if (on) "ON" else if (have > 0) "x$have" else "-"
            text(c, st, ar.left + 4f, ar.top + 9.2f, 3.6f, if (on) 0xFFF5A623.toInt() else 0xFFDDE3EA.toInt())
            val dr = attDropR(ti)
            box(c, dr, 0xFF3A1E1E.toInt(), 0xFFD9453A.toInt(), 0.4f)
            text(c, "DROP", (dr.left + dr.right) / 2f, dr.bottom - 1.3f, 3.2f, 0xFFFF8A80.toInt(), Paint.Align.CENTER)
            ti++
        }
        c.restore()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        measure()
        val lx = (e.x - ox) / scale
        val ly = (e.y - oy) / scale
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (lx < 0f || ly < 0f || lx > 150f || ly > 168f) return false   // outside the panel: the game gets the touch
                downKey = hitKey(lx, ly)
                return true
            }
            MotionEvent.ACTION_UP -> {
                val d = downKey
                downKey = null
                if (d != null && d == hitKey(lx, ly)) onTap(d)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                downKey = null
                return true
            }
        }
        return true
    }
}
