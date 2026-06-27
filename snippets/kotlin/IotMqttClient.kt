package com.example.esl.iot

import android.util.Log
import kotlinx.coroutines.flow.*
import software.amazon.awssdk.crt.io.SocketOptions
import software.amazon.awssdk.crt.mqtt5.*
import software.amazon.awssdk.crt.mqtt5.Mqtt5ClientOptions.LifecycleEvents
import software.amazon.awssdk.crt.mqtt5.Mqtt5ClientOptions.PublishEvents
import software.amazon.awssdk.crt.mqtt5.packets.ConnAckPacket
import software.amazon.awssdk.crt.mqtt5.packets.ConnectPacket.ConnectPacketBuilder
import software.amazon.awssdk.crt.mqtt5.packets.PublishPacket.PublishPacketBuilder
import software.amazon.awssdk.crt.mqtt5.packets.SubscribePacket.SubscribePacketBuilder
import software.amazon.awssdk.iot.AwsIotMqtt5ClientBuilder
import software.amazon.awssdk.iot.AwsIotMqtt5ClientBuilder.MqttConnectCustomAuthConfig
import java.util.Collections
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * AWS IoT Core MQTT5 client (Device SDK v2 / CRT).
 *  - WSS + token custom authorizer (token in the MQTT password); the authorizer
 *    re-validates on every (re)connect, no client-side refresh.
 *  - OR plain TCP MQTT5 to an anonymous LAN broker (plain=true).
 * State + inbound messages are exposed as coroutine Flows.
 *
 * endpoint examples: "<iot-endpoint>" (AWS) or a LAN host/IP (mosquitto).
 */
class IotMqttClient {

    enum class State { DISCONNECTED, CONNECTING, CONNECTED, INTERRUPTED, AUTH_FAILED }
    data class Message(val topic: String, val payload: String)

    private val _state = MutableStateFlow(State.DISCONNECTED)
    val state: StateFlow<State> = _state.asStateFlow()
    private val _messages = MutableSharedFlow<Message>(extraBufferCapacity = 64)
    val messages: SharedFlow<Message> = _messages.asSharedFlow()

    private var client: Mqtt5Client? = null
    @Volatile private var currentClientId: String? = null
    @Volatile private var connected = false
    private val consecutiveFailures = AtomicInteger(0)
    private val subscriptions = Collections.synchronizedSet(LinkedHashSet<String>())
    @Volatile private var lastRetained: Pair<String, ByteArray>? = null
    private val resubscribing = AtomicBoolean(false)
    val isConnected: Boolean get() = connected

    fun connect(
        endpoint: String,
        authorizerName: String,
        clientId: String,
        token: String,
        willTopic: String? = null,
        willPayload: ByteArray? = null,
        plain: Boolean = false,
        port: Int = 1883,
    ) {
        if (client != null && currentClientId == clientId) {
            if (connected) _state.value = State.CONNECTED
            return // idempotent — a second connect with the same id would self-flap
        }
        disconnect()
        consecutiveFailures.set(0)

        val lifecycle = object : LifecycleEvents {
            override fun onAttemptingConnect(c: Mqtt5Client, r: OnAttemptingConnectReturn) {
                _state.value = State.CONNECTING
            }
            override fun onConnectionSuccess(c: Mqtt5Client, r: OnConnectionSuccessReturn) {
                val isReconnect = subscriptions.isNotEmpty()
                connected = true; consecutiveFailures.set(0); _state.value = State.CONNECTED
                if (isReconnect && resubscribing.compareAndSet(false, true)) {
                    Thread { try { reestablishAfterReconnect() } finally { resubscribing.set(false) } }.start()
                }
            }
            override fun onConnectionFailure(c: Mqtt5Client, r: OnConnectionFailureReturn) {
                connected = false
                val n = consecutiveFailures.incrementAndGet()
                val auth = isAuthRejection(r)
                _state.value = if (auth || n >= AUTH_FAILURE_THRESHOLD) State.AUTH_FAILED else State.INTERRUPTED
            }
            override fun onDisconnection(c: Mqtt5Client, r: OnDisconnectionReturn) {
                connected = false; _state.value = State.INTERRUPTED
            }
            override fun onStopped(c: Mqtt5Client, r: OnStoppedReturn) {
                connected = false; _state.value = State.DISCONNECTED
            }
        }
        val publishEvents = PublishEvents { _, r ->
            val pub = r.publishPacket ?: return@PublishEvents
            _messages.tryEmit(Message(pub.topic, pub.payload?.let { String(it, Charsets.UTF_8) } ?: ""))
        }

        val connectProps = ConnectPacketBuilder().withClientId(clientId)
        if (willTopic != null && willPayload != null) {
            connectProps.withWill(PublishPacketBuilder().withTopic(willTopic).withPayload(willPayload)
                .withQOS(QOS.AT_LEAST_ONCE).withRetain(true).build())
        }
        // IPv4-only — dual-stack can open v4+v6 with one clientId, each evicting
        // the other (SESSION_TAKEN_OVER self-flap).
        val socketOptions = SocketOptions().apply { domain = SocketOptions.SocketDomain.IPv4 }

        val built = if (plain) {
            Mqtt5Client(Mqtt5ClientOptions.Mqtt5ClientOptionsBuilder(endpoint, port.toLong())
                .withConnectOptions(connectProps.build())
                .withLifecycleEvents(lifecycle).withPublishEvents(publishEvents)
                .withSocketOptions(socketOptions).build())
        } else {
            val authConfig = MqttConnectCustomAuthConfig().apply {
                if (authorizerName.isNotEmpty()) { this.authorizerName = authorizerName; this.username = "device" }
                this.password = token.toByteArray(Charsets.UTF_8)
            }
            AwsIotMqtt5ClientBuilder
                .newWebsocketMqttBuilderWithCustomAuth(endpoint, authConfig)
                .withConnectProperties(connectProps)
                .withLifeCycleEvents(lifecycle).withPublishEvents(publishEvents)
                .withSocketOptions(socketOptions).build()
        }
        client = built; currentClientId = clientId
        _state.value = State.CONNECTING; built.start()
    }

    fun subscribe(topic: String) {
        subscriptions.add(topic)
        val c = client ?: return
        runCatching {
            c.subscribe(SubscribePacketBuilder().withSubscription(topic, QOS.AT_LEAST_ONCE).build())
                .get(10, TimeUnit.SECONDS)
        }.onFailure { Log.w(TAG, "subscribe $topic failed: ${it.message}") }
    }

    fun publish(topic: String, payload: ByteArray, retain: Boolean = false) {
        if (retain) lastRetained = topic to payload
        val c = client ?: run { Log.w(TAG, "publish skipped — not connected"); return }
        runCatching {
            c.publish(PublishPacketBuilder().withTopic(topic).withPayload(payload)
                .withQOS(QOS.AT_LEAST_ONCE).withRetain(retain).build()).get(10, TimeUnit.SECONDS)
        }.onFailure { Log.w(TAG, "publish $topic failed: ${it.message}") }
    }

    private fun reestablishAfterReconnect() {
        try { Thread.sleep(750) } catch (_: InterruptedException) { return }
        val c = client ?: return
        if (!connected) return
        synchronized(subscriptions) { subscriptions.toList() }.forEach { t ->
            runCatching {
                c.subscribe(SubscribePacketBuilder().withSubscription(t, QOS.AT_LEAST_ONCE).build())
                    .get(10, TimeUnit.SECONDS)
            }
        }
        lastRetained?.let { (topic, payload) ->
            runCatching {
                c.publish(PublishPacketBuilder().withTopic(topic).withPayload(payload)
                    .withQOS(QOS.AT_LEAST_ONCE).withRetain(true).build()).get(10, TimeUnit.SECONDS)
            }
        }
    }

    fun disconnect() {
        val c = client
        client = null; currentClientId = null; connected = false
        subscriptions.clear(); lastRetained = null
        if (c != null) { runCatching { c.stop() }; runCatching { c.close() } }
        _state.value = State.DISCONNECTED
    }

    private fun isAuthRejection(r: OnConnectionFailureReturn): Boolean {
        val code = r.connAckPacket?.reasonCode ?: return false
        return code == ConnAckPacket.ConnectReasonCode.NOT_AUTHORIZED ||
            code == ConnAckPacket.ConnectReasonCode.BAD_USERNAME_OR_PASSWORD ||
            code == ConnAckPacket.ConnectReasonCode.BANNED
    }

    private companion object { const val TAG = "IotMqttClient"; const val AUTH_FAILURE_THRESHOLD = 3 }
}
