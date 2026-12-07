package com.yasinjahantigh.logarhythm.data.sync

import com.yasinjahantigh.logarhythm.domain.sync.SyncListeningState

/** Pure helper extracted from SyncManager.kt. Computes a stable key for a listening state. */
fun SyncListeningState.listeningKey(): String =
    "${title}|${artist}|${isPlaying}|${queue.size}|${queueIndex}"

/** Pure helper extracted from SyncManager.kt. Returns "none" for null state. */
fun listeningKeyFor(state: SyncListeningState?): String =
    if (state == null) "none" else state.listeningKey()
