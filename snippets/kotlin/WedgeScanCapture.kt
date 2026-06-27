package com.example.esl.scan

import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.KeyEvent

/**
 * Drop-in keyboard-wedge barcode capture. Call [onKeyEvent] from your
 * Activity's dispatchKeyEvent; it returns true when it has consumed a key as
 * part of a scan (so the barcode never reaches a focused text field).
 *
 * A wedge scanner is just a HID keyboard with no "I am a scanner" flag, so we
 * classify by: (1) source — the on-screen soft keyboard is deviceId == -1 and
 * is never a scan; (2) cadence — machine bursts fire <5ms/char, humans >100ms.
 */
class WedgeScanCapture(private val onScan: (code: String, source: String) -> Unit) {

    var enabled: Boolean = false
        set(v) { field = v; if (!v) clear() }

    // Quiet-flush MUST exceed the scanner's first-char USB warm-up (~150-200ms)
    // or the leading digit is flushed and dropped before the burst arrives.
    private val quietFlushMs = 300L
    private val burstGapMs = 50L          // <= this gap counts as a machine gap
    private val minLen = 3
    private val minBurstHits = 2

    private val buf = StringBuilder()
    private var lastEventTime = 0L
    private var burstHits = 0
    private val handler = Handler(Looper.getMainLooper())
    private val quietFlush = Runnable { flush() }

    /** @return true if the event was consumed as scan input. */
    fun onKeyEvent(event: KeyEvent): Boolean {
        if (!enabled || event.action != KeyEvent.ACTION_DOWN) return false
        // Only physical alphabetic keyboards (incl. the virtual one a wedge
        // uses); never hardware buttons, never the soft keyboard.
        val device = event.device ?: return false
        if (device.keyboardType != InputDevice.KEYBOARD_TYPE_ALPHABETIC) return false

        val now = event.eventTime
        val isEnter = event.keyCode == KeyEvent.KEYCODE_ENTER ||
            event.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
        if (isEnter) {
            val wasBurst = buf.length >= minLen && burstHits >= minBurstHits
            flush()
            return wasBurst   // consume Enter only if it terminated a real scan
        }
        val ch = event.unicodeChar
        if (ch == 0) return false
        if (buf.isNotEmpty() && now - lastEventTime <= burstGapMs) burstHits++
        buf.append(ch.toChar())
        lastEventTime = now
        handler.removeCallbacks(quietFlush)
        handler.postDelayed(quietFlush, quietFlushMs)
        return true            // consume every candidate char
    }

    private fun flush() {
        handler.removeCallbacks(quietFlush)
        val code = buf.toString().trim()
        val hits = burstHits
        clear()
        if (code.length < minLen || hits < minBurstHits) return  // human typing
        onScan(code, "hid")
    }

    private fun clear() { handler.removeCallbacks(quietFlush); buf.setLength(0); burstHits = 0 }
}
