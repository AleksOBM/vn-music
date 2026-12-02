package io.github.aleksobm.vnmusic.tabs

enum class TabMoveDirection {
    LEFT,
    RIGHT
}

/**
 * Provides direction-specific compensation for keeping the insertion slot visible.
 */
interface TabMovementStrategy {
    fun leftInsertionScrollOffset(viewportWidth: Int, draggedWidth: Int): Int

    fun rightInsertionScrollOffset(viewportWidth: Int, draggedWidth: Int): Int

    fun leftDraggedTabZIndex(): Float

    fun rightDraggedTabZIndex(): Float

    fun stationaryTabZIndex(): Float

    fun leftDisplacedTabZIndex(): Float

    fun rightDisplacedTabZIndex(): Float

    fun shouldRevealLeftBoundary(): Boolean

    fun shouldRevealRightBoundary(): Boolean

    fun shouldPreviewHiddenTarget(direction: TabMoveDirection): Boolean
}

class ConfiguredTabMovementStrategy(
    private val config: TabMovementConfig
) : TabMovementStrategy {
    override fun leftInsertionScrollOffset(viewportWidth: Int, draggedWidth: Int): Int =
        centeredOffset(viewportWidth, draggedWidth) + config.leftCompensationPx

    override fun rightInsertionScrollOffset(viewportWidth: Int, draggedWidth: Int): Int =
        centeredOffset(viewportWidth, draggedWidth) + config.rightCompensationPx

    override fun leftDraggedTabZIndex(): Float = 2f

    override fun rightDraggedTabZIndex(): Float = 2f

    override fun stationaryTabZIndex(): Float = 0f

    // Keep the dragged tab above the neighbor while their animated bounds overlap.
    override fun leftDisplacedTabZIndex(): Float = 1f

    override fun rightDisplacedTabZIndex(): Float = 0f

    override fun shouldRevealLeftBoundary(): Boolean = false

    override fun shouldRevealRightBoundary(): Boolean = true

    override fun shouldPreviewHiddenTarget(direction: TabMoveDirection): Boolean =
        direction == TabMoveDirection.LEFT

    private fun centeredOffset(viewportWidth: Int, draggedWidth: Int): Int =
        (viewportWidth - draggedWidth.coerceAtLeast(1)) / -2
}
