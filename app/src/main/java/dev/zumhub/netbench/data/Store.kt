package dev.zumhub.netbench.data

import android.content.Context
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class Store(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("netbench", Context.MODE_PRIVATE)

    private val json = Json { ignoreUnknownKeys = true }

    fun targets(): List<SavedTarget> = decode(KEY_TARGETS, emptyList())

    fun saveTargets(list: List<SavedTarget>) {
        prefs.edit().putString(KEY_TARGETS, json.encodeToString(list)).apply()
    }

    fun history(): List<RunSummary> = decode(KEY_HISTORY, emptyList())

    fun saveHistory(list: List<RunSummary>) {
        prefs.edit().putString(KEY_HISTORY, json.encodeToString(list)).apply()
    }

    private inline fun <reified T> decode(key: String, fallback: T): T {
        val raw = prefs.getString(key, null) ?: return fallback
        return runCatching { json.decodeFromString<T>(raw) }.getOrNull() ?: fallback
    }

    private companion object {
        const val KEY_TARGETS = "targets"
        const val KEY_HISTORY = "history"
    }
}
