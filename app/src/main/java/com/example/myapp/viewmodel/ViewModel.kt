package com.example.myapp.viewmodel

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapp.data.model.DeepFakeResult
import com.example.myapp.data.model.MediaType
import com.example.myapp.data.model.ScanResult
import com.example.myapp.data.remote.ServerApi
import kotlinx.coroutines.launch

class DeepFakeViewModel : ViewModel() {

    private val serverApi = ServerApi()

    var scanResults by mutableStateOf<List<ScanResult>>(emptyList())
        private set

    var isScanning by mutableStateOf(false)
        private set

    var finalResult by mutableStateOf<DeepFakeResult?>(null)
        private set

    var errorMessage by mutableStateOf<String?>(null)
        private set

    // Track progress for UI
    var scanProgress by mutableStateOf(0)
        private set

    fun checkDeepFake(mediaUri: Uri, mediaType: MediaType) {
        viewModelScope.launch {
            isScanning = true
            errorMessage = null
            scanProgress = 0

            try {
                // Step 1: Upload and get job_id
                scanProgress = 10
                val startResult = serverApi.startDetection(mediaUri, mediaType)

                startResult.fold(
                    onSuccess = { jobId ->
                        scanProgress = 20

                        // Step 2: Poll for results
                        val result = serverApi.pollForResults(jobId)

                        result.fold(
                            onSuccess = { deepFakeResult ->
                                scanProgress = 100
                                scanResults = deepFakeResult.individualResults
                                finalResult = deepFakeResult
                            },
                            onFailure = { error ->
                                scanProgress = 0
                                errorMessage = "Analysis failed: ${error.message}"
                            }
                        )
                    },
                    onFailure = { error ->
                        scanProgress = 0
                        errorMessage = "Upload failed: ${error.message}"
                    }
                )

            } catch (e: Exception) {
                scanProgress = 0
                errorMessage = "Scan failed: ${e.message}"
            } finally {
                isScanning = false
            }
        }
    }

    fun clearResults() {
        scanResults = emptyList()
        finalResult = null
        errorMessage = null
        scanProgress = 0
    }
}