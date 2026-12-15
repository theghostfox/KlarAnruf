package de.klaranruf.dialer.data

import android.provider.CallLog

data class CallLogEntry(
    val id: Long,
    val number: String,
    val cachedName: String?,
    val photoUri: String?,
    val type: Int,
    val dateMillis: Long,
    val durationSeconds: Long
) {
    val displayTitle: String
        get() = cachedName?.takeIf { it.isNotBlank() } ?: number.ifBlank { "Unbekannte Nummer" }

    val isMissed: Boolean
        get() = type == CallLog.Calls.MISSED_TYPE || type == CallLog.Calls.REJECTED_TYPE
}
