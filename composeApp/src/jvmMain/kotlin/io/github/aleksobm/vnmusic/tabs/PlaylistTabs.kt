/**
 * @fileName PlaylistTabs.kt
 */
package io.github.aleksobm.vnmusic.tabs

import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PlaylistTabs(
    tabs: List<PlaylistTab>,
    activeTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    onTabClosed: (Int) -> Unit,
    onTabRenamed: (Int, String) -> Unit,
    onTabMoved: (Int, Int) -> Unit,
    tabMovementConfig: TabMovementConfig = TabMovementConfig()
) {
    if (tabs.isEmpty()) return

    val reorderPauseNanos = tabMovementConfig.reorderPause.inWholeNanoseconds
    val movementStrategy = remember(tabMovementConfig) {
        ConfiguredTabMovementStrategy(tabMovementConfig)
    }
    val listState = rememberLazyListState()
    var menuTabIndex by remember { mutableStateOf<Int?>(null) }
    var editingTabIndex by remember { mutableStateOf<Int?>(null) }
    var editedTitle by remember { mutableStateOf("") }
    var draggedTabId by remember { mutableStateOf<String?>(null) }
    var draggedDirection by remember { mutableStateOf<TabMoveDirection?>(null) }
    var draggedPointerX by remember { mutableStateOf(0f) }
    var draggedItemCenter by remember { mutableStateOf<Float?>(null) }
    var draggedItemViewportStart by remember { mutableStateOf(0) }
    val coroutineScope = rememberCoroutineScope()
    var previewTargetIndex by remember { mutableStateOf<Int?>(null) }
    val latestTabs by rememberUpdatedState(tabs)
    val displayedTabs = if (draggedTabId != null && previewTargetIndex != null) {
        val sourceIndex = tabs.indexOfFirst { it.id == draggedTabId }
        if (sourceIndex >= 0) {
            tabs.toMutableList().also { preview ->
                val draggedTab = preview.removeAt(sourceIndex)
                preview.add(previewTargetIndex!!.coerceIn(0, preview.size), draggedTab)
            }
        } else {
            tabs
        }
    } else {
        tabs
    }
    val latestDisplayedTabs by rememberUpdatedState(displayedTabs)
    val activeTabId = tabs.getOrNull(activeTabIndex)?.id
    val displayedActiveIndex = displayedTabs.indexOfFirst { it.id == activeTabId }
    val latestOnTabMoved by rememberUpdatedState(onTabMoved)
    val latestOnTabSelected by rememberUpdatedState(onTabSelected)

    LaunchedEffect(draggedTabId, previewTargetIndex) {
        val activeDraggedTabId = draggedTabId ?: return@LaunchedEffect
        if (previewTargetIndex == null) return@LaunchedEffect

        // Keep recovery outside the dragged item: LazyRow may dispose that item
        // immediately after preview reordering moves it outside the viewport.
        withFrameNanos { }
        val draggedIndex = displayedTabs.indexOfFirst {
            it.id == activeDraggedTabId
        }
        if (draggedIndex < 0) return@LaunchedEffect

        var viewport = listState.layoutInfo
        if (viewport.visibleItemsInfo.any { it.key == activeDraggedTabId }) {
            return@LaunchedEffect
        }

        TabMovementLogger.logScroll(
            phase = "preview-anchor-recovery-start",
            targetIndex = draggedIndex,
            targetOffset = 0,
            viewport = viewport,
            details = "draggedItem=$activeDraggedTabId, direction=$draggedDirection, " +
                    "mode=frame-limited"
        )
        val recoveryStartNanos = System.nanoTime()
        var previousFrameNanos = recoveryStartNanos
        val recoveryDirection = if (
            draggedIndex < (viewport.visibleItemsInfo.firstOrNull()?.index ?: draggedIndex)
        ) {
            -1f
        } else {
            1f
        }
        var recovered = false
        while (!recovered) {
            val frameNanos = withFrameNanos { it }
            if (frameNanos - recoveryStartNanos > 2_000_000_000L) break
            val elapsedNanos = max(frameNanos - previousFrameNanos, 1L)
            val step = min(
                12f,
                120f * elapsedNanos / 1_000_000_000f
            )
            listState.scrollBy(recoveryDirection * step)
            viewport = listState.layoutInfo
            recovered = viewport.visibleItemsInfo.any {
                it.key == activeDraggedTabId
            }
            previousFrameNanos = frameNanos
        }
        viewport = listState.layoutInfo
        TabMovementLogger.logScroll(
            phase = "preview-anchor-recovery-end",
            targetIndex = draggedIndex,
            targetOffset = 0,
            viewport = viewport,
            details = "draggedItem=$activeDraggedTabId, " +
                    "visible=${viewport.visibleItemsInfo.any { it.key == activeDraggedTabId }}, " +
                    "elapsedNanos=${System.nanoTime() - recoveryStartNanos}"
        )
    }

    LaunchedEffect(tabMovementConfig) {
        TabMovementLogger.logConfiguration(tabMovementConfig)
    }

    // Обработка колеса мыши для горизонтальной прокрутки
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .onPointerEvent(PointerEventType.Scroll) { event ->
                val delta = event.changes.first().scrollDelta.y
                // Прокручиваем вправо/влево в зависимости от направления колеса
                if (delta > 0f) {
                    listState.dispatchRawDelta(tabMovementConfig.scrollWheelStepPx) // вправо
                } else if (delta < 0f) {
                    listState.dispatchRawDelta(-tabMovementConfig.scrollWheelStepPx) // влево
                }
            }
    ) {
        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentPadding = PaddingValues(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(
                count = displayedTabs.size,
                key = { index -> displayedTabs[index].id }
            ) { index ->
                val tab = displayedTabs[index]
                val tabIndex = tabs.indexOfFirst { it.id == tab.id }
                val isActive = index == displayedActiveIndex
                val tabShape = RoundedCornerShape(14.dp)
                val isDragged = tab.id == draggedTabId
                val isDisplaced = !isDragged &&
                        previewTargetIndex != null &&
                        when (draggedDirection) {
                            TabMoveDirection.LEFT -> index == previewTargetIndex!! + 1
                            TabMoveDirection.RIGHT -> index == previewTargetIndex!! - 1
                            null -> false
                        }
                val itemZIndex = when {
                    isDisplaced && draggedDirection == TabMoveDirection.LEFT ->
                        movementStrategy.leftDisplacedTabZIndex()

                    isDisplaced && draggedDirection == TabMoveDirection.RIGHT ->
                        movementStrategy.rightDisplacedTabZIndex()

                    !isDragged -> movementStrategy.stationaryTabZIndex()
                    draggedDirection == TabMoveDirection.LEFT ->
                        movementStrategy.leftDraggedTabZIndex()

                    else -> movementStrategy.rightDraggedTabZIndex()
                }
                val animatePlacement = previewTargetIndex == null || isDisplaced
                Box(
                    modifier = Modifier.animateItem(
                        placementSpec = if (isDragged || !animatePlacement) {
                            null
                        } else {
                            tween(tabMovementConfig.placementAnimationDurationMillis)
                        }
                    )
                        .zIndex(itemZIndex)
                ) {
                    Surface(
                        shape = tabShape,
                        color = if (isActive) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .offset {
                                if (isDragged) {
                                    val layoutInfo = listState.layoutInfo
                                    val item = layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.key == tab.id }
                                    val itemCenter = item?.let { it.offset + it.size / 2f }
                                        ?: draggedItemCenter?.let {
                                            it + draggedItemViewportStart -
                                                    layoutInfo.viewportStartOffset
                                        }
                                    IntOffset(
                                        x = if (itemCenter != null) {
                                            (draggedPointerX - itemCenter).roundToInt()
                                        } else {
                                            0
                                        },
                                        y = 0
                                    )
                                } else {
                                    IntOffset.Zero
                                }
                            }
                            .zIndex(itemZIndex)
                            .alpha(if (isDragged) 0.7f else 1f)
                            .border(
                                width = if (isDragged) 2.dp else 1.dp,
                                color = if (isActive) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline,
                                shape = tabShape
                            )
                            .clickable { onTabSelected(tabIndex) }
                            .pointerHoverIcon(PointerIcon.Hand)
                            .pointerInput(tab.id) {
                                var dragPosition = 0f
                                var draggedWidth = 0
                                var lastDragPosition = 0f
                                var lastDragEventNanos = 0L
                                var dragSpeedPxPerSecond = 0f
                                var dragDirection = 0
                                var nextAutoScrollTimeNanos = 0L
                                var nextReorderTimeNanos = 0L
                                var mustScrollBeforeReorder = false
                                var scrollJob: Job? = null
                                var lastVisualOffset: Float? = null
                                var lastAttachmentLogNanos = 0L

                                suspend fun smoothScrollByAtDragSpeed(delta: Float) {
                                    if (abs(delta) <= 0.5f) return
                                    val speed = dragSpeedPxPerSecond.takeIf { it > 1f } ?: 120f
                                    var remaining = delta
                                    var previousFrameNanos = withFrameNanos { it }
                                    while (abs(remaining) > 0.5f) {
                                        val frameNanos = withFrameNanos { it }
                                        val frameElapsedNanos = max(
                                            frameNanos - previousFrameNanos,
                                            1L
                                        )
                                        val maxStep = speed * frameElapsedNanos /
                                                1_000_000_000f
                                        val step = min(abs(remaining), maxStep)
                                        listState.scrollBy(if (remaining > 0f) step else -step)
                                        remaining += if (remaining > 0f) -step else step
                                        previousFrameNanos = frameNanos
                                    }
                                }

                                fun revealItemAfterLayout(
                                    index: Int,
                                    offset: Int,
                                    delayMillis: Int = 0,
                                    reason: String = "preview",
                                    targetKey: Any? = null,
                                    draggedInsertionOffset: Int? = null
                                ) {
                                    scrollJob?.cancel()
                                    scrollJob = coroutineScope.launch {
                                        // Restore the dragged tab before delaying the
                                        // neighboring reveal, so a quick release cannot leave it
                                        // outside the viewport.
                                        withFrameNanos { }
                                        var viewport = listState.layoutInfo
                                        if (draggedInsertionOffset != null) {
                                            var draggedItem = viewport.visibleItemsInfo
                                                .firstOrNull { it.key == tab.id }
                                            if (draggedItem == null) {
                                                val draggedIndex = latestDisplayedTabs
                                                    .indexOfFirst { it.id == tab.id }
                                                if (draggedIndex >= 0) {
                                                    // Recover the drag anchor frame by frame so a
                                                    // hidden item does not jump into the viewport.
                                                    val recoveryStartNanos = System.nanoTime()
                                                    var previousFrameNanos = recoveryStartNanos
                                                    val recoveryDurationNanos = max(
                                                        tabMovementConfig
                                                            .placementAnimationDurationMillis
                                                            .toLong() * 2_000_000L,
                                                        1_000_000_000L
                                                    )
                                                    while (draggedItem == null) {
                                                        val frameNanos = withFrameNanos { it }
                                                        if (frameNanos - recoveryStartNanos >
                                                            recoveryDurationNanos
                                                        ) {
                                                            break
                                                        }
                                                        viewport = listState.layoutInfo
                                                        val firstVisibleIndex =
                                                            viewport.visibleItemsInfo
                                                                .firstOrNull()?.index
                                                                ?: draggedIndex
                                                        val recoveryDirection =
                                                            if (dragDirection != 0) {
                                                                dragDirection.toFloat()
                                                            } else if (draggedIndex <
                                                                firstVisibleIndex
                                                            ) {
                                                                -1f
                                                            } else {
                                                                1f
                                                            }
                                                        val recoverySpeed =
                                                            dragSpeedPxPerSecond.takeIf { it > 1f }
                                                                ?: 120f
                                                        val frameElapsedNanos = max(
                                                            frameNanos - previousFrameNanos,
                                                            1L
                                                        )
                                                        val recoveryStep = min(
                                                            12f,
                                                            recoverySpeed * frameElapsedNanos /
                                                                    1_000_000_000f
                                                        )
                                                        if (recoveryStep > 0f) {
                                                            listState.scrollBy(
                                                                recoveryDirection * recoveryStep
                                                            )
                                                        }
                                                        previousFrameNanos = frameNanos
                                                        viewport = listState.layoutInfo
                                                        draggedItem = viewport.visibleItemsInfo
                                                            .firstOrNull { it.key == tab.id }
                                                    }
                                                    TabMovementLogger.logScroll(
                                                        phase = "ensure-visible-recovery",
                                                        targetIndex = draggedIndex,
                                                        targetOffset = draggedInsertionOffset,
                                                        viewport = viewport,
                                                        elapsedNanos =
                                                            System.nanoTime() - recoveryStartNanos,
                                                        details = "draggedItem=${tab.id}, " +
                                                                "reason=$reason, " +
                                                                "speedPxPerSecond=" +
                                                                dragSpeedPxPerSecond
                                                    )
                                                }
                                            }
                                            if (draggedItem != null) {
                                                val correction =
                                                    (draggedItem.offset - draggedInsertionOffset)
                                                        .toFloat()
                                                if (abs(correction) > 0.5f) {
                                                    smoothScrollByAtDragSpeed(correction)
                                                    viewport = listState.layoutInfo
                                                    TabMovementLogger.logScroll(
                                                        phase = "preview-correction",
                                                        targetIndex = index,
                                                        targetOffset = draggedInsertionOffset,
                                                        viewport = viewport,
                                                        deltaPx = correction,
                                                        details = "draggedItem=${tab.id}"
                                                    )
                                                }
                                            }
                                        }
                                        if (delayMillis > 0) {
                                            delay(delayMillis.toLong().milliseconds)
                                        }
                                        withFrameNanos { }
                                        viewport = listState.layoutInfo
                                        var item = viewport.visibleItemsInfo
                                            .firstOrNull {
                                                if (targetKey != null) {
                                                    it.key == targetKey
                                                } else {
                                                    it.index == index
                                                }
                                            }
                                        if (item == null) {
                                                if (targetKey == tab.id) {
                                                    val draggedIndex = latestDisplayedTabs
                                                        .indexOfFirst { it.id == tab.id }
                                                    if (draggedIndex >= 0) {
                                                        listState.scrollToItem(
                                                            index = draggedIndex,
                                                            scrollOffset = offset
                                                        )
                                                        viewport = listState.layoutInfo
                                                        item = viewport.visibleItemsInfo
                                                            .firstOrNull { it.key == targetKey }
                                                        TabMovementLogger.logScroll(
                                                            phase = "ensure-visible-immediate",
                                                            targetIndex = draggedIndex,
                                                            targetOffset = offset,
                                                            viewport = viewport,
                                                            details = "draggedItem=${tab.id}"
                                                        )
                                                    }
                                                }
                                            }
                                            if (item == null) {
                                            val firstVisibleIndex =
                                                viewport.visibleItemsInfo.firstOrNull()?.index
                                                    ?: index
                                            val recoveryDirection =
                                                if (targetKey == tab.id && dragDirection != 0) {
                                                    dragDirection.toFloat()
                                                } else if (index < firstVisibleIndex) {
                                                    -1f
                                                } else {
                                                    1f
                                                }
                                            val recoveryStartNanos = System.nanoTime()
                                            var lastRecoveryLogNanos = recoveryStartNanos
                                            val recoveryDurationNanos = max(
                                                tabMovementConfig
                                                    .placementAnimationDurationMillis
                                                    .toLong() * 2_000_000L,
                                                1_000_000_000L
                                            )
                                            while (item == null) {
                                                val nowNanos = withFrameNanos { it }
                                                val elapsedNanos =
                                                    nowNanos - recoveryStartNanos
                                                if (elapsedNanos > recoveryDurationNanos) break
                                                listState.scrollBy(recoveryDirection * 12f)
                                                viewport = listState.layoutInfo
                                                item = viewport.visibleItemsInfo
                                                    .firstOrNull {
                                                        if (targetKey != null) {
                                                            it.key == targetKey
                                                        } else {
                                                            it.index == index
                                                        }
                                                    }
                                                if (nowNanos - lastRecoveryLogNanos >=
                                                    50_000_000L
                                                ) {
                                                    TabMovementLogger.logScroll(
                                                        phase = "recovery-frame",
                                                        targetIndex = index,
                                                        targetOffset = offset,
                                                        viewport = viewport,
                                                        elapsedNanos = elapsedNanos,
                                                        speedPxPerSecond =
                                                            recoveryDirection * 12f *
                                                                    1_000_000_000f /
                                                                    16_666_667f,
                                                        details = "reason=$reason, " +
                                                                "recoveryDirection=" +
                                                                recoveryDirection
                                                    )
                                                    lastRecoveryLogNanos = nowNanos
                                                }
                                            }
                                            if (item == null) {
                                                TabMovementLogger.logScroll(
                                                    phase = "recovery-failed",
                                                    targetIndex = index,
                                                    targetOffset = offset,
                                                    viewport = viewport,
                                                    elapsedNanos =
                                                        System.nanoTime() - recoveryStartNanos,
                                                    details = "reason=$reason"
                                                )
                                                return@launch
                                            }
                                            TabMovementLogger.logScroll(
                                                phase = "recovery-end",
                                                targetIndex = index,
                                                targetOffset = offset,
                                                viewport = viewport,
                                                elapsedNanos =
                                                    System.nanoTime() - recoveryStartNanos,
                                                speedPxPerSecond =
                                                    recoveryDirection * 12f *
                                                            1_000_000_000f /
                                                            16_666_667f,
                                                details = "reason=$reason"
                                            )
                                        }
                                        val resolvedItem = item ?: return@launch

                                        val targetPosition =
                                            viewport.viewportStartOffset + offset
                                        val totalDelta =
                                            resolvedItem.offset - targetPosition.toFloat()
                                        val configuredDurationNanos =
                                            tabMovementConfig.placementAnimationDurationMillis
                                                .toLong() * 1_000_000L
                                        val speedLimitPxPerSecond =
                                            dragSpeedPxPerSecond.takeIf { it > 1f }
                                        val speedLimitedDurationNanos =
                                            speedLimitPxPerSecond?.let {
                                                (abs(totalDelta) / it * 1_000_000_000f).toLong()
                                            } ?: 0L
                                        val durationNanos = max(
                                            configuredDurationNanos,
                                            speedLimitedDurationNanos.toLong()
                                        )
                                        val startNanos = System.nanoTime()
                                        var previousProgress = 0f
                                        var lastLogNanos = startNanos

                                        TabMovementLogger.logScroll(
                                            phase = "start",
                                            targetIndex = index,
                                            targetOffset = offset,
                                            viewport = viewport,
                                            deltaPx = totalDelta,
                                            elapsedNanos = 0L,
                                            speedPxPerSecond = 0f,
                                            details = "durationMillis=" +
                                                    tabMovementConfig
                                                .placementAnimationDurationMillis +
                                            ", effectiveDurationMillis=" +
                                                    durationNanos / 1_000_000L +
                                            ", dragSpeedPxPerSecond=$speedLimitPxPerSecond, " +
                                            "reason=$reason"
                                        )

                                        try {
                                            if (durationNanos <= 0L || totalDelta == 0f) {
                                                listState.scrollBy(totalDelta)
                                            } else {
                                                while (true) {
                                                    val nowNanos = withFrameNanos { it }
                                                    val elapsedNanos =
                                                        nowNanos - startNanos
                                                    val progress = min(
                                                        1f,
                                                        elapsedNanos.toFloat() /
                                                                durationNanos.toFloat()
                                                    )
                                                    val easedProgress =
                                                        FastOutSlowInEasing.transform(progress)
                                                    val easedRequested =
                                                        totalDelta * easedProgress
                                                    val requested = speedLimitPxPerSecond?.let {
                                                        val speedLimitedDistance =
                                                            it * elapsedNanos / 1_000_000_000f
                                                        easedRequested.coerceIn(
                                                            -speedLimitedDistance,
                                                            speedLimitedDistance
                                                        )
                                                    } ?: easedRequested
                                                    listState.scrollBy(
                                                        requested - previousProgress
                                                    )
                                                    previousProgress = requested

                                                    if (nowNanos - lastLogNanos >= 50_000_000L ||
                                                        progress >= 1f
                                                    ) {
                                                        val frameViewport =
                                                            listState.layoutInfo
                                                        val frameElapsed =
                                                            nowNanos - startNanos
                                                        TabMovementLogger.logScroll(
                                                            phase = "frame",
                                                            targetIndex = index,
                                                            targetOffset = offset,
                                                            viewport = frameViewport,
                                                            deltaPx = totalDelta,
                                                            elapsedNanos = frameElapsed,
                                                            speedPxPerSecond =
                                                                requested /
                                                                        max(
                                                                            frameElapsed,
                                                                            1L
                                                                        ) * 1_000_000_000f,
                                                            details = "progress=$progress, " +
                                                                    "easedProgress=$easedProgress, " +
                                                                    "positionPx=$requested"
                                                        )
                                                        lastLogNanos = nowNanos
                                                    }
                                                    if (progress >= 1f) break
                                                }
                                            }
                                            val endNanos = System.nanoTime()
                                            TabMovementLogger.logScroll(
                                                phase = "end",
                                                targetIndex = index,
                                                targetOffset = offset,
                                                viewport = listState.layoutInfo,
                                                deltaPx = totalDelta,
                                                elapsedNanos = endNanos - startNanos,
                                                speedPxPerSecond =
                                                    totalDelta /
                                                            max(
                                                                endNanos - startNanos,
                                                                1L
                                                            ) * 1_000_000_000f
                                            )
                                        } catch (error: CancellationException) {
                                            val cancelNanos = System.nanoTime()
                                            TabMovementLogger.logScroll(
                                                phase = "cancel",
                                                targetIndex = index,
                                                targetOffset = offset,
                                                viewport = listState.layoutInfo,
                                                deltaPx = totalDelta,
                                                elapsedNanos = cancelNanos - startNanos,
                                                speedPxPerSecond = previousProgress /
                                                        max(
                                                            cancelNanos - startNanos,
                                                            1L
                                                        ) * 1_000_000_000f
                                            )
                                            throw error
                                        }
                                    }
                                }

                                fun revealItem(
                                    index: Int,
                                    offset: Int,
                                    delayMillis: Int = 0,
                                    reason: String = "auto-scroll",
                                    targetKey: Any? = null,
                                    draggedInsertionOffset: Int? = null
                                ) {
                                    revealItemAfterLayout(
                                        index = index,
                                        offset = offset,
                                        delayMillis = delayMillis,
                                        reason = reason,
                                        targetKey = targetKey,
                                        draggedInsertionOffset = draggedInsertionOffset
                                    )
                                }

                                fun synchronizePreviewAfterLayout(
                                    index: Int,
                                    insertionOffset: Int
                                ) {
                                    scrollJob?.cancel()
                                    scrollJob = coroutineScope.launch {
                                        withFrameNanos { }
                                        var viewport = listState.layoutInfo
                                        val draggedItem = viewport.visibleItemsInfo.firstOrNull {
                                            it.key == tab.id
                                        }
                                        if (draggedItem != null) {
                                            val correction =
                                                (draggedItem.offset - insertionOffset).toFloat()
                                            if (abs(correction) > 0.5f) {
                                                smoothScrollByAtDragSpeed(correction)
                                                viewport = listState.layoutInfo
                                                TabMovementLogger.logScroll(
                                                    phase = "preview-correction",
                                                    targetIndex = index,
                                                    targetOffset = insertionOffset,
                                                    viewport = viewport,
                                                    deltaPx = correction,
                                                    details = "draggedItem=${tab.id}"
                                                )
                                            }
                                        } else {
                                            TabMovementLogger.logScroll(
                                                phase = "ensure-visible",
                                                targetIndex = index,
                                                targetOffset = 0,
                                                viewport = viewport,
                                                details = "draggedItemVisible=false"
                                            )
                                            revealItemAfterLayout(
                                                index = index,
                                                offset = 0,
                                                reason = "ensure-visible",
                                                targetKey = tab.id,
                                                draggedInsertionOffset = insertionOffset
                                            )
                                        }
                                    }
                                }

                                fun preserveLeftBoundaryAnchor(
                                    targetItem: androidx.compose.foundation.lazy.LazyListItemInfo,
                                    targetIndex: Int
                                ) {
                                    // Reveal the first slot instead of preserving a negative
                                    // offset that can move the dragged item outside the layout.
                                    listState.requestScrollToItem(
                                        index = 0,
                                        scrollOffset = 0
                                    )
                                    TabMovementLogger.logScroll(
                                        phase = "preview-anchor-request",
                                        targetIndex = targetIndex,
                                        targetOffset = targetItem.offset,
                                        viewport = listState.layoutInfo,
                                        deltaPx = 0f,
                                        details = "scrollOffset=0, " +
                                                "previousTargetOffset=${targetItem.offset}"
                                    )
                                }

                                detectDragGestures(
                                    onDragStart = {
                                        if (draggedTabId != null) {
                                            return@detectDragGestures
                                        }
                                        scrollJob?.cancel()
                                        scrollJob = null
                                        draggedTabId = tab.id
                                        draggedDirection = null
                                        previewTargetIndex = null
                                        val actualIndex = latestTabs.indexOfFirst { it.id == tab.id }
                                        if (actualIndex >= 0) {
                                            latestOnTabSelected(actualIndex)
                                        }
                                        val currentIndex =
                                            latestDisplayedTabs.indexOfFirst { it.id == tab.id }
                                        val item = listState.layoutInfo.visibleItemsInfo
                                            .firstOrNull { it.key == tab.id }
                                        dragPosition = item?.let { it.offset + it.size / 2f } ?: 0f
                                        draggedWidth = item?.size ?: 0
                                        draggedPointerX = dragPosition
                                        draggedItemCenter = dragPosition
                                        draggedItemViewportStart =
                                            listState.layoutInfo.viewportStartOffset
                                        lastDragPosition = dragPosition
                                        lastDragEventNanos = System.nanoTime()
                                        dragSpeedPxPerSecond = 0f
                                        dragDirection = 0
                                        lastVisualOffset = 0f
                                        lastAttachmentLogNanos = 0L
                                        nextAutoScrollTimeNanos = 0L
                                        nextReorderTimeNanos = 0L
                                        mustScrollBeforeReorder = false
                                        TabMovementLogger.logDrag(
                                            phase = "start",
                                            tabId = tab.id,
                                            cursorX = draggedPointerX,
                                            dragPosition = dragPosition,
                                            dragDirection = dragDirection,
                                            currentIndex = currentIndex,
                                            previewTargetIndex = previewTargetIndex,
                                            viewport = listState.layoutInfo,
                                            details = "draggedWidth=$draggedWidth"
                                        )
                                    },
                                    onDragCancel = {
                                        if (draggedTabId != tab.id) {
                                            return@detectDragGestures
                                        }
                                        TabMovementLogger.logDrag(
                                            phase = "cancel",
                                            tabId = tab.id,
                                            cursorX = draggedPointerX,
                                            dragPosition = dragPosition,
                                            dragDirection = dragDirection,
                                            currentIndex = latestDisplayedTabs
                                                .indexOfFirst { it.id == tab.id },
                                            previewTargetIndex = previewTargetIndex,
                                            viewport = listState.layoutInfo
                                        )
                                        scrollJob?.cancel()
                                        scrollJob = null
                                        draggedTabId = null
                                        draggedDirection = null
                                        previewTargetIndex = null
                                        draggedPointerX = 0f
                                        draggedItemCenter = null
                                        draggedItemViewportStart = 0
                                        dragPosition = 0f
                                        draggedWidth = 0
                                        lastDragPosition = 0f
                                        lastDragEventNanos = 0L
                                        dragSpeedPxPerSecond = 0f
                                        dragDirection = 0
                                        lastVisualOffset = null
                                        lastAttachmentLogNanos = 0L
                                        nextAutoScrollTimeNanos = 0L
                                        nextReorderTimeNanos = 0L
                                        mustScrollBeforeReorder = false
                                    },
                                    onDragEnd = {
                                        if (draggedTabId != tab.id) {
                                            return@detectDragGestures
                                        }
                                        scrollJob?.cancel()
                                        scrollJob = null
                                        val targetIndex = previewTargetIndex
                                        val sourceIndex = latestTabs.indexOfFirst { it.id == tab.id }
                                        val finalTargetIndex = targetIndex?.coerceIn(0, latestTabs.lastIndex)
                                        if (finalTargetIndex != null && sourceIndex >= 0) {
                                            latestOnTabMoved(sourceIndex, finalTargetIndex)
                                        }
                                        TabMovementLogger.logDrag(
                                            phase = "end",
                                            tabId = tab.id,
                                            cursorX = draggedPointerX,
                                            dragPosition = dragPosition,
                                            dragDirection = dragDirection,
                                            currentIndex = latestDisplayedTabs
                                                .indexOfFirst { it.id == tab.id },
                                            previewTargetIndex = targetIndex,
                                            viewport = listState.layoutInfo,
                                            details = "sourceIndex=$sourceIndex, finalTargetIndex=$finalTargetIndex"
                                        )
                                        draggedTabId = null
                                        draggedDirection = null
                                        previewTargetIndex = null
                                        draggedPointerX = 0f
                                        draggedItemCenter = null
                                        draggedItemViewportStart = 0
                                        dragPosition = 0f
                                        draggedWidth = 0
                                        lastDragPosition = 0f
                                        lastDragEventNanos = 0L
                                        dragSpeedPxPerSecond = 0f
                                        dragDirection = 0
                                        lastVisualOffset = null
                                        lastAttachmentLogNanos = 0L
                                        nextAutoScrollTimeNanos = 0L
                                        nextReorderTimeNanos = 0L
                                        mustScrollBeforeReorder = false
                                    },
                                    onDrag = { change, dragAmount ->
                                        if (draggedTabId != tab.id) {
                                            return@detectDragGestures
                                        }
                                        change.consume()
                                        dragPosition += dragAmount.x
                                        draggedPointerX += dragAmount.x
                                        dragDirection = when {
                                            dragAmount.x > 0f -> 1
                                            dragAmount.x < 0f -> -1
                                            else -> dragDirection
                                        }
                                        draggedDirection = when (dragDirection) {
                                            -1 -> TabMoveDirection.LEFT
                                            1 -> TabMoveDirection.RIGHT
                                            else -> draggedDirection
                                        }
                                        val nowNanos = System.nanoTime()
                                        val elapsedNanos = nowNanos - lastDragEventNanos
                                        if (elapsedNanos > 0L && dragAmount.x != 0f) {
                                            dragSpeedPxPerSecond =
                                                abs(dragAmount.x) * 1_000_000_000f /
                                                        elapsedNanos
                                        }
                                        lastDragEventNanos = nowNanos

                                        val currentIndex =
                                            latestDisplayedTabs.indexOfFirst { it.id == tab.id }
                                        if (nowNanos < nextReorderTimeNanos) {
                                            TabMovementLogger.logDrag(
                                                phase = "move-throttled",
                                                tabId = tab.id,
                                                cursorX = draggedPointerX,
                                                dragPosition = dragPosition,
                                                dragDirection = dragDirection,
                                                currentIndex = currentIndex,
                                                previewTargetIndex = previewTargetIndex,
                                                viewport = listState.layoutInfo,
                                                details = "reorderWaitNanos=" +
                                                        (nextReorderTimeNanos - nowNanos)
                                            )
                                            return@detectDragGestures
                                        }
                                        val viewport = listState.layoutInfo
                                        val currentItem = viewport.visibleItemsInfo
                                            .firstOrNull { it.key == tab.id }
                                        if (currentItem != null) {
                                            draggedWidth = currentItem.size
                                            draggedItemCenter =
                                                currentItem.offset + currentItem.size / 2f
                                            draggedItemViewportStart =
                                                viewport.viewportStartOffset
                                        }
                                        val currentLayoutCenter = currentItem?.let {
                                            it.offset + it.size / 2f
                                        }
                                        val currentVisualOffset = currentLayoutCenter?.let {
                                            draggedPointerX - it
                                        }
                                        val offsetJump = currentVisualOffset != null &&
                                                lastVisualOffset != null &&
                                                abs(currentVisualOffset - lastVisualOffset!!) >=
                                                max(24f, draggedWidth * 0.25f)
                                        val nowForAttachment = System.nanoTime()
                                        if ((currentItem == null || offsetJump) &&
                                            nowForAttachment - lastAttachmentLogNanos >=
                                            50_000_000L
                                        ) {
                                            val renderedCenter = currentLayoutCenter?.let {
                                                currentVisualOffset?.let { offset -> it + offset }
                                            }
                                            val layoutLeft = currentItem?.offset
                                            val layoutRight = currentItem?.let {
                                                it.offset + it.size
                                            }
                                            val renderedLeft = renderedCenter?.let {
                                                it - draggedWidth / 2f
                                            }
                                            val renderedRight = renderedCenter?.let {
                                                it + draggedWidth / 2f
                                            }
                                            val clippedLeft = renderedLeft?.let {
                                                max(
                                                    0f,
                                                    viewport.viewportStartOffset - it
                                                )
                                            }
                                            val clippedRight = renderedRight?.let {
                                                max(
                                                    0f,
                                                    it - viewport.viewportEndOffset
                                                )
                                            }
                                            TabMovementLogger.logAttachment(
                                                phase = if (currentItem == null) {
                                                "layout-missing"
                                                } else {
                                                "offset-jump"
                                                },
                                                tabId = tab.id,
                                                cursorX = draggedPointerX,
                                                layoutCenter = currentLayoutCenter,
                                                visualOffset = currentVisualOffset,
                                                draggedWidth = draggedWidth,
                                                direction = dragDirection,
                                                currentIndex = currentIndex,
                                                previewTargetIndex = previewTargetIndex,
                                                viewport = viewport,
                                                details = "offsetJump=$offsetJump, " +
                                                        "layoutBounds=$layoutLeft..$layoutRight, " +
                                                        "renderedBounds=$renderedLeft.." +
                                                        "$renderedRight, " +
                                                        "clippedLeft=$clippedLeft, " +
                                                        "clippedRight=$clippedRight, " +
                                                        "scrollJobActive=${scrollJob?.isActive}"
                                            )
                                            lastAttachmentLogNanos = nowForAttachment
                                        }
                                        if (currentVisualOffset != null) {
                                            lastVisualOffset = currentVisualOffset
                                        }
                                        val viewportWidth =
                                            viewport.viewportEndOffset - viewport.viewportStartOffset
                                        val insertionScrollOffset = when (dragDirection) {
                                            -1 -> movementStrategy.leftInsertionScrollOffset(
                                                viewportWidth,
                                                draggedWidth
                                            )

                                            1 -> movementStrategy.rightInsertionScrollOffset(
                                                viewportWidth,
                                                draggedWidth
                                            )

                                            else -> 0
                                        }
                                        val canMoveFurther = when (dragDirection) {
                                            1 -> tabMovementConfig.allowMoveRight &&
                                                    currentIndex in 0 until latestTabs.lastIndex

                                            -1 -> tabMovementConfig.allowMoveLeft &&
                                                    currentIndex in 1..latestTabs.lastIndex

                                            else -> false
                                        }
                                        val atEdge = when (dragDirection) {
                                            1 -> dragPosition > viewport.viewportEndOffset -
                                                    tabMovementConfig.autoScrollEdgePx

                                            -1 -> dragPosition < viewport.viewportStartOffset +
                                                    tabMovementConfig.autoScrollEdgePx

                                            else -> false
                                        }
                                        if (!atEdge) {
                                            mustScrollBeforeReorder = false
                                        }

                                        // Move one adjacent position at a time and stop at either boundary.
                                        val targetItem = when (dragDirection) {
                                            1 -> listState.layoutInfo.visibleItemsInfo
                                                .filter { it.index > currentIndex }
                                                .minByOrNull { it.index }

                                            -1 -> listState.layoutInfo.visibleItemsInfo
                                                .filter { it.index < currentIndex }
                                                .maxByOrNull { it.index }

                                            else -> null
                                        }
                                        val draggedInsertionAnchor = targetItem?.let {
                                            val maxDraggedOffset =
                                                (viewport.viewportEndOffset -
                                                        viewport.viewportStartOffset -
                                                        draggedWidth)
                                                    .coerceAtLeast(0)
                                            it.offset.coerceIn(0, maxDraggedOffset)
                                        }
                                        val draggedLeft = dragPosition - draggedWidth / 2f
                                        val draggedRight = dragPosition + draggedWidth / 2f
                                        val overlapPx = targetItem?.let {
                                            val overlap = maxOf(
                                                0f,
                                                minOf(
                                                    draggedRight,
                                                    (it.offset + it.size).toFloat()
                                                ) - maxOf(
                                                    draggedLeft,
                                                    it.offset.toFloat()
                                                )
                                            )
                                            overlap
                                        } ?: 0f
                                        val crossedTarget =
                                            overlapPx >= tabMovementConfig.reorderOverlapPx
                                        val targetHiddenRatio = targetItem?.let {
                                            when (dragDirection) {
                                                1 -> maxOf(
                                                    0f,
                                                    (it.offset + it.size - viewport.viewportEndOffset).toFloat()
                                                ) / it.size

                                                -1 -> maxOf(
                                                    0f,
                                                    (viewport.viewportStartOffset - it.offset).toFloat()
                                                ) / it.size

                                                else -> 0f
                                            }
                                        } ?: 1f
                                        val targetRequiresAutoScroll =
                                            targetHiddenRatio >
                                                    tabMovementConfig.autoScrollHiddenThreshold
                                        val leftBoundaryCrossed =
                                            dragDirection == -1 &&
                                                    currentIndex > 0 &&
                                                    dragPosition <=
                                                    viewport.viewportStartOffset +
                                                    draggedWidth / 2f -
                                                    tabMovementConfig.reorderOverlapPx &&
                                                    movementStrategy.shouldPreviewHiddenTarget(
                                                        TabMoveDirection.LEFT
                                                    )
                                        val leftHiddenTargetRequiresPreview =
                                            dragDirection == -1 &&
                                                    targetItem != null &&
                                                    targetRequiresAutoScroll &&
                                                    movementStrategy.shouldPreviewHiddenTarget(
                                                        TabMoveDirection.LEFT
                                                    )
                                        val shouldRevealTarget = when {
                                            targetItem == null -> true
                                            dragDirection == -1 &&
                                                    targetItem.index == 0 ->
                                                movementStrategy.shouldRevealLeftBoundary()

                                            dragDirection == 1 &&
                                                    targetItem.index == latestTabs.lastIndex ->
                                                movementStrategy.shouldRevealRightBoundary()

                                            else -> true
                                        }

                                        TabMovementLogger.logDrag(
                                            phase = "move",
                                            tabId = tab.id,
                                            cursorX = draggedPointerX,
                                            dragPosition = dragPosition,
                                            dragDirection = dragDirection,
                                            currentIndex = currentIndex,
                                            previewTargetIndex = previewTargetIndex,
                                            viewport = viewport,
                                            targetItem = targetItem,
                                            details = "draggedWidth=$draggedWidth, " +
                                                    "draggedLayoutCenter=" +
                                                    currentItem?.let {
                                                        it.offset + it.size / 2f
                                                    } + ", " +
                                                    "draggedVisualOffset=" +
                                                    currentItem?.let {
                                                        draggedPointerX -
                                                                (it.offset + it.size / 2f)
                                                    } + ", " +
                                                    "overlapPx=$overlapPx, " +
                                                    "targetHiddenRatio=$targetHiddenRatio, " +
                                                    "atEdge=$atEdge, " +
                                                    "crossedTarget=$crossedTarget, " +
                                                    "leftBoundaryCrossed=$leftBoundaryCrossed, " +
                                                    "leftHiddenTargetRequiresPreview=" +
                                                    leftHiddenTargetRequiresPreview + ", " +
                                                    "canMoveFurther=$canMoveFurther"
                                        )

                                        // Preserve the first transition when the left neighbor is
                                        // already outside the viewport and has no measurable overlap.
                                        val firstTabPreviewRequired =
                                            dragDirection == -1 &&
                                                    currentIndex == 1 &&
                                                    previewTargetIndex != 0 &&
                                                    canMoveFurther &&
                                                    nowNanos >= nextReorderTimeNanos &&
                                                    targetItem == null &&
                                                    dragPosition <
                                                    viewport.viewportStartOffset +
                                                    draggedWidth / 2f
                                        if (firstTabPreviewRequired) {
                                            previewTargetIndex = 0
                                            nextReorderTimeNanos = nowNanos + reorderPauseNanos
                                            mustScrollBeforeReorder = false
                                            revealItemAfterLayout(
                                                index = 0,
                                                offset = 0,
                                                targetKey = tab.id,
                                                draggedInsertionOffset = 0
                                            )
                                            return@detectDragGestures
                                        }

                                        if (targetItem != null &&
                                            crossedTarget &&
                                            atEdge &&
                                            mustScrollBeforeReorder &&
                                            targetRequiresAutoScroll &&
                                            dragDirection != -1 &&
                                            shouldRevealTarget
                                        ) {
                                            if (canMoveFurther && nowNanos >= nextAutoScrollTimeNanos) {
                                                revealItem(targetItem.index, insertionScrollOffset)
                                                nextAutoScrollTimeNanos =
                                                    nowNanos + reorderPauseNanos
                                                mustScrollBeforeReorder = false
                                            }
                                            return@detectDragGestures
                                        }

                                        if (targetItem != null &&
                                            leftHiddenTargetRequiresPreview &&
                                            !crossedTarget &&
                                            canMoveFurther &&
                                            nowNanos >= nextAutoScrollTimeNanos
                                        ) {
                                            // Reveal a clipped left neighbor before previewing it;
                                            // otherwise a hidden-target preview can move the row
                                            // abruptly even when the tabs do not overlap.
                                            revealItem(
                                                index = targetItem.index,
                                                offset = insertionScrollOffset,
                                                reason = "reveal-hidden-left-target",
                                                targetKey = targetItem.key
                                            )
                                            nextAutoScrollTimeNanos =
                                                nowNanos + reorderPauseNanos
                                            return@detectDragGestures
                                        }

                                        if (targetItem != null &&
                                            (crossedTarget ||
                                                    leftBoundaryCrossed ||
                                                    leftHiddenTargetRequiresPreview) &&
                                            canMoveFurther &&
                                            previewTargetIndex != targetItem.index &&
                                            nowNanos >= nextReorderTimeNanos
                                        ) {
                                            val targetIndex = targetItem.index
                                            // Keep the scroll tied to the displaced tab after the
                                            // preview changes item indices.
                                            val targetKey = targetItem.key
                                            if (dragDirection == -1 && targetIndex == 0) {
                                                scrollJob?.cancel()
                                                scrollJob = null
                                                preserveLeftBoundaryAnchor(
                                                    targetItem = targetItem,
                                                    targetIndex = targetIndex
                                                )
                                                previewTargetIndex = targetIndex
                                                nextReorderTimeNanos =
                                                    nowNanos + reorderPauseNanos
                                                mustScrollBeforeReorder = atEdge
                                                if (movementStrategy.shouldRevealLeftBoundary()) {
                                                    revealItemAfterLayout(
                                                        index = 0,
                                                        offset = 0,
                                                        delayMillis = tabMovementConfig
                                                            .placementAnimationDurationMillis,
                                                        targetKey = targetKey,
                                                        draggedInsertionOffset =
                                                            draggedInsertionAnchor
                                                    )
                                                    nextAutoScrollTimeNanos =
                                                        nowNanos + reorderPauseNanos
                                                } else {
                                                    synchronizePreviewAfterLayout(
                                                        index = targetIndex,
                                                        insertionOffset = 0
                                                    )
                                                }
                                                return@detectDragGestures
                                            }
                                            previewTargetIndex = targetIndex
                                            nextReorderTimeNanos = nowNanos + reorderPauseNanos
                                            mustScrollBeforeReorder = atEdge
                                            if (dragDirection == -1 && targetIndex == 0) {
                                                // The visible left target already has its slot in
                                                // view; scrolling index 0 after reordering would
                                                // target the dragged tab instead of its neighbor.
                                                if (movementStrategy.shouldRevealLeftBoundary()) {
                                                    revealItemAfterLayout(
                                                        index = 0,
                                                        offset = 0,
                                                        delayMillis = tabMovementConfig
                                                            .placementAnimationDurationMillis,
                                                        targetKey = targetKey,
                                                        draggedInsertionOffset =
                                                            draggedInsertionAnchor
                                                    )
                                                    nextAutoScrollTimeNanos =
                                                        nowNanos + reorderPauseNanos
                                                } else {
                                                    synchronizePreviewAfterLayout(
                                                        index = targetIndex,
                                                        insertionOffset = targetItem.offset
                                                    )
                                                }
                                            } else {
                                                if ((atEdge || leftHiddenTargetRequiresPreview) &&
                                                    canMoveFurther &&
                                                    targetRequiresAutoScroll &&
                                                    shouldRevealTarget
                                                ) {
                                                    revealItem(
                                                        targetIndex,
                                                        insertionScrollOffset,
                                                        delayMillis = if (dragDirection == -1) {
                                                            tabMovementConfig
                                                                .placementAnimationDurationMillis
                                                        } else {
                                                            0
                                                        },
                                                        reason = if (dragDirection == -1) {
                                                            "auto-scroll-left-delayed"
                                                        } else {
                                                            "auto-scroll"
                                                        },
                                                        targetKey = targetKey,
                                                        draggedInsertionOffset =
                                                            draggedInsertionAnchor
                                                    )
                                                    nextAutoScrollTimeNanos =
                                                        nowNanos + reorderPauseNanos
                                                } else {
                                                    synchronizePreviewAfterLayout(
                                                        index = targetIndex,
                                                        insertionOffset = targetItem.offset
                                                    )
                                                }
                                            }
                                        } else if (canMoveFurther &&
                                            (leftBoundaryCrossed ||
                                                    (atEdge && targetRequiresAutoScroll)) &&
                                            shouldRevealTarget &&
                                            nowNanos >= nextAutoScrollTimeNanos
                                        ) {
                                            if (targetItem == null) {
                                                val nextIndex = currentIndex +
                                                        if (dragDirection > 0) 1 else -1
                                                if (dragDirection == -1 &&
                                                    nowNanos >= nextReorderTimeNanos &&
                                                    movementStrategy.shouldPreviewHiddenTarget(
                                                        TabMoveDirection.LEFT
                                                    )
                                                ) {
                                                    previewTargetIndex = nextIndex
                                                    nextReorderTimeNanos =
                                                        nowNanos + reorderPauseNanos
                                                    mustScrollBeforeReorder = false
                                                    revealItemAfterLayout(
                                                        index = nextIndex,
                                                        offset = if (nextIndex == 0) {
                                                            0
                                                        } else {
                                                            insertionScrollOffset
                                                        },
                                                        targetKey = tab.id,
                                                        draggedInsertionOffset =
                                                            if (nextIndex == 0) {
                                                                0
                                                            } else {
                                                                insertionScrollOffset
                                                            }
                                                    )
                                                    return@detectDragGestures
                                                }
                                                revealItem(nextIndex, insertionScrollOffset)
                                            } else {
                                                revealItem(
                                                    targetItem.index,
                                                    insertionScrollOffset,
                                                    delayMillis = if (dragDirection == -1) {
                                                        tabMovementConfig
                                                            .placementAnimationDurationMillis
                                                    } else {
                                                        0
                                                    },
                                                    reason = if (dragDirection == -1) {
                                                        "auto-scroll-left-delayed"
                                                    } else {
                                                        "auto-scroll"
                                                    },
                                                    targetKey = targetItem.key,
                                                    draggedInsertionOffset =
                                                        draggedInsertionAnchor
                                                )
                                            }
                                            nextAutoScrollTimeNanos =
                                                nowNanos + reorderPauseNanos
                                        }
                                    }
                                )
                            }
                            .onPointerEvent(PointerEventType.Press) { event ->
                                if (event.buttons.isSecondaryPressed) {
                                    onTabSelected(tabIndex)
                                    menuTabIndex = tabIndex
                                }
                            }
                    ) {
                        Row(
                            // Keep long titles from pushing other tabs out of the visible row.
                            modifier = Modifier
                                .widthIn(max = tabMovementConfig.maxTabWidthDp.dp)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tab.title,
                                modifier = Modifier.weight(1f, fill = false),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = { onTabClosed(tabIndex) },
                                modifier = Modifier.size(16.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close tab",
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = menuTabIndex == tabIndex,
                        onDismissRequest = { menuTabIndex = null }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            onClick = {
                                editedTitle = tab.title
                                editingTabIndex = tabIndex
                                menuTabIndex = null
                            }
                        )
                    }
                }
            }
        }

        val indexBeingEdited = editingTabIndex
        if (indexBeingEdited != null) {
            TabRenameDialog(
                title = editedTitle,
                onTitleChange = { editedTitle = it },
                onDismiss = { editingTabIndex = null },
                onSave = {
                    val title = editedTitle.trim()
                    if (title.isNotEmpty()) {
                        onTabRenamed(indexBeingEdited, title)
                        editingTabIndex = null
                    }
                }
            )
        }
    }
}
