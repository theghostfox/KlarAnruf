package de.klaranruf.dialer.audio

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AudioSettings(
    val mode: AudioEnforcementMode = AudioEnforcementMode.FORCE_EARPIECE,
    val enforceOnBluetoothReconnect: Boolean = true,
    val allowManualOverridePerCall: Boolean = true,
    val overrideWiredHeadset: Boolean = false,
    val dialpadTonesEnabled: Boolean = true
)

object AudioPreferences {
    private const val PREFS_NAME = "klaranruf_audio_prefs"
    private const val KEY_MODE = "enforcement_mode"
    private const val KEY_ENFORCE_BT_RECONNECT = "enforce_bt_reconnect"
    private const val KEY_ALLOW_MANUAL_OVERRIDE = "allow_manual_override"
    private const val KEY_OVERRIDE_WIRED = "override_wired"
    private const val KEY_DIALPAD_TONES = "dialpad_tones"

    private var prefs: SharedPreferences? = null

    private val _settings = MutableStateFlow(AudioSettings())
    val settings: StateFlow<AudioSettings> = _settings.asStateFlow()

    val current: AudioSettings
        get() = _settings.value

    fun init(context: Context) {
        if (prefs != null) return
        val sharedPrefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sharedPrefs
        _settings.value = AudioSettings(
            mode = AudioEnforcementMode.fromId(sharedPrefs.getString(KEY_MODE, AudioEnforcementMode.FORCE_EARPIECE.id)),
            enforceOnBluetoothReconnect = sharedPrefs.getBoolean(KEY_ENFORCE_BT_RECONNECT, true),
            allowManualOverridePerCall = sharedPrefs.getBoolean(KEY_ALLOW_MANUAL_OVERRIDE, true),
            overrideWiredHeadset = sharedPrefs.getBoolean(KEY_OVERRIDE_WIRED, false),
            dialpadTonesEnabled = sharedPrefs.getBoolean(KEY_DIALPAD_TONES, true)
        )
    }

    fun setMode(mode: AudioEnforcementMode) {
        update { it.copy(mode = mode) }
        prefs?.edit()?.putString(KEY_MODE, mode.id)?.apply()
    }

    fun cycleMode(): AudioEnforcementMode {
        val next = _settings.value.mode.next()
        setMode(next)
        return next
    }

    fun setEnforceOnBluetoothReconnect(enabled: Boolean) {
        update { it.copy(enforceOnBluetoothReconnect = enabled) }
        prefs?.edit()?.putBoolean(KEY_ENFORCE_BT_RECONNECT, enabled)?.apply()
    }

    fun setAllowManualOverridePerCall(enabled: Boolean) {
        update { it.copy(allowManualOverridePerCall = enabled) }
        prefs?.edit()?.putBoolean(KEY_ALLOW_MANUAL_OVERRIDE, enabled)?.apply()
    }

    fun setOverrideWiredHeadset(enabled: Boolean) {
        update { it.copy(overrideWiredHeadset = enabled) }
        prefs?.edit()?.putBoolean(KEY_OVERRIDE_WIRED, enabled)?.apply()
    }

    fun setDialpadTonesEnabled(enabled: Boolean) {
        update { it.copy(dialpadTonesEnabled = enabled) }
        prefs?.edit()?.putBoolean(KEY_DIALPAD_TONES, enabled)?.apply()
    }

    private fun update(transform: (AudioSettings) -> AudioSettings) {
        _settings.value = transform(_settings.value)
    }
}
