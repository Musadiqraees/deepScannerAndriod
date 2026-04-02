package com.example.myapp.data.remote

import android.net.Uri
import com.example.myapp.data.model.MediaType
import com.example.myapp.data.model.ScanResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

class MultiAIDeepFakeScanner {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val realityDefender = RealityDefenderScanner()

    suspend fun scanWithAllServices(
        mediaUri: Uri,
        mediaType: MediaType
    ): List<ScanResult> = withContext(Dispatchers.IO) {

        val file = File(mediaUri.path ?: throw IllegalArgumentException("Invalid URI"))

        val deferredResults = listOf(
            // Primary: Reality Defender (most reliable)
            async { realityDefender.scanMedia(mediaUri, mediaType) },

            // Optional: Other services for comparison
            async { scanDeepwareScanner(file, mediaType) },
            async { scanFakeSpotter(file, mediaType) },
            async { scanWeVerify(file, mediaType) },
            async { scanIntelFakeCatcher(file, mediaType) },
            async { scanDeepFakeDetectionIO(file, mediaType) }
        )

        deferredResults.awaitAll()
    }

    // Keep other scanner methods for comparison...
    private fun scanDeepwareScanner(file: File, mediaType: MediaType): ScanResult {
        // Same as before...
        return try {
            val requestBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", file.name, file.asRequestBody(getMediaType(mediaType)))
                .build()

            val request = Request.Builder()
                .url("https://api.deepware.ai/api/v1/scan")
                .header("Authorization", "Bearer ${ApiKeys.DEEPWARE_API_KEY}")
                .post(requestBody)
                .build()

            val response = client.newCall(request).execute()
            val json = JSONObject(response.body?.string() ?: throw Exception("Empty response"))

            ScanResult(
                serviceName = "Deepware Scanner",
                isDeepFake = json.optDouble("deepfake_probability", 0.0) > 0.7,
                confidence = json.optDouble("deepfake_probability", 0.0),
                details = json.optString("analysis_details", "No details"),
                scanTime = System.currentTimeMillis()
            )
        } catch (e: Exception) {
            ScanResult(
                serviceName = "Deepware Scanner",
                isDeepFake = false,
                confidence = 0.0,
                details = "Error: ${e.message}",
                scanTime = System.currentTimeMillis(),
                error = true
            )
        }
    }

    private fun scanFakeSpotter(file: File, mediaType: MediaType): ScanResult {
        // Same implementation as before...
        return try {
            val requestBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("media", file.name, file.asRequestBody(getMediaType(mediaType)))
                .build()

            val request = Request.Builder()
                .url("https://api.fakespotter.com/v2/detect")
                .header("X-API-Key", ApiKeys.FAKESPOTTER_API_KEY)
                .post(requestBody)
                .build()

            val response = client.newCall(request).execute()
            val json = JSONObject(response.body?.string() ?: throw Exception("Empty response"))

            val fakeScore = json.optDouble("fake_score", 0.0)

            ScanResult(
                serviceName = "FakeSpotter",
                isDeepFake = fakeScore > 0.75,
                confidence = fakeScore,
                details = "Manipulation: ${json.optString("manipulation_type", "Unknown")}",
                scanTime = System.currentTimeMillis()
            )
        } catch (e: Exception) {
            ScanResult(
                serviceName = "FakeSpotter",
                isDeepFake = false,
                confidence = 0.0,
                details = "Error: ${e.message}",
                scanTime = System.currentTimeMillis(),
                error = true
            )
        }
    }

    private fun scanWeVerify(file: File, mediaType: MediaType): ScanResult {
        // Same implementation as before...
        return try {
            val requestBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("content", file.name, file.asRequestBody(getMediaType(mediaType)))
                .addFormDataPart("media_type", mediaType.name.lowercase())
                .build()

            val request = Request.Builder()
                .url("https://weverify.eu/api/v1/deepfake-detection")
                .header("Authorization", "Bearer ${ApiKeys.WEVERIFY_API_KEY}")
                .post(requestBody)
                .build()

            val response = client.newCall(request).execute()
            val json = JSONObject(response.body?.string() ?: throw Exception("Empty response"))

            val authenticityScore = json.optDouble("authenticity_score", 0.5)

            ScanResult(
                serviceName = "WeVerify",
                isDeepFake = authenticityScore < 0.3,
                confidence = 1.0 - authenticityScore,
                details = "Authenticity: ${(authenticityScore * 100).toInt()}%",
                scanTime = System.currentTimeMillis()
            )
        } catch (e: Exception) {
            ScanResult(
                serviceName = "WeVerify",
                isDeepFake = false,
                confidence = 0.0,
                details = "Error: ${e.message}",
                scanTime = System.currentTimeMillis(),
                error = true
            )
        }
    }

    private fun scanIntelFakeCatcher(file: File, mediaType: MediaType): ScanResult {
        // Same implementation as before...
        return try {
            val endpoint = when (mediaType) {
                MediaType.IMAGE -> "https://api.fakecatcher.intel.com/v1/image/analyze"
                MediaType.VIDEO -> "https://api.fakecatcher.intel.com/v1/video/analyze"
                MediaType.AUDIO -> "https://api.fakecatcher.intel.com/v1/audio/analyze"
            }

            val requestBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("input", file.name, file.asRequestBody(getMediaType(mediaType)))
                .build()

            val request = Request.Builder()
                .url(endpoint)
                .header("x-api-key", ApiKeys.INTEL_FAKECATCHER_API_KEY)
                .post(requestBody)
                .build()

            val response = client.newCall(request).execute()
            val json = JSONObject(response.body?.string() ?: throw Exception("Empty response"))

            val fakeProbability = json.optDouble("fake_probability", 0.0)

            ScanResult(
                serviceName = "Intel FakeCatcher",
                isDeepFake = fakeProbability > 0.6,
                confidence = fakeProbability,
                details = "BCS: ${json.optString("bcs_score", "N/A")}",
                scanTime = System.currentTimeMillis()
            )
        } catch (e: Exception) {
            ScanResult(
                serviceName = "Intel FakeCatcher",
                isDeepFake = false,
                confidence = 0.0,
                details = "Error: ${e.message}",
                scanTime = System.currentTimeMillis(),
                error = true
            )
        }
    }

    private fun scanDeepFakeDetectionIO(file: File, mediaType: MediaType): ScanResult {
        // Same implementation as before...
        return try {
            val requestBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", file.name, file.asRequestBody(getMediaType(mediaType)))
                .addFormDataPart("model", "ensemble")
                .build()

            val request = Request.Builder()
                .url("https://api.deepfakedetection.io/api/v2/predict")
                .header("Authorization", "Token ${ApiKeys.DEEPFAKEDETECTION_IO_API_KEY}")
                .post(requestBody)
                .build()

            val response = client.newCall(request).execute()
            val json = JSONObject(response.body?.string() ?: throw Exception("Empty response"))

            val prediction = json.optJSONObject("prediction")
            val fakeScore = prediction?.optDouble("fake", 0.0) ?: 0.0
            val realScore = prediction?.optDouble("real", 0.0) ?: 0.0

            ScanResult(
                serviceName = "Deepfake Detection IO",
                isDeepFake = fakeScore > realScore,
                confidence = if (fakeScore > realScore) fakeScore else realScore,
                details = "Fake: ${(fakeScore * 100).toInt()}%, Real: ${(realScore * 100).toInt()}%",
                scanTime = System.currentTimeMillis()
            )
        } catch (e: Exception) {
            ScanResult(
                serviceName = "Deepfake Detection IO",
                isDeepFake = false,
                confidence = 0.0,
                details = "Error: ${e.message}",
                scanTime = System.currentTimeMillis(),
                error = true
            )
        }
    }

    private fun getMediaType(mediaType: MediaType) = when (mediaType) {
        MediaType.IMAGE -> "image/*".toMediaTypeOrNull()
        MediaType.VIDEO -> "video/*".toMediaTypeOrNull()
        MediaType.AUDIO -> "audio/*".toMediaTypeOrNull()
    } ?: "application/octet-stream".toMediaTypeOrNull()
}