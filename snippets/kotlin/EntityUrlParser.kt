package com.example.esl.scanner

import java.net.URI

/**
 * Recognize a scanned entity URL (e.g. a purchase order from an admin link or a
 * printed PDF) and extract its id. Two shapes:
 *   https://host/admin/{siteId}/purchase-orders/{id}[/edit]
 *   https://host/pdf/purchase-order/{id}
 * Only the id matters; host/siteId are informational (surface a host mismatch).
 */
object EntityUrlParser {
    data class Parsed(val id: Int, val host: String?, val siteId: Int?, val raw: String)

    private val PO_ID = Regex("""purchase-orders?/(\d+)""", RegexOption.IGNORE_CASE)
    private val ADMIN_SITE = Regex("""/admin/(\d+)/""", RegexOption.IGNORE_CASE)

    fun parsePurchaseOrder(raw: String): Parsed? {
        val s = raw.trim()
        if (!s.contains("purchase-order", ignoreCase = true)) return null // cheap reject
        val id = PO_ID.find(s)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 } ?: return null
        val host = runCatching { URI(s).host }.getOrNull()?.takeIf { it.isNotEmpty() }
        val siteId = ADMIN_SITE.find(s)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return Parsed(id, host, siteId, s)
    }
}
