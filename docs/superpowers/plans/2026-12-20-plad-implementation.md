# Plad Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** App Android pessoal que grava reuniões e chamadas em segundo plano, transcreve na nuvem e entrega um relatório de conhecimento (análise, ata, resumo, mapa), com glossário que aprende, envio ao WhatsApp e ao Google Drive.

**Architecture:** `shared/` (Kotlin Multiplatform: android + jvm) guarda modelos, interfaces, clientes HTTP (Ktor), prompts, montagem de relatório e regras puras. `androidApp/` guarda o que depende do aparelho: gravação, Room, WorkManager, widget, telas Compose. Cada área registra os próprios ajustes em `shared/.../settings/<Area>Settings.kt`.

**Tech Stack:** Kotlin 2.1.21, AGP 8.9.1, Compose Material 3, Ktor 3.1.3, kotlinx.serialization, Room 2.7.1 + KSP, WorkManager, DataStore, Glance, AssemblyAI (transcrição), Claude Messages API (IA).

**Spec:** `docs/superpowers/specs/2026-12-20-plad-design.md`

## Global Constraints

- minSdk 29, compileSdk/targetSdk 35, pacote `com.plad.app` (app) e `com.plad.shared` (shared); textos de interface em português do Brasil, tom simples e gentil.
- Nenhum número, prazo, limite, prompt ou comportamento combinado fica fixo no código: vira `Setting` (`shared/.../settings`), com o valor do spec como padrão.
- Chaves de API só em armazenamento criptografado; nunca no repositório, nunca em log.
- Áudio e transcrição pura nunca vão ao Drive; o áudio é apagado conforme o ajuste (padrão 48 h) e nunca antes de o relatório ficar pronto.
- A versão do WhatsApp "para participantes" nunca contém riscos, objeções, chance de fechar nem recomendações.
- O agente de glossário nunca inventa expansão e só corrige a transcrição com termos `CONFIRMED`.
- `shared/` não importa nada de Android; testa com `./gradlew :shared:jvmTest`.
- O proxy do ambiente devolve 429 se o Gradle abrir muitas conexões: usar `--max-workers=2` e repetir o comando.

## Review Focus

- Áudio de 1h30 a 4h (22 a 60 MB): o upload e o `ByteArray` não podem estourar a memória do app.
- Transcrição vazia ou só silêncio: o relatório não deve inventar conteúdo; deve dizer que não houve fala.
- Resposta do Claude fora do JSON esperado (texto antes, cerca de código, campo faltando): tentar de novo uma vez e, se falhar, marcar o erro sem perder a transcrição.
- Sem internet no meio do processamento: a fila retoma sozinha e o áudio não é apagado.
- Gravação interrompida por ligação ou pelo sistema: o arquivo final une os blocos e a lacuna fica marcada.

---

## Task 0: Esqueleto (feito pelo coordenador)

Gradle multi-módulo, catálogo de versões, contratos em `shared/.../model` e `settings`, CI. **Já criado antes da Onda 1.**

## Task 1: Gravação e chamadas (`androidApp/.../recording`, `calls`, `widget`)

**Files:** `recording/RecordingService.kt`, `SegmentedRecorder.kt`, `SegmentMerger.kt`, `StartRecordingActivity.kt`; `calls/CallCaptureAccessibilityService.kt`, `CallDetector.kt`; `widget/RecordWidget.kt`; `res/xml/*`, `AndroidManifest.xml`; `shared/.../settings/RecordingSettings.kt`, `CallSettings.kt`.

**Interfaces:**
- Consumes: `RecordingRepository`, `SettingsStore`, `Recording`, `Highlight`.
- Produces: `object RecorderController { fun start(ctx: Context, source: String = "mic"); fun stop(ctx: Context); fun mark(ctx: Context); fun pause(ctx: Context) }` e um `Flow<RecorderState>` em `RecorderController.state`; ao parar, grava `Recording(status = RECORDED, audioPath = <m4a final>)` e dispara `ProcessingQueue.enqueue(recordingId)` (Task 2).

- [ ] Teste: `SegmentMergerTest` junta 3 blocos curtos e a duração do arquivo final é a soma dos blocos (± 50 ms).
- [ ] Implementar gravação em blocos AAC `.m4a` 16 kHz mono (`setNextOutputFile`), serviço em primeiro plano tipo microfone, wake lock, `START_STICKY`, retomada após interrupção, notificação discreta com Marcar, Pausar e Parar e tempo gravado.
- [ ] Widget (Glance) e atalho do ícone abrem `StartRecordingActivity` transparente, que inicia o serviço e fecha.
- [ ] Modo chamadas: serviço de acessibilidade, detecção Meet e WhatsApp, notificação "Gravar esta chamada?", parada automática, aviso de silêncio (`isClientSilenced`).
- [ ] Registrar em `RecordingSettings` e `CallSettings`: qualidade, bloco (min), limite (h), aviso (%), espaço mínimo, retomar, notificação discreta, vibrar, atalhos, detectar chamadas, apps vigiados, perguntar ou começar, parar ao fim.
- [ ] Verificar: `./gradlew :androidApp:testDebugUnitTest` verde e `assembleDebug` verde.

## Task 2: Transcrição, dados e fila (`shared/.../net`, `androidApp/.../data`, `work`)

**Files:** `shared/.../net/AssemblyAiTranscriber.kt`; `androidApp/.../data/*` (Room: `PladDatabase`, DAOs, `RoomRecordingRepository`, `RoomGlossaryRepository` com FTS4); `work/ProcessingQueue.kt`, `TranscribeWorker.kt`, `AudioCleanupWorker.kt`; importação por compartilhar e seletor; `PrivacySettings.kt`.

**Interfaces:**
- Produces: `class AssemblyAiTranscriber(http: HttpClient, apiKey: () -> String) : Transcriber`; `object ProcessingQueue { fun enqueue(ctx: Context, recordingId: Long) }` que encadeia `TranscribeWorker → KnowledgeWorker → AnalyzeWorker → DriveSyncWorker` (as três últimas vêm das Tasks 3 e 4); Room implementa `RecordingRepository` e `GlossaryRepository` de `shared/.../model/Ports.kt`.

- [ ] Teste (`commonTest`, `MockEngine`): resposta de exemplo do AssemblyAI vira `Segment`s por falante com `startMs/endMs`; erro HTTP 4xx vira exceção com mensagem útil.
- [ ] Teste (Robolectric, Room em memória): `search("proposta")` encontra o segmento; `GlossaryRepository.find("cê pê éle")` encontra a entrada cujo `variants` contém essa grafia.
- [ ] Implementar cliente (envio, `language_code=pt`, `speaker_labels`, `word_boost` do vocabulário, consulta até concluir) e a fila (rede obrigatória, novas tentativas, estados em `Recording.status`).
- [ ] `AudioCleanupWorker`: apaga o áudio depois do prazo do ajuste, **só** se `status == READY` e `!keepAudio`; apaga a cópia remota (`deleteRemote`) logo após a transcrição.
- [ ] Importar áudio (`ACTION_SEND` `audio/*` e SAF) copiando para o armazenamento do app.
- [ ] Verificar: `:shared:jvmTest` e `:androidApp:testDebugUnitTest` verdes.

## Task 3: Relatório, IA e glossário agêntico (`shared/.../ai`, `knowledge`)

**Files:** `ai/ClaudeLlm.kt`, `ai/ReportPrompts.kt`, `ai/ReportBuilder.kt`, `ai/ChatService.kt`; `knowledge/KnowledgeAgent.kt`, `GlossaryTools.kt`, `TermPromoter.kt`; `work/KnowledgeWorker.kt`, `AnalyzeWorker.kt` (em `androidApp`); `AnalysisSettings.kt`, `KnowledgeSettings.kt`.

**Interfaces:**
- Consumes: `Llm`, `GlossaryRepository`, `RecordingRepository`, `SettingsStore`, `Segment`.
- Produces: `class ClaudeLlm(http, apiKey: () -> String, model: () -> String) : Llm` (usa prompt caching no `cachedContext`); `class ReportBuilder(llm: Llm, settings: SettingsStore) { suspend fun build(rec: Recording, segments: List<Segment>, glossary: List<GlossaryEntry>): Report }`; `class KnowledgeAgent(llm, glossary: GlossaryRepository, settings: SettingsStore) { suspend fun learn(rec: Recording, segments: List<Segment>): List<Segment> }` (devolve os segmentos com siglas confirmadas corrigidas); `class ChatService { suspend fun ask(question: String, recordingId: Long?): String }`.

- [ ] Teste (`FakeLlm`): JSON válido vira `Report`; JSON com cerca de código e texto em volta também; JSON inválido tenta de novo uma vez e depois lança `ReportParseException`.
- [ ] Teste: transcrição vazia gera relatório "sem fala" sem chamar o Claude.
- [ ] Teste: `TermPromoter` confirma um termo sugerido depois de N aparições com a mesma definição (N vem do ajuste, padrão 3); termo `IGNORED` nunca volta a `SUGGESTED`.
- [ ] Teste: o agente só aplica correção para termo `CONFIRMED` e nunca grava `expansion` quando o modelo não a dá; o laço respeita o máximo de passos do ajuste (padrão 6).
- [ ] Implementar prompts por foco (vendas, equipe, genérico) com saída JSON, editáveis por ajuste; ata, resumo com tarefas, título, etiquetas e mapa em markdown; chat com busca FTS nos trechos.
- [ ] Verificar: `./gradlew :shared:jvmTest` verde.

## Task 4: Saídas (`shared/.../export`, `androidApp/.../sync`)

**Files:** `export/MarkdownExporter.kt`, `ReportHtml.kt`, `WhatsAppMessageBuilder.kt`, `DocxWriter.kt`; `androidApp/.../export/PdfExporter.kt`, `sync/DriveClient.kt`, `DriveSyncWorker.kt`, `backup/BackupZip.kt`; `docs/google-drive-setup.md`; `WhatsappSettings.kt`.

**Interfaces:**
- Consumes: `Report`, `Recording`, `SettingsStore`.
- Produces: `object WhatsAppMessageBuilder { fun build(rec: Recording, report: Report, internal: Boolean, header: String, footer: String, emojis: Boolean): String }`; `fun reportToHtml(rec: Recording, report: Report, includeTranscript: Boolean, segments: List<Segment>): String`; `class DocxWriter { fun write(rec: Recording, report: Report): ByteArray }`.

- [ ] Teste: versão para participantes contém `Deliberações` e `Encaminhamentos` e **não** contém nenhum texto de `riscos`, `recomendacoes` nem `chanceFechar` (usar relatório com marcadores únicos).
- [ ] Teste: mensagem no formato `*negrito*`, listas com `•`, data e duração; versão interna inclui insights e riscos.
- [ ] Teste: `DocxWriter` produz zip com `word/document.xml` válido e o título do relatório.
- [ ] Implementar Markdown, HTML, DOCX, PDF (WebView), Drive (OAuth `drive.file`, pasta por mês, Google Docs por conversão de HTML, atualiza o mesmo Doc ao regerar; textos apenas), backup em zip com ajustes e glossário em CSV.
- [ ] Verificar: `:shared:jvmTest` verde.

## Task 5: Interface e Ajustes (`androidApp/.../ui`, `settings`)

**Files:** `ui/theme/*`, `ui/home/HomeScreen.kt`, `ui/recording/RecordingScreen.kt`, `ui/report/ReportScreen.kt` (abas Análise, Ata, Mapa, Conversar, Texto), `ui/learned/LearnedBox.kt`, `ui/settings/SettingsScreen.kt`, `DataStoreSettingsStore.kt`, `MainActivity.kt`, `PladApp.kt`; `docs/ux-review.md`.

**Interfaces:**
- Consumes: todos os contratos de `shared/.../model` e `settings`.
- Produces: `class DataStoreSettingsStore(ctx: Context) : SettingsStore` (chaves de API em `EncryptedSharedPreferences`); `SettingsScreen` gerada a partir de `AllSettings.all`, agrupada por `Setting.group`, com busca, "Avançado" dobrado e "Restaurar padrão".

- [ ] Antes de desenhar cada tela, responder as nove perguntas da skill `ux-laws` e anotar em `docs/ux-review.md`.
- [ ] Teste (Robolectric): `DataStoreSettingsStore` devolve o padrão, grava, reseta; `SettingsScreen` mostra todos os grupos de `AllSettings.all`.
- [ ] Implementar quatro telas: Início (lista com insight principal e estado, busca, caixa "Aprendido", botão gravar de 72 dp), Gravando, Relatório (botão "Enviar no WhatsApp" fixo, prévia editável) e Ajustes. Uma cor de destaque, tema claro e escuro, alvos de 48 dp.
- [ ] Verificar: `assembleDebug` verde; revisão `design-laws` e `design:accessibility-review` registradas em `docs/ux-review.md`.

## Task 6: Integração e entrega (coordenador)

- [ ] Ligar as peças em `PladApp` (injeção manual, sem framework), conferir que cada `*Settings.all` está preenchido e sem chaves repetidas (`SettingsTest.keysAreUnique`).
- [ ] `./gradlew testDebugUnitTest :shared:jvmTest assembleDebug` verde; workflow `.github/workflows/android.yml` roda o mesmo e publica o APK.
- [ ] Revisão final com `ponytail-review` e `design-laws`; corrigir; push no branch `claude/upbeat-babbage-ms5utf` e PR em rascunho.
