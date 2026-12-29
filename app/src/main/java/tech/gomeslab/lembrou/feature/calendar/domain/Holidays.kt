package tech.gomeslab.lembrou.feature.calendar.domain

import java.time.LocalDate

/** `optional` é ponto facultativo: muita gente folga, mas a lei não obriga. */
data class Holiday(val date: LocalDate, val name: String, val optional: Boolean = false) {
    val kind: String get() = if (optional) "ponto facultativo" else "feriado"
}

/** Domingo de Páscoa, de onde saem os feriados móveis. Algoritmo gregoriano anônimo (Meeus). */
fun easter(year: Int): LocalDate {
    val a = year % 19
    val b = year / 100
    val c = year % 100
    val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
    val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
    val m = (a + 11 * h + 22 * l) / 451
    val n = h + l - 7 * m + 114
    return LocalDate.of(year, n / 31, n % 31 + 1)
}

/** Feriados nacionais e os pontos facultativos que quase todo mundo folga. */
fun holidays(year: Int): List<Holiday> {
    val easter = easter(year)
    fun fixed(month: Int, day: Int, name: String) = Holiday(LocalDate.of(year, month, day), name)
    return listOfNotNull(
        fixed(1, 1, "Ano-novo"),
        Holiday(easter.minusDays(48), "Segunda de Carnaval", optional = true),
        Holiday(easter.minusDays(47), "Carnaval", optional = true),
        Holiday(easter.minusDays(2), "Sexta-feira Santa"),
        fixed(4, 21, "Tiradentes"),
        fixed(5, 1, "Dia do Trabalho"),
        Holiday(easter.plusDays(60), "Corpus Christi", optional = true),
        fixed(9, 7, "Independência do Brasil"),
        fixed(10, 12, "Nossa Senhora Aparecida"),
        fixed(11, 2, "Finados"),
        fixed(11, 15, "Proclamação da República"),
        // Lei 14.759, de dezembro de 2023.
        fixed(11, 20, "Consciência Negra").takeIf { year >= 2024 },
        fixed(12, 25, "Natal"),
    ).sortedBy { it.date }
}

fun holidaysBetween(from: LocalDate, to: LocalDate): List<Holiday> =
    (from.year..to.year).flatMap(::holidays).filter { it.date in from..to }
