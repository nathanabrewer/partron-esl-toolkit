package com.example.esl.scan

/**
 * Reassembles raw serial chunks into whole scans and classifies each as a
 * general barcode or an AAMVA driver-license PDF417 blob.
 *
 * General barcodes end at the first CR/LF (the scanner's default suffix).
 * AAMVA blobs contain EMBEDDED CR/LF, so we must not cut at the first one — we
 * wait until the blob looks complete (ANSI header + a DL subfile + a final CR).
 */
class SerialScannerDecoder(
    private val onBarcode: (String) -> Unit,
    private val onDriverLicense: (raw: String, parsed: Map<String, String>) -> Unit,
) {
    private val buf = StringBuilder()

    fun onBytes(bytes: ByteArray) {
        buf.append(String(bytes, Charsets.ISO_8859_1))
        var idx = buf.indexOfAny(charArrayOf('\r', '\n'))
        while (idx >= 0) {
            val candidate = buf.substring(0, idx)
            if (looksLikeAamva(buf.toString()) && !aamvaComplete(buf.toString())) break
            val payload = if (looksLikeAamva(buf.toString())) takeAll()
                          else { buf.delete(0, idx + 1); candidate }
            if (payload.isNotBlank()) classify(payload)
            idx = buf.indexOfAny(charArrayOf('\r', '\n'))
        }
        if (buf.length > 8192) buf.setLength(0) // cap an unterminated stream
    }

    private fun classify(p: String) =
        if (looksLikeAamva(p)) onDriverLicense(p, parseAamva(p)) else onBarcode(p)

    private fun looksLikeAamva(s: String) = s.contains("ANSI ") || s.startsWith("@")
    private fun aamvaComplete(s: String) =
        s.contains("ANSI ") && s.contains("DL") && (s.endsWith("\r") || s.endsWith("\n"))
    private fun takeAll(): String { val s = buf.toString(); buf.setLength(0); return s }

    /** Parse the AAMVA DL subfile elements most apps need. */
    private fun parseAamva(s: String): Map<String, String> {
        fun el(code: String): String? {
            val i = s.indexOf(code); if (i < 0) return null
            val end = s.indexOfAny(charArrayOf('\n', '\r'), i)
            return s.substring(i + code.length, if (end < 0) s.length else end).trim().ifBlank { null }
        }
        val out = LinkedHashMap<String, String>()
        el("DAC")?.let { out["firstName"] = it }
        el("DCT")?.let { out.putIfAbsent("firstName", it) } // some issuers use DCT
        el("DCS")?.let { out["lastName"] = it }
        el("DAD")?.let { out["middleName"] = it }
        el("DBB")?.let { out["dob"] = it }
        el("DBA")?.let { out["expiry"] = it }
        el("DAQ")?.let { out["license"] = it }
        el("DBC")?.let { out["sex"] = when (it.trim()) { "1" -> "M"; "2" -> "F"; else -> it } }
        el("DAG")?.let { out["address"] = it }
        el("DAI")?.let { out["city"] = it }
        el("DAJ")?.let { out["state"] = it }
        el("DAK")?.let { out["zip"] = it.take(5) }
        return out
    }
}
