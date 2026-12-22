package de.klaranruf.dialer.data

import android.content.Context
import android.content.SharedPreferences
import android.os.UserManager

/**
 * Einstellungen im gerätegeschützten Speicher. Anders als normale SharedPreferences sind sie auch nach
 * einem Neustart vor dem ersten Entsperren lesbar – sonst stürzt die App dort bei einem Anruf ab.
 */
fun Context.bootSafePreferences(name: String): SharedPreferences {
    val deviceContext = applicationContext.createDeviceProtectedStorageContext()
    if (getSystemService(UserManager::class.java)?.isUserUnlocked == true) {
        // Übernimmt einmalig die Werte älterer App-Versionen; danach existiert die alte Datei nicht mehr
        deviceContext.moveSharedPreferencesFrom(applicationContext, name)
    }
    return deviceContext.getSharedPreferences(name, Context.MODE_PRIVATE)
}
