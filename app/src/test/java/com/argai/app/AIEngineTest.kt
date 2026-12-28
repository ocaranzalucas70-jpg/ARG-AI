package com.argai.app

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AIEngineTest {

    @Before
    fun resetProviders() {
        AISettings.disconnectAll()
        AIEngine.selectProvider(AIProviderType.OPENAI)
    }

    @After
    fun clearProviders() {
        AISettings.disconnectAll()
        AIEngine.selectProvider(AIProviderType.OPENAI)
    }

    @Test
    fun unconfiguredSelectionDoesNotFallBackToOpenAI() = runBlocking {
        AIProviderType.values().forEach { type ->
            AIEngine.selectProvider(type)

            val response = AIEngine.sendMessage("mensaje de prueba")

            assertFalse(response.success)
            assertEquals(type, response.provider)
            assertTrue(response.error.orEmpty().contains(type.displayName))
            if (type != AIProviderType.OPENAI) {
                assertFalse(response.error.orEmpty().contains("OpenAI"))
            }
        }
    }

    @Test
    fun eachSelectedTypeDispatchesToItsRegisteredProvider() = runBlocking {
        AIProviderType.values().forEach { type ->
            AISettings.registerProvider(StubProvider(type))
            AIEngine.selectProvider(type)

            val response = AIEngine.sendMessage("mensaje de prueba")

            assertTrue(response.success)
            assertEquals(type, response.provider)
            assertEquals(type.displayName, response.text)
        }
    }

    @Test
    fun factoryCreatesAllFiveMatchingProviderTypes() {
        val setup = AIProviderFactory.configure(
            AIProviderFactory.APIKeys(
                openAI = "test-openai-key",
                gemini = "test-gemini-key",
                deepSeek = "test-deepseek-key",
                grok = "test-grok-key",
                mistral = "test-mistral-key"
            )
        )

        assertEquals(
            AIProviderType.values().toSet(),
            setup.connected.toSet()
        )
        assertTrue(setup.missing.isEmpty())
        assertTrue(setup.errors.isEmpty())
    }

    private class StubProvider(
        override val type: AIProviderType
    ) : AIModelProvider {
        override suspend fun generate(
            request: AIRequest
        ): AIResponse {
            return AIResponse(
                text = type.displayName,
                provider = type,
                success = true
            )
        }
    }
}
