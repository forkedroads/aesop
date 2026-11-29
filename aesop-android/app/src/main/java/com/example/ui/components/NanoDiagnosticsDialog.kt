package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.NanoAvailability
import com.example.ai.NanoDiagnostics

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NanoDiagnosticsDialog(
    diagnostics: NanoDiagnostics?,
    availability: NanoAvailability,
    isDownloadingNano: Boolean,
    selfTestOutput: String?,
    isRunningSelfTest: Boolean,
    onRefresh: () -> Unit,
    onRunSelfTest: () -> Unit,
    onDownloadModel: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var copiedNotice by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gemini Nano Diagnostics") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (diagnostics == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Checking AICore and model tiers...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    DiagnosticRow("Device", "${diagnostics.deviceLabel} (SDK ${diagnostics.androidSdk})")
                    DiagnosticRow("AICore", diagnostics.aicoreVersion)
                    HorizontalDivider()
                    DiagnosticRow("STABLE (636/648)", diagnostics.stableStatus)
                    DiagnosticRow("PREVIEW (647/652)", diagnostics.previewStatus)
                    DiagnosticRow("PREVIEW_FAST (646/653)", diagnostics.previewFastStatus)
                    DiagnosticRow("Default checkStatus()", diagnostics.defaultStatus)
                    DiagnosticRow("Selected tier", diagnostics.activeOptionLabel)

                    if (!diagnostics.lastError.isNullOrBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Last Error",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = diagnostics.lastError,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }

                if (!selfTestOutput.isNullOrBlank() || isRunningSelfTest) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isRunningSelfTest) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            }
                            Text(
                                text = selfTestOutput ?: "Running on-device text self-test...",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            copiedNotice = false
                            onRunSelfTest()
                        },
                        enabled = !isRunningSelfTest,
                        modifier = Modifier.testTag("run_nano_self_test_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Run Text Test")
                    }

                    if (availability is NanoAvailability.Downloadable && !isDownloadingNano) {
                        OutlinedButton(
                            onClick = onDownloadModel,
                            modifier = Modifier.testTag("diag_download_nano_button")
                        ) {
                            Text("Download Model")
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            copiedNotice = false
                            onRefresh()
                        },
                        modifier = Modifier.testTag("diag_refresh_nano_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Refresh")
                    }

                    if (diagnostics != null) {
                        OutlinedButton(
                            onClick = {
                                val report = diagnostics.formatReport(selfTestOutput)
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("Gemini Nano Diagnostics", report))
                                copiedNotice = true
                            },
                            modifier = Modifier.testTag("diag_copy_report_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (copiedNotice) "Copied" else "Copy Report")
                        }
                    }
                }

                Text(
                    text = "Tip: If another app works, it may use ML Kit Image Description or a Preview/Text-only feature while Firebase AI Logic multimodal (648/652) is not downloaded yet or returns error 606. Logcat filter: adb logcat -s PhotoDescriber:* AICore:*",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_nano_diagnostics_button")
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
