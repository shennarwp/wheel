package com.shennarwp.wheel.core.geo

/** A rectangle on the screen, with its top above its bottom. */
data class ScreenBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun overlaps(other: ScreenBox): Boolean = left < other.right && other.left < right && top < other.bottom && other.top < bottom

    operator fun contains(other: ScreenBox): Boolean = other.left >= left && other.right <= right && other.top >= top && other.bottom <= bottom

    /** Whether the straight line between two points touches this box, with [margin] around it. */
    fun isCrossedBy(fromX: Float, fromY: Float, toX: Float, toY: Float, margin: Float = 0f): Boolean {
        // The part of the line that is between the sides, and then also between the top and the bottom.
        var first = 0f
        var last = 1f
        fun cut(from: Float, to: Float, low: Float, high: Float): Boolean {
            val length = to - from
            if (length == 0f) return from in low..high
            val one = (low - from) / length
            val other = (high - from) / length
            first = maxOf(first, minOf(one, other))
            last = minOf(last, maxOf(one, other))
            return first <= last
        }
        return cut(fromX, toX, left - margin, right + margin) && cut(fromY, toY, top - margin, bottom + margin)
    }
}

/** Chooses places for labels on a map, so that none covers another. */
object LabelLayout {
    private const val HIDDEN = 100f
    private const val CUT_OFF = 20f

    /** More than the difference between the best and the worst place, so that a label moves only if it has to. */
    private const val MOVED = 5f

    /**
     * For each label the index of one of its [places], or null if it has no room. Earlier labels and earlier places are preferred. A place that is null can't be used.
     * No label covers the [taken] boxes, and places that are not in the [area], if there is one, are the last choice.
     * Labels stay at their [current] places as long as these are free, so that they do not jump while the map moves.
     */
    fun choose(places: List<List<ScreenBox?>>, taken: List<ScreenBox>, area: ScreenBox?, current: List<Int?>? = null): List<Int?> {
        // What each place costs by itself, or null if it is not free.
        val costs = places.mapIndexed { label, boxes ->
            boxes.mapIndexed { index, box ->
                if (box == null || taken.any { it.overlaps(box) }) return@mapIndexed null
                val moved = if (current != null && current.getOrNull(label) != index) MOVED else 0f
                index * 0.2f + moved + if (area == null || box in area) 0f else CUT_OFF
            }
        }
        // The first label is the last one to go.
        fun hidden(label: Int) = HIDDEN * (places.size - label)
        // The least that a label and all after it cost, to give up early.
        val least = FloatArray(places.size + 1)
        for (label in places.indices.reversed()) least[label] = least[label + 1] + (costs[label].filterNotNull().minOrNull() ?: hidden(label))

        var best: List<Int?> = places.map { null }
        var lowest = Float.MAX_VALUE
        fun place(chosen: List<Int?>, boxes: List<ScreenBox>, cost: Float) {
            val label = chosen.size
            if (cost + least[label] >= lowest) return
            if (label == places.size) {
                best = chosen
                lowest = cost
                return
            }
            places[label].forEachIndexed { index, box ->
                val own = costs[label][index]
                if (box == null || own == null || boxes.any { it.overlaps(box) }) return@forEachIndexed
                place(chosen + index, boxes + box, cost + own)
            }
            place(chosen + null, boxes, cost + hidden(label))
        }
        place(emptyList(), emptyList(), 0f)
        return best
    }
}
