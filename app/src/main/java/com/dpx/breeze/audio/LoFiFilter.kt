package com.dpx.breeze.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

/**
 * Lo-fi softens the stereo centre by half. One complex transform carries mid and side.
 * Four overlapping sine windows sum to unity after synthesis. The first three
 * windows are left-padded, and finish() drains exactly the withheld frames.
 */
internal class LoFiFilter(rate: Int) {
    private companion object {
        const val N = 2048
        const val HOP = N / 4
        const val MASK = N - 1
    }

    private val mid = FloatArray(N)
    private val side = FloatArray(N)
    private val overlap = FloatArray(N)
    private val re = FloatArray(N)
    private val im = FloatArray(N)
    private val window = FloatArray(N) { sin(PI * (it + 0.5) / N).toFloat() }
    private val cosine = FloatArray(N / 2) { cos(2 * PI * it / N).toFloat() }
    private val sine = FloatArray(N / 2) { sin(2 * PI * it / N).toFloat() }
    private val reverse = IntArray(N) { Integer.reverse(it) ushr (32 - Integer.numberOfTrailingZeros(N)) }
    private val band = FloatArray(N / 2) {
        val hz = rate.toFloat() * it / N
        val low = ((hz - 55f) / 80f).coerceIn(0f, 1f)
        val high = ((14000f - hz) / 7000f).coerceIn(0f, 1f)
        low * high
    }
    private val masks = FloatArray(N / 2)
    private val step = 1f / (rate * 0.018f)
    private var reduction = 0f
    private var cursor = 0
    private var pending = 0
    private var stereo = 0f
    private var scratch = ByteBuffer.allocate(0)
    var enabled = true

    val pendingBytes get() = pending * 4
    val bypass get() = reduction == 0f && !enabled

    fun process(input: ByteBuffer?, finish: Boolean = false): ByteBuffer {
        val bytes = (input?.remaining() ?: 0) + if (finish) pendingBytes else 0
        if (scratch.capacity() < bytes) scratch = ByteBuffer.allocate(max(16384, bytes)).order(ByteOrder.nativeOrder())
        scratch.clear()
        if (input != null) {
            while (input.remaining() >= 4) {
                val l = input.short.toFloat()
                val r = input.short.toFloat()
                push((l + r) * .5f, (l - r) * .5f)
            }
        }
        // Even a one-frame clip needs the full analysis delay before it emerges.
        if (finish && pending > 0) repeat(N - 1) { push(0f, 0f) }
        scratch.flip()
        return scratch
    }

    private fun push(m: Float, s: Float) {
        mid[cursor] = m
        side[cursor] = s
        cursor = (cursor + 1) and MASK
        if (cursor % HOP == 0) analyse()
        if (pending < MASK) {
            pending++
            return
        }
        val voice = overlap[cursor]
        overlap[cursor] = 0f
        val left = mid[cursor] + side[cursor]
        val right = mid[cursor] - side[cursor]
        val target = if (enabled) stereo * 0.50f else 0f
        reduction += (target - reduction).coerceIn(-step, step)
        val centre = reduction * voice
        write(left - centre)
        write(right - centre)
    }

    private fun write(x: Float) {
        scratch.putShort(x.roundToInt().coerceIn(-32768, 32767).toShort())
    }

    private fun analyse() {
        var midPower = 0f
        var sidePower = 0f
        for (i in 0 until N) {
            val j = (cursor + i) and MASK
            val m = mid[j] * window[i]
            val s = side[j] * window[i]
            re[i] = m
            im[i] = s
            midPower += m * m
            sidePower += s * s
        }
        // Dual-mono has no spatial information. Hold through brief quiet passages.
        if (sidePower > 0.00001f * midPower + 100f) stereo = 1f
        else if (midPower > 100f) stereo = max(0f, stereo - .025f)
        fft(false)
        re[0] = 0f
        im[0] = 0f
        re[N / 2] = 0f
        im[N / 2] = 0f
        for (i in 1 until N / 2) {
            val j = N - i
            val mr = (re[i] + re[j]) * .5f
            val mi = (im[i] - im[j]) * .5f
            val sr = (im[i] + im[j]) * .5f
            val si = (re[j] - re[i]) * .5f
            val power = mr * mr + mi * mi
            val spread = sr * sr + si * si
            // Soft spatial mask rejects panned energy without hard spectral gates.
            val ratio = power / (power + 5f * spread + 1f)
            val target = band[i] * ratio * ratio
            val mask = target * .8f + masks[i] * .2f
            masks[i] = mask
            re[i] = mr * mask
            re[j] = re[i]
            im[i] = mi * mask
            im[j] = -im[i]
        }
        fft(true)
        for (i in 0 until N) {
            overlap[(cursor + i) and MASK] += re[i] * window[i] * (.5f / N)
        }
    }

    private fun fft(inverse: Boolean) {
        for (i in 0 until N) {
            val j = reverse[i]
            if (j <= i) continue
            val r = re[i]
            val a = im[i]
            re[i] = re[j]
            im[i] = im[j]
            re[j] = r
            im[j] = a
        }
        var half = 1
        while (half < N) {
            val stride = N / (2 * half)
            var start = 0
            while (start < N) {
                for (k in 0 until half) {
                    val i = start + k
                    val j = i + half
                    val c = cosine[k * stride]
                    val s = if (inverse) sine[k * stride] else -sine[k * stride]
                    val r = c * re[j] - s * im[j]
                    val a = s * re[j] + c * im[j]
                    re[j] = re[i] - r
                    im[j] = im[i] - a
                    re[i] += r
                    im[i] += a
                }
                start += 2 * half
            }
            half *= 2
        }
    }
}
