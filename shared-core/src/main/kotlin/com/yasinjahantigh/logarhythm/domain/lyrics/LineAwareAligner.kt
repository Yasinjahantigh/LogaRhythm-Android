package com.yasinjahantigh.logarhythm.domain.lyrics

import kotlin.math.max
import kotlin.math.min

internal data class LineToken(
    val textToken: TextToken,
    val normalized: String,
    val weight: Double
)

internal data class SpeechWord(
    val originalIndex: Int,
    val normalized: String,
    val startMs: Long,
    val endMs: Long
)

internal data class TokenMatch(
    val tokenIndex: Int,
    val speechPosition: Int,
    val similarity: Double
)

internal data class LinePlacement(
    val speechStart: Int,
    val speechEnd: Int,
    val score: Double,
    val confident: Boolean,
    val matches: List<TokenMatch>
)

internal data class LineAlignmentResult(
    val selected: Map<Int, LinePlacement>,
    val alignedSpeechOriginalIndices: Set<Int>,
    val speechWordCount: Int
)

/**
 * Line-aware whole-song aligner.
 *
 * For each lyric line it independently finds candidate transcript spans where the line's words
 * were actually heard (using a bounded-gap semi-global alignment), then a global monotonic DP
 * assigns line occurrences to non-overlapping transcript spans. Repeated lines therefore map
 * to distinct occurrences in order instead of collapsing onto whichever occurrence the ASR
 * recognized best, and a line whose first words were missed is not anchored only on a late word.
 */
internal object LineAwareAligner {

    private const val NEG = -1e18
    private const val EPS = 1e-9
    private const val MAX_STRONG_PLACEMENTS = 8
    private const val MAX_WEAK_PLACEMENTS = 4
    private const val MAX_RUNS = 18
    private const val WEAK_SCORE_SCALE = 0.10

    private const val STRONG_TEXT_SKIP = 0.14
    private const val STRONG_SPEECH_SKIP = 0.04
    private const val STRONG_MIN_SCORE = 0.05
    private const val WEAK_TEXT_SKIP = 0.08
    private const val WEAK_SPEECH_SKIP = 0.04
    private const val WEAK_MIN_SCORE = 0.02

    private const val SPEECH_GAP_PENALTY = 0.008
    private const val MAX_GAP_PENALTY = 0.35
    private const val CAP_GAP = 44
    private const val FIRST_LINE_OFFSET_PENALTY = 0.0005
    private const val FIRST_LINE_OFFSET_CAP = 0.05

    private val PERSIAN_STOPWORDS = setOf(
        "و", "که", "به", "از", "در", "با", "تو", "من", "او", "ما", "شما", "این", "اون", "آن",
        "یه", "یک", "را", "رو", "هم", "نه", "اگه", "اگر", "تا", "بر", "برای", "همه", "هر",
        "چه", "چی", "کی", "کجا", "چرا", "ولی", "اما", "یا", "منو", "تورو", "بهت", "برات",
        "دل", "چون", "وقتی", "حالا", "باز", "دیگه", "دیگر", "می", "نمی"
    )
    private val ENGLISH_STOPWORDS = setOf(
        "a", "an", "the", "and", "or", "to", "of", "in", "on", "at", "for", "with", "is", "are",
        "was", "were", "be", "been", "am", "i", "you", "he", "she", "it", "we", "they", "me",
        "him", "her", "us", "them", "my", "your", "his", "our", "their", "that", "this", "these",
        "those", "so", "if", "as", "but", "not", "no", "do", "does", "did", "have", "has", "had",
        "will", "would", "can", "could", "just", "from", "by", "all", "oh", "yeah"
    )

    fun align(
        lines: List<List<LineToken>>,
        speechTokens: List<SpeechToken>
    ): LineAlignmentResult {
        val words = ArrayList<SpeechWord>(speechTokens.size)
        speechTokens.forEachIndexed { index, token ->
            val normalized = LyricsTokenizer.normalizeToken(token.text)
            if (normalized.isNotEmpty()) {
                words.add(SpeechWord(index, normalized, token.startMs, token.endMs))
            }
        }
        if (words.isEmpty()) return LineAlignmentResult(emptyMap(), emptySet(), 0)

        val cache = HashMap<String, List<LinePlacement>>()
        val entries = ArrayList<List<LinePlacement>>(lines.size)
        val lyricIndices = ArrayList<Int>(lines.size)

        for (lineIndex in lines.indices) {
            val tokens = lines[lineIndex]
            if (tokens.isEmpty()) continue
            val key = tokens.joinToString("\u0001") { it.normalized }
            val placements = cache.getOrPut(key) { generatePlacements(tokens, words) }
            entries.add(placements)
            lyricIndices.add(lineIndex)
        }
        if (entries.isEmpty()) return LineAlignmentResult(emptyMap(), emptySet(), words.size)

        val selected = selectMonotonic(entries)
        val selectedByLine = HashMap<Int, LinePlacement>()
        val alignedSpeech = HashSet<Int>()
        for (entryIndex in selected.indices) {
            val placement = selected[entryIndex] ?: continue
            val lineIndex = lyricIndices[entryIndex]
            selectedByLine[lineIndex] = placement
            for (m in placement.matches) {
                alignedSpeech.add(words[m.speechPosition].originalIndex)
            }
        }
        return LineAlignmentResult(selectedByLine, alignedSpeech, words.size)
    }

    private fun generatePlacements(tokens: List<LineToken>, words: List<SpeechWord>): List<LinePlacement> {
        val strong = extractPlacements(tokens, words, strong = true)
        val weak = extractPlacements(tokens, words, strong = false)
            .filter { weakPlacement ->
                strong.none { s ->
                    !(weakPlacement.speechEnd < s.speechStart || weakPlacement.speechStart > s.speechEnd)
                }
            }
        return strong + weak
    }

    private fun extractPlacements(
        tokens: List<LineToken>,
        words: List<SpeechWord>,
        strong: Boolean
    ): List<LinePlacement> {
        val matchFloor = if (strong) 0.45 else 0.25
        val textSkipFactor = if (strong) STRONG_TEXT_SKIP else WEAK_TEXT_SKIP
        val speechSkip = if (strong) STRONG_SPEECH_SKIP else WEAK_SPEECH_SKIP
        val minScore = if (strong) STRONG_MIN_SCORE else WEAK_MIN_SCORE
        val maxPlacements = if (strong) MAX_STRONG_PLACEMENTS else MAX_WEAK_PLACEMENTS

        val k = tokens.size
        val m = words.size
        val maxGap = max(4, k + 3)
        val textSkip = DoubleArray(k) { textSkipFactor * tokens[it].weight }
        val prefixSkip = DoubleArray(k + 1)
        for (p in 0 until k) prefixSkip[p + 1] = prefixSkip[p] + textSkip[p]

        // Precompute match similarity/gain for each token-speech pair.
        val sims = Array(k) { DoubleArray(m) }
        val gains = Array(k) { DoubleArray(m) }
        for (p in 0 until k) {
            val token = tokens[p]
            val tokenLen = token.normalized.length
            for (j in 0 until m) {
                var sim = tokenSimilarity(token.normalized, words[j].normalized)
                if (j + 1 < m && words[j].normalized.length < tokenLen) {
                    val combinedLen = words[j].normalized.length + words[j + 1].normalized.length
                    if (combinedLen <= tokenLen + 3) {
                        val mergedSim = tokenSimilarity(token.normalized, words[j].normalized + words[j + 1].normalized)
                        if (mergedSim > sim) sim = mergedSim
                    }
                }
                sims[p][j] = sim
                if (sim >= matchFloor) {
                    gains[p][j] = if (strong) {
                        ((sim - 0.35).coerceAtLeast(0.02) * token.weight)
                    } else {
                        ((sim - matchFloor + 0.03).coerceAtLeast(0.02) * token.weight)
                    }
                } else {
                    gains[p][j] = NEG
                }
            }
        }

        val masked = BooleanArray(m)
        val out = ArrayList<LinePlacement>()
        var runs = 0
        while (out.size < maxPlacements && runs < MAX_RUNS) {
            runs++
            val path = bestPlacement(tokens, gains, sims, masked, textSkip, prefixSkip, speechSkip, maxGap)
                ?: break
            if (path.score < minScore || path.matches.none { it.similarity >= matchFloor }) {
                // The globally best remaining path is already below threshold, so later ones are too.
                if (path.matches.none { it.similarity >= matchFloor }) {
                    maskInterval(masked, path.speechStart, path.speechEnd)
                    continue
                }
                break
            }
            out.add(
                LinePlacement(
                    speechStart = path.speechStart,
                    speechEnd = path.speechEnd,
                    score = path.score,
                    confident = strong,
                    matches = path.matches
                )
            )
            maskInterval(masked, path.speechStart, path.speechEnd)
        }
        return out
    }

    private data class RawPath(
        val speechStart: Int,
        val speechEnd: Int,
        val score: Double,
        val matches: List<TokenMatch>
    )

    private fun maskInterval(masked: BooleanArray, start: Int, end: Int) {
        val from = max(0, start - 1)
        val to = min(masked.lastIndex, end + 1)
        if (from <= to) {
            for (i in from..to) masked[i] = true
        }
    }

    private fun bestPlacement(
        tokens: List<LineToken>,
        gains: Array<DoubleArray>,
        sims: Array<DoubleArray>,
        masked: BooleanArray,
        textSkip: DoubleArray,
        prefixSkip: DoubleArray,
        speechSkip: Double,
        maxGap: Int
    ): RawPath? {
        val k = tokens.size
        val m = masked.size
        val f = Array(k) { DoubleArray(m) { NEG } }
        val prevP = Array(k) { IntArray(m) { -1 } }
        val prevJ = Array(k) { IntArray(m) { -1 } }
        // Pointwise best over earlier line-token rows: F[p'][j] + speechSkip*j + prefixSkip[p'+1]
        val bestPrevVal = DoubleArray(m) { NEG }
        val bestPrevRow = IntArray(m) { -1 }

        val dequeIdx = IntArray(m + 2)
        for (p in 0 until k) {
            var head = 0
            var tail = 0
            for (j in 0 until m) {
                // Add j-1 as a possible previous matched speech position.
                val add = j - 1
                if (add >= 0 && bestPrevVal[add] > NEG / 2) {
                    while (head < tail && bestPrevVal[dequeIdx[tail - 1]] <= bestPrevVal[add] + EPS) tail--
                    dequeIdx[tail++] = add
                }
                val minAllowed = j - maxGap - 1
                while (head < tail && dequeIdx[head] < minAllowed) head++

                if (masked[j] || gains[p][j] <= NEG / 2) continue
                val gain = gains[p][j]
                val startScore = gain - prefixSkip[p]
                var bestScore = startScore
                var chosenPrevP = -1
                var chosenPrevJ = -1
                if (head < tail) {
                    val jp = dequeIdx[head]
                    val prevScore = bestPrevVal[jp] - prefixSkip[p] - speechSkip * j + speechSkip + gain
                    if (prevScore > bestScore + EPS) {
                        bestScore = prevScore
                        chosenPrevP = bestPrevRow[jp]
                        chosenPrevJ = jp
                    }
                }
                f[p][j] = bestScore
                prevP[p][j] = chosenPrevP
                prevJ[p][j] = chosenPrevJ
            }
            // Update pointwise best over rows after finishing this row.
            for (j in 0 until m) {
                if (f[p][j] <= NEG / 2) continue
                val value = f[p][j] + speechSkip * j + prefixSkip[p + 1]
                if (value > bestPrevVal[j] + EPS) {
                    bestPrevVal[j] = value
                    bestPrevRow[j] = p
                }
            }
        }

        var bestEndScore = NEG
        var bestP = -1
        var bestJ = -1
        for (p in 0 until k) {
            val trailingSkip = prefixSkip[k] - prefixSkip[p + 1]
            for (j in 0 until m) {
                if (f[p][j] <= NEG / 2) continue
                val score = f[p][j] - trailingSkip
                if (score > bestEndScore + EPS) {
                    bestEndScore = score
                    bestP = p
                    bestJ = j
                }
            }
        }
        if (bestP < 0) return null

        val matches = ArrayList<TokenMatch>()
        var p = bestP
        var j = bestJ
        while (p >= 0 && j >= 0) {
            matches.add(TokenMatch(p, j, sims[p][j]))
            val np = prevP[p][j]
            val nj = prevJ[p][j]
            p = np
            j = nj
        }
        matches.reverse()
        if (matches.isEmpty()) return null
        return RawPath(
            speechStart = matches.first().speechPosition,
            speechEnd = matches.last().speechPosition,
            score = bestEndScore,
            matches = matches
        )
    }

    private fun selectMonotonic(entries: List<List<LinePlacement>>): Array<LinePlacement?> {
        val lineCount = entries.size
        val m = entries.flatMap { it }.maxOfOrNull { it.speechEnd + 1 }?.coerceAtLeast(1) ?: 1
        val prefixSize = m + 1

        // dp[i][k]: best total score for lines 0 until i whose last placed line ended at exact
        // speech prefix k (k = 0 means no line has been placed yet).
        val dp = Array(lineCount + 1) { DoubleArray(prefixSize) { NEG } }
        val pickPlacement = Array(lineCount + 1) { IntArray(prefixSize) { -1 } }
        val pickPrevJ = Array(lineCount + 1) { IntArray(prefixSize) }
        dp[0][0] = 0.0

        for (i in 1..lineCount) {
            val prevRow = dp[i - 1]
            val curRow = dp[i]
            for (k in 0..m) {
                curRow[k] = prevRow[k]
                pickPlacement[i][k] = -1
                pickPrevJ[i][k] = k
            }

            // O(1) prefix maximum over placed states prevK in 1..k for capped long gaps.
            val prefixMaxVal = DoubleArray(prefixSize) { NEG }
            val prefixMaxIdx = IntArray(prefixSize) { -1 }
            var bestV = NEG
            var bestIdx = -1
            for (k in 1..m) {
                if (prevRow[k] > bestV + EPS) {
                    bestV = prevRow[k]
                    bestIdx = k
                }
                prefixMaxVal[k] = bestV
                prefixMaxIdx[k] = bestIdx
            }

            val placements = entries[i - 1]
            for (pi in placements.indices) {
                val pl = placements[pi]
                val start = pl.speechStart.coerceIn(0, m)
                val endPrefix = (pl.speechEnd + 1).coerceIn(1, m)
                val effectiveScore = if (pl.confident) pl.score else pl.score * WEAK_SCORE_SCALE
                val maxAllowedPenalty = effectiveScore * 0.75

                // Transition from prevK = 0 (this placement is the first placed line).
                val firstPenalty = min(FIRST_LINE_OFFSET_CAP, start * FIRST_LINE_OFFSET_PENALTY)
                    .coerceAtMost(maxAllowedPenalty)
                var bestCand = effectiveScore - firstPenalty
                var bestPrevK = 0

                // Transition from nearby preceding lines prevK in max(1, start - CAP_GAP)..start.
                val nearStart = max(1, start - CAP_GAP)
                for (prevK in nearStart..start) {
                    val prevScore = prevRow[prevK]
                    if (prevScore <= NEG / 2) continue
                    val gapPenalty = ((start - prevK) * SPEECH_GAP_PENALTY)
                        .coerceAtMost(maxAllowedPenalty)
                    val cand = prevScore + effectiveScore - gapPenalty
                    if (cand > bestCand + EPS) {
                        bestCand = cand
                        bestPrevK = prevK
                    }
                }

                // Transition from farther preceding lines prevK in 1 until nearStart (capped penalty).
                val farLimit = nearStart - 1
                if (farLimit >= 1 && prefixMaxVal[farLimit] > NEG / 2) {
                    val gapPenalty = MAX_GAP_PENALTY.coerceAtMost(maxAllowedPenalty)
                    val cand = prefixMaxVal[farLimit] + effectiveScore - gapPenalty
                    if (cand > bestCand + EPS) {
                        bestCand = cand
                        bestPrevK = prefixMaxIdx[farLimit]
                    }
                }

                if (bestCand > curRow[endPrefix] + EPS) {
                    curRow[endPrefix] = bestCand
                    pickPlacement[i][endPrefix] = pi
                    pickPrevJ[i][endPrefix] = bestPrevK
                }
            }
        }

        val lastRow = dp[lineCount]
        var bestK = 0
        var bestScore = lastRow[0]
        for (k in 1..m) {
            if (lastRow[k] > bestScore + EPS) {
                bestScore = lastRow[k]
                bestK = k
            }
        }

        val selected = arrayOfNulls<LinePlacement>(lineCount)
        var i = lineCount
        var k = bestK
        while (i > 0) {
            val pi = pickPlacement[i][k]
            if (pi >= 0) {
                selected[i - 1] = entries[i - 1][pi]
            }
            k = pickPrevJ[i][k]
            i--
        }
        return selected
    }

    fun tokenWeight(normalized: String): Double {
        if (normalized.isEmpty()) return 0.0
        if (normalized.length <= 2) return 0.45
        if (normalized in PERSIAN_STOPWORDS || normalized in ENGLISH_STOPWORDS) return 0.35
        if (normalized.length == 3) return 0.75
        return 1.0
    }

    fun tokenSimilarity(a: String, b: String): Double {
        if (a == b) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val maxLen = max(a.length, b.length)
        if (maxLen <= 2) return 0.0
        val minLen = min(a.length, b.length)
        if (minLen == 1) return 0.0
        val plain = Similarity.score(a, b)
        val foldedA = persianPhoneticKey(a) ?: return plain
        val foldedB = persianPhoneticKey(b) ?: return plain
        val folded = Similarity.score(foldedA, foldedB)
        return max(plain, folded)
    }

    /**
     * Folds Persian/Arabic homophone letters that ASR engines and lyric sites spell
     * interchangeably (س/ص/ث, ز/ذ/ض/ظ, ت/ط, ه/ح, غ/ق, ...) and the silent vav in خواه.
     * Returns null for tokens without Arabic-script characters so English matching is unchanged.
     */
    private fun persianPhoneticKey(token: String): String? {
        var hasPersian = false
        val sb = StringBuilder(token.length)
        for (ch in token) {
            if (ch in '\u0600'..'\u06FF') hasPersian = true
            val mapped = when (ch) {
                '\u062b', '\u0633', '\u0635' -> '\u0633' // ث س ص -> س
                '\u0630', '\u0632', '\u0636', '\u0638' -> '\u0632' // ذ ز ض ظ -> ز
                '\u0637', '\u062a' -> '\u062a' // ط ت -> ت
                '\u062d', '\u0647', '\u0629' -> '\u0647' // ح ه ة -> ه
                '\u0642', '\u063a' -> '\u063a' // ق غ -> غ
                '\u064a', '\u0649', '\u0626', '\u06cc' -> '\u06cc' // Arabic/Persian yeh -> ی
                '\u0643', '\u06a9' -> '\u06a9' // Arabic/Persian kaf -> ک
                '\u0622', '\u0623', '\u0625', '\u0671' -> '\u0627' // alef variants -> ا
                '\u0624', '\u0648' -> '\u0648' // waw variants -> و
                else -> ch
            }
            sb.append(mapped)
        }
        if (!hasPersian) return null
        return sb.toString().replace("\u062e\u0648\u0627", "\u062e\u0627") // خوا -> خا (silent vav)
    }
}
