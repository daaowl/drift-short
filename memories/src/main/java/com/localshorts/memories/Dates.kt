package com.localshorts.memories

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val Full = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")
private val Month = DateTimeFormatter.ofPattern("MMMM yyyy")
private val Exif = DateTimeFormatter.ofPattern("yyyy:MM:dd")

fun LocalDate.full(): String = format(Full)
fun LocalDate.month(): String = format(Month)

/** The day a photo was taken, from its EXIF text ("2026:02:14 19:30:00"). */
fun exifDate(text: String?): LocalDate? = runCatching { LocalDate.parse(text!!.take(10), Exif) }.getOrNull()

fun daysTogether(since: LocalDate, today: LocalDate): Long = ChronoUnit.DAYS.between(since, today).coerceAtLeast(0)

/** "2 years today", "1 year in 12 days". Always counted from the first date, so 29 February works. */
fun anniversaryLine(since: LocalDate, today: LocalDate): String {
    var years = 1L
    while (since.plusYears(years) < today) years++
    val days = ChronoUnit.DAYS.between(today, since.plusYears(years))
    val span = if (years == 1L) "1 year" else "$years years"
    return when (days) {
        0L -> "$span today"
        1L -> "$span tomorrow"
        else -> "$span in $days days"
    }
}

fun onThisDay(memories: List<Memory>, today: LocalDate): List<Memory> =
    memories.filter { it.date.month == today.month && it.date.dayOfMonth == today.dayOfMonth && it.date.year < today.year }

fun yearsAgo(date: LocalDate, today: LocalDate): String =
    (today.year - date.year).let { if (it == 1) "1 year ago today" else "$it years ago today" }

data class Filter(val query: String = "", val kind: Kind? = null, val lovedOnly: Boolean = false) {
    val isActive get() = query.isNotBlank() || kind != null || lovedOnly

    fun apply(list: List<Memory>): List<Memory> {
        val words = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return list.filter { m ->
            (kind == null || m.kind == kind) && (!lovedOnly || m.loved) &&
                words.all { w -> listOf(m.title, m.note, m.place, m.kind.label, m.date.full(), m.date.month()).any { it.contains(w, ignoreCase = true) } }
        }
    }
}
