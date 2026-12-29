# CLAUDE.md

Este arquivo orienta o Claude Code (claude.ai/code) ao trabalhar neste repositório.

## Visão geral

**Lembrou** é um app Android nativo de lembretes, pessoal (um usuário, sem conta e sem internet), que insiste até a pessoa responder. O que importa acima de tudo: **o aviso chegar**. O celular de uso é um Samsung com One UI.

## Comandos

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug   # compila, testes de regras (JVM) e lint
./gradlew assembleDebugAndroidTest                    # testes de aparelho, na versão de teste:
adb install --user 0 -r app/build/outputs/apk/debug/app-debug.apk
adb install --user 0 -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w tech.gomeslab.lembrou.debug.test/androidx.test.runner.AndroidJUnitRunner
adb shell am instrument -w -e sample true -e class tech.gomeslab.lembrou.SampleData tech.gomeslab.lembrou.debug.test/androidx.test.runner.AndroidJUnitRunner   # só preenche exemplos
./gradlew assembleRelease                             # versão de uso
```

- `tech.gomeslab.lembrou` é a versão de uso, com lembretes reais: nunca limpar, desinstalar nem testar nela. `tech.gomeslab.lembrou.debug` ("Lembrou teste") é a dos testes, que apagam os dados dela. No fim, `adb shell pm clear tech.gomeslab.lembrou.debug`, senão os exemplos ficam tocando no celular.
- O celular tem um segundo perfil (Pasta Segura) que o adb não acessa: `install`, `pm list` e `pm uninstall` levam `--user 0`.
- **Não** usar `connectedDebugAndroidTest`: desinstala o app no fim e leva junto as permissões.
- As duas são assinadas com a chave de debug deste PC. Trocar de chave obriga a desinstalar, o que apaga os dados.

## Travas de build

- O Kotlin vem embutido no AGP 9: **não** aplicar `org.jetbrains.kotlin.android`. Os plugins `compose` e `serialization` usam a versão do Kotlin do AGP, e o KSP acompanha.
- Com esse KSP, função `suspend` de DAO que altera dados precisa devolver `Int`/`Long`, não `Unit`.
- As bibliotecas estão na última versão que aceita compileSdk 36. As seguintes exigem o 37.
- O schema do Room é exportado em `app/schemas`. Mudou uma entidade: suba a versão do banco e escreva a migração. Não há fallback destrutivo.

## Arquitetura

`core/` (banco, relógio, tema, componentes, navegação, injeção) e `feature/<área>/{data,domain,ui}`: `reminder`, `alert`, `calendar`, `widget`, `backup`, `settings`.

As entidades do Room (`reminder/domain/Model.kt`) **são** os modelos de domínio. Regra fica em `domain/`, em funções puras e testadas; ViewModel junta fluxos e expõe um `StateFlow`; tela só mostra. Quem o Android cria sem tela (receivers, widget, folhas por cima da tela inicial) pega as dependências em `Context.appEntry`.

### Lembrete

- Horários são locais (`LocalDateTime`): "9h" continua 9h se o fuso mudar.
- `start` é a primeira data da série, e a repetição sempre é contada dela, para o dia 31 não virar 28 de vez. `dueAt` é a vez que vale agora; `ringsAt` é ela ou a hora adiada.
- Repetição não acumula: atrasada, continua uma só; Feito vai para a próxima data futura.
- Feito, Adiar e Pular recebem o `dueAt` que a pessoa viu. Toque atrasado na notificação ou no widget não pode valer para a vez seguinte.
- `DoneEntry` guarda uma cópia do que valia na hora. Excluir o lembrete não apaga o histórico.

### Avisos

- `AlertSync.sync()` é a única rodada: compara banco e relógio, arma alarmes, mostra e tira notificações, atualiza o widget. Não depende de quem chamou. Toda mudança em lembrete, categoria ou ajuste termina nela (`RemindersChanged`).
- `handledAt` diz até quando tudo já foi avisado; `planRound` decide o resto. Só é gravado **depois** de mostrar: se o processo morrer no meio, toca de novo em vez de se perder.
- Um alarme por motivo (`Slot`). O próximo lembrete novo usa `setAlarmClock`, o mais garantido; o resto, `setExactAndAllowWhileIdle`. `SAFETY` é armado antes de cada rodada, ainda no receiver, e só sai quando ela termina bem.
- O primeiro aviso toca mesmo de madrugada; a pausa da noite segura só as repetições, também a que venceu com o celular desligado. Uma rodada toca um som, por mais avisos que tenha.
- Banco e ajustes ficam no armazenamento liberado antes do primeiro desbloqueio, e os receivers são `directBootAware`: o aviso sai mesmo se o celular reiniciar de madrugada. Nada nesse caminho pode usar o armazenamento comum.
- O app respeita silencioso e Não perturbe, por decisão do usuário. Som e vibração do canal não mudam por código depois de instalado.
- `AlertSimulationTest` vive semanas de uso ao acaso andando só pelos alarmes armados. Mudou `planRound`: rode uma vez com 1500 celulares em vez de 100 (uns 40 s).

Armadilhas do Android que já custaram um erro:
- Cancelar o resumo de um grupo cancela as notificações dele. O resumo fica até a última ser respondida.
- `setWhen` com hora antiga tira o destaque da notificação ou a faz ser recusada.
- Em rajada, o Android descarta as últimas. A que toca vai primeiro.
- `getLaunchIntentForPackage` devolve null antes do primeiro desbloqueio. Use `MainActivity.home`.

### Feriados

Nacionais e pontos facultativos calculados por regra (`Holidays.kt`), sem linha no banco. Um aviso por feriado, na véspera, sem insistir.

### Widget

`RemoteViews` nativo, com linhas fixas em vez de lista: cada ímã e cada título tem o próprio toque. As medidas de `widget.xml` se repetem em `WidgetUpdater` para saber quantas linhas cabem; mudou uma, mude a outra (`WidgetTest` confere, também com letra grande). As cores em `res/values*/colors.xml` são as de `Theme.kt`, e o teste confere.

### Cópia de segurança

Um `.json` com as próprias entidades. Restaurar confere tudo antes, **substitui** o conteúdo numa transação só e passa por uma rodada de avisos. Campo novo precisa de valor padrão, senão cópia antiga não abre.

## Adiado

Criação por texto com o Gemini, até o usuário ter a chave da API. O rascunho está no ramo local `gemini`, ainda sem compilar. Até lá, o app não pede permissão de internet.

## Convenções

- Código em inglês, interface em português. Comentário só para uma restrição que o código não mostra.
- Cores e medidas vêm de `core/ui/theme/Theme.kt` (`Palette`, `Space`, `Sizes`). Cor viva só em categoria e no atrasado; vermelho nunca é cor de categoria.
- Categoria é um ímã: forma **e** cor, para não depender só da cor.
- Tocar no que é atalho de fora (widget, criação rápida) abre por `MainActivity.edit/calendar/new`. `launchSingleTop` compara só o tipo da tela: de um lembrete para outro, manteria o primeiro.
- Valor inválido vira mensagem; nunca é descartado em silêncio.
- Toda regra nova ou corrigida leva teste. Mudança visual se confere no aparelho, claro e escuro, também com letra a 150%.

## Manutenção deste arquivo

Atualize a linha afetada quando uma mudança tornar algo aqui incorreto. Edite no lugar, sem deixar crescer; descreva padrões, não liste arquivos.
