package com.example.myapp.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapp.data.model.JobHistoryItem
import com.example.myapp.data.remote.ServerApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class HistoryViewModel : ViewModel() {
    private val serverApi = ServerApi()

    // UI State for the history list
    private val _historyList = MutableStateFlow<List<JobHistoryItem>>(emptyList())
    val historyList: StateFlow<List<JobHistoryItem>> = _historyList.asStateFlow()

    // UI State for loading
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // UI State for errors
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    init {
        refreshHistory()
    }

    fun refreshHistory() {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null

            val result = serverApi.getHistory()

            result.onSuccess { list ->
                _historyList.value = list
            }.onFailure { error ->
                _errorMessage.value = error.message ?: "Failed to load history"
            }

            _isLoading.value = false
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }
}