package com.example.esl.scanner

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.atomic.AtomicInteger

/**
 * App-wide event bus for barcode scans. Every hardware-engine receiver and the
 * camera fallback emit here; any foreground screen subscribes and reacts.
 */
object ScannerBus {
    data class Event(
        val data: String,
        val codeType: String?,
        val timestampMs: Long = System.currentTimeMillis(),
    )

    private val _events = MutableSharedFlow<Event>(replay = 0, extraBufferCapacity = 16)
    val events: SharedFlow<Event> get() = _events.asSharedFlow()

    fun emit(event: Event) { _events.tryEmit(event) }

    // A screen that wants to consume scans for a custom flow pushes an intercept
    // on onResume and pops it on onPause. While any intercept is active, the
    // default "open detail on match" handler stays out of the way.
    private val interceptCount = AtomicInteger(0)
    val isIntercepting: Boolean get() = interceptCount.get() > 0
    fun pushIntercept() { interceptCount.incrementAndGet() }
    fun popIntercept() { if (interceptCount.decrementAndGet() < 0) interceptCount.set(0) }
}
