package com.drift.schedule.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.graphics.lerp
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
import androidx.compose.ui.text.input.KeyboardType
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
import com.drift.schedule.MainActivity
import com.drift.schedule.data.CourseEvent
import com.drift.schedule.data.CourseNotesSnapshot
import com.drift.schedule.data.NoteScope
import com.drift.schedule.data.ParsedSchedule
import com.drift.schedule.data.ResolvedCourseNote
import com.drift.schedule.data.weekdayChinese
import com.drift.schedule.ui.theme.CourseColorTheme
import com.drift.schedule.ui.theme.CoursePalette
import com.drift.schedule.ui.theme.FloatingGlassBar
import com.drift.schedule.ui.theme.IosIcons
import com.drift.schedule.ui.theme.IosPillTextField
import com.drift.schedule.ui.theme.LiquidGlassSupport
import com.drift.schedule.ui.theme.LocalGlassPalette
import com.drift.schedule.ui.theme.iosCardSurface
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

data class NavTabRequest(
    val tab: String,
    val academicSubTab: Int = 0,
    val nonce: Long = 0L
)

private enum class DriftTab(val label: String, val icon: ImageVector) {
    SCHEDULE("课表", IosIcons.Calendar),
    LIFE("生活", IosIcons.Bolt),
    ACADEMIC("学业", IosIcons.GraduationCap),
    SETTINGS("设置", IosIcons.Gear)
}

@Composable
fun DriftScheduleScreen(
    viewModel: ScheduleViewModel,
    navRequest: NavTabRequest? = null
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = LocalGlassPalette.current
    val density = LocalDensity.current
    var currentTab by remember { mutableStateOf(DriftTab.SCHEDULE) }
    var requestedAcademicSubTab by remember { mutableIntStateOf(0) }
    var academicSubTabNonce by remember { mutableStateOf(0L) }
    var activeToastMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(navRequest?.nonce) {
        val req = navRequest ?: return@LaunchedEffect
        currentTab = when (req.tab) {
            MainActivity.TAB_LIFE -> DriftTab.LIFE
            MainActivity.TAB_ACADEMIC -> {
                requestedAcademicSubTab = req.academicSubTab.coerceIn(0, 1)
                academicSubTabNonce = req.nonce
                DriftTab.ACADEMIC
            }
            MainActivity.TAB_SETTINGS -> DriftTab.SETTINGS
            else -> DriftTab.SCHEDULE
        }
    }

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

    if (!state.disclaimerAccepted) {
        AlertDialog(
            onDismissRequest = { /* require explicit acknowledgment once */ },
            title = {
                Text(
                    text = "使用声明与免责提示",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Text(
                    text = "1. 非官方工具：Drift 为学生个人开发的第三方校园辅助工具，与韩山师范学院官方及教务、后勤部门无任何隶属或授权关系。\n\n" +
                        "2. 数据仅供参考：课表、考试、成绩、水电与校园网数据实时拉取自学校公开接口，可能受网络波动、系统维护或临时调课影响而产生延迟或误差，请务必以学校官方教务系统与通知为准。开发者不对因数据偏差或提醒延迟造成的迟到、漏考、断水断电等后果承担责任。\n\n" +
                        "3. 本地隐私安全：本应用无第三方账号云库，登录凭证仅加密保存在本机，绝不保存明文密码，亦不上传或收集个人隐私数据。\n\n" +
                        "继续使用即表示你已阅读并同意上述声明（可随时在「设置 → 关于 Drift」查看完整条款）。",
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.acceptDisclaimer() }) {
                    Text("我已知晓并同意")
                }
            }
        )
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
            // Active Tab Content (adaptive for edge-to-edge phones, foldables & tablets)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .onGloballyPositioned { coords ->
                        tabBackdropRootOffset = coords.positionInRoot()
                    }
                    .drawWithContent {
                        if (state.liquidGlassEnabled && LiquidGlassSupport.isAgslSupported) {
                            tabBackdropLayer.record {
                                drawRect(palette.background)
                                this@drawWithContent.drawContent()
                            }
                            drawLayer(tabBackdropLayer)
                        } else {
                            this@drawWithContent.drawContent()
                        }
                    },
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                ) {
                    when (currentTab) {
                        DriftTab.SCHEDULE -> ScheduleMainPage(
                            state = state,
                            viewModel = viewModel,
                            bottomContentPadding = bottomBarInsetDp
                        )
                        DriftTab.LIFE -> LifeScreen(
                            state = state,
                            viewModel = viewModel,
                            bottomContentPadding = bottomBarInsetDp
                        )
                        DriftTab.ACADEMIC -> AcademicScreen(
                            state = state,
                            viewModel = viewModel,
                            bottomContentPadding = bottomBarInsetDp,
                            requestedSubTab = requestedAcademicSubTab,
                            subTabNonce = academicSubTabNonce
                        )
                        DriftTab.SETTINGS -> SettingsScreen(
                            state = state,
                            viewModel = viewModel,
                            bottomContentPadding = bottomBarInsetDp
                        )
                    }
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
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                FloatingGlassBar(
                    backdropLayer = tabBackdropLayer,
                    backdropRootOffset = tabBackdropRootOffset,
                    liquidGlassEnabled = state.liquidGlassEnabled,
                    cornerRadius = 31.dp,
                    shape = CircleShape,
                    modifier = Modifier
                        .widthIn(max = 440.dp)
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
                                            modifier = Modifier.size(23.dp)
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

                            // Layer 2 (Middle): Soft neutral gray sliding indicator pill (distinct from crystal-clear glass outer shell)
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
                                        if (palette.isDark) Color.White.copy(alpha = if (isDragging) 0.16f else 0.13f)
                                        else Color.Black.copy(alpha = if (isDragging) 0.09f else 0.07f)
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
                                            modifier = Modifier.size(23.dp)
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
    var showWeekJumpDialog by remember { mutableStateOf(false) }
    val swipeDragOffsetX = remember { Animatable(0f) }
    val swipeScope = rememberCoroutineScope()
    val latestSelectedDate by rememberUpdatedState(state.selectedDate)
    val latestIsWeekGrid by rememberUpdatedState(state.isWeekGridView)

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val headerTopInsetDp = with(density) {
        if (floatingHeaderHeightPx > 0) floatingHeaderHeightPx.toDp() + 16.dp else statusBarTop + 210.dp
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
                .pointerInput(Unit) {
                    var dragAccumX = 0f
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragAccumX = 0f
                            swipeScope.launch { swipeDragOffsetX.snapTo(0f) }
                        },
                        onDragCancel = {
                            dragAccumX = 0f
                            swipeScope.launch {
                                swipeDragOffsetX.animateTo(
                                    0f,
                                    spring(dampingRatio = 0.82f, stiffness = 480f)
                                )
                            }
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            dragAccumX += dragAmount
                            val clamped = (dragAccumX * 0.36f).coerceIn(-120f, 120f)
                            swipeScope.launch { swipeDragOffsetX.snapTo(clamped) }
                        },
                        onDragEnd = {
                            val threshold = 72f
                            if (dragAccumX < -threshold) {
                                if (latestIsWeekGrid) {
                                    viewModel.shiftWeek(1)
                                } else {
                                    viewModel.selectDate(latestSelectedDate.plusDays(1))
                                }
                            } else if (dragAccumX > threshold) {
                                if (latestIsWeekGrid) {
                                    viewModel.shiftWeek(-1)
                                } else {
                                    viewModel.selectDate(latestSelectedDate.minusDays(1))
                                }
                            }
                            dragAccumX = 0f
                            swipeScope.launch {
                                swipeDragOffsetX.animateTo(
                                    0f,
                                    spring(dampingRatio = 0.82f, stiffness = 480f)
                                )
                            }
                        }
                    )
                }
                .onGloballyPositioned { coords ->
                    listRootOffset = coords.positionInRoot()
                }
                .drawWithContent {
                    if (state.liquidGlassEnabled && LiquidGlassSupport.isAgslSupported) {
                        contentLayer.record {
                            drawRect(palette.background)
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(contentLayer)
                    } else {
                        this@drawWithContent.drawContent()
                    }
                },
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = headerTopInsetDp,
                bottom = bottomContentPadding + 8.dp
            ),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            // Lightweight single-line progress stats caption (16dp below date bar, 10dp above first card)
            item {
                Text(
                    text = statsLine,
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                )
            }

            if (state.isWeekGridView) {
                item {
                    val weekMonday = weekDays.first()
                    AnimatedContent(
                        targetState = weekMonday,
                        transitionSpec = {
                            val forward = targetState.isAfter(initialState)
                            val enterOffset: (Int) -> Int = { if (forward) (it * 0.28f).toInt() else -(it * 0.28f).toInt() }
                            val exitOffset: (Int) -> Int = { if (forward) -(it * 0.28f).toInt() else (it * 0.28f).toInt() }
                            (slideInHorizontally(spring(dampingRatio = 0.88f, stiffness = 460f), enterOffset) + fadeIn(tween(180))) togetherWith
                                (slideOutHorizontally(tween(160), exitOffset) + fadeOut(tween(140)))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                translationX = swipeDragOffsetX.value
                            },
                        label = "weekGridCardSlide"
                    ) { targetMonday ->
                        val targetWeekDays = remember(targetMonday) {
                            (0L..6L).map { targetMonday.plusDays(it) }
                        }
                        WeekGridScheduleCard(
                            schedule = schedule,
                            weekDays = targetWeekDays,
                            today = today,
                            colorTheme = state.courseColorTheme,
                            liquidGlassEnabled = state.liquidGlassEnabled,
                            onCourseClick = { editingNoteEvent = it }
                        )
                    }
                }
            } else {
                item {
                    AnimatedContent(
                        targetState = state.selectedDate,
                        transitionSpec = {
                            val forward = targetState.isAfter(initialState)
                            val enterOffset: (Int) -> Int = { if (forward) (it * 0.25f).toInt() else -(it * 0.25f).toInt() }
                            val exitOffset: (Int) -> Int = { if (forward) -(it * 0.25f).toInt() else (it * 0.25f).toInt() }
                            (slideInHorizontally(spring(dampingRatio = 0.88f, stiffness = 480f), enterOffset) + fadeIn(tween(170))) togetherWith
                                (slideOutHorizontally(tween(150), exitOffset) + fadeOut(tween(130)))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                translationX = swipeDragOffsetX.value
                            },
                        label = "dayScheduleCardSlide"
                    ) { targetDate ->
                        val targetDayCourses = remember(schedule, targetDate) { schedule.eventsOn(targetDate) }
                        val targetNextDay = targetDate.plusDays(1)
                        val targetNextDayCourses = remember(schedule, targetNextDay) { schedule.eventsOn(targetNextDay) }
                        val isViewingToday = targetDate == today
                        val focusEvent = if (isViewingToday) {
                            targetDayCourses.firstOrNull { !it.start.isAfter(now) && it.end.isAfter(now) }
                                ?: targetDayCourses.firstOrNull { it.end.isAfter(now) }
                        } else {
                            null
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(11.dp)
                        ) {
                            if (targetDayCourses.isEmpty()) {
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
                            } else {
                                targetDayCourses.forEach { event ->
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

                            Spacer(modifier = Modifier.height(11.dp))
                            TomorrowPreviewSection(
                                isActuallyTomorrow = isViewingToday,
                                nextDate = targetNextDay,
                                courses = targetNextDayCourses,
                                notes = state.notes,
                                liquidGlassEnabled = state.liquidGlassEnabled,
                                onCourseClick = { editingNoteEvent = it }
                            )
                        }
                    }
                }
            }
        }

        // 2. Top iOS Large Title Navigation + Standalone Floating Week/Date Bar
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    floatingHeaderHeightPx = coords.size.height
                }
                .background(palette.background.copy(alpha = 0.88f))
                .statusBarsPadding()
                .padding(top = 22.dp, start = 16.dp, end = 16.dp, bottom = 4.dp)
        ) {
            // Liberated iOS Large Title Row directly over page background (zero card wrapper)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Drift",
                        color = palette.textPrimary,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val weekText = if (selectedWeek > 0) "第 $selectedWeek 周" else "未开学"
                    val subtitleText = if (state.isWeekGridView) {
                        "${state.selectedDate.year}年${state.selectedDate.monthValue}月 · $weekText"
                    } else {
                        "${state.selectedDate.monthValue}月${state.selectedDate.dayOfMonth}日 周${weekdayChinese(state.selectedDate.dayOfWeek)} · $weekText"
                    }
                    Text(
                        text = subtitleText,
                        color = palette.textSecondary,
                        fontSize = 13.sp,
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
                            imageVector = IosIcons.CloudSlash,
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
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (state.isWeekGridView) IosIcons.ListAgenda else IosIcons.Grid,
                        contentDescription = if (state.isWeekGridView) "切回日视图" else "切到整周网格",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = { viewModel.syncNow() },
                    enabled = !state.isSyncing,
                    modifier = Modifier.size(34.dp)
                ) {
                    if (state.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = palette.accent
                        )
                    } else {
                        Icon(
                            imageVector = IosIcons.ArrowClockwise,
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
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Standalone Floating Week & Weekday Selector Bar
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
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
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
                                imageVector = IosIcons.ChevronLeft,
                                contentDescription = "上一周",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showWeekJumpDialog = true }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (selectedWeek > 0) "第 $selectedWeek 周" else "开学前",
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        IconButton(
                            onClick = { viewModel.shiftWeek(1) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = IosIcons.ChevronRight,
                                contentDescription = "下一周",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    AnimatedVisibility(visible = !state.isWeekGridView) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            // Spring-Sliding Weekday Strip (Mon-Sun)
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

    // Week Jump Dialog
    if (showWeekJumpDialog) {
        var weekInput by remember(selectedWeek) {
            mutableStateOf(if (selectedWeek > 0) selectedWeek.toString() else "1")
        }
        val parsedWeek = weekInput.trim().toIntOrNull()
        val isValidWeek = parsedWeek != null && parsedWeek in 1..30
        AlertDialog(
            onDismissRequest = { showWeekJumpDialog = false },
            containerColor = palette.solidCard,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = {
                Text(
                    text = "跳转至指定周次",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "输入第 1 – 30 周快速切换课表视图",
                        fontSize = 13.sp,
                        color = palette.textSecondary
                    )
                    OutlinedTextField(
                        value = weekInput,
                        onValueChange = { raw ->
                            weekInput = raw.filter { it.isDigit() }.take(2)
                        },
                        singleLine = true,
                        label = { Text("目标周次") },
                        placeholder = { Text("例如 12") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (isValidWeek) {
                            viewModel.jumpToWeek(parsedWeek!!)
                            showWeekJumpDialog = false
                        }
                    },
                    enabled = isValidWeek
                ) {
                    Text(
                        text = "跳转",
                        color = if (isValidWeek) palette.accent else palette.textTertiary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            viewModel.jumpToToday()
                            showWeekJumpDialog = false
                        }
                    ) {
                        Text("回到本周", color = palette.accent)
                    }
                    TextButton(onClick = { showWeekJumpDialog = false }) {
                        Text("取消", color = palette.textSecondary)
                    }
                }
            }
        )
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
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val selectedIndex = (selectedDate.dayOfWeek.value - 1).coerceIn(0, 6)
    val stripHeight = 56.dp

    // High-contrast iOS Indigo for days with classes; low-saturation muted gray for empty days
    val hasClassNumberColor = if (palette.isDark) Color(0xFF818CF8) else Color(0xFF4F46E5)
    val emptyDayNumberColor = if (palette.isDark) Color(0xFF636366) else Color(0xFFAEAEB2)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(stripHeight)
    ) {
        val cellWidth = maxWidth / 7
        val cellWidthPx = with(density) { cellWidth.toPx() }
        val maxOffsetPx = (cellWidthPx * 6f).coerceAtLeast(0f)

        val indicatorOffsetPx = remember { Animatable(selectedIndex * cellWidthPx) }
        var isDragging by remember { mutableStateOf(false) }
        val latestWeekDays by rememberUpdatedState(weekDays)

        LaunchedEffect(selectedIndex, cellWidthPx) {
            if (!isDragging) {
                indicatorOffsetPx.animateTo(
                    targetValue = selectedIndex * cellWidthPx,
                    animationSpec = spring(
                        dampingRatio = 0.72f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
        }

        val pillScale by animateFloatAsState(
            targetValue = if (isDragging) 1.07f else 1f,
            animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
            label = "weekdayLensScale"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(cellWidthPx) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downX = down.position.x
                        var dragged = false
                        var latestX = downX

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val currX = change.position.x
                            if (!dragged && kotlin.math.abs(currX - downX) > touchSlop) {
                                dragged = true
                                isDragging = true
                            }
                            if (dragged) {
                                change.consume()
                                latestX = currX
                                val targetOffset = (currX - cellWidthPx * 0.5f).coerceIn(0f, maxOffsetPx)
                                coroutineScope.launch { indicatorOffsetPx.snapTo(targetOffset) }
                            }
                        }

                        isDragging = false
                        val targetIdx = if (dragged) {
                            ((indicatorOffsetPx.value + cellWidthPx * 0.5f) / cellWidthPx)
                                .toInt()
                                .coerceIn(0, 6)
                        } else {
                            (downX / cellWidthPx).toInt().coerceIn(0, 6)
                        }
                        onSelectDate(latestWeekDays[targetIdx])
                        coroutineScope.launch {
                            indicatorOffsetPx.animateTo(
                                targetValue = targetIdx * cellWidthPx,
                                animationSpec = spring(
                                    dampingRatio = 0.72f,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                        }
                    }
                }
        ) {
            // Layer 1 (Bottom): Unselected dates (visible outside the moving Liquid Glass lens)
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                weekDays.forEach { day ->
                    val isToday = day == today
                    val hasCourses = remember(day, weekDays) { hasCourseOn(day) }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = weekdayChinese(day.dayOfWeek),
                            color = when {
                                isToday -> palette.accent
                                hasCourses -> palette.textSecondary
                                else -> emptyDayNumberColor
                            },
                            fontSize = 11.sp,
                            fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = day.dayOfMonth.toString(),
                            color = when {
                                isToday -> palette.accent
                                hasCourses -> hasClassNumberColor
                                else -> emptyDayNumberColor
                            },
                            fontSize = 15.sp,
                            fontWeight = when {
                                isToday -> FontWeight.Bold
                                hasCourses -> FontWeight.SemiBold
                                else -> FontWeight.Normal
                            }
                        )
                    }
                }
            }

            // Layer 2 (Middle): Draggable Liquid Glass indicator lens
            val capsuleShape = RoundedCornerShape(15.dp)
            Box(
                modifier = Modifier
                    .offset { IntOffset(indicatorOffsetPx.value.roundToInt(), 0) }
                    .width(cellWidth)
                    .fillMaxSize()
                    .padding(horizontal = 3.dp, vertical = 2.dp)
                    .graphicsLayer {
                        scaleX = pillScale
                        scaleY = pillScale
                    }
                    .clip(capsuleShape)
                    .background(
                        if (palette.isDark) Color.White.copy(alpha = if (isDragging) 0.17f else 0.14f)
                        else Color.Black.copy(alpha = if (isDragging) 0.09f else 0.07f)
                    )
                    .border(
                        width = if (liquidGlassEnabled) 0.5.dp else 0.dp,
                        color = if (palette.isDark) Color.White.copy(alpha = if (isDragging) 0.24f else 0.12f)
                        else Color.White.copy(alpha = if (isDragging) 0.75f else 0.55f),
                        shape = capsuleShape
                    )
            )

            // Layer 3 (Top): Pure iOS Blue dates dynamically clipped to the moving lens Path
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        val hPad = 3.dp.toPx()
                        val vPad = 2.dp.toPx()
                        val cx = indicatorOffsetPx.value + cellWidthPx * 0.5f
                        val cy = size.height * 0.5f
                        val scaledW = (cellWidthPx - hPad * 2f) * pillScale
                        val scaledH = (size.height - vPad * 2f) * pillScale
                        val cornerPx = 15.dp.toPx() * pillScale
                        val clip = Path().apply {
                            addRoundRect(
                                RoundRect(
                                    left = cx - scaledW * 0.5f,
                                    top = cy - scaledH * 0.5f,
                                    right = cx + scaledW * 0.5f,
                                    bottom = cy + scaledH * 0.5f,
                                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                                )
                            )
                        }
                        clipPath(clip) {
                            this@drawWithContent.drawContent()
                        }
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                weekDays.forEach { day ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = weekdayChinese(day.dayOfWeek),
                            color = palette.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = day.dayOfMonth.toString(),
                            color = palette.accent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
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
                .padding(horizontal = 15.dp, vertical = 16.dp)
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
                        imageVector = IosIcons.PencilLine,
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
    val slotHeight = 54.dp

    // Pure Apple Calendar week grid: NO heavy white card wrapper or drop shadow
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 12.dp)
    ) {
        // Lightweight Column Headers (Mon..Sun)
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
                        color = if (isToday) palette.accent else palette.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (isToday) palette.accent else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = day.dayOfMonth.toString(),
                            color = if (isToday) Color.White else palette.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(thickness = 0.5.dp, color = palette.separator)

        // Grid Body: 0.5dp hairline horizontal period lines + Apple Calendar course blocks
        val totalHeight = slotHeight * maxSection
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeight)
        ) {
            // Background 0.5dp hairline period dividers
            Column(modifier = Modifier.fillMaxSize()) {
                for (p in 1..maxSection) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(slotHeight)
                    ) {
                        if (p > 1) {
                            HorizontalDivider(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 22.dp),
                                thickness = 0.5.dp,
                                color = if (palette.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.055f)
                            )
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxSize()) {
                // Left period numbers column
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
                            val fill = accent.copy(alpha = if (palette.isDark) 0.18f else 0.14f)
                            val titleTextColor = if (palette.isDark) {
                                lerp(accent, Color.White, 0.52f)
                            } else {
                                lerp(accent, Color.Black, 0.38f)
                            }
                            val roomTextColor = titleTextColor.copy(alpha = 0.78f)
                            val shape = RoundedCornerShape(8.dp)

                            // Apple Calendar block: NO outer border, 3dp rounded left accent bar + soft same-hue fill
                            Row(
                                modifier = Modifier
                                    .offset(y = topOffset)
                                    .fillMaxWidth()
                                    .height(blockHeight)
                                    .padding(horizontal = 1.5.dp, vertical = 1.5.dp)
                                    .clip(shape)
                                    .background(fill)
                                    .clickable { onCourseClick(event) }
                                    .padding(start = 2.dp, end = 3.dp, top = 3.dp, bottom = 3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(accent)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = event.title,
                                        color = titleTextColor,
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
                                            color = roomTextColor,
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
