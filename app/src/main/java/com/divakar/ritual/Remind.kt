package com.divakar.ritual

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Morning and evening lines per tone. */
val NUDGES: Map<String, Pair<List<String>, List<String>>> = mapOf(
    "Positive" to (listOf("A fresh day. Start with one small win", "You showed up yesterday. Again today?", "Good morning. Breakfast, water, then the gym") to
        listOf("Still time to finish today's list", "One more tick before you rest", "Log dinner, then you're done")),
    "Stoic" to (listOf("The day is yours to use", "Do what is in front of you", "Begin. Mood is not required") to
        listOf("The day is closing. Finish what you chose", "What remains is within your control", "Act now, rest after")),
    "Harsh" to (listOf("Up. The sets won't log themselves", "Excuses build nothing. Start", "Yesterday doesn't count today") to
        listOf("Your list is still open. Fix that", "Skipping tonight costs your streak", "Eat, log it, finish the day")),
)

private fun saved(context: Context) = context.getSharedPreferences("ritual", Context.MODE_PRIVATE)

/** A morning and an evening alarm, or none when reminders are off. Safe to call any number of times. */
fun schedule(context: Context) {
    val prefs = saved(context)
    val alarms = context.getSystemService(AlarmManager::class.java)
    listOf(false, true).forEach { evening ->
        val intent = Intent(context, Reminder::class.java).putExtra("evening", evening)
        val pending = PendingIntent.getBroadcast(context, if (evening) 2 else 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        alarms.cancel(pending)
        if (prefs.getString("tone", null) !in NUDGES.keys) return@forEach
        val hour = prefs.getString(if (evening) "pmHour" else "amHour", null)?.toIntOrNull()?.coerceIn(0, 23) ?: if (evening) 20 else 8
        var at = LocalDate.now().atTime(hour, 0)
        if (!at.isAfter(LocalDateTime.now())) at = at.plusDays(1)
        // shortcut: inexact alarms can drift by an hour to save battery; exact ones need an extra permission
        alarms.setInexactRepeating(AlarmManager.RTC_WAKEUP, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), AlarmManager.INTERVAL_DAY, pending)
    }
}

class Reminder : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) return schedule(context)
        val prefs = saved(context)
        val lines = NUDGES[prefs.getString("tone", null)] ?: return
        val evening = intent.getBooleanExtra("evening", false)
        val today = LocalDate.now()
        // no nagging once the day is complete
        if (evening && prefs.contains("slide:$today")) return
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val options = if (evening) lines.second else lines.first
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("reminders", "Reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val tap = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(
            if (evening) 2 else 1,
            Notification.Builder(context, "reminders").setSmallIcon(R.drawable.i_flame).setContentTitle("Ritual")
                .setContentText(options[(today.toEpochDay() % options.size).toInt()]).setContentIntent(tap).setAutoCancel(true).build(),
        )
    }
}
