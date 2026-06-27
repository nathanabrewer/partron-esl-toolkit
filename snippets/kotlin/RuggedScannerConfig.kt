package com.example.esl.scanner

import android.content.Context
import android.content.Intent

/** Chainway / "PANLING" scan suite -> broadcast output mode. */
object ChainwayScanConfig {
    private const val SCANNER_PKG = "com.barcode.scanner"
    private const val SCAN_SERVICE_PKG = "com.barcode.scanservice"
    private const val ACTION_OUTPUTMODE = "ACTION_KE_OUTPUTMODE"          // int extra "mode"
    private const val ACTION_CHANGEBROADCAST = "ACTION_KE_CHANGEBROADCAST"// String "name"+"key"
    private const val ACTION_ENABLE = "ACTION_KE_ENABLE"
    private const val ACTION_START = "com.barcode.scanner.action.START_BARCODE_RFID"
    private const val ACTION_DISABLE_FUNCTION = "com.barcode.scanner.action.DISABLE_FUNCTION_BARCODE_RFID"
    private const val EXTRA_FUNCTION = "function"
    private const val FUNCTION_2D_HARDWARE = 1   // UART laser; disable on camera-only units
    private const val EXTRA_MODE = "mode"
    private const val OUTPUT_MODE_BROADCAST = 2  // 0=wedge 1=clipboard 2=broadcast 3=IME

    fun isChainwayScanner(c: Context) =
        hasPackage(c, SCANNER_PKG) || hasPackage(c, SCAN_SERVICE_PKG)

    fun configureBroadcastMode(c: Context) {
        if (!isChainwayScanner(c)) return
        runCatching {
            c.sendBroadcast(Intent(ACTION_OUTPUTMODE).setPackage(SCANNER_PKG)
                .putExtra(EXTRA_MODE, OUTPUT_MODE_BROADCAST))
            // Pin the result action + data key (firmware nulls whatever it doesn't read).
            c.sendBroadcast(Intent(ACTION_CHANGEBROADCAST).setPackage(SCANNER_PKG)
                .putExtra("name", ChainwayScanReceiver.ACTION_RESULT)
                .putExtra("key", ChainwayScanReceiver.EXTRA_DATA))
            c.sendBroadcast(Intent(ACTION_ENABLE).setPackage(SCANNER_PKG))
            // Disable the phantom UART-laser module on camera-imager units, else
            // the OEM scan service SIGSEGVs after the first shot.
            c.sendBroadcast(Intent(ACTION_DISABLE_FUNCTION).setPackage(SCANNER_PKG)
                .putExtra(EXTRA_FUNCTION, FUNCTION_2D_HARDWARE))
        }
    }

    /** Soft-trigger one scan (decode arrives via the broadcast path). */
    fun startScan(c: Context) {
        if (!isChainwayScanner(c)) return
        runCatching { c.sendBroadcast(Intent(ACTION_START).setPackage(SCANNER_PKG)) }
    }

    private fun hasPackage(c: Context, pkg: String) =
        runCatching { c.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)
}

/** BLD / "rugline" scan service -> broadcast output mode. */
object BldScanConfig {
    private const val SCAN_SERVICE_PKG = "com.bld.server.scan"
    private const val ACTION_SET_OUTPUT_MODE = "com.rugline.action.SET_OUTPUT_MODE"
    private const val ACTION_COMMON_SETTINGS = "android.bld.scan.action.COMMON_SETTINGS"
    private const val ACTION_ENABLED = "android.bld.scan.action.ENABLED"
    private const val OUTPUT_MODE_BROADCAST = 0

    fun isBldScanner(c: Context) =
        runCatching { c.packageManager.getPackageInfo(SCAN_SERVICE_PKG, 0); true }.getOrDefault(false)

    fun configureBroadcastMode(c: Context) {
        if (!isBldScanner(c)) return
        runCatching {
            // Send BOTH broadcasts — on some firmware only COMMON_SETTINGS sticks at boot.
            c.sendBroadcast(Intent(ACTION_SET_OUTPUT_MODE)
                .putExtra("extra", OUTPUT_MODE_BROADCAST)
                .putExtra("action", BldScanReceiver.ACTION_RESULT)
                .putExtra("key", BldScanReceiver.EXTRA_DATA))
            c.sendBroadcast(Intent(ACTION_COMMON_SETTINGS)
                .putExtra("barcodeOutputMode", OUTPUT_MODE_BROADCAST)
                .putExtra("barcodeBroadcastName", BldScanReceiver.ACTION_RESULT)
                .putExtra("barcodeBroadcastkey", BldScanReceiver.EXTRA_DATA))
            c.sendBroadcast(Intent(ACTION_ENABLED).putExtra("enabled", true))
        }
    }
}
