package tech.gomeslab.lembrou.feature.alert.domain

import tech.gomeslab.lembrou.feature.reminder.domain.plural

/** O que o celular diz sobre os avisos. */
data class Health(
    val notifications: Boolean = true,
    /** Canal Lembretes ligado e com som. */
    val sound: Boolean = true,
    val background: Boolean = true,
    /** Fora da economia de bateria. */
    val battery: Boolean = true,
    val doNotDisturb: Boolean = false,
    /** Liberado pela pessoa para tocar mesmo no Não perturbar. */
    val exception: Boolean = false,
    val silent: Boolean = false,
)

/** `serious`: sem resolver, lembrete se perde. Os outros só tiram o som, e pode ter sido de propósito. */
enum class Trouble(val serious: Boolean) {
    NOTIFICATIONS(true), SOUND(true), BACKGROUND(true), BATTERY(true), DO_NOT_DISTURB(false), SILENT(false)
}

fun Health.troubles(): List<Trouble> = listOfNotNull(
    Trouble.NOTIFICATIONS.takeIf { !notifications },
    Trouble.SOUND.takeIf { notifications && !sound },
    Trouble.BACKGROUND.takeIf { !background },
    Trouble.BATTERY.takeIf { !battery },
    Trouble.DO_NOT_DISTURB.takeIf { doNotDisturb && !exception },
    Trouble.SILENT.takeIf { silent && !doNotDisturb },
)

/** Menos de um minuto é o normal do Android, não atraso. */
fun delayText(millis: Long): String {
    val minutes = millis / 60_000
    return when {
        minutes < 1 -> "no horário"
        minutes < 60 -> "$minutes min de atraso"
        minutes < 24 * 60 -> plural(minutes / 60, "hora", "horas") + " de atraso"
        else -> plural(minutes / (24 * 60), "dia", "dias") + " de atraso"
    }
}
