package app.focuszone.domain.repository

import app.focuszone.core.FocusSettings
import kotlinx.coroutines.flow.StateFlow

interface SettingsRepository {
    val settings: StateFlow<FocusSettings>
    suspend fun update(transform: (FocusSettings) -> FocusSettings)
}
