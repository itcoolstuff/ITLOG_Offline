package com.example.domain

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.PhifaDatabase
import com.example.data.local.toModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    when (intent.action) {
      ACTION_TRIGGER_REMINDER -> {
        val logId = intent.getStringExtra(ReminderScheduler.EXTRA_LOG_ID).orEmpty()
        val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE) ?: "Phifa Log Reminder"
        val body = intent.getStringExtra(ReminderScheduler.EXTRA_BODY) ?: "Follow-up task reminder"
        val notifId = if (logId.isNotBlank()) logId.hashCode() and 0x7FFFFFFF else 9001
        ReminderNotifier.showReminderNotification(
          context = context,
          title = title,
          body = body,
          notificationId = notifId,
        )
      }
      Intent.ACTION_BOOT_COMPLETED -> {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
          try {
            val logs = PhifaDatabase.getInstance(context.applicationContext)
              .workLogDao()
              .getAllOnce()
              .map { it.toModel() }
            ReminderScheduler.rescheduleUpcoming(context.applicationContext, logs)
          } finally {
            pendingResult.finish()
          }
        }
      }
    }
  }

  companion object {
    const val ACTION_TRIGGER_REMINDER = "com.example.ACTION_TRIGGER_REMINDER"
  }
}
