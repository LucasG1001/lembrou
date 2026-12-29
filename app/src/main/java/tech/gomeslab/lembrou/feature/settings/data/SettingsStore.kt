package tech.gomeslab.lembrou.feature.settings.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import tech.gomeslab.lembrou.feature.alert.domain.AlertPrefs
import tech.gomeslab.lembrou.feature.reminder.domain.DayTimes
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class Settings(
    val alerts: AlertPrefs = AlertPrefs(),
    val times: DayTimes = DayTimes(),
    /** Feriados na lista e aviso na véspera. */
    val holidays: Boolean = true,
)

/** Uma rodada que avisou: quando devia e quanto demorou. */
@Serializable
data class AlertLog(val at: Long, val late: Long)

/** O que os avisos precisam lembrar entre uma rodada e outra. */
data class AlertMemory(
    /** Último feriado já avisado. */
    val holidayTold: LocalDate? = null,
    val log: List<AlertLog> = emptyList(),
    /** A pessoa disse que tirou o app da suspensão da Samsung, coisa que o Android não deixa conferir. */
    val sleepSorted: Boolean = false,
)

@Singleton
class SettingsStore @Inject constructor(@ApplicationContext context: Context) {
    // Ao lado do banco, liberado antes do primeiro desbloqueio. O atalho `preferencesDataStore` ignoraria isso
    // e usaria a pasta comum.
    private val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = { File(context.createDeviceProtectedStorageContext().filesDir, "settings.preferences_pb") },
    )

    val settings: Flow<Settings> = store.data.map { it.toSettings() }.distinctUntilChanged()
    val memory: Flow<AlertMemory> = store.data.map { it.toMemory() }.distinctUntilChanged()

    /** Muda a partir do que está gravado agora, para dois toques seguidos não se atropelarem. */
    suspend fun update(change: (Settings) -> Settings) {
        store.edit { it.write(change(it.toSettings())) }
    }

    suspend fun told(holiday: LocalDate) { store.edit { it[HOLIDAY_TOLD] = holiday.toEpochDay() } }

    suspend fun log(entry: AlertLog) {
        store.edit { it[LOG] = Json.encodeToString(LOG_LIST, (listOf(entry) + it.toMemory().log).take(LOG_SIZE)) }
    }

    suspend fun sortedSleep() { store.edit { it[SLEEP_SORTED] = true } }

    private fun Preferences.toSettings(): Settings {
        val base = Settings()
        fun time(key: Preferences.Key<Int>, default: LocalTime) = this[key]?.let { LocalTime.ofSecondOfDay(it * 60L) } ?: default
        return Settings(
            AlertPrefs(
                this[NAG] ?: base.alerts.nagMinutes, this[QUIET] ?: base.alerts.quietOn,
                time(QUIET_START, base.alerts.quietStart), time(QUIET_END, base.alerts.quietEnd),
            ),
            DayTimes(time(MORNING, base.times.morning), time(AFTERNOON, base.times.afternoon), time(EVENING, base.times.evening)),
            this[HOLIDAYS] ?: base.holidays,
        )
    }

    private fun MutablePreferences.write(value: Settings) {
        fun time(key: Preferences.Key<Int>, time: LocalTime) { this[key] = time.toSecondOfDay() / 60 }
        this[NAG] = value.alerts.nagMinutes
        this[QUIET] = value.alerts.quietOn
        time(QUIET_START, value.alerts.quietStart)
        time(QUIET_END, value.alerts.quietEnd)
        time(MORNING, value.times.morning)
        time(AFTERNOON, value.times.afternoon)
        time(EVENING, value.times.evening)
        this[HOLIDAYS] = value.holidays
    }

    private fun Preferences.toMemory() = AlertMemory(
        this[HOLIDAY_TOLD]?.let(LocalDate::ofEpochDay),
        this[LOG]?.let { text -> runCatching { Json.decodeFromString(LOG_LIST, text) }.getOrNull() }.orEmpty(),
        this[SLEEP_SORTED] ?: false,
    )

    private companion object {
        const val LOG_SIZE = 30
        val LOG_LIST = ListSerializer(AlertLog.serializer())
        val NAG = intPreferencesKey("nag_minutes")
        val QUIET = booleanPreferencesKey("quiet")
        val QUIET_START = intPreferencesKey("quiet_start")
        val QUIET_END = intPreferencesKey("quiet_end")
        val MORNING = intPreferencesKey("morning")
        val AFTERNOON = intPreferencesKey("afternoon")
        val EVENING = intPreferencesKey("evening")
        val HOLIDAYS = booleanPreferencesKey("holidays")
        val HOLIDAY_TOLD = longPreferencesKey("holiday_told")
        val LOG = stringPreferencesKey("alert_log")
        val SLEEP_SORTED = booleanPreferencesKey("sleep_sorted")
    }
}
