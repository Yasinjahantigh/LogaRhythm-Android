package com.yasinjahantigh.logarhythm.domain.lyrics

/** Diagonal alignment between a text token and a speech token. */
data class AlignedMatch(
    val textToken: TextToken,
    val speechToken: SpeechToken,
    val similarity: Double
)

/** Raw alignment outcome. Speech tokens that never matched anything are reported by index. */
data class AlignResult(
    val matches: List<AlignedMatch>,
    val unmatchedSpeechIndices: List<Int>
)

/**
 * Whole-song monotonic DP over text tokens x speech tokens. Every text token must be either
 * matched to a speech token (with a similarity cost) or skipped, and every speech token must
 * either be consumed or skipped. Line-level proportional timing guidance breaks similarity ties.
 */
object WholeSongAligner {

    private const val MOVE_MATCH = 0
    private const val MOVE_DELETE = 1   // text token skipped
    private const val MOVE_INSERT = 2   // speech token skipped

    fun align(
        textTokens: List<TextToken>,
        speechTokens: List<SpeechToken>,
        config: AlignmentConfig,
        durationMs: Long,
        linesCount: Int
    ): AlignResult {
        val n = textTokens.size
        val m = speechTokens.size
        if (n == 0 || m == 0) return AlignResult(emptyList(), speechTokens.indices.toList())

        val normSpeech = speechTokens.map { SpeechToken(LyricsTokenizer.normalizeToken(it.text), it.startMs, it.endMs) }
        val states = (n + 1) * (m + 1)
        val cost = DoubleArray(states) { Double.POSITIVE_INFINITY }
        val move = IntArray(states) { -1 }
        val matchSim = DoubleArray(states)

        fun idx(i: Int, j: Int) = i * (m + 1) + j

        cost[idx(0, 0)] = 0.0
        for (i in 1..n) {
            cost[idx(i, 0)] = cost[idx(i - 1, 0)] + config.deletePenalty
            move[idx(i, 0)] = MOVE_DELETE
        }
        for (j in 1..m) {
            cost[idx(0, j)] = cost[idx(0, j - 1)] + config.insertPenalty
            move[idx(0, j)] = MOVE_INSERT
        }

        val duration = if (durationMs > 0) durationMs.toDouble() else 0.0
        for (i in 1..n) {
            val lineIndex = textTokens[i - 1].lineIndex
            val expectedMid = if (duration > 0.0 && linesCount > 0)
                ((lineIndex + 0.5) / linesCount) * duration
            else
                0.0
            for (j in 1..m) {
                val sim = Similarity.score(textTokens[i - 1].normalized, normSpeech[j - 1].text)
                val mid = (normSpeech[j - 1].startMs + normSpeech[j - 1].endMs) / 2.0
                val guidance = if (duration > 0.0) config.durationWeight * kotlin.math.abs(mid - expectedMid) / duration else 0.0
                val matchCost = if (normSpeech[j - 1].text.isEmpty()) Double.POSITIVE_INFINITY
                    else (1.0 - sim) * config.matchPenaltyScale + guidance

                val matchCandidate = cost[idx(i - 1, j - 1)] + matchCost
                val deleteCandidate = cost[idx(i - 1, j)] + config.deletePenalty
                val insertCandidate = cost[idx(i, j - 1)] + config.insertPenalty

                // Tie-break: prefer the diagonal (match) on ties, then delete, then insert.
                var best = matchCandidate
                var bestMove = MOVE_MATCH
                var bestSim = sim
                if (deleteCandidate < best - 1e-9) {
                    best = deleteCandidate
                    bestMove = MOVE_DELETE
                    bestSim = 0.0
                }
                if (insertCandidate < best - 1e-9) {
                    best = insertCandidate
                    bestMove = MOVE_INSERT
                    bestSim = 0.0
                }

                cost[idx(i, j)] = best
                move[idx(i, j)] = bestMove
                matchSim[idx(i, j)] = bestSim
            }
        }

        // Backtrack
        val matches = ArrayList<AlignedMatch>()
        val matchedSpeech = BooleanArray(m)
        var i = n
        var j = m
        while (i > 0 && j > 0) {
            when (move[idx(i, j)]) {
                MOVE_MATCH -> {
                    matches.add(AlignedMatch(textTokens[i - 1], SpeechToken(normSpeech[j - 1].text, normSpeech[j - 1].startMs, normSpeech[j - 1].endMs), matchSim[idx(i, j)]))
                    matchedSpeech[j - 1] = true
                    i--
                    j--
                }
                MOVE_DELETE -> i--
                else -> j-- // MOVE_INSERT
            }
        }
        matches.reverse()
        val unmatched = ArrayList<Int>()
        for (k in 0 until m) if (!matchedSpeech[k]) unmatched.add(k)
        return AlignResult(matches, unmatched)
    }
}
