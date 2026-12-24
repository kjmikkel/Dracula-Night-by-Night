package com.jensen.draculanightbynight.content

import com.jensen.draculanightbynight.domain.ReadingMode
import com.jensen.draculanightbynight.notify.planNotifications
import com.jensen.draculanightbynight.reader.readerFor
import com.jensen.draculanightbynight.timeline.buildTimeline
import com.jensen.draculanightbynight.timeline.timelineRow
import com.jensen.draculanightbynight.user.EntryProgress
import com.jensen.draculanightbynight.user.UserState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Mina is Mina Murray until the letter that tells of her wedding is read: her later name would give it away. */
class CharacterNamesTest {
    private val utc = ZoneOffset.UTC

    private val characters = """[
        {"id": "lucy_westenra", "name": "Lucy Westenra", "short": "Lucy"},
        {"id": "mina_harker", "name": "Mina Harker", "short": "Mina", "earlier": {"name": "Mina Murray", "until": "wedding"}}]"""

    private fun letter(id: String, order: Int, date: String, from: String, to: String) =
        """{"id": "$id", "order": $order, "chapter": 5, "type": "letter", "author": "$from", "recipient": "$to",
            "date": "$date", "time": "10:00", "timeEstimated": true,
            "body": [{"role": "para", "spans": [{"text": "Text.", "italic": false}]}]}"""

    // Book order differs from story order, as in the real book: only the story order decides the name.
    private val story = decodeStory(
        listOf(
            letter("before", 3, "1893-05-09", "mina_harker", "lucy_westenra"),
            letter("to-mina-before", 2, "1893-05-10", "lucy_westenra", "mina_harker"),
            letter("wedding", 1, "1893-08-24", "mina_harker", "lucy_westenra"),
            letter("to-mina-after", 0, "1893-08-30", "lucy_westenra", "mina_harker"),
            letter("after", 4, "1893-09-17", "mina_harker", "lucy_westenra"),
        ).joinToString(prefix = "[", postfix = "]"),
        characters,
    )

    private val free = UserState().withMode(ReadingMode.Free)
    private fun read(vararg ids: String) = free.copy(progress = ids.associateWith { EntryProgress(readAtMillis = 1) })
    private fun rowName(user: UserState, id: String) = timelineRow(story, user, story.entry(id)!!).authorName

    @Test
    fun anEntryFromBeforeTheChangeKeepsTheEarlierName() {
        assertEquals("Mina Murray", rowName(free, "before"))
        // Still so once the wedding has been read: the entry's own heading says Murray.
        assertEquals("Mina Murray", rowName(read("before", "wedding"), "before"))
        assertEquals("Mina Murray", readerFor(story, free, story.entry("to-mina-before")!!).recipientName)
    }

    @Test
    fun anEntryFromAfterTheChangeHasTheLaterName() {
        assertEquals("Mina Harker", rowName(free, "after"))
        assertEquals("Mina Harker", readerFor(story, free, story.entry("to-mina-after")!!).recipientName)
    }

    @Test
    fun theEntryThatTellsOfTheChangeGivesNothingAwayUntilItIsRead() {
        assertEquals("Mina Murray", rowName(free, "wedding"))
        assertEquals("Mina Harker", rowName(read("wedding"), "wedding"))
    }

    @Test
    fun theOpenEntryUsesTheNameItsOwnHeadingDoes() {
        assertEquals("Mina Harker", readerFor(story, free, story.entry("wedding")!!).authorName)
    }

    @Test
    fun theNextCardTheReadNowCardAndTheNotificationGiveNothingAway() {
        // Same tempo from 3 May 2027: the wedding letter arrives on 24 August at 10:00.
        val tempo = UserState().withMode(ReadingMode.SameTempo(LocalDate.of(2027, 5, 3)))
            .copy(progress = listOf("before", "to-mina-before").associateWith { EntryProgress(readAtMillis = 1) })
        val waiting = Instant.parse("2027-08-20T10:00:00Z")
        val arrived = Instant.parse("2027-08-24T10:00:00Z")
        assertEquals("Mina Murray", buildTimeline(story, tempo, tempo.settings!!, waiting, utc).next?.authorName)
        assertEquals("Mina Murray", buildTimeline(story, tempo, tempo.settings!!, arrived, utc).tonight?.authorName)
        val plan = planNotifications(story, tempo.copy(lastNotifiedAt = arrived.minusSeconds(3600).toEpochMilli()), arrived, utc)
        assertEquals("A letter from Mina Murray has arrived", plan.arrivals?.title)
    }

    @Test
    fun severalArrivalsGiveNothingAwayEither() {
        val tempo = UserState().withMode(ReadingMode.SameTempo(LocalDate.of(2027, 5, 3)))
        val at = Instant.parse("2027-08-24T10:00:00Z")
        val close = decodeStory(
            "[${letter("wedding", 0, "1893-08-24", "mina_harker", "lucy_westenra")}, ${letter("lucy", 1, "1893-08-24", "lucy_westenra", "mina_harker")}]",
            characters,
        )
        val arrivals = planNotifications(close, tempo.copy(lastNotifiedAt = at.minusSeconds(3600).toEpochMilli()), at, utc).arrivals!!
        assertEquals("Mina Murray, Lucy Westenra", arrivals.text)
        assertEquals("Mina Murray · Letter", arrivals.lines.first())
    }

    @Test
    fun theRealBookNamesMinaAsItsHeadingsDo() {
        val out = File("../../data/out")
        val book = decodeStory(File(out, "entries.json").readText(), File(out, "characters.json").readText())
        val named = book.entries.filter { "mina_harker" in listOf(it.author, it.recipient) }.mapNotNull { e ->
            val surname = listOf("Murray", "Harker").singleOrNull { it.lowercase() in e.header.orEmpty().lowercase() } ?: return@mapNotNull null
            val reader = readerFor(book, free, e)
            Triple(e.id, "Mina $surname", if (e.author == "mina_harker") reader.authorName else reader.recipientName)
        }
        assertTrue(named.any { it.second == "Mina Murray" } && named.any { it.second == "Mina Harker" })
        assertEquals(emptyList<Any>(), named.filter { it.second != it.third })
    }
}
