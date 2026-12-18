package dev.mlai.bucket.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.mlai.bucket.core.Diagnostics
import dev.mlai.bucket.core.ReportBuilder
import dev.mlai.bucket.core.RootException
import dev.mlai.bucket.core.RootShell
import dev.mlai.bucket.ui.theme.Amber
import dev.mlai.bucket.ui.theme.Coral
import dev.mlai.bucket.ui.theme.Ink
import dev.mlai.bucket.ui.theme.Lime
import dev.mlai.bucket.ui.theme.Line
import dev.mlai.bucket.ui.theme.Muted
import dev.mlai.bucket.ui.theme.MutedDark
import dev.mlai.bucket.ui.theme.Paper
import dev.mlai.bucket.ui.theme.Surface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val MonoLabel = dev.mlai.bucket.ui.MonoLabelShared
private val MonoSmall = dev.mlai.bucket.ui.MonoSmallShared

@Composable
fun DiagnosticsScreen(onClose: () -> Unit) {
    var diagnostics by remember { mutableStateOf<Diagnostics?>(null) }
    var error by remember { mutableStateOf<Pair<String, String>?>(null) }
    var running by remember { mutableStateOf(false) }
    var selectedFailing by remember { mutableStateOf(setOf<String>()) }
    var copied by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    Column(
        Modifier
            .fillMaxSize()
            .background(Ink)
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close diagnostics", tint = Paper, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(6.dp))
            Text("DIAGNOSTICS", style = MonoLabel, color = Lime)
            Spacer(Modifier.weight(1f))
            if (running) CircularProgressIndicator(color = Lime, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Checks which commands work on this ROM. If something fails, copy the report and attach it to a bug or post it with your ROM name.",
            style = MaterialTheme.typography.bodySmall,
            color = Muted
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    running = true
                    error = null
                    copied = false
                    scope.launch {
                        val outcome = withContext(Dispatchers.IO) { runCatching { dev.mlai.bucket.core.DiagnosticsRunner(RootShell()).run() } }
                        outcome.onSuccess {
                            diagnostics = it
                            selectedFailing = it.probes.filterNot { p -> p.ok }.map { p -> p.label }.toSet()
                        }.onFailure { failure ->
                            if (failure is RootException) error = failure.title to (failure.message ?: "")
                            else error = "Diagnostics failed" to (failure.message ?: "Unknown error")
                        }
                        running = false
                    }
                },
                enabled = !running,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink, disabledContainerColor = Lime.copy(alpha = 0.18f), disabledContentColor = MutedDark)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (diagnostics == null) "Run checks" else "Re-run", style = MaterialTheme.typography.labelLarge)
            }
            diagnostics?.let { diag ->
                OutlinedButton(
                    onClick = {
                        val report = ReportBuilder.build(diag, failing = selectedFailing.toList())
                        clipboard.setText(AnnotatedString(report))
                        copied = true
                    },
                    enabled = !running,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Line)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp), tint = Lime)
                    Spacer(Modifier.width(6.dp))
                    Text(if (copied) "Copied" else "Copy report", color = Lime, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        error?.let { (title, message) ->
            Spacer(Modifier.height(14.dp))
            Surface(color = Coral.copy(alpha = 0.14f), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Coral.copy(alpha = 0.5f))) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Text(title, style = MonoLabel, color = Coral)
                    Spacer(Modifier.height(4.dp))
                    Text(message, style = MaterialTheme.typography.bodySmall, color = Paper)
                }
            }
        }
        diagnostics?.let { diag ->
            Spacer(Modifier.height(16.dp))
            Surface(color = Surface, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, Line)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("DEVICE", style = MonoLabel, color = Muted)
                    Spacer(Modifier.height(8.dp))
                    listOf(
                        "ROM" to "${diag.profile.rom} ${diag.profile.version}".trim(),
                        "Android" to diag.profile.android,
                        "Model" to diag.profile.model,
                        "Root manager" to diag.rootManager
                    ).forEach { (label, value) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                            Text(label, style = MonoSmall, color = Muted, modifier = Modifier.width(110.dp))
                            Text(value.ifBlank { "unknown" }, style = MaterialTheme.typography.bodyMedium, color = Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Surface(color = Surface, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, Line)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("COMMAND CHECKS", style = MonoLabel, color = Muted)
                    Spacer(Modifier.height(8.dp))
                    diag.probes.forEachIndexed { index, probe ->
                        if (index > 0) {
                            HorizontalDivider(color = Line.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 8.dp))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (probe.ok) "PASS" else "FAIL",
                                style = MonoLabel.copy(fontSize = 9.sp()),
                                color = if (probe.ok) Lime else Coral
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(probe.label, style = MaterialTheme.typography.titleSmall, color = Paper)
                                Spacer(Modifier.height(2.dp))
                                Text(probe.purpose, style = MaterialTheme.typography.bodySmall, color = MutedDark)
                            }
                        }
                        if (!probe.ok) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "exit ${probe.code} · ${probe.output.lineSequence().take(2).joinToString(" | ").ifBlank { "no output" }}",
                                style = MonoSmall.copy(fontSize = 9.sp()),
                                color = Amber
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Include this failure in the report?",
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted
                            )
                            Row {
                                TextButton(onClick = { selectedFailing = selectedFailing + probe.label }) {
                                    Text("Yes", color = if (probe.label in selectedFailing) MutedDark else Lime, style = MaterialTheme.typography.labelLarge)
                                }
                                TextButton(onClick = { selectedFailing = selectedFailing - probe.label }) {
                                    Text("No", color = MutedDark, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Surface(color = Surface, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, Line)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("REPORT PREVIEW", style = MonoLabel, color = Muted)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        ReportBuilder.build(diag, failing = selectedFailing.toList()),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = Paper,
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun fontSizeSp(size: Float) = androidx.compose.ui.unit.TextUnit(size, androidx.compose.ui.unit.TextUnitType.Sp)
private fun Int.sp() = fontSizeSp(toFloat())
