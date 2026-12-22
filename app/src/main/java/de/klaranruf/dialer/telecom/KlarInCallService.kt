package de.klaranruf.dialer.telecom

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.OutcomeReceiver
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.InCallService
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationManagerCompat
import de.klaranruf.dialer.InCallActivity
import de.klaranruf.dialer.audio.AudioEndpointKind
import de.klaranruf.dialer.audio.AudioEndpointOption
import de.klaranruf.dialer.audio.AudioEnforcementMode
import de.klaranruf.dialer.audio.AudioPreferences
import de.klaranruf.dialer.data.CallerInfo
import de.klaranruf.dialer.data.PhoneRepository
import java.util.IdentityHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class KlarInCallService : InCallService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val trackedCalls = mutableListOf<Call>()
    private val callIds = IdentityHashMap<Call, String>()
    private val resolvedCallerInfo = IdentityHashMap<Call, CallerInfo>()
    private val callCallbacks = IdentityHashMap<Call, Call.Callback>()
    private val idCounter = AtomicInteger(1)

    // API 34+ modern CallEndpoint state (nullable until Telecom delivers first callback!)
    private var currentCallEndpointApi34: CallEndpoint? = null
    private var availableCallEndpointsApi34: List<CallEndpoint> = emptyList()

    // API 30-33 legacy CallAudioState fallback
    @Suppress("DEPRECATION")
    private var legacyAudioState: CallAudioState? = null

    private var isMutedState: Boolean = false
    private var isManuallyOverriddenForCall: Boolean = false
    private var perCallPhoneTarget: AudioEndpointKind? = null
    private var isEnforcingInFlight: Boolean = false
    private var enforcingStartedAtMs: Long = 0L

    private val pendingEnforcementRunnables = mutableListOf<Runnable>()

    override fun onCreate() {
        super.onCreate()
        DiagLog.init(this)
        DiagLog.log(this, "KlarInCallService.onCreate()")
        AudioPreferences.init(this)
        CallNotificationManager.ensureChannels(this)
        CallManager.attachService(this)
    }

    override fun onBind(intent: Intent?): IBinder? {
        val binder = super.onBind(intent)
        DiagLog.log(this, "KlarInCallService.onBind(action=${intent?.action}) -> binder=${binder != null}")
        return binder
    }

    override fun onUnbind(intent: Intent?): Boolean {
        DiagLog.log(this, "KlarInCallService.onUnbind()")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        DiagLog.log(this, "KlarInCallService.onDestroy()")
        cancelScheduledEnforcements()
        clearCallNotification()
        trackedCalls.forEach { call ->
            runCatching { callCallbacks[call]?.let { call.unregisterCallback(it) } }
        }
        trackedCalls.clear()
        callIds.clear()
        resolvedCallerInfo.clear()
        callCallbacks.clear()
        CallManager.detachService(this)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        try {
            val initialState = call.compatState()
            DiagLog.log(this, "onCallAdded(state=$initialState, mode=${AudioPreferences.current.mode.id})")

            if (trackedCalls.isEmpty()) {
                isManuallyOverriddenForCall = false
                perCallPhoneTarget = null
            }

            val callId = "call_${idCounter.getAndIncrement()}"
            trackedCalls.add(call)
            callIds[call] = callId

            val callback = object : Call.Callback() {
                override fun onStateChanged(call: Call, state: Int) {
                    runSafely("onStateChanged") {
                        handleCallUpdated(state)
                    }
                }

                override fun onDetailsChanged(call: Call, details: Call.Details) {
                    runSafely("onDetailsChanged") {
                        resolveCallerInfoAsync(call)
                        publishStateAndNotification()
                    }
                }
            }
            callCallbacks[call] = callback
            call.registerCallback(callback)

            resolveCallerInfoAsync(call)
            publishStateAndNotification()
            launchInCallUi()

            if (!initialState.isRingingState()) {
                scheduleAudioEnforcementBurst("call_added_outgoing")
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Unexpected error in onCallAdded", t)
            DiagLog.log(this, "FEHLER onCallAdded: ${t.javaClass.simpleName}: ${t.message}")
            launchInCallUi()
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        runSafely("onCallRemoved") {
            DiagLog.log(this, "onCallRemoved()")
            callCallbacks.remove(call)?.let { runCatching { call.unregisterCallback(it) } }
            trackedCalls.remove(call)
            callIds.remove(call)
            resolvedCallerInfo.remove(call)

            if (trackedCalls.isEmpty()) {
                cancelScheduledEnforcements()
                isManuallyOverriddenForCall = false
                perCallPhoneTarget = null
                isMutedState = false
                currentCallEndpointApi34 = null
                clearCallNotification()
            }
            publishStateAndNotification()
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        super.onCallEndpointChanged(callEndpoint)
        runSafely("onCallEndpointChanged") {
            currentCallEndpointApi34 = callEndpoint
            isEnforcingInFlight = false
            val epName = safeEndpointName(callEndpoint)
            DiagLog.log(this, "onCallEndpointChanged(type=${callEndpoint.endpointType}, name=$epName)")

            val shouldReEnforce = trackedCalls.isNotEmpty() &&
                !hasOnlyRingingCalls() &&
                mayReEnforce(isExternalWireless(callEndpoint))

            if (shouldReEnforce) {
                enforceAudioPolicyIfNeeded("endpoint_changed_${callEndpoint.endpointType}")
            }
            publishStateAndNotification()
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onAvailableCallEndpointsChanged(availableEndpoints: List<CallEndpoint>) {
        super.onAvailableCallEndpointsChanged(availableEndpoints)
        runSafely("onAvailableCallEndpointsChanged") {
            availableCallEndpointsApi34 = availableEndpoints
            val summary = availableEndpoints.joinToString(",") { "${it.endpointType}:${safeEndpointName(it)}" }
            DiagLog.log(this, "onAvailableCallEndpointsChanged([$summary])")
            if (trackedCalls.isNotEmpty() && !hasOnlyRingingCalls() &&
                mayReEnforce(safeCurrentCallEndpoint()?.let { isExternalWireless(it) } == true)
            ) {
                enforceAudioPolicyIfNeeded("available_endpoints_changed")
            }
            publishStateAndNotification()
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onMuteStateChanged(isMuted: Boolean) {
        super.onMuteStateChanged(isMuted)
        runSafely("onMuteStateChanged") {
            isMutedState = isMuted
            publishStateAndNotification()
        }
    }

    @Suppress("DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        super.onCallAudioStateChanged(audioState)
        runSafely("onCallAudioStateChanged") {
            legacyAudioState = audioState
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                isMutedState = audioState.isMuted
                if (trackedCalls.isNotEmpty() && !hasOnlyRingingCalls() &&
                    mayReEnforce(audioState.route == CallAudioState.ROUTE_BLUETOOTH)
                ) {
                    enforceAudioPolicyLegacy(audioState)
                }
                publishStateAndNotification()
            }
        }
    }

    // -------------------------------------------------------------------------
    // Safe API 34+ Helpers (Android 17 / API 37 can return null for getCurrentCallEndpoint)
    // -------------------------------------------------------------------------

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun safeCurrentCallEndpoint(): CallEndpoint? {
        currentCallEndpointApi34?.let { return it }
        return try {
            // Kotlin inserts a non-null check on Java's @NonNull getCurrentCallEndpoint();
            // catching Throwable safely converts premature null on API 37 to null instead of crashing.
            currentCallEndpoint
        } catch (_: Throwable) {
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun isExternalWireless(ep: CallEndpoint): Boolean =
        ep.endpointType == CallEndpoint.TYPE_BLUETOOTH ||
            ep.endpointType == CallEndpoint.TYPE_STREAMING ||
            ep.endpointType == CallEndpoint.TYPE_UNKNOWN

    /** Wechsel auf Bluetooth im laufenden Gespräch wird nur bei aktivem Schalter zurückgenommen. */
    private fun mayReEnforce(isOnExternalWireless: Boolean): Boolean =
        !isOnExternalWireless || AudioPreferences.current.enforceOnBluetoothReconnect

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun safeEndpointName(ep: CallEndpoint): String {
        return try {
            ep.endpointName.toString()
        } catch (_: Throwable) {
            ""
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun safeEndpointId(ep: CallEndpoint): String {
        return try {
            ep.identifier.toString()
        } catch (_: Throwable) {
            "ep_${ep.endpointType}_${safeEndpointName(ep)}"
        }
    }

    private inline fun runSafely(tag: String, block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            Log.e(TAG, "Error in $tag", t)
            DiagLog.log(this, "FEHLER $tag: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    // -------------------------------------------------------------------------
    // Public Call Control Operations
    // -------------------------------------------------------------------------

    fun answerIncomingCall() {
        runSafely("answerIncomingCall") {
            val ringing = trackedCalls.firstOrNull { it.compatState().isRingingState() } ?: return
            DiagLog.log(this, "answerIncomingCall()")
            ringing.answer(VideoProfile.STATE_AUDIO_ONLY)
            scheduleAudioEnforcementBurst("answered_call")
            launchInCallUi()
        }
    }

    fun rejectOrHangup(callId: String?) {
        runSafely("rejectOrHangup") {
            val target = resolveTarget(callId) ?: return
            if (target.compatState().isRingingState()) {
                target.reject(false, null)
            } else {
                target.disconnect()
            }
        }
    }

    fun rejectWithMessage(callId: String, message: String) {
        runSafely("rejectWithMessage") {
            val target = findCall(callId)?.takeIf { it.compatState().isRingingState() } ?: return
            target.reject(true, message)
        }
    }

    fun selectPhoneAccount(callId: String, handle: PhoneAccountHandle) {
        runSafely("selectPhoneAccount") {
            findCall(callId)?.phoneAccountSelected(handle, false)
        }
    }

    fun toggleHold(callId: String?) {
        runSafely("toggleHold") {
            val target = resolveTarget(callId) ?: return
            if (target.compatState() == Call.STATE_HOLDING) {
                target.unhold()
            } else if (target.compatState() == Call.STATE_ACTIVE) {
                target.hold()
            }
        }
    }

    fun swapCalls() {
        runSafely("swapCalls") {
            val held = trackedCalls.firstOrNull { it.compatState() == Call.STATE_HOLDING }
            val active = trackedCalls.firstOrNull { it.compatState() == Call.STATE_ACTIVE }
            if (held != null) {
                held.unhold()
            } else {
                active?.hold()
            }
        }
    }

    fun toggleMute() {
        runSafely("toggleMute") {
            val nextMute = !isMutedState
            setMuted(nextMute)
            isMutedState = nextMute
            publishStateAndNotification()
        }
    }

    fun toggleSpeakerQuick() {
        runSafely("toggleSpeakerQuick") {
            val currentKind = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                safeCurrentCallEndpoint()?.let { mapEndpointKind(it.endpointType) }
            } else {
                @Suppress("DEPRECATION")
                when (legacyAudioState?.route) {
                    CallAudioState.ROUTE_SPEAKER -> AudioEndpointKind.SPEAKER
                    CallAudioState.ROUTE_EARPIECE -> AudioEndpointKind.EARPIECE
                    else -> null
                }
            }
            val targetKind = if (currentKind == AudioEndpointKind.SPEAKER) {
                AudioEndpointKind.EARPIECE
            } else {
                AudioEndpointKind.SPEAKER
            }

            DiagLog.log(this, "toggleSpeakerQuick(): $currentKind -> $targetKind")
            perCallPhoneTarget = targetKind
            isManuallyOverriddenForCall = false
            scheduleAudioEnforcementBurst("speaker_toggle_$targetKind")
            publishStateAndNotification()
        }
    }

    fun selectAudioEndpointManually(option: AudioEndpointOption) {
        runSafely("selectAudioEndpointManually") {
            DiagLog.log(this, "selectAudioEndpointManually(${option.displayName}, kind=${option.kind})")
            if (option.kind == AudioEndpointKind.EARPIECE || option.kind == AudioEndpointKind.SPEAKER) {
                perCallPhoneTarget = option.kind
                isManuallyOverriddenForCall = false
            } else {
                perCallPhoneTarget = null
                if (AudioPreferences.current.allowManualOverridePerCall) {
                    isManuallyOverriddenForCall = true
                }
            }
            cancelScheduledEnforcements()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val targetEndpoint = availableCallEndpointsApi34.firstOrNull {
                    safeEndpointId(it) == option.id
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
    }

    fun playDtmfTone(digit: Char) {
        runCatching { selectPrimaryCall()?.playDtmfTone(digit) }
    }

    fun stopDtmfTone() {
        runCatching { selectPrimaryCall()?.stopDtmfTone() }
    }

    // -------------------------------------------------------------------------
    // Automatic Phone-Audio Enforcement Engine (Extended for Hearing Aids)
    // -------------------------------------------------------------------------

    private fun handleCallUpdated(state: Int) {
        DiagLog.log(this, "callStateChanged(state=$state)")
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
        val delaysMs = longArrayOf(0L, 300L, 800L, 1500L, 3000L, 5000L)
        for (delay in delaysMs) {
            val runnable = Runnable {
                runSafely("enforceBurst_${reason}_t$delay") {
                    if (trackedCalls.isNotEmpty() && !hasOnlyRingingCalls()) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            enforceAudioPolicyIfNeeded("${reason}_t$delay")
                        } else {
                            @Suppress("DEPRECATION")
                            legacyAudioState?.let { enforceAudioPolicyLegacy(it) }
                        }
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
        perCallPhoneTarget?.let { return it }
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
        val current = safeCurrentCallEndpoint()
        val available = availableCallEndpointsApi34

        if (current != null &&
            current.endpointType == CallEndpoint.TYPE_WIRED_HEADSET &&
            !settings.overrideWiredHeadset
        ) {
            return
        }

        val desiredType = when (desiredKind) {
            AudioEndpointKind.EARPIECE -> CallEndpoint.TYPE_EARPIECE
            AudioEndpointKind.SPEAKER -> CallEndpoint.TYPE_SPEAKER
            else -> return
        }

        if (current?.endpointType == desiredType) return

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

        val now = SystemClock.elapsedRealtime()
        if (!isEnforcingInFlight || (now - enforcingStartedAtMs) > 700L) {
            DiagLog.log(this, "Enforce($trigger): ${current?.endpointType} -> ${targetEndpoint.endpointType}")
            requestEndpointApi34(targetEndpoint, isAutomaticEnforcement = true)
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun requestEndpointApi34(endpoint: CallEndpoint, isAutomaticEnforcement: Boolean) {
        if (isAutomaticEnforcement) {
            isEnforcingInFlight = true
            enforcingStartedAtMs = SystemClock.elapsedRealtime()
        }
        try {
            requestCallEndpointChange(
                endpoint,
                mainExecutor,
                object : OutcomeReceiver<Void, CallEndpointException> {
                    override fun onResult(result: Void?) {
                        runSafely("endpointChangeResult") {
                            isEnforcingInFlight = false
                            currentCallEndpointApi34 = endpoint
                            DiagLog.log(this@KlarInCallService, "EndpointChange OK -> type=${endpoint.endpointType}")
                            publishStateAndNotification()
                        }
                    }

                    override fun onError(error: CallEndpointException) {
                        runSafely("endpointChangeError") {
                            isEnforcingInFlight = false
                            DiagLog.log(this@KlarInCallService, "EndpointChange ERROR: ${error.code} ${error.message}")
                            Log.w(TAG, "requestCallEndpointChange failed: ${error.message}")
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            isEnforcingInFlight = false
            DiagLog.log(this, "EndpointChange EXCEPTION: ${t.javaClass.simpleName}: ${t.message}")
            Log.w(TAG, "requestCallEndpointChange threw exception", t)
        }
    }

    @Suppress("DEPRECATION")
    private fun enforceAudioPolicyLegacy(audioState: CallAudioState) {
        val settings = AudioPreferences.current
        if (isManuallyOverriddenForCall && settings.allowManualOverridePerCall) return

        val desiredKind = desiredPhoneEndpointKind() ?: return
        if (audioState.route == CallAudioState.ROUTE_WIRED_HEADSET && !settings.overrideWiredHeadset) {
            return
        }

        val targetRoute = when (desiredKind) {
            AudioEndpointKind.EARPIECE -> CallAudioState.ROUTE_EARPIECE
            AudioEndpointKind.SPEAKER -> CallAudioState.ROUTE_SPEAKER
            else -> return
        }

        if (audioState.route != targetRoute && (audioState.supportedRouteMask and targetRoute) != 0) {
            setAudioRoute(targetRoute)
        }
    }

    // -------------------------------------------------------------------------
    // Caller Lookup, State Publishing & Notifications
    // -------------------------------------------------------------------------

    private fun resolveCallerInfoAsync(call: Call) {
        val number = call.details?.handle?.schemeSpecificPart
        val telecomDisplayName = call.details?.callerDisplayName?.takeIf { it.isNotBlank() }
        if (telecomDisplayName != null && resolvedCallerInfo[call] == null) {
            resolvedCallerInfo[call] = CallerInfo(displayName = telecomDisplayName, photoUri = null)
        }
        if (number.isNullOrBlank()) return

        serviceScope.launch {
            val info = PhoneRepository.lookupCallerInfo(this@KlarInCallService, number)
            if (info != null) {
                resolvedCallerInfo[call] = info
                publishStateAndNotification()
            }
        }
    }

    private fun publishStateAndNotification() {
        val items = trackedCalls.map { call ->
            val state = call.compatState()
            val number = call.details?.handle?.schemeSpecificPart.orEmpty()
            val resolved = resolvedCallerInfo[call]
            val name = resolved?.displayName?.takeIf { it.isNotBlank() }
                ?: call.details?.callerDisplayName?.takeIf { it.isNotBlank() }
                ?: "Mailbox".takeIf { call.details?.handle?.scheme == PhoneAccount.SCHEME_VOICEMAIL }
                ?: number.ifBlank { "Unbekannte Nummer" }
            val capabilities = call.details?.callCapabilities ?: 0
            val canHold = (capabilities and Call.Details.CAPABILITY_HOLD) != 0 ||
                (capabilities and Call.Details.CAPABILITY_SUPPORT_HOLD) != 0

            CallItemUi(
                id = callIds[call].orEmpty(),
                number = number,
                displayName = name,
                photoUri = resolved?.photoUri,
                state = state,
                stateLabel = state.toGermanCallStateLabel(),
                connectTimeMillis = call.details?.connectTimeMillis ?: 0L,
                canHold = canHold,
                isHolding = state == Call.STATE_HOLDING,
                isIncoming = state.isRingingState(),
                canRespondViaText = (capabilities and Call.Details.CAPABILITY_RESPOND_VIA_TEXT) != 0,
                phoneAccountOptions = if (state == Call.STATE_SELECT_PHONE_ACCOUNT) {
                    loadPhoneAccountOptions()
                } else {
                    emptyList()
                }
            )
        }

        val primary = items.minByOrNull { it.state.foregroundPriority() }
        val secondary = items.firstOrNull { it.id != primary?.id }

        val endpoints = buildEndpointOptions()
        val activeEndpoint = endpoints.firstOrNull { it.isSelected }

        val uiState = InCallUiState(
            calls = items,
            primaryCall = primary,
            secondaryCall = secondary,
            isMuted = isMutedState,
            activeEndpoint = activeEndpoint,
            availableEndpoints = endpoints,
            enforcementMode = AudioPreferences.current.mode,
            isManuallyOverridden = isManuallyOverriddenForCall
        )
        CallManager.updateState(uiState)

        if (primary != null) {
            postCallNotification(primary, activeEndpoint?.displayName)
        } else {
            clearCallNotification()
        }
    }

    @SuppressLint("MissingPermission")
    private fun postCallNotification(call: CallItemUi, audioLabel: String?) {
        try {
            val notification = CallNotificationManager.buildCallNotification(
                context = this,
                call = call,
                audioLabel = audioLabel,
                useCallStyle = true
            )
            NotificationManagerCompat.from(this)
                .notify(CallNotificationManager.CALL_NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            DiagLog.log(this, "CallStyle-Notify Fallback: ${e.javaClass.simpleName}")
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
                // Ignore if POST_NOTIFICATIONS denied
            }
        }
    }

    private fun clearCallNotification() {
        runCatching { CallNotificationManager.cancel(this) }
    }

    private fun launchInCallUi() {
        try {
            val intent = Intent(this, InCallActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            }
            startActivity(intent)
            DiagLog.log(this, "launchInCallUi() -> startActivity OK")
        } catch (e: Exception) {
            DiagLog.log(this, "launchInCallUi() blockiert: ${e.javaClass.simpleName}: ${e.message}")
            Log.w(TAG, "Direct InCallActivity launch blocked; fullScreenIntent handles lockscreen", e)
        }
    }

    private fun buildEndpointOptions(): List<AudioEndpointOption> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val active = safeCurrentCallEndpoint()
            val activeId = active?.let { safeEndpointId(it) }
            val list = availableCallEndpointsApi34
            if (list.isNotEmpty()) {
                return list.map { ep ->
                    val kind = mapEndpointKind(ep.endpointType)
                    val rawName = safeEndpointName(ep)
                    val friendlyName = when (kind) {
                        AudioEndpointKind.EARPIECE -> "Telefon"
                        AudioEndpointKind.SPEAKER -> "Lautsprecher"
                        AudioEndpointKind.WIRED_HEADSET -> "Headset"
                        AudioEndpointKind.BLUETOOTH -> rawName.ifBlank { "Bluetooth" }
                        else -> rawName.ifBlank { "Audio" }
                    }
                    val epId = safeEndpointId(ep)
                    AudioEndpointOption(
                        id = epId,
                        displayName = friendlyName,
                        kind = kind,
                        isSelected = activeId != null && activeId == epId
                    )
                }.sortedBy { endpointSortOrder(it.kind) }
            }
        }

        @Suppress("DEPRECATION")
        val state = legacyAudioState ?: return listOf(
            AudioEndpointOption("earpiece", "Telefon", AudioEndpointKind.EARPIECE, true, CallAudioState.ROUTE_EARPIECE),
            AudioEndpointOption("speaker", "Lautsprecher", AudioEndpointKind.SPEAKER, false, CallAudioState.ROUTE_SPEAKER)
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
                    displayName = "Telefon",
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
                    displayName = "Lautsprecher",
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
                    displayName = "Headset",
                    kind = AudioEndpointKind.WIRED_HEADSET,
                    isSelected = activeRoute == CallAudioState.ROUTE_WIRED_HEADSET,
                    legacyRouteMask = CallAudioState.ROUTE_WIRED_HEADSET
                )
            )
        }
        @Suppress("DEPRECATION")
        if ((mask and CallAudioState.ROUTE_BLUETOOTH) != 0) {
            options.add(
                AudioEndpointOption(
                    id = "legacy_bt",
                    displayName = "Bluetooth",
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

    private fun selectPrimaryCall(): Call? =
        trackedCalls.minByOrNull { it.compatState().foregroundPriority() }

    /**
     * Ohne ID (Benachrichtigung) gilt der Vordergrund-Anruf. Ist ein ausdrücklich gemeinter Anruf schon
     * beendet, passiert nichts – auf keinen Fall darf ersatzweise ein anderes Gespräch getroffen werden.
     */
    private fun resolveTarget(callId: String?): Call? =
        if (callId == null) selectPrimaryCall() else findCall(callId)

    @SuppressLint("MissingPermission")
    private fun loadPhoneAccountOptions(): List<PhoneAccountOption> = runCatching {
        val telecomManager = getSystemService(TelecomManager::class.java)
        telecomManager.callCapablePhoneAccounts.mapIndexed { index, handle ->
            val label = telecomManager.getPhoneAccount(handle)?.label?.toString()
            PhoneAccountOption(handle, label?.takeIf { it.isNotBlank() } ?: "SIM ${index + 1}")
        }
    }.getOrElse { e ->
        DiagLog.log(this, "SIM-Liste nicht lesbar: ${e.javaClass.simpleName}")
        emptyList()
    }

    private fun hasOnlyRingingCalls(): Boolean {
        return trackedCalls.isNotEmpty() && trackedCalls.all { it.compatState().isRingingState() }
    }

    companion object {
        private const val TAG = "KlarInCallService"
    }
}
