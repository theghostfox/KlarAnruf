package de.klaranruf.dialer

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.os.PowerManager
import android.telecom.Call
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import de.klaranruf.dialer.audio.AudioEndpointKind
import de.klaranruf.dialer.audio.AudioPreferences
import de.klaranruf.dialer.telecom.CallManager
import de.klaranruf.dialer.ui.screens.InCallScreen
import de.klaranruf.dialer.ui.theme.KlarAnrufTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class InCallActivity : ComponentActivity() {

    private var proximityWakeLock: PowerManager.WakeLock? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        AudioPreferences.init(this)

        initProximityWakeLock()
        observeCallsForScreenState()

        setContent {
            KlarAnrufTheme(darkTheme = true) {
                val uiState by CallManager.uiState.collectAsStateWithLifecycle()
                val audioSettings by AudioPreferences.settings.collectAsStateWithLifecycle()

                InCallScreen(
                    uiState = uiState,
                    incomingGesture = audioSettings.incomingCallGesture,
                    onAnswer = { CallManager.answerIncomingCall() },
                    onHangup = { CallManager.rejectOrHangup(uiState.primaryCall?.id) },
                    onRejectWithMessage = { message ->
                        uiState.primaryCall?.let { CallManager.rejectWithMessage(it.id, message) }
                    },
                    onSelectPhoneAccount = { handle ->
                        uiState.primaryCall?.let { CallManager.selectPhoneAccount(it.id, handle) }
                    },
                    onToggleMute = { CallManager.toggleMute() },
                    onToggleSpeaker = { CallManager.toggleSpeakerQuick() },
                    onToggleHold = { CallManager.toggleHold(uiState.primaryCall?.id) },
                    onSwapCalls = { CallManager.swapCalls() },
                    onSelectEndpoint = { option -> CallManager.selectAudioEndpoint(option) },
                    onSendDtmf = { digit ->
                        lifecycleScope.launch {
                            CallManager.playDtmfTone(digit)
                            delay(180L)
                            CallManager.stopDtmfTone()
                        }
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        releaseProximityLock()
        super.onDestroy()
    }

    /**
     * Läuft bewusst in lifecycleScope statt in Compose: Effekte und collectAsStateWithLifecycle pausieren
     * im Hintergrund. Endet das Gespräch dort, bliebe sonst der Näherungssensor-Lock aktiv und das Display
     * würde auch nach dem Anruf bei jedem Verdecken schwarz.
     */
    private fun observeCallsForScreenState() {
        lifecycleScope.launch {
            CallManager.uiState.collect { state ->
                val endpointKind = state.activeEndpoint?.kind
                // Proximity sensor turns screen off near ear ONLY while using Earpiece
                updateProximityLock(
                    state.hasActiveCalls &&
                        state.primaryCall?.isIncoming == false &&
                        state.primaryCall.state != Call.STATE_SELECT_PHONE_ACCOUNT &&
                        (endpointKind == null || endpointKind == AudioEndpointKind.EARPIECE)
                )
            }
        }
        lifecycleScope.launch {
            // Close call screen cleanly once all calls have ended
            CallManager.uiState.map { it.hasActiveCalls }.distinctUntilChanged().collectLatest { hasCalls ->
                if (!hasCalls) {
                    delay(550L)
                    finishAndRemoveTask()
                }
            }
        }
    }

    private fun initProximityWakeLock() {
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (powerManager.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
                proximityWakeLock = powerManager.newWakeLock(
                    PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,
                    "KlarAnruf:ProximityScreenOff"
                )
            }
        } catch (_: Exception) {
            proximityWakeLock = null
        }
    }

    @SuppressLint("WakelockTimeout")
    private fun updateProximityLock(enable: Boolean) {
        val lock = proximityWakeLock ?: return
        try {
            if (enable && !lock.isHeld) {
                lock.acquire()
            } else if (!enable && lock.isHeld) {
                lock.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY)
            }
        } catch (_: Exception) {
            // Safely ignore WakeLock state mismatches
        }
    }

    private fun releaseProximityLock() {
        val lock = proximityWakeLock ?: return
        try {
            if (lock.isHeld) {
                lock.release()
            }
        } catch (_: Exception) {
            // Ignore
        }
    }
}
