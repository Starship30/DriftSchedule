package com.drift.schedule.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drift.schedule.data.AccountCredentials
import com.drift.schedule.data.CourseEvent
import com.drift.schedule.data.weekdayChinese
import com.drift.schedule.ui.theme.LocalGlassPalette
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriftScheduleScreen(viewModel: ScheduleViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = LocalGlassPalette.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showJsonSheet by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importJsonUri(uri) {
                showJsonSheet = false
            }
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeMessage()
        }
    }

    val now = remember(state.selectedDate, state.cached) { LocalDateTime.now() }
    val today = now.toLocalDate()
    val schedule = state.cached.schedule
    val selectedWeek = schedule.weekNumberAt(state.selectedDate)
    val weekStart = state.selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val weekDays = remember(weekStart) { (0L..6L).map { weekStart.plusDays(it) } }
    val dayCourses = remember(schedule, state.selectedDate) { schedule.eventsOn(state.selectedDate) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.backgroundTop, palette.backgroundBottom)
                )
            )
    ) {
        // Subtle ambient Liquid Glass glow orbs
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.orbPrimary, Color.Transparent),
                    center = Offset(size.width * 0.16f, size.height * 0.12f),
                    radius = size.width * 0.68f
                ),
                radius = size.width * 0.68f,
                center = Offset(size.width * 0.16f, size.height * 0.12f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.orbSecondary, Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.42f),
                    radius = size.width * 0.62f
                ),
                radius = size.width * 0.62f,
                center = Offset(size.width * 0.88f, size.height * 0.42f)
            )
        }

        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
            ) {
                Spacer(modifier = Modifier.height(10.dp))

                // Top Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "DriftSchedule",
                                color = palette.textPrimary,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.4).sp
                            )
                            if (state.cached.isDemo) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(palette.accentSoft)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "示例课表",
                                        color = palette.accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        val weekLabel = if (selectedWeek > 0) "第 $selectedWeek 周" else "未开学"
                        Text(
                            text = "${state.selectedDate.monthValue}月${state.selectedDate.dayOfMonth}日 周${weekdayChinese(state.selectedDate.dayOfWeek)} · $weekLabel",
                            color = palette.textSecondary,
                            fontSize = 13.sp
                        )
                    }

                    GlassIconButton(
                        onClick = { viewModel.syncNow() },
                        enabled = !state.isSyncing
                    ) {
                        if (state.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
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

                    Spacer(modifier = Modifier.width(8.dp))

                    GlassIconButton(onClick = { showJsonSheet = true }) {
                        Icon(
                            imageVector = Icons.Rounded.DataObject,
                            contentDescription = "导入 JSON",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    GlassIconButton(onClick = { showAccountSheet = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "账号与设置",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                AnimatedVisibility(visible = state.isSyncing && state.syncProgress.isNotEmpty()) {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        cornerRadius = 16.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = palette.accent
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = state.syncProgress,
                                color = palette.textPrimary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Week Selector + 7-Day Glass Strip
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = { viewModel.shiftWeek(-1) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronLeft,
                                    contentDescription = "上一周",
                                    tint = palette.textSecondary
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (selectedWeek > 0) "第 $selectedWeek 周课表" else "开学前预览",
                                    color = palette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (state.selectedDate != today) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "回今天",
                                        color = palette.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(palette.accentSoft)
                                            .clickable { viewModel.jumpToToday() }
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = { viewModel.shiftWeek(1) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "下一周",
                                    tint = palette.textSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            weekDays.forEach { day ->
                                val isSelected = day == state.selectedDate
                                val isToday = day == today
                                val hasCourses = remember(schedule, day) { schedule.eventsOn(day).isNotEmpty() }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            when {
                                                isSelected -> palette.accent
                                                isToday -> palette.accentSoft
                                                else -> Color.Transparent
                                            }
                                        )
                                        .clickable { viewModel.selectDate(day) }
                                        .padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = weekdayChinese(day.dayOfWeek),
                                        color = if (isSelected) Color.White.copy(alpha = 0.85f) else palette.textSecondary,
                                        fontSize = 11.sp
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = day.dayOfMonth.toString(),
                                        color = if (isSelected) Color.White else palette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(4.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    !hasCourses -> Color.Transparent
                                                    isSelected -> Color.White
                                                    else -> palette.accent
                                                }
                                            )
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Course List
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (dayCourses.isEmpty()) {
                        item {
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                cornerRadius = 22.dp
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 42.dp, horizontal = 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "当日无课，好好休息",
                                        color = palette.textPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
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
                            CourseGlassCard(
                                event = event,
                                isToday = isViewingToday,
                                isFocus = event == focusEvent,
                                now = now
                            )
                        }
                    }

                    // Footer Status & Quick Actions
                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 18.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Widgets,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    val sourceText = if (state.cached.isDemo) "内置示例数据" else "本地离线 JSON 缓存"
                                    val syncText = if (schedule.lastSyncTimeMillis > 0L) {
                                        val dt = Instant.ofEpochMilli(schedule.lastSyncTimeMillis)
                                            .atZone(ZoneId.systemDefault())
                                            .toLocalDateTime()
                                        " · 更新于 ${dt.format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))}"
                                    } else {
                                        ""
                                    }
                                    Text(
                                        text = "$sourceText（${schedule.courses.size} 组课程）",
                                        color = palette.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "基准周一 ${schedule.semesterStart}$syncText",
                                        color = palette.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                TextButton(
                                    onClick = { viewModel.refreshWidgetManually() },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(text = "刷新组件", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showJsonSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showJsonSheet = false },
            sheetState = sheetState
        ) {
            JsonImportSheetContent(
                onImportText = { text ->
                    viewModel.importJsonText(text) { showJsonSheet = false }
                },
                onPickFile = {
                    filePicker.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                onResetDemo = {
                    viewModel.resetToDemoData()
                    showJsonSheet = false
                }
            )
        }
    }

    if (showAccountSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAccountSheet = false },
            sheetState = sheetState
        ) {
            AccountSyncSheetContent(
                credentials = state.credentials,
                onSaveAndSync = { user, pass, start ->
                    viewModel.saveAccountAndSync(user, pass, start) {
                        showAccountSheet = false
                    }
                },
                onClearAll = {
                    viewModel.clearCredentialsAndCache()
                    showAccountSheet = false
                }
            )
        }
    }
}

@Composable
private fun CourseGlassCard(
    event: CourseEvent,
    isToday: Boolean,
    isFocus: Boolean,
    now: LocalDateTime
) {
    val palette = LocalGlassPalette.current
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

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        highlighted = isFocus,
        cornerRadius = 20.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left vertical accent indicator
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(42.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(
                        when {
                            isFocus -> palette.accent
                            isFinished -> palette.textSecondary.copy(alpha = 0.35f)
                            else -> palette.textSecondary.copy(alpha = 0.65f)
                        }
                    )
            )

            Spacer(modifier = Modifier.width(12.dp))

            // Time column
            Column(modifier = Modifier.width(86.dp)) {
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

            // Course name + room/teacher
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
                        .background(
                            if (isFocus) palette.accentSoft else palette.pillUnselected
                        )
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = statusBadge,
                        color = if (isFocus) palette.accent else palette.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    cornerRadius: androidx.compose.ui.unit.Dp = 20.dp,
    content: @Composable () -> Unit
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val fillBrush = Brush.linearGradient(
        colors = if (highlighted) {
            listOf(palette.glassHighlightTop, palette.glassHighlightBottom)
        } else {
            listOf(palette.glassSurfaceTop, palette.glassSurfaceBottom)
        }
    )
    val borderBrush = Brush.linearGradient(
        colors = listOf(palette.glassBorderStart, palette.glassBorderEnd)
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(fillBrush)
            .border(BorderStroke(1.dp, borderBrush), shape)
    ) {
        content()
    }
}

@Composable
private fun GlassIconButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = LocalGlassPalette.current
    val shape = CircleShape
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = palette.glassSurfaceTop,
        border = BorderStroke(1.dp, palette.glassBorderStart),
        modifier = Modifier.size(38.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
private fun JsonImportSheetContent(
    onImportText: (String) -> Unit,
    onPickFile: () -> Unit,
    onResetDemo: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var jsonInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(
            text = "导入课表 JSON",
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "兼容韩师教务标准 JSON（含 sectionTimes、overrides）与旧版课表格式，导入后自动离线缓存并刷新小组件。",
            fontSize = 13.sp,
            color = LocalGlassPalette.current.textSecondary
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = {
                    val clip = clipboard.getText()?.text.orEmpty()
                    if (clip.isNotBlank()) {
                        jsonInput = clip
                        onImportText(clip)
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("粘贴并导入")
            }

            OutlinedButton(
                onClick = onPickFile,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("选择文件")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = jsonInput,
            onValueChange = { jsonInput = it },
            label = { Text("或直接粘贴 JSON 文本") },
            minLines = 5,
            maxLines = 8,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = { onImportText(jsonInput) },
            enabled = jsonInput.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("验证并应用 JSON")
        }

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(4.dp))

        TextButton(
            onClick = onResetDemo,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Text("恢复内置示例课表")
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun AccountSyncSheetContent(
    credentials: AccountCredentials,
    onSaveAndSync: (String, String, String) -> Unit,
    onClearAll: () -> Unit
) {
    var username by remember(credentials) { mutableStateOf(credentials.username) }
    var password by remember { mutableStateOf("") }
    var startDate by remember(credentials) { mutableStateOf(credentials.semesterStartDate) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(
            text = "校内教务同步",
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "凭证使用 Android EncryptedSharedPreferences 加密存储于本机。密码留空可沿用已保存密码；开学基准日须为第一周星期一。",
            fontSize = 13.sp,
            color = LocalGlassPalette.current.textSecondary
        )

        Spacer(modifier = Modifier.height(14.dp))

        OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            label = { Text("学号") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text(if (credentials.password.isNotEmpty()) "密码（留空保持原密码）" else "密码") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = startDate,
            onValueChange = { startDate = it },
            label = { Text("开学基准日（第一周周一，YYYY-MM-DD）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = { onSaveAndSync(username, password, startDate) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("保存并立即同步")
        }

        Spacer(modifier = Modifier.height(8.dp))

        TextButton(
            onClick = onClearAll,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Text(
                text = "清除本地凭证与课表缓存",
                color = LocalGlassPalette.current.danger
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}
