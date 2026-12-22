@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.zumhub.netbench.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zumhub.netbench.BenchViewModel
import dev.zumhub.netbench.data.RunSummary
import dev.zumhub.netbench.engine.LiveStats
import dev.zumhub.netbench.engine.RunState
import dev.zumhub.netbench.engine.TestConfig
import java.util.Locale
import kotlin.math.roundToInt

private fun fmt(v: Double, digits: Int = 1): String =
    String.format(Locale.US, "%.${digits}f", v)

private fun hostOf(url: String): String =
    runCatching { java.net.URI(url).host ?: url }.getOrDefault(url)

@Composable
fun NetBenchApp(vm: BenchViewModel) {
    var dark by rememberSaveable { mutableStateOf(true) }
    var tab by rememberSaveable { mutableStateOf(0) }

    NetBenchTheme(darkTheme = dark) {
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "NetBench",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "rate-capped HTTP load tester",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { dark = !dark }) {
                            Icon(
                                if (dark) Icons.Default.LightMode else Icons.Default.DarkMode,
                                contentDescription = "Toggle theme",
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        icon = { Icon(Icons.Default.Speed, contentDescription = null) },
                        label = { Text("Run") }
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        icon = { Icon(Icons.Default.History, contentDescription = null) },
                        label = { Text("History") }
                    )
                }
            }
        ) { padding ->
            when (tab) {
                0 -> RunScreen(vm, Modifier.padding(padding))
                1 -> HistoryScreen(vm, Modifier.padding(padding))
            }
        }
    }
}

@Composable
private fun RunScreen(vm: BenchViewModel, modifier: Modifier = Modifier) {
    var url by rememberSaveable { mutableStateOf("") }
    var method by rememberSaveable { mutableStateOf("GET") }
    var concurrency by rememberSaveable { mutableStateOf(4f) }
    var rate by rememberSaveable { mutableStateOf(20f) }
    var duration by rememberSaveable { mutableStateOf(30f) }
    var timeout by rememberSaveable { mutableStateOf(3000f) }

    var menuOpen by remember { mutableStateOf(false) }
    var showSave by remember { mutableStateOf(false) }
    var saveName by remember { mutableStateOf("") }

    val targets by vm.targets.collectAsStateWithLifecycle()
    val runState by vm.engine.state.collectAsStateWithLifecycle()
    val running = runState is RunState.Running

    val config = TestConfig(
        url = url,
        method = method,
        concurrency = concurrency.roundToInt(),
        durationSec = duration.roundToInt(),
        rateCapRps = rate.roundToInt(),
        timeoutMs = timeout.roundToInt()
    )
    val validationError = remember(config) { config.validate() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Row(
                Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "Point this at endpoints you own or are authorized to test. " +
                        "Hard caps: 16 workers, 100 rps, 120 s. Foreground only.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }

        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Target",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !running,
                    label = { Text("https://your-server.dev/health") },
                    placeholder = { Text("https://api.yourserver.dev/health") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    isError = url.isNotBlank() && validationError != null,
                    supportingText = {
                        if (url.isNotBlank() && validationError != null) {
                            Text(validationError!!)
                        }
                    }
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val methods = listOf("GET", "HEAD")
                    SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                        methods.forEachIndexed { i, m ->
                            SegmentedButton(
                                selected = method == m,
                                onClick = { if (!running) method = m },
                                shape = SegmentedButtonDefaults.itemShape(i, methods.size)
                            ) { Text(m) }
                        }
                    }
                    IconButton(
                        onClick = { showSave = true },
                        enabled = url.isNotBlank() && validationError == null
                    ) {
                        Icon(
                            Icons.Default.Save,
                            contentDescription = "Save target",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Box {
                        OutlinedButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.ExpandMore, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Saved (${targets.size})")
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false }
                        ) {
                            if (targets.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("No saved targets yet") },
                                    onClick = { menuOpen = false }
                                )
                            }
                            targets.forEach { t ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                t.name,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                            Text(
                                                t.url,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    },
                                    trailingIcon = {
                                        IconButton(onClick = { vm.removeTarget(t.url) }) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "Delete target",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    },
                                    onClick = {
                                        url = t.url
                                        menuOpen = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "Load profile",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                LabeledSlider(
                    label = "Workers",
                    value = concurrency,
                    valueText = "${concurrency.roundToInt()}",
                    range = 1f..16f,
                    steps = 14,
                    enabled = !running,
                    onChange = { concurrency = it }
                )
                LabeledSlider(
                    label = "Rate cap",
                    value = rate,
                    valueText = "${rate.roundToInt()} rps",
                    range = 1f..100f,
                    steps = 98,
                    enabled = !running,
                    onChange = { rate = it }
                )
                LabeledSlider(
                    label = "Duration",
                    value = duration,
                    valueText = "${duration.roundToInt()} s",
                    range = 5f..120f,
                    steps = 114,
                    enabled = !running,
                    onChange = { duration = it }
                )
                LabeledSlider(
                    label = "Timeout",
                    value = timeout,
                    valueText = "${timeout.roundToInt()} ms",
                    range = 500f..10000f,
                    steps = 18,
                    enabled = !running,
                    onChange = { timeout = it }
                )
            }
        }

        if (running) {
            Button(
                onClick = { vm.engine.stop() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.Default.Stop, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Stop test", fontWeight = FontWeight.SemiBold)
            }
        } else {
            Button(
                onClick = { vm.engine.start(config) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                enabled = validationError == null,
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Start test", fontWeight = FontWeight.SemiBold)
            }
        }

        when (val s = runState) {
            is RunState.Running -> LivePanel(
                stats = s.stats,
                durationSec = config.durationSec,
                target = config.url
            )
            is RunState.Finished -> SummaryCard(s.summary)
            is RunState.Error -> Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Text(
                    s.message,
                    Modifier.padding(14.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            RunState.Idle -> Unit
        }

        Text(
            "GET/HEAD only · no background mode · no auto-trigger · " +
                "response bodies counted up to 8 MB each",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
    }

    if (showSave) {
        AlertDialog(
            onDismissRequest = { showSave = false },
            title = { Text("Save target") },
            text = {
                OutlinedTextField(
                    value = saveName,
                    onValueChange = { saveName = it },
                    singleLine = true,
                    label = { Text("Name") },
                    placeholder = { Text("Staging health check") }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.addTarget(saveName, url)
                        saveName = ""
                        showSave = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSave = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    valueText: String,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    enabled: Boolean,
    onChange: (Float) -> Unit
) {
    Column {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    valueText,
                    Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.Monospace
                    ),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            enabled = enabled
        )
    }
}

@Composable
private fun LivePanel(stats: LiveStats, durationSec: Int, target: String) {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val dotAlpha by pulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "dotAlpha"
    )
    val progress = (stats.elapsedSec / durationSec).coerceIn(0.0, 1.0).toFloat()

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .then(
                            Modifier.padding(0.dp)
                        )
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(
                            color = Color(0xFF3DDC97).copy(alpha = dotAlpha)
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    "LIVE · ${hostOf(target)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "${stats.elapsedSec.toInt()} / $durationSec s",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.Monospace
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatCell(
                    label = "req/s",
                    value = fmt(stats.rps),
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                StatCell(
                    label = "OK",
                    value = "${stats.ok}",
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                StatCell(
                    label = "ERR",
                    value = "${stats.failed}",
                    accent = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
                StatCell(
                    label = "Mb/s",
                    value = fmt(stats.mbps),
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LatencyChip("p50", stats.p50)
                LatencyChip("p95", stats.p95)
                LatencyChip("p99", stats.p99)
            }
            HistogramChart(
                values = stats.histogram,
                minMs = stats.minMs,
                maxMs = stats.maxMs
            )
        }
    }
}

@Composable
private fun StatCell(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = FontFamily.Monospace
                ),
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LatencyChip(name: String, ms: Long) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Text(
            "$name  ${ms}ms",
            Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = FontFamily.Monospace
            ),
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

@Composable
private fun HistogramChart(values: List<Int>, minMs: Long, maxMs: Long) {
    val barBrush = Brush.verticalGradient(
        listOf(
            MaterialTheme.colorScheme.secondary,
            MaterialTheme.colorScheme.primary
        )
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(120.dp)
        ) {
            val n = values.size.coerceAtLeast(1)
            val maxV = (values.maxOrNull() ?: 0).coerceAtLeast(1)
            val gap = 4.dp.toPx()
            val w = (size.width - gap * (n - 1)) / n
            val r = CornerRadius(4.dp.toPx())
            values.forEachIndexed { i, v ->
                val x = i * (w + gap)
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(x, 0f),
                    size = Size(w, size.height),
                    cornerRadius = r
                )
                val h = (v.toFloat() / maxV) * size.height
                if (h > 0f) {
                    drawRoundRect(
                        brush = barBrush,
                        topLeft = Offset(x, size.height - h),
                        size = Size(w, h),
                        cornerRadius = r
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "${minMs} ms",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "latency distribution",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "${maxMs} ms",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SummaryCard(s: RunSummary) {
    val errPct = if (s.total > 0) s.failed.toDouble() / s.total else 0.0
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "Run complete · saved to history",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.secondary
            )
            Text(
                "${s.method} ${s.url}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatCell(
                    label = "requests",
                    value = "${s.total}",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                StatCell(
                    label = "req/s",
                    value = fmt(s.achievedRps),
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                StatCell(
                    label = "errors",
                    value = fmt(errPct * 100) + "%",
                    accent = if (errPct < 0.01) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LatencyChip("p50", s.p50Ms)
                LatencyChip("p95", s.p95Ms)
                LatencyChip("p99", s.p99Ms)
            }
            Text(
                "${fmt(s.throughputMbps)} Mb/s · ${fmt(s.bytes / 1048576.0)} MiB received · " +
                    "${s.concurrency} workers · cap ${s.rateCapRps} rps",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HistoryScreen(vm: BenchViewModel, modifier: Modifier = Modifier) {
    val history by vm.history.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Run history (${history.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (history.isNotEmpty()) {
                TextButton(onClick = { confirmClear = true }) {
                    Text("Clear all", color = MaterialTheme.colorScheme.error)
                }
            }
        }
        if (history.isEmpty()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Default.History,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.outline
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "No runs yet",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Finished tests land here automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 16.dp,
                    vertical = 8.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(history, key = { it.id }) { run ->
                    HistoryRow(run, onDelete = { vm.deleteRun(run.id) })
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear history?") },
            text = { Text("All saved run summaries will be removed.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.clearHistory()
                        confirmClear = false
                    }
                ) { Text("Clear", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun HistoryRow(run: RunSummary, onDelete: () -> Unit) {
    val errPct = if (run.total > 0) run.failed.toDouble() / run.total else 0.0
    val errColor = when {
        errPct < 0.01 -> MaterialTheme.colorScheme.secondary
        errPct < 0.05 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.error
    }
    val date = android.text.format.DateFormat.format(
        "MMM d, HH:mm",
        java.util.Date(run.startedAtEpochMs)
    ).toString()

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    hostOf(run.url),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "$date · ${run.method} · ${run.durationSec}s · ${run.concurrency}w",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${fmt(run.achievedRps)} rps",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "p95 ${run.p95Ms}ms",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "${fmt(errPct * 100)}% err",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        color = errColor
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Delete run",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
