package com.shennarwp.wheel.core.geo

/** A rectangle on the screen, with its top above its bottom. */
data class ScreenBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun overlaps(other: ScreenBox): Boolean = left < other.right && other.left < right && top < other.bottom && other.top < bottom

    operator fun contains(other: ScreenBox): Boolean = other.left >= left && other.right <= right && other.top >= top && other.bottom <= bottom
}

/** Chooses places for labels on a map, so that none covers another. */
object LabelLayout {
    private const val HIDDEN = 100f
    private const val CUT_OFF = 20f
    private const val MOVED = 0.5f

    /**
     * For each label the index of one of its [places], or null if it has no room. Earlier labels and earlier places are preferred.
     * No label covers the [taken] boxes, and places that are not in the [area] are the last choice.
     * Labels stay at their [current] places unless others are clearly better, so that they do not jump while the map moves.
     */
    fun choose(places: List<List<ScreenBox>>, taken: List<ScreenBox>, area: ScreenBox, current: List<Int?>? = null): List<Int?> {
        var best: List<Int?> = places.map { null }
        var lowest = Float.MAX_VALUE
        fun place(chosen: List<Int?>, boxes: List<ScreenBox>, cost: Float) {
            if (cost >= lowest) return
            val label = chosen.size
            if (label == places.size) {
                best = chosen
                lowest = cost
                return
            }
            places[label].forEachIndexed { index, box ->
                if (boxes.any { it.overlaps(box) }) return@forEachIndexed
                val moved = if (current != null && current.getOrNull(label) != index) MOVED else 0f
                place(chosen + index, boxes + box, cost + index * 0.2f + moved + if (box in area) 0f else CUT_OFF)
            }
            // The first label is the last one to go.
            place(chosen + null, boxes, cost + HIDDEN * (places.size - label))
        }
        place(emptyList(), taken, 0f)
        return best
    }
}
