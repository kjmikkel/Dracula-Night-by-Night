package com.jensen.draculanightbynight.domain

import com.jensen.draculanightbynight.TestStory
import com.jensen.draculanightbynight.user.UserState
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Pausing the story. TestStory.small from 14 October: 4 May arrives 15 Oct 14:45, 5 May 16 Oct 10:00, 9 May 20 Oct 10:00. */
class PauseTest {
    private val utc = ZoneOffset.UTC
    private val held = ReadingSettings(ReadingMode.SameTempo(LocalDate.of(2026, 10, 14)), heldAt = Instant.parse("2026-10-15T15:00:00Z"))
    private val later = Instant.parse("2026-11-01T12:00:00Z")

    private fun unlocked(at: Instant, settings: ReadingSettings = held) =
        TestStory.small.entries.filter { UnlockSchedule.isUnlocked(it, settings, at, utc) }.map { it.id }

    @Test
    fun nothingArrivesWhileHeld() = assertEquals(listOf("may03", "may04"), unlocked(later))

    @Test
    fun aClockSetBackBeforeThePauseIsFollowed() = assertEquals(listOf("may03"), unlocked(Instant.parse("2026-10-14T23:00:00Z")))

    @Test
    fun readItNowCountsFromTheHeldMoment() {
        val minutes = SkipAhead.toNext(TestStory.small, UserState(), held, later, utc)
        assertEquals(19 * 60L, minutes)
        assertEquals(listOf("may03", "may04", "may05"), unlocked(later, held.copy(skipAhead = Duration.ofMinutes(minutes))))
    }

    @Test
    fun skippingToADayOrAnEntryCountsFromTheHeldMoment() {
        assertEquals(19 * 60L, SkipAhead.toEndOf(LocalDate.of(1893, 5, 5), TestStory.small, held, later, utc))
        assertEquals(115 * 60L, SkipAhead.toEntry(TestStory.small.entry("may09")!!, held, later, utc))
    }
}
