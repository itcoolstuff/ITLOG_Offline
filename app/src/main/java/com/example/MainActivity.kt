package com.example

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.ui.AppNavigation
import com.example.ui.theme.PhifaLogTheme
import com.example.widget.PhifaWidgetProvider

class MainActivity : ComponentActivity() {
  private var launchQuickLog by mutableStateOf(false)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
      Log.e("PhifaCrashGuard", "Uncaught exception on thread ${thread.name}", throwable)
      previousHandler?.uncaughtException(thread, throwable)
    }

    if (intent?.getBooleanExtra(PhifaWidgetProvider.EXTRA_QUICK_LOG, false) == true) {
      launchQuickLog = true
    }

    enableEdgeToEdge()
    setContent {
      PhifaLogTheme {
        AppNavigation(
          startQuickLog = launchQuickLog,
          onConsumeQuickLog = { launchQuickLog = false },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    if (intent.getBooleanExtra(PhifaWidgetProvider.EXTRA_QUICK_LOG, false)) {
      launchQuickLog = true
    }
  }
}
