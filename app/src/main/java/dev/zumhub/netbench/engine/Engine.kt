package dev.zumhub.netbench.engine

import dev.zumhub.netbench.data.RunSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Collections
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

data class TestConfig(
    val url: String,
    val method: String,
    val concurrency: Int,
    val durationSec: Int,
    val rateCapRps: Int,
    val timeoutMs: Int
) {
    fun validate(): String? {
        val parsed = url.trim().toHttpUrlOrNull()
            ?: return "Enter a valid http(s) URL"
        if (parsed.scheme != "http" && parsed.scheme != "https")
            return "Only http/https targets are supported"
        if (method != "GET" && method != "HEAD")
            return "Method must be GET or HEAD"
        if (concurrency !in 1..MAX_CONCURRENCY)
            return "Concurrency must be 1..$MAX_CONCURRENCY"
        if (rateCapRps !in 1..MAX_RPS)
            return "Rate cap must be 1..$MAX_RPS rps"
        if (durationSec !in 5..MAX_DURATION_SEC)
            return "Duration must be 5..$MAX_DURATION_SEC s"
        if (timeoutMs !in 500..15000)
            return "Timeout must be 500..15000 ms"
        return null
    }

    companion object {
        // Hard caps by design: this is a load tester for your own endpoints,
        // not a flood tool. Do not raise these into saturation territory.
        const val MAX_CONCURRENCY = 16
        const val MAX_RPS = 100
        const val MAX_DURATION_SEC = 120
        const val MAX_BODY_BYTES = 8L * 1024 * 1024
    }
}

/** Global token-slot scheduler shared by all workers; caps aggregate rps. */
class SlotLimiter(rps: Int, startNs: Long) {
    private val intervalNs = 1_000_000_000L / rps
    private val next = AtomicLong(startNs)

    fun nextSlot(nowNs: Long): Long = next.updateAndGet { prev ->
        // If we stalled more than 1 s behind, skip ahead instead of bursting.
        if (prev < nowNs - 1_000_000_000L) nowNs + intervalNs else prev + intervalNs
    }
}

object Stats {
    fun percentile(sortedAsc: List<Long>, p: Double): Long {
        if (sortedAsc.isEmpty()) return 0L
        val idx = ((sortedAsc.size - 1) * p).roundToInt()
            .coerceIn(0, sortedAsc.size - 1)
        return sortedAsc[idx]
    }

    fun histogram(values: List<Long>, buckets: Int): List<Int> {
        if (buckets <= 0) return emptyList()
        if (values.isEmpty()) return List(buckets) { 0 }
        val min = values.min()
        val max = values.max()
        val out = IntArray(buckets)
        if (max == min) {
            out[0] = values.size
            return out.toList()
        }
        val span = (max - min).toDouble()
        for (v in values) {
            val i = (((v - min) / span) * (buckets - 1)).toInt()
                .coerceIn(0, buckets - 1)
            out[i]++
        }
        return out.toList()
    }
}

data class LiveStats(
    val elapsedSec: Double,
    val total: Long,
    val ok: Long,
    val failed: Long,
    val bytes: Long,
    val rps: Double,
    val mbps: Double,
    val p50: Long,
    val p95: Long,
    val p99: Long,
    val minMs: Long,
    val maxMs: Long,
    val histogram: List<Int>
) {
    companion object {
        val EMPTY = LiveStats(
            0.0, 0, 0, 0, 0, 0.0, 0.0, 0, 0, 0, 0, 0, List(24) { 0 }
        )
    }
}

sealed interface RunState {
    data object Idle : RunState
    data class Running(val stats: LiveStats) : RunState
    data class Finished(val summary: RunSummary) : RunState
    data class Error(val message: String) : RunState
}

class LoadEngine(
    private val scope: CoroutineScope,
    private val onFinished: (RunSummary) -> Unit
) {
    private val _state = MutableStateFlow<RunState>(RunState.Idle)
    val state: StateFlow<RunState> = _state.asStateFlow()

    private var runJob: Job? = null

    fun start(config: TestConfig) {
        if (runJob?.isActive == true) return
        val err = config.validate()
        if (err != null) {
            _state.value = RunState.Error(err)
            return
        }
        val client = OkHttpClient.Builder()
            .connectTimeout(config.timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(config.timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .writeTimeout(config.timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .callTimeout(config.timeoutMs * 2L, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .connectionPool(ConnectionPool(config.concurrency, 30, TimeUnit.SECONDS))
            .build()
        runJob = scope.launch { run(config, client) }
    }

    fun stop() {
        runJob?.cancel()
    }

    private suspend fun run(config: TestConfig, client: OkHttpClient) {
        val latencies = Collections.synchronizedList(mutableListOf<Long>())
        val okCount = AtomicLong(0)
        val failCount = AtomicLong(0)
        val byteCount = AtomicLong(0)
        val startNs = System.nanoTime()
        val deadlineNs = startNs + config.durationSec * 1_000_000_000L
        val limiter = SlotLimiter(config.rateCapRps, startNs)
        val startedAt = System.currentTimeMillis()

        fun snapshot(): LiveStats {
            val copy = synchronized(latencies) { latencies.toList() }.sorted()
            val ok = okCount.get()
            val failed = failCount.get()
            val total = ok + failed
            val elapsed = ((System.nanoTime() - startNs) / 1_000_000_000.0)
                .coerceAtLeast(0.001)
            val bytes = byteCount.get()
            return LiveStats(
                elapsedSec = elapsed,
                total = total,
                ok = ok,
                failed = failed,
                bytes = bytes,
                rps = total / elapsed,
                mbps = bytes * 8.0 / elapsed / 1_000_000.0,
                p50 = Stats.percentile(copy, 0.50),
                p95 = Stats.percentile(copy, 0.95),
                p99 = Stats.percentile(copy, 0.99),
                minMs = copy.firstOrNull() ?: 0L,
                maxMs = copy.lastOrNull() ?: 0L,
                histogram = Stats.histogram(copy, 24)
            )
        }

        _state.value = RunState.Running(LiveStats.EMPTY)

        try {
            coroutineScope {
                val ticker = launch {
                    while (isActive) {
                        delay(500)
                        _state.value = RunState.Running(snapshot())
                    }
                }
                try {
                    coroutineScope {
                        repeat(config.concurrency) {
                            launch(Dispatchers.IO) {
                                val request = Request.Builder()
                                    .url(config.url.trim())
                                    .method(config.method, null)
                                    .header("User-Agent", "NetBench/1.0")
                                    .header("Cache-Control", "no-cache")
                                    .build()
                                while (isActive && System.nanoTime() < deadlineNs) {
                                    val slot = limiter.nextSlot(System.nanoTime())
                                    val waitMs = (slot - System.nanoTime()) / 1_000_000
                                    if (waitMs > 0) delay(waitMs)
                                    if (System.nanoTime() >= deadlineNs) break
                                    executeOnce(
                                        client, request,
                                        latencies, okCount, failCount, byteCount
                                    )
                                }
                            }
                        }
                    }
                } finally {
                    ticker.cancel()
                    withContext(NonCancellable) {
                        val s = snapshot()
                        val summary = RunSummary(
                            id = startedAt,
                            startedAtEpochMs = startedAt,
                            url = config.url.trim(),
                            method = config.method,
                            durationSec = config.durationSec,
                            concurrency = config.concurrency,
                            rateCapRps = config.rateCapRps,
                            total = s.total,
                            ok = s.ok,
                            failed = s.failed,
                            bytes = s.bytes,
                            p50Ms = s.p50,
                            p95Ms = s.p95,
                            p99Ms = s.p99,
                            achievedRps = s.rps,
                            throughputMbps = s.mbps
                        )
                        _state.value = RunState.Finished(summary)
                        onFinished(summary)
                        client.connectionPool.evictAll()
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        }
    }

    private fun executeOnce(
        client: OkHttpClient,
        request: Request,
        latencies: MutableList<Long>,
        ok: AtomicLong,
        failed: AtomicLong,
        bytes: AtomicLong
    ) {
        val t0 = System.nanoTime()
        try {
            client.newCall(request).execute().use { resp ->
                var n = 0L
                resp.body?.byteStream()?.use { input ->
                    val buf = ByteArray(8192)
                    // Counted bytes are capped per response; huge bodies are truncated.
                    while (n < TestConfig.MAX_BODY_BYTES) {
                        val r = input.read(buf)
                        if (r == -1) break
                        n += r
                    }
                }
                latencies.add((System.nanoTime() - t0) / 1_000_000)
                bytes.addAndGet(n)
                if (resp.isSuccessful) ok.incrementAndGet() else failed.incrementAndGet()
            }
        } catch (_: IOException) {
            latencies.add((System.nanoTime() - t0) / 1_000_000)
            failed.incrementAndGet()
        }
    }
}
