package com.example.minieditor

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Smooth body parts as .obj text: a torso with shoulders, an arm, a leg, a head and a helmet.
 * Each is a stack of rings along y (a ring is a rounded ellipse), so the shape is round and tapers like a real body.
 * Every mesh fills a 1 x 1 x 1 box; [Mesh.dims] says how big it really is (use these as the object's scale).
 */
object HumanMeshes {
    /** One ring: height, half width (x), half depth (z), shift of its middle in z (negative = forward), roundness (2 = ellipse, 3 = rounder box). */
    private class Ring(val y: Float, val rx: Float, val rz: Float, val cz: Float = 0f, val n: Float = 2f)

    class Mesh(val obj: String, val dims: FloatArray)

    private val cache = HashMap<String, Mesh>()

    fun get(kind: String): Mesh = cache.getOrPut(kind) { make(kind) }

    private fun make(kind: String): Mesh = when (kind) {
        // hips -> waist -> chest -> shoulders -> neck
        "torso" -> build(listOf(
            Ring(0.00f, 0.200f, 0.125f, 0f, 2.6f), Ring(0.10f, 0.195f, 0.125f, 0f, 2.6f), Ring(0.22f, 0.190f, 0.120f, 0f, 2.6f),
            Ring(0.38f, 0.235f, 0.140f, -0.005f, 3f), Ring(0.50f, 0.270f, 0.135f, 0f, 2.8f), Ring(0.57f, 0.170f, 0.100f, 0f, 2.4f),
            Ring(0.60f, 0.070f, 0.060f, 0f, 2f)
        ), 20, true, true)
        // wrist -> forearm -> elbow -> upper arm -> shoulder
        "arm" -> build(listOf(
            Ring(0.00f, 0.036f, 0.036f), Ring(0.07f, 0.040f, 0.040f), Ring(0.22f, 0.058f, 0.056f), Ring(0.30f, 0.054f, 0.054f),
            Ring(0.40f, 0.066f, 0.064f), Ring(0.52f, 0.072f, 0.070f), Ring(0.58f, 0.058f, 0.058f)
        ), 14, true, true)
        // ankle -> calf -> knee -> thigh -> hip
        "leg" -> build(listOf(
            Ring(0.00f, 0.045f, 0.050f, -0.010f), Ring(0.08f, 0.050f, 0.055f, -0.010f), Ring(0.22f, 0.068f, 0.070f, 0.005f),
            Ring(0.34f, 0.060f, 0.062f), Ring(0.44f, 0.066f, 0.070f, -0.005f), Ring(0.58f, 0.088f, 0.092f),
            Ring(0.76f, 0.100f, 0.100f), Ring(0.90f, 0.095f, 0.095f)
        ), 16, true, true)
        // chin -> jaw -> cheeks -> forehead -> crown
        "head" -> build(listOf(
            Ring(0.00f, 0.030f, 0.040f, -0.020f), Ring(0.04f, 0.065f, 0.078f, -0.012f), Ring(0.10f, 0.085f, 0.095f, -0.003f),
            Ring(0.17f, 0.092f, 0.105f, 0f), Ring(0.22f, 0.088f, 0.100f, 0.005f), Ring(0.255f, 0.060f, 0.075f, 0.010f),
            Ring(0.270f, 0.020f, 0.030f, 0.010f)
        ), 18, true, true)
        // a helmet / a cap: a dome with a slightly wider rim
        "helmet" -> build(listOf(
            Ring(0.000f, 0.118f, 0.132f, 0.005f), Ring(0.030f, 0.122f, 0.136f, 0.005f), Ring(0.070f, 0.116f, 0.130f, 0.005f),
            Ring(0.110f, 0.100f, 0.115f, 0.005f), Ring(0.145f, 0.070f, 0.085f, 0.005f), Ring(0.165f, 0.030f, 0.040f, 0.005f),
            Ring(0.175f, 0.005f, 0.010f, 0.005f)
        ), 20, true, true)
        else -> build(listOf(Ring(0f, 0.5f, 0.5f), Ring(1f, 0.5f, 0.5f)), 16, true, true)
    }

    private fun build(rings: List<Ring>, seg: Int, capBottom: Boolean, capTop: Boolean): Mesh {
        val pos = ArrayList<FloatArray>()
        for (r in rings) for (i in 0 until seg) {
            val a = 2f * PI.toFloat() * i / seg
            val c = cos(a)
            val s = sin(a)
            val px = r.rx * sign(c) * abs(c).pow(2f / r.n)
            val pz = r.cz + r.rz * sign(s) * abs(s).pow(2f / r.n)
            pos.add(floatArrayOf(px, r.y, pz))
        }
        val bottomC = pos.size
        if (capBottom) pos.add(floatArrayOf(0f, rings.first().y, rings.first().cz))
        val topC = pos.size
        if (capTop) pos.add(floatArrayOf(0f, rings.last().y, rings.last().cz))
        // triangles, each with the direction it must face (outward)
        val tri = ArrayList<IntArray>()
        val hint = ArrayList<FloatArray>()
        for (k in 0 until rings.size - 1) for (i in 0 until seg) {
            val j = (i + 1) % seg
            val a = k * seg + i
            val b = k * seg + j
            val c = (k + 1) * seg + i
            val d = (k + 1) * seg + j
            for (t in arrayOf(intArrayOf(a, c, b), intArrayOf(b, c, d))) {
                var cx = 0f
                var cz = 0f
                for (v in t) { cx += pos[v][0] / 3f; cz += (pos[v][2] - rings[(v / seg).coerceAtMost(rings.size - 1)].cz) / 3f }
                tri.add(t)
                hint.add(floatArrayOf(cx, 0f, cz))
            }
        }
        if (capBottom) for (i in 0 until seg) { tri.add(intArrayOf(bottomC, i, (i + 1) % seg)); hint.add(floatArrayOf(0f, -1f, 0f)) }
        if (capTop) {
            val base = (rings.size - 1) * seg
            for (i in 0 until seg) { tri.add(intArrayOf(topC, base + i, base + (i + 1) % seg)); hint.add(floatArrayOf(0f, 1f, 0f)) }
        }
        // turn every triangle so that it faces outward, and add up the face normals at the corners (smooth shading)
        val nrm = Array(pos.size) { FloatArray(3) }
        for ((ti, t) in tri.withIndex()) {
            val p0 = pos[t[0]]; val p1 = pos[t[1]]; val p2 = pos[t[2]]
            var nx = (p1[1] - p0[1]) * (p2[2] - p0[2]) - (p1[2] - p0[2]) * (p2[1] - p0[1])
            var ny = (p1[2] - p0[2]) * (p2[0] - p0[0]) - (p1[0] - p0[0]) * (p2[2] - p0[2])
            var nz = (p1[0] - p0[0]) * (p2[1] - p0[1]) - (p1[1] - p0[1]) * (p2[0] - p0[0])
            val h = hint[ti]
            if (nx * h[0] + ny * h[1] + nz * h[2] < 0f) {
                val tmp = t[1]; t[1] = t[2]; t[2] = tmp
                nx = -nx; ny = -ny; nz = -nz
            }
            for (v in t) { nrm[v][0] += nx; nrm[v][1] += ny; nrm[v][2] += nz }
        }
        for (n in nrm) {
            val l = sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2])
            if (l > 1e-12f) { n[0] /= l; n[1] /= l; n[2] /= l } else { n[0] = 0f; n[1] = 1f; n[2] = 0f }
        }
        // the box that holds it (so the mesh can fill a unit box)
        var minX = 1e9f; var minY = 1e9f; var minZ = 1e9f; var maxX = -1e9f; var maxY = -1e9f; var maxZ = -1e9f
        for (p in pos) {
            minX = minOf(minX, p[0]); maxX = maxOf(maxX, p[0]); minY = minOf(minY, p[1]); maxY = maxOf(maxY, p[1])
            minZ = minOf(minZ, p[2]); maxZ = maxOf(maxZ, p[2])
        }
        val dx = maxX - minX; val dy = maxY - minY; val dz = maxZ - minZ
        val cx0 = (minX + maxX) / 2f; val cy0 = (minY + maxY) / 2f; val cz0 = (minZ + maxZ) / 2f
        val sb = StringBuilder()
        for (p in pos) sb.append("v ").append(f((p[0] - cx0) / dx)).append(' ').append(f((p[1] - cy0) / dy)).append(' ').append(f((p[2] - cz0) / dz)).append('\n')
        for (n in nrm) sb.append("vn ").append(f(n[0])).append(' ').append(f(n[1])).append(' ').append(f(n[2])).append('\n')
        for (t in tri) {
            sb.append("f ")
            for (v in t) sb.append(v + 1).append("//").append(v + 1).append(' ')
            sb.append('\n')
        }
        return Mesh(sb.toString(), floatArrayOf(dx, dy, dz))
    }

    private fun f(x: Float): String = String.format(Locale.US, "%.5f", x)
}
