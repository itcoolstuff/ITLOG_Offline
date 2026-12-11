package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.BackupCompressionProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class AppLanguage(val code: String, val nativeName: String) {
  ENGLISH("en", "English"),
  FRENCH("fr", "Français"),
  ;

  companion object {
    fun fromCode(code: String?): AppLanguage = when (code?.lowercase()) {
      "fr" -> FRENCH
      else -> ENGLISH
    }
  }
}

data class UserSettings(
  val language: AppLanguage = AppLanguage.ENGLISH,
  val savedFolderUri: String? = null,
  val savedFolderLabel: String? = null,
  val githubUsername: String = DEFAULT_GITHUB_USERNAME,
  val backupCompressionProfile: BackupCompressionProfile = BackupCompressionProfile.BALANCED,
) {
  companion object {
    const val DEFAULT_GITHUB_USERNAME = "itcoolstuff"
  }
}

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "phifa_settings")

class AppPreferences(private val context: Context) {
  private val languageKey = stringPreferencesKey("app_language")
  private val savedFolderUriKey = stringPreferencesKey("saved_folder_uri")
  private val savedFolderLabelKey = stringPreferencesKey("saved_folder_label")
  private val githubUsernameKey = stringPreferencesKey("github_username")
  private val compressionProfileKey = stringPreferencesKey("backup_compression_profile")

  val settingsFlow: Flow<UserSettings> = context.settingsDataStore.data
    .catch { e ->
      if (e is IOException) {
        emit(androidx.datastore.preferences.core.emptyPreferences())
      } else {
        throw e
      }
    }
    .map { prefs ->
      UserSettings(
        language = AppLanguage.fromCode(prefs[languageKey]),
        savedFolderUri = prefs[savedFolderUriKey]?.takeIf { it.isNotBlank() },
        savedFolderLabel = prefs[savedFolderLabelKey]?.takeIf { it.isNotBlank() },
        githubUsername = prefs[githubUsernameKey]?.takeIf { it.isNotBlank() } ?: UserSettings.DEFAULT_GITHUB_USERNAME,
        backupCompressionProfile = BackupCompressionProfile.fromCode(prefs[compressionProfileKey]),
      )
    }

  val languageFlow: Flow<AppLanguage> = settingsFlow.map { it.language }

  suspend fun setLanguage(language: AppLanguage) {
    context.settingsDataStore.edit { prefs ->
      prefs[languageKey] = language.code
    }
  }

  suspend fun setBackupCompressionProfile(profile: BackupCompressionProfile) {
    context.settingsDataStore.edit { prefs ->
      prefs[compressionProfileKey] = profile.code
    }
  }

  suspend fun setSavedFolder(uri: String?, label: String?) {
    context.settingsDataStore.edit { prefs ->
      if (uri.isNullOrBlank()) {
        prefs.remove(savedFolderUriKey)
        prefs.remove(savedFolderLabelKey)
      } else {
        prefs[savedFolderUriKey] = uri
        prefs[savedFolderLabelKey] = label ?: uri
      }
    }
  }

  suspend fun setGithubUsername(handle: String) {
    context.settingsDataStore.edit { prefs ->
      val clean = handle.trim().removePrefix("@").take(60)
      if (clean.isEmpty()) {
        prefs.remove(githubUsernameKey)
      } else {
        prefs[githubUsernameKey] = clean
      }
    }
  }

  suspend fun applyRestoredParameters(
    languageCode: String?,
    savedFolderUri: String?,
    savedFolderLabel: String?,
    githubUsername: String?,
    backupCompressionProfile: String? = null,
  ) {
    context.settingsDataStore.edit { prefs ->
      if (!languageCode.isNullOrBlank()) {
        prefs[languageKey] = AppLanguage.fromCode(languageCode).code
      }
      if (!savedFolderUri.isNullOrBlank()) {
        prefs[savedFolderUriKey] = savedFolderUri
        prefs[savedFolderLabelKey] = savedFolderLabel ?: savedFolderUri
      }
      if (!githubUsername.isNullOrBlank()) {
        prefs[githubUsernameKey] = githubUsername.trim().removePrefix("@").take(60)
      }
      if (!backupCompressionProfile.isNullOrBlank()) {
        prefs[compressionProfileKey] = BackupCompressionProfile.fromCode(backupCompressionProfile).code
      }
    }
  }
}
