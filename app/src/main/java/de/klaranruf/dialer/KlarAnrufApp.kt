package de.klaranruf.dialer

import android.app.Application
import de.klaranruf.dialer.audio.AudioPreferences
import de.klaranruf.dialer.telecom.CallNotificationManager
import de.klaranruf.dialer.telecom.DiagLog

class KlarAnrufApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DiagLog.init(this)
        AudioPreferences.init(this)
        CallNotificationManager.ensureChannels(this)
    }
}
