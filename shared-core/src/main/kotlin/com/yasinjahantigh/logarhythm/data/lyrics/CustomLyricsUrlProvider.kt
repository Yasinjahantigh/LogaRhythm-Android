package com.yasinjahantigh.logarhythm.data.lyrics

fun interface CustomLyricsUrlProvider {
    suspend fun getCustomUrl(): String?
}
