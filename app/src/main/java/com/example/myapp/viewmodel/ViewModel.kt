package com.example.myapp.viewmodel

import android.content.ContentResolver
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapp.data.model.*
import com.example.myapp.data.remote.ServerApi
import kotlinx.coroutines.launch

class DeepFakeViewModel : ViewModel() {
    private val serverApi = ServerApi()

    var isScanning by mutableStateOf(false)
    var scanProgress by mutableStateOf(0)
    var finalResult by mutableStateOf<DeepFakeResult?>(null)
    var errorMessage by mutableStateOf<String?>(null)

    fun checkDeepFake(contentResolver: ContentResolver, mediaUri: Uri, mediaType: MediaType) {
        viewModelScope.launch {
            isScanning = true
            errorMessage = null
            scanProgress = 10

            val startResult = serverApi.startDetection(contentResolver, mediaUri, mediaType)

            startResult.fold(
                onSuccess = { jobId ->
                    scanProgress = 30
                    val result = serverApi.pollForResults(jobId)
                    result.fold(
                        onSuccess = {
                            finalResult = it
                            scanProgress = 100
                        },
                        onFailure = { errorMessage = it.message }
                    )
                },
                onFailure = { errorMessage = "Upload Error: ${it.message}" }
            )
            isScanning = false
        }
    }

    fun clearResults() {
        finalResult = null
        errorMessage = null
        scanProgress = 0
    }
}