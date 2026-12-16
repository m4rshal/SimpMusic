package com.maxrave.simpmusic.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.delay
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
    val previewGain: (Int) -> Unit,
    val setGain: (Int) -> Unit,
    val configure: (Boolean, Int) -> Unit,
)

internal val LocalDesktopControls = compositionLocalOf<DesktopControls?> { null }

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DesktopOutputGain(controls: DesktopControls) {
    var draft by remember { mutableStateOf(controls.gain.toFloat()) }
    val currentControls by rememberUpdatedState(controls)
    val value = draft.roundToInt()
    // Coalesce drag events; final commits always apply the exact selected value.
    LaunchedEffect(Unit) {
        while (true) {
            currentControls.previewGain(draft.roundToInt())
            delay(50)
        }
    }
    val reset: () -> Unit = {
        draft = 25f
        currentControls.setGain(25)
    }
    var resetRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(resetRequest) { if (resetRequest > 0) reset() }
    SettingItem(
        title = "Output Gain",
        subtitle = "Maximum software output level: ${value}%",
        otherView = {
            Slider(
                value = draft,
                onValueChange = { draft = it },
                onValueChangeFinished = { currentControls.setGain(draft.roundToInt()) },
                valueRange = 1f..100f,
                steps = 98,
                modifier = Modifier.fillMaxWidth().pointerInput(Unit) {
                    // Observe the slider's own gestures without consuming events.
                    var lastUp = -1L
                    var lastPosition = Offset.Zero
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val up = waitForUpOrCancellation(pass = PointerEventPass.Initial)
                        if (up != null && (up.position - down.position).getDistance() <= viewConfiguration.touchSlop) {
                            val elapsed = down.uptimeMillis - lastUp
                            if (lastUp >= 0 && elapsed in viewConfiguration.doubleTapMinTimeMillis..viewConfiguration.doubleTapTimeoutMillis &&
                                (down.position - lastPosition).getDistance() <= viewConfiguration.touchSlop * 2) {
                                // Run after Slider's final-pass release handler.
                                awaitPointerEvent(PointerEventPass.Final)
                                resetRequest++
                                lastUp = -1L
                            } else {
                                lastUp = up.uptimeMillis
                                lastPosition = up.position
                            }
                        } else lastUp = -1L
                    }
                },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Double-click the slider to reset to 25%.")
                TextButton(onClick = reset) { Text("Reset to 25%") }
            }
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
