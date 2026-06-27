package com.example.esl.scanner

import com.example.esl.EslTagBarcode
import org.json.JSONObject

/** A classified scan. Add cases as your domain grows. */
sealed interface ScanClass {
    /** Self-identifying provisioning/pairing JSON blob. */
    data class PairingBlob(val json: JSONObject) : ScanClass
    /** An ESL tag barcode; [tagMac] is the opaque address key. */
    data class EslTag(val tagMac: String) : ScanClass
    /** A backend entity URL (e.g. a purchase order); only [id] is trusted. */
    data class EntityUrl(val kind: String, val id: Int, val host: String?) : ScanClass
    /** Anything else — treat as a product code (UPC/EAN/Code128/QR text). */
    data class ProductCode(val code: String) : ScanClass
}

/**
 * Classify a scan in a FIXED priority order, cheapest/most-specific first so an
 * ambiguous string can't be misrouted. Each step is independent and pure.
 */
object ScanClassifier {

    // Matches "purchase-order/35", "purchase-orders/35/edit", etc. Generalize the
    // path token per entity you care about.
    private val ENTITY_ID = Regex("""([a-z-]+?)s?/(\d+)""", RegexOption.IGNORE_CASE)

    fun classify(raw: String): ScanClass {
        val s = raw.trim()

        // 1) Pairing/provisioning blob — JSON carrying a known marker path.
        runCatching { JSONObject(s) }.getOrNull()?.let { obj ->
            if (obj.optString("url").contains("/exchange")) return ScanClass.PairingBlob(obj)
        }

        // 2) ESL tag barcode.
        if (EslTagBarcode.isEslBarcode(s)) return ScanClass.EslTag(EslTagBarcode.tagMac(s))

        // 3) Backend entity URL — must look like a URL with a known path token.
        if (s.startsWith("http", ignoreCase = true) && s.contains("/")) {
            ENTITY_ID.find(s)?.let { m ->
                val id = m.groupValues[2].toIntOrNull()
                if (id != null && id > 0) {
                    val host = runCatching { java.net.URI(s).host }.getOrNull()
                    return ScanClass.EntityUrl(m.groupValues[1].lowercase(), id, host)
                }
            }
        }

        // 4) Fall-through: a product code.
        return ScanClass.ProductCode(s)
    }
}
