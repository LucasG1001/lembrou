@file:UseSerializers(LocalDateSerializer::class, LocalTimeSerializer::class)

package tech.gomeslab.lembrou.feature.reminder.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import tech.gomeslab.lembrou.core.data.LocalDateSerializer
import tech.gomeslab.lembrou.core.data.LocalTimeSerializer
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Quando a pessoa espera ser chamada: o adiamento toma o lugar da hora original. */
val Reminder.ringsAt: LocalDateTime get() = snoozedUntil ?: dueAt

fun Reminder.isLate(now: LocalDateTime): Boolean = completedAt == null && ringsAt <= now

/**
 * Encerra a vez atual, tanto para "Feito" quanto para "Pular esta vez". Feito adiantado consome a vez
 * que viria, por isso a próxima é contada da mais tarde entre agora e a vez atual.
 */
fun Reminder.advance(now: LocalDateTime, millis: Long): Reminder {
    val next = nextAfter(maxOf(now, dueAt))
    return copy(
        dueAt = next ?: dueAt, snoozedUntil = null, handledAt = millis,
        completedAt = if (next == null) millis else null,
    )
}

fun Reminder.snooze(until: LocalDateTime, millis: Long): Reminder = copy(snoozedUntil = until, handledAt = millis)

/** Volta para a vez que tinha sido marcada como feita. */
fun Reminder.reopen(due: LocalDateTime, millis: Long): Reminder =
    copy(dueAt = due, snoozedUntil = null, handledAt = millis, completedAt = null)

/** O que a pessoa preenche ao criar ou editar. */
@Serializable
data class Draft(
    val title: String = "",
    val note: String = "",
    val categoryId: Long? = null,
    val date: LocalDate? = null,
    val time: LocalTime? = null,
    val repeat: Repeat? = null,
    val early: List<Int> = emptyList(),
)

enum class DraftProblem { NO_TITLE, NO_TIME, PAST, NEVER }

fun Reminder.toDraft() = Draft(title, note, categoryId, dueAt.toLocalDate(), dueAt.toLocalTime(), repeat, early)

private fun Draft.sameSchedule(old: Reminder?) =
    old != null && date == old.dueAt.toLocalDate() && time == old.dueAt.toLocalTime() && repeat == old.repeat

/** Primeira data da série e a vez que passa a valer. Null se falta algo ou se a série não tem nenhuma vez. */
private fun Draft.schedule(now: LocalDateTime, old: Reminder?): Pair<LocalDateTime, LocalDateTime>? {
    val date = date ?: return null
    val time = time ?: return null
    if (repeat == null) return date.atTime(time).let { it to it }
    // Data intocada mantém a origem da série: em fevereiro, "todo dia 31" aparece como 28.
    val from = if (old?.repeat != null && date == old.dueAt.toLocalDate()) old.start.toLocalDate() else date
    val start = repeat.firstDate(from)?.atTime(time) ?: return null
    if (start > now) return start to start
    val due = Reminder(title = title, start = start, repeat = repeat, handledAt = 0).nextAfter(now) ?: return null
    return start to due
}

fun Draft.firstDue(now: LocalDateTime, old: Reminder? = null): LocalDateTime? = schedule(now, old)?.second

fun Draft.problem(now: LocalDateTime, old: Reminder? = null): DraftProblem? = when {
    title.isBlank() -> DraftProblem.NO_TITLE
    date == null || time == null -> DraftProblem.NO_TIME
    sameSchedule(old) -> null
    else -> {
        val due = firstDue(now, old)
        if (due == null) DraftProblem.NEVER else if (due <= now) DraftProblem.PAST else null
    }
}

/** Só chame sem `problem`. */
fun Draft.toReminder(now: LocalDateTime, millis: Long, old: Reminder? = null): Reminder {
    val early = early.distinct().sorted()
    if (old != null && sameSchedule(old)) {
        // Ainda não venceu: aviso antecipado recém-criado que já passou não pode tocar na hora de salvar.
        val handledAt = if (old.ringsAt > now) millis else old.handledAt
        return old.copy(title = title.trim(), note = note.trim(), categoryId = categoryId, early = early, handledAt = handledAt)
    }
    val (start, due) = checkNotNull(schedule(now, old)) { "Rascunho sem data válida" }
    return Reminder(
        id = old?.id ?: 0, title = title.trim(), note = note.trim(), categoryId = categoryId, start = start, repeat = repeat,
        early = early, dueAt = due, handledAt = millis, createdAt = old?.createdAt ?: millis,
    )
}
