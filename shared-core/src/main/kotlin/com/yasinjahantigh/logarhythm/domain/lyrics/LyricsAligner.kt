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

        val lines = textLines.mapIndexed { lineIndex, originalText ->
            val lineTextTokens = textTokens.count { it.lineIndex == lineIndex }
            val lineMatches = byLine[lineIndex] ?: emptyList()
            if (lineMatches.isEmpty()) {
                SyncedLine(lineIndex, originalText, null, null, 0, lineTextTokens, 0.0, true)
            } else {
                var startMs = lineMatches.minOf { it.speechToken.startMs }
                val rawEndMs = lineMatches.maxOf { it.speechToken.endMs }
                val startInRange = durationMs <= 0 || startMs < durationMs
                if (!startInRange) {
                    SyncedLine(lineIndex, originalText, null, null, 0, lineTextTokens, 0.0, true)
                } else {
                    if (durationMs > 0) startMs = minOf(startMs, durationMs)
                    var endMs = maxOf(rawEndMs, startMs + config.minLineDurationMs)
                    if (durationMs > 0) endMs = minOf(endMs, durationMs)
                    if (endMs <= startMs) {
                        if (durationMs > 0) {
                            // Line is fully consumed by the duration boundary — treat as untimed.
                            SyncedLine(lineIndex, originalText, null, null, 0, lineTextTokens, 0.0, true)
                        } else {
                            endMs = startMs + config.minLineDurationMs
                            SyncedLine(lineIndex, originalText, startMs, endMs, lineMatches.size, lineTextTokens,
                                if (lineTextTokens == 0) 0.0 else lineMatches.size.toDouble() / lineTextTokens,
                                lineMatches.size.toDouble() / lineTextTokens < config.reviewCoverageThreshold)
                        }
                    } else {
                        val lineCoverage = if (lineTextTokens == 0) 0.0 else lineMatches.size.toDouble() / lineTextTokens
                        SyncedLine(lineIndex, originalText, startMs, endMs, lineMatches.size, lineTextTokens,
                            lineCoverage, lineCoverage < config.reviewCoverageThreshold)
                    }
                }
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
