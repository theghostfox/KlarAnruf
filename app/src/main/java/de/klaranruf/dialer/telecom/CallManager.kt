package de.klaranruf.dialer.telecom

import de.klaranruf.dialer.audio.AudioEndpointOption
import de.klaranruf.dialer.audio.AudioEnforcementMode
import de.klaranruf.dialer.audio.AudioPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object CallManager {

    private var service: KlarInCallService? = null

    private val _uiState = MutableStateFlow(
        InCallUiState(enforcementMode = AudioPreferences.current.mode)
    )
    val uiState: StateFlow<InCallUiState> = _uiState.asStateFlow()

    internal fun attachService(inCallService: KlarInCallService) {
        service = inCallService
    }

    internal fun detachService(inCallService: KlarInCallService) {
        if (service === inCallService) {
            service = null
            _uiState.value = InCallUiState(enforcementMode = AudioPreferences.current.mode)
        }
    }

    internal fun updateState(newState: InCallUiState) {
        _uiState.value = newState
    }

    fun answerIncomingCall(forceSpeaker: Boolean = false) {
        service?.answerIncomingCall(forceSpeaker)
    }

    fun rejectOrHangup(callId: String? = null) {
        service?.rejectOrHangup(callId)
    }

    fun toggleHold(callId: String? = null) {
        service?.toggleHold(callId)
    }

    fun swapCalls() {
        service?.swapCalls()
    }

    fun toggleMute() {
        service?.toggleMute()
    }

    fun toggleSpeakerQuick() {
        service?.toggleSpeakerQuick()
    }

    fun selectAudioEndpoint(option: AudioEndpointOption) {
        service?.selectAudioEndpointManually(option)
    }

    fun reEnforcePhoneAudioNow(targetMode: AudioEnforcementMode? = null) {
        service?.reEnforcePhoneAudioNow(targetMode)
    }

    fun playDtmfTone(digit: Char) {
        service?.playDtmfTone(digit)
    }

    fun stopDtmfTone() {
        service?.stopDtmfTone()
    }
}
