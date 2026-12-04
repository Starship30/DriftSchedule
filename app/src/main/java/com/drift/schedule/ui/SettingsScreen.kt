package com.drift.schedule.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drift.schedule.BuildConfig
import com.drift.schedule.ui.theme.LiquidGlassSupport
import com.drift.schedule.ui.theme.LocalGlassPalette
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun SettingsScreen(
    state: ScheduleUiState,
    viewModel: ScheduleViewModel,
    bottomContentPadding: Dp
) {
    val palette = LocalGlassPalette.current
    val clipboard = LocalClipboardManager.current
    val schedule = state.cached.schedule

    var username by remember(state.credentials) { mutableStateOf(state.credentials.username) }
    var password by remember { mutableStateOf("") }
    var remoteUrlInput by remember(state.remoteJsonUrl) { mutableStateOf(state.remoteJsonUrl) }
    var startDateInput by remember(schedule.semesterStart) { mutableStateOf(schedule.semesterStart.toString()) }
    var manualJsonInput by remember { mutableStateOf("") }
    var showManualJsonBox by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importJsonUri(uri)
        }
    }

    val lastSyncLabel = if (schedule.lastSyncTimeMillis > 0L) {
        val dt = Instant.ofEpochMilli(schedule.lastSyncTimeMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDateTime()
        dt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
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
                    text = "校内教务凭证由 EncryptedSharedPreferences 加密保存。前台启动（距上次超过 20 分钟）与每日凌晨 03:30 将静默同步；外网无法访问教务时自动静默降级为离线模式。",
                    fontSize = 12.sp,
                    color = palette.textSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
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
                    label = { Text(if (state.credentials.password.isNotEmpty()) "密码（留空保持原密码）" else "密码") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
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

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "远程 JSON 订阅链接（可选 · 外网备选）",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "配置自定义 HTTPS 链接后，外网连不上校内教务时将自动拉取该标准格式课表 JSON。",
                    fontSize = 12.sp,
                    color = palette.textSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = remoteUrlInput,
                    onValueChange = { remoteUrlInput = it },
                    label = { Text("https://example.com/schedule.json") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.saveRemoteJsonUrl(remoteUrlInput, syncImmediately = false) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("保存链接")
                    }
                    FilledTonalButton(
                        onClick = { viewModel.saveRemoteJsonUrl(remoteUrlInput, syncImmediately = true) },
                        enabled = remoteUrlInput.isNotBlank() && !state.isSyncing,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("立即拉取")
                    }
                }
            }

            // 2. 【JSON 导入与缓存】
            IosSettingsSection(title = "JSON 导入与缓存") {
                val source = if (state.cached.isDemo) "内置示例数据" else "本地离线 JSON 缓存"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "当前数据源", fontSize = 14.sp, color = palette.textPrimary)
                    Text(text = source, fontSize = 13.sp, color = palette.textSecondary)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "缓存课程组数", fontSize = 14.sp, color = palette.textPrimary)
                    Text(text = "${schedule.courses.size} 组", fontSize = 13.sp, color = palette.textSecondary)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "上次更新时间", fontSize = 14.sp, color = palette.textPrimary)
                    Text(text = lastSyncLabel, fontSize = 13.sp, color = palette.textSecondary)
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            val clip = clipboard.getText()?.text.orEmpty()
                            viewModel.importJsonText(clip)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("剪贴板导入")
                    }
                    OutlinedButton(
                        onClick = { filePicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("选择 .json")
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = { showManualJsonBox = !showManualJsonBox },
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        Text(if (showManualJsonBox) "收起文本框" else "手动粘贴 JSON 文本", fontSize = 13.sp)
                    }
                    TextButton(
                        onClick = { viewModel.resetToDemoData() },
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        Text("恢复示例课表", fontSize = 13.sp)
                    }
                }

                if (showManualJsonBox) {
                    OutlinedTextField(
                        value = manualJsonInput,
                        onValueChange = { manualJsonInput = it },
                        label = { Text("粘贴课表 JSON") },
                        minLines = 4,
                        maxLines = 7,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            viewModel.importJsonText(manualJsonInput) {
                                manualJsonInput = ""
                                showManualJsonBox = false
                            }
                        },
                        enabled = manualJsonInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("验证并应用")
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                TextButton(
                    onClick = { viewModel.clearCredentialsAndCache() },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("清除凭证与本地课表缓存", color = palette.danger, fontSize = 13.sp)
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
                    OutlinedTextField(
                        value = startDateInput,
                        onValueChange = { startDateInput = it },
                        label = { Text("YYYY-MM-DD") },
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
                                "需 Android 13+（API 33+）支持实时背景模糊与边缘折射，当前系统已平滑回退为纯色卡片。"
                            state.liquidGlassEnabled ->
                                "已开启悬浮顶栏/底栏实时无色模糊与边缘微折射，小组件同步使用中性半透明底色。"
                            else ->
                                "已关闭，App 与桌面小组件均切换为纯色圆角卡片。"
                        }
                        Text(text = hint, fontSize = 12.sp, color = palette.textSecondary)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = state.liquidGlassEnabled,
                        onCheckedChange = { viewModel.setLiquidGlassEnabled(it) }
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
                    Text(text = "DriftSchedule", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary)
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        fontSize = 13.sp,
                        color = palette.textSecondary
                    )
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
