package com.keydhan.callingagent

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object FollowUpReminder {
    private const val CHANNEL_ID = "keydhan_followups"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Follow-up reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Alerts for scheduled customer follow-ups"
                }
            )
        }
    }

    fun schedule(context: Context, leadId: String, customerName: String, mobile: String, at: Long?) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, FollowUpReminderReceiver::class.java).apply {
            action = "com.keydhan.callingagent.FOLLOW_UP"
            putExtra("leadId", leadId)
            putExtra("customerName", customerName)
            putExtra("mobile", mobile)
        }
        val pending = PendingIntent.getBroadcast(context, leadId.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        alarmManager.cancel(pending)
        if (at != null && at > System.currentTimeMillis()) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }
}

class FollowUpReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        FollowUpReminder.createChannel(context)
        val leadId = intent.getStringExtra("leadId").orEmpty()
        val name = intent.getStringExtra("customerName").orEmpty().ifBlank { "Customer" }
        val mobile = intent.getStringExtra("mobile").orEmpty()
        val notification = NotificationCompat.Builder(context, "keydhan_followups")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("KeyDhan follow-up due")
            .setContentText("$name • $mobile")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Scheduled customer follow-up is due for $name. Open KeyDhan Calling Agent to update the outcome."))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        if (Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            NotificationManagerCompat.from(context).notify(leadId.hashCode(), notification)
        }
    }
}
