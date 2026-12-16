package io.github.linuxpilot.drobe

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import java.time.LocalTime
import java.time.ZonedDateTime

private const val ACTION_ALERT = "io.github.linuxpilot.drobe.MORNING_ALERT"
private const val CHANNEL = "morning"

/** Morning alert settings (SharedPreferences) and the one pending alarm. */
object Alerts {
    private fun prefs(c: Context) = c.getSharedPreferences("alerts", Context.MODE_PRIVATE)
    fun enabled(c: Context) = prefs(c).getBoolean("on", true)
    fun time(c: Context): LocalTime = prefs(c).let { LocalTime.of(it.getInt("hour", 7), it.getInt("minute", 0)) }

    fun save(c: Context, on: Boolean, time: LocalTime) {
        prefs(c).edit { putBoolean("on", on); putInt("hour", time.hour); putInt("minute", time.minute) }
        schedule(c)
    }

    /** Replaces the pending alarm with the next occurrence of the alert time, or cancels it when off. */
    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            c, 0, Intent(c, AlarmReceiver::class.java).setAction(ACTION_ALERT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        am.cancel(pi)
        if (!enabled(c)) return
        val now = ZonedDateTime.now()
        var next = now.with(time(c)).withSecond(0).withNano(0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        // ponytail: inexact alarm, can be some minutes late. Use setExactAndAllowWhileIdle only if users need the minute.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), pi)
    }

    fun canNotify(c: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun show(c: Context) {
        if (!canNotify(c)) return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Morning outfit", NotificationManager.IMPORTANCE_DEFAULT))
        // A fresh task always starts on the Today tab.
        val open = PendingIntent.getActivity(
            c, 0,
            Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Your outfit for today")
            .setContentText("Open Drobe to see 3 outfit ideas.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(1, n)
    }
}

/** Fires the morning alert, and re-plans the alarm after the alert, a reboot, a time change or an app update. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_ALERT) Alerts.show(context)
        Alerts.schedule(context)
    }
}
