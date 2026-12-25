package com.jensen.draculanightbynight.search

import com.jensen.draculanightbynight.content.Story
import com.jensen.draculanightbynight.domain.ReadingSettings
import com.jensen.draculanightbynight.domain.isReadable
import com.jensen.draculanightbynight.timeline.TimelineRow
import com.jensen.draculanightbynight.timeline.timelineRow
import com.jensen.draculanightbynight.user.UserState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * A paragraph with the words searched for: body block [block], opened [permille] thousandths into it. [match] is where
 * the words are in [snippet], the text round them.
 */
data class FoundPlace(val block: Int, val permille: Int, val snippet: String, val match: IntRange)

/** An entry with the words searched for, and the paragraphs that have them. */
data class FoundEntry(val row: TimelineRow, val date: LocalDate, val places: List<FoundPlace>)

/** Finds words in the text of [story] (#201). Keep one: it holds the whole text, folded once for comparing. */
class StorySearch(private val story: Story) {
    private val folded: Map<String, List<String>> = story.entries.associate { entry -> entry.id to entry.body.map { fold(it.text) } }

    /**
     * Every readable entry with [query] in it, in story order. An entry still to come is never among them, nor hinted at.
     * A query of fewer than [MIN_QUERY] letters finds nothing: it would find everything.
     */
    fun find(query: String, user: UserState, settings: ReadingSettings, now: Instant, zone: ZoneId): List<FoundEntry> {
        val words = searchWords(query)
        if (words.length < MIN_QUERY) return emptyList()
        return story.entries.filter { isReadable(it, settings, user, now, zone) }.mapNotNull { entry ->
            val places = folded.getValue(entry.id).mapIndexedNotNull { block, text ->
                val at = text.indexOf(words)
                if (at < 0) null else placeOf(block, entry.body[block].text, at, words.length)
            }
            if (places.isEmpty()) null else FoundEntry(timelineRow(story, user, entry), entry.date, places)
        }
    }

    private fun placeOf(block: Int, text: String, at: Int, length: Int): FoundPlace {
        val end = at + length
        val from = if (at <= SNIPPET_BEFORE) 0 else text.indexOf(' ', at - SNIPPET_BEFORE).let { if (it in 0..<at) it + 1 else at }
        val to = if (text.length - end <= SNIPPET_AFTER) text.length else text.lastIndexOf(' ', end + SNIPPET_AFTER).let { if (it > end) it else end }
        val lead = if (from > 0) "…" else ""
        val snippet = lead + text.substring(from, to).replace('\n', ' ') + if (to < text.length) "…" else ""
        val start = at - from + lead.length
        // Opened a few lines above the words, so they come with what leads up to them.
        return FoundPlace(block, ((at - OPEN_ABOVE).coerceAtLeast(0) * 1000L / text.length).toInt(), snippet, start..<start + length)
    }

    companion object {
        const val MIN_QUERY = 2
        private const val SNIPPET_BEFORE = 50
        private const val SNIPPET_AFTER = 90
        private const val OPEN_ABOVE = 100
    }
}

/** The words of [query] as they are compared: folded, single spaces between them. */
internal fun searchWords(query: String): String = fold(query).trim().replace(SPACES, " ")

private val SPACES = Regex(" +")

/** [text] with case, curly quotes and line breaks evened out, character for character, so places in it still hold. */
private fun fold(text: String): String = buildString(text.length) {
    for (c in text) {
        append(
            when (c) {
                '‘', '’' -> '\''
                '“', '”' -> '"'
                '\n', '\t', '\u00A0' -> ' '
                else -> c.lowercaseChar()
            },
        )
    }
}
