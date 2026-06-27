package com.example.esl

/**
 * ESL tag barcode handling.
 *
 * The printed barcode is also the tag's ADDRESS KEY on the backend. It looks like
 * `2F50ABCGA`:
 *   2        fixed prefix digit
 *   F50ABC   the unique 6-hex tail of the hardware MAC
 *   GA       tag type / mode (1-4 chars)
 *
 * IMPORTANT: the backend keys on this barcode VERBATIM (including the type
 * suffix). Do NOT hex-strip it and do NOT expand it to the full hardware MAC
 * (<vendor-OUI> + 6-hex tail). Treat it as an opaque key.
 */
object EslTagBarcode {

    // <prefix digit><6 hex tail><1-4 char tag type>. The letter requirement (see
    // isEslBarcode) keeps a pure-numeric UPC from matching; the {1,4} suffix cap
    // keeps a 16-hex hardware MAC from matching.
    private val BARCODE = Regex("^\\d[0-9A-Fa-f]{6}[0-9A-Za-z]{1,4}$")

    /** True if [code] looks like an ESL tag barcode (not a UPC, not a raw MAC). */
    fun isEslBarcode(code: String): Boolean {
        val s = code.trim()
        return BARCODE.matches(s) && s.any { it.isLetter() }
    }

    /** The address key to send the backend — the raw barcode, trimmed. */
    fun tagMac(code: String): String = code.trim()
}
