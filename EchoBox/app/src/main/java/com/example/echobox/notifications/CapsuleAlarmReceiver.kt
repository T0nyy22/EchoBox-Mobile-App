package com.example.echobox.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class CapsuleAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(
        appContext: Context,
        intent: Intent
    ) {
        val messageId = intent.getIntExtra(
            CapsuleNotificationConstants.EXTRA_MESSAGE_ID,
            -1
        )

        val title = intent.getStringExtra("message_title")
            ?: "Your Time Capsule is Ready!"

        if (messageId == -1) return

        NotificationHelper.showNotification(
            appContext,
            messageId,
            title
        )
    }
}
