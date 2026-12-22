package dev.zumhub.netbench

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.zumhub.netbench.data.RunSummary
import dev.zumhub.netbench.data.SavedTarget
import dev.zumhub.netbench.data.Store
import dev.zumhub.netbench.engine.LoadEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class BenchViewModel(app: Application) : AndroidViewModel(app) {

    private val store = Store(app)

    private val _targets = MutableStateFlow(store.targets())
    val targets: StateFlow<List<SavedTarget>> = _targets.asStateFlow()

    private val _history = MutableStateFlow(store.history())
    val history: StateFlow<List<RunSummary>> = _history.asStateFlow()

    val engine = LoadEngine(viewModelScope) { summary ->
        val updated = (listOf(summary) + _history.value).take(50)
        _history.value = updated
        store.saveHistory(updated)
    }

    fun addTarget(name: String, url: String) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return
        val updated = _targets.value.filterNot { it.url == trimmed } +
            SavedTarget(name.ifBlank { trimmed }, trimmed)
        _targets.value = updated
        store.saveTargets(updated)
    }

    fun removeTarget(url: String) {
        val updated = _targets.value.filterNot { it.url == url }
        _targets.value = updated
        store.saveTargets(updated)
    }

    fun deleteRun(id: Long) {
        val updated = _history.value.filterNot { it.id == id }
        _history.value = updated
        store.saveHistory(updated)
    }

    fun clearHistory() {
        _history.value = emptyList()
        store.saveHistory(emptyList())
    }
}
