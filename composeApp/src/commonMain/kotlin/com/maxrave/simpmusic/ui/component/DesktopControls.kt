package com.maxrave.simpmusic.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Canvas
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.StrokeCap
import com.maxrave.simpmusic.ui.theme.LocalIsDarkTheme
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
import org.jetbrains.compose.resources.stringResource
import simpmusic.composeapp.generated.resources.*

internal data class CompanionIdentity(val id: String, val name: String, val version: String, val code: String = "", val online: Boolean = false, val lastAccess: String? = null)
internal data class CompanionAuthorizationState(
    val accepting: Boolean = false,
    val authorized: List<CompanionIdentity> = emptyList(),
    val pending: CompanionIdentity? = null,
    val remainingSeconds: Int = 0,
    val pendingSeconds: Int = 0,
)

// Only public configuration and callbacks are exposed to the UI.
internal data class DesktopControls(
    val gain: Int,
    val enabled: Boolean,
    val port: Int,
    val status: String,
    val previewGain: (Int) -> Unit,
    val setGain: (Int) -> Unit,
    val configure: (Boolean, Int) -> Unit,
    val authorization: CompanionAuthorizationState,
    val openAuthorization: (Boolean) -> Unit,
    val decideAuthorization: (String, Boolean) -> Unit,
    val revokeAuthorization: (String) -> Unit,
    val softwareRendering: Boolean,
    val setSoftwareRendering: (Boolean) -> Unit,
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
        title = stringResource(Res.string.m4rs_gain),
        subtitle = stringResource(Res.string.m4rs_gain_value, "$value%"),
        otherView = {
            Slider(
                value = draft,
                onValueChange = { draft = it.roundToInt().toFloat() },
                onValueChangeFinished = { currentControls.setGain(draft.roundToInt()) },
                valueRange = 1f..100f,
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
                Text(stringResource(Res.string.m4rs_gain_hint))
                TextButton(onClick = reset) { Text(stringResource(Res.string.m4rs_gain_reset)) }
            }
        },
    )
}

private fun countdown(seconds: Int): String =
    "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

@Composable
private fun RevokeIcon(onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.error
    val description = stringResource(Res.string.m4rs_revoke_access)
    IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = description }) {
        Canvas(Modifier.width(24.dp).height(24.dp)) {
            val w = size.width
            val h = size.height
            val stroke = 1.7.dp.toPx()
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
                drawLine(color, Offset(w*x1,h*y1), Offset(w*x2,h*y2), strokeWidth=stroke, cap=StrokeCap.Round)
            line(.16f,.25f,.84f,.25f)
            line(.38f,.25f,.38f,.12f); line(.38f,.12f,.62f,.12f); line(.62f,.12f,.62f,.25f)
            line(.25f,.25f,.31f,.86f); line(.31f,.86f,.69f,.86f); line(.69f,.86f,.75f,.25f)
            line(.43f,.40f,.43f,.72f); line(.57f,.40f,.57f,.72f)
        }
    }
}

@Composable
internal fun DesktopCompanionSettings(controls: DesktopControls) {
    var editing by remember { mutableStateOf(false) }
    var portText by remember { mutableStateOf("") }
    var revokeId by remember { mutableStateOf<String?>(null) }
    var authError by remember { mutableStateOf(false) }
    SettingGroup(title = stringResource(Res.string.m4rs_api)) {
        SettingItem(
            title = stringResource(Res.string.m4rs_enable),
            subtitle = stringResource(Res.string.m4rs_enable_desc),
            switch = controls.enabled to { controls.configure(it, controls.port) },
        )
        SettingItem(
            title = stringResource(Res.string.m4rs_port),
            subtitle = "127.0.0.1:${controls.port}",
            onClick = { portText = controls.port.toString(); editing = true },
        )
        val statusColor = when {
            controls.status == "Running" -> if (LocalIsDarkTheme.current) Color(0xFF4ADE80) else Color(0xFF16763C)
            controls.status.startsWith("Error") -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        val statusLabel = when (controls.status) {
            "Running" -> stringResource(Res.string.m4rs_running)
            "Stopped" -> stringResource(Res.string.m4rs_stopped)
            "Error: unable to start server" -> stringResource(Res.string.m4rs_error_start)
            "Error: unable to save settings" -> stringResource(Res.string.m4rs_error_save)
            else -> stringResource(Res.string.m4rs_error)
        }
        SettingItem(title = stringResource(Res.string.m4rs_server), subtitle = statusLabel, subtitleColor = statusColor)
        SettingItem(
            title = stringResource(Res.string.m4rs_authorization),
            subtitle = if (controls.authorization.accepting) stringResource(Res.string.m4rs_accepting, countdown(controls.authorization.remainingSeconds)) else stringResource(Res.string.m4rs_auto_close),
            isEnable = controls.status == "Running",
            switch = controls.authorization.accepting to controls.openAuthorization,
            otherView = if (controls.authorization.accepting) ({
                LinearProgressIndicator(progress = { controls.authorization.remainingSeconds / 300f }, modifier = Modifier.fillMaxWidth())
            }) else null,
        )
        controls.authorization.pending?.let { request ->
            SettingItem(title = stringResource(Res.string.m4rs_pending), subtitle = "${request.name} · ${request.id} · ${request.version}",
                otherView = {
                    Column {
                        Text(stringResource(Res.string.m4rs_code), style = MaterialTheme.typography.labelMedium)
                        Text(request.code, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(stringResource(Res.string.m4rs_remaining, countdown(controls.authorization.pendingSeconds)), style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        TextButton(onClick = { runCatching { controls.decideAuthorization(request.code, false) }.onFailure { authError = true } }) { Text(stringResource(Res.string.m4rs_deny)) }
                        TextButton(onClick = { runCatching { controls.decideAuthorization(request.code, true) }.onFailure { authError = true } }) { Text(stringResource(Res.string.m4rs_approve)) }
                        }
                    }
                })
        }
        SettingItem(title = stringResource(Res.string.m4rs_authorized), subtitle = if (controls.authorization.authorized.isEmpty()) stringResource(Res.string.m4rs_empty) else stringResource(Res.string.m4rs_count, controls.authorization.authorized.size))
        controls.authorization.authorized.forEach { companion ->
            key(companion.id) {
                SettingItem(title = companion.name, subtitle = "${companion.id} · v${companion.version}", otherView = {
                    val online = companion.online && controls.status == "Running"
                    Text(if (online) stringResource(Res.string.m4rs_online) else stringResource(Res.string.m4rs_offline), color = if (online) statusColor else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    Text(companion.lastAccess?.let { stringResource(Res.string.m4rs_last_seen, it) } ?: stringResource(Res.string.m4rs_never_seen), style = MaterialTheme.typography.bodySmall)
                }, trailingContent = {
                    RevokeIcon { revokeId = companion.id }
                })
            }
        }
        if (controls.enabled && controls.status.startsWith("Error")) {
            SettingItem(title = stringResource(Res.string.m4rs_retry), subtitle = stringResource(Res.string.m4rs_retry_desc), onClick = { controls.configure(true, controls.port) })
        }
    }
    revokeId?.let { id ->
        AlertDialog(onDismissRequest = { revokeId = null }, title = { Text(stringResource(Res.string.m4rs_revoke_title)) },
            text = { Text((controls.authorization.authorized.firstOrNull { it.id == id }?.name ?: id) + "\n" + stringResource(Res.string.m4rs_revoke_desc)) },
            confirmButton = { TextButton(onClick = { runCatching { controls.revokeAuthorization(id) }.onFailure { authError = true }; revokeId = null }) { Text(stringResource(Res.string.m4rs_revoke)) } },
            dismissButton = { TextButton(onClick = { revokeId = null }) { Text(stringResource(Res.string.m4rs_cancel)) } })
    }
    if (authError) {
        AlertDialog(onDismissRequest = { authError = false }, title = { Text(stringResource(Res.string.m4rs_auth_error)) },
            text = { Text(stringResource(Res.string.m4rs_auth_error_desc)) },
            confirmButton = { TextButton(onClick = { authError = false }) { Text(stringResource(Res.string.m4rs_ok)) } })
    }
    if (editing) {
        val valid = portText.toIntOrNull()?.let { it in 1024..65535 } == true
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(stringResource(Res.string.m4rs_port)) },
            text = {
                OutlinedTextField(
                    value = portText,
                    onValueChange = { if (it.length <= 5 && it.all { c -> c in '0'..'9' }) portText = it },
                    label = { Text(stringResource(Res.string.m4rs_port_label)) },
                    singleLine = true,
                    isError = !valid,
                )
            },
            confirmButton = { TextButton(enabled = valid, onClick = {
                controls.configure(controls.enabled, portText.toInt())
                editing = false
            }) { Text(stringResource(Res.string.m4rs_save)) } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text(stringResource(Res.string.m4rs_cancel)) } },
        )
    }
}
