/**
 * @fileName TabMovementLogger.kt
 */
package io.github.aleksobm.vnmusic.tabs

import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import java.io.File

internal object TabMovementLogger {
    private val logFile = File(System.getProperty("user.home"), "VN Music/tab-movement.log")
    @Volatile
    private var enabled = true

    fun configure(enabled: Boolean) {
        this.enabled = enabled
    }

    fun logWindowSize(
        widthDp: Float,
        heightDp: Float,
        widthPx: Int,
        heightPx: Int
    ) {
        log(
            "WINDOW sizeDp=${widthDp}x${heightDp}, " +
                    "sizePx=${widthPx}x${heightPx}"
        )
    }

    fun logConfiguration(config: TabMovementConfig) {
        log(
            "CONFIG allowLeft=${config.allowMoveLeft}, " +
                    "allowRight=${config.allowMoveRight}, " +
                    "maxTabWidthDp=${config.maxTabWidthDp}, " +
                    "leftCompensationPx=${config.leftCompensationPx}, " +
                    "rightCompensationPx=${config.rightCompensationPx}, " +
                    "autoScrollEdgePx=${config.autoScrollEdgePx}, " +
                    "autoScrollHiddenThreshold=${config.autoScrollHiddenThreshold}, " +
                    "reorderOverlapPx=${config.reorderOverlapPx}, " +
                    "placementAnimationDurationMillis=${config.placementAnimationDurationMillis}, " +
                    "reorderPauseNanos=${config.reorderPause.inWholeNanoseconds}, " +
                    "scrollWheelStepPx=${config.scrollWheelStepPx}"
        )
    }

    fun logDrag(
        phase: String,
        tabId: String,
        cursorX: Float,
        dragPosition: Float,
        dragDirection: Int,
        currentIndex: Int,
        previewTargetIndex: Int?,
        viewport: LazyListLayoutInfo,
        targetItem: LazyListItemInfo? = null,
        details: String = ""
    ) {
        val items = viewport.visibleItemsInfo.joinToString(separator = ";") {
            "${it.index}:${it.key}@${it.offset}+${it.size}"
        }
        log(
            "DRAG phase=$phase, tabId=$tabId, cursorX=$cursorX, " +
                    "dragPosition=$dragPosition, direction=$dragDirection, " +
                    "currentIndex=$currentIndex, previewTargetIndex=$previewTargetIndex, " +
                    "viewport=${viewport.viewportStartOffset}..${viewport.viewportEndOffset}, " +
                    "target=${targetItem?.let { "${it.index}@${it.offset}+${it.size}" }}, " +
                    "items=[$items]" +
                    if (details.isBlank()) "" else ", $details"
        )
    }

    fun logScroll(
        phase: String,
        targetIndex: Int,
        targetOffset: Int,
        viewport: LazyListLayoutInfo,
        deltaPx: Float = 0f,
        elapsedNanos: Long = 0L,
        speedPxPerSecond: Float = 0f,
        details: String = ""
    ) {
        log(
            "SCROLL phase=$phase, target=$targetIndex@$targetOffset, " +
                    "viewport=${viewport.viewportStartOffset}.." +
                    "${viewport.viewportEndOffset}, " +
                    "firstVisible=${viewport.visibleItemsInfo.firstOrNull()?.index}, " +
                    "deltaPx=$deltaPx, elapsedNanos=$elapsedNanos, " +
                    "speedPxPerSecond=$speedPxPerSecond" +
                    if (details.isBlank()) "" else ", $details"
        )
    }

    fun logAttachment(
        phase: String,
        tabId: String,
        cursorX: Float,
        layoutCenter: Float?,
        visualOffset: Float?,
        draggedWidth: Int,
        direction: Int,
        currentIndex: Int,
        previewTargetIndex: Int?,
        viewport: LazyListLayoutInfo,
        details: String = ""
    ) {
        val renderedCenter = layoutCenter?.let { center ->
            visualOffset?.let { center + it }
        }
        log(
            "ATTACHMENT phase=$phase, tabId=$tabId, cursorX=$cursorX, " +
                    "layoutCenter=$layoutCenter, visualOffset=$visualOffset, " +
                    "renderedCenter=$renderedCenter, draggedWidth=$draggedWidth, " +
                    "direction=$direction, currentIndex=$currentIndex, " +
                    "previewTargetIndex=$previewTargetIndex, " +
                    "viewport=${viewport.viewportStartOffset}.." +
                    viewport.viewportEndOffset +
                    if (details.isBlank()) "" else ", $details"
        )
    }

    @Synchronized
    private fun log(message: String) {
        if (!enabled) return
        runCatching {
            logFile.parentFile?.mkdirs()
            logFile.appendText("${System.currentTimeMillis()} $message\n")
        }.onFailure { error ->
            System.err.println("Unable to write tab movement log: ${error.message}")
        }
    }
}
