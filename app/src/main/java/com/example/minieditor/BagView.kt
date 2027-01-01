package com.example.minieditor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

/**
 * A panel that the game's script describes, with tap and drag. One line per thing, in the panel's own units:
 *   S|width|height|C or R                  panel size, in the middle or at the right
 *   R|x|y|w|h|color        T|x|y|size|color|L C R|text        P|x|y|scale|color|x,y,x,y...
 *   H|key|x|y|w|h                          a tap there sends key (the first line wins)
 *   D|x|y|w|h|label|targets                can be dragged; targets "key@x,y,w,h=hint;..." (key! = outside the box)
 */
class BagView(ctx: Context, private val onTap: (String) -> Unit) : View(ctx) {
    private var raw = ""
    private var rows = listOf<List<String>>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private var pw = 1f
    private var ph = 1f
    private var scale = 1f
    private var ox = 0f
    private var oy = 0f
    private var down: String? = null
    private var held: List<String>? = null
    private var dragging = false
    private var downX = 0f
    private var downY = 0f
    private var atX = 0f
    private var atY = 0f

    fun setData(text: String) {
        if (text == raw) return
        raw = text
        rows = text.split("\n").map { it.split("|") }
        invalidate()
    }

    private fun n(r: List<String>, i: Int) = r.getOrNull(i)?.toFloatOrNull() ?: 0f
    private fun col(r: List<String>, i: Int) = r.getOrNull(i)?.toLongOrNull(16)?.toInt() ?: -1

    private fun measure() {
        val s = rows.firstOrNull { it[0] == "S" } ?: return
        pw = n(s, 1).coerceAtLeast(1f)
        ph = n(s, 2).coerceAtLeast(1f)
        scale = minOf(width * 0.94f / pw, height * 0.9f / ph)
        ox = if (s.getOrNull(3) == "R") width - pw * scale - width * 0.02f else (width - pw * scale) / 2f
        oy = (height - ph * scale) / 2f
    }

    private fun box(x: Float, y: Float, w: Float, h: Float) = RectF(x, y, x + w, y + h)

    private fun tapAt(x: Float, y: Float) =
        rows.firstOrNull { it[0] == "H" && box(n(it, 2), n(it, 3), n(it, 4), n(it, 5)).contains(x, y) }?.get(1)

    /** where the held thing goes when it is let go at (x, y): key and hint, or null */
    private fun target(d: List<String>, x: Float, y: Float): Pair<String, String>? {
        for (t in d.getOrElse(6) { "" }.split(";")) {
            var key = t.substringBefore("@")
            val v = t.substringAfter("@", "").substringBefore("=").split(",").mapNotNull { it.toFloatOrNull() }
            if (v.size < 4) continue
            val not = key.endsWith("!")
            if (not) key = key.dropLast(1)
            if (box(v[0], v[1], v[2], v[3]).contains(x, y) != not) return key to t.substringAfter("=", "")
        }
        return null
    }

    private fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, align: String) {
        paint.color = color
        paint.textSize = size
        paint.textAlign = when (align) { "C" -> Paint.Align.CENTER; "R" -> Paint.Align.RIGHT; else -> Paint.Align.LEFT }
        c.drawText(s, x, y, paint)
    }

    override fun onDraw(c: Canvas) {
        measure()
        c.save()
        c.translate(ox, oy)
        c.scale(scale, scale)
        for (r in rows) when (r[0]) {
            "R" -> { paint.color = col(r, 5); c.drawRect(box(n(r, 1), n(r, 2), n(r, 3), n(r, 4)), paint) }
            "T" -> text(c, r.getOrElse(6) { "" }, n(r, 1), n(r, 2), n(r, 3), col(r, 4), r.getOrElse(5) { "L" })
            "P" -> {
                paint.color = col(r, 4)
                for (a in gunShape(r.getOrElse(5) { "" })) {
                    val s = n(r, 3)
                    path.reset()
                    path.moveTo(n(r, 1) + a[0] * s, n(r, 2) + a[1] * s)
                    for (i in 2 until a.size step 2) path.lineTo(n(r, 1) + a[i] * s, n(r, 2) + a[i + 1] * s)
                    path.close()
                    c.drawPath(path, paint)
                }
            }
        }
        val d = held
        if (d != null && dragging) {
            val t = target(d, atX, atY)
            paint.color = if (t == null) 0xCCD6D9DC.toInt() else 0xEEF2B722.toInt()
            c.drawRect(box(atX - 28f, atY - 10f, 56f, 18f), paint)
            text(c, d.getOrElse(5) { "" }, atX, atY - 3f, 4.6f, 0xFF111111.toInt(), "C")
            text(c, t?.second ?: "", atX, atY + 4.5f, 4.4f, 0xFF111111.toInt(), "C")
        }
        c.restore()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        measure()
        val x = (e.x - ox) / scale
        val y = (e.y - oy) / scale
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (x < 0f || y < 0f || x > pw || y > ph) return false      // outside the panel: the game gets the touch
                down = tapAt(x, y)
                held = rows.firstOrNull { it[0] == "D" && box(n(it, 1), n(it, 2), n(it, 3), n(it, 4)).contains(x, y) }
                downX = x
                downY = y
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> if (held != null && (dragging || kotlin.math.hypot(x - downX, y - downY) > 6f)) {
                dragging = true
                atX = x
                atY = y
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                val d = held
                if (d != null && dragging) target(d, x, y)?.let { onTap(it.first) }
                else down?.let { if (it == tapAt(x, y)) onTap(it) }
                held = null
                dragging = false
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> {
                held = null
                dragging = false
                invalidate()
            }
        }
        return true
    }
}
