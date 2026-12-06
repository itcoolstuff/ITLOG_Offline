package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.PhifaDatabase
import com.example.data.local.toModel
import com.example.model.WorkStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class PhifaWidgetProvider : AppWidgetProvider() {

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        updateWidgetsNow(context.applicationContext, appWidgetManager, appWidgetIds)
      } finally {
        pendingResult.finish()
      }
    }
  }

  companion object {
    const val EXTRA_QUICK_LOG = "extra_widget_quick_log"

    fun requestRefresh(context: Context) {
      val appContext = context.applicationContext
      val manager = AppWidgetManager.getInstance(appContext)
      val component = ComponentName(appContext, PhifaWidgetProvider::class.java)
      val ids = manager.getAppWidgetIds(component)
      if (ids.isEmpty()) return
      CoroutineScope(Dispatchers.IO).launch {
        updateWidgetsNow(appContext, manager, ids)
      }
    }

    private suspend fun updateWidgetsNow(
      context: Context,
      manager: AppWidgetManager,
      appWidgetIds: IntArray,
    ) {
      val logs = runCatching {
        PhifaDatabase.getInstance(context).workLogDao().getAllOnce().map { it.toModel() }
      }.getOrDefault(emptyList())

      val todayKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
      val todayCount = logs.count { it.dateKey == todayKey }
      val pendingLogs = logs.filter { it.statusEnum != WorkStatus.DONE }
      val pendingLines = pendingLogs.take(3).map { "• [${it.department}] ${it.summary}" }

      val openAppIntent = PendingIntent.getActivity(
        context,
        101,
        Intent(context, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

      val quickLogIntent = PendingIntent.getActivity(
        context,
        102,
        Intent(context, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
          putExtra(EXTRA_QUICK_LOG, true)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

      appWidgetIds.forEach { widgetId ->
        val views = RemoteViews(context.packageName, R.layout.widget_phifa_log)
        views.setTextViewText(R.id.widget_stats, "Today: $todayCount  •  Pending: ${pendingLogs.size}")
        views.setOnClickPendingIntent(R.id.widget_root, openAppIntent)
        views.setOnClickPendingIntent(R.id.widget_add_btn, quickLogIntent)

        val itemIds = listOf(R.id.widget_item_1, R.id.widget_item_2, R.id.widget_item_3)
        if (pendingLines.isEmpty()) {
          views.setTextViewText(R.id.widget_item_1, "All caught up — tap + Log to add an entry")
          views.setViewVisibility(R.id.widget_item_1, View.VISIBLE)
          views.setViewVisibility(R.id.widget_item_2, View.GONE)
          views.setViewVisibility(R.id.widget_item_3, View.GONE)
        } else {
          itemIds.forEachIndexed { idx, viewId ->
            val line = pendingLines.getOrNull(idx)
            if (line != null) {
              views.setTextViewText(viewId, line)
              views.setViewVisibility(viewId, View.VISIBLE)
            } else {
              views.setViewVisibility(viewId, View.GONE)
            }
          }
        }
        manager.updateAppWidget(widgetId, views)
      }
    }
  }
}
