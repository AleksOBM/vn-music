/**
 * @fileName AwtTrayController.kt
 */
package io.github.aleksobm.vnmusic.tray

import io.github.aleksobm.vnmusic.linux.TrayController
import io.github.aleksobm.vnmusic.linux.createTrayMenu
import io.github.aleksobm.vnmusic.linux.showDismissiblePopup
import java.awt.Image
import java.awt.MouseInfo
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.io.File
import javax.swing.JPopupMenu
import javax.swing.JWindow
import javax.swing.SwingUtilities

internal class AwtTrayController(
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

internal class FallbackTrayController(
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
