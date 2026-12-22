package com.bolhaia.app.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

enum class AiAction(val value: String) {
    CORRIGIR("corrigir"),
    TRADUZIR("traduzir"),
    EMOJI("emoji"),
    SOMAR("somar")
}

data class AiResult(
    val result: String,
    val summary: String
)

class GeminiRepository(
    // Aponte para a URL publicada do seu backend (ex.: https://seu-app.run.app/api/assistant)
    private val endpointUrl: String = "https://bolhaia.ai.studio/api/assistant"
) {

    suspend fun processText(
        text: String,
        action: AiAction,
        targetLanguage: String = "en",
        emojiTone: String = "equilibrado"
    ): Result<AiResult> = withContext(Dispatchers.IO) {
        try {
            val connection = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12_000
                readTimeout = 25_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }

            val payload = JSONObject().apply {
                put("text", text)
                put("action", action.value)
                put("targetLanguage", targetLanguage)
                put("emojiTone", emojiTone)
            }

            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
            }

            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (status !in 200..299) {
                val errMsg = try {
                    JSONObject(body).optString("error", "Erro HTTP $status")
                } catch (_: Exception) {
                    "Erro HTTP $status"
                }
                return@withContext Result.failure(IllegalStateException(errMsg))
            }

            val json = JSONObject(body)
            Result.success(
                AiResult(
                    result = json.optString("result", text),
                    summary = json.optString("summary", "Concluído.")
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
