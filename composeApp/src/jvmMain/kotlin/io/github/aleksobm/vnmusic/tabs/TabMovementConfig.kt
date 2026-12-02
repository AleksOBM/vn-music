/**
 * Configuration for tab dragging, preview reordering, and horizontal scrolling.
 */
package io.github.aleksobm.vnmusic.tabs

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

data class TabMovementConfig(
    val allowMoveLeft: Boolean = true,
    val allowMoveRight: Boolean = true,
    val maxTabWidthDp: Int = 280,
    val leftCompensationPx: Int = 0,
    val rightCompensationPx: Int = 0,
    val autoScrollEdgePx: Int = 48,
    val autoScrollHiddenThreshold: Float = 0.3f,
    val reorderOverlapPx: Int = 10,
    val placementAnimationDurationMillis: Int = 600,
    val reorderPause: Duration = 1080.milliseconds,
    val scrollWheelStepPx: Float = 50f
) {
    init {
        require(autoScrollEdgePx >= 0)
        require(maxTabWidthDp > 0)
        require(autoScrollHiddenThreshold in 0f..1f)
        require(reorderOverlapPx > 0)
        require(placementAnimationDurationMillis >= 0)
        require(reorderPause >= Duration.ZERO)
        require(scrollWheelStepPx >= 0f)
    }
}
