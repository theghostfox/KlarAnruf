package de.klaranruf.dialer.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class CallActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            ACTION_ANSWER -> CallManager.answerIncomingCall(forceSpeaker = false)
            ACTION_DECLINE_OR_HANGUP -> CallManager.rejectOrHangup()
            ACTION_TOGGLE_MUTE -> CallManager.toggleMute()
            ACTION_TOGGLE_SPEAKER -> CallManager.toggleSpeakerQuick()
        }
    }

    companion object {
        const val ACTION_ANSWER = "de.klaranruf.dialer.action.ANSWER"
        const val ACTION_DECLINE_OR_HANGUP = "de.klaranruf.dialer.action.DECLINE_OR_HANGUP"
        const val ACTION_TOGGLE_MUTE = "de.klaranruf.dialer.action.TOGGLE_MUTE"
        const val ACTION_TOGGLE_SPEAKER = "de.klaranruf.dialer.action.TOGGLE_SPEAKER"
    }
}
