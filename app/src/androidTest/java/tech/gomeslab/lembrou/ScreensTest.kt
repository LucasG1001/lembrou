package tech.gomeslab.lembrou

import android.content.Intent
import android.os.SystemClock
import android.view.WindowInsets
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsMatcher.Companion.keyIsDefined
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import tech.gomeslab.lembrou.core.di.appEntry
import tech.gomeslab.lembrou.feature.alert.data.Notifier
import tech.gomeslab.lembrou.feature.alert.ui.SnoozeActivity
import tech.gomeslab.lembrou.feature.calendar.domain.holidaysBetween
import tech.gomeslab.lembrou.feature.reminder.domain.capitalized
import tech.gomeslab.lembrou.feature.reminder.domain.fullText
import tech.gomeslab.lembrou.feature.reminder.domain.text
import tech.gomeslab.lembrou.feature.widget.QuickAddActivity
import java.time.LocalDate
import java.time.YearMonth

/** Usa o app de teste como uma pessoa usaria. Troca os dados dele pelos exemplos antes de cada caso. */
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    @get:Rule(order = 0)
    val samples = object : ExternalResource() {
        override fun before() = fillSamples()
    }

    @get:Rule(order = 1)
    val ui = createAndroidComposeRule<MainActivity>()

    /** Na troca de uma tela por outra há um instante sem nenhuma. */
    private fun nodes(what: SemanticsMatcher) = ui.onAllNodes(what).fetchSemanticsNodes(atLeastOneRootRequired = false)
    private fun shown(what: SemanticsMatcher) = nodes(what).isNotEmpty()
    private fun see(what: SemanticsMatcher) = waitFor("Não apareceu: ${what.description}") { shown(what) }
    private fun see(text: String) = see(hasText(text))
    private fun seeStart(text: String) = see(hasText(text, substring = true))
    private fun gone(text: String) = waitFor("Não sumiu: $text") { shown(isRoot()) && !shown(hasText(text)) }

    /** Se falhar, a mensagem conta o que estava na tela. */
    private fun waitFor(problem: String, done: () -> Boolean) = try {
        ui.waitUntil(problem, WAIT, done)
    } catch (e: ComposeTimeoutException) {
        val texts = nodes(keyIsDefined(SemanticsProperties.Text)).flatMap { it.config[SemanticsProperties.Text] }
        throw AssertionError("$problem. Na tela: ${texts.joinToString(" | ")}", e)
    }

    private fun press(what: SemanticsMatcher) {
        see(what and hasClickAction())
        val target = ui.onAllNodes(what and hasClickAction()).onFirst()
        // Primeiro o teclado: abrindo depois da rolagem, ele cobriria o botão.
        if (shown(hasSetTextAction() and isFocused())) waitKeyboard(target)
        // Só rola quem está numa página com rolagem.
        runCatching { target.performScrollTo() }
        target.performClick()
    }

    /** O teclado abre fora do relógio do teste e empurra a tela: espera aparecer e tudo parar no lugar. */
    private fun waitKeyboard(target: SemanticsNodeInteraction) {
        val window = (target.fetchSemanticsNode().root as ViewRootForTest).view
        // Pode não vir, com outra janela por cima da que tem o campo.
        runCatching { ui.waitUntil(KEYBOARD) { window.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true } }
        var places = emptyList<Rect>()
        var since = 0L
        waitFor("Não parou de se mexer") {
            val now = nodes(hasClickAction()).map { it.boundsInWindow }
            if (now != places) { places = now; since = SystemClock.uptimeMillis() }
            SystemClock.uptimeMillis() - since > STILL
        }
    }
    private fun press(text: String) = press(hasText(text))
    private fun pressIcon(label: String) = press(hasContentDescription(label))

    /** Rola até achar: o teclado aberto encolhe a lista, e a mudança chega um instante depois. */
    private fun find(text: String, axis: SemanticsPropertyKey<ScrollAxisRange> = SemanticsProperties.VerticalScrollAxisRange) = waitFor("Não está na lista: $text") {
        runCatching { ui.onNode(hasScrollToNodeAction() and keyIsDefined(axis)).performScrollToNode(hasText(text)) }.isSuccess
    }

    private fun field(text: String) = ui.onNode(hasText(text) and hasSetTextAction())
    private fun write(text: String) {
        see("O que você precisa lembrar?")
        field("O que você precisa lembrar?").performTextInput(text)
        press("Criar")
    }

    @Test
    fun undoBelongsToTheLastAction() {
        write("Comprar filtro")
        press("Amanhã cedo")
        see("Salvo para amanhã, 8:00.")
        pressIcon("Marcar como feito: Pagar a luz")
        seeStart("Feito. Próxima vez:")
        gone("Atrasados")
        press("Desfazer")
        see("Atrasados")
        find("Comprar filtro")
    }

    @Test
    fun chooseOpensTheEditorWithTheText() {
        write("Renovar o passaporte")
        press("Escolher")
        see("Novo lembrete")
        see("Renovar o passaporte")
        press("Salvar")
        see("Escolha o dia e a hora.")
        press("Amanhã cedo")
        seeStart("Toca amanhã, 8:00")
        press("Salvar")
        gone("Novo lembrete")
        find("Renovar o passaporte")
    }

    @Test
    fun snoozeUndoAndSkip() {
        press("Adiar")
        press("1 hora")
        seeStart("Adiado para")
        gone("Atrasados")
        press("Desfazer")
        see("Atrasados")
        press("Adiar")
        press("Pular esta vez")
        seeStart("Pulado. Próxima vez:")
        gone("Atrasados")
    }

    @Test
    fun snoozeToAChosenMoment() {
        press("Adiar")
        press("Escolher dia e hora")
        press("Usar esta data")
        press("Usar esta hora")
        seeStart("Adiado para")
        gone("Atrasados")
    }

    @Test
    fun editKeepsOrDiscards() {
        press("Buscar encomenda na portaria")
        see("Lembrete")
        field("Buscar encomenda na portaria").performTextReplacement("Buscar encomenda no correio")
        pressIcon("Voltar")
        see("Descartar as mudanças?")
        press("Continuar editando")
        press("Salvar")
        gone("Lembrete")
        press("Buscar encomenda no correio")
        see("Lembrete")
        field("Buscar encomenda no correio").performTextReplacement("Outra coisa")
        pressIcon("Voltar")
        press("Descartar")
        see("Buscar encomenda no correio")
        gone("Outra coisa")
    }

    @Test
    fun deleteAfterConfirming() {
        press("Buscar encomenda na portaria")
        pressIcon("Excluir")
        see("Excluir este lembrete?")
        press("Excluir")
        see("Amanhã")
        gone("Buscar encomenda na portaria")
    }

    @Test
    fun reopenFromHistory() {
        pressIcon("Marcar como feito: Buscar encomenda na portaria")
        see("Feito.")
        pressIcon("Feitos")
        press("Reabrir")
        gone("Buscar encomenda na portaria")
        pressIcon("Voltar")
        see("Buscar encomenda na portaria")
    }

    @Test
    fun calendarCreatesOnTheChosenDay() {
        val today = LocalDate.now()
        val day = today.plusMonths(1).withDayOfMonth(15)
        pressIcon("Calendário")
        pressIcon("Próximo mês")
        see(YearMonth.from(day).text().capitalized())
        press(hasContentDescription(day.fullText(today), substring = true))
        find("Novo lembrete neste dia")
        press("Novo lembrete neste dia")
        see("Novo lembrete")
        seeStart("Toca ${day.atTime(8, 0).text(today)}")
        press("À tarde")
        seeStart("Toca ${day.atTime(14, 0).text(today)}")
        field("O que você precisa lembrar?").performTextInput("Levar o gato ao veterinário")
        press("Salvar")
        gone("Novo lembrete")
        find("Levar o gato ao veterinário")
        pressIcon("Voltar")
        find("Levar o gato ao veterinário")
    }

    @Test
    fun holidayOpensTheCalendarAndCanBeHidden() {
        val today = LocalDate.now()
        val holiday = holidaysBetween(today, today.plusDays(7)).firstOrNull()
        assumeTrue("Nenhum feriado nos próximos 7 dias", holiday != null)
        find(holiday!!.name)
        press(holiday.name)
        see("Calendário")
        find(holiday.date.text(today).capitalized())
        pressIcon("Voltar")
        pressIcon("Ajustes")
        press("Mostrar na lista e avisar na véspera")
        pressIcon("Voltar")
        find("Trocar o filtro da água")
        gone(holiday.name)
    }

    @Test
    fun settingsStayAsChosen() {
        pressIcon("Ajustes")
        press("30 min")
        see(hasText("30 min") and isSelected())
        see("Começa")
        press("Segurar as repetições")
        gone("Começa")
        pressIcon("Voltar")
        pressIcon("Ajustes")
        see(hasText("30 min") and isSelected())
        gone("Começa")
    }

    @Test
    fun riskLeadsToTheFix() {
        val app = ui.activity.packageName
        shell("dumpsys deviceidle whitelist -$app")
        pressIcon("Feitos")
        pressIcon("Voltar")
        see("Os avisos podem falhar")
        press("Conferir")
        see("A economia de bateria pode atrasar os avisos")
        see(hasText("Deixar sem restrição") and hasClickAction())
        shell("dumpsys deviceidle whitelist +$app")
        pressIcon("Voltar")
        see("Atrasados")
        gone("Os avisos podem falhar")
    }

    @Test
    fun testReminderIsARealOne() {
        pressIcon("Ajustes")
        press("Os avisos estão funcionando?")
        press("Testar agora")
        seeStart("Toca às")
        pressIcon("Voltar")
        pressIcon("Voltar")
        find("Teste do Lembrou")
    }

    @Test
    fun snoozeFromTheNotification() {
        see("Atrasados")
        val late = runBlocking { ui.activity.appEntry.reminders().open.first().first { it.title == "Pagar a luz" } }
        ui.activity.startActivity(
            Intent(ui.activity, SnoozeActivity::class.java).putExtra(Notifier.ID, late.id).putExtra(Notifier.DUE_AT, late.dueAt.toString()),
        )
        press("3 horas")
        gone("Atrasados")
    }

    @Test
    fun quickAddWritesOverTheHomeScreen() {
        see("Atrasados")
        ui.activity.startActivity(Intent(ui.activity, QuickAddActivity::class.java))
        see(hasSetTextAction() and isFocused())
        write("Comprar pilhas")
        press("Amanhã cedo")
        see("Atrasados")
        find("Comprar pilhas")
        ui.activity.startActivity(Intent(ui.activity, QuickAddActivity::class.java))
        see(hasSetTextAction() and isFocused())
        write("Renovar o seguro")
        press("Escolher")
        see("Novo lembrete")
        see("Renovar o seguro")
    }

    @Test
    fun widgetOpensTheRightScreenOnce() {
        see("Atrasados")
        val late = runBlocking { ui.activity.appEntry.reminders().open.first().first { it.title == "Pagar a luz" } }
        repeat(2) {
            ui.activity.startActivity(MainActivity.edit(ui.activity, late.id))
            see("Lembrete")
        }
        pressIcon("Voltar")
        see("Atrasados")
        gone("Lembrete")
        ui.activity.startActivity(MainActivity.calendar(ui.activity))
        see("Calendário")
        pressIcon("Voltar")
        see("Atrasados")
        // Excluído enquanto o widget ainda mostrava.
        ui.activity.startActivity(MainActivity.edit(ui.activity, 999_999))
        see("Atrasados")
        gone("Lembrete")
    }

    @Test
    fun categoryFromCreationToRemoval() {
        pressIcon("Ajustes")
        press("Categorias")
        press("Nova categoria")
        see("Nome da categoria")
        field("Nome da categoria").performTextInput("Carro")
        press("Salvar")
        gone("Salvar")
        see("Carro")
        pressIcon("Voltar")
        see("Avisos")
        pressIcon("Voltar")
        see("Todas")
        find("Carro", SemanticsProperties.HorizontalScrollAxisRange)
        press("Carro")
        see("Nada em Carro")
        write("Trocar o óleo")
        press("Amanhã cedo")
        find("Trocar o óleo")
        pressIcon("Ajustes")
        press("Categorias")
        press("Carro")
        press("Excluir categoria")
        see("Excluir Carro?")
        press("Excluir")
        gone("Carro")
        pressIcon("Voltar")
        see("Avisos")
        pressIcon("Voltar")
        find("Trocar o óleo")
    }

    @Test
    fun typedTextSurvivesTheScreenBeingRecreated() {
        see("O que você precisa lembrar?")
        field("O que você precisa lembrar?").performTextInput("Ideia pela metade")
        ui.activityRule.scenario.recreate()
        see("Ideia pela metade")
        press("Criar")
        press("Escolher")
        see("Novo lembrete")
        field("Ideia pela metade").performTextReplacement("Ideia inteira")
        ui.activityRule.scenario.recreate()
        see("Ideia inteira")
    }

    private companion object {
        const val WAIT = 4_000L
        const val STILL = 200L
        /** Tempo para o teclado aparecer num celular ocupado. */
        const val KEYBOARD = 1_500L
    }
}
