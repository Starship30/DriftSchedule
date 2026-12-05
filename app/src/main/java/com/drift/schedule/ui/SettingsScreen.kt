package com.drift.schedule.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drift.schedule.BuildConfig
import com.drift.schedule.ui.theme.IosPillTextField
import com.drift.schedule.ui.theme.IosSwitch
import com.drift.schedule.ui.theme.LiquidGlassSupport
import com.drift.schedule.ui.theme.LocalGlassPalette
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// Extracted feedback URL constant for easy future customization
const val FEEDBACK_ISSUES_URL = "https://github.com/CaoLiang114/DriftSchedule/issues/new"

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

    var username by remember(state.credentials) { mutableStateOf(state.credentials.username) }
    var password by remember { mutableStateOf("") }
    var startDateInput by remember(schedule.semesterStart) { mutableStateOf(schedule.semesterStart.toString()) }

    var showImportSheet by remember { mutableStateOf(false) }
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

        // 1. 【课表同步】
        IosSettingsSection(title = "课表同步") {
            Text(
                text = "凭证使用 EncryptedSharedPreferences 加密保存。前台启动（距上次超过 20 分钟）与每日凌晨 03:30 自动静默同步，外网不可达时自动降级为离线模式。",
                fontSize = 12.sp,
                color = palette.textSecondary
            )
            Spacer(modifier = Modifier.height(12.dp))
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

        // 4. 【外观与组件】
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

    // Feedback Action Bottom Sheet (GitHub Issues or System Share/Email with diagnostics)
    if (showFeedbackSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val diagSummary = remember { buildDeviceDiagnostics() }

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
                    text = "将自动附带以下环境信息（不含账号与私人课表）：\n$diagSummary",
                    fontSize = 12.sp,
                    color = palette.textSecondary
                )

                Spacer(modifier = Modifier.height(14.dp))

                IosNavigationRow(
                    icon = Icons.Rounded.BugReport,
                    title = "前往 GitHub Issues 提交",
                    subtitle = "在浏览器打开预填好环境信息的反馈页",
                    onClick = {
                        showFeedbackSheet = false
                        openGithubFeedback(context, diagSummary)
                    }
                )

                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
                Spacer(modifier = Modifier.height(6.dp))

                IosNavigationRow(
                    icon = Icons.Rounded.Share,
                    title = "通过邮件 / 系统分享发送",
                    subtitle = "调用邮件或其他应用发送诊断信息",
                    onClick = {
                        showFeedbackSheet = false
                        shareFeedbackDiagnostics(context, diagSummary)
                    }
                )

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

private fun openGithubFeedback(context: Context, diagnostics: String) {
    val title = URLEncoder.encode("[反馈] DriftSchedule v${BuildConfig.VERSION_NAME}", "UTF-8")
    val body = URLEncoder.encode(
        "### 问题描述\n请描述你遇到的问题或建议：\n\n### 环境信息\n$diagnostics\n",
        "UTF-8"
    )
    val url = "$FEEDBACK_ISSUES_URL?title=$title&body=$body"
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun shareFeedbackDiagnostics(context: Context, diagnostics: String) {
    val text = "【DriftSchedule 问题反馈】\n请在此描述问题：\n\n---\n$diagnostics"
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "DriftSchedule v${BuildConfig.VERSION_NAME} 问题反馈")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val chooser = Intent.createChooser(sendIntent, "发送问题反馈").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(chooser) }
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
