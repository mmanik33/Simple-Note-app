package com.example.data

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

object GeminiService {
    private const val TAG = "GeminiService"
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash:generateContent"

    private val client = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private fun getApiKey(): String {
        return try {
            BuildConfig.GEMINI_API_KEY
        } catch (e: Exception) {
            ""
        }
    }

    /**
     * Converts a haphazard/messy list description into a neat Bengali shopping or to-do list.
     */
    suspend fun convertMessyListToCleanList(rawText: String): String = withContext(Dispatchers.IO) {
        val apiKey = getApiKey()
        if (apiKey.isBlank()) {
            return@withContext "Error: Gemini API Key is missing. Please set it in AI Studio Secrets."
        }

        val prompt = """
            You are a helpful Bengali assistant. The user wrote a messy, disorganized list of items:
            "$rawText"
            
            Please convert this into a clean, well-formatted, checkable markdown-like bullet point list in Bengali language.
            Use '• ' as bullets.
            Return ONLY the clean list items. Do NOT include any conversation intro, outro, headers or pleasantries.
        """.trimIndent()

        return@withContext makeTextRequest(apiKey, prompt)
    }

    /**
     * Transcribes Bengali speech from audio bytes.
     */
    suspend fun transcribeAudio(audioBytes: ByteArray, mimeType: String): String = withContext(Dispatchers.IO) {
        val apiKey = getApiKey()
        if (apiKey.isBlank()) {
            return@withContext "Error: Gemini API Key is missing. Please set it in AI Studio Secrets."
        }

        val base64Audio = Base64.encodeToString(audioBytes, Base64.NO_WRAP)
        val prompt = "Please transcribe this Bengali audio feed/recording into written text. Do not write any conversational preamble, intro or explanation. Just return the transcription."

        try {
            val requestJson = JSONObject().apply {
                put("contents", JSONArray().apply {
                    put(JSONObject().apply {
                        put("parts", JSONArray().apply {
                            put(JSONObject().apply {
                                put("text", prompt)
                            })
                            put(JSONObject().apply {
                                put("inlineData", JSONObject().apply {
                                    put("mimeType", mimeType)
                                    put("data", base64Audio)
                                })
                            })
                        })
                    })
                })
            }

            val requestBody = requestJson.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder()
                .url("$BASE_URL?key=$apiKey")
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errBody = response.body?.string() ?: ""
                    Log.e(TAG, "Audio transcription failed: ${response.code} $errBody")
                    return@withContext "Transcription failed: Server returned ${response.code}"
                }

                val resBody = response.body?.string() ?: ""
                val responseJson = JSONObject(resBody)
                parseResponseText(responseJson)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in transcribeAudio", e)
            "Error: ${e.message}"
        }
    }

    /**
     * Extracts information, translates, or summarizes receipt/menu/chart images.
     */
    suspend fun analyzeImage(bitmap: Bitmap, mode: String): String = withContext(Dispatchers.IO) {
        val apiKey = getApiKey()
        if (apiKey.isBlank()) {
            return@withContext "Error: Gemini API Key is missing. Please set it in AI Studio Secrets."
        }

        val prompt = when (mode) {
            "extract" -> "Analyze this image (e.g. receipt, menu, table, chart). Extract all important data, items, prices, names, dates, or numbers in a structured, neat layout in Bengali."
            "translate" -> "Translate all text in this image into Bengali. Keep the translated text clear and easy to read."
            "summary" -> "Summarize the key information and data shown in this image clearly in Bengali."
            else -> "Analyze this image and explain what is shown or write a summary in Bengali."
        }

        // Convert bitmap to Base64 JPEG
        val outputStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, outputStream)
        val base64Image = Base64.encodeToString(outputStream.toByteArray(), Base64.NO_WRAP)

        try {
            val requestJson = JSONObject().apply {
                put("contents", JSONArray().apply {
                    put(JSONObject().apply {
                        put("parts", JSONArray().apply {
                            put(JSONObject().apply {
                                put("text", prompt)
                            })
                            put(JSONObject().apply {
                                put("inlineData", JSONObject().apply {
                                    put("mimeType", "image/jpeg")
                                    put("data", base64Image)
                                })
                            })
                        })
                    })
                })
            }

            val requestBody = requestJson.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder()
                .url("$BASE_URL?key=$apiKey")
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errBody = response.body?.string() ?: ""
                    Log.e(TAG, "Image analysis failed: ${response.code} $errBody")
                    return@withContext "Analysis failed: Server returned ${response.code}"
                }

                val resBody = response.body?.string() ?: ""
                val responseJson = JSONObject(resBody)
                parseResponseText(responseJson)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in analyzeImage", e)
            "Error: ${e.message}"
        }
    }

    private fun makeTextRequest(apiKey: String, prompt: String): String {
        try {
            val requestJson = JSONObject().apply {
                put("contents", JSONArray().apply {
                    put(JSONObject().apply {
                        put("parts", JSONArray().apply {
                            put(JSONObject().apply {
                                put("text", prompt)
                            })
                        })
                    })
                })
            }

            val requestBody = requestJson.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder()
                .url("$BASE_URL?key=$apiKey")
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errBody = response.body?.string() ?: ""
                    Log.e(TAG, "API text call failed: ${response.code} $errBody")
                    return "Error: ${response.code} $errBody"
                }

                val resBody = response.body?.string() ?: ""
                val responseJson = JSONObject(resBody)
                return parseResponseText(responseJson)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in makeTextRequest", e)
            return "Error: ${e.message}"
        }
    }

    private fun parseResponseText(responseJson: JSONObject): String {
        return try {
            val candidates = responseJson.getJSONArray("candidates")
            val content = candidates.getJSONObject(0).getJSONObject("content")
            val parts = content.getJSONArray("parts")
            parts.getJSONObject(0).getString("text")
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing response JSON", e)
            "Error parsing AI response."
        }
    }
}
