# Plad — gravador e transcritor pessoal para Android (estilo Plaud)

## Contexto
O Bruno quer um app de celular que substitua o gravador físico Plaud: grava reuniões, ligações (viva-voz ou arquivo importado) e áudios em segundo plano, de forma discreta; transcreve separando quem falou; e gera ata com deliberações, resumo com tarefas e mapa mental. É **uso pessoal**, **só Android**, com transcrição e IA **na nuvem**. O repositório `brunofreitasbm-web/plad` está vazio (só `README.md`), então o projeto começa do zero.

Limites da plataforma (combinados com o usuário):
- O Android 10+ não deixa app de terceiros capturar o áudio de uma ligação. Ligações entram por **viva-voz** (microfone) ou por **importação** do arquivo do gravador do discador.
- O Android sempre mostra uma notificação enquanto grava. Ela vai ser mínima e silenciosa, mas não dá para escondê-la.

## Abordagens consideradas
1. **Kotlin nativo + Jetpack Compose (escolhida pelo usuário).** É o caminho mais confiável para gravar em segundo plano (serviço em primeiro plano do tipo microfone, com a tela apagada). O APK é gerado pelo GitHub Actions. A desvantagem é que levar para o iPhone exige outro app.
2. **React Native/Expo.** Facilitaria o iPhone depois, mas gravar longo em segundo plano no Android é menos robusto. Foi descartada.
3. **PWA.** Para de gravar quando a tela apaga, o que contradiz o objetivo. Foi descartada.

## Princípio central (pedido do usuário)
O usuário não quer receber a transcrição pura. O produto principal é **conhecimento gerado a partir da conversa**. Cada gravação gera um **Relatório** com esta ordem:
1. **Análise e conhecimento** (seção de destaque, sempre a primeira):
   - **Insights e oportunidades**: o que se descobriu, oportunidades de negócio e ideias que surgiram.
   - **Riscos e objeções**: preocupações, objeções, conflitos e o que pode dar errado.
   - **Compromissos e pendências**: quem prometeu o quê e até quando, perguntas sem resposta, o que ficou em aberto.
   - **Recomendações da IA**: próximos passos e argumentos para a próxima conversa.
   - Cada ponto cita o trecho da conversa (minuto e falante). Tocar no ponto abre o áudio naquele momento.
2. **Foco por tipo de conversa**, escolhido automaticamente e podendo ser trocado:
   - *Vendas/negociação*: nível de interesse, sinais de compra, objeções e como responder, menções a preço e condições, chance de fechar (baixa, média ou alta, com justificativa), quem decide.
   - *Gestão de equipe (1:1, alinhamento)*: bloqueios, clima e engajamento, combinados, pontos de desenvolvimento, alertas.
   - *Outros* (aula, consulta, entrevista): segue o modelo genérico.
3. Ata (deliberações e encaminhamentos), resumo com tarefas e mapa mental.
4. Transcrição completa, separada por falante, no fim, só como fonte.

O relatório é gerado por gravação; não existe dossiê acumulado por cliente nesta versão. O chat "Pergunte à gravação" e a busca continuam funcionando em todas as gravações. Na lista, cada gravação mostra o principal insight e a quantidade de riscos e pendências, não o começo da transcrição.

Implementação: uma chamada ao Claude que devolve **JSON estruturado** (seções e itens com `{texto, minuto, falante}`), validado com kotlinx.serialization e salvo em `Output(tipo=ANALISE)`. As mesmas seções valem para a tela, o PDF, o DOCX e o Markdown. Os prompts por foco ficam em `shared/.../ai/Templates.kt` e podem ser editados na tela Modelos.

## Envio automático para o Google Drive (pedido do usuário)
O usuário pediu uma automação via n8n. Ele **ainda não tem n8n** e disse "assuma e faça tudo". Eu não consigo criar uma conta de n8n para ele, e manter um servidor seria mais uma peça para cuidar. Por isso a decisão é:
- **Caminho principal: o app envia direto para o Google Drive**, sem servidor nenhum. O usuário entra com a conta Google uma vez, em Configurações → "Conectar Google Drive". O app usa a permissão `drive.file`, que só dá acesso aos arquivos que ele mesmo cria.
  - O que vai: **somente textos**, a Análise e conhecimento, a ata, o resumo com tarefas, o mapa mental em tópicos e os metadados (data, duração, tipo, participantes). O **áudio e a transcrição pura não são enviados**.
  - Formato: **Google Docs**. O app monta um HTML com o relatório e envia pedindo a conversão para `application/vnd.google-apps.document`, e o Drive transforma em Doc editável.
  - Pastas: **por mês**, `Plad/2026-12/2026-12-20 14h30 – <título>`. O app cria a pasta `Plad` na raiz do Drive; o usuário pode movê-la depois e os envios continuam chegando nela.
  - Quando: o envio é automático assim que o relatório fica pronto (`DriveSyncWorker` no WorkManager, com novas tentativas se estiver sem internet). Se o relatório for gerado de novo, o mesmo Doc é atualizado; não cria uma cópia. A lista mostra um ícone "no Drive" e um link para abrir o Doc.
  - Configuração única: um OAuth Client do tipo Android no Google Cloud Console, com o pacote `com.plad.app` e o SHA-1 da keystore do projeto. O guia vai em `docs/google-drive-setup.md`, passo a passo com imagens em texto. Também posso fazer pelo usuário se ele me der acesso ao Google Cloud.
- **n8n descartado**: o usuário disse que, havendo um jeito mais fácil, era para desconsiderar o n8n. O envio direto do app é esse jeito mais fácil.
- Novos arquivos: `shared/.../export/ReportHtml.kt` (o mesmo HTML serve para o PDF e para o Drive), `androidApp/.../sync/DriveClient.kt`, `DriveSyncWorker.kt`.

## Interface minimalista e amigável, guiada pelas Leis da UX (pedido do usuário)
**Skills.** O usuário pediu "uxlaws" (lawsofux.com, de Jon Yablonski, com 30 leis). Achei skills prontas no GitHub e **nenhuma está instalada aqui**. Depois da aprovação, o primeiro passo é cloná-las (os diretórios vão em `~/.claude/skills/`, fora do repositório do app):
- `ivstefano/ux-laws` (MIT): cerca de 65 leis, as 10 heurísticas de Nielsen e as 10 leis da simplicidade de Maeda. Tem modo de **projeto** (nove perguntas antes de desenhar cada tela) e modo de **auditoria**. É a principal.
- `robse7en/design-laws-skill`: as 30 leis do lawsofux.com, WCAG 2.2 e uma regra contra "dark patterns". Tem modo de **revisão** e um portão **antes de entregar**, com perguntas de sim ou não. Uso para fechar cada etapa.
- Skills já instaladas que também vou usar: `design:accessibility-review` (acessibilidade), `design:ux-copy` (os textos em português) e `design:design-critique`.
- Antes de clonar, leio o `SKILL.md` de cada repositório para ver o que ele faz, e instalo só esses dois.

**Como cada lei vira regra do app:**
| Lei | Decisão na interface |
|---|---|
| **Hick, Choice Overload, Occam** | Uma ação principal por tela. Início com só três coisas: o botão de gravar, a lista de gravações e a busca. Configurações avançadas ficam escondidas. |
| **Fitts** | Botão de gravar grande (72 dp), no polegar, embaixo e no centro. Alvos de toque de pelo menos 48 dp. |
| **Jakob** | Padrões do Material 3 e do Android: barra inferior, lista, deslizar para apagar, compartilhar pelo ícone de sempre. |
| **Miller, Chunking, Cognitive Load** | A Análise mostra no máximo 5 itens por bloco, com "ver mais". Cartões com um assunto cada. |
| **Proximity, Common Region** | Cada seção do relatório é um cartão. O botão "Enviar no WhatsApp" fica junto do relatório. |
| **Von Restorff** | Uma única cor de destaque, só no botão de gravar e na ação principal. O resto é neutro. |
| **Doherty (<400 ms)** | Tocar em gravar responde na hora (vibração e cronômetro). Estado do processamento sempre visível: "Transcrevendo…", "Gerando análise…". |
| **Zeigarnik, Goal-Gradient** | A gravação em processamento mostra uma barra de etapas (gravado → transcrito → análise → pronto). |
| **Peak-End** | O momento "Relatório pronto" é cuidado: notificação com o insight principal e uma animação sutil. |
| **Postel, Tesler** | O app aceita qualquer áudio importado. O app faz o trabalho pesado sozinho (escolhe o tipo de conversa, o título, as etiquetas), sem perguntar. |
| **Paradox of the Active User** | Sem tutorial longo. Cada tela se explica com um texto curto no próprio lugar. Os passos de acessibilidade e de bateria aparecem só quando necessários. |

**Visual.** Material 3 em Compose com **muito espaço em branco**, uma cor de destaque (um verde-azulado calmo), uma única família de fonte, cantos arredondados de 16 dp, **tema claro e escuro** automático, e **cores contrastantes** (WCAG AA). Sem ilustrações pesadas. Textos curtos, em português do Brasil, em tom simples e gentil ("Tudo pronto. Sua análise está aqui.").

**Telas (quatro no total, tudo mais é secundário):**
1. **Início**: a lista de gravações com o insight principal de cada uma, a busca no topo e o botão de gravar grande embaixo.
2. **Gravando**: tela quase vazia, com o cronômetro grande, o botão "Marcar" e o botão "Parar". A tela pode apagar.
3. **Relatório**: abas **Análise · Ata · Mapa · Conversar · Texto**, com o botão "Enviar no WhatsApp" fixo embaixo.
4. **Ajustes**: três grupos (Conexões: Claude, AssemblyAI, Drive · Gravação · Privacidade e áudio). Os modelos de resumo, o vocabulário e o modo chamadas ficam dentro de "Gravação".

**Como vou conferir**: antes de programar cada tela, passo as nove perguntas da skill `ux-laws`. No fim de cada etapa, rodo a revisão e o portão da `design-laws`, e a `design:accessibility-review`. Os resultados ficam em `docs/ux-review.md`, com a lista do que foi corrigido. Também testo no emulador do CI com fonte grande e tema escuro, e tiro capturas de tela para você ver.

## Memória que aprende: RAG agêntico de siglas e jargões (pedido do usuário)
Objetivo: o app vai **aprendendo o vocabulário do usuário** (siglas, jargões, nomes de clientes, produtos, projetos, apelidos de pessoas) e usa isso para transcrever e analisar melhor a cada gravação. "Agêntico" significa que o Claude decide sozinho quando consultar, o que aprender e quando pedir confirmação, usando ferramentas, em vez de um pipeline fixo.

**Base de conhecimento (no celular, em `shared/`)**: tabela `GlossaryEntry` com `termo`, `variantes` (como o texto sai errado, por exemplo "cê pê éle"), `expansão` (CPL = custo por lead), `definição curta`, `contexto/área` (vendas, jurídico, tecnologia...), `cliente ou projeto`, `exemplos` (trecho e gravação de origem), `vezes visto`, `primeira e última vez`, `confiança` (0 a 1) e `status` (**sugerido / confirmado / ignorado**). Busca por **FTS4 com variantes** e por similaridade de texto (trigramas), então "CPL" e "cê-pê-éle" caem na mesma entrada. **Decisão minha**: começar sem vetores (embeddings). Para o vocabulário de uma pessoa, a busca por texto é suficiente, mais barata e funciona offline; a interface `GlossaryIndex` deixa trocar por embeddings depois, se o glossário passar de alguns milhares de termos.

**O ciclo agêntico, em cada gravação:**
1. **Antes de transcrever**: o app seleciona os termos confirmados mais prováveis (do cliente ou da área da gravação, mais os mais frequentes) e os envia ao AssemblyAI como reforço (`word_boost`), para a sigla já sair certa.
2. **Depois de transcrever, o agente de conhecimento** (Claude com ferramentas, num laço limitado a, por padrão, 6 passos):
   - `buscar_glossario(termo)`: vê se já conhece.
   - `listar_candidatos(transcrição)`: o próprio Claude aponta siglas, jargões e nomes que aparecem.
   - `propor_termo(termo, expansão, definição, contexto, trecho)`: grava como **sugerido**, ou **soma uma ocorrência** se já existe.
   - `corrigir_transcricao(trecho, termo)`: troca variantes erradas pelo termo certo no texto final, só se o termo já estiver **confirmado**.
   - `perguntar_ao_usuario(termo, dúvida)`: quando não tem certeza do que a sigla significa, deixa uma pergunta curta na caixa "Aprendido".
   - Regra de ouro no prompt: **nunca inventar uma expansão**. Se a conversa não explica a sigla, ela fica como "sem definição" até o usuário ou outra gravação esclarecer.
3. **Na análise e no chat**: o glossário do cliente/área e os termos que apareceram são **injetados no contexto** (junto da transcrição, no cache de prompt), então a ata diz "CPL (custo por lead)" de forma consistente, e o chat responde com os termos do usuário.
4. **Promoção**: um termo sugerido vira confirmado quando o usuário toca em "Confirmar", **ou** automaticamente depois de N aparições com a mesma definição (padrão **3**, configurável, e pode ser desligado). O que o usuário marca como "ignorar" não volta a ser proposto.

**Interface (continua minimalista)**: uma única caixa **"Aprendido"** no Início, que só aparece quando há algo novo ("4 termos novos"). Cada cartão tem o termo, o significado sugerido e três toques: **Confirmar · Editar · Ignorar**. Não há tela de cadastro obrigatória. A lista completa fica em Ajustes → Análise com IA → Vocabulário, com busca, filtro por cliente e edição manual. Esta tela **substitui** a antiga lista simples de vocabulário.

**Ajustes (nada fixo no código)**: aprendizado automático ligado/desligado; confirmar sozinho depois de N aparições (1 a 10); máximo de passos do agente; confiança mínima para sugerir (nível); aplicar correção automática na transcrição só para termos confirmados; quantos termos enviar ao AssemblyAI (10 a 1000); associar termos ao cliente ou projeto; perguntar ao usuário só quando houver dúvida; apagar o glossário; **exportar e importar o glossário** em CSV, e ele entra no backup em zip e na pasta do Drive.

**Custo e privacidade**: o agente roda numa chamada extra e curta ao Claude, com o texto que já está no cache do prompt (a transcrição). Só o **texto** é usado; o áudio continua sendo apagado como combinado. O glossário fica no celular e vai para o Drive só se o usuário ligar essa opção.

**Arquivos novos**: `shared/.../knowledge/GlossaryEntry.kt`, `GlossaryDao.kt`, `GlossaryIndex.kt`, `KnowledgeAgent.kt` (laço de ferramentas do Claude), `GlossaryTools.kt`, `TermPromoter.kt`, e `androidApp/.../ui/learned/LearnedBox.kt`. Roda como `KnowledgeWorker` na fila, entre a transcrição e a análise.

**Testes**: unitários para a busca com variantes ("CPL" ↔ "cê-pê-éle"), a regra de promoção por N aparições, a regra de **não corrigir nem inventar** termos não confirmados e o limite de passos do laço. Um teste com duas transcrições de exemplo mostra que a sigla aprendida na primeira aparece corrigida e definida na segunda.

## Menu Ajustes: nada travado no código (pedido do usuário)
**Regra de construção**: todo número, prazo, limite, texto de prompt e comportamento que combinamos aqui vira um ajuste que o usuário muda no app. O código só guarda o **valor padrão**.
- **Como é guardado**: um `SettingsRepository` em `shared/` (Preferences DataStore no Android) com um objeto `Setting<T>` para cada ajuste: chave, padrão, mínimo e máximo, e texto de ajuda. As telas de ajuste são geradas a partir dessa lista, então criar um ajuste novo não exige desenhar tela. Os dados sensíveis (chaves de API) continuam em `EncryptedSharedPreferences`.
- **Tipos de controle**: chave liga/desliga, **controle deslizante** (graus e níveis), seletor de opções e campo de texto. Cada ajuste tem "Restaurar padrão", e a tela inteira tem "Restaurar tudo".
- **Para o menu não ficar pesado** (Hick, Occam): três grupos principais, e as opções avançadas ficam dobradas dentro de "Avançado". Com a busca no topo ("tela apagada", "WhatsApp", "prazo do áudio"), o usuário acha qualquer ajuste sem navegar.
- **Um ajuste por mudança, sem botão salvar**: aplica na hora. Os que só valem para a próxima gravação mostram essa nota.

**Lista dos ajustes (tudo o que combinamos):**
| Grupo | Ajuste | Controle | Padrão |
|---|---|---|---|
| **Conexões** | Chave do Claude, modelo do Claude, chave do AssemblyAI | texto / seletor | vazio |
| | Conectar Google Drive: ligado/desligado, nome da pasta raiz, organização (por mês / por tipo / uma pasta só), formato (Docs / PDF / os dois / Markdown) | chave + seletores | ligado, "Plad", por mês, Docs |
| **Gravação** | Qualidade do áudio (econômica 24 kbps / padrão 32 / alta 64) | nível | padrão |
| | Duração dos blocos (min), limite máximo da gravação (h), aviso aos X% do limite | deslizantes | 10 min, 4 h, 80% |
| | Espaço livre mínimo para começar (MB) | deslizante | 300 |
| | Retomar sozinho após interrupção; avisar quando houver silêncio | chaves | ligado |
| | Notificação discreta (só ícone, sem texto) | chave | ligado |
| | Vibrar ao iniciar e parar | chave | ligado |
| | Atalhos: widget e atalho do ícone | chaves | ligado |
| **Modo chamadas** | Detectar chamadas; apps vigiados (Meet, WhatsApp, Zoom, Teams...); começar sozinho ou perguntar; parar quando a chamada acabar | chave + lista + seletor | ligado, Meet e WhatsApp, perguntar, ligado |
| **Análise com IA** | Quais blocos entram na análise (insights, riscos, pendências, recomendações) | chaves | todos |
| | Quantos itens por bloco (3 a 10); nível de detalhe (enxuto / padrão / detalhado) | deslizante / nível | 5, padrão |
| | Tom e foco: automático, vendas, gestão de equipe, genérico; idioma da saída | seletor | automático, pt-BR |
| | Gerar ata, mapa mental, título e etiquetas automáticos | chaves | ligado |
| | **Modelos de resumo e instruções (prompts)**, editáveis e duplicáveis, criar novos | editor de texto | os do app |
| | Vocabulário (nomes e termos) | lista | vazia |
| | Identificar quem falou; número máximo de falantes (auto ou 2–10) | chave + deslizante | ligado, auto |
| **WhatsApp** | Versão padrão (participantes / interna); incluir riscos na versão interna; incluir PDF; app (WhatsApp / Business); texto do cabeçalho e do rodapé, emojis ligados ou não | chaves + seletores + texto | participantes, sem riscos, sem PDF, WhatsApp |
| **Privacidade e áudio** | Apagar o áudio: logo após / 24 h / 48 h / 7 dias / nunca | seletor | 48 h |
| | Apagar também a cópia no AssemblyAI; manter áudio das gravações marcadas; bloquear o app com biometria | chaves | ligado, ligado, desligado |
| | Guardar a transcrição completa no celular; **o que vai para o Drive** (análise, ata, resumo, mapa, transcrição) | chaves | tudo, menos a transcrição |
| **Aparência** | Tema (claro / escuro / automático), tamanho do texto, cor de destaque | seletor + deslizante | automático |
| **Dados** | Exportar e importar o backup (inclui os ajustes), exportar só os ajustes, restaurar tudo | botões | |

Os ajustes entram no **backup em zip**, então a troca de celular leva a configuração junto. A tela de Ajustes é montada na etapa 1, e cada etapa seguinte registra seus ajustes na lista em vez de usar valores fixos. A revisão final (`design-laws`) confere que **não sobrou nenhum número fixo** no código que pertença à lista acima.

## Apagar o áudio automaticamente (pedido do usuário)
O áudio só serve para gerar o texto. O que fica guardado de forma permanente é o **conhecimento**: análise, ata, resumo, mapa e a transcrição em texto, que ocupa poucos KB e continua necessária para a busca e o chat.
- **Regra**: o áudio é apagado **48 horas depois que o relatório fica pronto**. O prazo pode ser mudado nas Configurações para "logo após o relatório", 24h, 48h, 7 dias ou "nunca".
- **Segurança**: o app **nunca apaga** o áudio de uma gravação cujo relatório não terminou ou deu erro, para não perder a reunião. Cada gravação tem a opção "Manter este áudio", para quando o usuário quiser guardar uma específica.
- **Também no servidor**: assim que a transcrição chega, o app pede ao AssemblyAI para apagar a cópia do áudio e da transcrição (`DELETE /v2/transcript/{id}`). A conversa não fica guardada fora do celular; a cópia do texto fica só no app e no Google Drive.
- **Como funciona**: o `AudioCleanupWorker` roda a cada hora pelo WorkManager e apaga o `.m4a` final e os blocos que sobraram. No banco, `Recording.audioDeletedAt` registra quando isso aconteceu. A lista mostra o espaço total usado e um botão "Liberar espaço agora".
- **Depois que o áudio some**: tocar em um ponto da análise abre o **trecho da transcrição** daquele minuto, em vez de tocar o som. As marcações feitas durante a gravação continuam, como marcas de tempo no texto. O backup em zip passa a levar só os textos e os áudios que ainda existem.

## Compartilhar no WhatsApp (pedido do usuário)
- **Onde aparece**: um botão verde fixo **"Enviar no WhatsApp"** no rodapé do relatório. O mesmo atalho fica no menu ⋮ de cada gravação na lista e na notificação de "Relatório pronto", que ganha a ação "Enviar no WhatsApp".
- **Mensagem pronta com as deliberações**, já no formato do WhatsApp (`*negrito*`, listas com •, poucos emojis):
  ```
  *Reunião – <título>*
  📅 20/12/2026 · 14h30 · 1h28

  *Deliberações*
  • <decisão 1>
  • <decisão 2>

  *Encaminhamentos*
  • <tarefa> — *<responsável>* até <prazo>

  *Pendências*
  • <ponto em aberto>

  _Resumo gerado pelo Plad_
  ```
- **Duas versões**, escolhidas por uma chave na prévia:
  - **Para os participantes (padrão)**: só deliberações, encaminhamentos, pendências e próximos passos. Os **riscos, as objeções, a chance de fechar e as recomendações da IA nunca entram** nessa versão, para a análise interna não vazar para um cliente ou para a equipe.
  - **Para mim / interno**: inclui também os principais insights, riscos e recomendações.
- **Prévia editável** antes de enviar: o usuário confere e ajusta o texto e escolhe, se quiser, **anexar o PDF** do relatório.
- **Envio**: o app abre o WhatsApp (`com.whatsapp` ou `com.whatsapp.w4b`, à escolha nas Configurações) com o texto pronto, por um `Intent.ACTION_SEND`. O usuário só escolhe o contato ou o grupo. Se nenhum dos dois estiver instalado, abre a lista de compartilhamento normal do Android.
- **Como a mensagem é montada**: a partir do JSON estruturado da Ata e da Análise, sem nova chamada à IA. Por isso é instantâneo e não tem custo extra. Fica em `shared/.../export/WhatsAppMessageBuilder.kt` e tem teste unitário que verifica a formatação e garante que a versão para participantes não leva nenhum item interno.

## Gravação longa e sem interrupção (pedido do usuário: cerca de 1h30)
A meta é gravar **pelo menos 1h30 sem parar, com a tela apagada**, e com folga até 4h (o limite pode ser ajustado nas Configurações). Isso **substitui** a decisão anterior de usar OGG/Opus em um arquivo só:
- **Formato e tamanho**: AAC em `.m4a`, 16 kHz mono, 32 kbps. Dá cerca de 14 MB por hora, ou uns 22 MB para 1h30. Antes de começar, o app confere se há pelo menos 300 MB livres e avisa se não houver.
- **Gravação em blocos**: o `MediaRecorder.setNextOutputFile()` troca de arquivo a cada **10 minutos sem cortar o som**. Se o app travar ou o celular desligar, perde-se no máximo o bloco atual; o restante fica salvo. No fim, o `MediaMuxer` junta os blocos em um único `.m4a` sem recodificar (é rápido e não perde qualidade). O arquivo único vai para transcrição, o que mantém a separação de falantes coerente do começo ao fim.
- **Manter vivo**: serviço em primeiro plano do tipo microfone com `START_STICKY`, mais um wake lock parcial. Na primeira gravação, o app pede para sair da otimização de bateria (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) e mostra as instruções para Xiaomi e Samsung (página "dontkillmyapp" resumida no app). Se o sistema matar o serviço mesmo assim, ele volta e **continua a mesma gravação** em um novo bloco; o buraco fica marcado na linha do tempo.
- **Interrupções**: se entrar uma ligação ou outro app tomar o microfone, o `AudioRecordingCallback` detecta o silêncio, a gravação marca uma "pausa" e retoma sozinha quando o microfone volta. Também existe um botão de Pausar na notificação.
- **Notificação**: mostra o tempo gravado, como "Gravando · 1:12:05", e avisa discretamente aos 80% do limite configurado.
- **Processamento de 1h30**: o AssemblyAI aceita arquivos desse tamanho sem problema. A transcrição de 1h30 tem cerca de 25 a 35 mil tokens, o que cabe com folga numa chamada ao Claude, e o prompt caching reaproveita esse texto para a ata, o mapa e o chat. O tempo esperado é de alguns minutos depois de parar.
- Novos arquivos: `androidApp/.../recording/SegmentedRecorder.kt` e `SegmentMerger.kt` (MediaMuxer).

## Escopo da v1 (decidido)
- Gravar em segundo plano. Para iniciar: **widget na tela inicial** e **atalho do app** (segurar o ícone → "Gravar agora").
- Marcar momentos importantes pelo botão da notificação, além de "Parar".
- Importar áudio pelo "Compartilhar" do Android (WhatsApp, discador) e pelo seletor de arquivos.
- Transcrever em pt-BR **separando quem falou**, com **vocabulário próprio**. Os falantes podem ser renomeados.
- Saídas: **ata** (participantes, pauta, deliberações, encaminhamentos com responsável e prazo), **resumo + tarefas**, **mapa mental**, título automático e etiquetas.
- **Modelos de resumo**: reunião, ligação, aula, entrevista, consulta, 1:1. Podem ser editados e o usuário pode criar novos.
- **Pergunte à gravação**: um chat sobre uma gravação ou sobre todas.
- **Busca** em todas as transcrições.
- **Exportar** em PDF, DOCX ou Markdown, e compartilhar.
- **Videochamadas de negócio** (Google Meet e WhatsApp, feitas no computador e no celular):
  - *No computador*: o celular fica ao lado e grava pelo microfone. É o modo normal, sem nada especial.
  - *No celular*: entra o **modo acessibilidade**. A documentação do Android ("Sharing audio input") confirma que, durante uma chamada ativa (`MODE_IN_COMMUNICATION`), só um serviço de acessibilidade continua recebendo o áudio do microfone; os outros apps recebem silêncio. O app registra um `CallCaptureAccessibilityService` e, quando ele está ativo, a gravação roda dentro do processo do serviço, com viva-voz recomendado. Na primeira vez, o app abre um tutorial para ativar a acessibilidade nas Configurações do Android. O mesmo modo deve servir para ligação telefônica comum no viva-voz; isso vai ser testado.
  - **Detectar a chamada**: o serviço de acessibilidade observa quando o app em primeiro plano é Meet (`com.google.android.apps.tachyon`, `com.google.android.apps.meetings`) ou WhatsApp (`com.whatsapp`, `com.whatsapp.w4b`). Junto com isso, o `AudioManager` informa a mudança para `MODE_IN_COMMUNICATION`. O padrão é uma notificação discreta "Gravar esta chamada?" com um toque para começar. Nas Configurações existe a opção "começar sozinho", mas ela depende do aparelho permitir iniciar o microfone a partir do segundo plano; se não permitir, o app volta para a notificação. A gravação para sozinha quando a chamada termina. O tipo da gravação (Meet ou WhatsApp) já escolhe o modelo de resumo "Videochamada de negócio".
  - **Risco a testar no aparelho**: alguns fabricantes (Xiaomi, Samsung) aplicam regras próprias de áudio e de economia de bateria. O app mostra um aviso quando recebe silêncio (`AudioRecordingCallback.isClientSilenced`) e orienta a desligar a otimização de bateria para o Plad.
- Não entra na v1: login, servidor, iPhone, tradução, gravação em tempo real com transcrição ao vivo, importar a gravação salva pela própria plataforma (fica para depois).

## Preparado para iPhone (pedido do usuário: "se amanhã eu mudar para iPhone")
- O projeto vai ser montado com **Kotlin Multiplatform**: um módulo `shared/` com tudo que não depende do aparelho. Isso inclui o banco (Room KMP), os clientes do AssemblyAI e do Claude (Ktor no lugar do OkHttp), os modelos e prompts, a busca, o chat e os exportadores. O módulo `androidApp/` fica só com a gravação, a acessibilidade, o widget, as notificações e as telas.
- Para levar ao iPhone depois, basta um `iosApp/` em SwiftUI (ou Compose Multiplatform) com a camada de gravação (`AVAudioSession` em segundo plano) que usa o mesmo `shared/`. A ideia é reaproveitar cerca de 60 a 70% do código.
- **Limites do iPhone, para o usuário saber desde já**: ele grava reuniões presenciais e chamadas feitas no computador em segundo plano, sempre com o ponto laranja aparecendo. Não grava chamadas telefônicas nem de Meet ou WhatsApp feitas no próprio iPhone, porque o iOS interrompe outros apps durante uma chamada e não tem uma exceção como a acessibilidade do Android. Nesses casos, a saída seria importar a gravação da plataforma ou usar o computador. Para instalar no iPhone, é preciso uma conta Apple Developer paga ou reinstalar o app a cada 7 dias.
- Os dados podem ser exportados e importados como um arquivo zip com os áudios e o banco. Assim a troca de celular não perde nada.

## Arquitetura (decisões minhas, para o usuário revisar)
- **Pacote** `com.plad.app`, minSdk 29 (Android 10), targetSdk 35. Interface em Compose com Material 3, toda em português.
- **Gravação**: `RecordingService`, um serviço em primeiro plano com `foregroundServiceType="microphone"`. Usa `MediaRecorder` em **OGG/Opus, 16 kHz mono, cerca de 24–32 kbps** (aproximadamente 12 MB por hora). O contêiner OGG continua legível se o app travar no meio. Mantém um wake lock parcial enquanto grava. O canal de notificação tem importância baixa, sem som e com ícone neutro, e oferece as ações "Marcar" e "Parar". Cada marcação vira um `Highlight` com o tempo exato.
- **Início pelo widget ou atalho**: a partir do Android 12/14, o serviço de microfone precisa ser iniciado com o app visível. Por isso o widget (Glance) e o atalho abrem uma `StartRecordingActivity` transparente, que liga o serviço e fecha logo em seguida.
- **Dados**: Room com as tabelas `Recording`, `TranscriptSegment` (falante, início, fim, texto), `Speaker` (rótulo → nome), `Output` (tipo, modelo, conteúdo em markdown), `Highlight`, `Template`, `VocabularyTerm` e `ChatMessage`. Uma tabela **FTS4** sobre os segmentos faz a busca.
- **Chaves de API**: o usuário confirmou que vai usar a API do **Claude (Anthropic)**. O app precisa de duas chaves, a do Claude e a do AssemblyAI (só transcreve). As duas são coladas pelo próprio usuário na tela de Configurações e ficam em `EncryptedSharedPreferences`, protegidas pelo Keystore do Android, e são informadas na tela de Configurações. Nada vai para o repositório.
- **Fila de processamento**: no WorkManager, com rede obrigatória e novas tentativas: `UploadWorker` → `TranscribeWorker` (envia e consulta o resultado) → `SummarizeWorker`. Os estados aparecem na lista: gravado, enviando, transcrevendo, gerando ata, pronto, erro.
- **Transcrição**: **AssemblyAI** (envio do arquivo, `language_code=pt`, `speaker_labels=true`, vocabulário enviado como termos de reforço). O cliente fica atrás de uma interface `Transcriber`, para dar para trocar por Deepgram depois.
- **IA**: Claude Messages API via OkHttp e kotlinx.serialization. Antes de escrever o cliente, ler a skill `claude-api` para confirmar o modelo, os cabeçalhos e o uso de prompt caching (a transcrição vai em cache para várias saídas e para o chat). Cada modelo de resumo é um prompt em pt-BR que devolve markdown. A ata segue uma estrutura fixa.
- **Mapa mental**: o Claude devolve uma estrutura de tópicos em markdown, que é desenhada com **markmap** dentro de um WebView. Os arquivos JS ficam embutidos em `assets/`, então funciona offline. Dá para exportar como PNG.
- **Pergunte à gravação**: para uma gravação, a transcrição inteira vai como contexto. Para todas, a busca FTS escolhe os trechos mais relevantes, que vão ao Claude com referência a gravação, data e hora.
- **Importação**: `intent-filter` de `ACTION_SEND` para `audio/*` e seletor de arquivos (SAF). O arquivo é copiado para o armazenamento do app. O AssemblyAI aceita m4a, mp3, opus, ogg e wav direto.
- **Exportação**: Markdown direto. PDF gerado com o WebView imprimindo o HTML do markdown. DOCX com um gerador mínimo próprio (um zip com o XML do documento), sem Apache POI, para o app ficar leve. Compartilhamento por `FileProvider`.
- **Build**: Gradle com version catalog. O workflow `.github/workflows/android.yml` roda os testes e gera o APK, que fica disponível para baixar nos artefatos. A assinatura usa uma keystore dedicada ao projeto, guardada no repositório, para que as atualizações instalem por cima da versão anterior. Escolhi assim por ser um app de uso pessoal instalado direto no celular. Vou avisar o usuário.

## Estrutura de arquivos (principais)
- `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`
- `app/src/main/AndroidManifest.xml` (permissões RECORD_AUDIO, FOREGROUND_SERVICE_MICROPHONE, POST_NOTIFICATIONS e WAKE_LOCK; o serviço; o widget; os atalhos; o intent de compartilhar)
- `app/src/main/java/com/plad/app/`
  - `recording/` RecordingService, StartRecordingActivity, RecorderController
  - `widget/` RecordWidget (Glance)
  - `data/` entidades, DAOs, PladDatabase, repositórios
  - `net/` AssemblyAiClient, ClaudeClient, interface Transcriber
  - `work/` UploadWorker, TranscribeWorker, SummarizeWorker
  - `ai/` Templates (prompts padrão), PromptBuilder, ChatService
  - `export/` MarkdownExporter, PdfExporter, DocxWriter
  - `ui/` telas: Lista, Detalhe (abas Transcrição, Ata, Resumo, Mapa, Chat), Busca, Modelos, Vocabulário, Configurações
- `app/src/main/assets/markmap/`
- `docs/superpowers/specs/2026-12-20-plad-design.md` (este design, salvo no repositório)

> Ajuste de estrutura por causa do iPhone: o código de `data/`, `net/`, `ai/` e `export/` fica em `shared/src/commonMain/kotlin/com/plad/shared/`. As requisições usam **Ktor** (motor OkHttp no Android) em vez de OkHttp direto. O `PdfExporter` tem uma parte específica do Android (via `expect`/`actual`). Novos arquivos: `androidApp/.../calls/CallCaptureAccessibilityService.kt`, `CallDetector.kt`, `res/xml/accessibility_service_config.xml`, e uma tela "Modo chamadas", com o tutorial de ativação e a escolha entre "perguntar" e "começar sozinho".

## Execução com subagentes (pedido do usuário: "/swarm", parar ao finalizar)
O comando `/swarm` não existe nesta sessão; a execução usa o recurso de subagentes comum, em ondas, e **para quando a última etapa estiver concluída e verificada**.
- **Onda 0 (eu, sozinho)**: instalar as skills de UX, criar o esqueleto Gradle/KMP, o `SettingsRepository`, o tema e o contrato das interfaces (`Transcriber`, `ReportRepository`, entidades do banco). É o que os demais usam, então precisa existir antes.
- **Onda 1 (em paralelo, cada um numa pasta própria, sem tocar nos mesmos arquivos)**:
  1. Gravação: `RecordingService`, blocos, junção, widget, atalho, notificação, modo chamadas.
  2. Transcrição e dados: banco, filas, cliente do AssemblyAI, importação de áudio, limpeza do áudio.
  3. IA: cliente do Claude, prompts, relatório em JSON, ata, mapa, chat, busca, **e o RAG agêntico do glossário** (`knowledge/`).
  4. Saídas: exportação (PDF, DOCX, Markdown), WhatsApp, Google Drive, backup.
  5. Interface: as quatro telas e a tela de Ajustes, seguindo as skills de UX.
- **Onda 2 (eu)**: integrar as peças, rodar `./gradlew testDebugUnitTest assembleDebug`, e a revisão de UX e de código (`design-laws`, `code-review`).
- **Parada**: commits por etapa no branch `claude/upbeat-babbage-ms5utf`, push, PR em rascunho e um resumo final do que ficou pronto e do que só dá para testar no celular. Depois disso não inicio nada novo.

## Etapas de implementação
0. **Instalar as skills de UX** (`ivstefano/ux-laws` e `robse7en/design-laws-skill`), depois de ler o `SKILL.md` delas. Montar o tema Material 3 (cores, fonte, formas) e o `docs/ux-review.md`.
1. **Base de ajustes** (`SettingsRepository`, tela de Ajustes gerada pela lista, busca de ajustes, restaurar padrão) e, em seguida, salvar o design no repositório, criar a estrutura do projeto Gradle e o workflow de CI, e montar a tela de Configurações com as chaves de API. Conferir que o APK é gerado.
2. Serviço de gravação, notificação com Marcar/Parar, widget, atalho, lista de gravações e reprodução do áudio com as marcações.
3. Importar áudio (compartilhar e seletor de arquivos).
4. Fila de transcrição com AssemblyAI: falantes, renomear falantes, vocabulário.
5. **Relatório com Análise e conhecimento** (prioridade: aqui está o valor do produto). Detecção do tipo de conversa e foco em vendas ou gestão, ata, resumo com tarefas, título e etiquetas, mapa mental. Tela de detalhe com as abas Análise (primeira), Ata, Mapa, Chat e Transcrição.
6. Busca FTS e Pergunte à gravação.
7. Exportar em PDF, DOCX e Markdown, e compartilhar. **Botão "Enviar no WhatsApp"** com a mensagem pronta das deliberações (versões para participantes e interna, prévia editável, PDF opcional).
8. Modo chamadas: serviço de acessibilidade, detecção de Meet e WhatsApp, notificação "Gravar esta chamada?", parada automática, aviso quando chegar silêncio, e modelo "Videochamada de negócio".
9. Envio automático para o Google Drive (Docs, pastas por mês) e o guia de configuração do Google.
10. Backup em zip (exportar e importar tudo), pensando na troca de celular.
Cada etapa vai em um commit próprio no branch `claude/upbeat-babbage-ms5utf`. No fim, push e PR em rascunho.

## Verificação
- **Gravação longa**: teste instrumentado no emulador do CI que grava vários blocos curtos (por exemplo, de 5 segundos), junta tudo e confere se a duração do arquivo final é a soma dos blocos. No celular, um teste real de **1h40 com a tela apagada**: conferir se o arquivo final tem 1h40, quanto de bateria gastou, e se a gravação continua depois de forçar o fechamento do app.
- **Testes unitários** (JVM): leitura do JSON do AssemblyAI e montagem dos segmentos por falante; montagem dos prompts; consultas FTS (Room in-memory com Robolectric); estrutura do DOCX (abrir o zip e validar o XML); transformação de markdown em HTML.
- **Build**: `./gradlew testDebugUnitTest assembleDebug` aqui no container, se o SDK do Android puder ser baixado. Senão, pelo GitHub Actions, confirmando que o workflow fica verde e que o APK aparece nos artefatos.
- **Testes contra as APIs reais**: um script de teste no JVM manda um áudio curto em português ao AssemblyAI e o resultado ao Claude, para validar os prompts. As chaves são pedidas ao usuário pelo formulário seguro (`request_credential`), nunca no chat.
- **No celular (com o usuário)**: instalar o APK; gravar 10 minutos com a tela apagada; iniciar pelo widget e pelo atalho; marcar momentos; importar um áudio do WhatsApp; conferir a ata, o mapa mental e o chat; exportar o PDF. Ativar o modo acessibilidade e fazer uma chamada de teste no WhatsApp e outra no Meet no viva-voz: verificar se a notificação "Gravar esta chamada?" aparece, se os dois lados ficam audíveis e se a gravação para sozinha no fim. Fazer o backup em zip e restaurar.
- O módulo `shared/` também é compilado para iOS no CI (`compileKotlinIosArm64`, num runner macOS, só verificação), para garantir que ele continua pronto para o iPhone.
