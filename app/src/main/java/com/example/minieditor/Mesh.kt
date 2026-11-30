package com.example.minieditor

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Interleaved vertices: x y z nx ny nz */
class Mesh(data: FloatArray, private val mode: Int, colors: FloatArray? = null) {
    private val buf = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder())
        .asFloatBuffer().also { it.put(data); it.position(0) }
    // a colour (r g b) for every vertex, for models that have them
    private val colBuf = if (colors != null && colors.size == data.size / 2)
        ByteBuffer.allocateDirect(colors.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().also { it.put(colors); it.position(0) } else null
    val count = data.size / 6

    /** Overwrites the vertices in place (same size) - used when terrain is sculpted. */
    fun update(data: FloatArray) {
        buf.position(0)
        buf.put(data)
        buf.position(0)
    }

    fun draw(posLoc: Int, normLoc: Int, first: Int = 0, n: Int = count, colLoc: Int = -1) {
        buf.position(0)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 24, buf)
        GLES20.glEnableVertexAttribArray(posLoc)
        buf.position(3)
        GLES20.glVertexAttribPointer(normLoc, 3, GLES20.GL_FLOAT, false, 24, buf)
        GLES20.glEnableVertexAttribArray(normLoc)
        if (colLoc >= 0) {
            if (colBuf != null) {
                colBuf.position(0)
                GLES20.glVertexAttribPointer(colLoc, 3, GLES20.GL_FLOAT, false, 12, colBuf)
                GLES20.glEnableVertexAttribArray(colLoc)
            } else {
                GLES20.glDisableVertexAttribArray(colLoc)
                GLES20.glVertexAttrib3f(colLoc, 1f, 1f, 1f)   // no colours: the object's own colour only
            }
        }
        GLES20.glDrawArrays(mode, first, n)
    }
}

object Meshes {
    private fun tri(o: ArrayList<Float>, a: FloatArray, b: FloatArray, c: FloatArray, inside: FloatArray) {
        val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
        val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
        var nx = uy * vz - uz * vy
        var ny = uz * vx - ux * vz
        var nz = ux * vy - uy * vx
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        if (len > 0f) { nx /= len; ny /= len; nz /= len }
        val cx = (a[0] + b[0] + c[0]) / 3f - inside[0]
        val cy = (a[1] + b[1] + c[1]) / 3f - inside[1]
        val cz = (a[2] + b[2] + c[2]) / 3f - inside[2]
        if (nx * cx + ny * cy + nz * cz < 0f) { nx = -nx; ny = -ny; nz = -nz }
        for (p in arrayOf(a, b, c)) {
            o.add(p[0]); o.add(p[1]); o.add(p[2]); o.add(nx); o.add(ny); o.add(nz)
        }
    }

    private fun line(o: ArrayList<Float>, x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float) {
        o.addAll(listOf(x1, y1, z1, 0f, 0f, 0f, x2, y2, z2, 0f, 0f, 0f))
    }

    fun cubeData(): FloatArray {
        val o = ArrayList<Float>()
        val c = Array(8) { i ->
            floatArrayOf(
                if ((i and 1) == 0) -0.5f else 0.5f,
                if (((i shr 1) and 1) == 0) -0.5f else 0.5f,
                if (((i shr 2) and 1) == 0) -0.5f else 0.5f
            )
        }
        val origin = floatArrayOf(0f, 0f, 0f)
        val faces = arrayOf(
            intArrayOf(0, 4, 6, 2), intArrayOf(1, 3, 7, 5), intArrayOf(0, 1, 5, 4),
            intArrayOf(2, 6, 7, 3), intArrayOf(0, 2, 3, 1), intArrayOf(4, 5, 7, 6)
        )
        for (f in faces) {
            tri(o, c[f[0]], c[f[1]], c[f[2]], origin)
            tri(o, c[f[0]], c[f[2]], c[f[3]], origin)
        }
        return o.toFloatArray()
    }

    fun pyramidData(): FloatArray {
        val o = ArrayList<Float>()
        val p0 = floatArrayOf(-0.5f, -0.5f, -0.5f)
        val p1 = floatArrayOf(0.5f, -0.5f, -0.5f)
        val p2 = floatArrayOf(0.5f, -0.5f, 0.5f)
        val p3 = floatArrayOf(-0.5f, -0.5f, 0.5f)
        val apex = floatArrayOf(0f, 0.5f, 0f)
        val inside = floatArrayOf(0f, -0.25f, 0f)
        tri(o, p0, p1, p2, inside); tri(o, p0, p2, p3, inside)
        tri(o, p0, p1, apex, inside); tri(o, p1, p2, apex, inside)
        tri(o, p2, p3, apex, inside); tri(o, p3, p0, apex, inside)
        return o.toFloatArray()
    }

    fun sphereData(): FloatArray {
        val stacks = 16
        val slices = 24
        val o = ArrayList<Float>()
        fun v(i: Int, j: Int): FloatArray {
            val phi = PI * i / stacks
            val th = 2 * PI * j / slices
            return floatArrayOf((sin(phi) * cos(th)).toFloat(), cos(phi).toFloat(), (sin(phi) * sin(th)).toFloat())
        }
        fun push(p: FloatArray) {
            o.add(p[0] * 0.5f); o.add(p[1] * 0.5f); o.add(p[2] * 0.5f)
            o.add(p[0]); o.add(p[1]); o.add(p[2])
        }
        for (i in 0 until stacks) for (j in 0 until slices) {
            val a = v(i, j); val b = v(i + 1, j); val c = v(i + 1, j + 1); val d = v(i, j + 1)
            push(a); push(b); push(c); push(a); push(c); push(d)
        }
        return o.toFloatArray()
    }


    fun cube() = Mesh(cubeData(), GLES20.GL_TRIANGLES)
    fun pyramid() = Mesh(pyramidData(), GLES20.GL_TRIANGLES)
    fun sphere() = Mesh(sphereData(), GLES20.GL_TRIANGLES)

    fun dataFor(shape: Shape): FloatArray? = when (shape) {
        Shape.CUBE -> cubeData()
        Shape.PYRAMID -> pyramidData()
        Shape.SPHERE -> sphereData()
        Shape.MODEL, Shape.JOYSTICK, Shape.BUTTON, Shape.LIGHT, Shape.SUN, Shape.SETTINGS, Shape.CAMERA, Shape.TERRAIN, Shape.BONE, Shape.WATER, Shape.TREE, Shape.GRASS, Shape.FIRE, Shape.SMOKE, Shape.MIRROR -> null
    }

    /** Grid lines first (-half..half, a line every [step]); the last 4 vertices are the X axis and Z axis. */
    fun grid(half: Int = 10, step: Int = 1): Mesh {
        val o = ArrayList<Float>()
        val h = half.toFloat()
        val n = half / step
        for (k in -n..n) {
            val v = (k * step).toFloat()
            line(o, -h, 0f, v, h, 0f, v)
            line(o, v, 0f, -h, v, 0f, h)
        }
        line(o, -h, 0f, 0f, h, 0f, 0f)
        line(o, 0f, 0f, -h, 0f, 0f, h)
        return Mesh(o.toFloatArray(), GLES20.GL_LINES)
    }

    /** Unit circle in the XZ plane (line loop), used for light range rings. */
    fun circle(): Mesh {
        val o = ArrayList<Float>()
        for (i in 0 until 48) {
            val a = 2.0 * PI * i / 48
            o.addAll(listOf(cos(a).toFloat(), 0f, sin(a).toFloat(), 0f, 0f, 0f))
        }
        return Mesh(o.toFloatArray(), GLES20.GL_LINE_LOOP)
    }

    /** Full-screen quad in clip space (used for the sky backdrop). */
    fun quad(): Mesh {
        val v = floatArrayOf(
            -1f, -1f, 0f, 0f, 0f, 1f, 1f, -1f, 0f, 0f, 0f, 1f, 1f, 1f, 0f, 0f, 0f, 1f,
            -1f, -1f, 0f, 0f, 0f, 1f, 1f, 1f, 0f, 0f, 0f, 1f, -1f, 1f, 0f, 0f, 0f, 1f
        )
        return Mesh(v, GLES20.GL_TRIANGLES)
    }

    /** Flat grid, x and z from -0.5 to 0.5, used for water (waves are added in the shader). */
    fun waterGrid(): Mesh {
        val n = 40
        val o = ArrayList<Float>()
        fun v(i: Int, j: Int) {
            o.add(i.toFloat() / n - 0.5f); o.add(0f); o.add(j.toFloat() / n - 0.5f)
            o.add(0f); o.add(1f); o.add(0f)
        }
        for (j in 0 until n) {
            for (i in 0 until n) {
                v(i, j); v(i + 1, j); v(i + 1, j + 1)
                v(i, j); v(i + 1, j + 1); v(i, j + 1)
            }
        }
        return Mesh(o.toFloatArray(), GLES20.GL_TRIANGLES)
    }

    /** Particle quads for the fire / smoke shader: aPos = corner x, corner y, seed. aNorm = three random numbers. */
    fun particles(n: Int): Mesh {
        val rnd = kotlin.random.Random(1234 + n)
        val o = ArrayList<Float>()
        val cx = floatArrayOf(-0.5f, 0.5f, 0.5f, -0.5f, 0.5f, -0.5f)
        val cy = floatArrayOf(-0.5f, -0.5f, 0.5f, -0.5f, 0.5f, 0.5f)
        for (i in 0 until n) {
            val seed = (i + rnd.nextFloat() * 0.9f) / n
            val r2 = rnd.nextFloat()
            val r3 = rnd.nextFloat()
            val r4 = rnd.nextFloat()
            for (k in 0 until 6) {
                o.add(cx[k]); o.add(cy[k]); o.add(seed)
                o.add(r2); o.add(r3); o.add(r4)
            }
        }
        return Mesh(o.toFloatArray(), GLES20.GL_TRIANGLES)
    }

    fun gizmo(): Mesh {
        val o = ArrayList<Float>()
        line(o, 0f, 0f, 0f, 1.2f, 0f, 0f)
        line(o, 0f, 0f, 0f, 0f, 1.2f, 0f)
        line(o, 0f, 0f, 0f, 0f, 0f, 1.2f)
        return Mesh(o.toFloatArray(), GLES20.GL_LINES)
    }
}
