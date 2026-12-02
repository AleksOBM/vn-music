/**
 * @fileName Main.kt
 */
package io.github.aleksobm.vnmusic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.aleksobm.vnmusic.linux.StatusNotifierService
import io.github.aleksobm.vnmusic.linux.TrayController
import io.github.aleksobm.vnmusic.tabs.ApplicationConfigLoader
import io.github.aleksobm.vnmusic.tabs.TabMovementLogger
import io.github.aleksobm.vnmusic.theme.isSystemDarkTheme
import io.github.aleksobm.vnmusic.theme.ThemeMode
import io.github.aleksobm.vnmusic.tray.AwtTrayController
import io.github.aleksobm.vnmusic.tray.FallbackTrayController
import io.github.aleksobm.vnmusic.tray.createDefaultMusicTrayImage
import io.github.aleksobm.vnmusic.tray.loadTrayImageResource
import io.github.aleksobm.vnmusic.tray.prepareTrayImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import vnmusic.composeapp.generated.resources.Res
import vnmusic.composeapp.generated.resources.app_icon
import java.awt.Dimension
import java.awt.Window as AwtWindow
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

private val trayStartupDiagnostic = runCatching {
    val startupLog = File(System.getProperty("java.io.tmpdir"), "vnmusic-startup.log")
    startupLog.appendText(
        "${System.currentTimeMillis()} MainKt loaded; Java ${System.getProperty("java.version")}\n"
    )
}

private val windowsAwtConfigured = Unit.apply {
    if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) {
        System.setProperty("java.awt.headless", "false")
    }
}

fun main() = application {
    val applicationConfig = remember {
        ApplicationConfigLoader.load().also { config ->
            TabMovementLogger.configure(config.tabMovementLoggingEnabled)
        }
    }
    val windowState = rememberWindowState(
        width = 420.dp,
        height = 700.dp,
        position = WindowPosition(Alignment.Center)
    )
    val useDarkTheme = remember(applicationConfig.theme.themeMode) {
        mutableStateOf(
            when (applicationConfig.theme.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemDarkTheme()
                ThemeMode.BLUE, ThemeMode.SEPIA -> false
                ThemeMode.DRACULA, ThemeMode.NORD, ThemeMode.AMOLED -> true
            }
        )
    }
    val windowRef = remember { mutableStateOf<AwtWindow?>(null) }
    val trayReady = remember { mutableStateOf(false) }
    val closeScope = rememberCoroutineScope()
    val isLinux = remember {
        System.getProperty("os.name").contains("linux", ignoreCase = true)
    }
    lateinit var trayController: TrayController
    remember {
        runCatching {
            javax.swing.UIManager.setLookAndFeel(
                javax.swing.UIManager.getSystemLookAndFeelClassName()
            )
        }
    }

    fun restoreWindow() {
        windowState.isMinimized = false
        windowRef.value?.let { window ->
            window.isVisible = true
            window.toFront()
            window.requestFocus()
        }
    }

    fun notifyTrayFailure() {
        trayController.showError("Unable to minimize VN Music to the system tray.")
    }

    fun closeToTrayOrExit() {
        if (!trayReady.value) {
            notifyTrayFailure()
            exitApplication()
            return
        }

        runCatching {
            val window = windowRef.value ?: error("The application window is not available.")
            window.isVisible = false
            check(!window.isVisible)
        }.onFailure {
            notifyTrayFailure()
            closeScope.launch {
                delay(200.milliseconds)
                exitApplication()
            }
        }
    }

    trayController = remember {
        if (isLinux) {
            FallbackTrayController(
                primary = StatusNotifierService(
                    onShow = ::restoreWindow,
                    onExit = ::exitApplication,
                    darkTheme = { useDarkTheme.value }
                ),
                fallback = AwtTrayController(
                    onShow = ::restoreWindow,
                    onExit = ::exitApplication,
                    darkTheme = { useDarkTheme.value }
                )
            )
        } else {
            AwtTrayController(
                onShow = ::restoreWindow,
                onExit = ::exitApplication,
                darkTheme = { useDarkTheme.value }
            )
        }
    }
    val darkTheme = useDarkTheme.value
    val appIconPainter = painterResource(Res.drawable.app_icon)
    val trayDensity = LocalDensity.current
    val trayImage = remember(darkTheme, appIconPainter, trayDensity) {
        runCatching {
            val source = if (darkTheme) {
                loadTrayImageResource()
            } else {
                appIconPainter.toAwtImage(
                    trayDensity,
                    LayoutDirection.Ltr,
                    Size(64f, 64f)
                )
            }
            prepareTrayImage(source)
        }.getOrElse {
            createDefaultMusicTrayImage()
        }
    }

    DisposableEffect(trayImage) {
        trayReady.value = trayController.install(trayImage)
        onDispose {
            trayController.dispose()
            trayReady.value = false
        }
    }

    Window(
        visible = true,
        onCloseRequest = ::closeToTrayOrExit,
        title = "VN Music",
        state = windowState,
        icon = painterResource(Res.drawable.app_icon)
    ) {
        windowRef.value = window
        window.minimumSize = Dimension(350, 500)
        LaunchedEffect(windowState.size) {
            TabMovementLogger.logWindowSize(
                widthDp = windowState.size.width.value,
                heightDp = windowState.size.height.value,
                widthPx = window.width,
                heightPx = window.height
            )
        }

        if (applicationConfig.theme.themeMode == ThemeMode.SYSTEM) {
            LaunchedEffect(Unit) {
                while (true) {
                    useDarkTheme.value = withContext(Dispatchers.IO) {
                        isSystemDarkTheme()
                    }
                    delay(1_000.milliseconds)
                }
            }
        }

        MaterialTheme(
            colorScheme = applicationColorScheme(
                mode = applicationConfig.theme.themeMode,
                useDarkTheme = useDarkTheme.value
            )
        ) {
            Surface(modifier = Modifier.fillMaxSize()) {
                App(tabMovementConfig = applicationConfig.tabMovement)
            }
        }

    }
}

private fun applicationColorScheme(
    mode: ThemeMode,
    useDarkTheme: Boolean
): ColorScheme =
    when (mode) {
        ThemeMode.BLUE -> lightColorScheme(
            primary = Color(0xFF1565C0),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD6E4FF),
            onPrimaryContainer = Color(0xFF001B3F),
            secondary = Color(0xFF00658A),
            background = Color(0xFFF8FAFF),
            surface = Color(0xFFF8FAFF)
        )

        ThemeMode.SEPIA -> lightColorScheme(
            primary = Color(0xFF795548),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFEEDDD2),
            onPrimaryContainer = Color(0xFF2C160D),
            secondary = Color(0xFF8D6E63),
            background = Color(0xFFFFF8EE),
            surface = Color(0xFFFFF8EE)
        )

        ThemeMode.DRACULA -> darkColorScheme(
            primary = Color(0xFFBD93F9),
            onPrimary = Color(0xFF26143F),
            primaryContainer = Color(0xFF4A3670),
            onPrimaryContainer = Color(0xFFF1E7FF),
            secondary = Color(0xFFFF79C6),
            background = Color(0xFF282A36),
            surface = Color(0xFF282A36),
            surfaceVariant = Color(0xFF343746)
        )

        ThemeMode.NORD -> darkColorScheme(
            primary = Color(0xFF88C0D0),
            onPrimary = Color(0xFF003640),
            primaryContainer = Color(0xFF3B606A),
            onPrimaryContainer = Color(0xFFCFF5FF),
            secondary = Color(0xFF81A1C1),
            background = Color(0xFF2E3440),
            surface = Color(0xFF2E3440),
            surfaceVariant = Color(0xFF3B4252)
        )

        ThemeMode.AMOLED -> darkColorScheme(
            primary = Color(0xFF90CAF9),
            onPrimary = Color(0xFF003258),
            primaryContainer = Color(0xFF174A73),
            onPrimaryContainer = Color(0xFFD1E4FF),
            secondary = Color(0xFF80CBC4),
            background = Color.Black,
            surface = Color.Black,
            surfaceVariant = Color(0xFF171717)
        )

        ThemeMode.DARK, ThemeMode.SYSTEM ->
            if (useDarkTheme) darkColorScheme() else lightColorScheme()

        ThemeMode.LIGHT -> lightColorScheme()
    }
