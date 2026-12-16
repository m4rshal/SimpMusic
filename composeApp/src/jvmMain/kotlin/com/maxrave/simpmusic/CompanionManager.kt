package com.maxrave.simpmusic

import com.maxrave.simpmusic.viewModel.SharedViewModel
import kotlinx.serialization.json.*
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.SecureRandom
import java.util.Base64
import javax.swing.*

/** Windows-only local discovery; credentials never enter the settings dialog. */
internal class CompanionManager(private val model: SharedViewModel) : AutoCloseable {
    private val dir = Path.of(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "m4rshal", "SimpMusic")
    private val file = dir.resolve("companion.json")
    private val stored = runCatching { Json.parseToJsonElement(Files.readString(file)).jsonObject }.getOrNull()
    private val environmentToken = System.getenv("SIMPMUSIC_COMPANION_TOKEN")?.takeIf { it.length >= 32 && it.none { c -> c.isWhitespace() } }
    private val token = environmentToken ?: stored?.get("token")?.jsonPrimitive?.contentOrNull?.takeIf { it.length >= 32 && it.none { c -> c.isWhitespace() } }
        ?: Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) })
    private var enabled = environmentToken != null || (stored?.get("enabled")?.jsonPrimitive?.booleanOrNull ?: false)
    private var port = System.getenv("SIMPMUSIC_COMPANION_PORT")?.toIntOrNull()?.takeIf { it in 1024..65535 }
        ?: stored?.get("port")?.jsonPrimitive?.intOrNull?.takeIf { it in 1024..65535 } ?: 9864
    private var server: CompanionServer? = null
    private var closed = false
    private var status = "Stopped"

    private fun persist() {
        Files.createDirectories(dir)
        val temp = Files.createTempFile(dir, "companion-", ".tmp")
        try {
            Files.writeString(temp, buildJsonObject {
                put("enabled", enabled)
                put("port", port)
                put("token", token)
            }.toString())
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally { Files.deleteIfExists(temp) }
    }

    @Synchronized
    fun applySettings(nextEnabled: Boolean = enabled, nextPort: Int = port) {
        if (closed) return
        require(nextPort in 1024..65535)
        server?.close()
        server = null
        enabled = nextEnabled
        port = nextPort
        status = try {
            persist()
            if (enabled) {
                server = CompanionServer.start(model, token, port)
                if (server != null) "Running" else "Error: unable to start server"
            } else "Stopped"
        } catch (_: Exception) { "Error: unable to save settings" }
    }

    fun showSettings() {
        SwingUtilities.invokeLater {
            val snapshot = synchronized(this) { Triple(enabled, port, status) }
            val toggle = JCheckBox("Enable Companion API", snapshot.first)
            val portField = JSpinner(SpinnerNumberModel(snapshot.second, 1024, 65535, 1))
            val panel = JPanel().apply {
                layout = BoxLayout(this, BoxLayout.Y_AXIS)
                add(toggle)
                add(JLabel("Listen address: 127.0.0.1"))
                add(JLabel("Port"))
                add(portField)
                add(JLabel("Status: ${snapshot.third}"))
            }
            if (JOptionPane.showConfirmDialog(null, panel, "SimpMusic — Companion API", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                try { portField.commitEdit() } catch (_: java.text.ParseException) { return@invokeLater }
                applySettings(toggle.isSelected, (portField.value as Number).toInt())
                val result = synchronized(this) { status }
                if (result.startsWith("Error")) JOptionPane.showMessageDialog(null, result, "Companion API", JOptionPane.ERROR_MESSAGE)
            }
        }
    }

    @Synchronized
    override fun close() {
        closed = true
        server?.close()
        server = null
        status = "Stopped"
    }
}
