/**
 * @fileName TrayImage.kt
 */
package io.github.aleksobm.vnmusic.tray

import java.awt.Color
import java.awt.Dimension
import java.awt.Image
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

internal fun createDefaultMusicTrayImage(size: Int = 64): BufferedImage {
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

internal fun loadTrayImageResource(): BufferedImage {
    val resource = Thread.currentThread().contextClassLoader
        .getResourceAsStream("tray/tray-icon.png")
        ?: error("Tray icon resource was not found: tray/tray-icon.png")
    return resource.use { stream ->
        ImageIO.read(stream) ?: error("Unable to decode tray/tray-icon.png")
    }
}

internal fun prepareTrayImage(source: Image): BufferedImage {
    val sourceWidth = source.getWidth(null)
    val sourceHeight = source.getHeight(null)
    if (sourceWidth <= 0 || sourceHeight <= 0) {
        return createDefaultMusicTrayImage()
    }

    val sourceImage = BufferedImage(sourceWidth, sourceHeight, BufferedImage.TYPE_INT_ARGB)
    sourceImage.createGraphics().also { graphics ->
        try {
            graphics.drawImage(source, 0, 0, sourceWidth, sourceHeight, null)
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
        graphics.drawImage(croppedSource, 2, 2, size - 4, size - 4, null)
    } finally {
        graphics.dispose()
    }
    return image
}

internal fun resizeTrayIcon(source: Image, size: Dimension): BufferedImage {
    val image = BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB)
    val graphics = image.createGraphics()
    try {
        graphics.setRenderingHint(
            RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON
        )
        graphics.drawImage(source, 0, 0, size.width, size.height, null)
    } finally {
        graphics.dispose()
    }
    return image
}
