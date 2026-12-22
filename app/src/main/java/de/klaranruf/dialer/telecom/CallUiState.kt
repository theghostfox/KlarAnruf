package de.klaranruf.dialer.telecom

import android.telecom.PhoneAccountHandle
import de.klaranruf.dialer.audio.AudioEndpointOption
import de.klaranruf.dialer.audio.AudioEnforcementMode

data class CallItemUi(
    val id: String,
    val number: String,
    val displayName: String,
    val photoUri: String?,
    val state: Int,
    val stateLabel: String,
    val connectTimeMillis: Long,
    val canHold: Boolean,
    val isHolding: Boolean,
    val isIncoming: Boolean,
    val canRespondViaText: Boolean = false,
    val phoneAccountOptions: List<PhoneAccountOption> = emptyList()
)

/** Auswählbare SIM, wenn Android vor dem Wählen nach der SIM-Karte fragt. */
data class PhoneAccountOption(
    val handle: PhoneAccountHandle,
    val label: String
)

data class InCallUiState(
    val calls: List<CallItemUi> = emptyList(),
    val primaryCall: CallItemUi? = null,
    val secondaryCall: CallItemUi? = null,
    val isMuted: Boolean = false,
    val activeEndpoint: AudioEndpointOption? = null,
    val availableEndpoints: List<AudioEndpointOption> = emptyList(),
    val enforcementMode: AudioEnforcementMode = AudioEnforcementMode.FORCE_EARPIECE,
    val isManuallyOverridden: Boolean = false
) {
    val hasActiveCalls: Boolean
        get() = calls.isNotEmpty()
}
