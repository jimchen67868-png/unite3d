package com.example.minieditor

import java.io.File
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Small synthesized sound effects (WAV) for the sample games, so they have sound without any file to import.
 * Names: shot, splash, swim, reload, swap, pickup, hit, bubble, gasp, door, boom, pin, and step_road_1 / step_grass_1 / step_wood_1 (also _2, and _m1 / _m2 = muffled).
 */
object SoundGen {
    private const val RATE = 22050

    private class Rng(var s: Long = 12345L) {
        fun next(): Float {
            s = (s * 6364136223846793005L + 1442695040888963407L)
            return ((s ushr 33).toInt() and 0xFFFF) / 32768f - 1f
        }
    }

    private fun wav(len: Float, gain: Float = 0.85f, f: (Float, Int) -> Float): ByteArray {
        val n = (len * RATE).toInt()
        val raw = FloatArray(n) { i -> f(i / RATE.toFloat(), i) }
        var peak = 0.0001f
        for (v in raw) peak = max(peak, kotlin.math.abs(v))
        val pcm = ByteArray(n * 2)
        for (i in 0 until n) {
            val v = (raw[i] / peak * gain * 32767f).toInt().coerceIn(-32768, 32767)
            pcm[i * 2] = (v and 0xFF).toByte()
            pcm[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
        }
        val out = ByteArray(44 + pcm.size)
        fun put32(o: Int, v: Int) { for (k in 0..3) out[o + k] = ((v shr (8 * k)) and 0xFF).toByte() }
        fun put16(o: Int, v: Int) { out[o] = (v and 0xFF).toByte(); out[o + 1] = ((v shr 8) and 0xFF).toByte() }
        "RIFF".forEachIndexed { i, c -> out[i] = c.code.toByte() }
        put32(4, 36 + pcm.size)
        "WAVEfmt ".forEachIndexed { i, c -> out[8 + i] = c.code.toByte() }
        put32(16, 16); put16(20, 1); put16(22, 1); put32(24, RATE); put32(28, RATE * 2); put16(32, 2); put16(34, 16)
        "data".forEachIndexed { i, c -> out[36 + i] = c.code.toByte() }
        put32(40, pcm.size)
        System.arraycopy(pcm, 0, out, 44, pcm.size)
        return out
    }

    private fun tone(freq: Float, t: Float) = sin(2f * PI.toFloat() * freq * t)

    private fun shot(): ByteArray {
        val r = Rng(1)
        var lp = 0f
        return wav(0.28f) { t, _ ->
            lp += (r.next() - lp) * 0.55f
            lp * exp(-t * 26f) * 1.0f + tone(95f, t) * exp(-t * 16f) * 0.8f + tone(190f, t) * exp(-t * 30f) * 0.3f
        }
    }

    /** A grenade blast: a deep boom with a long rumble. */
    private fun boom(): ByteArray {
        val r = Rng(7)
        var lp = 0f
        return wav(1.3f) { t, _ ->
            lp += (r.next() - lp) * (0.25f * exp(-t * 2.5f) + 0.03f)
            lp * exp(-t * 2.6f) * 2.4f + tone(48f, t) * exp(-t * 3.5f) * 0.9f + tone(95f, t) * exp(-t * 7f) * 0.5f
        }
    }

    /** The click of a grenade pin. */
    private fun pin(): ByteArray {
        val r = Rng(8)
        return wav(0.14f) { t, _ ->
            tone(2300f, t) * exp(-t * 55f) * 0.5f + r.next() * exp(-t * 80f) * 0.35f + tone(900f, t) * exp(-t * 30f) * 0.3f
        }
    }

    private fun splash(): ByteArray {
        val r = Rng(2)
        var lp = 0f
        return wav(0.7f) { t, _ ->
            val cut = 0.5f * exp(-t * 3.5f) + 0.08f
            lp += (r.next() - lp) * cut
            val env = min(1f, t / 0.015f) * exp(-t * 5.5f)
            var bloop = 0f
            for (st in floatArrayOf(0.05f, 0.13f, 0.22f, 0.33f)) {
                val u = t - st
                if (u > 0f) bloop += tone(380f + 2200f * u, u) * exp(-u * 22f) * 0.25f
            }
            lp * env * 1.6f + bloop
        }
    }

    private fun swim(): ByteArray {
        val r = Rng(3)
        var lp = 0f
        var lp2 = 0f
        return wav(0.5f, 0.6f) { t, _ ->
            lp += (r.next() - lp) * 0.18f
            lp2 += (lp - lp2) * 0.3f
            val env = sin(PI.toFloat() * t / 0.5f)
            lp2 * env * env * 2.2f + tone(260f + 300f * t, t) * exp(-t * 9f) * 0.12f
        }
    }

    /** Resonant filter: lets frequencies around [freq] through (used to turn a buzz into a vowel-like grunt). */
    private class Formant(freq: Float, bw: Float) {
        private val r = exp(-PI.toFloat() * bw / RATE)
        private val a1 = 2f * r * kotlin.math.cos(2f * PI.toFloat() * freq / RATE)
        private val a2 = -r * r
        private val g = 1f - r
        private var y1 = 0f
        private var y2 = 0f
        fun run(x: Float): Float {
            val y = g * x + a1 * y1 + a2 * y2
            y2 = y1
            y1 = y
            return y
        }
    }

    /** One metal / plastic click: a noise tick with two ringing tones, dying away fast. */
    private fun clk(u: Float, f1: Float, f2: Float, nz: Float, n: Float, dec: Float): Float {
        if (u < 0f) return 0f
        return (n * nz + tone(f1, u) * 0.6f + tone(f2, u) * 0.45f) * exp(-u * dec)
    }

    /**
     * A rifle magazine change like in a shooter game (1.3 s): the mag release button clicks, the old magazine slides out
     * and taps, the new one slides in and seats with a metal CLACK, then the charging handle is pulled back (a rasp) and slams forward.
     */
    private fun reload(): ByteArray {
        val r = Rng(5)
        var lpA = 0f
        var lpB = 0f
        val pi = PI.toFloat()
        return wav(1.3f, 0.85f) { t, _ ->
            val n = r.next()
            lpA += (n - lpA) * 0.35f
            lpB += (n - lpB) * 0.05f
            val band = lpA - lpB          // friction noise of metal sliding on plastic
            var v = 0f
            // the mag release button
            v += clk(t, 2300f, 3400f, 0.5f, n, 90f) * 0.5f
            // the old magazine slides out
            var u = t - 0.08f
            if (u in 0f..0.16f) v += band * sin(pi * u / 0.16f) * 2.2f
            v += clk(t - 0.26f, 1800f, 2700f, 0.4f, n, 100f) * 0.5f
            // the new magazine slides in and seats: a hard metal clack with a low thunk
            u = t - 0.52f
            if (u in 0f..0.12f) v += band * (u / 0.12f) * (u / 0.12f) * 2.6f
            u = t - 0.64f
            if (u >= 0f) v += clk(u, 950f, 1700f, 0.7f, n, 38f) * 1.0f + tone(130f, u) * exp(-u * 35f) * 0.9f
            v += clk(t - 0.70f, 2600f, 3600f, 0.3f, n, 110f) * 0.4f
            // the charging handle is pulled back (a rasp) ...
            u = t - 0.95f
            if (u in 0f..0.10f) v += n * (0.5f + 0.5f * sin(2f * pi * 90f * u)) * sin(pi * u / 0.10f) * 0.55f + band * sin(pi * u / 0.10f) * 1.0f
            // ... and slams forward
            u = t - 1.10f
            if (u >= 0f) v += clk(u, 1400f, 2200f, 0.8f, n, 45f) * 1.1f + tone(200f, u) * exp(-u * 28f) * 0.8f
            v
        }
    }

    /** Taking another gun: the sling and clothes rustle, then the gun knocks and clicks into the hands (0.5 s). */
    private fun swap(): ByteArray {
        val r = Rng(9)
        var lpA = 0f
        var lpB = 0f
        val pi = PI.toFloat()
        return wav(0.5f, 0.8f) { t, _ ->
            val n = r.next()
            lpA += (n - lpA) * 0.2f
            lpB += (n - lpB) * 0.04f
            val cloth = lpA - lpB
            var v = 0f
            if (t < 0.3f) v += cloth * sin(pi * t / 0.3f) * 1.6f
            val u = t - 0.28f
            if (u >= 0f) v += clk(u, 1200f, 1900f, 0.5f, n, 60f) * 0.8f + tone(150f, u) * exp(-u * 35f) * 0.6f
            v += clk(t - 0.38f, 2400f, 3300f, 0.3f, n, 100f) * 0.35f
            v
        }
    }

    private fun pickup(): ByteArray = wav(0.3f, 0.7f) { t, _ ->
        val f = if (t < 0.1f) 660f else 990f
        tone(f, t) * exp(-t * 9f) * min(1f, t / 0.005f)
    }

    /** You hit an enemy: a short crisp tick with a dull thud under it. */
    private fun hit(): ByteArray {
        val r = Rng(6)
        var hp = 0f
        return wav(0.16f, 0.8f) { t, _ ->
            val n = r.next()
            hp = n - hp * 0.2f   // brighter noise
            hp * exp(-t * 70f) * 0.7f + tone(1700f, t) * exp(-t * 90f) * 0.4f + tone(160f, t) * exp(-t * 32f) * 0.8f
        }
    }

    /** A door sliding: a soft rumble with a low creak and a click at the start. */
    private fun door(): ByteArray {
        val r = Rng(8)
        var lp = 0f
        return wav(0.55f, 0.75f) { t, _ ->
            lp += (r.next() - lp) * 0.08f
            val env = sin(PI.toFloat() * t / 0.55f)
            val creak = tone(95f + 70f * env, t) * 0.5f
            (lp * 2.2f + creak) * env * env + (if (t < 0.02f) r.next() * 0.8f else 0f)
        }
    }

    /** A few bubbles blooping upwards. */
    private fun bubbleSnd(): ByteArray {
        return wav(0.55f, 0.7f) { t, _ ->
            var v = 0f
            for (k in 0..2) {
                val u = t - k * 0.16f
                if (u > 0f) v += tone(420f + 700f * k + 3000f * u, u) * exp(-u * 24f) * 0.6f
            }
            v
        }
    }

    /** Coming up for air: a quick breath in. */
    private fun gasp(): ByteArray {
        val r = Rng(7)
        val f1 = Formant(700f, 260f)
        val f2 = Formant(1700f, 400f)
        return wav(0.55f, 0.8f) { t, _ ->
            val n = r.next()
            val env = min(1f, t / 0.08f) * exp(-t * 4.5f)
            (f1.run(n) * 1.0f + f2.run(n) * 0.5f) * env * 9f
        }
    }

    /**
     * One footstep, made to sound like the footsteps of PUBG (the numbers come from measuring a PUBG footstep test: how the sound is
     * spread over the low, middle and high pitches, and how fast it dies away): two ringing tones and a band of noise.
     * [muffled] is how a step sounds from another floor: only the low part comes through.
     */
    private fun step(seed: Long, vf: Float, f1: Float, d1: Float, a1: Float, f2: Float, d2: Float, a2: Float,
                     alo: Float, ahi: Float, dn: Float, an: Float, att: Float, muffled: Boolean): ByteArray {
        val r = Rng(seed)
        var l1 = 0f
        var l2 = 0f
        var m1 = 0f
        var m2 = 0f
        val mc = 0.045f
        return wav(0.22f, 0.85f) { t, _ ->
            val n = r.next()
            l1 += (n - l1) * ahi
            l2 += (n - l2) * alo
            val band = l1 - l2
            var x = a1 * tone(f1 * vf, t) * exp(-t * d1) + a2 * tone(f2 * vf, t) * exp(-t * d2) +
                an * band * exp(-t * dn) * (1f - exp(-t * att))
            if (muffled) {
                m1 += (x - m1) * mc
                m2 += (m1 - m2) * mc
                x = m2 * exp(-t * 20f)
            }
            x
        }
    }

    /** The footsteps on the three grounds, two of each (left / right foot), and the dull ones from another floor. */
    private fun steps(): Map<String, ByteArray> {
        val m = HashMap<String, ByteArray>()
        for (v in 1..2) {
            val vf = if (v == 1) 1f else 1.07f
            val seed = 100L + v * 17
            for (mf in 0..1) {
                val tag = if (mf == 1) "m" else ""
                val mu = mf == 1
                m["step_road_$tag$v.wav"] = step(seed, vf, 700f, 25.4f, 0.614f, 193.2f, 23.9f, 0.409f, 0.063f, 0.742f, 137f, 0.178f, 1440f, mu)
                m["step_grass_$tag$v.wav"] = step(seed + 1, vf, 700f, 20f, 0.118f, 1069.7f, 63.7f, 0.204f, 0.014f, 0.067f, 21.5f, 1.785f, 1067f, mu)
                m["step_wood_$tag$v.wav"] = step(seed + 2, vf, 113.4f, 20.6f, 1.0f, 484.3f, 20f, 0.936f, 0.07f, 0.30f, 82f, 0.15f, 218f, mu)
            }
        }
        return m
    }

    /** Writes the effects into [dir] (replacing files with the same names). */
    fun install(dir: File) {
        dir.mkdirs()
        val all = HashMap<String, ByteArray>(mapOf(
            "shot.wav" to shot(), "splash.wav" to splash(), "swim.wav" to swim(),
            "reload.wav" to reload(), "pickup.wav" to pickup(), "hit.wav" to hit(),
            "bubble.wav" to bubbleSnd(), "gasp.wav" to gasp(), "door.wav" to door(),
            "boom.wav" to boom(), "pin.wav" to pin(), "swap.wav" to swap()
        ))
        all.putAll(steps())
        for ((name, bytes) in all) {
            try { File(dir, name).writeBytes(bytes) } catch (e: Throwable) { }
        }
        // the hurt sound is gone: remove the file an older version left behind
        try { File(dir, "hurt.wav").delete() } catch (e: Throwable) { }
    }
}
