package tech.gomeslab.lembrou.core.time

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class AppClock @Inject constructor() {
    open fun millis(): Long = System.currentTimeMillis()
    open val zone: ZoneId get() = ZoneId.systemDefault()

    fun now(): LocalDateTime = Instant.ofEpochMilli(millis()).atZone(zone).toLocalDateTime()

    /** A hora atual, renovada na virada de cada minuto enquanto alguém observa. */
    val minutes: Flow<LocalDateTime> = flow {
        while (true) {
            emit(now())
            delay(60_000 - millis() % 60_000)
        }
    }
}
