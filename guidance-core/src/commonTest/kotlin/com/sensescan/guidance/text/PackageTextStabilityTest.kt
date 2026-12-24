package com.sensescan.guidance.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PackageTextStabilityTest {

    private fun lines(vararg texts: String) = texts.mapIndexed { i, t -> RecognizedLine(t, 100 - i, i * 10, 0) }

    @Test
    fun `an empty result is never stable and forgets the previous one`() {
        val gate = PackageTextStability()
        assertNull(gate.feed(lines("DOVE", "Jabon")))
        assertNull(gate.feed(emptyList()))
        assertNull(gate.feed(lines("DOVE", "Jabon")))
    }

    @Test
    fun `the same top lines twice in a row are stable and the later result is returned`() {
        val gate = PackageTextStability()
        assertNull(gate.feed(lines("DOVE", "Jabon", "100 g")))
        val second = lines("dove ", "JABON", "100 g", "extra")
        assertEquals(second, gate.feed(second))
    }

    @Test
    fun `different top lines keep waiting`() {
        val gate = PackageTextStability()
        assertNull(gate.feed(lines("DOV", "Jabon")))
        assertNull(gate.feed(lines("DOVE", "Jabon")))
        assertNull(gate.feed(lines("DOVX", "Jabon")))
    }

    @Test
    fun `text that never settles is accepted after a few analyses`() {
        val gate = PackageTextStability()
        val max = PackageTextStability.MAX_ANALYSES
        val results = (1..max).map { gate.feed(lines("A$it", "B$it")) }
        assertNull(results.dropLast(1).firstOrNull { it != null })
        assertEquals(lines("A$max", "B$max"), results.last())
    }

    @Test
    fun `reset forgets everything`() {
        val gate = PackageTextStability()
        gate.feed(lines("DOVE"))
        gate.reset()
        assertNull(gate.feed(lines("DOVE")))
    }
}
