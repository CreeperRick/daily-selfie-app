package nl.nyrox.daily

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class Reminder : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        schedule(context)
        Upload.enqueue(context)
        val prefs = context.getSharedPreferences("daily", Context.MODE_PRIVATE)
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            prefs.getString("last", "") == LocalDate.now().toString()) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("daily", "Daily reminder", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(context, 0,
            Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(1, Notification.Builder(context, "daily")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("Time for today's selfie")
            .setContentIntent(open).setAutoCancel(true).build())
    }

    companion object {
        fun schedule(context: Context) {
            val prefs = context.getSharedPreferences("daily", Context.MODE_PRIVATE)
            var next = LocalDate.now().atTime(prefs.getInt("hour", 19), prefs.getInt("minute", 0))
            if (!next.isAfter(LocalDateTime.now())) next = next.plusDays(1)
            val pending = PendingIntent.getBroadcast(context, 0, Intent(context, Reminder::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pending)
        }
    }
}
