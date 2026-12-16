package com.yasinjahantigh.logarhythm.domain.lyrics

/**
 * Facade that turns raw text lines plus an ASR transcript into a synchronized result.
 *
 * The expected input is plain lyric lines (the user's source text, one line per song line,
 * e.g. one verse per entry). The output preserves every original line verbatim; only the
 * timing metadata is derived. Lines whose tokens were not aligned to the speech are left
 * untimed (`startMs = null`) and reported; the LRC writer later estimates their timestamps
 * without discarding their text.
 */
object LyricsAligner {

    fun alignAndBuild(
        textLines: List<String>,
        speechTranscript: SpeechTranscript,
        songDurationMs: Long? = null,
        config: AlignmentConfig = AlignmentConfig(),
        engine: String? = null
    ): SyncedLyricsResult {
        val durationMs = songDurationMs ?: speechTranscript.durationMs
        val textTokens = LyricsTokenizer.tokenizeLines(textLines)
        val alignResult = WholeSongAligner.align(
            textTokens,
            speechTranscript.tokens,
            config,
            durationMs,
            textLines.size
        )

        val effective = alignResult.matches.filter { it.similarity >= config.matchThreshold }
        val byLine = effective.groupBy { it.textToken.lineIndex }
        val rawByLine = alignResult.matches.groupBy { it.textToken.lineIndex }

        val lines = textLines.mapIndexed { lineIndex, originalText ->
            val lineTextTokens = textTokens.count { it.lineIndex == lineIndex }
            val lineMatches = byLine[lineIndex] ?: emptyList()
            if (lineMatches.isNotEmpty()) {
                val span = lineTimeSpan(lineMatches, durationMs, config)
                if (span != null) {
                    val lineCoverage = if (lineTextTokens == 0) 0.0 else lineMatches.size.toDouble() / lineTextTokens
                    SyncedLine(
                        lineIndex, originalText, span.first, span.second, lineMatches.size, lineTextTokens,
                        lineCoverage, lineCoverage < config.reviewCoverageThreshold
                    )
                } else {
                    SyncedLine(lineIndex, originalText, null, null, 0, lineTextTokens, 0.0, true)
                }
            } else {
                // No confident match, but the monotonic DP still crossed some speech tokens with
                // this line's words. Keep that low-confidence position as an interpolation hint
                // so LRC timestamps stay near where the words were heard instead of jumping
                // across instrumental breaks/outros. Coverage/review flags stay unchanged.
                val hintMatches = rawByLine[lineIndex].orEmpty()
                    .filter { it.similarity >= config.timingFallbackThreshold }
                val hint = if (hintMatches.isEmpty()) null else lineTimeSpan(hintMatches, durationMs, config)
                SyncedLine(
                    lineIndex = lineIndex,
                    originalText = originalText,
                    startMs = null,
                    endMs = null,
                    matchedTokens = 0,
                    textTokens = lineTextTokens,
                    coverage = 0.0,
                    reviewRequired = true,
                    fallbackStartMs = hint?.first,
                    fallbackEndMs = hint?.second
                )
            }
        }

        val matchedTokens = effective.size
        val totalTextTokens = textTokens.size
        val totalSpeechTokens = speechTranscript.tokens.size
        val unmappedSpeechTokens = alignResult.unmatchedSpeechIndices.size

        val warnings = buildWarnings(
            durationMs, textLines, lines, matchedTokens, totalTextTokens,
            totalSpeechTokens, unmappedSpeechTokens, config
        )

        return SyncedLyricsResult(
            lines = lines,
            plainText = textLines.joinToString("\n"),
            totalTextTokens = totalTextTokens,
            matchedTokenCount = matchedTokens,
            totalSpeechTokens = totalSpeechTokens,
            unmappedSpeechTokens = unmappedSpeechTokens,
            engine = engine,
            durationMs = durationMs,
            warnings = warnings
        )
    }

    /**
     * Converts a line's matched speech tokens into a clamped `(startMs, endMs)` span, or null
     * when the line falls completely outside a known song duration.
     */
    private fun lineTimeSpan(
        matches: List<AlignedMatch>,
        durationMs: Long,
        config: AlignmentConfig
    ): Pair<Long, Long>? {
        if (matches.isEmpty()) return null
        var startMs = matches.minOf { it.speechToken.startMs }
        val rawEndMs = matches.maxOf { it.speechToken.endMs }
        if (durationMs > 0 && startMs >= durationMs) return null
        if (durationMs > 0) startMs = minOf(startMs, durationMs)
        var endMs = maxOf(rawEndMs, startMs + config.minLineDurationMs)
        if (durationMs > 0) endMs = minOf(endMs, durationMs)
        if (endMs <= startMs) {
            if (durationMs > 0) return null
            endMs = startMs + config.minLineDurationMs
        }
        return startMs to endMs
    }

    private fun buildWarnings(
        durationMs: Long,
        textLines: List<String>,
        lines: List<SyncedLine>,
        matchedTokens: Int,
        totalTextTokens: Int,
        totalSpeechTokens: Int,
        unmappedSpeechTokens: Int,
        config: AlignmentConfig
    ): List<String> {
        val warnings = ArrayList<String>()
        if (totalSpeechTokens == 0) {
            warnings.add("No speech tokens were produced; all lines are unmatched.")
        }
        val untimed = lines.count { it.startMs == null }
        if (untimed > 0) {
            warnings.add("$untimed of ${textLines.size} lines could not be synchronized.")
        }
        if (durationMs > 0 && totalTextTokens > 0) {
            val coverage = matchedTokens.toDouble() / totalTextTokens
            if (coverage < config.reviewCoverageThreshold) {
                warnings.add("Overall coverage is %.0f%%, below the %.0f%% review threshold.".format(coverage * 100, config.reviewCoverageThreshold * 100))
            }
        }
        if (totalSpeechTokens > 0 && unmappedSpeechTokens.toDouble() / totalSpeechTokens > 0.25) {
            warnings.add("$unmappedSpeechTokens of $totalSpeechTokens speech tokens (%.0f%%) could not be matched to any text line.".format(unmappedSpeechTokens * 100.0 / totalSpeechTokens))
        }
        return warnings
    }
}
