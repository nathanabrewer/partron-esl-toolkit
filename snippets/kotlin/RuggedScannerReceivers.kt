package com.example.esl.scanner

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/** CipherLab Barcode SDK -> app. Re-emits PASS_DATA_2_APP onto ScannerBus. */
class CipherLabBarcodeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_PASS_DATA_2_APP, ACTION_SOFTTRIGGER_DATA -> {
                val data = intent.getStringExtra(EXTRA_DATA) ?: return
                val type = intent.getStringExtra(EXTRA_CODE_TYPE)
                ScannerBus.emit(ScannerBus.Event(data, type))
            }
            ACTION_DECODE_ERROR -> Log.w(TAG, "decode error")
            ACTION_TIME_OUT -> Log.i(TAG, "scan timed out")
        }
    }
    companion object {
        private const val TAG = "CipherLabRx"
        const val ACTION_PASS_DATA_2_APP = "com.cipherlab.barcodebaseapi.PASS_DATA_2_APP"
        const val ACTION_SOFTTRIGGER_DATA = "com.cipherlab.barcodebaseapi.SOFTTRIGGER_DATA"
        const val ACTION_SERVICE_CONNECTED = "com.cipherlab.barcodebaseapi.SERVICE_CONNECTED"
        const val ACTION_DECODE_ERROR = "com.cipherlab.barcodebaseapi.decode_error"
        const val ACTION_TIME_OUT = "com.cipherlab.barcodebaseapi.TIME_OUT"
        const val EXTRA_DATA = "Decoder_Data"
        const val EXTRA_CODE_TYPE = "Decoder_CodeType_String"
    }
}

/** Chainway / "PANLING" PDAs (broadcast OutputMode). Trims the OEM end-mark. */
class ChainwayScanReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val data = (intent.getStringExtra(EXTRA_DATA) ?: firstTextExtra(intent))
            ?.trim()?.takeIf { it.isNotBlank() } ?: return
        ScannerBus.emit(ScannerBus.Event(data, null))
    }
    /** Fallback if the unit's data-key was changed: first non-blank String extra. */
    private fun firstTextExtra(intent: Intent): String? =
        intent.extras?.let { ex ->
            ex.keySet().asSequence().mapNotNull { ex.get(it) as? String }
                .firstOrNull { it.isNotBlank() }
        }
    companion object {
        const val ACTION_RESULT = "com.barcode.scanner.action.SCAN_RESULT_BROADCAST"
        const val EXTRA_DATA = "data"
    }
}

/** BLD / "rugline" / "TMS" PDAs (broadcast output). */
class BldScanReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val data = intent.getStringExtra(EXTRA_DATA)?.takeIf { it.isNotBlank() }
            ?: firstTextExtra(intent) ?: return
        ScannerBus.emit(ScannerBus.Event(data, intent.getStringExtra(EXTRA_TYPE)))
    }
    private fun firstTextExtra(intent: Intent): String? =
        intent.extras?.let { ex ->
            ex.keySet().asSequence().filter { it !in META_KEYS }
                .mapNotNull { runCatching { ex.getString(it) }.getOrNull() }
                .firstOrNull { it.isNotBlank() }
        }
    companion object {
        const val ACTION_RESULT = "android.bld.scan.action.RESULT_BROADCAST"
        const val EXTRA_DATA = "barcodeData"
        const val EXTRA_TYPE = "barcodeType"
        private val META_KEYS = setOf("barcodeType", "barocode", "aimid", "aimModifier", "codeid", "length")
    }
}
