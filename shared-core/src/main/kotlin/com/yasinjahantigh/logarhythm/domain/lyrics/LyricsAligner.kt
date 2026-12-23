package com.yasinjahantigh.logarhythm.domain.lyrics

import com.yasinjahantigh.logarhythm.data.audio.VocalInterval
import kotlin.math.roundToLong

/**
 * Facade that turns raw text lines plus an ASR transcript into a synchronized result.
 *
 * The expected input is plain lyric lines (the user's source text, one line per song line,
 * e.g. one verse per entry). Source boilerplate and section headers like `[Verse]` are removed
 * before alignment so they never appear in the generated LRC. Every remaining lyric line is
 * preserved verbatim; only the timing metadata is derived. Lines whose tokens were not aligned
 * to the speech are left untimed (`startMs = null`) and reported; the LRC writer later places
 * them from hints, repeated-section timing, or interpolation without discarding their text.
 */
object LyricsAligner {

    fun alignAndBuild(
        textLines: List<String>,
        speechTranscript: SpeechTranscript,
        songDurationMs: Long? = null,
        config: AlignmentConfig = AlignmentConfig(),
        engine: String? = null,
        vocalIntervals: List<VocalInterval> = emptyList()
    ): SyncedLyricsResult {
        val durationMs = songDurationMs ?: speechTranscript.durationMs
        // Clean each supplied line without splitting embedded newlines: callers already split
        // source text into logical lines, and an unusual line must round-trip verbatim.
        val lyricLines = LyricsLineClassifier.expandRepeatMarkers(
            textLines
                .map { it.trim() }
                .filter {
                    it.isNotEmpty() &&
                        !LyricsLineClassifier.isSourceMetadata(it) &&
                        !LyricsLineClassifier.isSectionHeader(it)
                }
        )
        val initialLineTokens = lyricLines.mapIndexed { lineIndex, line ->
            LyricsTokenizer.tokenize(line, lineIndex).map { token ->
                LineToken(token, token.normalized, LineAwareAligner.tokenWeight(token.normalized))
            }
        }

        val alignment = LineAwareAligner.align(initialLineTokens, speechTranscript.tokens)
        val activeSpeechIndexed = speechTranscript.tokens.withIndex().filter { (_, token) ->
            LyricsTokenizer.normalizeToken(token.text).isNotEmpty()
        }
        val activeSpeech = activeSpeechIndexed.map { it.value }
        val activeSpeechOriginalIndices = activeSpeechIndexed.map { it.index }
        val defaultTokenMs = estimateDefaultTokenMs(speechTranscript.tokens)

        val initialBuilt = lyricLines.mapIndexed { lineIndex, originalText ->
            val tokens = initialLineTokens[lineIndex]
            buildSyncedLine(
                lineIndex = lineIndex,
                originalText = originalText,
                tokensCount = tokens.size,
                placement = alignment.selected[lineIndex],
                activeSpeech = activeSpeech,
                durationMs = durationMs,
                config = config,
                defaultTokenMs = defaultTokenMs
            )
        }

        val expanded = expandUnwrittenRepeats(
            built = initialBuilt,
            lineTokens = initialLineTokens,
            selected = alignment.selected,
            alignedSpeechOriginalIndices = alignment.alignedSpeechOriginalIndices,
            activeSpeech = activeSpeech,
            activeSpeechOriginalIndices = activeSpeechOriginalIndices,
            durationMs = durationMs,
            config = config,
            defaultTokenMs = defaultTokenMs
        )
        val finalLyricLines = expanded.lines.map { it.originalText }
        val lineTokens = expanded.lineTokens

        val pruned = pruneCrushedWeakAnchors(expanded.lines)
        val inferred = inferRepeatedBlockTimings(pruned, lineTokens, durationMs)
        // Lines that are still untimed after lexical alignment and repeated-block inference are
        // placed using what the ASR actually heard (or detected vocal-band activity when the ASR
        // missed the words). This keeps unmatched lines inside vocal phrases instead of stretching
        // them over instrumental gaps or putting the whole missing block at the very end.
        val lines = applyTranscriptGuidedFallbacks(
            inferred,
            lineTokens,
            activeSpeech,
            durationMs,
            vocalIntervals
        )

        val totalTextTokens = lineTokens.sumOf { it.size }
        val matchedTokens = lines.sumOf { it.matchedTokens }
        val totalSpeechTokens = speechTranscript.tokens.size
        val unmappedSpeechTokens = (speechTranscript.tokens.size - expanded.alignedSpeechOriginalIndices.size)
            .coerceAtLeast(0)

        val warnings = buildWarnings(
            durationMs, finalLyricLines, lines, matchedTokens, totalTextTokens,
            totalSpeechTokens, unmappedSpeechTokens, config
        )

        return SyncedLyricsResult(
            lines = lines,
            plainText = finalLyricLines.joinToString("\n"),
            totalTextTokens = totalTextTokens,
            matchedTokenCount = matchedTokens,
            totalSpeechTokens = totalSpeechTokens,
            unmappedSpeechTokens = unmappedSpeechTokens,
            engine = engine,
            durationMs = durationMs,
            warnings = warnings
        )
    }

    private data class ExpandedAlignment(
        val lines: List<SyncedLine>,
        val lineTokens: List<List<LineToken>>,
        val alignedSpeechOriginalIndices: Set<Int>
    )

    private data class RepeatMatch(
        val blockIndices: IntRange,
        val matchedLines: List<SyncedLine>,
        val matchedOriginalSpeechIndices: Set<Int>,
        val maxRelativeSpeechEnd: Int,
        val confidentCount: Int,
        val totalMatchedTokens: Int
    )

    private fun buildSyncedLine(
        lineIndex: Int,
        originalText: String,
        tokensCount: Int,
        placement: LinePlacement?,
        activeSpeech: List<SpeechToken>,
        durationMs: Long,
        config: AlignmentConfig,
        defaultTokenMs: Double
    ): SyncedLine {
        if (tokensCount == 0) {
            return SyncedLine(
                lineIndex = lineIndex,
                originalText = originalText,
                startMs = null,
                endMs = null,
                matchedTokens = 0,
                textTokens = 0,
                coverage = 0.0,
                reviewRequired = false
            )
        }
        if (placement == null) {
            return SyncedLine(
                lineIndex = lineIndex,
                originalText = originalText,
                startMs = null,
                endMs = null,
                matchedTokens = 0,
                textTokens = tokensCount,
                coverage = 0.0,
                reviewRequired = true
            )
        }
        val span = placementTimeSpan(placement, tokensCount, activeSpeech, durationMs, config, defaultTokenMs)
        val effectiveMatches = placement.matches.count { it.similarity >= config.matchThreshold }
        return if (placement.confident && effectiveMatches > 0 && span != null) {
            val coverage = effectiveMatches.toDouble() / tokensCount
            SyncedLine(
                lineIndex = lineIndex,
                originalText = originalText,
                startMs = span.first,
                endMs = span.second,
                matchedTokens = effectiveMatches,
                textTokens = tokensCount,
                coverage = coverage,
                reviewRequired = coverage < config.reviewCoverageThreshold
            )
        } else {
            SyncedLine(
                lineIndex = lineIndex,
                originalText = originalText,
                startMs = null,
                endMs = null,
                matchedTokens = 0,
                textTokens = tokensCount,
                coverage = 0.0,
                reviewRequired = true,
                fallbackStartMs = span?.first,
                fallbackEndMs = span?.second
            )
        }
    }

    /**
     * Detects sung repeats (like an unwritten second chorus or repeated hook) that appear in
     * unmapped speech gaps immediately after or between adjacent confident lines, without
     * duplicating blocks into gaps that already belong to untimed lyric lines.
     */
    private fun expandUnwrittenRepeats(
        built: List<SyncedLine>,
        lineTokens: List<List<LineToken>>,
        selected: Map<Int, LinePlacement>,
        alignedSpeechOriginalIndices: Set<Int>,
        activeSpeech: List<SpeechToken>,
        activeSpeechOriginalIndices: List<Int>,
        durationMs: Long,
        config: AlignmentConfig,
        defaultTokenMs: Double
    ): ExpandedAlignment {
        if (built.isEmpty() || activeSpeech.size < MIN_REPEAT_GAP_TOKENS) {
            return ExpandedAlignment(built, lineTokens, alignedSpeechOriginalIndices)
        }

        val confidentIndices = built.indices.filter { idx ->
            built[idx].startMs != null && selected[idx]?.confident == true
        }
        if (confidentIndices.isEmpty()) {
            return ExpandedAlignment(built, lineTokens, alignedSpeechOriginalIndices)
        }

        val insertions = HashMap<Int, MutableList<Pair<SyncedLine, List<LineToken>>>>()
        val updatedAlignedSpeech = HashSet(alignedSpeechOriginalIndices)

        fun tryMatchBlockInGap(
            blockIndices: IntRange,
            gapStartPos: Int,
            gapEndPos: Int
        ): RepeatMatch? {
            if (blockIndices.isEmpty()) return null
            for (idx in blockIndices) {
                if (lineTokens[idx].isEmpty()) return null
            }
            val gapSpeech = activeSpeech.subList(gapStartPos, gapEndPos)
            val blockTokens = blockIndices.map { lineTokens[it] }
            val subAlign = LineAwareAligner.align(blockTokens, gapSpeech)

            val len = blockIndices.count()
            val matchedLines = ArrayList<SyncedLine>(len)
            val matchedSpeechIndices = HashSet<Int>()
            var confidentCount = 0
            var coverageSum = 0.0
            var totalMatchedTokens = 0
            var maxRelEnd = -1

            blockIndices.forEachIndexed { localIdx, origLineIdx ->
                val placement = subAlign.selected[localIdx]
                val line = buildSyncedLine(
                    lineIndex = origLineIdx,
                    originalText = built[origLineIdx].originalText,
                    tokensCount = lineTokens[origLineIdx].size,
                    placement = placement,
                    activeSpeech = gapSpeech,
                    durationMs = durationMs,
                    config = config,
                    defaultTokenMs = defaultTokenMs
                )
                if (line.startMs != null && placement != null) {
                    confidentCount++
                    coverageSum += line.coverage
                    totalMatchedTokens += line.matchedTokens
                    if (placement.speechEnd > maxRelEnd) maxRelEnd = placement.speechEnd
                    for (m in placement.matches) {
                        val activePos = gapStartPos + m.speechPosition
                        if (activePos in activeSpeechOriginalIndices.indices) {
                            matchedSpeechIndices.add(activeSpeechOriginalIndices[activePos])
                        }
                    }
                    matchedLines.add(line)
                } else {
                    // Leave unconfident lines untimed so repeated-block/fallback inference fills them.
                    matchedLines.add(
                        line.copy(
                            startMs = null,
                            endMs = null,
                            fallbackStartMs = null,
                            fallbackEndMs = null
                        )
                    )
                }
            }

            if (maxRelEnd < 0) return null
            if (len == 1) {
                val single = matchedLines[0]
                if (single.startMs == null || single.matchedTokens < 3 || single.coverage < 0.75) {
                    return null
                }
            } else {
                if (confidentCount < 2) return null
                if (confidentCount.toDouble() / len < 0.60) return null
                if (coverageSum / confidentCount < 0.50) return null
            }

            return RepeatMatch(
                blockIndices = blockIndices,
                matchedLines = matchedLines,
                matchedOriginalSpeechIndices = matchedSpeechIndices,
                maxRelativeSpeechEnd = maxRelEnd,
                confidentCount = confidentCount,
                totalMatchedTokens = totalMatchedTokens
            )
        }

        fun findBestRepeatInGap(prevLineIdx: Int, gapStartPos: Int, gapEndPos: Int): RepeatMatch? {
            if (gapEndPos - gapStartPos < MIN_REPEAT_GAP_TOKENS) return null
            val maxSuffixLen = minOf(MAX_REPEAT_BLOCK_LINES, prevLineIdx + 1)
            var bestImmediate: RepeatMatch? = null
            for (len in maxSuffixLen downTo 1) {
                val startIdx = prevLineIdx - len + 1
                val candidate = tryMatchBlockInGap(startIdx..prevLineIdx, gapStartPos, gapEndPos) ?: continue
                if (bestImmediate == null ||
                    candidate.totalMatchedTokens > bestImmediate.totalMatchedTokens ||
                    (candidate.totalMatchedTokens == bestImmediate.totalMatchedTokens &&
                        (candidate.confidentCount > bestImmediate.confidentCount ||
                            (candidate.confidentCount == bestImmediate.confidentCount &&
                                candidate.matchedLines.size < bestImmediate.matchedLines.size)))
                ) {
                    bestImmediate = candidate
                }
            }
            if (bestImmediate != null) return bestImmediate

            // Fall back to earlier contiguous blocks (e.g., an unwritten chorus returning after a verse).
            if (prevLineIdx < 2) return null
            val gapNormWords = ArrayList<String>(gapEndPos - gapStartPos)
            for (pos in gapStartPos until gapEndPos) {
                val norm = LyricsTokenizer.normalizeToken(activeSpeech[pos].text)
                if (norm.isNotEmpty()) gapNormWords.add(norm)
            }
            val lineCanStart = BooleanArray(prevLineIdx)
            for (idx in 0 until prevLineIdx) {
                val toks = lineTokens[idx]
                lineCanStart[idx] = toks.isNotEmpty() && toks.any { tok ->
                    gapNormWords.any { w -> LineAwareAligner.tokenSimilarity(tok.normalized, w) >= 0.45 }
                }
            }

            var bestEarlier: RepeatMatch? = null
            for (startIdx in 0 until prevLineIdx - 1) {
                if (!lineCanStart[startIdx]) continue
                val maxEnd = minOf(prevLineIdx - 1, startIdx + MAX_REPEAT_BLOCK_LINES - 1)
                for (endIdx in maxEnd downTo startIdx + 1) {
                    val candidate = tryMatchBlockInGap(startIdx..endIdx, gapStartPos, gapEndPos) ?: continue
                    if (bestEarlier == null ||
                        candidate.totalMatchedTokens > bestEarlier.totalMatchedTokens ||
                        (candidate.totalMatchedTokens == bestEarlier.totalMatchedTokens &&
                            (candidate.confidentCount > bestEarlier.confidentCount ||
                                (candidate.confidentCount == bestEarlier.confidentCount &&
                                    candidate.matchedLines.size < bestEarlier.matchedLines.size)))
                    ) {
                        bestEarlier = candidate
                    }
                }
            }
            return bestEarlier
        }

        fun scanGap(prevLineIdx: Int, initialStartPos: Int, gapEndPos: Int) {
            var cursor = initialStartPos
            var repeatsInGap = 0
            while (repeatsInGap < MAX_REPEATS_PER_GAP && gapEndPos - cursor >= MIN_REPEAT_GAP_TOKENS) {
                val match = findBestRepeatInGap(prevLineIdx, cursor, gapEndPos) ?: break
                val list = insertions.getOrPut(prevLineIdx) { ArrayList() }
                match.blockIndices.forEachIndexed { offset, origIdx ->
                    list.add(match.matchedLines[offset] to lineTokens[origIdx])
                }
                updatedAlignedSpeech.addAll(match.matchedOriginalSpeechIndices)
                cursor += match.maxRelativeSpeechEnd + 1
                repeatsInGap++
            }
        }

        for (i in 0 until confidentIndices.lastIndex) {
            val prevLineIdx = confidentIndices[i]
            val nextLineIdx = confidentIndices[i + 1]
            // Never duplicate into a gap that already has untimed lyric lines waiting to be placed.
            if (nextLineIdx != prevLineIdx + 1) continue
            val prevPlacement = selected[prevLineIdx] ?: continue
            val nextPlacement = selected[nextLineIdx] ?: continue
            val gapStartPos = prevPlacement.speechEnd + 1
            val gapEndPos = nextPlacement.speechStart
            if (gapEndPos - gapStartPos >= MIN_REPEAT_GAP_TOKENS) {
                scanGap(prevLineIdx, gapStartPos, gapEndPos)
            }
        }

        val lastConfidentIdx = confidentIndices.last()
        if (lastConfidentIdx == built.lastIndex) {
            val lastPlacement = selected[lastConfidentIdx]
            if (lastPlacement != null) {
                val gapStartPos = lastPlacement.speechEnd + 1
                if (activeSpeech.size - gapStartPos >= MIN_REPEAT_GAP_TOKENS) {
                    scanGap(lastConfidentIdx, gapStartPos, activeSpeech.size)
                }
            }
        }

        if (insertions.isEmpty()) {
            return ExpandedAlignment(built, lineTokens, alignedSpeechOriginalIndices)
        }

        val outLines = ArrayList<SyncedLine>(built.size + insertions.values.sumOf { it.size })
        val outTokens = ArrayList<List<LineToken>>(outLines.size)
        for (idx in built.indices) {
            val newIdx = outLines.size
            outLines.add(built[idx].copy(lineIndex = newIdx))
            outTokens.add(lineTokens[idx].map { it.copy(textToken = it.textToken.copy(lineIndex = newIdx)) })
            insertions[idx]?.forEach { (repLine, repTokens) ->
                val repIdx = outLines.size
                outLines.add(repLine.copy(lineIndex = repIdx))
                outTokens.add(repTokens.map { it.copy(textToken = it.textToken.copy(lineIndex = repIdx)) })
            }
        }
        return ExpandedAlignment(outLines, outTokens, updatedAlignedSpeech)
    }

    private const val MIN_REPEAT_GAP_TOKENS = 3
    private const val MAX_REPEAT_BLOCK_LINES = 8
    private const val MAX_REPEATS_PER_GAP = 3

    /**
     * Converts a placement's matched speech tokens into a clamped `(startMs, endMs)` span.
     * Unmatched leading/trailing lyric words are accounted for with the line's own speaking
     * rate so a line whose first word the ASR missed does not start a full word late.
     */
    private fun placementTimeSpan(
        placement: LinePlacement,
        lineTokenCount: Int,
        activeSpeech: List<SpeechToken>,
        durationMs: Long,
        config: AlignmentConfig,
        defaultTokenMs: Double
    ): Pair<Long, Long>? {
        val matches = placement.matches
        if (matches.isEmpty()) return null
        val firstMatch = matches.minByOrNull { it.tokenIndex } ?: return null
        val lastMatch = matches.maxByOrNull { it.tokenIndex } ?: return null
        val firstSpeech = activeSpeech.getOrNull(firstMatch.speechPosition) ?: return null
        val lastSpeech = activeSpeech.getOrNull(lastMatch.speechPosition) ?: return null

        val rawStart = matches.minOf { activeSpeech.getOrNull(it.speechPosition)?.startMs ?: Long.MAX_VALUE }
        val rawEnd = matches.maxOf { activeSpeech.getOrNull(it.speechPosition)?.endMs ?: Long.MIN_VALUE }
        if (rawStart == Long.MAX_VALUE || rawEnd == Long.MIN_VALUE) return null

        val leading = firstMatch.tokenIndex.coerceAtLeast(0)
        val trailing = (lineTokenCount - 1 - lastMatch.tokenIndex).coerceAtLeast(0)
        val tokenSpan = lastMatch.tokenIndex - firstMatch.tokenIndex
        val perTokenMs = if (tokenSpan > 0) {
            ((lastSpeech.endMs - firstSpeech.startMs).toDouble() / (tokenSpan + 1))
                .coerceIn(180.0, 1_400.0)
        } else {
            defaultTokenMs
        }

        var startMs = (rawStart - leading * perTokenMs).roundToLong().coerceAtLeast(0L)
        var endMs = (rawEnd + trailing * perTokenMs).roundToLong().coerceAtLeast(startMs)
        if (durationMs > 0 && startMs >= durationMs) return null
        if (durationMs > 0) {
            startMs = minOf(startMs, durationMs)
            endMs = minOf(endMs, durationMs)
        }
        endMs = maxOf(endMs, startMs + config.minLineDurationMs)
        if (durationMs > 0) endMs = minOf(endMs, durationMs)
        if (endMs <= startMs) {
            if (durationMs > 0) return null
            endMs = startMs + config.minLineDurationMs
        }
        return startMs to endMs
    }

    private fun estimateDefaultTokenMs(tokens: List<SpeechToken>): Double {
        val durations = tokens.mapNotNull { token ->
            (token.endMs - token.startMs).takeIf { it in 60L..2_500L }?.toDouble()
        }.sorted()
        if (durations.isEmpty()) return 450.0
        return durations[durations.size / 2].coerceIn(220.0, 900.0)
    }

    /**
     * Demotes isolated single-word confident matches on long lines (>= 4 tokens) when keeping
     * them crushes neighboring untimed lines (< 450ms per line) while removing them restores
     * comfortable room (>= 900ms per line) between the surrounding strong anchors.
     */
    private fun pruneCrushedWeakAnchors(lines: List<SyncedLine>): List<SyncedLine> {
        if (lines.size < 3) return lines
        val anchors = lines.indices.filter { lines[it].startMs != null }
        if (anchors.size < 3) return lines

        val demoted = HashSet<Int>()
        for (pos in 1 until anchors.lastIndex) {
            val i = anchors[pos]
            val line = lines[i]
            if (line.matchedTokens != 1 || line.textTokens < 4) continue
            val prevIdx = anchors[pos - 1]
            val nextIdx = anchors[pos + 1]
            val prevEnd = lines[prevIdx].endMs ?: lines[prevIdx].startMs ?: continue
            val curStart = line.startMs ?: continue
            val curEnd = line.endMs ?: curStart
            val nextStart = lines[nextIdx].startMs ?: continue

            val leftUntimed = (i - prevIdx - 1).coerceAtLeast(0)
            val rightUntimed = (nextIdx - i - 1).coerceAtLeast(0)
            val leftCrushed = leftUntimed > 0 && (curStart - prevEnd) < leftUntimed * CRUSHED_PER_LINE_MS
            val rightCrushed = rightUntimed > 0 && (nextStart - curEnd) < rightUntimed * CRUSHED_PER_LINE_MS
            if (!leftCrushed && !rightCrushed) continue

            val combinedUntimed = leftUntimed + rightUntimed + 1
            if ((nextStart - prevEnd) >= combinedUntimed * HEALTHY_PER_LINE_MS) {
                demoted.add(i)
            }
        }
        if (demoted.isEmpty()) return lines
        return lines.mapIndexed { idx, line ->
            if (idx in demoted) {
                line.copy(
                    startMs = null,
                    endMs = null,
                    matchedTokens = 0,
                    coverage = 0.0,
                    reviewRequired = true,
                    fallbackStartMs = null,
                    fallbackEndMs = null
                )
            } else {
                line
            }
        }
    }

    private const val CRUSHED_PER_LINE_MS = 450L
    private const val HEALTHY_PER_LINE_MS = 900L

    /**
     * Gives every still-untimed lyric line a positional hint derived from the ASR token
     * timeline inside its surrounding gap, falling back to detected vocal-band intervals when
     * the ASR missed the words entirely (e.g. melodic choruses over loud beats).
     */
    private fun applyTranscriptGuidedFallbacks(
        lines: List<SyncedLine>,
        lineTokens: List<List<LineToken>>,
        speechTokens: List<SpeechToken>,
        durationMs: Long,
        vocalIntervals: List<VocalInterval>
    ): List<SyncedLine> {
        if (lines.isEmpty() || (speechTokens.isEmpty() && vocalIntervals.isEmpty())) return lines
        val lyricPositions = lines.indices.filter { lineTokens[it].isNotEmpty() }
        if (lyricPositions.isEmpty()) return lines
        val active = speechTokens
            .filter { it.endMs >= it.startMs }
            .sortedBy { it.startMs }
        if (active.isEmpty() && vocalIntervals.isEmpty()) return lines

        fun startOf(position: Int): Long? =
            lines[position].startMs ?: lines[position].fallbackStartMs

        fun endOf(position: Int): Long {
            val line = lines[position]
            val start = startOf(position) ?: 0L
            return (line.endMs ?: line.fallbackEndMs ?: start).coerceAtLeast(start)
        }

        fun placeInWindow(
            positions: List<Int>,
            windowStart: Long,
            windowEnd: Long
        ): Map<Int, Pair<Long, Long>>? =
            placeLinesOnSpeech(positions, lineTokens, active, windowStart, windowEnd)
                ?: placeLinesOnVocalIntervals(positions, lineTokens, vocalIntervals, windowStart, windowEnd)

        val anchors = lyricPositions.filter { startOf(it) != null }
        val updates = HashMap<Int, Pair<Long, Long>>()

        if (anchors.isEmpty()) {
            // Without any lexical anchor, only trust the transcript timeline when the engine
            // heard a meaningful amount of speech or we have detected vocal intervals.
            if (active.size < maxOf(4, lyricPositions.size) && vocalIntervals.isEmpty()) return lines
            val windowEnd = when {
                durationMs > 0L -> durationMs
                active.isNotEmpty() -> active.last().endMs
                else -> vocalIntervals.last().endMs
            }
            placeInWindow(lyricPositions, 0L, windowEnd)?.let(updates::putAll)
        } else {
            val firstAnchor = anchors.first()
            val firstStart = startOf(firstAnchor) ?: 0L
            val leading = lyricPositions.filter { it < firstAnchor }
            if (leading.isNotEmpty() && firstStart > 0L) {
                placeInWindow(leading, 0L, firstStart)?.let(updates::putAll)
            }
            for (i in 0 until anchors.lastIndex) {
                val previous = anchors[i]
                val next = anchors[i + 1]
                val between = lyricPositions.filter { it > previous && it < next }
                if (between.isEmpty()) continue
                val start = endOf(previous)
                val end = startOf(next) ?: continue
                if (end <= start) continue
                placeInWindow(between, start, end)?.let(updates::putAll)
            }
            val lastAnchor = anchors.last()
            val trailing = lyricPositions.filter { it > lastAnchor }
            if (trailing.isNotEmpty()) {
                val start = endOf(lastAnchor)
                val end = when {
                    durationMs > 0L -> durationMs
                    active.isNotEmpty() -> active.last().endMs
                    else -> vocalIntervals.last().endMs
                }
                if (end > start) {
                    placeInWindow(trailing, start, end)?.let(updates::putAll)
                }
            }
        }

        if (updates.isEmpty()) return lines
        return lines.mapIndexed { index, line ->
            val hint = updates[index]
            if (hint != null && line.startMs == null && line.fallbackStartMs == null) {
                line.copy(fallbackStartMs = hint.first, fallbackEndMs = hint.second)
            } else {
                line
            }
        }
    }

    private fun placeLinesOnVocalIntervals(
        positions: List<Int>,
        lineTokens: List<List<LineToken>>,
        vocalIntervals: List<VocalInterval>,
        windowStartMs: Long,
        windowEndMs: Long
    ): Map<Int, Pair<Long, Long>>? {
        if (positions.isEmpty() || vocalIntervals.isEmpty()) return null
        val windowStart = windowStartMs.coerceAtLeast(0L)
        val windowEnd = windowEndMs.coerceAtLeast(windowStart)
        if (windowEnd <= windowStart) return null

        val clipped = vocalIntervals.mapNotNull { iv ->
            val s = maxOf(iv.startMs, windowStart)
            val e = minOf(iv.endMs, windowEnd)
            if (e > s) s to e else null
        }.sortedBy { it.first }
        if (clipped.isEmpty()) return null

        val totalActive = clipped.sumOf { it.second - it.first }
        if (totalActive < positions.size * MIN_VOCAL_INTERVAL_PER_LINE_MS) return null

        val weights = positions.map { position ->
            lineTokens[position].sumOf { maxOf(1.0, it.normalized.length.toDouble()) }
        }.let { raw ->
            if (raw.sum() <= 0.0) List(positions.size) { 1.0 } else raw
        }
        val totalWeight = weights.sum()

        fun timeAt(fraction: Double): Long {
            val target = fraction.coerceIn(0.0, 1.0) * totalActive
            var accumulated = 0.0
            for ((start, end) in clipped) {
                val duration = (end - start).toDouble()
                if (target <= accumulated + duration) {
                    return (start + (target - accumulated).coerceIn(0.0, duration))
                        .roundToLong()
                        .coerceIn(windowStart, windowEnd)
                }
                accumulated += duration
            }
            return clipped.last().second
        }

        val out = HashMap<Int, Pair<Long, Long>>(positions.size)
        var cumulative = 0.0
        for (i in positions.indices) {
            val startFraction = cumulative / totalWeight
            cumulative += weights[i]
            val endFraction = cumulative / totalWeight
            val start = timeAt(startFraction)
            val end = maxOf(timeAt(endFraction), start)
            out[positions[i]] = start to end
        }
        return out
    }

    private const val MIN_VOCAL_INTERVAL_PER_LINE_MS = 250L

    private fun placeLinesOnSpeech(
        positions: List<Int>,
        lineTokens: List<List<LineToken>>,
        activeSpeech: List<SpeechToken>,
        windowStartMs: Long,
        windowEndMs: Long
    ): Map<Int, Pair<Long, Long>>? {
        if (positions.isEmpty()) return null
        val windowStart = windowStartMs.coerceAtLeast(0L)
        val windowEnd = windowEndMs.coerceAtLeast(windowStart)
        if (windowEnd <= windowStart) return null
        val tokens = activeSpeech.filter { token ->
            token.startMs >= windowStart && token.startMs < windowEnd && token.endMs > token.startMs
        }
        if (tokens.isEmpty()) return null
        val intervals = tokens.map { token ->
            val start = maxOf(token.startMs, windowStart)
            val end = minOf(maxOf(token.endMs, token.startMs + 1L), windowEnd)
            start to end
        }.filter { it.second > it.first }
        if (intervals.isEmpty()) return null
        val totalActive = intervals.sumOf { it.second - it.first }
        if (totalActive <= 0L) return null

        val weights = positions.map { position ->
            lineTokens[position].sumOf { maxOf(1.0, it.normalized.length.toDouble()) }
        }.let { raw ->
            if (raw.sum() <= 0.0) List(positions.size) { 1.0 } else raw
        }
        val totalWeight = weights.sum()

        if (totalActive < positions.size * MIN_FALLBACK_ACTIVE_MS) {
            val vocalStart = intervals.first().first
            val vocalEnd = intervals.last().second
            if (vocalEnd - vocalStart < positions.size * MIN_FALLBACK_SPAN_MS) return null
            val out = HashMap<Int, Pair<Long, Long>>(positions.size)
            var cumulative = 0.0
            for (i in positions.indices) {
                val startFraction = (cumulative / totalWeight).coerceIn(0.0, 1.0)
                cumulative += weights[i]
                val endFraction = (cumulative / totalWeight).coerceIn(0.0, 1.0)
                val start = (vocalStart + (startFraction * (vocalEnd - vocalStart)).roundToLong())
                    .coerceIn(vocalStart, vocalEnd)
                val end = maxOf(
                    (vocalStart + (endFraction * (vocalEnd - vocalStart)).roundToLong())
                        .coerceIn(vocalStart, vocalEnd),
                    start
                )
                out[positions[i]] = start to end
            }
            return out
        }

        fun timeAt(fraction: Double): Long {
            val target = fraction.coerceIn(0.0, 1.0) * totalActive
            var accumulated = 0.0
            for ((start, end) in intervals) {
                val duration = (end - start).toDouble()
                if (target <= accumulated + duration) {
                    return (start + (target - accumulated).coerceIn(0.0, duration))
                        .roundToLong()
                        .coerceIn(windowStart, windowEnd)
                }
                accumulated += duration
            }
            return windowEnd
        }

        val out = HashMap<Int, Pair<Long, Long>>(positions.size)
        var cumulative = 0.0
        for (i in positions.indices) {
            val startFraction = cumulative / totalWeight
            cumulative += weights[i]
            val endFraction = cumulative / totalWeight
            val start = timeAt(startFraction)
            val end = maxOf(timeAt(endFraction), start)
            out[positions[i]] = start to end
        }
        return out
    }

    private const val MIN_FALLBACK_ACTIVE_MS = 80.0
    private const val MIN_FALLBACK_SPAN_MS = 150L

    /**
     * Fills unmatched lines from a repeated lyric block (typically a chorus): if the same
     * consecutive line sequence occurs more than once and one occurrence has timed neighbours,
     * the learned time offset places the missing lines of the other occurrence.
     *
     * The inference is symmetric: it works when the first occurrence was recognised and the
     * second was not (the common case for a chorus that repeats late in a song) as well as when
     * only the later occurrence was recognised. A line that already has a confident match is
     * never moved; a weak positional hint is replaced only when the block offset is anchored by
     * confident lines, because a guess based on another guess can drift.
     */
    private fun inferRepeatedBlockTimings(
        lines: List<SyncedLine>,
        lineTokens: List<List<LineToken>>,
        durationMs: Long
    ): List<SyncedLine> {
        if (lines.isEmpty()) return lines
        val lyricPositions = lines.indices.filter { lineTokens[it].isNotEmpty() }
        if (lyricPositions.size < 2) return lines
        val signatures = lyricPositions.map { lineTokens[it].joinToString(" ") { token -> token.normalized } }

        fun timeStart(line: SyncedLine): Long? = line.startMs ?: line.fallbackStartMs
        fun timeEnd(line: SyncedLine): Long? = line.endMs ?: line.fallbackEndMs ?: timeStart(line)
        fun strongEnd(line: SyncedLine): Long = line.endMs ?: line.startMs ?: 0L

        data class Inference(val target: Int, val start: Long, val end: Long, val anchors: Int)
        val inferences = ArrayList<Inference>()

        fun strongLineAt(position: Int): SyncedLine? {
            if (position !in lyricPositions.indices) return null
            val line = lines[lyricPositions[position]]
            return if (line.startMs != null) line else null
        }

        val n = lyricPositions.size
        for (a in 0 until n) {
            for (b in a + 1 until n) {
                if (signatures[a] != signatures[b]) continue
                var run = 0
                while (a + run < n && b + run < n && signatures[a + run] == signatures[b + run]) run++
                if (run < 2) continue
                // Overlapping runs ("A A A") are one occurrence, not two.
                if (b < a + run) continue
                val aLines = (0 until run).map { lines[lyricPositions[a + it]] }
                val bLines = (0 until run).map { lines[lyricPositions[b + it]] }

                // 1) Offset inference: at least one corresponding line is timed in both
                //    occurrences. Prefer offsets measured between confidently matched lines.
                val strongOffsets = ArrayList<Long>()
                val hintOffsets = ArrayList<Long>()
                for (k in 0 until run) {
                    val la = aLines[k]
                    val lb = bLines[k]
                    if (la.startMs != null && lb.startMs != null) {
                        strongOffsets.add(la.startMs - lb.startMs)
                    } else {
                        val ta = timeStart(la)
                        val tb = timeStart(lb)
                        if (ta != null && tb != null) hintOffsets.add(ta - tb)
                    }
                }
                val strongAnchored = strongOffsets.isNotEmpty()
                val offsets = if (strongAnchored) strongOffsets else hintOffsets
                if (offsets.isNotEmpty()) {
                    offsets.sort()
                    val offset = offsets[offsets.size / 2]
                    val anchorCount = offsets.size
                    for (k in 0 until run) {
                        val la = aLines[k]
                        val lb = bLines[k]
                        if (la.startMs == null && (strongAnchored || la.fallbackStartMs == null)) {
                            val tb = timeStart(lb) ?: continue
                            val start = (tb + offset).coerceAtLeast(0L)
                            val end = ((timeEnd(lb) ?: tb) + offset).coerceAtLeast(start)
                            inferences.add(Inference(la.lineIndex, start, end, anchorCount))
                        }
                        if (lb.startMs == null && (strongAnchored || lb.fallbackStartMs == null)) {
                            val ta = timeStart(la) ?: continue
                            val start = (ta - offset).coerceAtLeast(0L)
                            val end = ((timeEnd(la) ?: ta) - offset).coerceAtLeast(start)
                            inferences.add(Inference(lb.lineIndex, start, end, anchorCount))
                        }
                    }
                }

                // 2) Pattern inference: one occurrence is fully timed while the other has
                //    untimed lines. Reuse the timed occurrence's internal line offsets instead
                //    of inventing a uniform stride for the missing block. This handles the case
                //    where a whole repeated chorus was not recognised at all.
                val aTimed = aLines.all { it.startMs != null }
                val bTimed = bLines.all { it.startMs != null }
                if (aTimed == bTimed) continue
                // Adjacent runs are one continuous repetition; the learned gaps would include
                // the other block and distort the placement.
                if (b <= a + run) continue
                val source = if (aTimed) aLines else bLines
                val target = if (aTimed) bLines else aLines
                val sourcePosition = if (aTimed) a else b
                val targetPosition = if (aTimed) b else a
                if (target.none { it.startMs == null }) continue
                val sourceStart = source.first().startMs ?: continue
                val sourceEnd = strongEnd(source.last())
                val sourceDuration = (sourceEnd - sourceStart).coerceAtLeast(0L)
                val relativeStarts = source.map { (it.startMs ?: sourceStart) - sourceStart }
                val relativeEnds = source.map { strongEnd(it) - sourceStart }

                val sourcePrevious = strongLineAt(sourcePosition - 1)
                val sourceNext = strongLineAt(sourcePosition + run)
                val gapBefore = sourcePrevious?.let { (sourceStart - strongEnd(it)).coerceAtLeast(0L) }
                val gapAfter = sourceNext?.let { (sourceNext.startMs!! - sourceEnd).coerceAtLeast(0L) }

                val targetPrevious = strongLineAt(targetPosition - 1)
                val targetNext = strongLineAt(targetPosition + run)
                val candidateFromPrevious = if (targetPrevious != null && gapBefore != null) {
                    strongEnd(targetPrevious) + gapBefore
                } else null
                val candidateFromNext = if (targetNext != null && gapAfter != null) {
                    targetNext.startMs!! - gapAfter - sourceDuration
                } else null

                // Lines already matched inside the target block are the strongest anchors.
                val internal = target.mapIndexedNotNull { k, line ->
                    line.startMs?.let { it - relativeStarts[k] }
                }
                var chosen: Long = if (internal.isNotEmpty()) {
                    internal.sorted()[internal.size / 2]
                } else {
                    when {
                        candidateFromPrevious != null && candidateFromNext != null -> {
                            // The next confident line is normally the section boundary after
                            // the block; use it unless the previous anchor is clearly more
                            // reliable. This avoids anchoring a missed chorus to a mis-timed
                            // line that actually belongs inside the chorus.
                            val previous = targetPrevious!!
                            val next = targetNext!!
                            if (previous.coverage > next.coverage + 0.25) candidateFromPrevious
                            else candidateFromNext
                        }
                        else -> candidateFromPrevious ?: candidateFromNext ?: continue
                    }
                }
                chosen = chosen.coerceAtLeast(0L)

                if (internal.isEmpty()) {
                    if (targetPrevious != null) chosen = maxOf(chosen, strongEnd(targetPrevious))
                    if (targetNext != null) {
                        val nextStart = targetNext.startMs!!
                        val latestStart = (nextStart - sourceDuration).coerceAtLeast(0L)
                        if (chosen > latestStart) chosen = latestStart
                        // Not enough room between the surrounding anchors: leave the block
                        // to the normal interpolation instead of overlapping a real line.
                        if (chosen + sourceDuration > nextStart) continue
                    }
                }
                if (durationMs > 0L) {
                    chosen = chosen.coerceAtMost((durationMs - sourceDuration).coerceAtLeast(0L))
                }

                for (k in target.indices) {
                    val line = target[k]
                    if (line.startMs != null) continue
                    val start = (chosen + relativeStarts[k]).coerceAtLeast(0L)
                    val end = (chosen + relativeEnds[k]).coerceAtLeast(start)
                    inferences.add(Inference(line.lineIndex, start, end, 100 + run))
                }
            }
        }
        if (inferences.isEmpty()) return lines
        val bestByLine = inferences
            .sortedWith(compareByDescending<Inference> { it.anchors }.thenBy { it.start })
            .distinctBy { it.target }
            .associateBy { it.target }
        return lines.map { line ->
            val inf = bestByLine[line.lineIndex] ?: return@map line
            line.copy(
                startMs = null,
                endMs = null,
                fallbackStartMs = inf.start,
                fallbackEndMs = inf.end
            )
        }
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
        val untimed = lines.count { it.startMs == null && it.textTokens > 0 }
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
