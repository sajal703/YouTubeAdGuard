package com.example.youtubeadguard.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Strictly local, opt-in ring buffer storing the last 25 ad-detection events
 * (timestamps, action type, and matched resource ID or short tag only).
 * Never records video titles, search queries, or account information.
 */
object DiagnosticsLog {

    private const val MAX_ENTRIES = 25
    private val entries = ArrayDeque<String>(MAX_ENTRIES)
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Synchronized
    fun record(eventType: String, detail: String) {
        val timestamp = timeFormat.format(Date())
        if (entries.size >= MAX_ENTRIES) {
            entries.removeFirst()
        }
        entries.addLast("[$timestamp] $eventType — $detail")
    }

    @Synchronized
    fun snapshot(): List<String> = entries.toList().asReversed()

    @Synchronized
    fun formatText(): String {
        val items = snapshot()
        return if (items.isEmpty()) "" else items.joinToString("\n")
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }
}
