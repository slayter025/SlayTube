package com.slaytercitytv.slaytube.util

import android.content.Context
import androidx.core.net.toUri
import android.content.Intent
import android.media.RingtoneManager
import android.provider.Settings

/** Ustawianie pobranego utworu jako dzwonek, alarm lub dźwięk powiadomienia. */
object Ringtones {
    const val RINGTONE = RingtoneManager.TYPE_RINGTONE
    const val ALARM = RingtoneManager.TYPE_ALARM
    const val NOTIFICATION = RingtoneManager.TYPE_NOTIFICATION

    fun canWrite(context: Context): Boolean = Settings.System.canWrite(context)

    /** Otwiera ekran systemowy, na którym użytkownik pozwala aplikacji zmieniać ustawienia systemu. */
    fun requestPermission(context: Context) {
        val i = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, ("package:" + context.packageName).toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(i) }
    }

    /** Zwraca true, gdy się udało. Bez uprawnienia otwiera ustawienia i zwraca false. */
    fun set(context: Context, uri: String, type: Int): Boolean {
        if (!canWrite(context)) {
            requestPermission(context)
            return false
        }
        return runCatching {
            RingtoneManager.setActualDefaultRingtoneUri(context, type, uri.toUri())
        }.isSuccess
    }
}
