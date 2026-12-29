@file:UseSerializers(LocalDateSerializer::class, LocalDateTimeSerializer::class)

package tech.gomeslab.lembrou.feature.reminder.domain

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import tech.gomeslab.lembrou.core.data.LocalDateSerializer
import tech.gomeslab.lembrou.core.data.LocalDateTimeSerializer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

enum class RepeatUnit { DAY, WEEK, MONTH, YEAR }

/** Como a repetição mensal escolhe o dia, sempre a partir da primeira data. */
enum class MonthDay { SAME_DAY, LAST_DAY, SAME_WEEKDAY, LAST_WEEKDAY }

@Serializable
data class Repeat(
    val unit: RepeatUnit,
    val every: Int = 1,
    /** Só em WEEK. Vazio vale o dia da primeira data. */
    val weekdays: Set<DayOfWeek> = emptySet(),
    /** Só em MONTH. */
    val monthDay: MonthDay = MonthDay.SAME_DAY,
    val until: LocalDate? = null,
)

@Serializable
@Entity(
    foreignKeys = [ForeignKey(Category::class, ["id"], ["categoryId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("categoryId")],
)
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val note: String = "",
    val categoryId: Long? = null,
    /** Primeira data da série. A repetição é sempre contada daqui, para o dia 31 não virar 28 de vez. */
    val start: LocalDateTime,
    val repeat: Repeat? = null,
    /** Avisos antecipados, em minutos antes. */
    val early: List<Int> = emptyList(),
    /** A vez que está valendo agora. */
    val dueAt: LocalDateTime = start,
    val snoozedUntil: LocalDateTime? = null,
    /** Tudo o que devia tocar até este instante já foi tratado. */
    val handledAt: Long,
    val completedAt: Long? = null,
    val createdAt: Long = handledAt,
)

enum class MagnetShape { CIRCLE, SQUARE, DIAMOND, HEART, FLOWER, STAR, DROP, TRIANGLE }

/** Sem vermelho: vermelho é só para atrasado. */
enum class MagnetColor { BLUE, GREEN, YELLOW, ORANGE, PINK, PURPLE, TEAL, BROWN }

@Serializable
@Entity
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: MagnetColor,
    val shape: MagnetShape,
    val position: Int = 0,
)

/** Cópia do que valia na hora: mudar ou excluir o lembrete não reescreve o histórico. */
@Serializable
@Entity(
    foreignKeys = [ForeignKey(Reminder::class, ["id"], ["reminderId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("reminderId"), Index("doneAt")],
)
data class DoneEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val reminderId: Long?,
    val title: String,
    val categoryName: String? = null,
    val color: MagnetColor? = null,
    val shape: MagnetShape? = null,
    val dueAt: LocalDateTime,
    val doneAt: Long,
)
