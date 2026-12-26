package com.example

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class LogKeeperEntry(
    val timestampMillis: Long,
    val timestampLabel: String,
    val process: String,
    val thread: String,
    val subsystem: String,
    val message: String
)

private val logLinePattern = Regex("^\\[(.+?)] \\[(.+?)] \\[(.+?)] \\[(.+?)] (.*)$")
private val logTimestampParser = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
private val logTimestampDisplay = SimpleDateFormat("HH:mm:ss", Locale.US)

private fun extractCrashTimestamp(line: String): Long {
    val value = line.substringAfter("Timestamp:", "").trim()
    if (value.isBlank()) return 0L
    return try { logTimestampParser.parse(value)?.time ?: 0L } catch (_: Exception) { 0L }
}

internal fun parseLogKeeperEntries(raw: String): List<LogKeeperEntry> {
    val result = ArrayList<LogKeeperEntry>()
    var current: LogKeeperEntry? = null

    fun flush() {
        current?.let(result::add)
        current = null
    }

    raw.lineSequence().forEach { line ->
        if (line.startsWith("[... older log entries truncated")) return@forEach
        val match = logLinePattern.matchEntire(line)
        if (match != null) {
            flush()
            val timestamp = try { logTimestampParser.parse(match.groupValues[1])?.time ?: 0L }
                catch (_: Exception) { 0L }
            current = LogKeeperEntry(
                timestampMillis = timestamp,
                timestampLabel = if (timestamp > 0L) logTimestampDisplay.format(Date(timestamp)) else "Unknown time",
                process = match.groupValues[2],
                thread = match.groupValues[3],
                subsystem = match.groupValues[4],
                message = match.groupValues[5]
            )
        } else if (line.isNotBlank()) {
            if (current == null) {
                current = LogKeeperEntry(
                    timestampMillis = extractCrashTimestamp(line),
                    timestampLabel = "Crash report",
                    process = "",
                    thread = "",
                    subsystem = "Crash Report",
                    message = line
                )
            } else {
                current = current!!.copy(message = current!!.message + "\n" + line)
            }
        }
    }
    flush()
    if (result.isEmpty() && raw.isNotBlank() && !raw.startsWith("No records")) {
        val timestamp = raw.lineSequence().firstOrNull { it.startsWith("Timestamp:") }
            ?.substringAfter("Timestamp:")?.trim()?.let {
                try { logTimestampParser.parse(it)?.time ?: 0L } catch (_: Exception) { 0L }
            } ?: 0L
        result.add(LogKeeperEntry(timestamp, "Crash report", "", "", "Crash Report", raw.trim()))
    }
    return result.asReversed()
}


@Composable
fun LogKeeperEntriesContent(
    raw: String,
    onCopy: (String) -> Unit
) {
    val entries = remember(raw) { parseLogKeeperEntries(raw) }
    var selectedRange by remember { mutableStateOf("All") }
    var selectedSubsystem by remember { mutableStateOf("All") }
    val ranges = listOf("6h", "12h", "24h", "All")
    val subsystems = listOf("All", "Core", "Sidebar", "Reader", "Launcher", "Firewall", "Memory", "NetSpeed", "Floating", "Call Sensor", "Lifecycle", "Process", "LogKeeper", "Errors")

    val cutoff = when (selectedRange) {
        "6h" -> System.currentTimeMillis() - 6L * 60L * 60L * 1000L
        "12h" -> System.currentTimeMillis() - 12L * 60L * 60L * 1000L
        "24h" -> System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        else -> Long.MIN_VALUE
    }
    val filtered = entries.filter { entry ->
        val inRange = selectedRange == "All" || entry.timestampMillis == 0L || entry.timestampMillis >= cutoff
        val subsystem = entry.subsystem.lowercase(Locale.ROOT)
        val matchesSubsystem = when (selectedSubsystem) {
            "All" -> true
            "Errors" -> entry.subsystem.contains("ERROR", true) || entry.message.contains("exception", true) ||
                entry.message.contains("failed", true) || entry.message.contains("crash", true)
            "Floating" -> subsystem.contains("floating") || subsystem.contains("mini")
            "Call Sensor" -> subsystem.contains("call") || subsystem.contains("record")
            else -> subsystem.contains(selectedSubsystem.lowercase(Locale.ROOT))
        }
        inRange && matchesSubsystem
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ranges.forEach { range ->
                FilterChip(
                    selected = selectedRange == range,
                    onClick = { selectedRange = range },
                    label = { Text(range, fontSize = 11.sp) }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            subsystems.forEach { subsystem ->
                FilterChip(
                    selected = selectedSubsystem == subsystem,
                    onClick = { selectedSubsystem = subsystem },
                    label = { Text(subsystem, fontSize = 11.sp) }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 1.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${filtered.size} entries",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 7.dp)
            )
            TextButton(onClick = { onCopy(filtered.joinToString("\n\n") { "[${it.timestampLabel}] [${it.process}] [${it.thread}] [${it.subsystem}] ${it.message}" }) }) {
                Text("Copy", fontSize = 12.sp)
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(filtered) { entry ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(9.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF202936))
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = entry.subsystem,
                                color = Color(0xFF9CCBFF),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(text = entry.timestampLabel, color = Color(0xFFC5D0DE), fontSize = 10.sp)
                        }
                        if (entry.process.isNotBlank()) {
                            Text(
                                text = "${entry.process} • ${entry.thread}",
                                color = Color(0xFFB0BBC9),
                                fontSize = 9.sp,
                                modifier = Modifier.padding(top = 1.dp, bottom = 3.dp)
                            )
                        }
                        SelectionContainer {
                            Text(
                                text = entry.message,
                                color = Color(0xFFF1F4F8),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                lineHeight = 13.sp
                            )
                        }
                    }
                }
            }
            if (filtered.isEmpty()) {
                item {
                    Text(
                        text = "No entries match these filters.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
    }
}
