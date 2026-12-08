package com.yasinjahantigh.logarhythm.domain.playback

/**
 * Pure queue ordering and edit helpers shared between Android and Desktop.
 */
object QueueOrder {

    /**
     * Keeps the played prefix of [visible] intact and rebuilds only the upcoming part from
     * [original], either shuffled or in canonical order.
     */
    fun <T> shuffleUpcoming(
        visible: List<T>,
        original: List<T>,
        current: T,
        playedCount: Int,
        shuffle: Boolean
    ): List<T> {
        val played = visible.take(playedCount.coerceIn(0, visible.size))
        val remaining = original.toMutableList().apply {
            played.forEach { remove(it) }
            remove(current)
        }
        return played + current + if (shuffle) remaining.shuffled() else remaining
    }

    fun <T> originalOccurrence(order: List<T>, visible: List<T>, index: Int): Int {
        val item = visible[index]
        val occurrence = visible.take(index).count { it == item }
        return order.indices.filter { order[it] == item }.getOrElse(occurrence) { -1 }
    }

    fun <T> insertOriginal(order: List<T>, visible: List<T>, index: Int, item: T): List<T> {
        if (visible.isEmpty()) return order + item
        val anchor = if (index == 0) 0 else index - 1
        val original = originalOccurrence(order, visible, anchor)
        val target = if (original < 0) order.size else original + if (index == 0) 0 else 1
        return order.toMutableList().apply { add(target, item) }
    }
}
