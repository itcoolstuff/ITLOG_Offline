package com.example.domain

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.model.WorkLog
import com.example.model.WorkStatus

object ReminderScheduler {
  const val EXTRA_LOG_ID = "extra_log_id"
  const val EXTRA_TITLE = "extra_title"
  const val EXTRA_BODY = "extra_body"

  fun schedule(context: Context, log: WorkLog) {
    val triggerMs = log.reminderTriggerAtEpochMs ?: return
    if (triggerMs <= System.currentTimeMillis()) return
    if (log.id.isBlank()) return

    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val intent = Intent(context, ReminderReceiver::class.java).apply {
      action = ReminderReceiver.ACTION_TRIGGER_REMINDER
      putExtra(EXTRA_LOG_ID, log.id)
      putExtra(EXTRA_TITLE, "Reminder: ${log.department}")
      putExtra(EXTRA_BODY, log.reminderText ?: log.summary)
    }
    val requestCode = log.id.hashCode()
    val pendingIntent = PendingIntent.getBroadcast(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    runCatching {
      alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pendingIntent)
    }
  }

  fun cancel(context: Context, logId: String) {
    if (logId.isBlank()) return
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val intent = Intent(context, ReminderReceiver::class.java).apply {
      action = ReminderReceiver.ACTION_TRIGGER_REMINDER
    }
    val pendingIntent = PendingIntent.getBroadcast(
      context,
      logId.hashCode(),
      intent,
      PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
    ) ?: return
    runCatching {
      alarmManager.cancel(pendingIntent)
      pendingIntent.cancel()
    }
  }

  fun rescheduleUpcoming(context: Context, logs: List<WorkLog>) {
    val now = System.currentTimeMillis()
    logs.filter {
      it.reminderTriggerAtEpochMs != null &&
        it.reminderTriggerAtEpochMs > now &&
        it.statusEnum != WorkStatus.DONE
    }.forEach { schedule(context, it) }
  }
}
