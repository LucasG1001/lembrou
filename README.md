# Lembrou

App Android de lembretes que insiste até você responder. Pessoal: um usuário, sem conta e sem internet. Tudo fica no celular.

## O que faz

- **Criar em segundos:** escreva o que precisa lembrar e toque em "Em 1 hora", "Hoje à noite", "Amanhã cedo" ou escolha o dia e a hora.
- **Insistir:** toca na hora marcada e repete a cada 10 min até você tocar em Feito, Adiar ou Pular. Das 22h às 7h, só as repetições esperam. O ritmo e a pausa mudam em Ajustes.
- **Repetir:** todo dia, em dias da semana, no mês (dia 31, último dia, última sexta) ou no ano, com data final se quiser.
- **Avisar antes:** de 10 min a 1 semana antes. Cada aviso antecipado toca uma vez.
- **Feriados nacionais:** entram sozinhos na lista e no calendário, com aviso na véspera.
- **Calendário:** o ícone no topo abre o mês, com os lembretes e feriados de cada dia.
- **Widget:** próximos lembretes na tela inicial. Tocar no ímã marca como feito; o "+" cria por cima da tela inicial.
- **Cópia de segurança:** em Ajustes, um arquivo `.json` com tudo. Restaurar substitui o que está no app.

## Primeiro uso

1. Permita as notificações quando o app pedir.
2. Em **Ajustes > Os avisos estão funcionando?**, resolva o que aparecer. No Samsung, coloque o Lembrou em "Apps nunca suspensos".
3. Se o celular fica no Não perturbe, adicione o Lembrou às exceções. O app respeita o modo e não toca sem isso.
4. Toque em **Testar agora** e apague a tela.

## Instalar

Com o celular ligado por USB e a depuração ativada:

```bash
./gradlew assembleRelease
adb install --user 0 -r app/build/outputs/apk/release/app-release.apk
```

O `--user 0` instala só no perfil principal, sem tocar na Pasta Segura da Samsung. Instalar por cima mantém os lembretes.

A versão de uso é assinada com a chave de debug deste PC (`~/.android/debug.keystore`). Guarde esse arquivo: sem ele, só dá para atualizar desinstalando antes, o que apaga os lembretes. Antes de trocar de PC ou de celular, salve uma cópia de segurança em Ajustes.

## Desenvolver

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug
```

A versão de teste se chama "Lembrou teste" e tem ID próprio (`.debug`), então nada do que ela faz encosta nos lembretes de verdade. Detalhes em [CLAUDE.md](CLAUDE.md).

A fonte Gabarito tem licença livre, em [LICENSE-Gabarito.txt](LICENSE-Gabarito.txt).
