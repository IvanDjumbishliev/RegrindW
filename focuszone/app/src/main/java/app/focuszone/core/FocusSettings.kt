package app.focuszone.core

enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT;

    companion object {
        fun fromStored(value: String?): ThemeMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: DARK
    }
}

data class FocusSettings(
    val defaultDurationMinutes: Int = 25,
    val motionSensitivity: Float = 0.5f,
    val allowedChances: Int = 2,
    val focusMode: FocusMode = FocusMode.STANDARD,
    val hapticsEnabled: Boolean = true,
    val soundsEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val arEnabled: Boolean = true,
    val appGuardEnabled: Boolean = false,
    val returnHomeEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val selectedPackages: Set<String> = emptySet(),
    val tiktokChatOnly: Boolean = false,
    val blockInstagramScrolling: Boolean = false,
) {
    val defaultDurationMs: Long get() = defaultDurationMinutes * 60_000L
}
