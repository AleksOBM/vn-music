package io.github.aleksobm.vnmusic.tabs

import io.github.aleksobm.vnmusic.theme.ThemeConfig

data class ApplicationConfig(
    val theme: ThemeConfig = ThemeConfig(),
    val tabMovementLoggingEnabled: Boolean = true,
    val tabMovement: TabMovementConfig = TabMovementConfig()
)
