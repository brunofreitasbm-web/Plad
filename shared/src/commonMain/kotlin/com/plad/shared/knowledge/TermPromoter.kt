package com.plad.shared.knowledge

import com.plad.shared.model.GlossaryEntry
import com.plad.shared.model.TermStatus
import com.plad.shared.settings.KnowledgeSettings as K
import com.plad.shared.settings.SettingsStore

/** Promove SUGGESTED a CONFIRMED depois de N aparições. IGNORED e CONFIRMED nunca mudam de status aqui. */
class TermPromoter(private val settings: SettingsStore) {
    fun promote(e: GlossaryEntry): GlossaryEntry =
        if (e.status == TermStatus.SUGGESTED && settings.get(K.autoConfirm) && e.seen >= settings.get(K.confirmAfter))
            e.copy(status = TermStatus.CONFIRMED) else e
}
