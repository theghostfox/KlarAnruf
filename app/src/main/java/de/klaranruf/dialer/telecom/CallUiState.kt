package de.klaranruf.dialer.telecom

import de.klaranruf.dialer.audio.AudioEndpointOption
import de.klaranruf.dialer.audio.AudioEnforcementMode

data class CallItemUi(
    val id: String,
    val number: String,
    val displayName: String,
    val state: Int,
    val stateLabel: String,
    val connectTimeMillis: Long,
    val canHold: Boolean,
    val isHolding: Boolean,
    val isIncoming: Boolean
)

data class InCallUiState(
    val calls: List<CallItemUi> = emptyList(),
    val primaryCall: CallItemUi? = null,
    val secondaryCall: CallItemUi? = null,
    val isMuted: Boolean = false,
    val activeEndpoint: AudioEndpointOption? = null,
    val availableEndpoints: List<AudioEndpointOption> = emptyList(),
    val enforcementMode: AudioEnforcementMode = AudioEnforcementMode.FORCE_EARPIECE,
    val isManuallyOverridden: Boolean = false,
    val enforcementStatusText: String = ""
) {
    val hasActiveCalls: Boolean
        get() = calls.isNotEmpty()
}
