package tech.gomeslab.lembrou

import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.reminder.domain.Repeat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

val SP: ZoneId = ZoneId.of("America/Sao_Paulo")

fun day(text: String): LocalDate = LocalDate.parse(text)
fun at(text: String): LocalDateTime = LocalDateTime.parse(text)
fun instant(text: String, zone: ZoneId = SP): Instant = at(text).atZone(zone).toInstant()
fun millis(text: String, zone: ZoneId = SP): Long = instant(text, zone).toEpochMilli()

fun reminder(
    start: String,
    repeat: Repeat? = null,
    due: String = start,
    handled: String = "2020-01-01T00:00",
    early: List<Int> = emptyList(),
    snoozed: String? = null,
    id: Long = 1,
) = Reminder(
    id = id, title = "Lembrete $id", start = at(start), repeat = repeat, early = early, dueAt = at(due),
    snoozedUntil = snoozed?.let(::at), handledAt = millis(handled),
)
