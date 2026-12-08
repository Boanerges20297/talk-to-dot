# Bingo Chamada (Android)

Experimento baseado no [Talk to Dot](https://github.com/looizao/talk-to-dot), MIT. O [HeyDot](https://github.com/thaninbew/heydot) é uma referência de fluxo, não contém código reaproveitado neste projeto.

1. Instale o APK de teste. Ele tem pacote próprio e não substitui o Bingo Voz nem o Gemini.
2. Abra Bingo Chamada e habilite o serviço correspondente nas configurações de Acessibilidade se estiver de acordo com a permissão de leitura da interface. Se o Android não permitir, não prossiga: abra o Dot no app oficial e use o telefone da conversa.
3. Com o aparelho desbloqueado, toque em **Ligar para meu Dot (teste)**. Se só abrir a conversa, use o telefone manualmente. Ajuste o nome caso seu Dot não se chame Bingo.

A automação só fica armada em memória por 30 segundos após um toque explícito, para ao bloquear a tela e opera exclusivamente em primeiro plano no app oficial do ChatGPT. Não aciona o microfone e não envia mensagens. Só tenta clicar uma vez se encontrar o campo editável do Dot certo e um único botão de chamada com um rótulo conhecido. Não usa coordenadas. O clique solicitado ao Android não comprova que a chamada conectou; a interface real deve ser testada no aparelho. O acionamento “Ei, Bingo” permanece no projeto Bingo Voz, ainda separado.

## Build

Use a API 35, Android Build Tools, Java e ECJ:

```bash
ANDROID_JAR=/caminho/android.jar ANDROID_BUILD_TOOLS=/caminho/build-tools ECJ_JAR=/caminho/ecj.jar ./scripts/build-bingo.sh
```
