package de.klaranruf.dialer.telecom

import android.os.Build
import android.telecom.Call

fun Call.compatState(): Int {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        details.state
    } else {
        @Suppress("DEPRECATION")
        state
    }
}

fun Int.toGermanCallStateLabel(): String = when (this) {
    Call.STATE_NEW -> "Wird vorbereitet…"
    Call.STATE_DIALING -> "Wählt…"
    Call.STATE_RINGING -> "Eingehender Anruf"
    Call.STATE_HOLDING -> "Gehalten"
    Call.STATE_ACTIVE -> "Verbunden"
    Call.STATE_DISCONNECTED -> "Beendet"
    Call.STATE_CONNECTING -> "Verbindet…"
    Call.STATE_DISCONNECTING -> "Wird beendet…"
    Call.STATE_SELECT_PHONE_ACCOUNT -> "SIM wählen…"
    Call.STATE_SIMULATED_RINGING -> "Eingehender Anruf"
    Call.STATE_AUDIO_PROCESSING -> "Audio wird vorbereitet…"
    else -> "Anruf"
}

fun Int.isRingingState(): Boolean {
    return this == Call.STATE_RINGING || this == Call.STATE_SIMULATED_RINGING
}

fun Int.isEndedState(): Boolean {
    return this == Call.STATE_DISCONNECTED || this == Call.STATE_DISCONNECTING
}
