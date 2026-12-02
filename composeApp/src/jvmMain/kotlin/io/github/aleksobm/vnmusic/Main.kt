/**
 * @fileName Main.kt
 */
package io.github.aleksobm.vnmusic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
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
import io.github.aleksobm.vnmusic.linux.createTrayMenu
import io.github.aleksobm.vnmusic.linux.showDismissiblePopup
import io.github.aleksobm.vnmusic.tabs.ApplicationConfigLoader
import io.github.aleksobm.vnmusic.tabs.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import vnmusic.composeapp.generated.resources.Res
import vnmusic.composeapp.generated.resources.app_icon
import java.awt.*
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import javax.swing.JPopupMenu
import javax.swing.JWindow
import javax.swing.SwingUtilities
import javax.swing.UIManager
import kotlin.time.Duration.Companion.milliseconds

private val trayStartupDiagnostic = runCatching {
    val startupLog = File(System.getProperty("java.io.tmpdir"), "vnmusic-startup.log")
    startupLog.appendText(
        "${System.currentTimeMillis()} MainKt loaded; Java ${System.getProperty("java.version")}\n"
    )
}

private fun createDefaultMusicTrayImage(size: Int = 64): BufferedImage {
    val image = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
    val graphics = image.createGraphics()
    try {
        graphics.setRenderingHint(
            RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON
        )
        graphics.color = Color.WHITE
        val stemWidth = size / 8
        val stemX = size * 5 / 8
        graphics.fillRoundRect(
            stemX, size / 5, stemWidth,
            size * 11 / 20, stemWidth, stemWidth
        )
        graphics.fillOval(size / 5, size * 13 / 20, size * 3 / 10, size / 5)
        graphics.fillOval(size / 2, size * 11 / 20, size * 3 / 10, size / 5)
        graphics.fillRect(
            size / 5 + size / 6, size / 5, size * 5 / 8 - (size / 5 + size / 6),
            size / 8
        )
    } finally {
        graphics.dispose()
    }
    return image
}

private fun loadTrayImageResource(): BufferedImage {
    val resource = Thread.currentThread().contextClassLoader
        .getResourceAsStream("tray/tray-icon.png")
        ?: error("Tray icon resource was not found: tray/tray-icon.png")
    return resource.use { stream ->
        ImageIO.read(stream) ?: error("Unable to decode tray/tray-icon.png")
    }
}

private fun prepareTrayImage(source: Image): BufferedImage {
    val sourceWidth = source.getWidth(null)
    val sourceHeight = source.getHeight(null)
    if (sourceWidth <= 0 || sourceHeight <= 0) {
        return createDefaultMusicTrayImage()
    }

    val sourceImage = BufferedImage(sourceWidth, sourceHeight, BufferedImage.TYPE_INT_ARGB)
    sourceImage.createGraphics().also { graphics ->
        try {
            graphics.drawImage(
                source, 0, 0, sourceWidth, sourceHeight, null
            )
        } finally {
            graphics.dispose()
        }
    }

    var left = sourceWidth
    var top = sourceHeight
    var right = 0
    var bottom = 0
    for (y in 0 until sourceHeight) {
        for (x in 0 until sourceWidth) {
            if ((sourceImage.getRGB(x, y) ushr 24) > 16) {
                left = minOf(left, x)
                top = minOf(top, y)
                right = maxOf(right, x + 1)
                bottom = maxOf(bottom, y + 1)
            }
        }
    }

    if (left == sourceWidth || top == sourceHeight) {
        return createDefaultMusicTrayImage()
    }

    // Keep a small transparent margin after removing the PNG's oversized padding.
    val margin = 8
    left = (left - margin).coerceAtLeast(0)
    top = (top - margin).coerceAtLeast(0)
    right = (right + margin).coerceAtMost(sourceWidth)
    bottom = (bottom + margin).coerceAtMost(sourceHeight)
    val croppedSource = sourceImage.getSubimage(left, top, right - left, bottom - top)

    val size = 64
    val image = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
    val graphics = image.createGraphics()
    try {
        graphics.drawImage(
            croppedSource, 2, 2, size - 4, size - 4, null
        )
    } finally {
        graphics.dispose()
    }
    return image
}

private fun resizeTrayIcon(source: Image, size: Dimension): BufferedImage {
    val image = BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB)
    val graphics = image.createGraphics()
    try {
        graphics.setRenderingHint(
            RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON
        )
        graphics.drawImage(
            source, 0, 0, size.width, size.height, null
        )
    } finally {
        graphics.dispose()
    }
    return image
}

private class AwtTrayController(
    private val onShow: () -> Unit,
    private val onExit: () -> Unit,
    private val darkTheme: () -> Boolean
) : TrayController {
    private var trayIcon: TrayIcon? = null
    private var popupAnchor: JWindow? = null

    override fun install(image: Image): Boolean {
        if (!SystemTray.isSupported()) {
            reportTrayError("SystemTray.isSupported() returned false.")
            return false
        }

        return try {
            val systemTray = SystemTray.getSystemTray()
            val traySize = systemTray.trayIconSize
            val popup = createTrayMenu(
                darkTheme = darkTheme(),
                onShow = {
                    hidePopup()
                    onShow()
                },
                onExit = {
                    hidePopup()
                    onExit()
                }
            )
            val icon = TrayIcon(resizeTrayIcon(image, traySize), "VN Music").apply {
                isImageAutoSize = false
                addActionListener { onShow() }
                addMouseListener(object : MouseAdapter() {
                    override fun mousePressed(event: MouseEvent) {
                        showPopup(event, popup)
                    }

                    override fun mouseReleased(event: MouseEvent) {
                        showPopup(event, popup)
                    }
                })
            }

            systemTray.add(icon)
            trayIcon = icon
            writeTrayLog("Tray icon installed successfully.")
            true
        } catch (error: Exception) {
            reportTrayError("Unable to add the icon to the system tray.", error)
            false
        }
    }

    private fun reportTrayError(message: String, error: Exception? = null) {
        val details = buildString {
            appendLine(message)
            error?.let {
                appendLine("${it::class.java.name}: ${it.message}")
                it.stackTrace.forEach { frame -> appendLine("\tat $frame") }
            }
        }
        writeTrayLog(details)
        System.err.println(details)
    }

    private fun writeTrayLog(message: String) {
        val logFiles = listOf(
            File(System.getProperty("user.home"), "VN Music/tray-error.log"),
            File(System.getProperty("java.io.tmpdir"), "vn-music-tray-error.log")
        )
        logFiles.forEach { logFile ->
            runCatching {
                logFile.parentFile?.mkdirs()
                logFile.appendText("${System.currentTimeMillis()} $message\n")
            }
        }
    }

    override fun showError(message: String) {
        runCatching {
            trayIcon?.displayMessage(
                "VN Music", message, TrayIcon.MessageType.ERROR
            )
        }
    }

    override fun dispose() {
        trayIcon?.let { icon ->
            runCatching { SystemTray.getSystemTray().remove(icon) }
        }
        trayIcon = null
        hidePopup()
    }

    private fun showPopup(event: MouseEvent, popup: JPopupMenu) {
        if (!SwingUtilities.isRightMouseButton(event) && !event.isPopupTrigger) return
        val location = MouseInfo.getPointerInfo()?.location ?: return
        popupAnchor = showDismissiblePopup(popup, location.x, location.y)
    }

    private fun hidePopup() {
        popupAnchor?.let { anchor ->
            anchor.isVisible = false
            anchor.dispose()
        }
        popupAnchor = null
    }
}

private class FallbackTrayController(
    private val primary: TrayController,
    private val fallback: TrayController
) : TrayController {
    private var active: TrayController? = null

    override fun install(image: Image): Boolean {
        active = if (primary.install(image)) primary else fallback.takeIf { it.install(image) }
        return active != null
    }

    override fun showError(message: String) {
        active?.showError(message)
    }

    override fun dispose() {
        primary.dispose()
        fallback.dispose()
        active = null
    }
}

private val windowsAwtConfigured = Unit.apply {
    if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) {
        System.setProperty("java.awt.headless", "false")
    }
}

fun main() = application {
    val applicationConfig = remember { ApplicationConfigLoader.load() }
    val windowState = rememberWindowState(
        width = 420.dp,
        height = 700.dp,
        position = WindowPosition(Alignment.Center)
    )
    val useDarkTheme = remember(applicationConfig.themeMode) {
        mutableStateOf(
            when (applicationConfig.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemDarkTheme()
            }
        )
    }
    val windowRef = remember { mutableStateOf<java.awt.Window?>(null) }
    val trayReady = remember { mutableStateOf(false) }
    val closeScope = rememberCoroutineScope()
    val isLinux = remember {
        System.getProperty("os.name").contains("linux", ignoreCase = true)
    }
    lateinit var trayController: TrayController
    remember {
        runCatching {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName())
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

    androidx.compose.runtime.DisposableEffect(trayImage) {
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
        // Используем сгенерированный ресурс
        icon = painterResource(Res.drawable.app_icon)
    ) {
        windowRef.value = window
        window.minimumSize = Dimension(350, 500)

        if (applicationConfig.themeMode == ThemeMode.SYSTEM) {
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
            colorScheme = if (useDarkTheme.value) darkColorScheme()
            else lightColorScheme()
        ) {
            Surface(modifier = Modifier.fillMaxSize()) {
                App(tabMovementConfig = applicationConfig.tabMovement)
            }
        }
    }
}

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

private fun isSystemDarkTheme(): Boolean {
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
