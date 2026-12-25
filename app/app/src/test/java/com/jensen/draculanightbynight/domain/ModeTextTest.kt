package com.jensen.draculanightbynight.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Welcome and Settings describe the modes in the same words (#224). */
class ModeTextTest {
    private val october = LocalDate.of(2026, 10, 14)

    private fun describe(mode: ReadingMode, today: LocalDate = october) = modeDescription(mode, today)

    @Test
    fun eachModeHasItsName() {
        assertEquals("In the same tempo", modeTitle(ReadingMode.SameTempo(october)))
        assertEquals("On the actual days", modeTitle(ReadingMode.Calendar(2026)))
        assertEquals("Read freely", modeTitle(ReadingMode.Free))
    }

    @Test
    fun theTempoSaysWhichDayIsThe3rdOfMay() {
        assertEquals("Today is 3 May: entries arrive with the story's own gaps between them.", describe(ReadingMode.SameTempo(october)))
        assertEquals("3 May is tomorrow: entries arrive with the story's own gaps between them.", describe(ReadingMode.SameTempo(october.plusDays(1))))
        assertEquals("3 May was 1 September: entries arrive with the story's own gaps between them.", describe(ReadingMode.SameTempo(LocalDate.of(2026, 9, 1))))
        assertEquals("3 May is 1 November: entries arrive with the story's own gaps between them.", describe(ReadingMode.SameTempo(LocalDate.of(2026, 11, 1))))
    }

    @Test
    fun theActualDaysSayTheirSeasonAndWhetherItHasBegun() {
        assertEquals("Each entry arrives on its own date, 3 May – 6 November 2026.", describe(ReadingMode.Calendar(2026)))
        assertEquals(
            "Each entry arrives on its own date, 3 May – 6 November 2027. Nothing unlocks until 3 May.",
            describe(ReadingMode.Calendar(2027), LocalDate.of(2026, 12, 25)),
        )
    }

    @Test
    fun readingFreelyIsEverythingNowInOrderOfDate() =
        assertEquals("Every entry, now. They follow the dates, not the order of the printed book.", describe(ReadingMode.Free))
}
