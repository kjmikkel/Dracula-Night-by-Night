package com.jensen.draculanightbynight.content

import com.jensen.draculanightbynight.TestStory
import org.junit.Assert.assertEquals
import org.junit.Test

/** About how long an entry takes to read (#202). */
class ReadingTimeTest {
    private fun minutes(words: Int): Int {
        val text = List(words) { "blood" }.joinToString(" ")
        return TestStory.small.entries.first().copy(body = listOf(Block(BlockRole.PARA, listOf(Span(text, false))))).readingMinutes
    }

    @Test
    fun itGoesByTheNumberOfWords() {
        assertEquals(2, minutes(500))
        assertEquals("Seward's 3 October entry, the longest", 26, minutes(6175))
    }

    @Test
    fun aTelegramIsAMinuteNotNone() {
        assertEquals(1, minutes(1))
        assertEquals(1, minutes(100))
    }

    @Test
    fun everyBlockCounts() {
        val paragraph = Block(BlockRole.PARA, listOf(Span(List(250) { "so" }.joinToString(" "), false), Span(" very", true)))
        assertEquals(2, TestStory.small.entries.first().copy(body = listOf(paragraph, paragraph)).readingMinutes)
    }
}
