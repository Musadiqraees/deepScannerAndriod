package com.example.myapp.data.model // <--- Check this package name!

data class JobHistoryItem(
    val id: String,
    val status: String,
    val result: String?,
    val confidence: Double?,
    val thumbnailPath: String?,
    val createdAt: String
)