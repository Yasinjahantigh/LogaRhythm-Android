package com.yasinjahantigh.logarhythm.domain.taste

import com.yasinjahantigh.logarhythm.domain.curation.TrackCuration
import com.yasinjahantigh.logarhythm.domain.model.Track
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** One listened track reduced to the handful of numbers the on-device clustering needs. */
data class InterestSample(
    val trackId: String,
    val artistKey: String,
    val genreKey: String,
    val features: FloatArray,
    val weight: Double
) {
    override fun equals(other: Any?): Boolean =
        other is InterestSample && other.trackId == trackId && other.features.contentEquals(features)

    override fun hashCode(): Int = trackId.hashCode() * 31 + features.contentHashCode()
}

/** A group of tracks the listener keeps returning to; not a genre label, just behaviour. */
data class InterestCluster(
    val id: Int,
    val centroid: FloatArray,
    val weight: Double,
    val trackIds: List<String>,
    val topArtists: List<String>,
    val topGenreKeys: List<String>
) {
    override fun equals(other: Any?): Boolean = other is InterestCluster && other.id == id

    override fun hashCode(): Int = id
}

/**
 * Lightweight multi-interest model: at most [MAX_CLUSTERS] groups of behaviour, computed in pure Kotlin.
 *
 * Rules that keep it honest and cheap:
 *  - a small library is never split into fake clusters (one cluster until there is enough evidence),
 *  - no per-track vectors are kept after the build, only the cluster centroids + a trackId -> cluster map,
 *  - the session itself is not a cluster; only stable listening history is clustered.
 */
class InterestClusterModel private constructor(
    val clusters: List<InterestCluster>,
    private val assignment: Map<String, Int>
) {
    val count: Int get() = clusters.size

    val isEmpty: Boolean get() = clusters.isEmpty()

    /** True when the listener genuinely has more than one distinct area of taste. */
    val isMultiInterest: Boolean get() = clusters.size >= 2

    fun clusterOf(trackId: String): Int? = assignment[trackId]

    /** Cluster ids ranked by weight; used to interleave different taste areas in a queue. */
    fun rankedClusterIds(): List<Int> = clusters.sortedByDescending { it.weight }.map { it.id }

    /** 0..1 similarity of a track to its closest interest cluster. */
    fun fitScore(track: Track, hour: Int = 12): Double {
        if (clusters.isEmpty()) return 0.0
        val vector = featuresOf(track, hour) ?: return 0.0
        var best = 0.0
        for (cluster in clusters) {
            val sim = 1.0 - (distance(vector, cluster.centroid) / MAX_DISTANCE)
            if (sim > best) best = sim
        }
        return best.coerceIn(0.0, 1.0)
    }

    /** Small boost for a track that belongs to a strong cluster and is not already covered today. */
    fun clusterBoost(track: Track, hour: Int = 12): Double {
        if (clusters.size < 2) return 0.0
        val fit = fitScore(track, hour)
        if (fit < 0.55) return 0.0
        return (fit - 0.55) * 1.2
    }


    companion object {
        const val MAX_CLUSTERS = 4
        private const val MIN_SAMPLES_FOR_SPLIT = 12
        private const val MIN_SAMPLES_PER_CLUSTER = 6
        private const val ITERATIONS = 8
        private const val FEATURE_COUNT = 7
        private const val MAX_DISTANCE = 2.0

        val EMPTY = InterestClusterModel(emptyList(), emptyMap())

        fun build(samples: List<InterestSample>, maxClusters: Int = MAX_CLUSTERS): InterestClusterModel {
            val usable = samples.filter { it.features.size == FEATURE_COUNT && it.weight > 0.0 }
            if (usable.isEmpty()) return EMPTY
            if (usable.size < MIN_SAMPLES_FOR_SPLIT) {
                return singleCluster(usable)
            }
            val k = (usable.size / MIN_SAMPLES_PER_CLUSTER).coerceIn(2, maxClusters.coerceAtLeast(1))
            var centroids = initialCentroids(usable, k)
            var assignment = IntArray(usable.size)
            repeat(ITERATIONS) {
                var changed = false
                for (i in usable.indices) {
                    val best = nearest(usable[i].features, centroids)
                    if (assignment[i] != best) {
                        assignment[i] = best
                        changed = true
                    }
                }
                val sums = Array(centroids.size) { DoubleArray(FEATURE_COUNT) }
                val weights = DoubleArray(centroids.size)
                for (i in usable.indices) {
                    val c = assignment[i]
                    val w = usable[i].weight
                    weights[c] += w
                    for (f in 0 until FEATURE_COUNT) sums[c][f] += usable[i].features[f] * w
                }
                val next = ArrayList<FloatArray>(centroids.size)
                for (c in centroids.indices) {
                    if (weights[c] <= 0.0) continue
                    val vector = FloatArray(FEATURE_COUNT) { f -> (sums[c][f] / weights[c]).toFloat() }
                    next.add(vector)
                }
                if (next.isEmpty()) return singleCluster(usable)
                if (!changed && next.size == centroids.size) {
                    centroids = next.toTypedArray()
                    return@repeat
                }
                centroids = next.toTypedArray()
            }
            // Re-assign against the final centroid set, drop clusters that ended up empty.
            val finalAssign = IntArray(usable.size) { i -> nearest(usable[i].features, centroids) }
            val used = finalAssign.toSortedSet()
            if (used.size < 2) return singleCluster(usable)
            val remap = HashMap<Int, Int>()
            used.forEachIndexed { index, old -> remap[old] = index }

            val clusterWeights = DoubleArray(used.size)
            val clusterTrackIds = Array(used.size) { ArrayList<String>() }
            val artistWeights = Array(used.size) { HashMap<String, Double>() }
            val genreWeights = Array(used.size) { HashMap<String, Double>() }
            val assignmentMap = HashMap<String, Int>(usable.size)
            for (i in usable.indices) {
                val c = remap.getValue(finalAssign[i])
                val sample = usable[i]
                clusterWeights[c] += sample.weight
                clusterTrackIds[c].add(sample.trackId)
                if (sample.artistKey.isNotEmpty()) {
                    artistWeights[c][sample.artistKey] = (artistWeights[c][sample.artistKey] ?: 0.0) + sample.weight
                }
                if (sample.genreKey.isNotEmpty()) {
                    genreWeights[c][sample.genreKey] = (genreWeights[c][sample.genreKey] ?: 0.0) + sample.weight
                }
                assignmentMap[sample.trackId] = c
            }
            val clusters = used.mapIndexed { index, old ->
                InterestCluster(
                    id = index,
                    centroid = centroids[old],
                    weight = clusterWeights[index],
                    trackIds = clusterTrackIds[index],
                    topArtists = artistWeights[index].entries
                        .sortedByDescending { it.value }
                        .take(3)
                        .map { it.key },
                    topGenreKeys = genreWeights[index].entries
                        .sortedByDescending { it.value }
                        .take(2)
                        .map { it.key }
                )
            }.sortedByDescending { it.weight }
            return InterestClusterModel(clusters, assignmentMap)
        }

        /** Feature vector used by both the profiler and [fitScore]; null when the track is unusable. */
        fun featuresOf(track: Track, hour: Int): FloatArray? {
            val dna = TrackCuration.analyzeTrackDna(track)
            val h = ((hour % 24) + 24) % 24
            val angle = h / 24.0 * 2.0 * Math.PI
            val era = if (track.year in 1920..2100) (track.year - 1950) / 100.0 else 0.0
            return floatArrayOf(
                dna.energyScore,
                dna.moodValence,
                dna.acousticScore,
                dna.danceabilityScore,
                (((sin(angle) + 1.0) / 2.0).toFloat()),
                (((cos(angle) + 1.0) / 2.0).toFloat()),
                era.coerceIn(-1.0, 1.0).toFloat()
            )
        }

        private fun singleCluster(samples: List<InterestSample>): InterestClusterModel {
            if (samples.isEmpty()) return EMPTY
            var weight = 0.0
            val ids = ArrayList<String>(samples.size)
            val artistWeights = HashMap<String, Double>()
            val genreWeights = HashMap<String, Double>()
            val centroid = DoubleArray(FEATURE_COUNT)
            for (sample in samples) {
                weight += sample.weight
                ids.add(sample.trackId)
                for (f in 0 until FEATURE_COUNT) centroid[f] += sample.features[f] * sample.weight
                if (sample.artistKey.isNotEmpty()) {
                    artistWeights[sample.artistKey] = (artistWeights[sample.artistKey] ?: 0.0) + sample.weight
                }
                if (sample.genreKey.isNotEmpty()) {
                    genreWeights[sample.genreKey] = (genreWeights[sample.genreKey] ?: 0.0) + sample.weight
                }
            }
            if (weight <= 0.0) return EMPTY
            val cluster = InterestCluster(
                id = 0,
                centroid = FloatArray(FEATURE_COUNT) { f -> (centroid[f] / weight).toFloat() },
                weight = weight,
                trackIds = ids,
                topArtists = artistWeights.entries.sortedByDescending { it.value }.take(3).map { it.key },
                topGenreKeys = genreWeights.entries.sortedByDescending { it.value }.take(2).map { it.key }
            )
            return InterestClusterModel(listOf(cluster), ids.associateWith { 0 })
        }

        private fun initialCentroids(samples: List<InterestSample>, k: Int): Array<FloatArray> {
            val chosen = ArrayList<FloatArray>(k)
            val first = samples.maxByOrNull { it.weight } ?: samples.first()
            chosen.add(first.features)
            while (chosen.size < k) {
                var bestSample: InterestSample? = null
                var bestDistance = -1.0
                for (sample in samples) {
                    val d = chosen.minOf { distance(sample.features, it) }
                    if (d > bestDistance) {
                        bestDistance = d
                        bestSample = sample
                    }
                }
                chosen.add(bestSample?.features ?: break)
            }
            return chosen.toTypedArray()
        }

        private fun nearest(vector: FloatArray, centroids: Array<FloatArray>): Int {
            var best = 0
            var bestDistance = Double.MAX_VALUE
            for (i in centroids.indices) {
                val d = distance(vector, centroids[i])
                if (d < bestDistance) {
                    bestDistance = d
                    best = i
                }
            }
            return best
        }

        private fun distance(a: FloatArray, b: FloatArray): Double {
            var sum = 0.0
            for (i in 0 until minOf(a.size, b.size)) {
                val diff = (a[i] - b[i]).toDouble()
                sum += diff * diff
            }
            return kotlin.math.sqrt(sum)
        }

        /** Unit helper for tests and diagnostics. */
        internal fun normalizedDistance(a: FloatArray, b: FloatArray): Double = abs(distance(a, b) / MAX_DISTANCE)
    }
}
