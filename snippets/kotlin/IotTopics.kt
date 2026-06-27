package com.example.esl.iot

/**
 * AWS IoT topic taxonomy for one device/terminal, mirroring exactly what the
 * authorizer Lambda grants. clientId == key == device serial, presented verbatim.
 */
class IotTopics(val prefix: String, val siteId: String, val terminalKey: String) {
    val clientId: String get() = terminalKey
    val base: String get() = "$prefix/site/$siteId/terminal/$terminalKey"
    val globalBase: String get() = "$prefix/global/$clientId"

    // device -> cloud (publish)
    val log: String get() = "$base/log"
    val telemetry: String get() = "$base/telemetry"
    val status: String get() = "$base/status"
    val event: String get() = "$base/event"
    val scan: String get() = "$base/scan"

    // cloud -> device (subscribe)
    val cmdFilter: String get() = "$base/cmd/#"
    val broadcastFilter: String get() = "$prefix/site/$siteId/broadcast/#"
    val configFilter: String get() = "$prefix/site/$siteId/config"
    val dmInboxFilter: String get() = "$prefix/site/$siteId/dm/$terminalKey/#"

    /** Outbound DM; trailing segment locked to our key by the IoT policy. */
    fun dmTo(toKey: String): String = "$prefix/site/$siteId/dm/$toKey/$terminalKey"

    val subscribeFilters: List<String>
        get() = listOf(cmdFilter, broadcastFilter, configFilter, dmInboxFilter)

    companion object {
        /** Scan topic before a terminal is claimed — global namespace on clientId. */
        fun globalScan(prefix: String, clientId: String) = "$prefix/global/$clientId/scan"
    }
}
