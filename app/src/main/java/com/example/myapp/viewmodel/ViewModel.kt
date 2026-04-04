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
    var showHistoryMessage by mutableStateOf(false) // New State
    var finalResult by mutableStateOf<DeepFakeResult?>(null)
    var errorMessage by mutableStateOf<String?>(null)

    fun checkDeepFake(contentResolver: ContentResolver, mediaUri: Uri, mediaType: MediaType) {
        viewModelScope.launch {
            isScanning = true
            errorMessage = null
            showHistoryMessage = false
            scanProgress = 10

            // 1. START THE DETECTION (The Upload)
            val startResult = serverApi.startDetection(contentResolver, mediaUri, mediaType)

            startResult.fold(
                onSuccess = { jobId ->
                    // SUCCESS: The server has the file and gave us a Job ID
                    scanProgress = 100
                    isScanning = false // STOP the loading spinner now!
                    showHistoryMessage = true // This will show your "Check History" UI

                    // OPTIONAL: If you still want to poll in the background
                    // without blocking the UI spinner, launch a NEW coroutine:
                    /*
                    viewModelScope.launch {
                        pollInBackground(jobId)
                    }
                    */
                },
                onFailure = {
                    errorMessage = "Upload Error: ${it.message}"
                    isScanning = false
                }
            )
        }
    }

    // Move the polling to a separate function if you want to keep watching it
    private suspend fun pollInBackground(jobId: String) {
        val result = serverApi.pollForResults(jobId)
        result.onSuccess { finalResult = it }
    }

    fun clearResults() {
        finalResult = null
        errorMessage = null
        scanProgress = 0
        showHistoryMessage = false
    }
}