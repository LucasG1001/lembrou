package tech.gomeslab.lembrou.feature.alert.data

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import dagger.hilt.android.qualifiers.ApplicationContext
import tech.gomeslab.lembrou.MainActivity
import tech.gomeslab.lembrou.feature.alert.AlertReceiver
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Cada motivo para acordar tem o próprio alarme: um que atrase ou se perca não segura os outros. */
enum class Slot { NEW, NAG, HOLIDAY, DAILY, SAFETY }

/** `MissingPermission`: a permissão que vale aqui é USE_EXACT_ALARM, dada na instalação, e o lint só procura a outra. */
@SuppressLint("MissingPermission")
@Singleton
open class AlarmScheduler @Inject constructor(@ApplicationContext private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    /** Sem `at`, desarma. */
    open fun arm(slot: Slot, at: Instant?) {
        val intent = pending(context, slot)
        when {
            at == null -> alarms.cancel(intent)
            // O mais garantido do Android, o mesmo do despertador. Por isso mostra o ícone de alarme na barra.
            slot == Slot.NEW -> alarms.setAlarmClock(AlarmManager.AlarmClockInfo(at.toEpochMilli(), openApp(context)), intent)
            else -> alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), intent)
        }
    }

    open fun armSafety(attempt: Int) = armSafety(context, attempt)

    companion object {
        const val ATTEMPT = "attempt"
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

        private fun pending(context: Context, slot: Slot, attempt: Int = 0): PendingIntent = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, AlertReceiver::class.java).setAction(slot.name).putExtra(ATTEMPT, attempt).addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
            FLAGS,
        )

        /**
         * Rede de segurança: armada antes de cada rodada e desarmada quando ela termina bem. Se o processo
         * morrer ou algo falhar no meio, tenta de novo em 2, 4, 8... até 64 minutos.
         */
        fun armSafety(context: Context, attempt: Int) {
            val wait = 2 * 60_000L shl attempt.coerceIn(0, 5)
            context.getSystemService(AlarmManager::class.java).setExactAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + wait, pending(context, Slot.SAFETY, attempt),
            )
        }

        /**
         * Como tocar no ícone do app: volta para onde a pessoa estava. Montado à mão porque
         * `getLaunchIntentForPackage` não acha a tela enquanto o celular não é desbloqueado pela primeira vez.
         */
        fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
            FLAGS,
        )
    }
}
