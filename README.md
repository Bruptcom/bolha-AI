# BolhaIA — Aplicativo Android (APK)

Projeto nativo em Kotlin para criar uma bolha flutuante translúcida que se sobrepõe a qualquer aplicativo Android e usa o Gemini para:
- **Corrigir** ortografia, gramática e pontuação
- **Traduzir** textos para outros idiomas
- **Adicionar emojis** de acordo com o tom escolhido
- **Somar orçamentos** escritos em texto livre

## Como configurar o endpoint da IA
Abra `app/src/main/java/com/bolhaia/app/ai/GeminiRepository.kt` e substitua `SEU_BACKEND_URL` pela URL do seu servidor que expõe a rota `POST /api/assistant` (ex.: o próprio servidor `server.ts` deste projeto hospedado no Cloud Run).

Assim a sua chave `GEMINI_API_KEY` permanece segura no servidor e nunca vai dentro do APK.

## Como gerar o arquivo .apk
### Opção 1: Pelo GitHub (sem instalar Android Studio)
1. Crie um repositório no GitHub e envie os arquivos deste ZIP.
2. Abra a aba **Actions** e clique em **Build BolhaIA APK → Run workflow**.
3. Quando concluir, baixe o artefato **BolhaIA-debug-apk** contendo o arquivo `app-debug.apk`.

### Opção 2: No computador com Android Studio
1. Extraia o ZIP e abra a pasta no **Android Studio**.
2. Aguarde o Gradle sincronizar.
3. No menu superior, clique em **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

## Permissões no celular
1. Abra o **BolhaIA** instalado.
2. Toque em **Permitir sobreposição** (Sobrepor a outros apps).
3. Toque em **Ativar Acessibilidade** e habilite **BolhaIA**.
4. Ajuste a translucidez e toque em **Ativar Bolha**.
