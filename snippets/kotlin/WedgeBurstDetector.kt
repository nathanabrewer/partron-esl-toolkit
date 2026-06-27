package com.example.esl.scanner

/**
 * Distinguishes a barcode WEDGE burst (keystrokes injected <30 ms apart) from
 * human typing (~80-100 ms apart), without needing a dedicated input field.
 *
 * Usage: feed every printable char to [onChar]; on a quiet timeout (~100 ms) OR a
 * terminator key call [takeIfBurst]. If it returns non-null, it was a scan —
 * clear whatever field accidentally collected the chars and route the value. Use
 * [shouldSwallowEnter] to drop the scanner's trailing Enter for a short window so
 * it doesn't click a focused button.
 */
class WedgeBurstDetector(
    private val minBurstLen: Int = 3,
    private val burstMaxGapMs: Long = 50L,
    private val postFlushSwallowMs: Long = 250L,
    private val nowNs: () -> Long = System::nanoTime,
) {
    private val buffer = StringBuilder()
    private val times = ArrayList<Long>()
    private var lastBurstFlushNs = 0L

    fun onChar(c: Char) {
        buffer.append(c)
        times.add(nowNs())
    }

    /** @return the burst string if the buffer looks like a scan, else null. Always
     *  resets the buffer. */
    fun takeIfBurst(): String? {
        val code = buffer.toString().trim()
        val burst = isBurst()
        buffer.clear(); times.clear()
        if (!burst || code.isEmpty()) return null
        lastBurstFlushNs = nowNs()
        return code
    }

    /** True if a terminator Enter arrived just after a successful burst flush and
     *  should be swallowed rather than treated as a user action. */
    fun shouldSwallowEnter(): Boolean =
        nowNs() - lastBurstFlushNs < postFlushSwallowMs * 1_000_000L

    private fun isBurst(): Boolean {
        if (buffer.length < minBurstLen || times.size < 2) return false
        var maxGap = 0L
        for (i in 1 until times.size) maxGap = maxOf(maxGap, times[i] - times[i - 1])
        return maxGap <= burstMaxGapMs * 1_000_000L
    }
}
