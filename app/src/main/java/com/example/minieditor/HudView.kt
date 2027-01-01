package com.example.minieditor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import org.luaj.vm2.LuaTable

/**
 * Draws what the game's script asks for. The script puts lines into game.hud.ui:
 *   R|anchor|dx|dy|w|h|color|radius          a box
 *   T|anchor|dx|dy|size|color|L or C or R|text
 *   P|anchor|dx|dy|scale|color|x,y,x,y...     a filled shape
 * anchor = "x,y" in percent of the screen, or "@Button:x,y" to follow a button the player moved.
 * dx, dy and sizes are in units of 1/800 of the short side. color = AARRGGBB.
 */
class HudView(ctx: Context) : View(ctx) {
    var bottomPad = 0
    private var ui = ""
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()

    fun sync(t: LuaTable) {
        val n = t.get("ui").optjstring("")
        val moved = n.split("\n").filter { it.contains("|@") }.joinToString { l ->
            GameSettings.pos(l.substringAfter("|@").substringBefore(":"))?.joinToString() ?: ""
        }
        val all = n + "\n#" + moved
        if (all != ui) {
            ui = all
            postInvalidateOnAnimation()
        }
    }

    override fun onDraw(c: Canvas) {
        val u = minOf(width, height) / 800f
        for (line in ui.split("\n")) {
            val f = line.split("|")
            if (f.size < 6) continue
            var k = u
            var spec = f[1]
            var at: FloatArray? = null
            if (spec.startsWith("@")) {
                at = GameSettings.pos(spec.substring(1).substringBefore(":"))
                spec = spec.substringAfter(":")
            }
            val px = at?.get(0) ?: spec.substringBefore(",").toFloatOrNull() ?: continue
            val py = at?.get(1) ?: spec.substringAfter(",").toFloatOrNull() ?: continue
            if (at != null) k = u * (at.getOrNull(2) ?: 1f)
            fun num(i: Int) = f.getOrNull(i)?.toFloatOrNull() ?: 0f
            fun color(i: Int) = f.getOrNull(i)?.toLongOrNull(16)?.toInt() ?: -1
            val x = width * px / 100f + num(2) * k
            val y = height * py / 100f - (if (py >= 95f) bottomPad else 0) + num(3) * k
            paint.style = Paint.Style.FILL
            paint.clearShadowLayer()
            when (f[0]) {
                "R" -> {
                    paint.color = color(6)
                    rect.set(x, y, x + num(4) * k, y + num(5) * k)
                    c.drawRoundRect(rect, num(7) * k, num(7) * k, paint)
                }
                "T" -> {
                    paint.color = color(5)
                    paint.textSize = num(4) * k
                    paint.textAlign = when (f.getOrNull(6)) { "C" -> Paint.Align.CENTER; "R" -> Paint.Align.RIGHT; else -> Paint.Align.LEFT }
                    paint.setShadowLayer(3f * k, 0f, 0f, 0xFF000000.toInt())
                    c.drawText(f.getOrElse(7) { "" }, x, y, paint)
                }
                "P" -> {
                    val pts = gunShape(f.getOrElse(6) { "" })
                    paint.color = color(5)
                    val s = num(4) * k
                    for (a in pts) {
                        path.reset()
                        path.moveTo(x + a[0] * s, y + a[1] * s)
                        for (i in 2 until a.size step 2) path.lineTo(x + a[i] * s, y + a[i + 1] * s)
                        path.close()
                        c.drawPath(path, paint)
                    }
                }
            }
        }
    }
}

/** A gun picture from the game's script: pieces "x,y,x,y..." parted by ";", in a 100 x 30 box. */
internal fun gunShape(s: String): List<FloatArray> = s.split(";").mapNotNull { piece ->
    val n = piece.split(",").mapNotNull { it.trim().toFloatOrNull() }
    if (n.size >= 6 && n.size % 2 == 0) n.toFloatArray() else null
}
