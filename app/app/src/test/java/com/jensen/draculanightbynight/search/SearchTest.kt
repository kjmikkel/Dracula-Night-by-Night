package com.jensen.draculanightbynight.search

import com.jensen.draculanightbynight.TestStory
import com.jensen.draculanightbynight.content.Block
import com.jensen.draculanightbynight.content.BlockRole
import com.jensen.draculanightbynight.content.Span
import com.jensen.draculanightbynight.content.Story
import com.jensen.draculanightbynight.domain.ReadingMode
import com.jensen.draculanightbynight.domain.ReadingSettings
import com.jensen.draculanightbynight.user.EntryProgress
import com.jensen.draculanightbynight.user.UserState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class SearchTest {
    private val free = ReadingSettings(ReadingMode.Free)
    private val now = Instant.parse("2026-10-15T12:00:00Z")

    private fun storyOf(vararg texts: String) = Story(
        listOf(
            TestStory.entry("may03", 5, 3, "22:00").copy(body = texts.map { Block(BlockRole.PARA, listOf(Span(it, false))) }),
            TestStory.entry("may05", 5, 5, "10:00", text = "The Count again."),
        ),
        TestStory.characters,
    )

    private fun find(story: Story, query: String, user: UserState = UserState(), settings: ReadingSettings = free) =
        StorySearch(story).find(query, user, settings, now, ZoneOffset.UTC)

    @Test fun findsEveryParagraphWithTheWordsInStoryOrder() {
        val found = find(storyOf("The Count bowed.", "Nothing here.", "I saw the Count, and the Count saw me."), "count")
        assertEquals(listOf("may03", "may05"), found.map { it.row.id })
        assertEquals(listOf(0, 2), found.first().places.map { it.block })
    }

    @Test fun ignoresCaseAndCurlyQuotes() {
        val story = storyOf("“Dr. Seward’s diary,” he said.")
        assertEquals(1, find(story, "SEWARD'S").size)
        assertEquals(1, find(story, "seward’s").size)
        assertEquals(1, find(story, "\"dr. seward").size)
    }

    @Test fun extraSpacesAndLineBreaksDoNotMatter() =
        assertEquals(1, find(storyOf("The blood\nis the life"), "  blood   is ").size)

    @Test fun aSpaceOrASingleLetterFindsNothing() {
        assertEquals(emptyList<Any>(), find(storyOf("The Count"), "  "))
        assertEquals(emptyList<Any>(), find(storyOf("The Count"), "c"))
    }

    @Test fun anEntryStillToComeIsNeverFound() {
        // On day 2 of the tempo at noon, 3 May has arrived and 5 May has not.
        val tempo = ReadingSettings(ReadingMode.SameTempo(LocalDate.of(2026, 10, 14)))
        assertEquals(listOf("may03"), find(storyOf("The Count"), "count", settings = tempo).map { it.row.id })
    }

    @Test fun anEntryAlreadyReadIsFoundEvenIfTheScheduleLocksItAgain() {
        val tempo = ReadingSettings(ReadingMode.SameTempo(LocalDate.of(2026, 10, 14)))
        val user = UserState(progress = mapOf("may05" to EntryProgress(readAtMillis = 1)))
        assertEquals(listOf("may03", "may05"), find(storyOf("The Count"), "count", user, tempo).map { it.row.id })
    }

    @Test fun theSnippetShowsTheMatchAmongItsWords() {
        val long = "word ".repeat(60) + "the strange Castle stood " + "after ".repeat(60)
        val place = find(storyOf(long), "castle").single().places.single()
        assertEquals("Castle", place.snippet.substring(place.match.first, place.match.last + 1))
        assertTrue(place.snippet, place.snippet.startsWith("…word ") && place.snippet.endsWith("after…"))
        assertTrue("${place.snippet.length}", place.snippet.length < 180)
    }

    @Test fun aShortParagraphIsItsOwnSnippet() =
        assertEquals("The Count bowed.", find(storyOf("The Count bowed."), "count").first().places.single().snippet)

    @Test fun aMatchFarIntoAParagraphOpensALittleAboveIt() {
        val place = find(storyOf("x".repeat(1_000) + " castle " + "y".repeat(992)), "castle").single().places.single()
        assertTrue("${place.permille}‰", place.permille in 430..490)
    }

    @Test fun aMatchNearTheTopOpensAtTheTop() =
        assertEquals(0, find(storyOf("The castle " + "y".repeat(2_000)), "castle").single().places.single().permille)
}
