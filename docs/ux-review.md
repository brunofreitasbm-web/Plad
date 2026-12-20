# Plad: revisão de UX (Task 5)

Método: antes de cada tela, as nove perguntas da skill `ux-laws` (modo projeto). Depois de cada tela, revisão da `design-laws` (modos review e ship) e checagem de acessibilidade (WCAG 2.2 AA, alvos de 48 dp, contraste, descrição de conteúdo, fonte grande). Achados e correções ficam no fim de cada seção.

## Tela 1: Início

**Trabalho da tela:** quem abre o app quer iniciar uma gravação agora ou achar o que já foi dito.

1. Uma coisa: o botão de gravar (72 dp, embaixo no centro, única cor de destaque) (Von Restorff, Fitts).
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
3. Convenção: abas Material no topo, cartões, botão fixo embaixo (Jakob).
4. Memória: cada item cita minuto e falante; tocar abre o trecho, então não é preciso lembrar o contexto.
5. Ordem: insights primeiro, recomendações por último nos blocos; Análise primeiro nas abas; Texto bruto por último, só como fonte.
6. Agrupamento: um cartão por assunto (Common Region); o botão de enviar fica junto do relatório.
7. Complexidade absorvida: a mensagem do WhatsApp já vem pronta; o usuário só confere (Tesler).
8. Resposta rápida: a prévia abre na hora (sem chamada de IA); chat mostra "Pensando…".
9. Final: "Tudo pronto. Sua análise está aqui." no topo; ao enviar, o WhatsApp abre com o texto.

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
