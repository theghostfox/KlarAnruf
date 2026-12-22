package de.klaranruf.dialer.telecom

import android.app.UiModeManager
import android.app.role.RoleManager
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Build
import android.telecom.TelecomManager
import de.klaranruf.dialer.BuildConfig
import de.klaranruf.dialer.data.bootSafePreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SystemDiagSnapshot(
    val packageName: String,
    val roleDialerHeld: Boolean,
    val telecomDefaultDialer: String,
    val uiModeType: String,
    val androidSdk: Int,
    val deviceModel: String
)

object DiagLog {
    private const val PREFS_NAME = "klaranruf_diag_log"
    private const val KEY_LINES = "lines"
    private const val MAX_LINES = 60

    private var prefs: SharedPreferences? = null
    private val _entries = MutableStateFlow<List<String>>(emptyList())
    val entries: StateFlow<List<String>> = _entries.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.bootSafePreferences(PREFS_NAME)
        prefs = sp
        val raw = sp.getString(KEY_LINES, "").orEmpty()
        _entries.value = if (raw.isBlank()) emptyList() else raw.split("\n").filter { it.isNotBlank() }
    }

    @Synchronized
    fun log(context: Context?, message: String) {
        if (context != null && prefs == null) {
            init(context)
        }
        val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        val line = "$ts | $message"
        val updated = (_entries.value + line).takeLast(MAX_LINES)
        _entries.value = updated
        prefs?.edit()?.putString(KEY_LINES, updated.joinToString("\n"))?.apply()
    }

    @Synchronized
    fun clear() {
        _entries.value = emptyList()
        prefs?.edit()?.remove(KEY_LINES)?.apply()
    }

    fun captureSnapshot(context: Context): SystemDiagSnapshot {
        val roleManager = context.getSystemService(RoleManager::class.java)
        val roleHeld = roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true

        val telecomManager = context.getSystemService(TelecomManager::class.java)
        val defaultPkg = runCatching { telecomManager?.defaultDialerPackage }.getOrNull() ?: "(unbekannt)"

        val uiModeManager = context.getSystemService(UiModeManager::class.java)
        val uiModeLabel = when (uiModeManager?.currentModeType) {
            Configuration.UI_MODE_TYPE_NORMAL -> "NORMAL"
            Configuration.UI_MODE_TYPE_CAR -> "CAR_MODE (Auto-Modus!)"
            Configuration.UI_MODE_TYPE_DESK -> "DESK"
            Configuration.UI_MODE_TYPE_TELEVISION -> "TV"
            else -> "OTHER(${uiModeManager?.currentModeType})"
        }

        return SystemDiagSnapshot(
            packageName = context.packageName,
            roleDialerHeld = roleHeld,
            telecomDefaultDialer = defaultPkg,
            uiModeType = uiModeLabel,
            androidSdk = Build.VERSION.SDK_INT,
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}"
        )
    }

    fun formatFullReport(context: Context): String {
        val snap = captureSnapshot(context)
        return buildString {
            appendLine("=== KlarAnruf Diagnose v${BuildConfig.VERSION_NAME} ===")
            appendLine("Gerät: ${snap.deviceModel} (API ${snap.androidSdk})")
            appendLine("App-Paket: ${snap.packageName}")
            appendLine("ROLE_DIALER aktiv: ${snap.roleDialerHeld}")
            appendLine("Telecom DefaultDialer: ${snap.telecomDefaultDialer}")
            appendLine("UI-Modus: ${snap.uiModeType}")
            appendLine("--- Ereignisprotokoll ---")
            val lines = _entries.value
            if (lines.isEmpty()) {
                appendLine("(Noch keine Ereignisse protokolliert)")
            } else {
                lines.forEach { appendLine(it) }
            }
        }
    }
}
