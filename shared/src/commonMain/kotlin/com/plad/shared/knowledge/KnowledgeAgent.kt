package com.plad.shared.knowledge

import com.plad.shared.ai.ToolLlm
import com.plad.shared.ai.transcriptContext
import com.plad.shared.model.*
import com.plad.shared.settings.KnowledgeSettings as K
import com.plad.shared.settings.SettingsStore
import kotlinx.serialization.json.*

class KnowledgeAgent(private val llm: Llm, private val glossary: GlossaryRepository, private val settings: SettingsStore) {

    /** Devolve os segmentos com os termos confirmados corrigidos. Aprende no glossário pelo caminho. */
    suspend fun learn(rec: Recording, segments: List<Segment>): List<Segment> {
        val tl = llm as? ToolLlm ?: error("O agente de glossário precisa de um Llm com ferramentas (ClaudeLlm).")
        val tools = GlossaryTools(glossary, settings, rec, segments)
        tools.applyKnownVariants()
        val messages = mutableListOf(buildJsonObject {
            put("role", "user")
            put("content", "Aprenda o vocabulário desta conversa: liste os candidatos, consulte o glossário, registre os termos novos e corrija grafias erradas de termos confirmados. Quando terminar, responda só \"pronto\".")
        })
        // Fixo durante o laço: a API recusa (400) blocos de raciocínio devolvidos depois de uma edição no histórico, e o cache se perderia.
        val context = transcriptContext(rec, tools.segments)
        repeat(settings.get(K.maxSteps)) {
            val turn = tl.chat(SYSTEM, messages, GlossaryTools.definitions, context)
            messages += buildJsonObject { put("role", "assistant"); put("content", turn.content) }
            val calls = turn.toolCalls
            if (calls.isEmpty()) return tools.segments
            // Todos os resultados voltam em uma única mensagem.
            val results = calls.map { c ->
                val out = try { tools.run(c.name, c.input) } catch (e: Exception) { "Erro: ${e.message}" }
                buildJsonObject { put("type", "tool_result"); put("tool_use_id", c.id); put("content", out) }
            }
            messages += buildJsonObject { put("role", "user"); put("content", JsonArray(results)) }
        }
        return tools.segments
    }

    private companion object {
        const val SYSTEM = """Você é o agente de conhecimento do Plad. Aprende siglas, jargões, nomes de clientes, produtos e projetos que o usuário repete.
Regra de ouro: NUNCA invente a expansão de uma sigla. Se a conversa não a explica, deixe a expansão vazia (o termo fica "sem definição") e, se for relevante, use perguntar_ao_usuario.
Só corrija a transcrição para termos confirmados. Termos ignorados pelo usuário não devem ser propostos de novo."""
    }
}
