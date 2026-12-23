package com.yasinjahantigh.logarhythm.domain.model

/**
 * Supplies the platform-native tinyasr binding.
 *
 * shared-core stays platform-neutral, so each platform (Android JNI, desktop JNA) provides its
 * own implementation. Returning `null` means "the native library is not available here" — the
 * caller must surface that honestly instead of fabricating a transcript.
 */
interface NativeTinyAsrProvider {

    /** True when the native library can be loaded on this platform right now. */
    fun isAvailable(): Boolean

    /** The binding, or null when the native library is unavailable. */
    fun provide(): NativeTinyAsr?

    /** Human-readable load failure detail when [isAvailable] is false, if known. */
    fun loadError(): String? = null
}
