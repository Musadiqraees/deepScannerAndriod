package com.example.myapp.data.remote

import android.net.Uri
import com.example.myapp.data.model.DeepFakeResult
import com.example.myapp.data.model.MediaType
import com.example.myapp.data.model.ScanResult
import com.example.myapp.data.model.Verdict
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class ServerApi {

    // Your FastAPI server URL
    private val baseUrl = "http://192.168.2.40:8000"

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    /**
     * POST /detect - Upload media for analysis
     * Returns: {"job_id": "string"}
     */
    suspend fun startDetection(
        mediaUri: Uri,
        mediaType: MediaType
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val file = File(mediaUri.path ?: return@withContext Result.failure(
                IllegalArgumentException("Invalid URI")
            ))

            // Build multipart request
            val requestBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "file",
                    file.name,
                    file.asRequestBody(getMimeType(mediaType))
                )
                .build()

            val request = Request.Builder()
                .url("$baseUrl/detect")
                .post(requestBody)
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string()

            if (!response.isSuccessful) {
                // Parse error if available
                val errorMsg = try {
                    val errorJson = JSONObject(responseBody ?: "{}")
                    errorJson.optString("detail", "Unknown error")
                } catch (e: Exception) {
                    "Server error: ${response.code}"
                }
                return@withContext Result.failure(IOException(errorMsg))
            }

            // Parse job_id from response
            val json = JSONObject(responseBody ?: "{}")
            val jobId = json.optString("job_id")

            if (jobId.isEmpty()) {
                return@withContext Result.failure(IOException("No job_id in response"))
            }

            Result.success(jobId)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * GET /status/{job_id} - Poll for results
     * Returns status and results when complete
     */
    suspend fun getStatus(jobId: String): Result<DetectionStatus> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$baseUrl/status/$jobId")
                .get()
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string()

            if (!response.isSuccessful) {
                val errorMsg = try {
                    val errorJson = JSONObject(responseBody ?: "{}")
                    errorJson.optString("detail", "Unknown error")
                } catch (e: Exception) {
                    "Server error: ${response.code}"
                }
                return@withContext Result.failure(IOException(errorMsg))
            }

            val json = JSONObject(responseBody ?: "{}")
            val status = DetectionStatus.fromJson(json)

            Result.success(status)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Poll until complete or failed
     */
    suspend fun pollForResults(
        jobId: String,
        maxAttempts: Int = 60,
        intervalMs: Long = 2000
    ): Result<DeepFakeResult> = withContext(Dispatchers.IO) {

        repeat(maxAttempts) { attempt ->
            val statusResult = getStatus(jobId)

            statusResult.fold(
                onSuccess = { status ->
                    when (status.state) {
                        "completed" -> {
                            // Parse final results
                            val result = parseDetectionResult(status)
                            return@withContext Result.success(result)
                        }
                        "failed" -> {
                            return@withContext Result.failure(
                                IOException(status.error ?: "Analysis failed")
                            )
                        }
                        "processing", "pending" -> {
                            // Continue polling
                            delay(intervalMs)
                        }
                        else -> {
                            delay(intervalMs)
                        }
                    }
                },
                onFailure = { error ->
                    return@withContext Result.failure(error)
                }
            )
        }

        Result.failure(IOException("Polling timeout after ${maxAttempts * intervalMs / 1000} seconds"))
    }

    private fun parseDetectionResult(status: DetectionStatus): DeepFakeResult {
        // Parse results from your server's response format
        // Adjust based on your actual response structure

        val results = status.results?.optJSONArray("results")
        val scanResults = mutableListOf<ScanResult>()

        results?.let { array ->
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue

                scanResults.add(
                    ScanResult(
                        serviceName = item.optString("detector", "Unknown"),
                        isDeepFake = item.optBoolean("is_fake", false),
                        confidence = item.optDouble("confidence", 0.0),
                        details = item.optString("details", ""),
                        scanTime = System.currentTimeMillis(),
                        error = item.optBoolean("error", false)
                    )
                )
            }
        }

        // Determine verdict based on results
        val fakeCount = scanResults.count { it.isDeepFake }
        val total = scanResults.size.coerceAtLeast(1)
        val fakeRatio = fakeCount.toDouble() / total

        val verdict = when {
            fakeRatio >= 0.7 -> Verdict.DEFINITELY_FAKE
            fakeRatio >= 0.4 -> Verdict.LIKELY_FAKE
            else -> Verdict.AUTHENTIC
        }

        val consensusScore = if (scanResults.isNotEmpty()) {
            scanResults.map { it.confidence }.average()
        } else 0.0

        return DeepFakeResult(
            overallVerdict = verdict,
            individualResults = scanResults,
            consensusScore = consensusScore,
            scanTimestamp = System.currentTimeMillis()
        )
    }

    private fun getMimeType(mediaType: MediaType): okhttp3.MediaType? {
        val typeString = when (mediaType) {
            MediaType.IMAGE -> "image/*"
            MediaType.VIDEO -> "video/*"
            MediaType.AUDIO -> "audio/*"
        }
        return typeString.toMediaTypeOrNull()
    }
}

/**
 * Data class representing server status response
 */
data class DetectionStatus(
    val jobId: String,
    val state: String, // "pending", "processing", "completed", "failed"
    val progress: Int?, // 0-100
    val results: JSONObject?,
    val error: String?
) {
    companion object {
        fun fromJson(json: JSONObject): DetectionStatus {
            return DetectionStatus(
                jobId = json.optString("job_id", ""),
                state = json.optString("state", "unknown"),
                progress = json.optInt("progress").takeIf { it > 0 },
                results = json.optJSONObject("results"),
                error = json.optString("error").takeIf { it.isNotEmpty() }
            )
        }
    }
}