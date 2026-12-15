package com.example

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppLanguage
import com.example.data.local.AppPreferences
import com.example.data.local.PhifaDatabase
import com.example.data.local.toEntity
import com.example.model.Colleague
import com.example.model.IssueType
import com.example.model.LogSource
import com.example.model.WorkLog
import com.example.model.WorkStatus
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityStartupTest {

  @get:Rule
  val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun cold_start_renders_and_navigates_all_screens_with_data_in_english_and_french() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    val today = LocalDate.now().toString()
    runBlocking {
      val db = PhifaDatabase.getInstance(ctx)
      db.colleagueDao().upsert(
        Colleague(
          id = "p1",
          name = "Nadia",
          mentionKey = "NADIA",
          roles = listOf("Finance Officer"),
          department = "FINANCE",
        ).toEntity()
      )
      db.workLogDao().upsertAll(
        listOf(
          WorkLog(
            id = "l1",
            rawText = "Fixed ERP sync @NADIA @department:FINANCE /real /30mn",
            summary = "Fixed ERP sync",
            dateKey = today,
            monthKey = today.take(7),
            department = "FINANCE",
            issueType = IssueType.REAL_EMERGENCY.name,
            peopleTags = listOf("NADIA"),
            status = WorkStatus.DONE.name,
            effortSeconds = 1800L,
            attachmentPaths = listOf("missing_photo_should_not_crash.jpg"),
            source = LogSource.CHAT.name,
          ).toEntity(),
          WorkLog(
            id = "l2",
            rawText = "Check printer",
            summary = "Check printer",
            dateKey = "bad-date-format",
            monthKey = "",
            department = "",
            issueType = "UNKNOWN_LEGACY_TYPE",
            status = "UNKNOWN_LEGACY_STATUS",
            effortSeconds = 0L,
            source = "UNKNOWN_SOURCE",
          ).toEntity(),
        )
      )
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_dashboard").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_people").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_docs").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_log").performClick()
    composeRule.waitForIdle()

    // Switch language to French and verify recomposition works without crash
    runBlocking {
      AppPreferences(ctx).setLanguage(AppLanguage.FRENCH)
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_dashboard").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_log").performClick()
    composeRule.waitForIdle()
  }
}
