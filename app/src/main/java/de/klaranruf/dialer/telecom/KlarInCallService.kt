package de.klaranruf.dialer.telecom

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.OutcomeReceiver
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.InCallService
import android.telecom.VideoProfile
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import de.klaranruf.dialer.InCallActivity
import de.klaranruf.dialer.audio.AudioEndpointKind
import de.klaranruf.dialer.audio.AudioEndpointOption
import de.klaranruf.dialer.audio.AudioEnforcementMode
import de.klaranruf.dialer.audio.AudioPreferences
import de.klaranruf.dialer.data.PhoneRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.IdentityHashMap
import java.util.concurrent.atomic.AtomicInteger

class KlarInCallService : InCallService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val trackedCalls = mutableListOf<Call>()
    private val callIds = IdentityHashMap<Call, String>()
    private val resolvedNames = IdentityHashMap<Call, String>()
    private val callCallbacks = IdentityHashMap<Call, Call.Callback>()
    private val idCounter = AtomicInteger(1)

    // API 34+ modern CallEndpoint state
    private var currentCallEndpointApi34: CallEndpoint? = null
    private var availableCallEndpointsApi34: List<CallEndpoint> = emptyList()

    // API 29-33 legacy CallAudioState fallback
    @Suppress("DEPRECATION")
    private var legacyAudioState: CallAudioState? = null

    private var isMutedState: Boolean = false
    private var isManuallyOverriddenForCall: Boolean = false
    private var oneShotSpeakerForCurrentCall: Boolean = false
    private var isEnforcingInFlight: Boolean = false
    private var enforcingStartedAtMs: Long = 0L
    private var lastStatusNote: String = ""

    private val pendingEnforcementRunnables = mutableListOf<Runnable>()

    override fun onCreate() {
        super.onCreate()
        AudioPreferences.init(this)
        CallNotificationManager.ensureChannels(this)
        CallManager.attachService(this)
    }

    override fun onDestroy() {
        cancelScheduledEnforcements()
        clearForegroundAndNotification()
        trackedCalls.forEach { call ->
            callCallbacks[call]?.let { call.unregisterCallback(it) }
        }
        trackedCalls.clear()
        callIds.clear()
        resolvedNames.clear()
        callCallbacks.clear()
        CallManager.detachService(this)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)

        if (trackedCalls.isEmpty()) {
            // New call session begins: reset per-call manual overrides
            isManuallyOverriddenForCall = false
            oneShotSpeakerForCurrentCall = false
            lastStatusNote = ""
        }

        val callId = "call_${idCounter.getAndIncrement()}"
        trackedCalls.add(call)
        callIds[call] = callId

        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                handleCallUpdated(call, state)
            }

            override fun onDetailsChanged(call: Call, details: Call.Details) {
                resolveCallerNameAsync(call)
                publishStateAndNotification()
            }
        }
        callCallbacks[call] = callback
        call.registerCallback(callback)

        resolveCallerNameAsync(call)
        publishStateAndNotification()
        launchInCallUi()

        val initialState = call.compatState()
        if (!initialState.isRingingState()) {
            // Outgoing call: immediately enforce audio routing + delayed follow-ups
            scheduleAudioEnforcementBurst("call_added_outgoing")
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        callCallbacks.remove(call)?.let { call.unregisterCallback(it) }
        trackedCalls.remove(call)
        callIds.remove(call)
        resolvedNames.remove(call)

        if (trackedCalls.isEmpty()) {
            cancelScheduledEnforcements()
            isManuallyOverriddenForCall = false
            oneShotSpeakerForCurrentCall = false
            isMutedState = false
            lastStatusNote = ""
            clearForegroundAndNotification()
        }
        publishStateAndNotification()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        super.onCallEndpointChanged(callEndpoint)
        currentCallEndpointApi34 = callEndpoint
        isEnforcingInFlight = false

        val settings = AudioPreferences.current
        val jumpedToBluetooth = callEndpoint.endpointType == CallEndpoint.TYPE_BLUETOOTH
        val shouldReEnforce = trackedCalls.isNotEmpty() &&
            !hasOnlyRingingCalls() &&
            (!jumpedToBluetooth || settings.enforceOnBluetoothReconnect)

        if (shouldReEnforce) {
            enforceAudioPolicyIfNeeded("endpoint_changed_${callEndpoint.endpointType}")
        }
        publishStateAndNotification()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onAvailableCallEndpointsChanged(availableEndpoints: List<CallEndpoint>) {
        super.onAvailableCallEndpointsChanged(availableEndpoints)
        availableCallEndpointsApi34 = availableEndpoints
        if (trackedCalls.isNotEmpty() && !hasOnlyRingingCalls()) {
            enforceAudioPolicyIfNeeded("available_endpoints_changed")
        }
        publishStateAndNotification()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onMuteStateChanged(isMuted: Boolean) {
        super.onMuteStateChanged(isMuted)
        isMutedState = isMuted
        publishStateAndNotification()
    }

    @Suppress("DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        super.onCallAudioStateChanged(audioState)
        legacyAudioState = audioState
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            isMutedState = audioState.isMuted
            if (trackedCalls.isNotEmpty() && !hasOnlyRingingCalls()) {
                enforceAudioPolicyLegacy(audioState)
            }
            publishStateAndNotification()
        }
    }

    // -------------------------------------------------------------------------
    // Public Call Control Operations (called via CallManager)
    // -------------------------------------------------------------------------

    fun answerIncomingCall(forceSpeaker: Boolean) {
        val ringing = trackedCalls.firstOrNull { it.compatState().isRingingState() } ?: return
        if (forceSpeaker) {
            oneShotSpeakerForCurrentCall = true
            isManuallyOverriddenForCall = false
        }
        ringing.answer(VideoProfile.STATE_AUDIO_ONLY)
        scheduleAudioEnforcementBurst("answered_call")
        launchInCallUi()
    }

    fun rejectOrHangup(callId: String?) {
        val target = findCall(callId) ?: selectPrimaryCall() ?: return
        if (target.compatState().isRingingState()) {
            target.reject(false, null)
        } else {
            target.disconnect()
        }
    }

    fun toggleHold(callId: String?) {
        val target = findCall(callId) ?: selectPrimaryCall() ?: return
        if (target.compatState() == Call.STATE_HOLDING) {
            target.unhold()
        } else if (target.compatState() == Call.STATE_ACTIVE) {
            target.hold()
        }
    }

    fun swapCalls() {
        val held = trackedCalls.firstOrNull { it.compatState() == Call.STATE_HOLDING }
        val active = trackedCalls.firstOrNull { it.compatState() == Call.STATE_ACTIVE }
        if (held != null) {
            held.unhold()
        } else {
            active?.hold()
        }
    }

    fun toggleMute() {
        val nextMute = !isMutedState
        setMuted(nextMute)
        isMutedState = nextMute
        publishStateAndNotification()
    }

    fun toggleSpeakerQuick() {
        val endpoints = buildEndpointOptions()
        val current = endpoints.firstOrNull { it.isSelected }
        val targetKind = if (current?.kind == AudioEndpointKind.SPEAKER) {
            AudioEndpointKind.EARPIECE
        } else {
            AudioEndpointKind.SPEAKER
        }
        val targetOption = endpoints.firstOrNull { it.kind == targetKind }
        if (targetOption != null) {
            selectAudioEndpointManually(targetOption)
        }
    }

    fun selectAudioEndpointManually(option: AudioEndpointOption) {
        if (AudioPreferences.current.allowManualOverridePerCall) {
            isManuallyOverriddenForCall = true
            oneShotSpeakerForCurrentCall = false
            lastStatusNote = "Manuell gewählt: ${option.displayName}"
        }
        cancelScheduledEnforcements()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val targetEndpoint = availableCallEndpointsApi34.firstOrNull {
                it.identifier.toString() == option.id
            } ?: availableCallEndpointsApi34.firstOrNull {
                mapEndpointKind(it.endpointType) == option.kind
            }
            if (targetEndpoint != null) {
                requestEndpointApi34(targetEndpoint, isAutomaticEnforcement = false)
            }
        } else {
            @Suppress("DEPRECATION")
            if (option.legacyRouteMask != 0) {
                setAudioRoute(option.legacyRouteMask)
            }
        }
        publishStateAndNotification()
    }

    fun reEnforcePhoneAudioNow(targetMode: AudioEnforcementMode? = null) {
        if (targetMode != null) {
            AudioPreferences.setMode(targetMode)
        }
        isManuallyOverriddenForCall = false
        oneShotSpeakerForCurrentCall = false
        scheduleAudioEnforcementBurst("manual_reenforce")
        publishStateAndNotification()
    }

    fun playDtmfTone(digit: Char) {
        selectPrimaryCall()?.playDtmfTone(digit)
    }

    fun stopDtmfTone() {
        selectPrimaryCall()?.stopDtmfTone()
    }

    // -------------------------------------------------------------------------
    // Automatic Audio Enforcement Engine
    // -------------------------------------------------------------------------

    private fun handleCallUpdated(call: Call, state: Int) {
        publishStateAndNotification()
        when (state) {
            Call.STATE_DIALING,
            Call.STATE_CONNECTING,
            Call.STATE_ACTIVE -> {
                scheduleAudioEnforcementBurst("state_$state")
            }
            Call.STATE_RINGING -> {
                launchInCallUi()
            }
        }
    }

    private fun scheduleAudioEnforcementBurst(reason: String) {
        cancelScheduledEnforcements()
        // Immediate check + delayed checks to defeat post-connect Bluetooth HFP auto-routing
        val delaysMs = longArrayOf(0L, 350L, 1000L, 2000L)
        for (delay in delaysMs) {
            val runnable = Runnable {
                if (trackedCalls.isNotEmpty() && !hasOnlyRingingCalls()) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        enforceAudioPolicyIfNeeded("${reason}_t${delay}")
                    } else {
                        @Suppress("DEPRECATION")
                        legacyAudioState?.let { enforceAudioPolicyLegacy(it) }
                    }
                }
            }
            pendingEnforcementRunnables.add(runnable)
            if (delay == 0L) {
                mainHandler.post(runnable)
            } else {
                mainHandler.postDelayed(runnable, delay)
            }
        }
    }

    private fun cancelScheduledEnforcements() {
        pendingEnforcementRunnables.forEach { mainHandler.removeCallbacks(it) }
        pendingEnforcementRunnables.clear()
    }

    private fun desiredPhoneEndpointKind(): AudioEndpointKind? {
        if (oneShotSpeakerForCurrentCall) return AudioEndpointKind.SPEAKER
        return when (AudioPreferences.current.mode) {
            AudioEnforcementMode.SYSTEM_DEFAULT -> null
            AudioEnforcementMode.FORCE_EARPIECE -> AudioEndpointKind.EARPIECE
            AudioEnforcementMode.FORCE_SPEAKER -> AudioEndpointKind.SPEAKER
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun enforceAudioPolicyIfNeeded(trigger: String) {
        val settings = AudioPreferences.current
        if (isManuallyOverriddenForCall && settings.allowManualOverridePerCall) return

        val desiredKind = desiredPhoneEndpointKind() ?: return
        val current = currentCallEndpointApi34 ?: currentCallEndpoint
        val available = availableCallEndpointsApi34

        if (current != null &&
            current.endpointType == CallEndpoint.TYPE_WIRED_HEADSET &&
            !settings.overrideWiredHeadset &&
            !oneShotSpeakerForCurrentCall
        ) {
            lastStatusNote = "Kabel-Headset beibehalten"
            return
        }

        val desiredType = when (desiredKind) {
            AudioEndpointKind.EARPIECE -> CallEndpoint.TYPE_EARPIECE
            AudioEndpointKind.SPEAKER -> CallEndpoint.TYPE_SPEAKER
            else -> return
        }

        if (current?.endpointType == desiredType) {
            lastStatusNote = if (desiredKind == AudioEndpointKind.SPEAKER) {
                "Erzwungen: Telefonlautsprecher aktiv"
            } else {
                "Erzwungen: Ohrmuschel aktiv"
            }
            return
        }

        // Find requested phone endpoint; fallback to speaker if device lacks earpiece
        val targetEndpoint = available.firstOrNull { it.endpointType == desiredType }
            ?: if (desiredType == CallEndpoint.TYPE_EARPIECE) {
                available.firstOrNull { it.endpointType == CallEndpoint.TYPE_SPEAKER }
            } else {
                null
            }

        if (targetEndpoint == null) {
            Log.d(TAG, "Target endpoint ($desiredType) not yet available on trigger=$trigger")
            return
        }

        val now = android.os.SystemClock.elapsedRealtime()
        if (!isEnforcingInFlight || (now - enforcingStartedAtMs) > 800L) {
            requestEndpointApi34(targetEndpoint, isAutomaticEnforcement = true)
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun requestEndpointApi34(endpoint: CallEndpoint, isAutomaticEnforcement: Boolean) {
        if (isAutomaticEnforcement) {
            isEnforcingInFlight = true
            enforcingStartedAtMs = android.os.SystemClock.elapsedRealtime()
        }
        try {
            requestCallEndpointChange(
                endpoint,
                mainExecutor,
                object : OutcomeReceiver<Void, CallEndpointException> {
                    override fun onResult(result: Void?) {
                        isEnforcingInFlight = false
                        if (isAutomaticEnforcement) {
                            lastStatusNote = when (endpoint.endpointType) {
                                CallEndpoint.TYPE_SPEAKER -> "Erzwungen: Telefonlautsprecher aktiv"
                                CallEndpoint.TYPE_EARPIECE -> "Erzwungen: Ohrmuschel aktiv"
                                else -> "Audio umgeschaltet: ${endpoint.endpointName}"
                            }
                        }
                        publishStateAndNotification()
                    }

                    override fun onError(error: CallEndpointException) {
                        isEnforcingInFlight = false
                        Log.w(TAG, "requestCallEndpointChange failed: ${error.message}")
                    }
                }
            )
        } catch (e: Exception) {
            isEnforcingInFlight = false
            Log.w(TAG, "requestCallEndpointChange threw exception", e)
        }
    }

    @Suppress("DEPRECATION")
    private fun enforceAudioPolicyLegacy(audioState: CallAudioState) {
        val settings = AudioPreferences.current
        if (isManuallyOverriddenForCall && settings.allowManualOverridePerCall) return

        val desiredKind = desiredPhoneEndpointKind() ?: return
        if (audioState.route == CallAudioState.ROUTE_WIRED_HEADSET &&
            !settings.overrideWiredHeadset &&
            !oneShotSpeakerForCurrentCall
        ) {
            lastStatusNote = "Kabel-Headset beibehalten"
            return
        }

        val targetRoute = when (desiredKind) {
            AudioEndpointKind.EARPIECE -> CallAudioState.ROUTE_EARPIECE
            AudioEndpointKind.SPEAKER -> CallAudioState.ROUTE_SPEAKER
            else -> return
        }

        if (audioState.route != targetRoute && (audioState.supportedRouteMask and targetRoute) != 0) {
            setAudioRoute(targetRoute)
            lastStatusNote = if (targetRoute == CallAudioState.ROUTE_SPEAKER) {
                "Erzwungen: Telefonlautsprecher aktiv"
            } else {
                "Erzwungen: Ohrmuschel aktiv"
            }
        }
    }

    // -------------------------------------------------------------------------
    // State Mapping, Caller Lookup & Notifications
    // -------------------------------------------------------------------------

    private fun resolveCallerNameAsync(call: Call) {
        val number = call.details?.handle?.schemeSpecificPart
        val telecomDisplayName = call.details?.callerDisplayName?.takeIf { it.isNotBlank() }
        if (telecomDisplayName != null && resolvedNames[call] == null) {
            resolvedNames[call] = telecomDisplayName
        }
        if (number.isNullOrBlank()) return

        serviceScope.launch {
            val contactName = PhoneRepository.lookupContactName(this@KlarInCallService, number)
            if (!contactName.isNullOrBlank()) {
                resolvedNames[call] = contactName
                publishStateAndNotification()
            }
        }
    }

    private fun publishStateAndNotification() {
        val items = trackedCalls.map { call ->
            val state = call.compatState()
            val number = call.details?.handle?.schemeSpecificPart.orEmpty()
            val name = resolvedNames[call]
                ?: call.details?.callerDisplayName?.takeIf { it.isNotBlank() }
                ?: number.ifBlank { "Unbekannte Nummer" }
            val capabilities = call.details?.callCapabilities ?: 0
            val canHold = (capabilities and Call.Details.CAPABILITY_HOLD) != 0 ||
                (capabilities and Call.Details.CAPABILITY_SUPPORT_HOLD) != 0

            CallItemUi(
                id = callIds[call].orEmpty(),
                number = number,
                displayName = name,
                state = state,
                stateLabel = state.toGermanCallStateLabel(),
                connectTimeMillis = call.details?.connectTimeMillis ?: 0L,
                canHold = canHold,
                isHolding = state == Call.STATE_HOLDING,
                isIncoming = state.isRingingState()
            )
        }

        val primary = items.firstOrNull { it.isIncoming }
            ?: items.firstOrNull { it.state == Call.STATE_ACTIVE }
            ?: items.firstOrNull { it.state == Call.STATE_DIALING || it.state == Call.STATE_CONNECTING }
            ?: items.firstOrNull()
        val secondary = items.firstOrNull { it.id != primary?.id }

        val endpoints = buildEndpointOptions()
        val activeEndpoint = endpoints.firstOrNull { it.isSelected }
        val mode = AudioPreferences.current.mode

        val statusText = when {
            lastStatusNote.isNotBlank() -> lastStatusNote
            isManuallyOverriddenForCall -> "Manuell gewählt: ${activeEndpoint?.displayName ?: "Audio"}"
            mode == AudioEnforcementMode.SYSTEM_DEFAULT -> "Systemstandard aktiv"
            mode == AudioEnforcementMode.FORCE_EARPIECE -> "Ohrmuschel wird automatisch erzwungen"
            mode == AudioEnforcementMode.FORCE_SPEAKER -> "Telefonlautsprecher wird automatisch erzwungen"
            else -> ""
        }

        val uiState = InCallUiState(
            calls = items,
            primaryCall = primary,
            secondaryCall = secondary,
            isMuted = isMutedState,
            activeEndpoint = activeEndpoint,
            availableEndpoints = endpoints,
            enforcementMode = mode,
            isManuallyOverridden = isManuallyOverriddenForCall,
            enforcementStatusText = statusText
        )
        CallManager.updateState(uiState)

        if (primary != null) {
            postCallNotification(primary, activeEndpoint?.displayName)
        } else {
            clearForegroundAndNotification()
        }
    }

    @SuppressLint("MissingPermission")
    private fun postCallNotification(call: CallItemUi, audioLabel: String?) {
        val callStyleNotification = CallNotificationManager.buildCallNotification(
            context = this,
            call = call,
            audioLabel = audioLabel,
            useCallStyle = true
        )
        try {
            val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
            } else {
                0
            }
            ServiceCompat.startForeground(
                this,
                CallNotificationManager.CALL_NOTIFICATION_ID,
                callStyleNotification,
                serviceType
            )
        } catch (e: Exception) {
            Log.w(TAG, "startForeground failed, using standard notification fallback", e)
            try {
                val fallback = CallNotificationManager.buildCallNotification(
                    context = this,
                    call = call,
                    audioLabel = audioLabel,
                    useCallStyle = false
                )
                NotificationManagerCompat.from(this)
                    .notify(CallNotificationManager.CALL_NOTIFICATION_ID, fallback)
            } catch (_: Exception) {
                // Ignore if notification permission denied
            }
        }
    }

    private fun clearForegroundAndNotification() {
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
            // Ignore if service was not in foreground
        }
        CallNotificationManager.cancel(this)
    }

    private fun launchInCallUi() {
        try {
            val intent = Intent(this, InCallActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            }
            startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Direct InCallActivity launch blocked; fullScreenIntent handles lockscreen", e)
        }
    }

    private fun buildEndpointOptions(): List<AudioEndpointOption> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val active = currentCallEndpointApi34 ?: currentCallEndpoint
            val list = availableCallEndpointsApi34
            if (list.isNotEmpty()) {
                return list.map { ep ->
                    val kind = mapEndpointKind(ep.endpointType)
                    val friendlyName = when (kind) {
                        AudioEndpointKind.EARPIECE -> "Ohrmuschel (Telefon)"
                        AudioEndpointKind.SPEAKER -> "Lautsprecher (Telefon)"
                        AudioEndpointKind.WIRED_HEADSET -> "Kabel-Headset"
                        AudioEndpointKind.BLUETOOTH -> ep.endpointName.toString().ifBlank { "Bluetooth" }
                        else -> ep.endpointName.toString().ifBlank { "Audiogerät" }
                    }
                    AudioEndpointOption(
                        id = ep.identifier.toString(),
                        displayName = friendlyName,
                        kind = kind,
                        isSelected = active?.identifier == ep.identifier
                    )
                }.sortedBy { endpointSortOrder(it.kind) }
            }
        }

        // Legacy fallback (API 29-33 or before API 34 endpoints list arrives)
        @Suppress("DEPRECATION")
        val state = legacyAudioState ?: return listOf(
            AudioEndpointOption("earpiece", "Ohrmuschel (Telefon)", AudioEndpointKind.EARPIECE, true, CallAudioState.ROUTE_EARPIECE),
            AudioEndpointOption("speaker", "Lautsprecher (Telefon)", AudioEndpointKind.SPEAKER, false, CallAudioState.ROUTE_SPEAKER)
        )

        @Suppress("DEPRECATION")
        val options = mutableListOf<AudioEndpointOption>()
        @Suppress("DEPRECATION")
        val mask = state.supportedRouteMask
        @Suppress("DEPRECATION")
        val activeRoute = state.route

        @Suppress("DEPRECATION")
        if ((mask and CallAudioState.ROUTE_EARPIECE) != 0) {
            options.add(
                AudioEndpointOption(
                    id = "legacy_earpiece",
                    displayName = "Ohrmuschel (Telefon)",
                    kind = AudioEndpointKind.EARPIECE,
                    isSelected = activeRoute == CallAudioState.ROUTE_EARPIECE,
                    legacyRouteMask = CallAudioState.ROUTE_EARPIECE
                )
            )
        }
        @Suppress("DEPRECATION")
        if ((mask and CallAudioState.ROUTE_SPEAKER) != 0) {
            options.add(
                AudioEndpointOption(
                    id = "legacy_speaker",
                    displayName = "Lautsprecher (Telefon)",
                    kind = AudioEndpointKind.SPEAKER,
                    isSelected = activeRoute == CallAudioState.ROUTE_SPEAKER,
                    legacyRouteMask = CallAudioState.ROUTE_SPEAKER
                )
            )
        }
        @Suppress("DEPRECATION")
        if ((mask and CallAudioState.ROUTE_WIRED_HEADSET) != 0) {
            options.add(
                AudioEndpointOption(
                    id = "legacy_wired",
                    displayName = "Kabel-Headset",
                    kind = AudioEndpointKind.WIRED_HEADSET,
                    isSelected = activeRoute == CallAudioState.ROUTE_WIRED_HEADSET,
                    legacyRouteMask = CallAudioState.ROUTE_WIRED_HEADSET
                )
            )
        }
        @Suppress("DEPRECATION")
        if ((mask and CallAudioState.ROUTE_BLUETOOTH) != 0) {
            val btName = "Bluetooth"
            options.add(
                AudioEndpointOption(
                    id = "legacy_bt",
                    displayName = btName,
                    kind = AudioEndpointKind.BLUETOOTH,
                    isSelected = activeRoute == CallAudioState.ROUTE_BLUETOOTH,
                    legacyRouteMask = CallAudioState.ROUTE_BLUETOOTH
                )
            )
        }
        return options
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun mapEndpointKind(endpointType: Int): AudioEndpointKind = when (endpointType) {
        CallEndpoint.TYPE_EARPIECE -> AudioEndpointKind.EARPIECE
        CallEndpoint.TYPE_SPEAKER -> AudioEndpointKind.SPEAKER
        CallEndpoint.TYPE_BLUETOOTH -> AudioEndpointKind.BLUETOOTH
        CallEndpoint.TYPE_WIRED_HEADSET -> AudioEndpointKind.WIRED_HEADSET
        CallEndpoint.TYPE_STREAMING -> AudioEndpointKind.STREAMING
        else -> AudioEndpointKind.UNKNOWN
    }

    private fun endpointSortOrder(kind: AudioEndpointKind): Int = when (kind) {
        AudioEndpointKind.EARPIECE -> 0
        AudioEndpointKind.SPEAKER -> 1
        AudioEndpointKind.WIRED_HEADSET -> 2
        AudioEndpointKind.BLUETOOTH -> 3
        AudioEndpointKind.STREAMING -> 4
        AudioEndpointKind.UNKNOWN -> 5
    }

    private fun findCall(callId: String?): Call? {
        if (callId == null) return null
        return trackedCalls.firstOrNull { callIds[it] == callId }
    }

    private fun selectPrimaryCall(): Call? {
        return trackedCalls.firstOrNull { it.compatState().isRingingState() }
            ?: trackedCalls.firstOrNull { it.compatState() == Call.STATE_ACTIVE }
            ?: trackedCalls.firstOrNull()
    }

    private fun hasOnlyRingingCalls(): Boolean {
        return trackedCalls.isNotEmpty() && trackedCalls.all { it.compatState().isRingingState() }
    }

    companion object {
        private const val TAG = "KlarInCallService"
    }
}
