package com.jensen.draculanightbynight.user

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.jensen.draculanightbynight.domain.EntryFilter
import com.jensen.draculanightbynight.domain.ReadingMode
import com.jensen.draculanightbynight.domain.ReadingSettings
import com.jensen.draculanightbynight.domain.Voice
import com.jensen.draculanightbynight.domain.documentTypeFromKey
import com.jensen.draculanightbynight.domain.key
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private const val MODE_CALENDAR = "calendar"
private const val MODE_TEMPO = "tempo"
private const val MODE_FREE = "free"

/** Per-entry reading progress, keyed by the dataset's stable entry id. */
@Serializable
data class EntryProgress(
    /** When the entry was first opened. From then on it stays readable and the filter offers its voice. */
    val readAtMillis: Long? = null,
    /**
     * Opened, but its end not reached yet (#229). Stored this way round so that entries from before it was tracked,
     * which lack it, stay read.
     */
    val unfinished: Boolean = false,
    /** When its end was first reached; null for entries read before this was kept (#236). */
    val finishedAtMillis: Long? = null,
    val blockIndex: Int = 0,
    val blockOffset: Int = 0,
    /**
     * How far into the block, in thousandths of its height: unlike [blockOffset] (pixels) it means the same place at any
     * text size, font or screen (#200). Null for places saved before; then [blockOffset] is all there is.
     */
    val blockPermille: Int? = null,
    val bookmarked: Boolean = false,
    /** When the bookmark was made (app clock); null for bookmarks from before plan B. */
    val bookmarkedAtMillis: Long? = null,
) {
    /** Read to the end: what the unread dot, the Tonight card, the end card and the who's who go by. */
    val isRead: Boolean get() = readAtMillis != null && !unfinished

    /** When it was read to the end, as far as is known (when it was opened, for older entries); null if it wasn't. */
    val readToEndAtMillis: Long? get() = if (isRead) finishedAtMillis ?: readAtMillis else null

    /** Left partway: opened and scrolled, but not finished. One left at its very top is simply unread. */
    val isStarted: Boolean get() = unfinished && (blockIndex > 0 || blockOffset > 0)
}

/**
 * Everything the app remembers about its reader. Stored as JSON, separately from the story,
 * so a dataset update never touches it; progress for ids that no longer exist is simply ignored.
 * Every field has a default, so files written by older versions load unchanged.
 */
@Serializable
data class UserState(
    val mode: String? = null,
    val seasonYear: Int? = null,
    val tempoStart: String? = null,
    val skipAheadMinutes: Long = 0,
    /** When the reader paused the story (epoch milliseconds, Same tempo only); null while it runs. */
    val pausedAt: Long? = null,
    /** The zone they paused in, by its id: entries are due by the clock on the wall there. */
    val pausedZone: String? = null,
    val progress: Map<String, EntryProgress> = emptyMap(),
    val onboarded: Boolean = false,
    /** The reader wants notifications (Android may still block them). */
    val notify: Boolean = true,
    /** Notifications cover entries scheduled after this instant (epoch milliseconds). */
    val lastNotifiedAt: Long? = null,
    val textSize: TextSize = TextSize.NORMAL,
    val readingFont: ReadingFont = ReadingFont.SERIF,
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    /** null follows Android's contrast setting; true or false once the reader has chosen. */
    val highContrast: Boolean? = null,
    /** Leave out the "From … to …" line under a letter's or telegram's heading when the heading already names both (#177). */
    val hidePartiesLine: Boolean = false,
    /** Skip an opening dateline that only repeats the header. null follows TalkBack; true or false once chosen. */
    val skipRepeatedDates: Boolean? = null,
    /** The year whose new-season prompt the reader has answered. */
    val seasonPromptYear: Int? = null,
    /** Timeline filter, stored as keys so a name a later version drops is skipped rather than failing the file. */
    val filterVoices: Set<String> = emptySet(),
    val filterTypes: Set<String> = emptySet(),
    val bookmarkSort: BookmarkSort = BookmarkSort.STORY,
    /** The reader hid the timeline beside an open entry (two panes only). */
    val timelineHidden: Boolean = false,
    /** When the who's who was last opened; lines read since are marked new there (#204). Null: never. */
    val whosWhoSeenAt: Long? = null,
    /**
     * This state took the place of a saved one that could not be read. The kept copy may be all that is left of the
     * reading, so it is not updated until the reader loads a file or chooses one to keep.
     */
    val saveLost: Boolean = false,
) {
    /** Readers from before the Welcome screen already chose a mode, so they count as onboarded. */
    val isOnboarded: Boolean
        get() = onboarded || readingMode != null

    val readingMode: ReadingMode?
        get() = when (mode) {
            MODE_CALENDAR -> seasonYear?.let { ReadingMode.Calendar(it) }
            // An unreadable date counts as no mode, so ensureMode() repairs it instead of every launch crashing.
            MODE_TEMPO -> tempoStart?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.let { ReadingMode.SameTempo(it) }
            MODE_FREE -> ReadingMode.Free
            else -> null
        }

    val settings: ReadingSettings?
        get() = readingMode?.let { mode ->
            val heldAt = pausedAt?.takeIf { mode is ReadingMode.SameTempo }?.let(Instant::ofEpochMilli)
            // A zone this phone doesn't know (from a backup, say) counts as unknown rather than failing.
            val heldZone = pausedZone?.takeIf { heldAt != null }?.let { runCatching { ZoneId.of(it) }.getOrNull() }
            ReadingSettings(mode, Duration.ofMinutes(skipAheadMinutes), heldAt, heldZone)
        }

    /** Follows [newMode] from now on: at its own pace (no skip ahead) and running (no pause). */
    fun withMode(newMode: ReadingMode): UserState {
        val running = copy(skipAheadMinutes = 0, pausedAt = null, pausedZone = null)
        return when (newMode) {
            is ReadingMode.Calendar -> running.copy(mode = MODE_CALENDAR, seasonYear = newMode.seasonYear)
            is ReadingMode.SameTempo -> running.copy(mode = MODE_TEMPO, tempoStart = newMode.startDate.toString())
            ReadingMode.Free -> running.copy(mode = MODE_FREE)
        }
    }

    /** The saved timeline filter; unknown names are dropped. */
    val filter: EntryFilter
        get() = EntryFilter(
            voices = filterVoices.mapNotNull(Voice::fromKey).toSet(),
            types = filterTypes.mapNotNull(::documentTypeFromKey).toSet(),
        )

    fun withFilter(filter: EntryFilter): UserState =
        copy(filterVoices = filter.voices.map { it.key }.toSet(), filterTypes = filter.types.map { it.key }.toSet())

    fun progressOf(id: String): EntryProgress = progress[id] ?: EntryProgress()

    fun updateProgress(id: String, change: (EntryProgress) -> EntryProgress): UserState =
        copy(progress = progress + (id to change(progressOf(id))))
}

/** How the state is read and written, on the phone and in backup files ([encodeBackup]). */
internal val userStateJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

object UserStateSerializer : Serializer<UserState> {
    // Unknown fields (from a newer version) are skipped; an unknown choice such as "textSize": "huge" falls back to the default.
    private val json = userStateJson

    override val defaultValue: UserState = UserState()

    override suspend fun readFrom(input: InputStream): UserState = try {
        json.decodeFromString(UserState.serializer(), input.readBytes().decodeToString())
    } catch (e: SerializationException) {
        throw CorruptionException("Unreadable user state", e)
    }

    override suspend fun writeTo(t: UserState, output: OutputStream) {
        output.write(json.encodeToString(UserState.serializer(), t).encodeToByteArray())
    }
}
