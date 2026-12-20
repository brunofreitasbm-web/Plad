package com.plad.shared.settings

import com.plad.shared.model.Recording
import com.plad.shared.model.Status

object PrivacySettings {
    const val G = "Privacidade e áudio"
    val audioDelete = choice("priv.audioDelete", "48h",
        listOf("now" to "Logo após o relatório", "24h" to "24 horas depois", "48h" to "48 horas depois", "7d" to "7 dias depois", "never" to "Nunca apagar"),
        G, "Apagar o áudio", "Quando o relatório fica pronto, o áudio some depois deste prazo. O texto continua guardado.")
    val deleteRemote = switch("priv.deleteRemote", true, G, "Apagar também a cópia no AssemblyAI",
        "Assim que a transcrição chega, a cópia do áudio e do texto que ficou no serviço é apagada.")
    val keepTranscript = switch("priv.keepTranscript", true, G, "Guardar a transcrição completa no celular",
        "Necessária para a busca e para conversar com a gravação.")
    val biometric = switch("priv.biometric", false, G, "Bloquear o app com biometria", "Pede digital ou rosto para abrir o Plad.")

    val all: List<Setting<*>> = listOf(audioDelete, deleteRemote, keepTranscript, biometric)

    private val delayMs = mapOf("now" to 0L, "24h" to 24 * 3_600_000L, "48h" to 48 * 3_600_000L, "7d" to 7 * 24 * 3_600_000L)

    /** Regra de limpeza: só relatório pronto, só sem "manter áudio", só depois do prazo contado de readyAt. */
    fun audioExpired(r: Recording, policy: String, now: Long): Boolean {
        val wait = delayMs[policy] ?: return false      // "never" e valor desconhecido: não apaga
        val ready = r.readyAt ?: return false
        return r.status == Status.READY && !r.keepAudio && r.audioDeletedAt == null && now - ready >= wait
    }

    /** Apagar o texto local só depois que o Drive já recebeu o relatório, ou se o Drive não vai precisar dele. */
    fun transcriptDroppable(r: Recording, keepTranscript: Boolean, driveOn: Boolean, driveSendsTranscript: Boolean): Boolean =
        !keepTranscript && r.status == Status.READY && (r.driveDocId != null || !driveOn || !driveSendsTranscript)
}
