package de.klaranruf.dialer.telecom

import android.os.Build
import android.telecom.Call

fun Call.compatState(): Int {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            details?.state ?: Call.STATE_NEW
        } else {
            @Suppress("DEPRECATION")
            state
        }
    } catch (_: Throwable) {
        Call.STATE_NEW
    }
}

fun Int.toGermanCallStateLabel(): String = when (this) {
    Call.STATE_NEW -> "Wird vorbereitet…"
    Call.STATE_DIALING -> "Wählt…"
    Call.STATE_RINGING -> "Eingehender Anruf"
    Call.STATE_HOLDING -> "Gehalten"
    Call.STATE_ACTIVE -> "Verbunden"
    Call.STATE_DISCONNECTED -> "Anruf beendet"
    Call.STATE_CONNECTING -> "Verbindet…"
    Call.STATE_DISCONNECTING -> "Wird beendet…"
    Call.STATE_SELECT_PHONE_ACCOUNT -> "SIM wählen…"
    Call.STATE_SIMULATED_RINGING -> "Eingehender Anruf"
    Call.STATE_AUDIO_PROCESSING -> "Audio wird vorbereitet…"
    else -> "Anruf"
}

/**
 * Rangfolge, welcher Anruf bei mehreren Gesprächen im Vordergrund steht (kleiner = wichtiger).
 * Anzeige und Aktionen müssen dieselbe Rangfolge nutzen, sonst legt „Auflegen“ den falschen Anruf auf.
 */
fun Int.foregroundPriority(): Int = when (this) {
    Call.STATE_RINGING, Call.STATE_SIMULATED_RINGING -> 0
    Call.STATE_SELECT_PHONE_ACCOUNT -> 1
    Call.STATE_DIALING, Call.STATE_CONNECTING -> 2
    Call.STATE_ACTIVE -> 3
    Call.STATE_HOLDING -> 4
    Call.STATE_DISCONNECTING, Call.STATE_DISCONNECTED -> 6
    else -> 5
}

fun Int.isRingingState(): Boolean {
    return this == Call.STATE_RINGING || this == Call.STATE_SIMULATED_RINGING
}
