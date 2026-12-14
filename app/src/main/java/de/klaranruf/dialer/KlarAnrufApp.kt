package de.klaranruf.dialer

import android.app.Application
import de.klaranruf.dialer.audio.AudioPreferences
import de.klaranruf.dialer.telecom.CallNotificationManager

class KlarAnrufApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AudioPreferences.init(this)
        CallNotificationManager.ensureChannels(this)
    }
}
