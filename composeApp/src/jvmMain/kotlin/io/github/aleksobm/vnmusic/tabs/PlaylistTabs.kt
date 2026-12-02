/**
 * @fileName PlaylistTabs.kt
 */
package io.github.aleksobm.vnmusic.tabs

import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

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
                Box(
                    modifier = Modifier.animateItem(
                        placementSpec = if (isDragged) {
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
                                    val item = listState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.key == tab.id }
                                    val itemCenter = item?.let { it.offset + it.size / 2f }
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
                                var dragDirection = 0
                                var nextAutoScrollTimeNanos = 0L
                                var nextReorderTimeNanos = 0L
                                var mustScrollBeforeReorder = false
                                var scrollJob: Job? = null

                                fun revealItem(index: Int, offset: Int) {
                                    scrollJob?.cancel()
                                    scrollJob = coroutineScope.launch {
                                        listState.animateScrollToItem(index, offset)
                                    }
                                }

                                fun revealItemAfterPlacement(index: Int, offset: Int) {
                                    scrollJob?.cancel()
                                    scrollJob = coroutineScope.launch {
                                        delay(
                                            tabMovementConfig.placementAnimationDurationMillis
                                                .toLong()
                                        )
                                        listState.animateScrollToItem(index, offset)
                                    }
                                }

                                detectDragGestures(
                                    onDragStart = {
                                        scrollJob?.cancel()
                                        scrollJob = null
                                        draggedTabId = tab.id
                                        draggedDirection = null
                                        previewTargetIndex = null
                                        val actualIndex = latestTabs.indexOfFirst { it.id == tab.id }
                                        if (actualIndex >= 0) {
                                            latestOnTabSelected(actualIndex)
                                        }
                                        val currentIndex = latestDisplayedTabs.indexOfFirst { it.id == tab.id }
                                        val item = listState.layoutInfo.visibleItemsInfo
                                            .firstOrNull { it.key == tab.id }
                                        dragPosition = item?.let { it.offset + it.size / 2f } ?: 0f
                                        draggedWidth = item?.size ?: 0
                                        draggedPointerX = dragPosition
                                        lastDragPosition = dragPosition
                                        dragDirection = 0
                                        nextAutoScrollTimeNanos = 0L
                                        nextReorderTimeNanos = 0L
                                        mustScrollBeforeReorder = false
                                    },
                                    onDragCancel = {
                                        scrollJob?.cancel()
                                        scrollJob = null
                                        draggedTabId = null
                                        draggedDirection = null
                                        previewTargetIndex = null
                                        draggedPointerX = 0f
                                        dragPosition = 0f
                                        draggedWidth = 0
                                        lastDragPosition = 0f
                                        dragDirection = 0
                                        nextAutoScrollTimeNanos = 0L
                                        nextReorderTimeNanos = 0L
                                        mustScrollBeforeReorder = false
                                    },
                                    onDragEnd = {
                                        scrollJob?.cancel()
                                        scrollJob = null
                                        val targetIndex = previewTargetIndex
                                        val sourceIndex = latestTabs.indexOfFirst { it.id == tab.id }
                                        val finalTargetIndex = targetIndex?.coerceIn(0, latestTabs.lastIndex)
                                        if (finalTargetIndex != null && sourceIndex >= 0) {
                                            latestOnTabMoved(sourceIndex, finalTargetIndex)
                                        }
                                        draggedTabId = null
                                        draggedDirection = null
                                        previewTargetIndex = null
                                        draggedPointerX = 0f
                                        dragPosition = 0f
                                        draggedWidth = 0
                                        lastDragPosition = 0f
                                        dragDirection = 0
                                        nextAutoScrollTimeNanos = 0L
                                        nextReorderTimeNanos = 0L
                                        mustScrollBeforeReorder = false
                                    },
                                    onDrag = { change, dragAmount ->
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
                                        lastDragPosition = dragPosition

                                        val currentIndex =
                                            latestDisplayedTabs.indexOfFirst { it.id == tab.id }
                                        val nowNanos = System.nanoTime()
                                        if (nowNanos < nextReorderTimeNanos) {
                                            return@detectDragGestures
                                        }
                                        val viewport = listState.layoutInfo
                                        val currentItem = viewport.visibleItemsInfo
                                            .firstOrNull { it.key == tab.id }
                                        if (currentItem != null) {
                                            draggedWidth = currentItem.size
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
                                        val firstTabPreviewRequired =
                                            dragDirection == -1 &&
                                                currentIndex == 1 &&
                                                canMoveFurther &&
                                                currentItem != null &&
                                                dragPosition <
                                                currentItem.offset + currentItem.size / 2f &&
                                                nowNanos >= nextReorderTimeNanos
                                        if (firstTabPreviewRequired) {
                                            previewTargetIndex = 0
                                            nextReorderTimeNanos = nowNanos + reorderPauseNanos
                                            mustScrollBeforeReorder = false
                                            revealItemAfterPlacement(0, insertionScrollOffset)
                                            return@detectDragGestures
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
                                        val draggedLeft = dragPosition - draggedWidth / 2f
                                        val draggedRight = dragPosition + draggedWidth / 2f
                                        val overlapRatio = targetItem?.let {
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
                                            overlap / it.size
                                        } ?: 0f
                                        val leftTargetCenterCrossed = targetItem?.let {
                                            dragDirection == -1 &&
                                                dragPosition <= it.offset + it.size / 2f
                                        } ?: false
                                        val crossedTarget =
                                            overlapRatio >= tabMovementConfig.reorderOverlapThreshold ||
                                                leftTargetCenterCrossed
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
                                                viewport.viewportStartOffset + draggedWidth / 2f &&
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
                                            (crossedTarget || leftBoundaryCrossed) &&
                                            canMoveFurther &&
                                            nowNanos >= nextReorderTimeNanos
                                        ) {
                                            val targetIndex = targetItem.index
                                            previewTargetIndex = targetIndex
                                            nextReorderTimeNanos = nowNanos + reorderPauseNanos
                                            mustScrollBeforeReorder = atEdge
                                            if (atEdge &&
                                                canMoveFurther &&
                                                targetRequiresAutoScroll
                                            ) {
                                                if (dragDirection == -1) {
                                                    revealItemAfterPlacement(
                                                        targetIndex,
                                                        insertionScrollOffset
                                                    )
                                                } else if (shouldRevealTarget) {
                                                    revealItem(targetIndex, insertionScrollOffset)
                                                }
                                                nextAutoScrollTimeNanos =
                                                    nowNanos + reorderPauseNanos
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
                                                    revealItemAfterPlacement(
                                                        nextIndex,
                                                        insertionScrollOffset
                                                    )
                                                    return@detectDragGestures
                                                }
                                                revealItem(nextIndex, insertionScrollOffset)
                                            } else {
                                                revealItem(targetItem.index, insertionScrollOffset)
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
            AlertDialog(
                onDismissRequest = { editingTabIndex = null },
                title = { Text("Rename tab") },
                text = {
                    TextField(
                        value = editedTitle,
                        onValueChange = { editedTitle = it },
                        singleLine = true,
                        label = { Text("Name") }
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val title = editedTitle.trim()
                            if (title.isNotEmpty()) {
                                onTabRenamed(indexBeingEdited, title)
                                editingTabIndex = null
                            }
                        },
                        enabled = editedTitle.isNotBlank()
                    ) {
                        Text("Save")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { editingTabIndex = null }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}