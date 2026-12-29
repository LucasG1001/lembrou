package tech.gomeslab.lembrou.feature.alert.data

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import dagger.hilt.android.qualifiers.ApplicationContext
import tech.gomeslab.lembrou.feature.alert.domain.Health
import javax.inject.Inject
import javax.inject.Singleton

/** Pergunta ao Android tudo o que pode calar ou atrasar um aviso. */
@Singleton
class HealthReader @Inject constructor(@ApplicationContext private val context: Context, private val notifier: Notifier) {
    val samsung: Boolean = Build.MANUFACTURER.equals("samsung", ignoreCase = true)

    fun read(): Health {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = notifier.dueChannel()
        return Health(
            notifications = manager.areNotificationsEnabled(),
            sound = channel != null && channel.importance >= NotificationManager.IMPORTANCE_DEFAULT && channel.sound != null,
            background = !context.getSystemService(ActivityManager::class.java).isBackgroundRestricted,
            battery = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName),
            doNotDisturb = manager.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL,
            exception = channel?.canBypassDnd() == true,
            silent = context.getSystemService(AudioManager::class.java).ringerMode != AudioManager.RINGER_MODE_NORMAL,
        )
    }
}
