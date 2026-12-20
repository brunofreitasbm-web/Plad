package com.plad.shared.ai

import com.plad.shared.model.Llm
import com.plad.shared.model.RecordingRepository

// STUB (Task 3 substitui): pergunta sobre uma gravação (recordingId) ou sobre todas (null).
class ChatService(private val llm: Llm, private val recordings: RecordingRepository) {
    suspend fun ask(question: String, recordingId: Long?): String = TODO("Task 3")
}
