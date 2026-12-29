package tech.gomeslab.lembrou.feature.alert.data

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tech.gomeslab.lembrou.core.data.AppDatabase
import tech.gomeslab.lembrou.core.time.AppClock
import tech.gomeslab.lembrou.feature.alert.domain.planHoliday
import tech.gomeslab.lembrou.feature.alert.domain.planRound
import tech.gomeslab.lembrou.feature.calendar.domain.holidaysBetween
import tech.gomeslab.lembrou.feature.settings.data.AlertLog
import tech.gomeslab.lembrou.feature.settings.data.SettingsStore
import tech.gomeslab.lembrou.feature.widget.WidgetUpdater
import java.time.Instant
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A rodada de avisos: compara o banco com o relógio, arma os próximos alarmes, avisa o que venceu e tira as
 * notificações que não valem mais. Serve para tudo (alarme, celular ligando, hora trocada, lembrete mudado)
 * porque não depende de quem chamou nem do que aconteceu antes.
 */
@Singleton
class AlertSync @Inject constructor(
    private val db: AppDatabase,
    private val settings: SettingsStore,
    private val clock: AppClock,
    private val alarms: AlarmScheduler,
    private val notifier: Notifier,
    private val widget: WidgetUpdater,
) {
    private val mutex = Mutex()

    suspend fun sync(attempt: Int = 0) = mutex.withLock {
        alarms.armSafety(attempt)
        try {
            round()
            alarms.arm(Slot.SAFETY, null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A rede de segurança continua armada e tenta de novo.
            Log.e("Lembrou", "A rodada de avisos falhou", e)
        }
    }

    private suspend fun round() {
        val dao = db.reminders()
        val now = Instant.ofEpochMilli(clock.millis())
        val zone = clock.zone
        val local = LocalDateTime.ofInstant(now, zone)
        dao.clampHandled(now.toEpochMilli())

        val open = dao.openNow()
        val current = settings.settings.first()
        val round = planRound(open, now, current.alerts, zone)
        val holiday = if (current.holidays) planHoliday(local, settings.memory.first().holidayTold, current.times.morning) else null

        // Primeiro os alarmes: se algo falhar daqui em diante, o próximo lembrete já está garantido.
        alarms.arm(Slot.NEW, round.nextNew)
        alarms.arm(Slot.NAG, round.nextNag)
        alarms.arm(Slot.HOLIDAY, holiday?.next?.atZone(zone)?.toInstant())
        alarms.arm(Slot.DAILY, local.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant())

        val categories = dao.categoriesNow().associateBy { it.id }
        notifier.update(round.alerts, open, categories, holiday?.alert, local)

        // Só conta como avisado depois de mostrar: se morrer antes, toca de novo em vez de se perder.
        holiday?.alert?.let { settings.told(it.date) }
        if (round.alerts.isNotEmpty()) {
            dao.markHandled(round.alerts.map { it.reminder.id }, now.toEpochMilli())
            val due = round.alerts.minOf { it.at }.coerceAtMost(now)
            settings.log(AlertLog(due.toEpochMilli(), now.toEpochMilli() - due.toEpochMilli()))
        }

        val today = local.toLocalDate()
        val holidays = if (current.holidays) holidaysBetween(today, today.plusDays(7)) else emptyList()
        // Enfeite não pode derrubar aviso.
        runCatching { widget.show(open, categories, holidays, local) }.onFailure { Log.w("Lembrou", "O widget não foi atualizado", it) }
    }
}
