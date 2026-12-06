package com.drift.schedule.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drift.schedule.data.CourseEvent
import com.drift.schedule.data.CourseNotesSnapshot
import com.drift.schedule.data.NoteScope
import com.drift.schedule.data.ParsedSchedule
import com.drift.schedule.data.ResolvedCourseNote
import com.drift.schedule.data.UtilitySnapshot
import com.drift.schedule.data.weekdayChinese
import com.drift.schedule.ui.theme.CourseColorTheme
import com.drift.schedule.ui.theme.CoursePalette
import com.drift.schedule.ui.theme.FloatingGlassBar
import com.drift.schedule.ui.theme.IosPillTextField
import com.drift.schedule.ui.theme.LocalGlassPalette
import com.drift.schedule.ui.theme.iosCardSurface
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

private enum class DriftTab(val label: String, val icon: ImageVector) {
    SCHEDULE("课表", Icons.Filled.CalendarMonth),
    NOTES("备注", Icons.Filled.Description),
    SETTINGS("设置", Icons.Filled.Settings)
}

@Composable
fun DriftScheduleScreen(viewModel: ScheduleViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = LocalGlassPalette.current
    val density = LocalDensity.current
    var currentTab by remember { mutableStateOf(DriftTab.SCHEDULE) }
    var activeToastMessage by remember { mutableStateOf<String?>(null) }

    // Shared backdrop layer for the docked iOS Tab Bar real-time blur
    val tabBackdropLayer = rememberGraphicsLayer()
    var tabBackdropRootOffset by remember { mutableStateOf(Offset.Zero) }
    var tabBarHeightPx by remember { mutableIntStateOf(0) }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomBarInsetDp = with(density) {
        if (tabBarHeightPx > 0) tabBarHeightPx.toDp() + 12.dp else navBarBottom + 78.dp
    }

    // Silent foreground startup sync (>20 min cooldown, never blocks local cache)
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.triggerSilentStartupSyncIfNeeded()
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            activeToastMessage = msg
            viewModel.consumeMessage()
        }
    }

    LaunchedEffect(activeToastMessage) {
        val current = activeToastMessage ?: return@LaunchedEffect
        delay(3000L)
        if (activeToastMessage == current) {
            activeToastMessage = null
        }
    }

    Scaffold(
        containerColor = palette.background
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.background)
        ) {
            // Active Tab Content (paints solid palette.background inside layer so glass NEVER turns dark gray!)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        tabBackdropRootOffset = coords.positionInRoot()
                    }
                    .drawWithContent {
                        tabBackdropLayer.record {
                            drawRect(palette.background)
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(tabBackdropLayer)
                    }
            ) {
                when (currentTab) {
                    DriftTab.SCHEDULE -> ScheduleMainPage(
                        state = state,
                        viewModel = viewModel,
                        bottomContentPadding = bottomBarInsetDp
                    )
                    DriftTab.NOTES -> NotesScreen(
                        state = state,
                        viewModel = viewModel,
                        bottomContentPadding = bottomBarInsetDp
                    )
                    DriftTab.SETTINGS -> SettingsScreen(
                        state = state,
                        viewModel = viewModel,
                        bottomContentPadding = bottomBarInsetDp
                    )
                }
            }

            // iOS 26 Floating Full-Capsule Liquid Glass Bottom Tab Bar (Tap + 1:1 Drag-to-Switch)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        tabBarHeightPx = coords.size.height
                    }
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                FloatingGlassBar(
                    backdropLayer = tabBackdropLayer,
                    backdropRootOffset = tabBackdropRootOffset,
                    liquidGlassEnabled = state.liquidGlassEnabled,
                    cornerRadius = 31.dp,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(62.dp)
                ) {
                    val tabs = DriftTab.entries
                    val selectedTabIndex = tabs.indexOf(currentTab).coerceAtLeast(0)
                    val coroutineScope = rememberCoroutineScope()
                    val haptic = LocalHapticFeedback.current
                    val touchSlop = LocalViewConfiguration.current.touchSlop

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                    ) {
                        val tabCount = tabs.size
                        val tabWidth = maxWidth / tabCount
                        val tabWidthPx = with(density) { tabWidth.toPx() }
                        val maxOffsetPx = (tabWidthPx * (tabCount - 1)).coerceAtLeast(0f)

                        val indicatorOffsetPx = remember { Animatable(0f) }
                        var isDragging by remember { mutableStateOf(false) }
                        var hoverIndex by remember { mutableIntStateOf(selectedTabIndex) }

                        val pillScale by animateFloatAsState(
                            targetValue = if (isDragging) 1.05f else 1f,
                            animationSpec = spring(
                                dampingRatio = 0.65f,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "floatingTabBarScale"
                        )

                        // Keep indicator synchronized on external/programmatic tab changes or width resize
                        LaunchedEffect(selectedTabIndex, tabWidthPx) {
                            if (!isDragging && tabWidthPx > 0f) {
                                hoverIndex = selectedTabIndex
                                indicatorOffsetPx.animateTo(
                                    targetValue = tabWidthPx * selectedTabIndex,
                                    animationSpec = spring(
                                        dampingRatio = 0.72f,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            }
                        }

                        val activeVisualIndex = if (isDragging) hoverIndex else selectedTabIndex

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(tabWidthPx, tabCount) {
                                    if (tabWidthPx <= 0f) return@pointerInput
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val downX = down.position.x
                                        var hasDragged = false
                                        var totalDragX = 0f

                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id }
                                                ?: break

                                            if (!change.pressed) {
                                                change.consume()
                                                break
                                            }

                                            val dx = change.positionChange().x
                                            totalDragX += dx

                                            if (!hasDragged && abs(totalDragX) > touchSlop) {
                                                hasDragged = true
                                                isDragging = true
                                                // If user began dragging outside the active pill, snap pill to finger center
                                                val grabbedInsidePill = downX in indicatorOffsetPx.value..(indicatorOffsetPx.value + tabWidthPx)
                                                val startX = if (grabbedInsidePill) {
                                                    (indicatorOffsetPx.value + totalDragX).coerceIn(0f, maxOffsetPx)
                                                } else {
                                                    (change.position.x - tabWidthPx / 2f).coerceIn(0f, maxOffsetPx)
                                                }
                                                coroutineScope.launch {
                                                    indicatorOffsetPx.snapTo(startX)
                                                }
                                                val idx = ((startX + tabWidthPx / 2f) / tabWidthPx).toInt().coerceIn(0, tabCount - 1)
                                                if (idx != hoverIndex) {
                                                    hoverIndex = idx
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                change.consume()
                                            } else if (hasDragged && dx != 0f) {
                                                val nextX = (indicatorOffsetPx.value + dx).coerceIn(0f, maxOffsetPx)
                                                coroutineScope.launch {
                                                    indicatorOffsetPx.snapTo(nextX)
                                                }
                                                val idx = ((nextX + tabWidthPx / 2f) / tabWidthPx).toInt().coerceIn(0, tabCount - 1)
                                                if (idx != hoverIndex) {
                                                    hoverIndex = idx
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                change.consume()
                                            }
                                        }

                                        if (hasDragged) {
                                            isDragging = false
                                            val targetIdx = ((indicatorOffsetPx.value + tabWidthPx / 2f) / tabWidthPx)
                                                .toInt()
                                                .coerceIn(0, tabCount - 1)
                                            hoverIndex = targetIdx
                                            currentTab = tabs[targetIdx]
                                            coroutineScope.launch {
                                                indicatorOffsetPx.animateTo(
                                                    targetValue = targetIdx * tabWidthPx,
                                                    animationSpec = spring(
                                                        dampingRatio = 0.72f,
                                                        stiffness = Spring.StiffnessMediumLow
                                                    )
                                                )
                                            }
                                        } else {
                                            val tappedIdx = (downX / tabWidthPx).toInt().coerceIn(0, tabCount - 1)
                                            hoverIndex = tappedIdx
                                            currentTab = tabs[tappedIdx]
                                            coroutineScope.launch {
                                                indicatorOffsetPx.animateTo(
                                                    targetValue = tappedIdx * tabWidthPx,
                                                    animationSpec = spring(
                                                        dampingRatio = 0.72f,
                                                        stiffness = Spring.StiffnessMediumLow
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                        ) {
                            // Layer 1 (Bottom): Neutral gray Tabs (visible outside the moving glass filter)
                            val inactiveColor = if (palette.isDark) Color(0xFFAEAEB2) else Color(0xFF48484A)
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                tabs.forEach { tab ->
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxSize(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = tab.label,
                                            tint = inactiveColor,
                                            modifier = Modifier.size(25.dp)
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = tab.label,
                                            color = inactiveColor,
                                            style = TextStyle(
                                                fontSize = 11.sp,
                                                lineHeight = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            // Layer 2 (Middle): Draggable thick-glass selection capsule (1:1 tracking + 1.05x press scale)
                            val indicatorRimBrush = if (palette.isDark) {
                                Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.18f),
                                        Color.Transparent
                                    )
                                )
                            } else {
                                Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.42f),
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.05f)
                                    )
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .offset { IntOffset(indicatorOffsetPx.value.roundToInt(), 0) }
                                    .width(tabWidth)
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = pillScale
                                        scaleY = pillScale
                                    }
                                    .clip(CircleShape)
                                    .background(
                                        if (palette.isDark) Color.White.copy(alpha = if (isDragging) 0.16f else 0.11f)
                                        else Color.White.copy(alpha = if (isDragging) 0.50f else 0.38f)
                                    )
                                    .border(
                                        BorderStroke(0.55.dp, indicatorRimBrush),
                                        CircleShape
                                    )
                            )

                            // Layer 3 (Top): iOS Blue Tabs dynamically clipped to the moving capsule's exact real-time Path
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawWithContent {
                                        val cx = indicatorOffsetPx.value + tabWidthPx * 0.5f
                                        val cy = size.height * 0.5f
                                        val scaledW = tabWidthPx * pillScale
                                        val scaledH = size.height * pillScale
                                        val radius = scaledH * 0.5f
                                        val clip = Path().apply {
                                            addRoundRect(
                                                RoundRect(
                                                    left = cx - scaledW * 0.5f,
                                                    top = cy - scaledH * 0.5f,
                                                    right = cx + scaledW * 0.5f,
                                                    bottom = cy + scaledH * 0.5f,
                                                    cornerRadius = CornerRadius(radius, radius)
                                                )
                                            )
                                        }
                                        clipPath(clip) {
                                            this@drawWithContent.drawContent()
                                        }
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                tabs.forEach { tab ->
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                scaleX = 1.03f
                                                scaleY = 1.03f
                                            },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(25.dp)
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = tab.label,
                                            color = palette.accent,
                                            style = TextStyle(
                                                fontSize = 11.sp,
                                                lineHeight = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // iOS-style Top Floating Pill Toast (replaces Android Material black bottom Snackbar)
            AnimatedVisibility(
                visible = activeToastMessage != null,
                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 10.dp, start = 20.dp, end = 20.dp)
            ) {
                val toastText = activeToastMessage.orEmpty()
                val isError = toastText.contains("失败") || toastText.contains("错误") ||
                    toastText.contains("拒绝") || toastText.contains("异常") || toastText.contains("HTTP")
                val toastBg = if (palette.isDark) Color(0xF21C1C1E) else Color(0xF7FFFFFF)
                val toastBorder = if (palette.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
                Row(
                    modifier = Modifier
                        .shadow(
                            elevation = if (palette.isDark) 10.dp else 12.dp,
                            shape = RoundedCornerShape(24.dp),
                            ambientColor = Color.Black.copy(alpha = if (palette.isDark) 0.40f else 0.10f),
                            spotColor = Color.Black.copy(alpha = if (palette.isDark) 0.45f else 0.12f)
                        )
                        .clip(RoundedCornerShape(24.dp))
                        .background(toastBg)
                        .border(BorderStroke(0.5.dp, toastBorder), RoundedCornerShape(24.dp))
                        .clickable { activeToastMessage = null }
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isError) palette.danger else palette.accent)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = toastText,
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleMainPage(
    state: ScheduleUiState,
    viewModel: ScheduleViewModel,
    bottomContentPadding: Dp
) {
    val palette = LocalGlassPalette.current
    val density = LocalDensity.current

    var editingNoteEvent by remember { mutableStateOf<CourseEvent?>(null) }

    val now = remember(state.selectedDate, state.cached) { LocalDateTime.now() }
    val today = now.toLocalDate()
    val schedule = state.cached.schedule
    val selectedWeek = schedule.weekNumberAt(state.selectedDate)
    val weekStart = state.selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val weekDays = remember(weekStart) { (0L..6L).map { weekStart.plusDays(it) } }
    val dayCourses = remember(schedule, state.selectedDate) { schedule.eventsOn(state.selectedDate) }
    val nextDay = state.selectedDate.plusDays(1)
    val nextDayCourses = remember(schedule, nextDay) { schedule.eventsOn(nextDay) }
    val statsLine = remember(schedule, now) { buildProgressStatsSummary(schedule, now) }

    // Real-time backdrop capture layer for the floating top glass header
    val contentLayer = rememberGraphicsLayer()
    var listRootOffset by remember { mutableStateOf(Offset.Zero) }
    var floatingHeaderHeightPx by remember { mutableIntStateOf(0) }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val headerTopInsetDp = with(density) {
        if (floatingHeaderHeightPx > 0) floatingHeaderHeightPx.toDp() + 10.dp else statusBarTop + 178.dp
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        // 1. Background Layer: Full-bleed scrolling course list + Tomorrow Preview
        // Paints palette.background inside contentLayer so floating header glass stays crystal clear!
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    listRootOffset = coords.positionInRoot()
                }
                .drawWithContent {
                    contentLayer.record {
                        drawRect(palette.background)
                        this@drawWithContent.drawContent()
                    }
                    drawLayer(contentLayer)
                },
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = headerTopInsetDp,
                bottom = bottomContentPadding + 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Lightweight single-line progress stats caption
            item {
                Text(
                    text = statsLine,
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }

            if (state.isWeekGridView) {
                item {
                    WeekGridScheduleCard(
                        schedule = schedule,
                        weekDays = weekDays,
                        today = today,
                        colorTheme = state.courseColorTheme,
                        liquidGlassEnabled = state.liquidGlassEnabled,
                        onCourseClick = { editingNoteEvent = it }
                    )
                }
            } else {
                if (dayCourses.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .iosCardSurface(
                                    liquidGlassEnabled = state.liquidGlassEnabled,
                                    cornerRadius = 18.dp
                                )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp, horizontal = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "当日无课",
                                    color = palette.textPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "留一点时间，给自己。",
                                    color = palette.textSecondary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                } else {
                    val isViewingToday = state.selectedDate == today
                    val focusEvent = if (isViewingToday) {
                        dayCourses.firstOrNull { !it.start.isAfter(now) && it.end.isAfter(now) }
                            ?: dayCourses.firstOrNull { it.end.isAfter(now) }
                    } else {
                        null
                    }

                    items(dayCourses) { event ->
                        val note = state.notes.resolveFor(event)
                        IosCourseCard(
                            event = event,
                            note = note,
                            colorTheme = state.courseColorTheme,
                            isToday = isViewingToday,
                            isFocus = event == focusEvent,
                            now = now,
                            liquidGlassEnabled = state.liquidGlassEnabled,
                            onClick = { editingNoteEvent = event }
                        )
                    }
                }

                // Compact "明日预告" section directly below the day's courses
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    TomorrowPreviewSection(
                        isActuallyTomorrow = state.selectedDate == today,
                        nextDate = nextDay,
                        courses = nextDayCourses,
                        notes = state.notes,
                        liquidGlassEnabled = state.liquidGlassEnabled,
                        onCourseClick = { editingNoteEvent = it }
                    )
                }

                // Minimalist Dormitory Water & Electricity Card (when logged in or cached)
                if (state.utility.hasData || state.credentials.isConfigured) {
                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        DormUtilitySummaryCard(
                            utility = state.utility,
                            isRefreshing = state.isRefreshingUtility,
                            liquidGlassEnabled = state.liquidGlassEnabled,
                            onRefresh = { viewModel.refreshUtilityBalances(silent = false) }
                        )
                    }
                }
            }
        }

        // 2. Top Floating Liquid Glass Header + Spring-Sliding Weekday Selector
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    floatingHeaderHeightPx = coords.size.height
                }
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            FloatingGlassBar(
                backdropLayer = contentLayer,
                backdropRootOffset = listRootOffset,
                liquidGlassEnabled = state.liquidGlassEnabled,
                cornerRadius = 22.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    // Clean Minimalist Header Row (JSON & Settings moved to SettingsPage / bottom capsule)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Drift",
                                color = palette.textPrimary,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.4).sp
                            )
                            Spacer(modifier = Modifier.height(1.dp))
                            val weekText = if (selectedWeek > 0) "第 $selectedWeek 周" else "未开学"
                            Text(
                                text = "${state.selectedDate.monthValue}月${state.selectedDate.dayOfMonth}日 周${weekdayChinese(state.selectedDate.dayOfWeek)} · $weekText",
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (state.selectedDate != today) {
                            Text(
                                text = "今天",
                                color = palette.accent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { viewModel.jumpToToday() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        if (state.isOfflineMode) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(if (palette.isDark) Color(0x1FFFFFFF) else Color(0x0D000000))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudOff,
                                    contentDescription = null,
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "离线模式",
                                    color = palette.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                        }

                        IconButton(
                            onClick = { viewModel.toggleWeekGridView() },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (state.isWeekGridView) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                                contentDescription = if (state.isWeekGridView) "切回日视图" else "切到整周网格",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        IconButton(
                            onClick = { viewModel.syncNow() },
                            enabled = !state.isSyncing,
                            modifier = Modifier.size(32.dp)
                        ) {
                            if (state.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = palette.accent
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.CloudSync,
                                    contentDescription = "同步课表",
                                    tint = palette.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = state.isSyncing && state.syncProgress.isNotEmpty()) {
                        Text(
                            text = state.syncProgress,
                            color = palette.accent,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
                    Spacer(modifier = Modifier.height(6.dp))

                    // Week Switcher Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { viewModel.shiftWeek(-1) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronLeft,
                                contentDescription = "上一周",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Text(
                            text = if (selectedWeek > 0) "第 $selectedWeek 周" else "开学前",
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        IconButton(
                            onClick = { viewModel.shiftWeek(1) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "下一周",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    AnimatedVisibility(visible = !state.isWeekGridView) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            // Spring-Sliding Floating Glass Capsule Weekday Strip (Mon-Sun)
                            SpringSlidingWeekdayStrip(
                                weekDays = weekDays,
                                selectedDate = state.selectedDate,
                                today = today,
                                liquidGlassEnabled = state.liquidGlassEnabled,
                                hasCourseOn = { day -> schedule.eventsOn(day).isNotEmpty() },
                                onSelectDate = { viewModel.selectDate(it) }
                            )
                        }
                    }
                }
            }
        }
    }

    // Course Note Editor ModalBottomSheet
    val noteEvent = editingNoteEvent
    if (noteEvent != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { editingNoteEvent = null },
            sheetState = sheetState,
            containerColor = palette.solidCard
        ) {
            CourseNoteSheetContent(
                event = noteEvent,
                notes = state.notes,
                onSave = { scope, text ->
                    viewModel.saveCourseNote(noteEvent, scope, text)
                    editingNoteEvent = null
                },
                onDelete = { scope ->
                    viewModel.deleteCourseNote(noteEvent, scope)
                    editingNoteEvent = null
                }
            )
        }
    }
}

@Composable
private fun SpringSlidingWeekdayStrip(
    weekDays: List<LocalDate>,
    selectedDate: LocalDate,
    today: LocalDate,
    liquidGlassEnabled: Boolean,
    hasCourseOn: (LocalDate) -> Boolean,
    onSelectDate: (LocalDate) -> Unit
) {
    val palette = LocalGlassPalette.current
    val selectedIndex = (selectedDate.dayOfWeek.value - 1).coerceIn(0, 6)
    val stripHeight = if (liquidGlassEnabled) 56.dp else 66.dp

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(stripHeight)
    ) {
        val cellWidth = maxWidth / 7
        val pillOffset by animateDpAsState(
            targetValue = cellWidth * selectedIndex,
            animationSpec = spring(
                dampingRatio = 0.72f,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "weekdayCapsuleSpring"
        )

        // Crystal-clear sliding Liquid Glass capsule (zero dark gray fog!)
        val capsuleShape = RoundedCornerShape(16.dp)
        Box(
            modifier = Modifier
                .offset(x = pillOffset)
                .width(cellWidth)
                .height(stripHeight)
                .padding(horizontal = 3.dp, vertical = 2.dp)
                .shadow(
                    elevation = if (liquidGlassEnabled && !palette.isDark) 4.dp else 0.dp,
                    shape = capsuleShape,
                    ambientColor = Color.Black.copy(alpha = 0.08f),
                    spotColor = Color.Black.copy(alpha = 0.10f)
                )
                .clip(capsuleShape)
                .background(
                    when {
                        liquidGlassEnabled && palette.isDark -> Color.White.copy(alpha = 0.14f)
                        liquidGlassEnabled && !palette.isDark -> Color.White.copy(alpha = 0.68f)
                        palette.isDark -> Color.White.copy(alpha = 0.12f)
                        else -> Color.Black.copy(alpha = 0.05f)
                    }
                )
                .border(
                    BorderStroke(
                        0.6.dp,
                        if (palette.isDark) Color.White.copy(alpha = 0.22f)
                        else Color.White.copy(alpha = 0.92f)
                    ),
                    capsuleShape
                )
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            weekDays.forEach { day ->
                val isSelected = day == selectedDate
                val isToday = day == today
                val hasCourses = remember(day, selectedDate) { hasCourseOn(day) }

                if (liquidGlassEnabled) {
                    // Pure Liquid Glass mode: NO solid blue circle and NO bottom dots —
                    // clean weekday + date number highlighted by iOS blue + crystal glass capsule
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelectDate(day) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = weekdayChinese(day.dayOfWeek),
                            color = if (isSelected || isToday) palette.accent else palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected || isToday) FontWeight.SemiBold else FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = day.dayOfMonth.toString(),
                            color = when {
                                isSelected || isToday -> palette.accent
                                else -> palette.textPrimary
                            },
                            fontSize = 15.sp,
                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                } else {
                    // Solid mode fallback: crisp iOS circle + dot inside capsule with safe clearance
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelectDate(day) }
                            .padding(top = 6.dp, bottom = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = weekdayChinese(day.dayOfWeek),
                            color = if (isSelected || isToday) palette.accent else palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected || isToday) FontWeight.Medium else FontWeight.Normal
                        )
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) palette.accent else Color.Transparent),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = day.dayOfMonth.toString(),
                                color = when {
                                    isSelected -> Color.White
                                    isToday -> palette.accent
                                    else -> palette.textPrimary
                                },
                                fontSize = 13.sp,
                                fontWeight = if (isSelected || isToday) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        !hasCourses -> Color.Transparent
                                        isSelected -> palette.accent
                                        else -> palette.textTertiary
                                    }
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomCapsuleAction(
    label: String,
    active: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    val palette = LocalGlassPalette.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(if (active) palette.accentSoft else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            color = if (active) palette.accent else palette.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun IosCourseCard(
    event: CourseEvent,
    note: ResolvedCourseNote?,
    colorTheme: CourseColorTheme,
    isToday: Boolean,
    isFocus: Boolean,
    now: LocalDateTime,
    liquidGlassEnabled: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalGlassPalette.current
    val courseAccent = CoursePalette.accentColor(event.title, colorTheme, palette.isDark)
    val isOngoing = isToday && !event.start.isAfter(now) && event.end.isAfter(now)
    val isFinished = isToday && !event.end.isAfter(now)

    val statusBadge: String? = when {
        !isToday -> null
        isOngoing -> "进行中"
        isFocus -> {
            val mins = maxOf(1L, ChronoUnit.MINUTES.between(now, event.start) + 1L)
            "${mins}分钟后"
        }
        isFinished -> "已结束"
        else -> null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .iosCardSurface(
                liquidGlassEnabled = liquidGlassEnabled,
                highlighted = isFocus,
                cornerRadius = 18.dp
            )
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(38.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(
                            when {
                                isFinished -> palette.separator
                                isFocus -> palette.accent
                                else -> courseAccent
                            }
                        )
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.width(84.dp)) {
                    Text(
                        text = event.timeRangeLabel(),
                        color = if (isFocus) palette.accent else palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = event.sectionLabel(),
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = event.title,
                        color = if (isFinished) palette.textSecondary else palette.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    val detail = buildString {
                        append(event.room.ifBlank { "教室待定" })
                        if (event.teacher.isNotBlank()) {
                            append(" · ")
                            append(event.teacher)
                        }
                    }
                    Text(
                        text = detail,
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (statusBadge != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (isFocus) palette.accentSoft else palette.separator)
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = statusBadge,
                            color = if (isFocus) palette.accent else palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            if (note != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EditNote,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = note.text,
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun DormUtilitySummaryCard(
    utility: UtilitySnapshot,
    isRefreshing: Boolean,
    liquidGlassEnabled: Boolean,
    onRefresh: () -> Unit
) {
    val palette = LocalGlassPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .iosCardSurface(
                liquidGlassEnabled = liquidGlassEnabled,
                cornerRadius = 18.dp
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = utility.roomLabel.ifBlank { "宿舍水电" },
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onRefresh,
                enabled = !isRefreshing,
                modifier = Modifier.size(26.dp)
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = palette.accent
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "刷新水电",
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val displayMeters = buildList {
            addAll(utility.meters.take(3))
            utility.netFee?.let { nf ->
                val expireDisplay = if (nf.expireDate.length >= 10) nf.expireDate.substring(5, 10) else nf.leftMoneyText
                val expireUnit = if (nf.expireDate.length >= 10) "到期" else "元"
                add(
                    com.drift.schedule.data.UtilityMeter(
                        areaName = "",
                        roomId = "",
                        eqptId = "netfee",
                        categoryName = nf.planName,
                        shortLabel = "校园网",
                        eqptName = nf.planName,
                        surplus = if (nf.isExpiringSoon) 0.0 else 99.0,
                        surplusText = expireDisplay,
                        unit = expireUnit,
                        isWater = false
                    )
                )
            }
        }
        if (displayMeters.isEmpty()) {
            Text(
                text = "轻点右上角刷新即可拉取宿舍水电与校园网费余量",
                color = palette.textSecondary,
                fontSize = 12.sp
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                displayMeters.forEach { meter ->
                    val isLow = if (meter.eqptId == "netfee") meter.surplus < 5.0 else meter.isLowBalance
                    val valueColor = when {
                        isLow -> palette.danger
                        meter.isWater -> palette.accent
                        else -> palette.textPrimary
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (palette.isDark) Color(0x14FFFFFF) else Color(0x08000000))
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = meter.shortLabel,
                            color = palette.textSecondary,
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${meter.surplusText}${meter.unit}",
                            color = valueColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TomorrowPreviewSection(
    isActuallyTomorrow: Boolean,
    nextDate: LocalDate,
    courses: List<CourseEvent>,
    notes: CourseNotesSnapshot,
    liquidGlassEnabled: Boolean,
    onCourseClick: (CourseEvent) -> Unit
) {
    val palette = LocalGlassPalette.current
    val prefix = if (isActuallyTomorrow) "明日预告" else "次日预告"

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "$prefix · ${nextDate.monthValue}月${nextDate.dayOfMonth}日 周${weekdayChinese(nextDate.dayOfWeek)}",
            color = palette.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .iosCardSurface(
                    liquidGlassEnabled = liquidGlassEnabled,
                    cornerRadius = 18.dp
                )
        ) {
            if (courses.isEmpty()) {
                Text(
                    text = if (isActuallyTomorrow) "明日无课，好好休息" else "次日无课",
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                )
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    courses.forEachIndexed { index, course ->
                        val note = notes.resolveFor(course)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onCourseClick(course) }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = course.timeRangeLabel().substringBefore("-"),
                                color = palette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.width(44.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = course.title,
                                    color = palette.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (note != null) {
                                    Text(
                                        text = "备注 · ${note.text}",
                                        color = palette.textTertiary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = course.room.ifBlank { "待定" },
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (index < courses.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = palette.separator,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CourseNoteSheetContent(
    event: CourseEvent,
    notes: CourseNotesSnapshot,
    onSave: (NoteScope, String) -> Unit,
    onDelete: (NoteScope) -> Unit
) {
    val palette = LocalGlassPalette.current
    val initialSessionNote = notes.sessionNoteFor(event)
    val initialCourseNote = notes.courseNoteFor(event)

    var selectedScope by remember(event) {
        mutableStateOf(
            if (initialSessionNote.isNotEmpty() || initialCourseNote.isEmpty()) NoteScope.SESSION else NoteScope.COURSE
        )
    }
    var text by remember(event, selectedScope) {
        mutableStateOf(
            if (selectedScope == NoteScope.SESSION) initialSessionNote else initialCourseNote
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(
            text = event.title,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "${event.start.toLocalDate()} · ${event.timeRangeLabel()} · ${event.room.ifBlank { "教室待定" }}",
            fontSize = 12.sp,
            color = palette.textSecondary
        )

        Spacer(modifier = Modifier.height(14.dp))

        // iOS Segmented Control for Scope
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (palette.isDark) Color(0x18FFFFFF) else Color(0x0F000000))
                .padding(3.dp)
        ) {
            listOf(
                NoteScope.SESSION to "仅本次课",
                NoteScope.COURSE to "整门课程"
            ).forEach { (scope, label) ->
                val active = selectedScope == scope
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) palette.solidCard else Color.Transparent)
                        .clickable { selectedScope = scope }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) palette.textPrimary else palette.textSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        IosPillTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = if (selectedScope == NoteScope.SESSION) "记录本次课作业、带书或调教室提醒"
            else "记录整门课通用备注（如考试要求、教师邮箱）",
            singleLine = false,
            minLines = 3,
            maxLines = 5
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (text.isNotBlank() ||
                (selectedScope == NoteScope.SESSION && initialSessionNote.isNotEmpty()) ||
                (selectedScope == NoteScope.COURSE && initialCourseNote.isNotEmpty())
            ) {
                TextButton(
                    onClick = { onDelete(selectedScope) }
                ) {
                    Text("删除备注", color = palette.danger)
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Button(onClick = { onSave(selectedScope, text) }) {
                Text("保存备注")
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

private fun buildProgressStatsSummary(schedule: ParsedSchedule, now: LocalDateTime): String {
    val today = now.toLocalDate()
    val sunday = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
    var remainingWeekClasses = 0
    var cursor = today
    while (!cursor.isAfter(sunday)) {
        val events = schedule.eventsOn(cursor)
        remainingWeekClasses += if (cursor == today) {
            events.count { it.end.isAfter(now) }
        } else {
            events.size
        }
        cursor = cursor.plusDays(1)
    }

    val tomorrowFirst = schedule.eventsOn(today.plusDays(1)).firstOrNull()
    val tomorrowHint = when {
        tomorrowFirst == null -> "明日无课"
        tomorrowFirst.start.hour >= 9 -> "明日无早八"
        else -> "明日首节 ${tomorrowFirst.timeRangeLabel().substringBefore("-")}"
    }

    val maxWeek = (schedule.courses.flatMap { it.weeks }.maxOrNull() ?: 18).coerceAtLeast(1)
    val totalDays = (maxWeek * 7).toDouble()
    val elapsedDays = ChronoUnit.DAYS.between(schedule.semesterStart, today).toDouble()
    val pct = ((elapsedDays / totalDays) * 100.0).toInt().coerceIn(0, 100)

    return "本周剩余 $remainingWeekClasses 节 · $tomorrowHint · 学期进度 $pct%"
}

@Composable
private fun WeekGridScheduleCard(
    schedule: ParsedSchedule,
    weekDays: List<LocalDate>,
    today: LocalDate,
    colorTheme: CourseColorTheme,
    liquidGlassEnabled: Boolean,
    onCourseClick: (CourseEvent) -> Unit
) {
    val palette = LocalGlassPalette.current
    val dayEvents = remember(schedule, weekDays) {
        weekDays.map { schedule.eventsOn(it) }
    }
    val maxSection = remember(dayEvents) {
        maxOf(10, dayEvents.flatten().maxOfOrNull { it.endSection } ?: 10).coerceAtMost(14)
    }
    val slotHeight = 52.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .iosCardSurface(
                liquidGlassEnabled = liquidGlassEnabled,
                cornerRadius = 18.dp
            )
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Column Headers (Period # + Mon..Sun)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.width(22.dp))
                weekDays.forEach { day ->
                    val isToday = day == today
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = weekdayChinese(day.dayOfWeek),
                            color = if (isToday) palette.accent else palette.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${day.monthValue}/${day.dayOfMonth}",
                            color = if (isToday) palette.accent else palette.textTertiary,
                            fontSize = 9.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
            Spacer(modifier = Modifier.height(4.dp))

            // Grid Body: Left Period Numbers + 7 Day Columns
            val totalHeight = slotHeight * maxSection
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(totalHeight)
            ) {
                // Period numbers column
                Column(
                    modifier = Modifier
                        .width(22.dp)
                        .height(totalHeight)
                ) {
                    for (p in 1..maxSection) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(slotHeight),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = p.toString(),
                                color = palette.textTertiary,
                                fontSize = 10.sp
                            )
                        }
                    }
                }

                // 7 Day Columns
                dayEvents.forEach { events ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(totalHeight)
                    ) {
                        events.forEach { event ->
                            val startSec = event.startSection.coerceIn(1, maxSection)
                            val endSec = event.endSection.coerceIn(startSec, maxSection)
                            val span = (endSec - startSec + 1)
                            val topOffset = slotHeight * (startSec - 1)
                            val blockHeight = slotHeight * span

                            val accent = CoursePalette.accentColor(event.title, colorTheme, palette.isDark)
                            val fill = CoursePalette.cardTintColor(event.title, colorTheme, palette.isDark)
                            val shape = RoundedCornerShape(9.dp)

                            Box(
                                modifier = Modifier
                                    .offset(y = topOffset)
                                    .fillMaxWidth()
                                    .height(blockHeight)
                                    .padding(horizontal = 2.dp, vertical = 2.dp)
                                    .clip(shape)
                                    .background(fill)
                                    .border(BorderStroke(0.6.dp, accent.copy(alpha = 0.45f)), shape)
                                    .clickable { onCourseClick(event) }
                                    .padding(horizontal = 3.dp, vertical = 4.dp)
                            ) {
                                Column {
                                    Text(
                                        text = event.title,
                                        color = palette.textPrimary,
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = if (span >= 2) 3 else 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (event.room.isNotBlank() && span >= 2) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = event.room,
                                            color = palette.textSecondary,
                                            fontSize = 8.sp,
                                            lineHeight = 10.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
