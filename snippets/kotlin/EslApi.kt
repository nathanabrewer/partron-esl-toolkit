package com.example.esl

import android.util.Log
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * ESL tag enrollment / fleet client against a JSON API (bearer token, site-scoped).
 *   lookup tag : GET  /api/spa/esl-tags/lookup?mac=
 *   templates  : GET  /api/spa/esl/layouts
 *   assign     : POST /api/spa/variants/{variant}/esl-tags  {tag_mac, layout_ref, label}
 *   fleet      : GET  /api/spa/esl/devices
 *   retarget   : PUT  /api/spa/esl-tags/{id}  {layout_ref}   (by id — mac-safe)
 */
class EslApi(baseUrl: String, private val token: String, private val siteId: Int = 0) {

    private val base = baseUrl.trimEnd('/')

    data class TagLookup(
        val exists: Boolean, val sameSite: Boolean, val tagId: Int?, val variantId: Int?,
        val productName: String?, val variantName: String?, val layoutRef: String?,
    )
    data class Layout(val id: Int, val ref: String, val label: String?, val size: String?, val style: String?)
    data class Assigned(val tagId: Int?, val tagMac: String?, val variantId: Int?, val layoutRef: String?, val isDirty: Boolean)

    /** One fleet row: a bound tag and/or a gateway-roster device. */
    data class Device(
        val mac: String, val productName: String?, val prCode: String?, val layoutRef: String?,
        val glassUrl: String?,           // backend-rendered preview (BMP), or null
        val status: String?,
        val batteryVolts: Double?,       // coin-cell VOLTAGE (~3.0-3.1 healthy, 0 = offline)
        val temperatureC: Double?, val rssi: Int?,
        val isDirty: Boolean, val onGateway: Boolean, val managed: Boolean,
        val tagId: Int?, val variantId: Int?,
    )

    sealed class Result<out T> {
        data class Ok<T>(val value: T) : Result<T>()
        data class Failure(val statusCode: Int, val message: String) : Result<Nothing>()
        data class NetworkError(val message: String) : Result<Nothing>()
    }

    // Short read timeout — lookup may do a live gateway query; it's informational
    // (new vs rebind), so it must never stall enrollment.
    suspend fun lookupTag(mac: String): Result<TagLookup> =
        get("/api/spa/esl-tags/lookup?mac=${enc(mac)}", readTimeoutMs = 4_000) { root ->
            val d = root.optJSONObject("data") ?: JSONObject()
            TagLookup(
                exists = d.optBoolean("exists", false),
                sameSite = d.optBoolean("same_site", false),
                tagId = d.optInt("tag_id").takeIf { d.has("tag_id") && it != 0 },
                variantId = d.optInt("variant_id").takeIf { d.has("variant_id") && it != 0 },
                productName = d.optString("product_name").takeIf { it.isNotEmpty() },
                variantName = d.optString("variant_name").takeIf { it.isNotEmpty() },
                layoutRef = d.optString("layout_ref").takeIf { it.isNotEmpty() },
            )
        }

    suspend fun layouts(): Result<List<Layout>> = get("/api/spa/esl/layouts") { root ->
        val arr = root.optJSONArray("data") ?: org.json.JSONArray()
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val ref = o.optString("ref").takeIf { it.isNotEmpty() }
                    ?: o.optString("name").takeIf { it.isNotEmpty() } ?: continue
                add(Layout(o.optInt("id"), ref,
                    o.optString("label").takeIf { it.isNotEmpty() },
                    o.optString("size").takeIf { it.isNotEmpty() },
                    o.optString("style").takeIf { it.isNotEmpty() }))
            }
        }
    }

    suspend fun assign(variantId: Int, tagMac: String, layoutRef: String?, label: String?): Result<Assigned> {
        val body = JSONObject().apply {
            put("tag_mac", tagMac)
            if (!layoutRef.isNullOrEmpty()) put("layout_ref", layoutRef)
            if (!label.isNullOrEmpty()) put("label", label)
        }
        return post("/api/spa/variants/$variantId/esl-tags", body) { root ->
            Assigned(
                tagId = root.optInt("id").takeIf { root.has("id") && it != 0 },
                tagMac = root.optString("tag_mac").takeIf { it.isNotEmpty() },
                variantId = root.optInt("variant_id").takeIf { root.has("variant_id") && it != 0 },
                layoutRef = root.optString("layout_ref").takeIf { it.isNotEmpty() },
                isDirty = root.optBoolean("is_dirty", false),
            )
        }
    }

    suspend fun devices(): Result<List<Device>> = get("/api/spa/esl/devices") { root ->
        val arr = root.optJSONArray("data") ?: org.json.JSONArray()
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(Device(
                    mac = o.optString("mac"),
                    productName = o.optString("product_name").takeIf { it.isNotEmpty() },
                    prCode = o.optString("pr_code").takeIf { it.isNotEmpty() },
                    layoutRef = o.optString("layout_ref").takeIf { it.isNotEmpty() }
                        ?: o.optString("gateway_layout").takeIf { it.isNotEmpty() },
                    glassUrl = o.optString("glass_url").takeIf { it.isNotEmpty() && !o.isNull("glass_url") },
                    status = o.optString("status").takeIf { it.isNotEmpty() },
                    batteryVolts = o.optDouble("battery").takeIf { o.has("battery") && !o.isNull("battery") },
                    temperatureC = o.optDouble("temperature").takeIf { o.has("temperature") && !o.isNull("temperature") },
                    rssi = o.optInt("rssi").takeIf { o.has("rssi") && !o.isNull("rssi") },
                    isDirty = o.optBoolean("is_dirty", false),
                    onGateway = o.optBoolean("on_gateway", false),
                    managed = o.optBoolean("managed", false),
                    tagId = o.optInt("tag_id").takeIf { o.has("tag_id") && !o.isNull("tag_id") && it != 0 },
                    variantId = o.optInt("variant_id").takeIf { o.has("variant_id") && !o.isNull("variant_id") && it != 0 },
                ))
            }
        }
    }

    /** Retarget a bound tag's layout BY ID (not mac) so server-side mac
     *  normalization can't bite. */
    suspend fun setLayout(tagId: Int, layoutRef: String): Result<Unit> =
        request("PUT", "/api/spa/esl-tags/$tagId", JSONObject().put("layout_ref", layoutRef), 15_000) { }

    // ── HTTP plumbing ────────────────────────────────────────────────────────
    private suspend fun <T> get(path: String, readTimeoutMs: Int = 15_000, parse: (JSONObject) -> T) =
        request("GET", path, null, readTimeoutMs, parse)
    private suspend fun <T> post(path: String, body: JSONObject, parse: (JSONObject) -> T) =
        request("POST", path, body, 15_000, parse)

    private suspend fun <T> request(method: String, path: String, body: JSONObject?, readTimeoutMs: Int, parse: (JSONObject) -> T): Result<T> =
        withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("$base$path").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8_000; readTimeout = readTimeoutMs; requestMethod = method
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Authorization", "Bearer $token")
                    // Super-admin tokens don't auto-resolve a site — pin it. Send
                    // both header spellings to cover the backend.
                    if (siteId > 0) {
                        setRequestProperty("X-Space-Id", siteId.toString())
                        setRequestProperty("X-Site-Id", siteId.toString())
                    }
                    if (body != null) { doOutput = true; setRequestProperty("Content-Type", "application/json") }
                }
                if (body != null) conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val text = readBody(conn)
                if (code !in 200..299) return@withContext Result.Failure(code, extractMessage(text, code))
                Result.Ok(parse(JSONObject(text.ifBlank { "{}" })))
            } catch (e: Exception) {
                Result.NetworkError(e.message ?: e.javaClass.simpleName)
            } finally { conn?.disconnect() }
        }

    private fun extractMessage(body: String, code: Int) =
        runCatching { JSONObject(body).optString("message").takeIf { it.isNotEmpty() } }.getOrNull() ?: "HTTP $code"
    private fun readBody(conn: HttpURLConnection): String {
        val stream = try { conn.inputStream } catch (_: Exception) { conn.errorStream }
        return stream?.use { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
    }
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}
