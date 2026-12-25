package com.jensen.draculanightbynight.content

import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

enum class DocumentType { DIARY, PHONOGRAPH, LETTER, TELEGRAM, NEWSPAPER, MEMO, LOG }

enum class BlockRole { NOTE, PARA, DATELINE, SALUTATION, SIGNOFF, VERSE, DIVIDER }

data class Span(val text: String, val italic: Boolean)

/** [repeats] holds the characters of [text] that only repeat the entry's header, an opening dateline (#177). */
data class Block(val role: BlockRole, val spans: List<Span>, val repeats: IntRange? = null) {
    val text: String get() = spans.joinToString("") { it.text }

    /** The block without what repeats the header. One that only repeated it comes back empty, keeping its place. */
    fun withoutRepeat(): Block {
        val cut = repeats ?: return this
        var at = 0
        val kept = spans.mapNotNull { span ->
            val start = at
            at += span.text.length
            span.text.filterIndexed { i, _ -> start + i !in cut }.takeIf { it.isNotEmpty() }?.let { Span(it, span.italic) }
        }
        return Block(role, kept)
    }
}

/** A name someone goes by until entry [until], which tells of the change: Mina Murray, until she writes of her wedding. */
data class EarlierName(val name: String, val until: String)

data class Character(val id: String, val name: String, val short: String, val earlier: EarlierName? = null)

data class Entry(
    val id: String,
    val order: Int,
    val chapter: Int,
    val type: DocumentType,
    val author: String,
    val recipient: String?,
    val date: LocalDate,
    val time: LocalTime,
    val timeEstimated: Boolean,
    val place: String?,
    val header: String?,
    val body: List<Block>,
    /** The [header] names both the author and the recipient, as the source wrote them. */
    val headerNamesParties: Boolean = false,
    /** The book gives no date (the preface): [date] and [time] only place it in the schedule, and are never shown. */
    val undated: Boolean = false,
) {
    /** First line of real text, for list rows: skips notes, datelines and salutations when it can. */
    val preview: String
        get() = (body.firstOrNull { it.role == BlockRole.PARA || it.role == BlockRole.VERSE }
            ?: body.firstOrNull { it.role != BlockRole.NOTE } ?: body.firstOrNull())
            ?.text?.replace('\n', ' ')?.take(PREVIEW_LENGTH).orEmpty()

    /** About how many minutes it takes to read (#202), never less than one. */
    val readingMinutes: Int by lazy {
        val words = body.sumOf { block -> block.text.split(WHITESPACE).count { it.isNotEmpty() } }
        (words.toDouble() / WORDS_PER_MINUTE).roundToInt().coerceAtLeast(1)
    }

    private companion object {
        const val PREVIEW_LENGTH = 140

        /** How fast adults read English silently, on average (Brysbaert 2019, a review of 190 studies). */
        const val WORDS_PER_MINUTE = 238
        val WHITESPACE = Regex("\\s+")
    }
}

/** The book's "midnight": the dataset stores it as 23:59, so it stays on its own day (#190). */
private val MIDNIGHT_IN_BOOK: LocalTime = LocalTime.of(23, 59)

/** The entry's time as shown: "midnight" where the book says so, or null when the book gives no date (#190). */
val Entry.storyTime: String?
    get() = when {
        undated -> null
        time == MIDNIGHT_IN_BOOK && !timeEstimated -> "midnight"
        else -> time.format(Dates.TIME)
    }

/** "8 May, 22:00", or null when the book gives no date. */
val Entry.storyDayTime: String?
    get() = storyTime?.let { "${date.format(Dates.DAY)}, $it" }

/** The whole novel: entries in story order (in-story date, time, then position in the book). */
class Story(entries: List<Entry>, val characters: Map<String, Character>, val whosWho: WhosWho = WhosWho.EMPTY) {
    val entries: List<Entry> = entries.sortedWith(STORY_ORDER)
    private val byId = this.entries.associateBy { it.id }

    fun entry(id: String): Entry? = byId[id]

    /**
     * Who wrote [entry], by the name they go by at that point in the story. The entry that tells of a new name keeps the
     * old one until it is [read], so a list, a card or a notification never gives the change away.
     */
    fun authorOf(entry: Entry, read: Boolean): String = nameAt(entry.author, entry, read)

    /** Who [entry] is written to, named as in [authorOf]; null when it is to nobody. */
    fun recipientOf(entry: Entry, read: Boolean): String? = entry.recipient?.let { nameAt(it, entry, read) }

    private fun nameAt(characterId: String, entry: Entry, read: Boolean): String {
        val character = characters[characterId] ?: return characterId
        val earlier = character.earlier ?: return character.name
        val change = byId[earlier.until] ?: return character.name
        val changed = if (entry.id == change.id) read else STORY_ORDER.compare(entry, change) > 0
        return if (changed) character.name else earlier.name
    }

    /** The story's first entry with a date and time of its own: Harker's 3 May, after the undated preface (#199). */
    val firstTimedEntry: Entry? get() = entries.firstOrNull { !it.undated }

    private companion object {
        val STORY_ORDER: Comparator<Entry> = compareBy({ it.date }, { it.time }, { it.order })
    }
}
