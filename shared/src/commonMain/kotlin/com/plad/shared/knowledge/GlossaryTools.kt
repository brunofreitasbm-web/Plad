package com.plad.shared.knowledge

import com.plad.shared.model.*
import com.plad.shared.settings.KnowledgeSettings as K
import com.plad.shared.settings.SettingsStore
import kotlinx.serialization.json.*

/** Ferramentas do agente. Todas as regras duras do glossário vivem aqui, em código, não só no prompt. */
class GlossaryTools(
    private val glossary: GlossaryRepository,
    private val settings: SettingsStore,
    private val rec: Recording,
    segments: List<Segment>,
) {
    var segments: List<Segment> = segments
        private set
    private val promoter = TermPromoter(settings)
    private val touched = mutableSetOf<String>()      // um termo soma só uma aparição por gravação
    private val transcript = norm(segments.joinToString(" ") { it.text })

    suspend fun run(call: String, input: JsonObject): String = when (call) {
        "buscar_glossario" -> buscar(input.str("termo"))
        "listar_candidatos" -> candidatos(input["candidatos"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty())
        "propor_termo" -> propor(input)
        "corrigir_transcricao" -> corrigir(input.str("trecho"), input.str("termo"))
        "perguntar_ao_usuario" -> perguntar(input.str("termo"), input.str("duvida"))
        else -> "Ferramenta desconhecida: $call"
    }

    /** Aplica as variantes de termos já confirmados, sem gastar passos do agente. */
    suspend fun applyKnownVariants() {
        for (e in glossary.byStatus(TermStatus.CONFIRMED)) e.variants.filter { it.trim().length >= MIN_VARIANT }.forEach { replace(it, e.term) }
    }

    private suspend fun buscar(termo: String): String =
        find(termo)?.let { describe(it) } ?: "Termo \"$termo\" desconhecido."

    private suspend fun candidatos(lista: List<String>): String =
        lista.map { t -> "$t: " + (find(t)?.status?.name ?: "NOVO") }.joinToString("\n")

    private suspend fun propor(i: JsonObject): String {
        val termo = i.str("termo").trim().ifEmpty { return "Termo vazio." }
        val confianca = i["confianca"]?.jsonPrimitive?.doubleOrNull ?: 0.5
        val old = find(termo)
        if (old?.status == TermStatus.IGNORED) return "Termo ignorado pelo usuário; nada foi feito."
        if (old == null && confianca < K.minConfidenceValue(settings.get(K.minConfidence))) return "Confiança baixa demais; não foi sugerido."
        // Nunca inventar: a expansão só vale se aparece de fato na conversa.
        val exp = i.str("expansao").trim().takeIf { it.isNotEmpty() && says(it) }
        val def = i.str("definicao").trim().ifEmpty { null }
        // Só conta para a promoção automática quem tem expansão ou definição ancorada na conversa (a definição vem livre do modelo).
        val anchored = exp != null || old?.expansion != null || (def != null && says(def))
        val trecho = i.str("trecho").trim()
        val first = touched.add(norm(termo))
        val e = if (old == null) GlossaryEntry(
            term = termo, expansion = exp, definition = def, area = i.str("area").ifEmpty { null }, client = rec.client,
            seen = 1, confidence = confianca, firstSeen = rec.startedAt, lastSeen = rec.startedAt, examples = listOfNotNull(trecho.ifEmpty { null }),
        ) else {
            val same = old.status == TermStatus.CONFIRMED || def == null || old.definition == null || norm(old.definition) == norm(def)
            old.copy(
                seen = if (first && anchored) (if (same) old.seen + 1 else 1) else old.seen,
                lastSeen = rec.startedAt,
                expansion = old.expansion ?: exp,
                definition = if (old.status == TermStatus.CONFIRMED) old.definition else def ?: old.definition,
                confidence = maxOf(old.confidence, confianca),
                examples = (old.examples + listOfNotNull(trecho.ifEmpty { null })).takeLast(3),
            )
        }
        val saved = if (anchored) promoter.promote(e) else e
        glossary.upsert(saved)
        return "Termo \"$termo\" registrado (${saved.status}, visto ${saved.seen}x)."
    }

    private suspend fun corrigir(trecho: String, termo: String): String {
        val e = find(termo) ?: return "Termo desconhecido; nada foi corrigido."
        val ok = e.status == TermStatus.CONFIRMED || (e.status == TermStatus.SUGGESTED && !settings.get(K.onlyConfirmed))
        if (!ok) return "Só termos confirmados corrigem a transcrição."
        if (trecho.trim().length < MIN_VARIANT) return "Trecho curto demais; nada foi corrigido."
        val n = replace(trecho, e.term)
        // Variante nova só entra no glossário para termo confirmado: ela é aplicada em toda gravação futura.
        if (n > 0 && e.status == TermStatus.CONFIRMED && e.variants.none { it.equals(trecho, ignoreCase = true) }) glossary.upsert(e.copy(variants = e.variants + trecho))
        return "$n trecho(s) corrigido(s)."
    }

    private suspend fun perguntar(termo: String, duvida: String): String {
        val old = find(termo)
        if (old?.status == TermStatus.IGNORED) return "Termo ignorado."
        if (settings.get(K.askOnlyDoubt) && old?.expansion != null) return "O termo já tem significado; não precisa perguntar."
        glossary.upsert((old ?: GlossaryEntry(term = termo, client = rec.client, firstSeen = rec.startedAt, lastSeen = rec.startedAt)).copy(question = duvida))
        return "Pergunta deixada para o usuário."
    }

    private fun replace(from: String, to: String): Int {
        var n = 0
        val re = Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(from.trim()) + "(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
        segments = segments.map { s -> n += re.findAll(s.text).count(); s.copy(text = re.replace(s.text) { to }) }
        return n
    }

    private suspend fun find(t: String) = glossary.find(t, 50).firstOrNull { e ->
        (listOf(e.term) + e.variants).any { it.equals(t.trim(), ignoreCase = true) }
    }

    private fun says(x: String) = " ${norm(x)} " in " $transcript "

    private fun describe(e: GlossaryEntry) = "${e.term}: ${e.status}; expansão=${e.expansion ?: "sem definição"}; definição=${e.definition ?: "-"}; visto ${e.seen}x"
    private fun JsonObject.str(k: String) = this[k]?.jsonPrimitive?.contentOrNull.orEmpty()
    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() || it == ' ' }.split(' ').filter { it.isNotEmpty() }.joinToString(" ")

    companion object {
        /** shortcut: 3 caracteres fixos; variantes curtas ("ia") corrompem palavras e viram regra para sempre. */
        private const val MIN_VARIANT = 3

        private fun tool(name: String, desc: String, vararg props: Pair<String, String>, required: List<String>) = buildJsonObject {
            put("name", name); put("description", desc)
            put("input_schema", buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject { props.forEach { (k, d) -> put(k, buildJsonObject { put("type", if (k == "confianca") "number" else "string"); put("description", d) }) } })
                put("required", JsonArray(required.map(::JsonPrimitive)))
            })
        }

        val definitions: List<JsonObject> = listOf(
            tool("buscar_glossario", "Vê se o termo já está no glossário do usuário.", "termo" to "Sigla ou jargão", required = listOf("termo")),
            buildJsonObject {
                put("name", "listar_candidatos"); put("description", "Informa quais siglas, jargões e nomes da conversa já são conhecidos e quais são novos.")
                put("input_schema", buildJsonObject {
                    put("type", "object")
                    put("properties", buildJsonObject { put("candidatos", buildJsonObject { put("type", "array"); put("items", buildJsonObject { put("type", "string") }) }) })
                    put("required", JsonArray(listOf(JsonPrimitive("candidatos"))))
                })
            },
            tool("propor_termo", "Registra um termo novo como sugerido, ou soma uma aparição se já existe. NUNCA invente a expansão: só preencha se a conversa a diz.",
                "termo" to "A sigla ou jargão", "expansao" to "Significado completo, só se dito na conversa; senão deixe vazio",
                "definicao" to "Definição curta", "area" to "Área (vendas, jurídico, tecnologia...)", "trecho" to "Trecho literal da conversa", "confianca" to "0 a 1",
                required = listOf("termo")),
            tool("corrigir_transcricao", "Troca no texto uma grafia errada pelo termo certo. Só funciona para termos confirmados.",
                "trecho" to "Como saiu errado na transcrição", "termo" to "Termo correto", required = listOf("trecho", "termo")),
            tool("perguntar_ao_usuario", "Deixa uma pergunta curta quando você não sabe o que o termo significa.",
                "termo" to "O termo", "duvida" to "A pergunta", required = listOf("termo", "duvida")),
        )
    }
}
