package com.yasinjahantigh.logarhythm.domain.lyrics

/** Whole-string token similarity used by the whole-song aligner. */
object Similarity {

    /** Returns 1.0 for exact equality, otherwise 1 - levenshtein / max length, clamped to [0, 1]. */
    fun score(a: String, b: String): Double {
        if (a == b) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val maxLen = maxOf(a.length, b.length)
        if (maxLen == 0) return 1.0
        val dist = levenshtein(a, b)
        return (1.0 - dist.toDouble() / maxLen).coerceIn(0.0, 1.0)
    }

    /** Classic Levenshtein distance. Tokens are short (single words), so the full table is fine. */
    fun levenshtein(a: String, b: String): Int {
        val n = a.length
        val m = b.length
        if (n == 0) return m
        if (m == 0) return n
        var prev = IntArray(m + 1) { it }
        var curr = IntArray(m + 1)
        for (i in 1..n) {
            curr[0] = i
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(
                    prev[j] + 1,         // delete from a
                    curr[j - 1] + 1,     // insert into a
                    prev[j - 1] + cost   // substitute
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[m]
    }
}
