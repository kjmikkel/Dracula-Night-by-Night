package com.jensen.draculanightbynight.domain

import com.jensen.draculanightbynight.TestStory
import com.jensen.draculanightbynight.TestStory.entry
import com.jensen.draculanightbynight.content.Story
import com.jensen.draculanightbynight.user.EntryProgress
import com.jensen.draculanightbynight.user.UserState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** Carrying on after missed days In the same tempo (#231). */
class CatchUpTest {
    private val utc = ZoneOffset.UTC
    private val tempo = ReadingSettings(ReadingMode.SameTempo(LocalDate.of(2026, 10, 1)))

    /** One entry a day from 3 May at 20:00, and a second on 5 May. */
    private val story = Story(
        (3..12).map { entry("may%02d".format(it), 5, it, "20:00", order = it * 2) } + entry("may05b", 5, 5, "21:00", order = 11),
        TestStory.characters,
    )

    private fun opened(vararg ids: String) = UserState(progress = ids.associateWith { EntryProgress(readAtMillis = 1) })

    private fun plan(now: String, user: UserState = opened("may03"), settings: ReadingSettings = tempo) =
        catchUp(story, user, settings, Instant.parse(now), utc)

    @Test
    fun itIsOfferedOnceThreeDaysAreWaiting() {
        assertNull(plan("2026-10-03T22:00:00Z")) // 4 and 5 May wait: two days, three entries
        assertEquals(3, plan("2026-10-04T22:00:00Z")?.days)
    }

    @Test
    fun theFirstUnopenedEntryArrivesTodayAndTheRestFollowIt() {
        val now = Instant.parse("2026-10-06T12:00:00Z")
        val plan = catchUp(story, opened("may03"), tempo, now, utc)!!
        assertEquals(LocalDate.of(2026, 10, 5), plan.startDate) // so 4 May falls on 6 October
        val moved = ReadingSettings(ReadingMode.SameTempo(plan.startDate))
        assertEquals(Instant.parse("2026-10-06T20:00:00Z"), Arrivals.arrivesAt(story.entry("may04")!!, moved, utc))
        assertEquals(Instant.parse("2026-10-07T20:00:00Z"), Arrivals.arrivesAt(story.entry("may05")!!, moved, utc))
        assertEquals(LocalTime.of(20, 0), plan.laterToday)
        assertEquals("4, 5 (two entries) and 6–7 May had arrived", 5, plan.relocked)
    }

    @Test
    fun anEntryWhoseTimeHasPassedTodayStaysReadable() {
        val plan = plan("2026-10-06T22:00:00Z")!!
        assertNull(plan.laterToday)
        assertEquals("5 (two entries) and 6–8 May lock again, 4 May does not", 5, plan.relocked)
    }

    @Test
    fun anEntrySkippedLongAgoDoesNotPullTheStoryBack() {
        val user = opened("may03", "may05", "may05b", "may06", "may07") // 4 May was left out
        assertNull("only 8 May is new", plan("2026-10-06T22:00:00Z", user))
        val plan = plan("2026-10-08T22:00:00Z", user)!!
        assertEquals(LocalDate.of(2026, 10, 3), plan.startDate) // 8 May falls on 8 October
        val moved = ReadingSettings(ReadingMode.SameTempo(plan.startDate))
        assertTrue("4 May stays readable", isReadable(story.entry("may04")!!, moved, user, Instant.parse("2026-10-08T22:00:00Z"), utc))
    }

    @Test
    fun aReaderWhoHasOpenedNothingBeginsToday() =
        assertEquals(LocalDate.of(2026, 10, 9), plan("2026-10-09T12:00:00Z", UserState())?.startDate)

    @Test
    fun daysTheReaderSkippedAheadToAreNotMissed() {
        val ahead = tempo.copy(skipAhead = Duration.ofDays(6))
        assertNull(plan("2026-10-02T22:00:00Z", settings = ahead))
        assertNotNull("but days missed since are", plan("2026-10-06T22:00:00Z", settings = ahead))
    }

    @Test
    fun carryingOnIsNotOfferedWhilePaused() =
        assertNull(plan("2026-10-06T22:00:00Z", settings = tempo.copy(heldAt = Instant.parse("2026-10-06T21:00:00Z"))))

    @Test
    fun theOtherModesHaveNoSuchOffer() {
        assertNull(plan("2026-10-31T12:00:00Z", settings = ReadingSettings(ReadingMode.Calendar(2026))))
        assertNull(plan("2026-10-31T12:00:00Z", settings = ReadingSettings(ReadingMode.Free)))
    }

    @Test
    fun theOfferSaysWhatLocksAgain() {
        val early = CatchUp(LocalDate.of(2026, 10, 5), days = 4, relocked = 5, laterToday = LocalTime.of(20, 0))
        assertEquals(
            "The next entry you haven't opened arrives today at 20:00, and the others follow with the story's own gaps. " +
                "5 entries that have already arrived lock again until their new day. Entries you have opened stay open.",
            carryOnText(early),
        )
        val late = carryOnText(early.copy(laterToday = null))
        assertTrue(late, late.startsWith("The next entry you haven't opened counts as arriving today, and the others follow"))
        assertFalse(late, "today at" in late)
    }
}
