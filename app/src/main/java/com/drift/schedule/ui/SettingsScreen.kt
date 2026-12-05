package com.drift.schedule.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drift.schedule.BuildConfig
import com.drift.schedule.automation.ClassAutomationManager
import com.drift.schedule.automation.DynamicIslandOverlayManager
import com.drift.schedule.data.ScheduleRepository
import com.drift.schedule.ui.theme.CourseColorTheme
import com.drift.schedule.ui.theme.IosPillTextField
import com.drift.schedule.ui.theme.IosSwitch
import com.drift.schedule.ui.theme.LiquidGlassSupport
import com.drift.schedule.ui.theme.LocalGlassPalette
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

const val FEEDBACK_EMAIL = "rex.zhuang401@gmail.com"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: ScheduleUiState,
    viewModel: ScheduleViewModel,
    bottomContentPadding: Dp
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val schedule = state.cached.schedule

    var loginTab by remember { mutableStateOf(0) } // 0 = 账号密码, 1 = 手机号验证码
    var username by remember(state.credentials) { mutableStateOf(state.credentials.username) }
    var password by remember { mutableStateOf("") }
    var mobile by remember(state.credentials) { mutableStateOf(state.credentials.mobile) }
    var smsCode by remember { mutableStateOf("") }
    var startDateInput by remember(schedule.semesterStart) { mutableStateOf(schedule.semesterStart.toString()) }

    var showImportSheet by remember { mutableStateOf(false) }
    var showPartnerSheet by remember { mutableStateOf(false) }
    var showFeedbackSheet by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importJsonUri(uri) {
                showImportSheet = false
            }
        }
    }

    val partnerFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importPartnerJsonUri(uri) {
                showPartnerSheet = false
            }
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setOngoingStatusNotificationEnabled(true)
        } else {
            Toast.makeText(context, "未授予通知权限，无法显示课中实时状态条。", Toast.LENGTH_SHORT).show()
        }
    }

    val widgetBgPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.setWidgetBackgroundUri(uri)
        }
    }

    val lastSyncLabel = if (schedule.lastSyncTimeMillis > 0L) {
        val dt = Instant.ofEpochMilli(schedule.lastSyncTimeMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDateTime()
        dt.format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
    } else {
        "尚未同步"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = 18.dp,
                bottom = bottomContentPadding + 20.dp
            ),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text(
            text = "设置",
            color = palette.textPrimary,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.6).sp
        )

        // 1. 【课表同步】（iOS 分段切换：账号密码 / 手机号验证码 + 双通道直连/WebVPN）
        IosSettingsSection(title = "课表同步") {
            Text(
                text = "优先校内直连，外网不可达时自动切换公网 WebVPN 通道。凭证加密保存于本机；若同时保存学号密码，Token 过期时将自动静默续签。",
                fontSize = 12.sp,
                color = palette.textSecondary
            )
            Spacer(modifier = Modifier.height(12.dp))

            // iOS Segmented Control
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (palette.isDark) Color(0x1CFFFFFF) else Color(0x0F000000))
                    .padding(3.dp)
            ) {
                listOf("账号密码", "手机号验证码").forEachIndexed { index, label ->
                    val active = loginTab == index
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) palette.solidCard else Color.Transparent)
                            .clickable { loginTab = index }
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

            if (loginTab == 0) {
                IosPillTextField(
                    value = username,
                    onValueChange = { username = it },
                    placeholder = "学号",
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(10.dp))
                IosPillTextField(
                    value = password,
                    onValueChange = { password = it },
                    placeholder = if (state.credentials.password.isNotEmpty()) "密码（留空保持原密码）" else "密码",
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.saveAccountAndSync(username, password) },
                    enabled = !state.isSyncing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(state.syncProgress.ifBlank { "同步中…" })
                    } else {
                        Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("保存并立即同步")
                    }
                }
            } else {
                IosPillTextField(
                    value = mobile,
                    onValueChange = { mobile = it },
                    placeholder = "11 位手机号",
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IosPillTextField(
                        value = smsCode,
                        onValueChange = { smsCode = it },
                        placeholder = "短信验证码",
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = { viewModel.sendSmsCode(mobile) },
                        enabled = !state.isSendingSms && state.smsCooldownSeconds == 0 && !state.isSyncing
                    ) {
                        val btnText = when {
                            state.isSendingSms -> "发送中…"
                            state.smsCooldownSeconds > 0 -> "${state.smsCooldownSeconds}s"
                            else -> "获取验证码"
                        }
                        Text(btnText, fontSize = 13.sp)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.loginWithSmsAndSync(mobile, smsCode) },
                    enabled = !state.isSyncing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(state.syncProgress.ifBlank { "登录并同步中…" })
                    } else {
                        Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("验证码登录并同步")
                    }
                }
            }
        }

        // 2. 【课表数据】（极简合并单一入口：导入与订阅课表）
        IosSettingsSection(title = "课表数据") {
            val sourceLabel = if (state.cached.isDemo) "示例数据" else "本地缓存"
            val summary = "$sourceLabel · ${schedule.courses.size} 组课程 · $lastSyncLabel"
            IosNavigationRow(
                icon = Icons.Rounded.CloudDownload,
                title = "导入与订阅课表",
                subtitle = summary,
                onClick = { showImportSheet = true }
            )
            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(
                    onClick = { viewModel.resetToDemoData() },
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) {
                    Text("恢复示例课表", fontSize = 13.sp)
                }
                TextButton(
                    onClick = { viewModel.clearCredentialsAndCache() },
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) {
                    Text("清除凭证与缓存", color = palette.danger, fontSize = 13.sp)
                }
            }
        }

        // 3. 【学期设置】
        IosSettingsSection(title = "学期设置") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "第 1 周周一",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.textPrimary
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = schedule.semesterStart.toString(),
                        fontSize = 14.sp,
                        color = palette.textSecondary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (state.hasManualSemesterStartOverride) "手动覆写" else "自动识别",
                        color = palette.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(palette.accentSoft)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IosPillTextField(
                    value = startDateInput,
                    onValueChange = { startDateInput = it },
                    placeholder = "YYYY-MM-DD",
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(onClick = { viewModel.setManualSemesterStartOverride(startDateInput) }) {
                    Text("覆写")
                }
            }
            if (state.hasManualSemesterStartOverride) {
                Spacer(modifier = Modifier.height(4.dp))
                TextButton(
                    onClick = { viewModel.clearManualSemesterStartOverride() },
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) {
                    Text("恢复自动识别", fontSize = 13.sp)
                }
            }
        }

        // 4. 【通知与提醒】
        IosSettingsSection(title = "通知与提醒") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "上课自动静音",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "上课时自动切为静音/勿扰，下课后自动恢复原始响铃状态。",
                        fontSize = 12.sp,
                        color = palette.textSecondary
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                IosSwitch(
                    checked = state.autoMuteEnabled,
                    onCheckedChange = { wantEnable ->
                        if (wantEnable && !ClassAutomationManager.hasDndAccess(context)) {
                            Toast.makeText(
                                context,
                                "请先授予 DriftSchedule「勿扰权限」，授权后返回开启。",
                                Toast.LENGTH_LONG
                            ).show()
                            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { context.startActivity(intent) }
                        } else {
                            viewModel.setAutoMuteEnabled(wantEnable)
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "状态栏常驻进度通知",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "上课前 15 分钟至下课期间在通知栏与锁屏常驻显示课程进度条。",
                        fontSize = 12.sp,
                        color = palette.textSecondary
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                IosSwitch(
                    checked = state.ongoingStatusNotificationEnabled,
                    onCheckedChange = { wantEnable ->
                        if (wantEnable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !ClassAutomationManager.hasNotificationPermission(context)
                        ) {
                            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.setOngoingStatusNotificationEnabled(wantEnable)
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "顶部胶囊浮窗（仿灵动岛）",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "上课前 15 分钟至下课在顶部状态栏显示极简黑色胶囊，点击可展开教室与备注。",
                        fontSize = 12.sp,
                        color = palette.textSecondary
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                IosSwitch(
                    checked = state.dynamicIslandOverlayEnabled,
                    onCheckedChange = { wantEnable ->
                        if (wantEnable && !DynamicIslandOverlayManager.canDrawOverlays(context)) {
                            Toast.makeText(context, "请先开启“显示在其他应用上层”悬浮窗权限", Toast.LENGTH_LONG).show()
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            ).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { context.startActivity(intent) }
                        } else {
                            viewModel.setDynamicIslandOverlayEnabled(wantEnable)
                        }
                    }
                )
            }
        }

        // 5. 【外观与组件】
        IosSettingsSection(title = "外观与组件") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "液态玻璃效果",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val hint = when {
                        !LiquidGlassSupport.isAgslSupported ->
                            "需 Android 13+（API 33+）支持实时透镜折射与背景模糊，当前系统已平滑降级为纯色卡片。"
                        state.liquidGlassEnabled ->
                            "已开启顶栏、底栏与滑动选框的实时透镜折射、轻微色散与定向高光。"
                        else ->
                            "已关闭，App 与桌面小组件均切换为纯色圆角卡片。"
                    }
                    Text(text = hint, fontSize = 12.sp, color = palette.textSecondary)
                }
                Spacer(modifier = Modifier.width(12.dp))
                IosSwitch(
                    checked = state.liquidGlassEnabled,
                    onCheckedChange = { viewModel.setLiquidGlassEnabled(it) }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
            Spacer(modifier = Modifier.height(12.dp))

            // Course Color Palette 3-segment selector
            Text(
                text = "课程色卡",
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (palette.isDark) Color(0x1CFFFFFF) else Color(0x0F000000))
                    .padding(3.dp)
            ) {
                CourseColorTheme.entries.forEach { theme ->
                    val active = state.courseColorTheme == theme
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) palette.solidCard else Color.Transparent)
                            .clickable { viewModel.setCourseColorTheme(theme) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = theme.label,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) palette.textPrimary else palette.textSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
            Spacer(modifier = Modifier.height(10.dp))

            // Partner Schedule & Widget Binding
            val partnerSubtitle = when {
                state.partnerShareStopped -> "对方已停止共享（已保留本地最后缓存）"
                state.partnerSyncId.isNotBlank() -> "已订阅同步码 ${state.partnerSyncId} · 自动同步中"
                state.hasPartnerSchedule -> "已导入 TA 的课表（可切换各小组件显示）"
                else -> "开启 8 位同步码长期共享，或导入 TA 的课表"
            }
            IosNavigationRow(
                icon = Icons.Rounded.People,
                title = "双人 / 情侣课表",
                subtitle = partnerSubtitle,
                onClick = { showPartnerSheet = true }
            )

            if (state.hasPartnerSchedule) {
                Spacer(modifier = Modifier.height(8.dp))
                WidgetSourceToggleRow(
                    label = "2×2 极简小组件",
                    currentSource = state.widget2x2Source,
                    onSelect = { viewModel.setWidgetScheduleSource("2x2", it) }
                )
                Spacer(modifier = Modifier.height(6.dp))
                WidgetSourceToggleRow(
                    label = "4×2 标准小组件",
                    currentSource = state.widget4x2Source,
                    onSelect = { viewModel.setWidgetScheduleSource("4x2", it) }
                )
                Spacer(modifier = Modifier.height(6.dp))
                WidgetSourceToggleRow(
                    label = "4×4 全览小组件",
                    currentSource = state.widget4x4Source,
                    onSelect = { viewModel.setWidgetScheduleSource("4x4", it) }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
            Spacer(modifier = Modifier.height(10.dp))

            // Custom Widget Background Image
            IosNavigationRow(
                icon = Icons.Rounded.Image,
                title = "小组件自定义背景图",
                subtitle = if (state.hasCustomWidgetBg) "已启用自定义图片（点击更换）" else "从相册选择图片作为 2×2 / 4×2 / 4×4 背景",
                onClick = {
                    widgetBgPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            )

            if (state.hasCustomWidgetBg) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "背景遮罩浓度（${(state.widgetBgDimAlpha * 100).toInt()}%）",
                        fontSize = 12.sp,
                        color = palette.textSecondary
                    )
                    TextButton(
                        onClick = { viewModel.clearWidgetBackground() },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Text("恢复默认", color = palette.danger, fontSize = 12.sp)
                    }
                }
                Slider(
                    value = state.widgetBgDimAlpha,
                    onValueChange = { viewModel.setWidgetBgDimAlpha(it) },
                    onValueChangeFinished = { viewModel.commitWidgetBgDimAlpha() },
                    valueRange = 0f..0.75f
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "刷新全部桌面小组件",
                        fontSize = 15.sp,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "立即重绘 2×2、4×2 与 4×4 卡片",
                        fontSize = 12.sp,
                        color = palette.textSecondary
                    )
                }
                FilledTonalButton(onClick = { viewModel.refreshWidgetManually() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("刷新")
                }
            }
        }

        // 5. 【关于】
        IosSettingsSection(title = "关于") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "DriftSchedule",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.textPrimary
                )
                Text(
                    text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    fontSize = 13.sp,
                    color = palette.textSecondary
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
            Spacer(modifier = Modifier.height(8.dp))
            IosNavigationRow(
                icon = Icons.Rounded.BugReport,
                title = "问题反馈",
                subtitle = "附带版本与设备诊断信息提交反馈",
                onClick = { showFeedbackSheet = true }
            )
        }
    }

    // Unified Import & Subscription Bottom Sheet (3 clean options)
    if (showImportSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var showRemoteInput by remember { mutableStateOf(state.remoteJsonUrl.isNotBlank()) }
        var remoteUrlInput by remember(state.remoteJsonUrl) { mutableStateOf(state.remoteJsonUrl) }

        ModalBottomSheet(
            onDismissRequest = { showImportSheet = false },
            sheetState = sheetState,
            containerColor = palette.solidCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "导入与订阅课表",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "选择一种方式更新本地离线课表 JSON：",
                    fontSize = 12.sp,
                    color = palette.textSecondary
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Option 1: Clipboard
                IosNavigationRow(
                    icon = Icons.Rounded.ContentPaste,
                    title = "从剪贴板导入",
                    subtitle = "读取当前剪贴板中的标准课表 JSON",
                    onClick = {
                        val clip = clipboard.getText()?.text.orEmpty()
                        viewModel.importJsonText(clip) {
                            showImportSheet = false
                        }
                    }
                )

                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
                Spacer(modifier = Modifier.height(6.dp))

                // Option 2: Local .json file
                IosNavigationRow(
                    icon = Icons.Rounded.FolderOpen,
                    title = "选择本地 .json 文件",
                    subtitle = "从手机文件管理器导入课表文件",
                    onClick = {
                        filePicker.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                )

                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
                Spacer(modifier = Modifier.height(6.dp))

                // Option 3: Remote HTTPS JSON subscription URL
                IosNavigationRow(
                    icon = Icons.Rounded.Link,
                    title = "远程 JSON 订阅链接",
                    subtitle = if (state.remoteJsonUrl.isNotBlank()) state.remoteJsonUrl else "外网备选 HTTPS 订阅地址（可选）",
                    onClick = { showRemoteInput = !showRemoteInput }
                )

                if (showRemoteInput) {
                    Spacer(modifier = Modifier.height(10.dp))
                    IosPillTextField(
                        value = remoteUrlInput,
                        onValueChange = { remoteUrlInput = it },
                        placeholder = "https://example.com/schedule.json",
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                viewModel.saveRemoteJsonUrl(remoteUrlInput, syncImmediately = false)
                                showImportSheet = false
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("保存链接")
                        }
                        Button(
                            onClick = {
                                viewModel.saveRemoteJsonUrl(remoteUrlInput, syncImmediately = true)
                                showImportSheet = false
                            },
                            enabled = remoteUrlInput.isNotBlank() && !state.isSyncing,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("保存并拉取")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    // Partner Schedule Share & Smart Import Bottom Sheet
    if (showPartnerSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var smartInput by remember { mutableStateOf("") }
        var showAdvancedServer by remember { mutableStateOf(false) }
        var serverUrlInput by remember(state.shareApiBaseUrl) { mutableStateOf(state.shareApiBaseUrl) }

        ModalBottomSheet(
            onDismissRequest = { showPartnerSheet = false },
            sheetState = sheetState,
            containerColor = palette.solidCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "双人 / 情侣课表",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "开启长期自动共享后，你的课表更新时会自动推送到云端（不含个人备注）；也支持一次性 6 位短码或纯本地离线口令。",
                    fontSize = 12.sp,
                    color = palette.textSecondary
                )

                Spacer(modifier = Modifier.height(14.dp))

                // 1. Long-term Auto-Share Switch (Me -> Partner)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "自动共享我的课表",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "生成 8 位同步码，课表更新自动推送给 TA",
                            fontSize = 12.sp,
                            color = palette.textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    IosSwitch(
                        checked = state.autoShareMyScheduleEnabled,
                        onCheckedChange = { viewModel.setAutoShareMySchedule(it) }
                    )
                }

                if (state.autoShareMyScheduleEnabled && state.myShareSyncId.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (palette.isDark) Color(0x18FFFFFF) else Color(0x0D000000))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.myShareSyncId,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accent,
                                maxLines = 1
                            )
                            Text(
                                text = "8 位长期同步码 · 180 天滚动有效",
                                fontSize = 11.sp,
                                color = palette.textSecondary
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(state.myShareSyncId))
                                Toast.makeText(context, "已复制 8 位同步码", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Text("复制", fontSize = 13.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(
                            onClick = { viewModel.resetMyShareSyncCode() },
                            enabled = !state.isSharingBusy,
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            Text("重置同步码", fontSize = 13.sp)
                        }
                        TextButton(
                            onClick = { viewModel.stopAutoShareMySchedule() },
                            enabled = !state.isSharingBusy,
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            Text("停止共享", color = palette.danger, fontSize = 13.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // One-time 6-char invite code / offline Gzip fallback
                OutlinedButton(
                    onClick = { viewModel.generateMyShareCode() },
                    enabled = !state.isSharingBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("生成 6 位一次性邀请码（或离线口令）")
                }

                if (state.generatedShareValue.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (palette.isDark) Color(0x18FFFFFF) else Color(0x0D000000))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (state.generatedShareIsShortCode) {
                                    state.generatedShareValue
                                } else {
                                    state.generatedShareValue.take(28) + "…"
                                },
                                fontSize = if (state.generatedShareIsShortCode) 20.sp else 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accent,
                                maxLines = 1
                            )
                            Text(
                                text = if (state.generatedShareIsShortCode) "24 小时内有效 · 发给 TA 即可导入" else "纯本地离线压缩口令（完整复制发送）",
                                fontSize = 11.sp,
                                color = palette.textSecondary
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(state.generatedShareValue))
                                Toast.makeText(
                                    context,
                                    if (state.generatedShareIsShortCode) "已复制 6 位邀请码（24 小时内有效）" else "已复制离线课表口令",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        ) {
                            Text("复制", fontSize = 13.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
                Spacer(modifier = Modifier.height(14.dp))

                // 2. Smart Import / Subscribe Partner Schedule (8-char syncId / 6-char code / DRIFT1 / JSON)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "导入 / 订阅 TA 的课表",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary
                    )
                    if (state.partnerSyncId.isNotBlank()) {
                        Text(
                            text = if (state.partnerShareStopped) "对方已停止共享" else "已订阅 ${state.partnerSyncId}",
                            fontSize = 11.sp,
                            color = if (state.partnerShareStopped) palette.danger else palette.accent
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                IosPillTextField(
                    value = smartInput,
                    onValueChange = { smartInput = it },
                    placeholder = "输入 8 位同步码 / 6 位短码 / 口令 / JSON",
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val clip = clipboard.getText()?.text.orEmpty()
                            if (clip.isNotBlank()) {
                                smartInput = clip
                                viewModel.importPartnerSmartInput(clip) { showPartnerSheet = false }
                            }
                        },
                        enabled = !state.isSharingBusy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("粘贴并导入")
                    }
                    Button(
                        onClick = {
                            viewModel.importPartnerSmartInput(smartInput) { showPartnerSheet = false }
                        },
                        enabled = smartInput.isNotBlank() && !state.isSharingBusy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("立即导入")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = {
                            partnerFilePicker.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        Text("选择本地 .json 文件", fontSize = 13.sp)
                    }
                    TextButton(
                        onClick = { showAdvancedServer = !showAdvancedServer },
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        Text(if (showAdvancedServer) "收起服务器设置" else "高级：中转服务器", fontSize = 13.sp)
                    }
                }

                if (showAdvancedServer) {
                    Spacer(modifier = Modifier.height(6.dp))
                    IosPillTextField(
                        value = serverUrlInput,
                        onValueChange = { serverUrlInput = it },
                        placeholder = "https://your-worker.workers.dev",
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FilledTonalButton(
                        onClick = { viewModel.saveShareApiBaseUrl(serverUrlInput) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("保存中转服务器地址")
                    }
                }

                if (state.hasPartnerSchedule) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = {
                            viewModel.clearPartnerSchedule()
                            showPartnerSheet = false
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text("清除 TA 的课表", color = palette.danger, fontSize = 13.sp)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // Feedback Email Bottom Sheet (direct issue description + mailto:rex.zhuang401@gmail.com + copy fallback)
    if (showFeedbackSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val diagSummary = remember { buildDeviceDiagnostics() }
        var feedbackDesc by remember { mutableStateOf("") }

        ModalBottomSheet(
            onDismissRequest = { showFeedbackSheet = false },
            sheetState = sheetState,
            containerColor = palette.solidCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "问题反馈",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "收件箱：$FEEDBACK_EMAIL\n发送时将自动附带以下设备信息（不含账号与私人课表）：\n$diagSummary",
                    fontSize = 12.sp,
                    color = palette.textSecondary
                )

                Spacer(modifier = Modifier.height(12.dp))

                IosPillTextField(
                    value = feedbackDesc,
                    onValueChange = { feedbackDesc = it },
                    placeholder = "请简述你遇到的问题或改进建议…",
                    singleLine = false
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(FEEDBACK_EMAIL))
                            Toast.makeText(context, "已复制邮箱：$FEEDBACK_EMAIL", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("复制邮箱地址")
                    }
                    Button(
                        onClick = {
                            val sent = openEmailFeedback(context, feedbackDesc.trim(), diagSummary)
                            if (sent) {
                                showFeedbackSheet = false
                            } else {
                                Toast.makeText(
                                    context,
                                    "未检测到邮件应用，可点击“复制邮箱地址”手动发送",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("发送邮件反馈")
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

private fun buildDeviceDiagnostics(): String {
    val device = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
    return "App 版本：v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
        "Android 版本：Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
        "设备型号：$device"
}

private fun openEmailFeedback(context: Context, description: String, diagnostics: String): Boolean {
    val subject = "DriftSchedule v${BuildConfig.VERSION_NAME} 问题反馈"
    val bodyText = buildString {
        appendLine("【问题描述】")
        appendLine(description.ifBlank { "（请在此补充问题描述）" })
        appendLine()
        appendLine("【设备与版本信息】")
        append(diagnostics)
    }
    val mailtoUri = Uri.parse(
        "mailto:$FEEDBACK_EMAIL?subject=${Uri.encode(subject)}&body=${Uri.encode(bodyText)}"
    )
    val intent = Intent(Intent.ACTION_SENDTO, mailtoUri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}

@Composable
private fun IosNavigationRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val palette = LocalGlassPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textPrimary
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = palette.textSecondary,
                maxLines = 1
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = palette.textTertiary,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun WidgetSourceToggleRow(
    label: String,
    currentSource: String,
    onSelect: (String) -> Unit
) {
    val palette = LocalGlassPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = palette.textSecondary
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (palette.isDark) Color(0x1CFFFFFF) else Color(0x0F000000))
                .padding(2.dp)
        ) {
            listOf(
                ScheduleRepository.SOURCE_SELF to "我的",
                ScheduleRepository.SOURCE_PARTNER to "TA 的"
            ).forEach { (source, text) ->
                val active = currentSource == source
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) palette.solidCard else Color.Transparent)
                        .clickable { onSelect(source) }
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = text,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) palette.accent else palette.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun IosSettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(16.dp)
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = palette.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 12.dp, bottom = 6.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(palette.solidCard)
                .border(BorderStroke(0.5.dp, palette.solidCardBorder), shape)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            content = content
        )
    }
}
