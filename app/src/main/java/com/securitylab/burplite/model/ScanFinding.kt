package com.securitylab.burplite.model

enum class Severity { INFO, LOW, MEDIUM, HIGH }

data class ScanFinding(
    val severity: Severity,
    val title: String,
    val detail: String,
    val evidence: String = ""
)
