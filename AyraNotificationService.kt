package com.ultron.phone

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class AyraNotificationService : NotificationListenerService() {

    companion object {
        val recentMessages = mutableListOf<Pair<String, String>>() // (sender, text)
        private val replyActions = mutableMapOf<String, Notification.Action>()

        fun replyTo(senderName: String, replyText: String, context: android.content.Context): Boolean {
            val key = replyActions.keys.firstOrNull { it.contains(senderName, ignoreCase = true) } ?: return false
            val action = replyActions[key] ?: return false
            val remoteInputs = action.remoteInputs ?: return false
            val intent = Intent()
            val bundle = Bundle()
            for (input in remoteInputs) {
                bundle.putCharSequence(input.resultKey, replyText)
            }
            RemoteInput.addResultsToIntent(remoteInputs, intent, bundle)
            return try {
                action.actionIntent.send(context, 0, intent)
                true
            } catch (e: Exception) {
                false
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val extras = sbn.notification.extras
        val title = extras.getString(Notification.EXTRA_TITLE) ?: return
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: return

        recentMessages.add(0, Pair(title, text))
        if (recentMessages.size > 10) recentMessages.removeAt(recentMessages.lastIndex)

        sbn.notification.actions?.firstOrNull { it.remoteInputs != null }?.let { action ->
            replyActions[title.lowercase()] = action
        }
    }
}
