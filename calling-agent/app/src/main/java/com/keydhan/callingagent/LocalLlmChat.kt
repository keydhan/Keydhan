package com.keydhan.callingagent

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File

/**
 * Owns a LiteRT-LM Engine and Conversation.
 * Create/use this class from a background coroutine, never on the UI thread.
 */
class LocalLlmChat private constructor(
    private val engine: Engine,
    private val conversation: com.google.ai.edge.litertlm.Conversation
) : Closeable {
    fun ask(prompt: String): Flow<com.google.ai.edge.litertlm.Message> =
        conversation.sendMessageAsync(prompt)

    fun cancelGeneration() {
        runCatching { conversation.cancelProcess() }
    }

    override fun close() {
        conversation.close()
        engine.close()
    }

    companion object {
        suspend fun open(modelFile: File): LocalLlmChat = withContext(Dispatchers.IO) {
            require(modelFile.exists() && modelFile.extension.equals("litertlm", true)) {
                "A valid .litertlm model file is required"
            }
            val engine = Engine(
                EngineConfig(
                    modelPath = modelFile.absolutePath,
                    backend = Backend.CPU()
                )
            )
            try {
                engine.initialize()
                LocalLlmChat(
                    engine,
                    engine.createConversation(
                        ConversationConfig(
                            thinkingConfig = ThinkingConfig(enableThinking = false, thinkingTokenBudget = 0),
                            maxOutputToken = 128
                        )
                    )
                )
            } catch (error: Throwable) {
                engine.close()
                throw error
            }
        }
    }
}
