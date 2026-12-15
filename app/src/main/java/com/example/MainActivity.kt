package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.AppNavigation
import com.example.ui.theme.PhifaLogTheme
import com.example.widget.PhifaWidgetProvider
import java.io.File

class MainActivity : ComponentActivity() {
  private var launchQuickLog by mutableStateOf(false)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    val appCtx = applicationContext
    val crashFile = File(appCtx.cacheDir, CRASH_LOG_FILE)
    val previousCrashText = runCatching {
      if (crashFile.exists() && crashFile.length() > 0L) crashFile.readText().take(4000) else null
    }.getOrNull()

    val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
      Log.e("PhifaCrashGuard", "Uncaught exception on thread ${thread.name}", throwable)
      runCatching {
        crashFile.writeText(
          "Thread: ${thread.name}\n${Log.getStackTraceString(throwable)}".take(4000)
        )
      }
      previousHandler?.uncaughtException(thread, throwable)
    }

    if (intent?.getBooleanExtra(PhifaWidgetProvider.EXTRA_QUICK_LOG, false) == true) {
      launchQuickLog = true
    }

    enableEdgeToEdge()
    setContent {
      var pendingCrashReport by mutableStateOf(previousCrashText)
      PhifaLogTheme {
        val crashReport = pendingCrashReport
        if (crashReport != null) {
          CrashRecoveryScreen(
            crashText = crashReport,
            onContinue = {
              runCatching { if (crashFile.exists()) crashFile.delete() }
              pendingCrashReport = null
            },
          )
        } else {
          AppNavigation(
            startQuickLog = launchQuickLog,
            onConsumeQuickLog = { launchQuickLog = false },
          )
        }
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

  companion object {
    const val CRASH_LOG_FILE = "phifa_last_crash.txt"
  }
}

@Composable
private fun CrashRecoveryScreen(
  crashText: String,
  onContinue: () -> Unit,
) {
  val context = LocalContext.current
  var copied by androidx.compose.runtime.remember { mutableStateOf(false) }

  Surface(
    modifier = Modifier.fillMaxSize(),
    color = MaterialTheme.colorScheme.background,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .systemBarsPadding()
        .padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Phifa Log recovered from an error",
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.error,
      )
      Text(
        text = "Copy the error details below before continuing so you can diagnose or share what caused the crash on this device.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth(),
      ) {
        Text(
          text = crashText,
          style = MaterialTheme.typography.labelSmall,
          modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = {
            runCatching {
              val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              cm.setPrimaryClip(ClipData.newPlainText("Phifa Log Crash", crashText))
              copied = true
            }
          },
          modifier = Modifier
            .weight(1f)
            .testTag("copy_crash_report_button"),
        ) {
          Text(if (copied) "Copied" else "Copy Error")
        }
        Button(
          onClick = onContinue,
          modifier = Modifier
            .weight(1f)
            .testTag("continue_after_crash_button"),
        ) {
          Text("Continue")
        }
      }
    }
  }
}
