/**
 * @fileName DroppedMedia.kt
 */
package io.github.aleksobm.vnmusic.media

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.awtTransferable
import java.awt.datatransfer.DataFlavor
import java.io.File
import java.io.InputStream
import java.io.Reader
import java.net.URL

internal data class DroppedMedia(
    val files: List<File>,
    val urls: List<String>
)

private val urlListFileExtensions = setOf("txt", "url", "m3u", "m3u8", "pls")

private fun extractUrls(text: String): List<String> {
    val urlRegex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
    return text
        .lineSequence()
        .flatMap { line ->
            val lineText = line.trim()
            if (lineText.isEmpty() || lineText.startsWith("#")) {
                emptySequence()
            } else {
                urlRegex.findAll(lineText).asSequence()
            }
        }
        .map { match ->
            match.value.trimEnd('.', ',', ';', ')', ']', '}')
        }
        .toList()
}

@OptIn(ExperimentalComposeUiApi::class)
internal fun extractDroppedMedia(event: DragAndDropEvent): DroppedMedia {
    val transferable = event.awtTransferable
    val files = if (transferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
        runCatching {
            (transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<*>)
                ?.filterIsInstance<File>()
                .orEmpty()
        }.getOrDefault(emptyList())
    } else {
        emptyList()
    }

    val droppedTextFileUrls = files
        .filter { it.isFile && it.extension.lowercase() in urlListFileExtensions }
        .flatMap { file ->
            runCatching { extractUrls(file.readText()) }.getOrDefault(emptyList())
        }

    val urls = droppedTextFileUrls + transferable.transferDataFlavors
        .filter { flavor ->
            flavor.isMimeTypeEqual("text/uri-list") ||
                    flavor.isMimeTypeEqual("text/plain") ||
                    flavor.isMimeTypeEqual("text/x-moz-url") ||
                    flavor.isMimeTypeEqual("application/x-moz-url") ||
                    flavor.isMimeTypeEqual("application/x-java-url")
        }
        .flatMap { flavor ->
            val text = runCatching {
                when (val value = transferable.getTransferData(flavor)) {
                    is String -> value
                    is URL -> value.toExternalForm()
                    is InputStream -> value.bufferedReader().use { it.readText() }
                    is Reader -> value.use { it.readText() }
                    else -> value.toString()
                }
            }.getOrNull().orEmpty()
            extractUrls(text)
        }
        .distinct()

    return DroppedMedia(files, urls)
}
