package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.android.util.ConnectivityObserver
import com.femexfut.android.util.ConnectivityStatus
import com.femexfut.sync.SyncManager
import com.femexfut.sync.SyncState
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class SyncUiState(
    val syncState: SyncState = SyncState.IDLE,
    val isOnline: Boolean = true,
    val lastSyncTime: String? = null,
    val progress: String = ""
)

class SyncViewModel(
    private val syncManager: SyncManager,
    private val connectivityObserver: ConnectivityObserver
) : ViewModel() {

    private val _uiState = MutableStateFlow(SyncUiState())
    val uiState: StateFlow<SyncUiState> = _uiState.asStateFlow()

    init {
        // Observe sync state
        viewModelScope.launch {
            syncManager.syncState.collect { state ->
                _uiState.value = _uiState.value.copy(syncState = state)
            }
        }

        // Observe last sync time
        viewModelScope.launch {
            syncManager.lastSyncTime.collect { time ->
                _uiState.value = _uiState.value.copy(lastSyncTime = time)
            }
        }

        // Observe sync progress
        viewModelScope.launch {
            syncManager.syncProgress.collect { progress ->
                _uiState.value = _uiState.value.copy(progress = progress)
            }
        }

        // Observe connectivity and auto-sync when coming back online
        viewModelScope.launch {
            connectivityObserver.observe.collect { status ->
                val isOnline = status == ConnectivityStatus.AVAILABLE
                val wasOffline = !_uiState.value.isOnline
                _uiState.value = _uiState.value.copy(isOnline = isOnline)

                // Auto-sync when reconnecting
                if (isOnline && wasOffline) {
                    syncNow()
                }
            }
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            syncManager.performSync()
        }
    }
}
