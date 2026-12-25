package com.jensen.draculanightbynight.domain

import com.jensen.draculanightbynight.content.Dates
import java.time.LocalDate

/** The name of [mode], the same on Welcome and in Settings (#224). */
fun modeTitle(mode: ReadingMode): String = when (mode) {
    is ReadingMode.SameTempo -> "In the same tempo"
    is ReadingMode.Calendar -> "On the actual days"
    ReadingMode.Free -> "Read freely"
}

/** What choosing [mode] means, seen from [today]: the line under its name on Welcome and in Settings. */
fun modeDescription(mode: ReadingMode, today: LocalDate): String = when (mode) {
    is ReadingMode.SameTempo -> {
        val start = mode.startDate
        val day = when {
            start == today -> "Today is 3 May"
            start == today.plusDays(1) -> "3 May is tomorrow"
            start.isBefore(today) -> "3 May was ${start.format(Dates.DAY)}"
            else -> "3 May is ${start.format(Dates.DAY)}"
        }
        "$day: entries arrive with the story's own gaps between them."
    }
    is ReadingMode.Calendar -> {
        val waits = today.isBefore(UnlockSchedule.STORY_START.withYear(mode.seasonYear))
        "Each entry arrives on its own date, 3 May – 6 November ${mode.seasonYear}." + if (waits) " Nothing unlocks until 3 May." else ""
    }
    ReadingMode.Free -> "Every entry, now. They follow the dates, not the order of the printed book."
}
