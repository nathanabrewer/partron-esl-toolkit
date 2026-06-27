package com.example.esl.provisioning

import org.json.JSONObject
import java.net.URL

/**
 * Scan-to-provision QR. The QR is a JSON blob:
 *   { "url": "<host>/api/device-pairing/exchange", "code": "<token>", "site_id": 123 }
 * The code IS the credential (single-use, short TTL). Parsing derives the origin
 * we adopt as the backend base URL.
 */
object PairingQrParser {
    data class QrPayload(val exchangeUrl: String, val code: String, val siteId: Int, val baseUrl: String)

    fun parse(scanned: String): QrPayload? {
        val obj = runCatching { JSONObject(scanned.trim()) }.getOrNull() ?: return null
        val url = obj.optString("url").takeIf { it.isNotEmpty() } ?: return null
        val code = obj.optString("code").takeIf { it.isNotEmpty() } ?: return null
        if (!url.contains("/device-pairing/exchange")) return null
        val siteId = obj.optInt("site_id", obj.optInt("space_id", 0))
        val base = runCatching {
            val u = URL(url)
            val port = if (u.port == -1) "" else ":${u.port}"
            "${u.protocol}://${u.host}$port"
        }.getOrNull() ?: return null
        return QrPayload(url, code, siteId, base)
    }
}
