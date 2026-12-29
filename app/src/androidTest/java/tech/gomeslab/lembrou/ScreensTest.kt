package tech.gomeslab.lembrou

import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsMatcher.Companion.keyIsDefined
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith

/** Usa o app de teste como uma pessoa usaria. Troca os dados dele pelos exemplos antes de cada caso. */
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    @get:Rule(order = 0)
    val samples = object : ExternalResource() {
        override fun before() = fillSamples()
    }

    @get:Rule(order = 1)
    val ui = createAndroidComposeRule<MainActivity>()

    private fun shown(what: SemanticsMatcher) = ui.onAllNodes(what).fetchSemanticsNodes().isNotEmpty()
    private fun see(what: SemanticsMatcher) = waitFor("Não apareceu: ${what.description}") { shown(what) }
    private fun see(text: String) = see(hasText(text))
    private fun seeStart(text: String) = see(hasText(text, substring = true))
    private fun gone(text: String) = waitFor("Não sumiu: $text") { !shown(hasText(text)) }

    /** Se falhar, a mensagem conta o que estava na tela. */
    private fun waitFor(problem: String, done: () -> Boolean) = try {
        ui.waitUntil(problem, WAIT, done)
    } catch (e: ComposeTimeoutException) {
        val texts = ui.onAllNodes(keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes().flatMap { it.config[SemanticsProperties.Text] }
        throw AssertionError("$problem. Na tela: ${texts.joinToString(" | ")}", e)
    }

    private fun press(what: SemanticsMatcher) {
        see(what and hasClickAction())
        val target = ui.onAllNodes(what and hasClickAction()).onFirst()
        // Só rola quem está numa página com rolagem; o teclado fechando pode ter coberto o botão.
        runCatching { target.performScrollTo() }
        target.performClick()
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
    fun categoryFromCreationToRemoval() {
        pressIcon("Categorias")
        press("Nova categoria")
        see("Nome da categoria")
        field("Nome da categoria").performTextInput("Carro")
        press("Salvar")
        gone("Salvar")
        see("Carro")
        pressIcon("Voltar")
        see("Todas")
        find("Carro", SemanticsProperties.HorizontalScrollAxisRange)
        press("Carro")
        see("Nada em Carro")
        write("Trocar o óleo")
        press("Amanhã cedo")
        find("Trocar o óleo")
        pressIcon("Categorias")
        press("Carro")
        press("Excluir categoria")
        see("Excluir Carro?")
        press("Excluir")
        gone("Carro")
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
    }
}
