package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.recording.LookupTries.Kind
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LookupTriesTest {
    private val counts = mutableMapOf<String, Int>()
    private val tries = LookupTries({ counts[it] ?: 0 }, { key, count -> counts[key] = count })

    @Test
    fun givesUpAfterFindingNothingSeveralTimes() {
        repeat(LookupTries.MAX) {
            assertTrue(tries.isWorthIt(Kind.DETAILS, "a"))
            tries.foundNothing(Kind.DETAILS, "a")
        }
        assertFalse(tries.isWorthIt(Kind.DETAILS, "a"))
        assertTrue(tries.isWorthIt(Kind.WEATHER, "a"))
        assertTrue(tries.isWorthIt(Kind.DETAILS, "b"))
    }

    @Test
    fun startsOverWhenSomethingIsFound() {
        repeat(LookupTries.MAX - 1) { tries.foundNothing(Kind.DETAILS, "a") }
        tries.foundSomething(Kind.DETAILS, "a")
        tries.foundNothing(Kind.DETAILS, "a")
        assertTrue(tries.isWorthIt(Kind.DETAILS, "a"))
    }
}
