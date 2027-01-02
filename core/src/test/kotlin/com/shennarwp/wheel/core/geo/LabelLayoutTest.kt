package com.shennarwp.wheel.core.geo

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class LabelLayoutTest {
    private val area = ScreenBox(0f, 0f, 100f, 100f)

    private fun box(left: Int, top: Int, width: Int = 20, height: Int = 10) =
        ScreenBox(left.toFloat(), top.toFloat(), (left + width).toFloat(), (top + height).toFloat())

    @Test
    fun `labels with room take their first place`() {
        assertEquals(listOf<Int?>(0, 0), LabelLayout.choose(listOf(listOf(box(0, 0), box(0, 50)), listOf(box(40, 0), box(40, 50))), emptyList(), area))
    }

    @Test
    fun `a label makes room for another one`() {
        val places = listOf(listOf(box(0, 0), box(0, 50)), listOf(box(10, 5)))
        assertEquals(listOf<Int?>(1, 0), LabelLayout.choose(places, emptyList(), area))
    }

    @Test
    fun `without room the last label is hidden`() {
        assertEquals(listOf(0, null), LabelLayout.choose(listOf(listOf(box(0, 0)), listOf(box(10, 5))), emptyList(), area))
    }

    @Test
    fun `no label covers what is there already`() {
        assertEquals(listOf<Int?>(1), LabelLayout.choose(listOf(listOf(box(0, 0), box(0, 50))), listOf(box(5, 5)), area))
    }

    @Test
    fun `places outside are the last choice`() {
        assertEquals(listOf<Int?>(1), LabelLayout.choose(listOf(listOf(box(90, 0), box(50, 0))), emptyList(), area))
        assertEquals(listOf<Int?>(0), LabelLayout.choose(listOf(listOf(box(90, 0))), emptyList(), area))
    }

    @Test
    fun `a label stays where it is`() {
        val places = listOf(List(16) { box(0, it * 5) })
        assertEquals(listOf<Int?>(15), LabelLayout.choose(places, emptyList(), area, current = listOf(15)))
        assertEquals(listOf<Int?>(0), LabelLayout.choose(places, listOf(box(0, 80)), area, current = listOf(15)))
    }

    @Test
    fun `without an area a label can be anywhere`() {
        assertEquals(listOf<Int?>(0), LabelLayout.choose(listOf(listOf(box(90, 0), box(50, 0))), emptyList(), area = null))
    }

    @Test
    fun `a place that is null is not used`() {
        assertEquals(listOf(1, null), LabelLayout.choose(listOf(listOf(null, box(0, 50)), listOf(null, null)), emptyList(), area))
    }

    @Test
    fun `a box knows the lines that cross it`() {
        val box = box(40, 40)
        assertTrue(box.isCrossedBy(0f, 45f, 100f, 45f))
        assertTrue(box.isCrossedBy(50f, 100f, 50f, 0f))
        assertTrue(box.isCrossedBy(45f, 45f, 45f, 45f))
        assertTrue(box.isCrossedBy(0f, 0f, 100f, 90f))
        // Past a corner, before the box and beside it.
        assertFalse(box.isCrossedBy(0f, 60f, 60f, 0f))
        assertFalse(box.isCrossedBy(0f, 45f, 30f, 45f))
        assertFalse(box.isCrossedBy(0f, 55f, 100f, 55f))
        assertTrue(box.isCrossedBy(0f, 55f, 100f, 55f, margin = 6f))
    }
}
