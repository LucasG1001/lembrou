package tech.gomeslab.lembrou.core.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import tech.gomeslab.lembrou.core.data.AppDatabase
import tech.gomeslab.lembrou.feature.alert.data.AlertSync
import tech.gomeslab.lembrou.feature.reminder.data.RemindersChanged
import javax.inject.Qualifier
import javax.inject.Singleton

/** Trabalho que não pode morrer com a tela, como marcar um lembrete como feito. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AppScope

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase = AppDatabase.open(context)

    @Provides
    @Singleton
    @AppScope
    fun appScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    fun remindersChanged(alerts: AlertSync): RemindersChanged = RemindersChanged { alerts.sync() }
}
