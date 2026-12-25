package com.jensen.draculanightbynight.domain

import com.jensen.draculanightbynight.content.Entry
import com.jensen.draculanightbynight.content.Story
import com.jensen.draculanightbynight.user.UserState
import java.time.Instant
import java.time.ZoneId

/**
 * When entries arrive by the schedule alone: what notifications announce and what the Next card shows. While the story
 * is paused these are the times by the held schedule. They will move on resuming, so no screen may show them.
 */
object Arrivals {
    /**
     * The real instant [entry] arrives: its scheduled unlock moved earlier by skip ahead. Null in Read freely, where
     * everything is readable; so a paused story still gives a time, or it would look finished.
     */
    fun arrivesAt(entry: Entry, settings: ReadingSettings, zone: ZoneId): Instant? =
        UnlockSchedule.unlockInstant(entry, settings.mode, settings.storyZone(zone))?.minus(settings.skipAhead)

    /** Entries not opened yet that arrive in (from, to], in story order. */
    fun between(story: Story, user: UserState, settings: ReadingSettings, from: Instant, to: Instant, zone: ZoneId): List<Entry> =
        story.entries.filter { entry ->
            val at = arrivesAt(entry, settings, zone)
            at != null && at.isAfter(from) && !at.isAfter(to) && user.progressOf(entry.id).readAtMillis == null
        }

    /**
     * The next instant after [now] at which an entry not opened yet arrives; null in Read freely or when nothing is left.
     * In a paused story, the next one after the held moment.
     */
    fun nextAfter(story: Story, user: UserState, settings: ReadingSettings, now: Instant, zone: ZoneId): Instant? =
        story.entries
            .filter { user.progressOf(it.id).readAtMillis == null }
            .mapNotNull { arrivesAt(it, settings, zone) }
            .filter { it.isAfter(settings.storyNow(now)) }
            .minOrNull()
}
