package com.example.echobox

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
object CapsuleNotificationConstants {
    const val EXTRA_MESSAGE_ID = "message_id"
    const val CHANNEL_ID = "echobox_capsules"
}
class CapsuleNotificationHelper(
    private val context: Context
) {
    fun scheduleNotification(
        messageId: Int,
        title: String,
        targetDate: Long
    ) {

        if (targetDate <= System.currentTimeMillis()) return

        val intent = Intent(
            context,
            CapsuleAlarmReceiver::class.java
        ).apply {
            putExtra(CapsuleNotificationConstants.EXTRA_MESSAGE_ID, messageId)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            messageId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )

        val alarmManager =
            context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            targetDate,
            pendingIntent
        )
    }

    fun cancelNotification(messageId: Int) {

        val intent = Intent(
            context,
            CapsuleAlarmReceiver::class.java
        )

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            messageId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )

        val alarmManager =
            context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }
}