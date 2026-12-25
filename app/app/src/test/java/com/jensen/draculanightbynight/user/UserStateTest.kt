package com.jensen.draculanightbynight.user

import com.jensen.draculanightbynight.domain.Voice
import com.jensen.draculanightbynight.domain.EntryFilter
import com.jensen.draculanightbynight.content.DocumentType
import com.jensen.draculanightbynight.domain.ReadingMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate

class UserStateTest {
    private fun read(json: String): UserState = runBlocking { UserStateSerializer.readFrom(json.byteInputStream()) }

    private fun write(state: UserState): String =
        ByteArrayOutputStream().also { runBlocking { UserStateSerializer.writeTo(state, it) } }.toString(Charsets.UTF_8)

    @Test
    fun aFileFromBeforePausingIsNotPaused() {
        val state = read("""{"mode": "tempo", "tempoStart": "2026-10-14"}""")
        assertNull(state.pausedAt)
        assertNull(state.settings!!.heldAt)
    }

    @Test
    fun aPauseIsSavedAndHoldsTheSchedule() {
        val state = read(write(UserState().withMode(ReadingMode.SameTempo(LocalDate.of(2026, 10, 14))).copy(pausedAt = 5_000)))
        assertEquals(Instant.ofEpochMilli(5_000), state.settings!!.heldAt)
    }

    @Test
    fun changingTheModeOrStartDateEndsThePause() {
        listOf(ReadingMode.SameTempo(LocalDate.of(2026, 10, 1)), ReadingMode.Calendar(2026), ReadingMode.Free).forEach {
            assertNull("$it", UserState(pausedAt = 1).withMode(it).pausedAt)
        }
    }

    @Test
    fun onlySameTempoIsHeld() {
        assertNull(UserState().withMode(ReadingMode.Calendar(2026)).copy(pausedAt = 1).settings!!.heldAt)
    }

    @Test
    fun aNewReaderHasNotBeenOnboarded() {
        assertFalse(UserState().isOnboarded)
    }

    @Test
    fun aFileFromPlanOneLoadsWithDefaultsAndCountsAsOnboarded() {
        val state = read("""{"mode": "free", "progress": {"a": {"readAtMillis": 5}}}""")
        assertTrue(state.isOnboarded)
        assertTrue(state.notify)
        assertNull(state.lastNotifiedAt)
        assertEquals(TextSize.NORMAL, state.textSize)
        assertEquals(ReadingFont.SERIF, state.readingFont)
        assertEquals(ThemeChoice.SYSTEM, state.theme)
        assertNull(state.highContrast)
        assertEquals(false, state.hidePartiesLine)
        assertNull(state.skipRepeatedDates)
        assertNull(state.seasonPromptYear)
        assertEquals(5L, state.progressOf("a").readAtMillis)
    }

    @Test
    fun entriesReadBeforeFinishingWasTrackedStayRead() {
        val state = read("""{"mode": "free", "progress": {"a": {"readAtMillis": 5, "blockIndex": 3}}}""")
        assertTrue(state.progressOf("a").isRead)
        assertFalse(state.progressOf("a").isStarted)
    }

    @Test
    fun anUnfinishedEntryIsStillUnfinishedAfterSavingAndLoading() {
        val state = UserState(progress = mapOf("a" to EntryProgress(readAtMillis = 5, unfinished = true, blockIndex = 3)))
        val again = read(write(state)).progressOf("a")
        assertFalse(again.isRead)
        assertTrue(again.isStarted)
    }

    @Test
    fun unknownDisplayValuesFallBackToTheirDefaults() {
        val state = read("""{"mode": "free", "textSize": "huge", "readingFont": "comic", "theme": "neon"}""")
        assertEquals(TextSize.NORMAL, state.textSize)
        assertEquals(ReadingFont.SERIF, state.readingFont)
        assertEquals(ThemeChoice.SYSTEM, state.theme)
        assertEquals(ReadingMode.Free, state.readingMode)
    }

    @Test
    fun displayChoicesAreStoredByName() {
        val state = UserState(
            onboarded = true, textSize = TextSize.XLARGE, readingFont = ReadingFont.OPEN_DYSLEXIC,
            theme = ThemeChoice.DARK, highContrast = true, hidePartiesLine = true, skipRepeatedDates = false,
        )
        val json = write(state)
        assertTrue(json, json.contains("\"opendyslexic\"") && json.contains("\"xlarge\"") && json.contains("\"dark\""))
        assertEquals(state, read(json))
    }

    @Test
    fun aPlanAFileLoadsWithNoFilterAndStorySort() {
        val s = read("""{"mode":"free","onboarded":true,"progress":{"may03":{"readAtMillis":1,"bookmarked":true}}}""")
        assertEquals(EntryFilter(), s.filter)
        assertEquals(BookmarkSort.STORY, s.bookmarkSort)
        assertTrue(s.progressOf("may03").bookmarked)
        assertNull(s.progressOf("may03").bookmarkedAtMillis)
    }

    @Test
    fun unknownVoiceAndTypeNamesAreDropped() {
        val s = read("""{"filterVoices":["mina","renfield"],"filterTypes":["letter","postcard"],"bookmarkSort":"alphabetical"}""")
        assertEquals(EntryFilter(setOf(Voice.MINA), setOf(DocumentType.LETTER)), s.filter)
        assertEquals(BookmarkSort.STORY, s.bookmarkSort)
    }

    @Test
    fun aFilterRoundTripsThroughTheSavedFile() {
        val f = EntryFilter(setOf(Voice.VAN_HELSING), setOf(DocumentType.PHONOGRAPH))
        assertEquals(f, read(write(UserState().withFilter(f))).filter)
    }

    @Test
    fun anOldFileShowsTheTimeline() {
        assertFalse(read("""{"onboarded":true}""").timelineHidden)
    }

    @Test
    fun aPauseInAZoneThisPhoneDoesNotKnowIsStillAPause() {
        val state = read(write(UserState().withMode(ReadingMode.SameTempo(LocalDate.of(2026, 10, 14))).copy(pausedAt = 5_000, pausedZone = "Mars/Olympus")))
        assertEquals(Instant.ofEpochMilli(5_000), state.settings!!.heldAt)
        assertNull(state.settings!!.heldZone)
    }
}
