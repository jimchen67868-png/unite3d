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
    /** the weapon in your hands: its name, the bullets in the magazine and the bullets in the bag (gun is empty when you have nothing in your hands) */
    var gun = ""
    var mag = 0
    var reserve = 0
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
        val ngun = t.get("gun").optjstring("")
        val nmag = t.get("mag").optint(0)
        val nres = t.get("reserve").optint(0)
        if (ngun != gun || nmag != mag || nres != reserve) {
            gun = ngun; mag = nmag; reserve = nres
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
