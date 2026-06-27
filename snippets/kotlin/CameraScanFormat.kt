package com.example.esl.scanner

import com.google.mlkit.vision.barcode.common.Barcode

/** Map ML Kit's barcode format constant to a short human label. */
fun barcodeFormatLabel(fmt: Int): String = when (fmt) {
    Barcode.FORMAT_QR_CODE     -> "QR"
    Barcode.FORMAT_EAN_13      -> "EAN-13"
    Barcode.FORMAT_EAN_8       -> "EAN-8"
    Barcode.FORMAT_UPC_A       -> "UPC-A"
    Barcode.FORMAT_UPC_E       -> "UPC-E"
    Barcode.FORMAT_CODE_128    -> "Code128"
    Barcode.FORMAT_CODE_39     -> "Code39"
    Barcode.FORMAT_CODE_93     -> "Code93"
    Barcode.FORMAT_DATA_MATRIX -> "DataMatrix"
    Barcode.FORMAT_PDF417      -> "PDF417"
    else -> "fmt$fmt"
}

// In the CameraX ImageAnalysis analyzer (single decode per launch):
//   val hit = barcodes.firstOrNull { it.rawValue?.isNotEmpty() == true } ?: return
//   if (!consumed) { consumed = true
//       ScannerBus.emit(ScannerBus.Event(hit.rawValue.orEmpty(), barcodeFormatLabel(hit.format)))
//       finish() }
// Use STRATEGY_KEEP_ONLY_LATEST backpressure and close() each ImageProxy.
