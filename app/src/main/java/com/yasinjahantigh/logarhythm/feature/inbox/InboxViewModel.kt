package com.yasinjahantigh.logarhythm.feature.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yasinjahantigh.logarhythm.data.analytics.InboxRepository
import com.yasinjahantigh.logarhythm.data.analytics.InboxSnapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class InboxUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val snapshot: InboxSnapshot = InboxSnapshot(),
    val sendingKey: String? = null,
    val messageSentToken: Int = 0
)

@HiltViewModel
class InboxViewModel @Inject constructor(
    private val repository: InboxRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(InboxUiState())
    val uiState: StateFlow<InboxUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loading = true, error = null)
            repository.fetchInbox().fold(
                onSuccess = { snap ->
                    _uiState.value = _uiState.value.copy(loading = false, snapshot = snap, error = null)
                    if (snap.unreadCount > 0) {
                        repository.markAllRead()
                    }
                },
                onFailure = { err ->
                    _uiState.value = _uiState.value.copy(
                        loading = false,
                        error = err.message ?: "network error"
                    )
                }
            )
        }
    }

    fun vote(broadcastId: Long, optionIdx: Int) {
        viewModelScope.launch {
            repository.votePoll(broadcastId, optionIdx).onSuccess { (counts, total) ->
                val cur = _uiState.value.snapshot
                val updated = cur.broadcasts.map { b ->
                    if (b.id == broadcastId) {
                        b.copy(pollCounts = counts, totalVotes = total, myVote = optionIdx)
                    } else b
                }
                _uiState.value = _uiState.value.copy(snapshot = cur.copy(broadcasts = updated))
            }
        }
    }

    fun sendReply(threadType: String, threadId: String, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val key = "$threadType:$threadId"
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(sendingKey = key)
            repository.sendReply(threadType, threadId, clean).fold(
                onSuccess = {
                    _uiState.value = _uiState.value.copy(
                        sendingKey = null,
                        messageSentToken = _uiState.value.messageSentToken + 1
                    )
                    refresh()
                },
                onFailure = { err ->
                    _uiState.value = _uiState.value.copy(
                        sendingKey = null,
                        error = err.message ?: "failed"
                    )
                }
            )
        }
    }
}
