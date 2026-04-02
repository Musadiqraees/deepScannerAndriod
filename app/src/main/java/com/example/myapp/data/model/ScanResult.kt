package com.example.myapp.data.model

enum class MediaType {
    IMAGE, VIDEO, AUDIO
}

enum class Verdict {
    AUTHENTIC,
    LIKELY_FAKE,
    DEFINITELY_FAKE
}

data class ScanResult(
    val serviceName: String,
    val isDeepFake: Boolean,
    val confidence: Double,
    val details: String,
    val scanTime: Long,
    val rawResponse: String = "",
    val error: Boolean = false
)

data class DeepFakeResult(
    val overallVerdict: Verdict,
    val individualResults: List<ScanResult>,
    val consensusScore: Double,
    val scanTimestamp: Long
)