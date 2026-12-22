package dev.zumhub.netbench.data

import kotlinx.serialization.Serializable

@Serializable
data class SavedTarget(
    val name: String,
    val url: String
)

@Serializable
data class RunSummary(
    val id: Long,
    val startedAtEpochMs: Long,
    val url: String,
    val method: String,
    val durationSec: Int,
    val concurrency: Int,
    val rateCapRps: Int,
    val total: Long,
    val ok: Long,
    val failed: Long,
    val bytes: Long,
    val p50Ms: Long,
    val p95Ms: Long,
    val p99Ms: Long,
    val achievedRps: Double,
    val throughputMbps: Double
)
