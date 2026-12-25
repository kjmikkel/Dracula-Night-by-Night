package com.jensen.draculanightbynight.domain

import com.jensen.draculanightbynight.TestStory
import com.jensen.draculanightbynight.TestStory.entry
import com.jensen.draculanightbynight.content.Entry
import com.jensen.draculanightbynight.content.decodeStory
import com.jensen.draculanightbynight.user.UserState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

/** Pausing the story. TestStory.small from 14 October: 4 May arrives 15 Oct 14:45, 5 May 16 Oct 10:00, 9 May 20 Oct 10:00. */
class PauseTest {
    private val utc = ZoneOffset.UTC
    private val copenhagen = ZoneId.of("Europe/Copenhagen")
    private val held = ReadingSettings(ReadingMode.SameTempo(LocalDate.of(2026, 10, 14)), heldAt = Instant.parse("2026-10-15T15:00:00Z"))
    private val later = Instant.parse("2026-11-01T12:00:00Z")

    private fun unlocked(at: Instant, settings: ReadingSettings = held) =
        TestStory.small.entries.filter { UnlockSchedule.isUnlocked(it, settings, at, utc) }.map { it.id }

    @Test
    fun nothingArrivesWhileHeld() = assertEquals(listOf("may03", "may04"), unlocked(later))

    @Test
    fun aClockSetBackDuringThePauseChangesNothing() = assertEquals(listOf("may03", "may04"), unlocked(Instant.parse("2026-10-14T23:00:00Z")))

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

    private fun paused(start: String, at: ZonedDateTime, aheadMinutes: Long = 0) = UserState()
        .withMode(ReadingMode.SameTempo(LocalDate.parse(start)))
        .copy(pausedAt = at.toInstant().toEpochMilli(), pausedZone = at.zone.id, skipAheadMinutes = aheadMinutes)

    /** The start date after a story begun on 1 October is paused and resumed at these times. */
    private fun startAfter(paused: String, resumed: String, zone: ZoneId = utc): String {
        fun at(text: String) = LocalDateTime.parse(text).atZone(zone)
        val state = paused("2026-10-01", at(paused)).resumed(at(resumed))
        assertNull(state.pausedAt)
        return state.tempoStart!!
    }

    @Test
    fun resumingMovesTheStoryOnByWholeDays() {
        assertEquals("2026-10-07", startAfter("2026-10-12T20:00", "2026-10-19T08:00"))
        assertEquals("2026-10-08", startAfter("2026-10-12T20:00", "2026-10-19T20:00"))
    }

    @Test
    fun aPauseUnderADayKeepsTheStartDate() = assertEquals("2026-10-01", startAfter("2026-10-12T20:00", "2026-10-13T19:00"))

    @Test
    fun aClockSetBackNeverMovesTheStoryBack() = assertEquals("2026-10-01", startAfter("2026-10-12T20:00", "2026-10-10T08:00"))

    @Test
    fun daysAreCountedByTheClockOnTheWall() {
        assertEquals("2026-10-03", startAfter("2026-10-24T20:00", "2026-10-26T20:00", copenhagen)) // 49 hours
        assertEquals("2026-10-02", startAfter("2027-03-27T20:00", "2027-03-28T20:00", copenhagen)) // 23 hours
    }

    @Test
    fun theHeadStartIsKept() {
        val state = paused("2026-10-01", ZonedDateTime.parse("2026-10-12T20:00Z"), aheadMinutes = 90)
        assertEquals(90L, state.resumed(ZonedDateTime.parse("2026-10-19T08:00Z")).skipAheadMinutes)
    }

    @Test
    fun resumingWithoutAPauseChangesNothing() {
        val state = UserState().withMode(ReadingMode.SameTempo(LocalDate.of(2026, 10, 1)))
        assertEquals(state, state.resumed(ZonedDateTime.parse("2026-10-19T08:00Z")))
    }

    private val realStory by lazy {
        val out = File("../../data/out")
        decodeStory(File(out, "entries.json").readText(), File(out, "characters.json").readText())
    }

    /** Pauses the real story every few hours for two months, over both clock changes, and shows [check] each resuming. */
    private fun sweep(zone: ZoneId, check: (case: String, before: UserState, after: UserState, now: ZonedDateTime) -> Unit) {
        for (start in listOf("2026-09-25", "2027-02-20")) for (hours in 0L until 60 * 24 step 5) {
            val at = LocalDate.parse(start).atStartOfDay(zone).plusHours(hours)
            // Whole days by the clock on the wall as well: over a clock change they are not a multiple of 24 hours.
            val resumed = listOf(1L, 23, 25, 79, 240).map { at.plusHours(it) } + listOf(1L, 10).map { at.plusDays(it) }
            for (now in resumed) for (aheadHours in listOf(0L, 12, 72)) {
                val before = paused(start, at, aheadHours * 60)
                check("paused $at until $now, $aheadHours h ahead", before, before.resumed(now), now)
            }
        }
    }

    private fun arrived(entry: Entry, user: UserState, now: ZonedDateTime) = UnlockSchedule.isUnlocked(entry, user.settings!!, now.toInstant(), now.zone)

    @Test
    fun noArrivedEntryEverLocks() = sweep(copenhagen) { case, before, after, now ->
        val locked = realStory.entries.filter { arrived(it, before, now) && !arrived(it, after, now) }
        assertTrue("$case: locked ${locked.map { it.id }}", locked.isEmpty())
    }

    @Test
    fun noArrivedEntryLocksWhenResumingInAnotherZone() {
        for (zone in listOf("America/New_York", "Asia/Tokyo")) sweep(copenhagen) { case, before, _, home ->
            val now = home.withZoneSameInstant(ZoneId.of(zone))
            // Resuming before the clock there has passed the pause can't give back the hours lost on the way.
            val clear = Instant.ofEpochMilli(before.pausedAt!!).atZone(copenhagen).toLocalDateTime().plusHours(2)
            if (now.toLocalDateTime().isBefore(clear)) return@sweep
            val after = before.resumed(now)
            val locked = realStory.entries.filter { arrived(it, before, now) && !arrived(it, after, now) }
            assertTrue("$case in $zone: locked ${locked.map { it.id }}", locked.isEmpty())
        }
    }

    @Test
    fun pausingInTheHourTheClocksRepeatLocksNothing() {
        // 25 October 2026: 02:00 to 03:00 comes twice in Copenhagen. An entry due at 02:50 arrives the first time round.
        val entry = entry("late", 5, 3, "02:50")
        val at = Instant.parse("2026-10-25T01:10:00Z").atZone(copenhagen) // 02:10, the second time round
        val before = paused("2026-10-25", at)
        val now = at.plusDays(7).plusMinutes(10) // 02:20
        assertTrue(arrived(entry, before, now))
        assertTrue(arrived(entry, before.resumed(now), now))
    }

    @Test
    fun aHeadStartOverTheLostHourLocksNothing() {
        // The clocks skip an hour on 28 March 2027, so twelve hours ahead of 20:00 reached 09:00, not 08:00.
        val entry = entry("early", 5, 3, "08:30")
        val at = LocalDateTime.parse("2027-03-27T20:00").atZone(copenhagen)
        val before = paused("2027-03-28", at, aheadMinutes = 12 * 60)
        val now = at.plusDays(10)
        assertTrue(arrived(entry, before, now))
        assertTrue(arrived(entry, before.resumed(now), now))
    }

    /** The entries of a story from 14 October, paused in Copenhagen at [pausedAt], that have arrived in [zone] at [now] there. */
    private fun arrivedAbroad(pausedAt: String, zone: String, now: String, change: (UserState, ZonedDateTime) -> UserState = { user, _ -> user }): List<String> {
        val there = LocalDateTime.parse(now).atZone(ZoneId.of(zone))
        val user = change(paused("2026-10-14", LocalDateTime.parse(pausedAt).atZone(copenhagen)), there)
        return TestStory.small.entries.filter { arrived(it, user, there) }.map { it.id }
    }

    @Test
    fun flyingWestDuringAPauseLocksNothing() {
        // 4 May arrived at 14:45 in Copenhagen, when it was 08:45 in New York.
        assertEquals(listOf("may03", "may04"), arrivedAbroad("2026-10-15T15:00", "America/New_York", "2026-10-15T12:00"))
        assertEquals(listOf("may03", "may04"), arrivedAbroad("2026-10-15T15:00", "America/New_York", "2026-10-22T10:00"))
        assertEquals(listOf("may03", "may04", "may05"), arrivedAbroad("2026-10-15T15:00", "America/New_York", "2026-10-22T10:00", UserState::resumed))
    }

    @Test
    fun flyingEastDuringAPauseLetsNothingIn() {
        // 5 May is due at 10:00 on the 16th; 09:00 in Copenhagen is already 16:00 in Tokyo.
        assertEquals(listOf("may03", "may04"), arrivedAbroad("2026-10-16T09:00", "Asia/Tokyo", "2026-10-17T12:00"))
    }

    @Test
    fun atMostADaysEntriesArriveOnResuming() = sweep(utc) { case, before, after, now ->
        val settings = before.settings!!
        val end = settings.heldAt!! + settings.skipAhead + Duration.ofDays(1)
        val early = realStory.entries.filter { arrived(it, after, now) && !UnlockSchedule.unlockInstant(it, settings.mode, utc)!!.isBefore(end) }
        assertTrue("$case: too much at once ${early.map { it.id }}", early.isEmpty())
    }
}
