package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "phifa_settings")

class AppPreferences(private val context: Context) {
  private val languageKey = stringPreferencesKey("app_language")

  val languageFlow: Flow<AppLanguage> = context.settingsDataStore.data
    .catch { e ->
      if (e is IOException) {
        emit(androidx.datastore.preferences.core.emptyPreferences())
      } else {
        throw e
      }
    }
    .map { prefs ->
      AppLanguage.fromCode(prefs[languageKey])
    }

  suspend fun setLanguage(language: AppLanguage) {
    context.settingsDataStore.edit { prefs ->
      prefs[languageKey] = language.code
    }
  }
}
