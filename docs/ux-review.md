# Plad: revisão de UX (Task 5)

Método: antes de cada tela, as nove perguntas da skill `ux-laws` (modo projeto). Depois de cada tela, revisão da `design-laws` (modos review e ship) e checagem de acessibilidade (WCAG 2.2 AA, alvos de 48 dp, contraste, descrição de conteúdo, fonte grande). Achados e correções ficam no fim de cada seção.

## Visual "Onda"

Escolhido entre seis propostas. A onda de áudio é a marca do app; a cor cheia fica no que importa (a conversa pronta mais recente, a gravação, o topo do relatório) e a cor de ação só em gravar, parar e marcar.

- Letra: Figtree, embutida no app (licença OFL em `assets/licenses`).
- Quatro paletas em Ajustes > Aparência > Cores do app: Névoa (padrão), Papel, Sálvia e Grafite, todas discretas, cada uma com versão clara e escura. O tema segue o sistema por padrão. `OndaTest` cobra contraste de 4,5:1 nos textos e 3:1 nos gráficos das oito combinações.
- A onda do cartão principal e do relatório é real: quantas palavras foram ditas em cada fatia do tempo. Os marcos são os minutos citados pela análise. A onda da barra de gravar é só desenho.
- "Manter este áudio" foi para o fim da aba Análise; a busca abre pelo ícone de lupa.

## Tela 1: Início

**Trabalho da tela:** quem abre o app quer iniciar uma gravação agora ou achar o que já foi dito.

1. Uma coisa: o botão de gravar (88 dp, embaixo no centro, na cor de ação da paleta) (Von Restorff, Fitts).
2. Quantas escolhas: gravar, buscar, abrir uma gravação; Ajustes é um ícone discreto no topo. O resto não aparece (Hick, Pareto).
3. Convenção: lista de cartões, busca no topo, engrenagem de ajustes no canto, botão principal embaixo (Jakob).
4. Na cabeça do usuário: nada. Cada linha traz o insight principal, riscos e pendências, então ele não precisa abrir para lembrar (Working Memory).
5. Primeiro e último: a gravação mais recente fica no topo; o botão de gravar fica por último, ao alcance do polegar (Serial Position).
6. Agrupamento: cada gravação é um cartão; a caixa "Aprendido" é um cartão separado, só quando há termos novos (Common Region, Proximity).
7. Complexidade absorvida pelo sistema: título, tipo de conversa e etiquetas vêm prontos; o usuário não digita nada para gravar (Tesler).
8. Resposta rápida: o botão leva à tela de gravação na hora; o processamento mostra "Transcrevendo…" e "Gerando análise…" com barra de etapas (Doherty, Zeigarnik, Goal-Gradient).
9. Final: linha pronta mostra "Tudo pronto" com o insight em destaque; o relatório é o momento de pico (Peak-End).

## Tela 2: Gravando

**Trabalho da tela:** saber que está gravando e conseguir marcar um momento ou parar, sem olhar muito.

1. Uma coisa: o cronômetro grande, que confirma que está valendo.
2. Escolhas: só duas, "Marcar" e "Parar" (Hick).
3. Convenção: cronômetro central e botão de parar vermelho/escuro de gravador de voz (Jakob).
4. Memória: nada; o estado "gravando" está sempre escrito.
5. Ordem: cronômetro no alto, botões embaixo, onde o polegar chega.
6. Agrupamento: os dois botões juntos; o aviso de silêncio é separado e só aparece quando necessário.
7. Complexidade absorvida: a gravação continua sozinha com a tela apagada; o app avisa se o microfone ficou mudo.
8. Resposta rápida: o cronômetro anda e "Marcar" confirma na hora com texto e vibração (Doherty).
9. Final: ao parar, volta ao Início e o item novo já aparece "Transcrevendo…".

## Tela 3: Relatório

**Trabalho da tela:** entender o que a conversa deixou (insights, riscos, pendências) e mandar o resumo para alguém.

1. Uma coisa: a aba Análise primeiro e o botão verde fixo "Enviar no WhatsApp".
2. Escolhas: cinco abas, quatro blocos por aba, no máximo 5 itens por bloco, o resto em "Ver mais" (Miller, Chunking, Hick).
3. Convenção: abas no topo, blocos com título, botão fixo embaixo (Jakob).
4. Memória: cada item cita minuto e falante; tocar abre o trecho, então não é preciso lembrar o contexto.
5. Ordem: insights primeiro, recomendações por último nos blocos; Análise primeiro nas abas; Texto bruto por último, só como fonte.
6. Agrupamento: um bloco com título por assunto, itens separados por linha; o botão de enviar fica junto do relatório.
7. Complexidade absorvida: a mensagem do WhatsApp já vem pronta; o usuário só confere (Tesler).
8. Resposta rápida: a prévia abre na hora (sem chamada de IA); chat mostra "Pensando…".
9. Final: a chance de fechar e os insights logo no topo; ao enviar, o WhatsApp abre com o texto.

## Tela 4: Ajustes

**Trabalho da tela:** achar um ajuste e mudar sem medo de quebrar nada.

1. Uma coisa: a busca no topo ("tela apagada", "WhatsApp").
2. Escolhas: grupos recolhidos por padrão; itens avançados dobrados em "Avançado" (Hick, Progressive Disclosure).
3. Convenção: lista de configurações Android, Switch na direita, controles padrão do Material (Jakob).
4. Memória: o valor atual sempre aparece junto do rótulo; ajuda em uma linha.
5. Ordem: grupos na ordem em que o usuário precisa (Conexões primeiro); "Restaurar tudo" por último, longe do polegar.
6. Agrupamento: um cartão por grupo, "Restaurar padrão" dentro do item.
7. Complexidade absorvida: padrões bons de fábrica; a tela é gerada da lista de ajustes, sem tela nova por ajuste (Tesler).
8. Resposta rápida: aplica na hora, sem botão salvar; nota "Vale na próxima gravação" quando for o caso (Feedback).
9. Final: "Restaurar tudo" pede confirmação (prevenção de erro); depois mostra "Pronto, voltou ao padrão".

---

## Revisão `design-laws` (review e ship) e acessibilidade, por tela

Capturas: `docs/screens/` (Robolectric, modo NATIVE; `inicio`, `gravando`, `relatorio`, `ajustes` e `inicio-escuro-texto-grande` com tema escuro e texto a 200%).

### Início
- Uma ação principal (botão de 88 dp), grupos claros por cartão, contraste do texto sobre cartão acima de 4,5:1 (conferido por teste nas quatro paletas), sentido nunca só por cor (estado em texto e barra com "Etapa n de 4").
- Alvos: busca, engrenagem (48 dp), botões Confirmar/Editar/Ignorar (min. 48 dp), cartões clicáveis com rótulo "Abrir relatório". Botão de gravar com descrição "Gravar" / "Gravando. Voltar para a gravação".
- Corrigido na revisão: a caixa "Aprendido" mostra um termo por vez (Hick) em vez de uma lista; a linha em processamento mostra o texto do estado e não só a barra; busca mostra o trecho achado no lugar do insight.
- Aberto (P2): não há deslizar para apagar nem menu ⋮ por gravação, porque o contrato `RecordingRepository` não tem `delete`. Peça à Task 2 para expor `delete`.
- Aberto (P3): ação "Enviar no WhatsApp" no menu da lista não foi feita (spec cita; fica só no relatório).

### Gravando
- Cronômetro a 64 sp, dois botões de 56 e 64 dp, aviso de silêncio com texto + ícone, em região "polite" para leitor de tela. "Marcar" confirma com vibração e texto "Marcado em mm:ss".
- Contraste do botão Parar (onSurface sobre surface) máximo nos dois temas.
- Aberto (P2): a tela não usa `FLAG_KEEP_SCREEN_ON` de propósito (a tela pode apagar), mas não há atalho de volta na notificação; é da Task 1.

### Relatório
- Análise primeiro, máx. N itens por bloco (ajuste `ai.itemsPerBlock` de Análise, padrão 5; o duplicado de Aparência foi removido) e "Ver mais (k)"; cada item com minuto e falante, tocar abre o trecho da transcrição (janela de 30 s antes a 90 s depois).
- Botão verde fixo: texto escuro 04210F sobre 25D366 dá cerca de 10:1 (branco sobre esse verde daria 2:1, reprovado). Prévia editável, chave "Para participantes / Interna" com aviso na interna, anexar PDF desligado por padrão.
- Corrigido na revisão: chat captura qualquer falha e mostra mensagem gentil; relatório ainda em processamento mostra o estado em vez de abas vazias; aba sem conteúdo diz o motivo.
- Aberto (P2): o mapa mental é um WebView (SVG), que leitores de tela não percorrem; tem descrição geral "Mapa mental da conversa", mas falta alternativa em lista (a Ata cobre o conteúdo).
- Aberto (P3): tocar no item não toca o áudio no momento (o áudio é apagado em 48 h; só o texto é aberto).
- Aberto (P3): o 5º rótulo de aba ("Texto") fica cortado em tela estreita com fonte grande; a linha de abas rola.

- Corrigido (vazamento): o PDF "Para participantes" sai de `Report.forParticipants()` (sem riscos, recomendações, insights, chance de fechar, mapa e transcrição); só o PDF "Interna" leva tudo. Teste com marcadores únicos.
- Corrigido: gravação com erro mostra frase gentil e botão "Tentar de novo" (48 dp), que limpa o erro, volta para "Gravado" e reenfileira. O erro técnico não aparece mais no cartão do Início.
- Corrigido: Confirmar e Ignorar no cartão "Aprendi" zeram a pergunta, senão o cartão voltava sempre.
- Início: o resumo e as contagens de cada relatório pronto ficam em memória (por id e `readyAt`); o JSON não é decodificado a cada emissão.
- A folha do WhatsApp começa pela versão e pelo "Anexar o PDF" dos ajustes (`wa.version`, `wa.attachPdf`).
- Relatório: "Manter este áudio" (switch, 56 dp) grava `keepAudio`; só aparece enquanto o áudio existe.
- Bloqueio por biometria (ajuste desligado por padrão): pede ao abrir o app, aceita digital, rosto ou o bloqueio de tela; sem nenhum cadastrado, não trava. Pede de novo só quando o processo recomeça.

### Ajustes
- Gerada de `AllSettings.all`: busca, grupos recolhíveis, "Avançado" dobrado, "Restaurar padrão" por item, "Restaurar tudo" com confirmação, nota "Vale na próxima gravação". Segredo mascarado, botão mostrar/esconder com descrição, aviso "Guardada com segurança".
- Switch com `toggleable` na linha inteira (papel Switch, alvo de 56 dp); slider com `stateDescription` e valor visível com unidade (não só o polegar).
- Corrigido na revisão: valor do slider só grava ao soltar (não grava a cada pixel); texto do campo grava na hora, sem botão salvar.
- Aberto (P3): grupos do vocabulário não têm filtro por cliente (spec cita), só busca de texto.

### Portão `ship` (16 perguntas, resumo)
Sim para: uma ação principal por tela, contraste, significado além da cor, alvos de 48 dp, rótulos em ícones, foco em ordem lógica, estados de carregamento/erro/vazio, sem dark patterns (nenhum opt-in pré-marcado: "anexar PDF" começa desligado; versão interna avisa o risco). Não verificado (precisa aparelho): TalkBack de ponta a ponta, ordem de foco do WebView, animação sutil de "Relatório pronto" (Peak-End; só o texto "Tudo pronto" foi feito; a notificação é da Task 3/4).

### Fonte grande e tema escuro
`inicio-escuro-texto-grande.png`: texto a 200% e tema escuro renderizam sem corte nos cartões; o ajuste `ui.textScale` multiplica a escala do sistema.

### Ícone do app e widget
Conceito: letra "P" feita de ondas de som (haste vertical e bojo formados por barras de alturas diferentes), branca sobre verde-azulado (#0F766E), adaptativo com versão monocromática (ícone temático). O widget mostra só o ícone (descrição "Gravar", alvo de 48 dp ou mais); o ícone das notificações usa o mesmo desenho em um só tom.
