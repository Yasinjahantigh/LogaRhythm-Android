package com.yasinjahantigh.logarhythm.domain.taste

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InterestClustersTest {

    private fun sample(id: String, energy: Float, valence: Float, weight: Double = 1.0) = InterestSample(
        trackId = id,
        artistKey = "artist-$id",
        genreKey = "genre",
        features = floatArrayOf(energy, valence, 0.2f, 0.5f, 0.6f, 0.8f, 0.1f),
        weight = weight
    )

    @Test
    fun `small library is never split into fake clusters`() {
        val samples = (1..5).map { sample("t$it", 0.1f, 0.2f) }
        val model = InterestClusterModel.build(samples)
        assertEquals(1, model.count)
        assertTrue(!model.isMultiInterest)
    }

    @Test
    fun `two distinct listening areas become two clusters`() {
        val samples = buildList {
            (1..8).forEach { add(sample("calm$it", 0.10f, 0.25f)) }
            (1..8).forEach { add(sample("loud$it", 0.90f, 0.80f)) }
        }
        val model = InterestClusterModel.build(samples)

        assertEquals(2, model.count)
        assertTrue(model.isMultiInterest)
        val calm = model.clusterOf("calm1")
        val loud = model.clusterOf("loud1")
        assertNotNull(calm)
        assertNotNull(loud)
        assertTrue(calm != loud)
        assertEquals(model.clusterOf("calm2"), calm)
        assertEquals(model.clusterOf("loud7"), loud)
    }

    @Test
    fun `empty input yields the empty model`() {
        val model = InterestClusterModel.build(emptyList())
        assertTrue(model.isEmpty)
        assertEquals(0, model.count)
        assertNull(model.clusterOf("missing"))
    }

    @Test
    fun `cluster ids are ranked by weight`() {
        val samples = buildList {
            (1..8).forEach { add(sample("calm$it", 0.10f, 0.25f, weight = 0.2)) }
            (1..8).forEach { add(sample("loud$it", 0.90f, 0.80f, weight = 3.0)) }
        }
        val model = InterestClusterModel.build(samples)
        assertEquals(2, model.count)
        assertEquals(listOf(0, 1), model.rankedClusterIds())
        assertTrue(model.clusters[0].weight > model.clusters[1].weight)
        assertEquals(3, model.clusters[0].topArtists.size)
    }
}