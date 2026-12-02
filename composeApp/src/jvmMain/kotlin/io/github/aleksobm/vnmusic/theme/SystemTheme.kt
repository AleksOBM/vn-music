/**
 * @fileName SystemTheme.kt
 */
package io.github.aleksobm.vnmusic.theme

import java.io.File
import java.util.concurrent.TimeUnit

private fun gSettingsValue(schema: String, key: String): String? = try {
    ProcessBuilder("gsettings", "get", schema, key)
        .redirectErrorStream(true)
        .start()
        .inputStream
        .bufferedReader()
        .use { it.readText() }
        .trim()
        .removePrefix("'")
        .removeSuffix("'")
        .takeIf { it.isNotEmpty() }
} catch (_: Exception) {
    null
}

private fun isWindowsDarkTheme(): Boolean? {
    val key = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize"
    for (setting in listOf("AppsUseLightTheme", "SystemUsesLightTheme")) {
        val process = try {
            ProcessBuilder("reg", "query", key, "/v", setting)
                .redirectErrorStream(true)
                .start()
        } catch (_: Exception) {
            return null
        }

        if (!process.waitFor(2, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            return null
        }

        val output = process.inputStream.bufferedReader().use { it.readText() }
        val lightThemeValue = Regex(
            """$setting\s+REG_DWORD\s+0x([0-9a-f]+)""",
            RegexOption.IGNORE_CASE
        ).find(output)?.groupValues?.get(1)?.toLongOrNull(16)
        if (lightThemeValue != null) return lightThemeValue == 0L
    }
    return null
}

internal fun isSystemDarkTheme(): Boolean {
    if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) {
        return isWindowsDarkTheme() ?: false
    }

    val colorScheme = gSettingsValue(
        "org.gnome.desktop.interface",
        "color-scheme"
    )?.lowercase()
    if (colorScheme != null) {
        if (colorScheme.contains("dark")) return true
        if (colorScheme.contains("light")) return false
    }

    val gtkTheme = gSettingsValue(
        "org.gnome.desktop.interface",
        "gtk-theme"
    )?.lowercase()
    if (gtkTheme != null) {
        if (gtkTheme.contains("dark") || gtkTheme.contains("black")) return true
        if (gtkTheme.contains("light")) return false
    }

    val gtkConfig = File(System.getProperty("user.home"), ".config/gtk-3.0/settings.ini")
    if (gtkConfig.exists()) {
        val config = gtkConfig.readText().lowercase()
        if (config.contains("gtk-theme-name=adwaita-dark")) return true
        if (config.contains("gtk-theme-name=adwaita")) return false
    }

    return false
}
