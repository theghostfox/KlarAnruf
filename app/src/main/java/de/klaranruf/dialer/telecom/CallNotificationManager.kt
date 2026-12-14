package de.klaranruf.dialer.telecom

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import de.klaranruf.dialer.InCallActivity
import de.klaranruf.dialer.R

object CallNotificationManager {
    const val CALL_NOTIFICATION_ID = 4201
    private const val CHANNEL_INCOMING = "klaranruf_incoming_calls"
    private const val CHANNEL_ONGOING = "klaranruf_ongoing_calls"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Sound/vibration disabled on channel because Android Telecom plays the system ringtone
        val incomingChannel = NotificationChannel(
            CHANNEL_INCOMING,
            "Eingehende Anrufe",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Vollbild-Benachrichtigung bei eingehenden Anrufen"
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val ongoingChannel = NotificationChannel(
            CHANNEL_ONGOING,
            "Laufende Anrufe",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Status laufender Telefonate und Audio-Routing"
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        manager.createNotificationChannel(incomingChannel)
        manager.createNotificationChannel(ongoingChannel)
    }

    fun buildCallNotification(
        context: Context,
        call: CallItemUi,
        audioLabel: String?,
        useCallStyle: Boolean = true
    ): Notification {
        ensureChannels(context)

        val fullScreenIntent = Intent(context, InCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            100,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val answerPendingIntent = PendingIntent.getBroadcast(
            context,
            101,
            Intent(context, CallActionReceiver::class.java).setAction(CallActionReceiver.ACTION_ANSWER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val hangupPendingIntent = PendingIntent.getBroadcast(
            context,
            102,
            Intent(context, CallActionReceiver::class.java).setAction(CallActionReceiver.ACTION_DECLINE_OR_HANGUP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isIncoming = call.state.isRingingState()
        val channelId = if (isIncoming) CHANNEL_INCOMING else CHANNEL_ONGOING
        val callerName = call.displayName.ifBlank { call.number.ifBlank { "Unbekannt" } }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_phone)
            .setContentTitle(callerName)
            .setContentText(
                if (isIncoming) {
                    "Eingehender Anruf • ${call.number}"
                } else {
                    listOfNotNull(call.stateLabel, audioLabel).joinToString(" • ")
                }
            )
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(!isIncoming)
            .setContentIntent(contentPendingIntent)

        if (isIncoming) {
            builder.setPriority(NotificationCompat.PRIORITY_MAX)
            builder.setFullScreenIntent(contentPendingIntent, true)
        } else {
            builder.setPriority(NotificationCompat.PRIORITY_LOW)
            if (call.connectTimeMillis > 0L) {
                builder.setWhen(call.connectTimeMillis)
                builder.setUsesChronometer(true)
            }
        }

        if (useCallStyle) {
            val person = Person.Builder()
                .setName(callerName)
                .setImportant(true)
                .build()
            val callStyle = if (isIncoming) {
                NotificationCompat.CallStyle.forIncomingCall(person, hangupPendingIntent, answerPendingIntent)
            } else {
                NotificationCompat.CallStyle.forOngoingCall(person, hangupPendingIntent)
            }
            builder.setStyle(callStyle)
        } else {
            if (isIncoming) {
                builder.addAction(0, "Ablehnen", hangupPendingIntent)
                builder.addAction(0, "Annehmen", answerPendingIntent)
            } else {
                builder.addAction(0, "Auflegen", hangupPendingIntent)
            }
        }

        return builder.build()
    }

    fun cancel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(CALL_NOTIFICATION_ID)
    }
}
