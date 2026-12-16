package com.maxrave.simpmusic.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import kotlin.math.roundToInt

// Only public configuration and callbacks are exposed to the UI.
internal data class DesktopControls(
    val gain: Int,
    val enabled: Boolean,
    val port: Int,
    val status: String,
    val setGain: (Int) -> Unit,
    val configure: (Boolean, Int) -> Unit,
)

internal val LocalDesktopControls = compositionLocalOf<DesktopControls?> { null }

@Composable
internal fun DesktopOutputGain(controls: DesktopControls) {
    var draft by remember(controls.gain) { mutableStateOf(controls.gain.toFloat()) }
    SettingItem(
        title = "Output Gain",
        subtitle = "Maximum software output level: ${draft.roundToInt()}%",
        otherView = {
            Slider(
                value = draft,
                onValueChange = { draft = it },
                onValueChangeFinished = { controls.setGain(draft.roundToInt()) },
                valueRange = 1f..100f,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    )
}

@Composable
internal fun DesktopCompanionSettings(controls: DesktopControls) {
    var editing by remember { mutableStateOf(false) }
    var portText by remember { mutableStateOf("") }
    SettingGroup(title = "Companion API") {
        SettingItem(
            title = "Enable Companion API",
            subtitle = "Allow local applications, including Stream Deck, to control playback.",
            switch = controls.enabled to { controls.configure(it, controls.port) },
        )
        SettingItem(
            title = "API Port",
            subtitle = "127.0.0.1:${controls.port}",
            onClick = { portText = controls.port.toString(); editing = true },
        )
        SettingItem(title = "Server Status", subtitle = controls.status)
        if (controls.enabled && controls.status.startsWith("Error")) {
            SettingItem(title = "Retry connection", subtitle = "Restart the local API server", onClick = { controls.configure(true, controls.port) })
        }
    }
    if (editing) {
        val valid = portText.toIntOrNull()?.let { it in 1024..65535 } == true
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("API Port") },
            text = {
                OutlinedTextField(
                    value = portText,
                    onValueChange = { if (it.length <= 5 && it.all { c -> c in '0'..'9' }) portText = it },
                    label = { Text("Port (1024–65535)") },
                    singleLine = true,
                    isError = !valid,
                )
            },
            confirmButton = { TextButton(enabled = valid, onClick = {
                controls.configure(controls.enabled, portText.toInt())
                editing = false
            }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } },
        )
    }
}
