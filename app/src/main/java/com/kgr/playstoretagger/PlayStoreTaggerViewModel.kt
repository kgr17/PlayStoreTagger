package com.kgr.playstoretagger

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed class TaggerUiState {
    object Loading : TaggerUiState()
    object NoRoot : TaggerUiState()
    data class Ready(
        val apps: List<AppInfo>,
        val selected: Set<String> = emptySet(),
        val filterMode: FilterMode = FilterMode.NON_PLAY,
        val tagMode: TagMode = TagMode.TAG,
        val searchQuery: String = "",
        val log: String = "",
        val isTagging: Boolean = false,
        val progress: Int = 0,
        val total: Int = 0,
        val currentApp: String = "",
        val done: Boolean = false,
        val doneCount: Int = 0
    ) : TaggerUiState()
}

class PlayStoreTaggerViewModel : ViewModel() {

    private val _uiState = MutableStateFlow<TaggerUiState>(TaggerUiState.Loading)
    val uiState: StateFlow<TaggerUiState> = _uiState

    fun load(context: Context) {
        _uiState.value = TaggerUiState.Loading
        viewModelScope.launch(Dispatchers.IO) {
            val hasRoot = Shell.getShell().isRoot
            if (!hasRoot) {
                _uiState.value = TaggerUiState.NoRoot
                return@launch
            }
            val apps = PlayStoreTaggerManager.loadApps(context)
            _uiState.value = TaggerUiState.Ready(apps = apps)
        }
    }

    fun setFilterMode(mode: FilterMode) {
        val s = _uiState.value as? TaggerUiState.Ready ?: return
        _uiState.value = s.copy(filterMode = mode, selected = emptySet())
    }

    fun setTagMode(mode: TagMode) {
        val s = _uiState.value as? TaggerUiState.Ready ?: return
        val defaultFilter = if (mode == TagMode.UNTAG) FilterMode.ALL else FilterMode.NON_PLAY
        _uiState.value = s.copy(tagMode = mode, filterMode = defaultFilter, selected = emptySet())
    }

    fun setSearchQuery(query: String) {
        val s = _uiState.value as? TaggerUiState.Ready ?: return
        _uiState.value = s.copy(searchQuery = query, selected = emptySet())
    }

    fun toggleSelection(packageName: String) {
        val s = _uiState.value as? TaggerUiState.Ready ?: return
        val newSelected = if (packageName in s.selected)
            s.selected - packageName
        else
            s.selected + packageName
        _uiState.value = s.copy(selected = newSelected)
    }

    fun selectAll(visible: List<AppInfo>) {
        val s = _uiState.value as? TaggerUiState.Ready ?: return
        _uiState.value = s.copy(selected = visible.map { it.packageName }.toSet())
    }

    fun clearSelection() {
        val s = _uiState.value as? TaggerUiState.Ready ?: return
        _uiState.value = s.copy(selected = emptySet())
    }

    fun tagSelected(context: Context) {
        val s = _uiState.value as? TaggerUiState.Ready ?: return
        val toProcess = s.selected.toList()
        if (toProcess.isEmpty()) return

        _uiState.value = s.copy(
            isTagging = true,
            log = "",
            progress = 0,
            total = toProcess.size,
            done = false,
            doneCount = 0
        )

        viewModelScope.launch(Dispatchers.IO) {
            var successCount = 0
            toProcess.forEachIndexed { idx, pkg ->
                val current = _uiState.value as? TaggerUiState.Ready ?: return@launch
                _uiState.value = current.copy(progress = idx + 1, currentApp = pkg)

                val ok = when (current.tagMode) {
                    TagMode.TAG -> PlayStoreTaggerManager.setPlayInstaller(pkg) { line -> appendLog(line) }
                    TagMode.UNTAG -> PlayStoreTaggerManager.clearInstaller(pkg) { line -> appendLog(line) }
                }
                if (ok) successCount++
            }

            val final = _uiState.value as? TaggerUiState.Ready ?: return@launch
            val updatedApps = PlayStoreTaggerManager.loadApps(context)
            _uiState.value = final.copy(
                isTagging = false,
                apps = updatedApps,
                selected = emptySet(),
                done = true,
                doneCount = successCount
            )
        }
    }

    private fun appendLog(line: String) {
        val s = _uiState.value as? TaggerUiState.Ready ?: return
        _uiState.value = s.copy(log = s.log + line)
    }
}
