package com.yasinjahantigh.logarhythm.data.sync

fun interface SyncServerConfigProvider {
    suspend fun getCustomBaseUrl(): String?
}
