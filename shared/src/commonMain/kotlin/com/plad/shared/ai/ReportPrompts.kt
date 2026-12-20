package com.plad.shared.ai

/** Padrões dos prompts; o texto em uso vem dos ajustes (AnalysisSettings), editável pelo usuário. */
object ReportPrompts {
    const val SALES = """Foco: VENDAS / NEGOCIAÇÃO.
Em "analise" preencha: nível de interesse e sinais de compra (insights); objeções e como responder, menções a preço e condições, quem decide (riscos e recomendações); promessas e prazos (pendencias). Preencha chanceFechar (baixa, media ou alta) e justificativaChance com base em fatos da conversa."""

    const val TEAM = """Foco: GESTÃO DE EQUIPE (1:1, alinhamento).
Em "analise" preencha: bloqueios, clima e engajamento (insights e riscos); combinados e quem ficou responsável por quê (pendencias); pontos de desenvolvimento e alertas (recomendacoes). Deixe chanceFechar nulo."""

    const val GENERIC = """Foco: GENÉRICO (aula, consulta, entrevista, reunião).
Em "analise" preencha: ideias e descobertas (insights); o que pode dar errado ou ficou incerto (riscos); perguntas sem resposta e compromissos (pendencias); próximos passos (recomendacoes). Deixe chanceFechar nulo."""

    /** Regras fixas: o formato de saída não é editável, senão o relatório deixa de ser lido. */
    const val RULES = """Você transforma a transcrição de uma conversa em um relatório de conhecimento. Responda SOMENTE com um objeto JSON válido, sem texto antes ou depois e sem cerca de código.
Nunca invente fatos, números, nomes ou prazos que não estejam na conversa. Cada item deve citar o trecho de origem: "minuto" (minuto inteiro, como nos colchetes da transcrição) e "falante".
Formato (Item = {"texto": "", "minuto": 0, "falante": "", "responsavel": null, "prazo": null}):
{"titulo": "", "resumo": "", "tarefas": [Item],
 "analise": {"foco": "vendas|equipe|generico", "insights": [Item], "riscos": [Item], "pendencias": [Item], "recomendacoes": [Item], "chanceFechar": "baixa|media|alta|null", "justificativaChance": ""},
 "ata": {"participantes": [""], "pauta": [""], "deliberacoes": [Item], "encaminhamentos": [Item]},
 "mapaMarkdown": "", "etiquetas": [""]}
O mapa mental é markdown com tópicos aninhados (- ). Blocos desligados ficam como lista vazia ou texto vazio.
Se o glossário for dado, use cada sigla sempre da mesma forma: SIGLA (expansão) na primeira vez e só a sigla depois. Nunca crie expansão que o glossário não traga."""

    /** Rótulo único dos serviços de voz que não separam falantes (DeepSeek). */
    const val NO_SPEAKER = "Voz"
    const val NO_SPEAKER_NOTE = "Sem separação de falantes neste serviço de voz."

    /** Só entra no prompt quando todos os segmentos têm o mesmo rótulo "Voz". */
    const val NO_SPEAKER_RULES = """A transcrição NÃO separa quem falou: todos os trechos vêm como "Voz". Infira quem falou pelo contexto (quem pergunta, quem decide, quem foi citado) somente quando o texto deixar claro, e SEM inventar nomes: use papéis como "o cliente" ou "o gestor", ou deixe "falante" vazio. Sempre cite o minuto de origem de cada item."""

    const val AUTO_FOCUS = """Primeiro identifique o tipo da conversa (vendas, equipe ou generico), escreva-o em analise.foco e siga o roteiro correspondente abaixo."""
}
