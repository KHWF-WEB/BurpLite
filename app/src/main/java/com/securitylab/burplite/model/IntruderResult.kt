package com.securitylab.burplite.model

data class IntruderResult(
    val index: Int,
    val payload: String,
    val statusLine: String,
    val length: Int,
    val elapsedMs: Long,
    val rawRequest: String,
    val rawResponse: String,
    val error: String? = null
)
