
package com.argai.app.ai

import com.argai.app.AIModelProvider
import com.argai.app.AIProviderType
import com.argai.app.AIRequest
import com.argai.app.AIResponse

abstract class BaseAIProvider : AIModelProvider {

    abstract val modelName: String

    abstract suspend fun executeRequest(
        request: AIRequest
    ): AIResponse

    override suspend fun generate(
        request: AIRequest
    ): AIResponse {
        return executeRequest(request)
    }
}
