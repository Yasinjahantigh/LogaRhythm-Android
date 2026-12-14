package com.yasinjahantigh.logarhythm.domain.model

/**
 * One pinned tinyasr model for the local lyrics-sync engine.
 *
 * URLs deliberately point at an immutable commit SHA (not the mutable `main` branch), so an
 * upstream rewrite of the repo cannot silently change what this app installs. [asrSha256] and
 * [vadSha256] are real hashes measured over the published gzip bytes that this app
 * downloads; the engine gunzips the bytes in memory at load time and discards the archive.
 */
data class TinyAsrModel(
    val id: String,
    val languages: List<String>,
    val displayName: String,
    val asrUrl: String,
    val vadUrl: String,
    val asrSizeBytes: Long,
    val vadSizeBytes: Long,
    val asrSha256: String,
    val vadSha256: String,
    val tinyasrVersion: Int,
    val modelCommitSha: String,
    val license: String,
    val notes: String = ""
) {
    val totalSizeBytes: Long get() = asrSizeBytes + vadSizeBytes
}

/**
 * Versioned registry of models this app can install. Kept compiled into shared-core so the
 * Android and desktop apps always agree on exactly what a "download" means. A future hosted
 * manifest should add its own versioning and is out of scope for this change.
 */
data class TinyAsrManifest(
    val manifestVersion: Int,
    val models: List<TinyAsrModel>
) {
    fun model(id: String): TinyAsrModel? = models.firstOrNull { it.id == id }

    companion object {
        const val MANIFEST_VERSION = 1
        const val TINYASR_COMMIT_SHA = "525b2b7746dc7d08d89227741956cae111c31232"
        const val TINYASR_VERSION = 9

        /** English + Persian (en-fa, 60M). FLEURS 5.87/7.23%, Common Voice 14.29/15.98%. */
        val EN_FA: TinyAsrModel = TinyAsrModel(
            id = "en-fa",
            languages = listOf("en", "fa"),
            displayName = "English + فارسی",
            asrUrl = "https://raw.githubusercontent.com/dkaraush/tinyasr/$TINYASR_COMMIT_SHA/models/en-fa.tzf.gz",
            vadUrl = "https://raw.githubusercontent.com/dkaraush/tinyasr/$TINYASR_COMMIT_SHA/models/silero_vad.onnx.gz",
            asrSizeBytes = 30_111_631L,
            vadSizeBytes = 1_936_861L,
            asrSha256 = "026EC5DA9F9EEDE7619F2C18E1FE2766A389DD6368F998572D2EDC7CB9E36411",
            vadSha256 = "4F4FD094F7D05A852D037C5C190C91FD2C0B87047F4F788DA63AD7322E7FBC13",
            tinyasrVersion = TINYASR_VERSION,
            modelCommitSha = TINYASR_COMMIT_SHA,
            license = "GPL-3.0",
            notes = "en-fa (60M). FLEURS 5.87/7.23%, Common Voice 14.29/15.98%."
        )

        val EN_FA_ONLY = TinyAsrManifest(MANIFEST_VERSION, listOf(EN_FA))
    }
}
