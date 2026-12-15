package de.klaranruf.dialer

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.os.PowerManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import de.klaranruf.dialer.audio.AudioEndpointKind
import de.klaranruf.dialer.audio.AudioPreferences
import de.klaranruf.dialer.telecom.CallManager
import de.klaranruf.dialer.ui.screens.InCallScreen
import de.klaranruf.dialer.ui.theme.KlarAnrufTheme
import kotlinx.coroutines.delay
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

        setContent {
            KlarAnrufTheme(darkTheme = true) {
                val uiState by CallManager.uiState.collectAsStateWithLifecycle()
                val audioSettings by AudioPreferences.settings.collectAsStateWithLifecycle()

                // Proximity sensor turns screen off near ear ONLY while using Earpiece
                LaunchedEffect(uiState.hasActiveCalls, uiState.activeEndpoint?.kind, uiState.primaryCall?.isIncoming) {
                    val useProximity = uiState.hasActiveCalls &&
                        uiState.primaryCall?.isIncoming == false &&
                        (uiState.activeEndpoint?.kind == null || uiState.activeEndpoint?.kind == AudioEndpointKind.EARPIECE)
                    updateProximityLock(useProximity)
                }

                // Close call screen cleanly once all calls have ended
                LaunchedEffect(uiState.hasActiveCalls) {
                    if (!uiState.hasActiveCalls) {
                        delay(550L)
                        if (!CallManager.uiState.value.hasActiveCalls) {
                            finishAndRemoveTask()
                        }
                    }
                }

                InCallScreen(
                    uiState = uiState,
                    incomingGesture = audioSettings.incomingCallGesture,
                    onAnswer = { CallManager.answerIncomingCall() },
                    onHangup = { CallManager.rejectOrHangup() },
                    onToggleMute = { CallManager.toggleMute() },
                    onToggleSpeaker = { CallManager.toggleSpeakerQuick() },
                    onToggleHold = { CallManager.toggleHold() },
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
