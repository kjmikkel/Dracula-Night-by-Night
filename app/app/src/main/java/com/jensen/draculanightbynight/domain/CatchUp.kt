package com.jensen.draculanightbynight.domain

import com.jensen.draculanightbynight.content.Story
import com.jensen.draculanightbynight.user.UserState
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Fewer story days than this waiting is an evening's reading, not a story left behind. */
private const val DAYS_MISSED = 3

/** What "Carry on from here" would do (#231): move Same tempo to [startDate], so the next unopened entry falls on today. */
data class CatchUp(
    val startDate: LocalDate,
    /** Story days with entries waiting. */
    val days: Int,
    /** Entries the reader could open now that lock again. */
    val relocked: Int,
    /** When the next entry arrives today; null when that time has passed, so it is there at once. */
    val laterToday: LocalTime?,
)

/**
 * The offer to a reader who comes back In the same tempo to [DAYS_MISSED] or more story days of entries; null when there
 * is nothing to catch up on. It counts from the last entry they opened, so one left out long ago doesn't pull the story
 * back to it. Skip ahead doesn't count: entries the reader sent for early were not missed. Nor is anything missed while
 * the story is paused.
 */
fun catchUp(story: Story, user: UserState, settings: ReadingSettings, now: Instant, zone: ZoneId): CatchUp? {
    val mode = settings.mode as? ReadingMode.SameTempo ?: return null
    if (settings.heldAt != null) return null
    fun opened(id: String) = user.progressOf(id).readAtMillis != null
    val waiting = story.entries
        .drop(story.entries.indexOfLast { opened(it.id) } + 1)
        .filter { UnlockSchedule.isUnlocked(it, ReadingSettings(mode), now, zone) }
    val days = waiting.distinctBy { it.date }.size
    if (days < DAYS_MISSED) return null

    val next = waiting.first()
    val startDate = now.atZone(zone).toLocalDate().minusDays(ChronoUnit.DAYS.between(UnlockSchedule.STORY_START, next.date))
    val moved = ReadingSettings(ReadingMode.SameTempo(startDate))
    return CatchUp(
        startDate = startDate,
        days = days,
        relocked = story.entries.count { isReadable(it, settings, user, now, zone) && !isReadable(it, moved, user, now, zone) },
        laterToday = Arrivals.arrivesAt(next, moved, zone)?.takeIf { it.isAfter(now) }?.atZone(zone)?.toLocalTime(),
    )
}

/** What the reader is told before the story moves. */
fun carryOnText(plan: CatchUp): String {
    val next = if (plan.laterToday != null) "arrives today at ${plan.laterToday}" else "counts as arriving today"
    return "The next entry you haven't opened $next, and the others follow with the story's own gaps. " +
        "${plan.relocked} entries that have already arrived lock again until their new day. Entries you have opened stay open."
}
