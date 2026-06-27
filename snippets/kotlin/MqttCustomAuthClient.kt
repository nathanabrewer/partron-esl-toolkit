package com.example.esl.iot

import software.amazon.awssdk.crt.io.SocketOptions
import software.amazon.awssdk.crt.mqtt5.*
import software.amazon.awssdk.crt.mqtt5.packets.*
import software.amazon.awssdk.iot.AwsIotMqtt5ClientBuilder
import software.amazon.awssdk.iot.AwsIotMqtt5ClientBuilder.MqttConnectCustomAuthConfig
import java.util.concurrent.atomic.AtomicBoolean

class MqttCustomAuthClient(
    private val onMessage: (topic: String, payload: ByteArray) -> Unit,
) {
    private var client: Mqtt5Client? = null
    @Volatile private var currentClientId: String? = null
    @Volatile var connected = false; private set

    // Re-applied after every reconnect (clean-session drops them on the broker).
    private val subscriptions = java.util.Collections.synchronizedSet(LinkedHashSet<String>())
    @Volatile private var lastRetained: Pair<String, ByteArray>? = null
    private val resubscribing = AtomicBoolean(false)

    fun connect(
        endpoint: String,      // e.g. IOT_ENDPOINT
        authorizerName: String,
        clientId: String,      // pin to a stable per-device id (NOT a random uuid)
        sessionToken: String,  // validated by the authorizer Lambda; rides the password
        willTopic: String?, willPayload: ByteArray?,
    ) {
        // Idempotent: a 2nd connect() with the same clientId would make the broker
        // evict the live session (SESSION_TAKEN_OVER) — the app flapping vs itself.
        if (client != null && currentClientId == clientId) return

        val lifecycle = object : Mqtt5ClientOptions.LifecycleEvents {
            override fun onAttemptingConnect(c: Mqtt5Client, r: OnAttemptingConnectReturn) {}
            override fun onConnectionSuccess(c: Mqtt5Client, r: OnConnectionSuccessReturn) {
                val isReconnect = subscriptions.isNotEmpty()
                connected = true
                if (isReconnect && resubscribing.compareAndSet(false, true)) {
                    Thread { try { reestablish() } finally { resubscribing.set(false) } }.start()
                }
            }
            override fun onConnectionFailure(c: Mqtt5Client, r: OnConnectionFailureReturn) {
                connected = false
                // Latch "auth_failed" ONLY on a genuine connack auth rejection;
                // treat socket/TLS/DNS/cold-Lambda failures as transient (retry).
            }
            override fun onDisconnection(c: Mqtt5Client, r: OnDisconnectionReturn) { connected = false }
            override fun onStopped(c: Mqtt5Client, r: OnStoppedReturn) { connected = false }
        }

        val auth = MqttConnectCustomAuthConfig().apply {
            if (authorizerName.isNotEmpty()) { this.authorizerName = authorizerName; this.username = "device" }
            this.password = sessionToken.toByteArray(Charsets.UTF_8) // keep out of logs
        }
        val connectProps = ConnectPacket.ConnectPacketBuilder().withClientId(clientId)
        if (willTopic != null && willPayload != null) connectProps.withWill(
            PublishPacket.PublishPacketBuilder().withTopic(willTopic).withPayload(willPayload)
                .withQOS(QOS.AT_LEAST_ONCE).withRetain(true).build())

        // Pin IPv4: on dual-stack, the same clientId over v4 AND v6 evict each other.
        val sock = SocketOptions().apply { domain = SocketOptions.SocketDomain.IPv4 }

        client = AwsIotMqtt5ClientBuilder
            .newWebsocketMqttBuilderWithCustomAuth(endpoint, auth)
            .withConnectProperties(connectProps)
            .withLifeCycleEvents(lifecycle)
            .withPublishEvents(object : Mqtt5ClientOptions.PublishEvents {
                override fun onMessageReceived(c: Mqtt5Client, r: PublishReturn) {
                    r.publishPacket?.let { onMessage(it.topic, it.payload ?: ByteArray(0)) }
                }
            })
            .withSocketOptions(sock).build()
        currentClientId = clientId
        client?.start()
    }

    fun subscribe(topic: String) {
        subscriptions.add(topic)
        client?.subscribe(SubscribePacket.SubscribePacketBuilder()
            .withSubscription(topic, QOS.AT_LEAST_ONCE).build())?.get()
    }

    fun publish(topic: String, payload: ByteArray, retain: Boolean) {
        if (retain) lastRetained = topic to payload
        client?.publish(PublishPacket.PublishPacketBuilder().withTopic(topic)
            .withPayload(payload).withQOS(QOS.AT_LEAST_ONCE).withRetain(retain).build())?.get()
    }

    private fun reestablish() {
        Thread.sleep(750) // let the resumed session settle
        val c = client ?: return
        for (t in synchronized(subscriptions) { subscriptions.toList() })
            runCatching { c.subscribe(SubscribePacket.SubscribePacketBuilder()
                .withSubscription(t, QOS.AT_LEAST_ONCE).build()).get() }
        lastRetained?.let { (t, p) -> runCatching { publish(t, p, true) } }
    }
}
