package com.jensen.draculanightbynight.domain

import com.jensen.draculanightbynight.user.UserState
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * The reader's state after resuming a paused story: Same tempo's start date moves on by the whole days since the pause,
 * so entries keep their time of day, and at most a day's entries are there at once. Counted from the point the reader
 * had reached, skip ahead included, by the clock on the wall: otherwise a clock change in between could lock an entry
 * that had already arrived. The pause is read by the clock where it was made, and now by the clock where the reader is.
 */
fun UserState.resumed(now: ZonedDateTime): UserState {
    val mode = readingMode as? ReadingMode.SameTempo ?: return copy(pausedAt = null, pausedZone = null)
    val held = pausedAt?.let(Instant::ofEpochMilli) ?: return this
    val ahead = Duration.ofMinutes(skipAheadMinutes)
    val days = ChronoUnit.DAYS.between(reached(held + ahead, settings?.heldZone ?: now.zone), now.plus(ahead).toLocalDateTime()).coerceAtLeast(0)
    return copy(tempoStart = mode.startDate.plusDays(days).toString(), pausedAt = null, pausedZone = null)
}

/**
 * The latest wall-clock time that has arrived by [at]. In the second run of an hour the clocks repeat, that is the end of
 * the hour: entries arrive in the first run.
 */
private fun reached(at: Instant, zone: ZoneId): LocalDateTime {
    val local = at.atZone(zone)
    val repeated = zone.rules.getTransition(local.toLocalDateTime())?.takeIf { it.isOverlap && local.offset == it.offsetAfter }
    return repeated?.dateTimeBefore ?: local.toLocalDateTime()
}
