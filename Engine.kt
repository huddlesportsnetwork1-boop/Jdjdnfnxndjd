package com.openjarvis.android

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

interface Engine { suspend fun generate(prompt: String): String }

/** Fully on-device: put a MediaPipe .task model (e.g. Gemma) at filesDir/model.task */
class OnDeviceEngine(ctx: Context, modelPath: String) : Engine {
    private val llm = LlmInference.createFromOptions(
        ctx, LlmInference.LlmInferenceOptions.builder().setModelPath(modelPath).setMaxTokens(1024).build())
    override suspend fun generate(prompt: String) = withContext(Dispatchers.Default) { llm.generateResponse(prompt) }
}

/** Local-network fallback: Ollama running on your PC/home server. */
class OllamaEngine(private val baseUrl: String, private val model: String) : Engine {
    override suspend fun generate(prompt: String) = withContext(Dispatchers.IO) {
        val c = URL("$baseUrl/api/generate").openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true; c.readTimeout = 120_000
        c.setRequestProperty("Content-Type", "application/json")
        val body = JSONObject().put("model", model).put("prompt", prompt).put("stream", false)
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        JSONObject(c.inputStream.bufferedReader().readText()).getString("response")
    }
}
