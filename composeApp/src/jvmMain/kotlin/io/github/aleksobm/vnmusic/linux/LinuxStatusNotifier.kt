package io.github.aleksobm.vnmusic.linux

import org.freedesktop.dbus.Struct
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.annotations.Position
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.types.Variant
import java.awt.*
import java.awt.event.AWTEventListener
import java.awt.event.MouseEvent
import java.awt.image.BufferedImage
import javax.swing.*
import javax.swing.event.PopupMenuEvent
import javax.swing.event.PopupMenuListener

internal fun createTrayMenu(
    darkTheme: Boolean,
    onShow: () -> Unit,
    onExit: () -> Unit
): JPopupMenu {
    val background = if (darkTheme) Color(45, 45, 45) else Color(250, 250, 250)
    val foreground = if (darkTheme) Color(235, 235, 235) else Color(35, 35, 35)
    val border = if (darkTheme) Color(85, 85, 85) else Color(205, 205, 205)

    fun styledItem(text: String, action: () -> Unit) = JMenuItem(text).apply {
        isOpaque = true
        this.background = background
        this.foreground = foreground
        font = UIManager.getFont("Menu.font")
        addActionListener { action() }
    }

    return JPopupMenu().apply {
        isOpaque = true
        this.background = background
        this.foreground = foreground
        this.border = BorderFactory.createLineBorder(border)
        add(styledItem("Show", onShow))
        addSeparator()
        add(styledItem("Exit", onExit))
    }
}

internal fun showDismissiblePopup(popup: JPopupMenu, x: Int, y: Int): JWindow {
    val popupSize = popup.preferredSize
    val anchor = JWindow().apply {
        setSize(1, 1)
        setLocation(x, y - popupSize.height)
        isAlwaysOnTop = true
        isVisible = true
    }
    val toolkit = Toolkit.getDefaultToolkit()
    lateinit var outsideClickListener: AWTEventListener
    val popupListener = object : PopupMenuListener {
        override fun popupMenuWillBecomeVisible(event: PopupMenuEvent) = Unit

        override fun popupMenuWillBecomeInvisible(event: PopupMenuEvent) {
            toolkit.removeAWTEventListener(outsideClickListener)
            anchor.isVisible = false
            anchor.dispose()
        }

        override fun popupMenuCanceled(event: PopupMenuEvent) = Unit
    }
    outsideClickListener = AWTEventListener { event: AWTEvent ->
        if (event is MouseEvent &&
            event.id == MouseEvent.MOUSE_PRESSED
        ) {
            val component = event.component
            if (component !== anchor &&
                !SwingUtilities.isDescendingFrom(component, popup)
            ) {
                popup.isVisible = false
            }
        }
    }
    popup.addPopupMenuListener(popupListener)
    toolkit.addAWTEventListener(outsideClickListener, AWTEvent.MOUSE_EVENT_MASK)
    popup.show(anchor, 0, 0)
    return anchor
}

internal interface TrayController {
    fun install(image: Image): Boolean
    fun showError(message: String)
    fun dispose()
}

class TrayIconPixmap(
    @JvmField @Position(0) val width: Int,
    @JvmField @Position(1) val height: Int,
    @JvmField @Position(2) val pixels: ByteArray
) : Struct()

@DBusInterfaceName("org.kde.StatusNotifierWatcher")
interface StatusNotifierWatcher : DBusInterface {
    fun RegisterStatusNotifierItem(service: String)
}

@DBusInterfaceName("org.kde.StatusNotifierItem")
interface StatusNotifierItem : DBusInterface, Properties {
    fun Activate(x: Int, y: Int)
    fun ContextMenu(x: Int, y: Int)
    fun SecondaryActivate(x: Int, y: Int)
    fun Scroll(delta: Int, orientation: String)
}

internal class StatusNotifierService(
    private val onShow: () -> Unit,
    private val onExit: () -> Unit,
    private val darkTheme: () -> Boolean
) : TrayController {
    private companion object {
        const val BUS_NAME = "io.github.aleksobm.vnmusic"
        const val OBJECT_PATH = "/StatusNotifierItem"
    }

    private var connection: DBusConnection? = null
    private var popupAnchor: JWindow? = null

    override fun install(image: Image): Boolean {
        var dbus: DBusConnection? = null
        return try {
            dbus = DBusConnectionBuilder.forSessionBus().build()
            val item = object : StatusNotifierItem {
                private val properties = mapOf<String, Any>(
                    "Category" to "ApplicationStatus",
                    "Id" to "vn-music",
                    "Title" to "VN Music",
                    "Status" to "Active",
                    "WindowId" to 0,
                    "ItemIsMenu" to false,
                    "Menu" to "/",
                    "IconName" to "",
                    "IconThemePath" to "",
                    "IconPixmap" to createIconPixmaps(image)
                )

                override fun getObjectPath(): String = OBJECT_PATH

                override fun <A> Get(interfaceName: String, propertyName: String): A {
                    @Suppress("UNCHECKED_CAST")
                    return properties[propertyName] as A
                }

                private fun createIconPixmaps(image: Image): List<TrayIconPixmap> =
                    listOf(16, 22, 32).map { size ->
                        val bitmap = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
                        val graphics = bitmap.createGraphics()
                        try {
                            graphics.drawImage(image, 0, 0, size, size, null)
                        } finally {
                            graphics.dispose()
                        }
                        val pixels = ByteArray(size * size * 4)
                        var offset = 0
                        for (y in 0 until size) {
                            for (x in 0 until size) {
                                val pixel = bitmap.getRGB(x, y)
                                pixels[offset++] = (pixel ushr 24).toByte()
                                pixels[offset++] = (pixel ushr 16).toByte()
                                pixels[offset++] = (pixel ushr 8).toByte()
                                pixels[offset++] = pixel.toByte()
                            }
                        }
                        TrayIconPixmap(size, size, pixels)
                    }

                override fun <A> Set(interfaceName: String, propertyName: String, value: A) {
                }

                override fun GetAll(interfaceName: String): Map<String, Variant<*>> =
                    properties.mapValues { (name, value) ->
                        if (name == "IconPixmap") {
                            Variant(value, "a(iiay)")
                        } else {
                            Variant(value)
                        }
                    }

                override fun Activate(x: Int, y: Int) {
                    SwingUtilities.invokeLater { onShow() }
                }

                override fun ContextMenu(x: Int, y: Int) {
                    showMenu(x, y)
                }

                override fun SecondaryActivate(x: Int, y: Int) {
                    SwingUtilities.invokeLater { onShow() }
                }

                override fun Scroll(delta: Int, orientation: String) {
                }
            }

            val serviceName = "$BUS_NAME-${ProcessHandle.current().pid()}"
            dbus.requestBusName(serviceName)
            dbus.exportObject(OBJECT_PATH, item)
            dbus.getRemoteObject(
                "org.kde.StatusNotifierWatcher",
                "/StatusNotifierWatcher",
                StatusNotifierWatcher::class.java
            ).RegisterStatusNotifierItem(serviceName)
            connection = dbus
            true
        } catch (error: Throwable) {
            dbus?.disconnect()
            System.err.println("Unable to register VN Music in the KDE system tray: ${error.message}")
            error.printStackTrace(System.err)
            false
        }
    }

    override fun showError(message: String) {
        // D-Bus does not provide a portable notification API. The caller's
        // AWT fallback remains responsible for notifications when available.
    }

    override fun dispose() {
        hideMenu()
        connection?.disconnect()
        connection = null
    }

    private fun showMenu(x: Int, y: Int) {
        SwingUtilities.invokeLater {
            val popup = createTrayMenu(
                darkTheme = darkTheme(),
                onShow = {
                    hideMenu()
                    onShow()
                },
                onExit = {
                    hideMenu()
                    onExit()
                }
            )
            val pointer = MouseInfo.getPointerInfo()?.location
            val popupX = if (x != 0 || y != 0) x else pointer?.x ?: 0
            val popupY = if (x != 0 || y != 0) y else pointer?.y ?: 0
            popupAnchor = showDismissiblePopup(popup, popupX, popupY)
        }
    }

    private fun hideMenu() {
        popupAnchor?.let {
            it.isVisible = false
            it.dispose()
        }
        popupAnchor = null
    }
}
