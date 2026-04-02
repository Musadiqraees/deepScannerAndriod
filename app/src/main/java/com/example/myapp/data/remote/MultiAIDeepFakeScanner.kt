package com.example.myapp.data.remote

import android.net.Uri
import com.example.myapp.data.model.MediaType
import com.example.myapp.data.model.ScanResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class RealityDefenderScanner {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val baseUrl = "https://api.realitydefender.com/api/v2"

    suspend fun scanMedia(
        mediaUri: Uri,
        mediaType: MediaType
    ): ScanResult = withContext(Dispatchers.IO) {
        try {
            val file = File(mediaUri.path ?: throw IllegalArgumentException("Invalid URI"))

            // Step 1: Request signed URL
            val (signedUrl, requestId) = requestSignedUrl(file, mediaType)

            // Step 2: Upload file to signed URL
            uploadToSignedUrl(file, signedUrl, mediaType)

            // Step 3: Poll for results
            val result = pollForResults(requestId)

            result

        } catch (e: Exception) {
            ScanResult(
                serviceName = "Reality Defender",
                isDeepFake = false,
                confidence = 0.0,
                details = "Error: ${e.message}",
                scanTime = System.currentTimeMillis(),
                error = true
            )
        }
    }

    private fun requestSignedUrl(file: File, mediaType: MediaType): Pair<String, String> {
        val endpoint = "$baseUrl/media/signed-url"

        val jsonBody = JSONObject().apply {
            put("filename", file.name)
            put("filetype", getMimeType(mediaType))
            put("size", file.length())
        }

        val request = Request.Builder()
            .url(endpoint)
            .header("X-API-KEY", ApiKeys.REALITY_DEFENDER_API_KEY)
            .header("Content-Type", "application/json")
            .post(jsonBody.toString().toRequestBody("application/json".toMediaTypeOrNull()))
            .build()

        val response = client.newCall(request).execute()
        val responseBody = response.body?.string() ?: throw IOException("Empty response")

        if (!response.isSuccessful) {
            throw IOException("Failed to get signed URL: ${response.code}")
        }

        val json = JSONObject(responseBody)
        val signedUrl = json.getString("signed_url")
        val requestId = json.getString("request_id")

        return signedUrl to requestId
    }

    private fun uploadToSignedUrl(file: File, signedUrl: String, mediaType: MediaType) {
        val mediaTypeStr = getMimeType(mediaType)

        val request = Request.Builder()
            .url(signedUrl)
            .header("Content-Type", mediaTypeStr)
            .put(file.asRequestBody(mediaTypeStr.toMediaTypeOrNull()))
            .build()

        val response = client.newCall(request).execute()

        if (!response.isSuccessful) {
            throw IOException("Failed to upload file: ${response.code}")
        }
    }

    private suspend fun pollForResults(requestId: String): ScanResult {
        val endpoint = "$baseUrl/media/requests/$requestId"
        val maxAttempts = 60 // 5 minutes with 5-second intervals
        val pollingInterval = 5000L // 5 seconds

        repeat(maxAttempts) { attempt ->
            val request = Request.Builder()
                .url(endpoint)
                .header("X-API-KEY", ApiKeys.REALITY_DEFENDER_API_KEY)
                .get()
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: throw IOException("Empty response")

            if (!response.isSuccessful) {
                throw IOException("Failed to get results: ${response.code}")
            }

            val json = JSONObject(responseBody)
            val status = json.optString("status", "PENDING")

            when (status) {
                "COMPLETE" -> {
                    return parseResult(json)
                }
                "FAILED" -> {
                    return ScanResult(
                        serviceName = "Reality Defender",
                        isDeepFake = false,
                        confidence = 0.0,
                        details = "Analysis failed",
                        scanTime = System.currentTimeMillis(),
                        error = true
                    )
                }
                else -> {
                    // Still processing, wait and retry
                    delay(pollingInterval)
                }
            }
        }

        // Timeout
        return ScanResult(
            serviceName = "Reality Defender",
            isDeepFake = false,
            confidence = 0.0,
            details = "Analysis timeout",
            scanTime = System.currentTimeMillis(),
            error = true
        )
    }

    private fun parseResult(json: JSONObject): ScanResult {
        // Get ensemble results (recommended by Reality Defender)
        val ensembleResults = json.optJSONObject("results")?.optJSONObject("ensemble")

        val isDeepFake = when (ensembleResults?.optString("verdict")) {
            "MANIPULATED" -> true
            "AUTHENTIC" -> false
            else -> {
                // Fallback to score-based detection
                val score = ensembleResults?.optDouble("score", 0.0) ?: 0.0
                score > 0.5
            }
        }

        val confidence = ensembleResults?.optDouble("score", 0.0) ?: 0.0

        // Build details from model results
        val modelDetails = StringBuilder()
        json.optJSONObject("results")?.let { results ->
            results.keys().forEach { modelName ->
                if (modelName != "ensemble") {
                    val modelResult = results.optJSONObject(modelName)
                    val modelScore = modelResult?.optDouble("score", 0.0) ?: 0.0
                    val modelVerdict = modelResult?.optString("verdict", "UNKNOWN") ?: "UNKNOWN"
                    modelDetails.append("$modelName: $modelVerdict (${(modelScore * 100).toInt()}%)\n")
                }
            }
        }

        return ScanResult(
            serviceName = "Reality Defender",
            isDeepFake = isDeepFake,
            confidence = confidence,
            details = modelDetails.toString().trim(),
            scanTime = System.currentTimeMillis(),
            rawResponse = json.toString()
        )
    }

    private fun getMimeType(mediaType: MediaType): String {
        return when (mediaType) {
            MediaType.IMAGE -> "image/jpeg"
            MediaType.VIDEO -> "video/mp4"
            MediaType.AUDIO -> "audio/mpeg"
        }
    }
}