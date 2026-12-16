package com.yasinjahantigh.logarhythm.desktop.update

/** The newest published Windows installer that matches this build. */
data class DesktopAppRelease(
    val versionName: String,
    val versionCode: Int,
    val notes: String,
    val url: String,
    val fileName: String,
    val fileSizeBytes: Long,
    val downloads: Long
)

/** Latest GitHub asset metadata, used only for the update check. */
internal data class DesktopReleaseAsset(
    val name: String,
    val browserDownloadUrl: String,
    val sizeBytes: Long,
    val downloadCount: Long
)

sealed interface DesktopUpdateState {
    data object Hidden : DesktopUpdateState
    data object Checking : DesktopUpdateState
    data class Available(val release: DesktopAppRelease) : DesktopUpdateState
    /** [fraction] is negative while the response size is still unknown. */
    data class Downloading(val release: DesktopAppRelease, val fraction: Float) : DesktopUpdateState
    data class Failed(val release: DesktopAppRelease?) : DesktopUpdateState
}

/** Semantic notices surfaced to the UI as snackbars. */
enum class DesktopUpdateNotice {
    CheckFailed,
    UpToDate,
    InstallerStarted,
    InstallFailed
}

/** Parse "v1.2.3" / "1.2.3" / "1.2.3-rc.1" into a comparable code. */
internal fun parseVersionCode(raw: String): Int? {
    val match = Regex("^v?(\\d+)\\.(\\d+)\\.(\\d+)(?:[-+].*)?$").matchEntire(raw.trim()) ?: return null
    val (major, minor, patch) = match.groupValues.drop(1).map { it.toInt() }
    return major * 10000 + minor * 100 + patch
}
