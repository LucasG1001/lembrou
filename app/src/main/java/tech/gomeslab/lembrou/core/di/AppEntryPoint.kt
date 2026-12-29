package tech.gomeslab.lembrou.core.di

import android.content.BroadcastReceiver
import android.content.Context
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import tech.gomeslab.lembrou.core.time.AppClock
import tech.gomeslab.lembrou.feature.alert.data.AlertSync
import tech.gomeslab.lembrou.feature.reminder.data.ReminderRepository
import tech.gomeslab.lembrou.feature.settings.data.SettingsStore

/** Para quem o Android cria sozinho, sem tela: receivers, widget e as folhas por cima da tela inicial. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AppEntryPoint {
    fun alerts(): AlertSync
    fun reminders(): ReminderRepository
    fun settings(): SettingsStore
    fun clock(): AppClock
    @AppScope fun scope(): CoroutineScope
}

val Context.appEntry: AppEntryPoint get() = EntryPointAccessors.fromApplication(applicationContext, AppEntryPoint::class.java)

/** Segura o celular acordado até o trabalho terminar. */
fun BroadcastReceiver.work(context: Context, block: suspend AppEntryPoint.() -> Unit) {
    val entry = context.appEntry
    val result = goAsync()
    entry.scope().launch { try { entry.block() } finally { result.finish() } }
}
