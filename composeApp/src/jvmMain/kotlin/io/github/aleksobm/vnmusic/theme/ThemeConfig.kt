package io.github.aleksobm.vnmusic.theme

/**
 * Configuration for the application color theme.
 */
data class ThemeConfig(
    val themeMode: ThemeMode = ThemeMode.SYSTEM
) {
    companion object {
        fun fromYaml(value: Any?): ThemeConfig =
            ThemeConfig(
                themeMode = when (value?.toString()?.trim()?.lowercase()) {
                    "light" -> ThemeMode.LIGHT
                    "dark" -> ThemeMode.DARK
                    "system" -> ThemeMode.SYSTEM
                    "blue" -> ThemeMode.BLUE
                    "sepia" -> ThemeMode.SEPIA
                    "dracula" -> ThemeMode.DRACULA
                    "nord" -> ThemeMode.NORD
                    "amoled" -> ThemeMode.AMOLED
                    else -> throw IllegalArgumentException(
                        "Theme must be one of: light, dark, system, blue, sepia, dracula, nord, amoled"
                    )
                }
            )
    }
}

enum class ThemeMode {
    LIGHT,
    DARK,
    SYSTEM,
    BLUE,
    SEPIA,
    DRACULA,
    NORD,
    AMOLED
}
