package app.focuszone.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.focuszone.core.FocusMode
import app.focuszone.core.FocusSettings
import app.focuszone.core.ThemeMode
import app.focuszone.di.ApplicationScope
import app.focuszone.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.focusSettingsDataStore by preferencesDataStore(name = "focus_settings")

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    @ApplicationContext context: Context,
    @ApplicationScope scope: CoroutineScope,
) : SettingsRepository {
    private object Keys {
        val duration = intPreferencesKey("default_duration_minutes")
        val sensitivity = floatPreferencesKey("motion_sensitivity")
        val chances = intPreferencesKey("allowed_chances")
        val mode = stringPreferencesKey("focus_mode")
        val haptics = booleanPreferencesKey("haptics_enabled")
        val sounds = booleanPreferencesKey("sounds_enabled")
        val notifications = booleanPreferencesKey("notifications_enabled")
        val arEnabled = booleanPreferencesKey("ar_enabled")
        val appGuard = booleanPreferencesKey("app_guard_enabled")
        val returnHome = booleanPreferencesKey("return_home_enabled")
        val theme = stringPreferencesKey("theme_mode")
        val selectedPackages = stringSetPreferencesKey("selected_packages")
        val tiktokChatOnly = booleanPreferencesKey("tiktok_chat_only")
        val blockInstagramScrolling = booleanPreferencesKey("block_instagram_reels")
    }

    private val dataStore = context.focusSettingsDataStore

    override val settings: StateFlow<FocusSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferences ->
            FocusSettings(
                defaultDurationMinutes = preferences[Keys.duration] ?: 25,
                motionSensitivity = preferences[Keys.sensitivity] ?: 0.5f,
                allowedChances = preferences[Keys.chances] ?: 2,
                focusMode = FocusMode.fromStored(preferences[Keys.mode]),
                hapticsEnabled = preferences[Keys.haptics] ?: true,
                soundsEnabled = preferences[Keys.sounds] ?: true,
                notificationsEnabled = preferences[Keys.notifications] ?: true,
                arEnabled = preferences[Keys.arEnabled] ?: true,
                appGuardEnabled = preferences[Keys.appGuard] ?: false,
                returnHomeEnabled = preferences[Keys.returnHome] ?: false,
                themeMode = ThemeMode.fromStored(preferences[Keys.theme]),
                selectedPackages = preferences[Keys.selectedPackages] ?: emptySet(),
                tiktokChatOnly = preferences[Keys.tiktokChatOnly] ?: false,
                blockInstagramScrolling = preferences[Keys.blockInstagramScrolling] ?: false,
            )
        }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = FocusSettings(),
        )

    override suspend fun update(transform: (FocusSettings) -> FocusSettings) {
        dataStore.edit { preferences ->
            val current = FocusSettings(
                defaultDurationMinutes = preferences[Keys.duration] ?: 25,
                motionSensitivity = preferences[Keys.sensitivity] ?: 0.5f,
                allowedChances = preferences[Keys.chances] ?: 2,
                focusMode = FocusMode.fromStored(preferences[Keys.mode]),
                hapticsEnabled = preferences[Keys.haptics] ?: true,
                soundsEnabled = preferences[Keys.sounds] ?: true,
                notificationsEnabled = preferences[Keys.notifications] ?: true,
                arEnabled = preferences[Keys.arEnabled] ?: true,
                appGuardEnabled = preferences[Keys.appGuard] ?: false,
                returnHomeEnabled = preferences[Keys.returnHome] ?: false,
                themeMode = ThemeMode.fromStored(preferences[Keys.theme]),
                selectedPackages = preferences[Keys.selectedPackages] ?: emptySet(),
                tiktokChatOnly = preferences[Keys.tiktokChatOnly] ?: false,
                blockInstagramScrolling = preferences[Keys.blockInstagramScrolling] ?: false,
            )
            val next = transform(current)
            preferences[Keys.duration] = next.defaultDurationMinutes.coerceIn(1, 120)
            preferences[Keys.sensitivity] = next.motionSensitivity.coerceIn(0f, 1f)
            preferences[Keys.chances] = next.allowedChances.coerceIn(1, 5)
            preferences[Keys.mode] = next.focusMode.name
            preferences[Keys.haptics] = next.hapticsEnabled
            preferences[Keys.sounds] = next.soundsEnabled
            preferences[Keys.notifications] = next.notificationsEnabled
            preferences[Keys.arEnabled] = next.arEnabled
            preferences[Keys.appGuard] = next.appGuardEnabled
            preferences[Keys.returnHome] = next.returnHomeEnabled
            preferences[Keys.theme] = next.themeMode.name
            preferences[Keys.selectedPackages] = next.selectedPackages
            preferences[Keys.tiktokChatOnly] = next.tiktokChatOnly
            preferences[Keys.blockInstagramScrolling] = next.blockInstagramScrolling
        }
    }
}
