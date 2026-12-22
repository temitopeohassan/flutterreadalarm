package com.readalarm.readalarm

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Pushes from readalarm.net (high-priority data messages, server/src/Fcm.php).
 * Android starts ReadAlarm just for this even when it was closed, and the
 * alarm rings natively ([AlarmEngine.ringFromPush]). The push token goes
 * to the server when it changes and each time the app starts.
 */
class PushService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        AlarmEngine.log(this, "Push received: ${message.data["type"]} for ${message.data["alarm_id"]}")
        AlarmEngine.ringFromPush(this, message.data)
    }

    override fun onNewToken(token: String) {
        AlarmEngine.log(this, "New push token")
        try {
            App.state.backend.setPushToken(token)
        } catch (_: Exception) {
            // Sent when ReadAlarm next opens.
        }
    }
}
