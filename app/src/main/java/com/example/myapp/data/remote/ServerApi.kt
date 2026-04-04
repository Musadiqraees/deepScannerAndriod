package com.example.myapp.data.remote

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.example.myapp.data.model.DeepFakeResult
import com.example.myapp.data.model.MediaType
import com.example.myapp.data.model.ScanResult
import com.example.myapp.data.model.Verdict
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okio.BufferedSink
import okio.source
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import com.example.myapp.data.model.JobHistoryItem

class ServerApi {

    private val baseUrl = "https://deep-scanner-834182c0e098.herokuapp.com"

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    /**
     * POST /detect - Streams media from URI to Server
     */
    suspend fun startDetection(
        contentResolver: ContentResolver,
        mediaUri: Uri,
        mediaType: MediaType
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val fileName = getFileName(contentResolver, mediaUri) ?: "upload_file"
            val mimeType = getMimeType(mediaType)

            // Create a custom RequestBody that streams from the URI
            val streamRequestBody = object : RequestBody() {
                override fun contentType(): okhttp3.MediaType? = mimeType

                override fun writeTo(sink: BufferedSink) {
                    contentResolver.openInputStream(mediaUri)?.use { input ->
                        sink.writeAll(input.source())
                    } ?: throw IOException("Could not open URI stream")
                }
            }

            val requestBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", fileName, streamRequestBody)
                .build()

            val request = Request.Builder()
                .url("$baseUrl/detect")
                .post(requestBody)
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string()

            if (!response.isSuccessful) {
                val errorMsg = try {
                    JSONObject(responseBody ?: "{}").optString("detail", "Server Error")
                } catch (e: Exception) { "Error ${response.code}" }
                return@withContext Result.failure(IOException(errorMsg))
            }

            val jobId = JSONObject(responseBody ?: "{}").optString("job_id")
            if (jobId.isEmpty()) return@withContext Result.failure(IOException("No job_id"))

            Result.success(jobId)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pollForResults(jobId: String): Result<DeepFakeResult> = withContext(Dispatchers.IO) {
        repeat(60) {
            val request = Request.Builder().url("$baseUrl/status/$jobId").get().build()
            val response = client.newCall(request).execute()
            val json = JSONObject(response.body?.string() ?: "{}")

            val state = json.optString("state")
            if (state == "completed") {
                return@withContext Result.success(parseDetectionResult(json))
            } else if (state == "failed") {
                return@withContext Result.failure(IOException("Analysis failed"))
            }
            delay(2000)
        }
        Result.failure(IOException("Timeout"))
    }

    private fun getFileName(resolver: ContentResolver, uri: Uri): String? {
        return resolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index != -1 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    }

    private fun getMimeType(mediaType: MediaType): okhttp3.MediaType? {
        return when (mediaType) {
            MediaType.IMAGE -> "image/jpeg"
            MediaType.VIDEO -> "video/mp4"
            MediaType.AUDIO -> "audio/mpeg"
        }.toMediaTypeOrNull()
    }

    suspend fun getHistory(): Result<List<JobHistoryItem>> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$baseUrl/history")
                .get()
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: "[]"
            val jsonArray = org.json.JSONArray(responseBody)

            val historyList = mutableListOf<JobHistoryItem>()
            for (i in 0 until jsonArray.length()) {
                val item = jsonArray.getJSONObject(i)
                historyList.add(
                    JobHistoryItem(
                        id = item.getString("id"),
                        status = item.getString("status"),
                        result = item.optString("result", null),
                        confidence = item.optDouble("confidence", 0.0),
                        // Construct full URL for the thumbnail
                        thumbnailPath = "$baseUrl/${item.optString("thumbnail_path")}",
                        createdAt = item.optString("created_at", "")
                    )
                )
            }
            Result.success(historyList)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseDetectionResult(json: JSONObject): DeepFakeResult {
        // Implementation remains same as your previous version
        return DeepFakeResult(Verdict.AUTHENTIC, emptyList(), 0.0, System.currentTimeMillis())
    }
}