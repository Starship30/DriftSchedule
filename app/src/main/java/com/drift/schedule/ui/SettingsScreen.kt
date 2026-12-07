package com.drift.schedule.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drift.schedule.BuildConfig
import com.drift.schedule.automation.ClassAutomationManager
import com.drift.schedule.data.ScheduleRepository
import com.drift.schedule.data.SyncDiagnosticLog
import com.drift.schedule.ui.theme.CourseColorTheme
import com.drift.schedule.ui.theme.IosIcons
import com.drift.schedule.ui.theme.IosPillTextField
import com.drift.schedule.ui.theme.IosSwitch
import com.drift.schedule.ui.theme.LiquidGlassSupport
import com.drift.schedule.ui.theme.LocalGlassPalette
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

const val FEEDBACK_EMAIL = "rex.zhuang401@gmail.com"

private enum class SettingsRoute(val title: String) {
    ROOT("设置"),
    ACCOUNT("校园账号"),
    UTILITY("宿舍水电与网费"),
    SCHEDULE_DATA("课表与数据"),
    PARTNER("双人 / 情侣课表"),
    NOTIFICATIONS("通知与提醒"),
    APPEARANCE("外观与小组件"),
    ABOUT("关于与反馈")
}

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

    var currentRoute by remember { mutableStateOf(SettingsRoute.ROOT) }
    var showImportSheet by remember { mutableStateOf(false) }

    BackHandler(enabled = currentRoute != SettingsRoute.ROOT) {
        currentRoute = SettingsRoute.ROOT
    }

    val jsonFilePicker = rememberLauncherForActivityResult(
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
            viewModel.importPartnerJsonUri(uri)
        }
    }

    var pendingWidgetBgCropUri by remember { mutableStateOf<Uri?>(null) }

    val widgetBgPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingWidgetBgCropUri = uri
        }
    }

    var pendingAvatarCropUri by remember { mutableStateOf<Uri?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingAvatarCropUri = uri
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setOngoingStatusNotificationEnabled(true)
        } else {
            Toast.makeText(context, "未授予通知权限，无法显示课中实况通知。", Toast.LENGTH_SHORT).show()
        }
    }

    AnimatedContent(
        targetState = currentRoute,
        transitionSpec = {
            if (targetState == SettingsRoute.ROOT) {
                (slideInHorizontally(tween(240)) { -it / 3 } + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(240)) { it } + fadeOut(tween(180)))
            } else {
                (slideInHorizontally(tween(240)) { it } + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(240)) { -it / 3 } + fadeOut(tween(180)))
            }
        },
        label = "iosSettingsNav"
    ) { route ->
        when (route) {
            SettingsRoute.ROOT -> SettingsRootPage(
                state = state,
                bottomContentPadding = bottomContentPadding,
                onNavigate = { currentRoute = it }
            )
            SettingsRoute.ACCOUNT -> SettingsSubPageScaffold(
                title = route.title,
                bottomContentPadding = bottomContentPadding,
                onBack = { currentRoute = SettingsRoute.ROOT }
            ) {
                AccountSettingsContent(
                    state = state,
                    viewModel = viewModel,
                    onPickAvatar = {
                        avatarPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )
            }
            SettingsRoute.UTILITY -> SettingsSubPageScaffold(
                title = route.title,
                bottomContentPadding = bottomContentPadding,
                onBack = { currentRoute = SettingsRoute.ROOT }
            ) {
                UtilitySettingsContent(state = state, viewModel = viewModel)
            }
            SettingsRoute.SCHEDULE_DATA -> SettingsSubPageScaffold(
                title = route.title,
                bottomContentPadding = bottomContentPadding,
                onBack = { currentRoute = SettingsRoute.ROOT }
            ) {
                ScheduleDataSettingsContent(
                    state = state,
                    viewModel = viewModel,
                    onOpenImportSheet = { showImportSheet = true }
                )
            }
            SettingsRoute.PARTNER -> SettingsSubPageScaffold(
                title = route.title,
                bottomContentPadding = bottomContentPadding,
                onBack = { currentRoute = SettingsRoute.ROOT }
            ) {
                PartnerSettingsContent(
                    state = state,
                    viewModel = viewModel,
                    onPickPartnerFile = {
                        partnerFilePicker.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                )
            }
            SettingsRoute.NOTIFICATIONS -> SettingsSubPageScaffold(
                title = route.title,
                bottomContentPadding = bottomContentPadding,
                onBack = { currentRoute = SettingsRoute.ROOT }
            ) {
                NotificationsSettingsContent(
                    state = state,
                    viewModel = viewModel,
                    onRequestNotificationPermission = {
                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                )
            }
            SettingsRoute.APPEARANCE -> SettingsSubPageScaffold(
                title = route.title,
                bottomContentPadding = bottomContentPadding,
                onBack = { currentRoute = SettingsRoute.ROOT }
            ) {
                AppearanceSettingsContent(
                    state = state,
                    viewModel = viewModel,
                    onPickWidgetBg = {
                        widgetBgPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )
            }
            SettingsRoute.ABOUT -> SettingsSubPageScaffold(
                title = route.title,
                bottomContentPadding = bottomContentPadding,
                onBack = { currentRoute = SettingsRoute.ROOT }
            ) {
                AboutSettingsContent()
            }
        }
    }

    // Unified Import & Subscription Bottom Sheet (3 clean options)
    if (pendingAvatarCropUri != null) {
        AvatarCropDialog(
            uri = pendingAvatarCropUri!!,
            isCircular = true,
            aspectRatio = 1f,
            outputWidth = 320,
            outputHeight = 320,
            title = "移动和缩放头像",
            onDismiss = { pendingAvatarCropUri = null },
            onConfirm = { croppedBitmap ->
                pendingAvatarCropUri = null
                viewModel.saveAccountAvatarBitmap(croppedBitmap)
            }
        )
    }

    if (pendingWidgetBgCropUri != null) {
        AvatarCropDialog(
            uri = pendingWidgetBgCropUri!!,
            isCircular = false,
            aspectRatio = 1.6f,
            outputWidth = 960,
            outputHeight = 600,
            title = "框选小组件背景区域",
            onDismiss = { pendingWidgetBgCropUri = null },
            onConfirm = { croppedBitmap ->
                pendingWidgetBgCropUri = null
                viewModel.saveWidgetBackgroundBitmap(croppedBitmap)
            }
        )
    }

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

                IosNavigationRow(
                    icon = IosIcons.Clipboard,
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

                IosNavigationRow(
                    icon = IosIcons.Folder,
                    title = "选择本地 .json 文件",
                    subtitle = "从手机文件管理中导入课表文件",
                    onClick = {
                        jsonFilePicker.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                )

                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
                Spacer(modifier = Modifier.height(6.dp))

                IosNavigationRow(
                    icon = IosIcons.Link,
                    title = "远程 JSON 订阅链接",
                    subtitle = if (state.remoteJsonUrl.isNotBlank()) "已配置，点击展开修改或立即拉取" else "输入 https:// 课表链接，外网自动回退",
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
                            onClick = { viewModel.saveRemoteJsonUrl(remoteUrlInput) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("保存链接")
                        }
                        Button(
                            onClick = {
                                viewModel.syncFromRemoteUrl(remoteUrlInput)
                                showImportSheet = false
                            },
                            enabled = !state.isSyncing && remoteUrlInput.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(IosIcons.ArrowDownCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("立即拉取")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun SettingsRootPage(
    state: ScheduleUiState,
    bottomContentPadding: Dp,
    onNavigate: (SettingsRoute) -> Unit
) {
    val palette = LocalGlassPalette.current
    val schedule = state.cached.schedule
    val currentWeek = schedule.weekNumberAt(java.time.LocalDate.now())

    val accountTitle = when {
        state.credentials.username.isNotBlank() -> state.credentials.username
        state.credentials.mobile.isNotBlank() -> state.credentials.mobile.take(3) + "****" + state.credentials.mobile.takeLast(4)
        else -> "登录校园账号"
    }
    val accountSubtitle = if (state.credentials.isConfigured) {
        "校园账号 · 教务课表、水电与校园网"
    } else {
        "登录后自动同步课表、宿舍水电与网费"
    }
    val lowAlertCount = state.utility.lowBalanceCount(state.utilityLowThreshold.toDouble())
    val partnerValue = when {
        state.partnerShareStopped -> "对方已停"
        state.partnerSyncId.isNotBlank() -> "已订阅"
        state.autoShareMyScheduleEnabled -> "共享中"
        state.hasPartnerSchedule -> "已导入"
        else -> "未开启"
    }
    val notifyValue = when {
        state.autoMuteEnabled && state.ongoingStatusNotificationEnabled -> "已全开"
        state.autoMuteEnabled || state.ongoingStatusNotificationEnabled -> "已开启"
        else -> "关闭"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = 22.dp,
                bottom = bottomContentPadding + 20.dp
            ),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Large iOS Settings Title (mirrors native iPhone Settings)
        Text(
            text = "设置",
            color = palette.textPrimary,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.6).sp,
            modifier = Modifier.padding(start = 4.dp)
        )

        // Group 1: Apple Account-style Profile Card
        IosGroupedCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigate(SettingsRoute.ACCOUNT) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AccountAvatar(
                    size = 54.dp,
                    iconSize = 30.dp,
                    isConfigured = state.credentials.isConfigured,
                    avatarVersion = state.accountAvatarVersion
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = accountTitle,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = accountSubtitle,
                        fontSize = 13.sp,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = IosIcons.ChevronRight,
                    contentDescription = null,
                    tint = palette.textTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Group 2: Core Campus Features
        IosGroupedCard {
            IosSettingsBadgeRow(
                icon = IosIcons.Bolt,
                badgeColor = Color(0xFF32ADE6),
                title = "宿舍水电与网费",
                badgeCount = if (state.utilityLowAlertEnabled) lowAlertCount else 0,
                onClick = { onNavigate(SettingsRoute.UTILITY) }
            )
            IosInsetDivider()
            IosSettingsBadgeRow(
                icon = IosIcons.Calendar,
                badgeColor = Color(0xFF34C759),
                title = "课表与数据",
                value = if (currentWeek > 0) "第 $currentWeek 周" else "离线模式",
                onClick = { onNavigate(SettingsRoute.SCHEDULE_DATA) }
            )
            IosInsetDivider()
            IosSettingsBadgeRow(
                icon = IosIcons.People,
                badgeColor = Color(0xFFFF9500),
                title = "双人 / 情侣课表",
                value = partnerValue,
                onClick = { onNavigate(SettingsRoute.PARTNER) }
            )
        }

        // Group 3: Preferences
        IosGroupedCard {
            IosSettingsBadgeRow(
                icon = IosIcons.Bell,
                badgeColor = Color(0xFFFF453A),
                title = "通知与提醒",
                value = notifyValue,
                onClick = { onNavigate(SettingsRoute.NOTIFICATIONS) }
            )
            IosInsetDivider()
            IosSettingsBadgeRow(
                icon = IosIcons.CircleHalfFilled,
                badgeColor = Color(0xFF007AFF),
                title = "外观与小组件",
                value = state.courseColorTheme.label,
                onClick = { onNavigate(SettingsRoute.APPEARANCE) }
            )
        }

        // Group 4: About & Feedback
        IosGroupedCard {
            IosSettingsBadgeRow(
                icon = IosIcons.InfoCircle,
                badgeColor = Color(0xFF8E8E93),
                title = "关于 Drift 与反馈",
                value = "v${BuildConfig.VERSION_NAME}",
                onClick = { onNavigate(SettingsRoute.ABOUT) }
            )
        }
    }
}

@Composable
private fun SettingsSubPageScaffold(
    title: String,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalGlassPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = bottomContentPadding + 20.dp
            ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // iOS Sub-page Navigation Bar: "< 设置" + centered title
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onBack)
                    .padding(end = 10.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = IosIcons.ChevronLeft,
                    contentDescription = "返回设置",
                    tint = palette.accent,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = "设置",
                    color = palette.accent,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        content()
    }
}

@Composable
private fun AccountAvatar(
    size: Dp,
    iconSize: Dp,
    isConfigured: Boolean,
    avatarVersion: Long,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current
    val avatarBitmap = remember(avatarVersion) {
        if (avatarVersion <= 0L) {
            null
        } else {
            val file = File(context.filesDir, ScheduleViewModel.ACCOUNT_AVATAR_FILE)
            if (file.exists()) {
                runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull()
            } else {
                null
            }
        }
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (isConfigured) palette.accent else Color(0xFFAEAEB2)),
        contentAlignment = Alignment.Center
    ) {
        if (avatarBitmap != null) {
            Image(
                bitmap = avatarBitmap,
                contentDescription = "校园账号头像",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = IosIcons.Person,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
private fun AccountSettingsContent(
    state: ScheduleUiState,
    viewModel: ScheduleViewModel,
    onPickAvatar: () -> Unit
) {
    val palette = LocalGlassPalette.current
    var loginTab by remember { mutableStateOf(0) }
    var username by remember(state.credentials) { mutableStateOf(state.credentials.username) }
    var password by remember { mutableStateOf("") }
    var mobile by remember(state.credentials) { mutableStateOf(state.credentials.mobile) }
    var smsCode by remember { mutableStateOf("") }

    // Apple Account-style centered header
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AccountAvatar(
            size = 72.dp,
            iconSize = 36.dp,
            isConfigured = true,
            avatarVersion = state.accountAvatarVersion,
            modifier = Modifier.clickable { onPickAvatar() }
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (state.accountAvatarVersion > 0L) "更换头像" else "设置自定义头像",
                fontSize = 13.sp,
                color = palette.accent,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clickable { onPickAvatar() }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
            if (state.accountAvatarVersion > 0L) {
                Text(
                    text = "恢复默认",
                    fontSize = 13.sp,
                    color = palette.textSecondary,
                    modifier = Modifier
                        .clickable { viewModel.clearAccountAvatar() }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (state.credentials.isConfigured) {
                state.credentials.username.ifBlank { state.credentials.mobile }
            } else {
                "登录校园账号"
            },
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "使用学校统一认证账号，一站式同步课表、宿舍水电与校园网",
            fontSize = 12.sp,
            color = palette.textSecondary
        )
    }

    // iOS Segmented Control
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (palette.isDark) Color(0x1CFFFFFF) else Color(0x0F000000))
            .padding(3.dp)
    ) {
        listOf("账号密码", "手机号验证码").forEachIndexed { idx, label ->
            val selected = loginTab == idx
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) palette.solidCard else Color.Transparent)
                    .clickable { loginTab = idx }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) palette.textPrimary else palette.textSecondary
                )
            }
        }
    }

    if (loginTab == 0) {
        // Pure iPhone Settings inset grouped form
        IosGroupedCard {
            IosFormRow(
                label = "学号",
                value = username,
                onValueChange = { username = it },
                placeholder = "请输入学号"
            )
            HorizontalDivider(
                modifier = Modifier.padding(start = 16.dp),
                thickness = 0.5.dp,
                color = palette.separator
            )
            IosFormRow(
                label = "密码",
                value = password,
                onValueChange = { password = it },
                placeholder = if (state.credentials.hasActiveToken) "已有登录凭证（留空沿用）" else "仅换取凭证，不保存密码",
                visualTransformation = PasswordVisualTransformation()
            )
        }
        Text(
            text = "安全说明：本地仅加密保存登录凭证（Token），绝不存储密码；凭证失效时重新验证即可。",
            fontSize = 11.sp,
            color = palette.textTertiary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        Button(
            onClick = {
                viewModel.saveAccountAndSync(username, password)
                password = ""
            },
            enabled = !state.isSyncing,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            if (state.isSyncing) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
            } else {
                Icon(IosIcons.ArrowClockwise, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text("登录并同步", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    } else {
        IosGroupedCard {
            IosFormRow(
                label = "手机号",
                value = mobile,
                onValueChange = { mobile = it.filter { ch -> ch.isDigit() }.take(11) },
                placeholder = "11 位手机号"
            )
            HorizontalDivider(
                modifier = Modifier.padding(start = 16.dp),
                thickness = 0.5.dp,
                color = palette.separator
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "验证码",
                    fontSize = 15.sp,
                    color = palette.textPrimary,
                    modifier = Modifier.width(64.dp)
                )
                Box(modifier = Modifier.weight(1f)) {
                    BasicTextField(
                        value = smsCode,
                        onValueChange = { smsCode = it.filter { ch -> ch.isDigit() }.take(8) },
                        singleLine = true,
                        textStyle = TextStyle(color = palette.textPrimary, fontSize = 15.sp),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            if (smsCode.isEmpty()) {
                                Text("短信验证码", color = palette.textTertiary, fontSize = 15.sp)
                            }
                            inner()
                        }
                    )
                }
                TextButton(
                    onClick = { viewModel.sendSmsCode(mobile) },
                    enabled = !state.isSendingSms && state.smsCooldownSeconds == 0 && mobile.length == 11,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = when {
                            state.isSendingSms -> "发送中"
                            state.smsCooldownSeconds > 0 -> "${state.smsCooldownSeconds}s"
                            else -> "获取验证码"
                        },
                        fontSize = 13.sp,
                        color = palette.accent
                    )
                }
            }
        }

        Button(
            onClick = {
                viewModel.loginWithSmsAndSync(mobile, smsCode)
                smsCode = ""
            },
            enabled = !state.isSyncing && mobile.length == 11 && smsCode.isNotBlank(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            if (state.isSyncing) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
            } else {
                Icon(IosIcons.ArrowClockwise, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text("验证码登录并同步", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    if (state.isSyncing && state.syncProgress.isNotEmpty()) {
        Text(
            text = state.syncProgress,
            fontSize = 12.sp,
            color = palette.accent,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }

    // Secondary iOS action group
    IosGroupedCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !state.isSyncing) { viewModel.syncNow() }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "立即同步课表与水电",
                fontSize = 15.sp,
                color = palette.accent,
                fontWeight = FontWeight.Medium
            )
        }
        HorizontalDivider(
            modifier = Modifier.padding(start = 16.dp),
            thickness = 0.5.dp,
            color = palette.separator
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { viewModel.clearCredentialsAndCache() }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "退出登录并清除本地缓存",
                fontSize = 15.sp,
                color = palette.danger,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun IosFormRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    visualTransformation: VisualTransformation = VisualTransformation.None
) {
    val palette = LocalGlassPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 15.sp,
            color = palette.textPrimary,
            modifier = Modifier.width(64.dp)
        )
        Box(modifier = Modifier.weight(1f)) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                visualTransformation = visualTransformation,
                textStyle = TextStyle(color = palette.textPrimary, fontSize = 15.sp),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    if (value.isEmpty()) {
                        Text(placeholder, color = palette.textTertiary, fontSize = 15.sp)
                    }
                    inner()
                }
            )
        }
    }
}

@Composable
private fun UtilitySettingsContent(
    state: ScheduleUiState,
    viewModel: ScheduleViewModel
) {
    val palette = LocalGlassPalette.current
    val utility = state.utility

    IosSettingsSection(title = "宿舍实时水电（智慧能源平台）") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = utility.roomLabel.ifBlank { "自动识别绑定宿舍" },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary
                )
                val timeText = if (utility.updatedAtMillis > 0L) {
                    val formatted = Instant.ofEpochMilli(utility.updatedAtMillis)
                        .atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
                    "上次更新：$formatted"
                } else {
                    "复用校园账号免密换票，点击右侧刷新"
                }
                Text(text = timeText, fontSize = 12.sp, color = palette.textSecondary)
            }
            FilledTonalButton(
                onClick = { viewModel.refreshUtilityBalances(silent = false) },
                enabled = !state.isRefreshingUtility
            ) {
                if (state.isRefreshingUtility) {
                    CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                } else {
                    Icon(IosIcons.ArrowClockwise, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text("刷新")
            }
        }

        if (utility.hasData) {
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                utility.meters.forEach { meter ->
                    val valueColor = when {
                        meter.isLowBalance -> palette.danger
                        meter.isWater -> palette.accent
                        else -> palette.textPrimary
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (palette.isDark) Color(0x18FFFFFF) else Color(0x0A000000))
                            .padding(horizontal = 10.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = meter.shortLabel,
                            fontSize = 11.sp,
                            color = palette.textSecondary,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${meter.surplusText} ${meter.unit}",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = valueColor,
                            maxLines = 1
                        )
                        if (meter.isLowBalance) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "余额偏低",
                                fontSize = 10.sp,
                                color = palette.danger,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        utility.netFee?.let { nf ->
            Spacer(modifier = Modifier.height(12.dp))
            val daysLeft = nf.daysUntilExpire()
            val expireBadgeText = when {
                nf.expireDate.isNotBlank() && daysLeft != null -> {
                    if (daysLeft >= 0L) "${nf.expireDate}（剩 ${daysLeft} 天）" else "${nf.expireDate}（已到期）"
                }
                nf.expireDate.isNotBlank() -> nf.expireDate
                else -> "¥${nf.leftMoneyText}"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (palette.isDark) Color(0x18FFFFFF) else Color(0x0A000000))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "校园网 · ${nf.planName}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "到期时间：$expireBadgeText",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (nf.isExpiringSoon) palette.danger else palette.accent
                    )
                    val detail = buildString {
                        if (nf.usedFlowGbText.isNotBlank()) append("本月流量 ${nf.usedFlowGbText}")
                        if (nf.maxOnlineCount > 0) {
                            if (isNotEmpty()) append(" · ")
                            append("在线 ${nf.onlineCount}/${nf.maxOnlineCount} 台")
                        }
                    }
                    if (detail.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(text = detail, fontSize = 11.sp, color = palette.textSecondary)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "提示：可在桌面添加「Drift 宿舍水电」小组件（支持 4×1 / 2×2 自由缩放与自动刷新）。",
            fontSize = 12.sp,
            color = palette.textSecondary
        )
    }

    IosSettingsSection(title = "宿舍余额低价预警") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "低余额自动预警通知",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "水电余量低于设定阈值或校园网剩 ≤ 2 天到期时推送通知并在设置页标红提醒。",
                    fontSize = 12.sp,
                    color = palette.textSecondary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            IosSwitch(
                checked = state.utilityLowAlertEnabled,
                onCheckedChange = { viewModel.setUtilityLowAlertEnabled(it) }
            )
        }

        if (state.utilityLowAlertEnabled) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "预警阈值（电费度 / 水费吨）",
                fontSize = 13.sp,
                color = palette.textSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (palette.isDark) Color(0x1CFFFFFF) else Color(0x0F000000))
                    .padding(3.dp)
            ) {
                listOf(5f to "5 度/吨", 10f to "10 度/吨", 20f to "20 度/吨").forEach { (th, label) ->
                    val active = state.utilityLowThreshold.toInt() == th.toInt()
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) palette.solidCard else Color.Transparent)
                            .clickable { viewModel.setUtilityLowThreshold(th) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) palette.textPrimary else palette.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleDataSettingsContent(
    state: ScheduleUiState,
    viewModel: ScheduleViewModel,
    onOpenImportSheet: () -> Unit
) {
    val palette = LocalGlassPalette.current
    val schedule = state.cached.schedule
    var manualStartInput by remember(schedule.semesterStart) {
        mutableStateOf(schedule.semesterStart.toString())
    }

    IosSettingsSection(title = "导入与订阅") {
        IosNavigationRow(
            icon = IosIcons.ArrowDownCircle,
            title = "导入与订阅课表",
            subtitle = if (state.remoteJsonUrl.isNotBlank()) "已配置远程订阅 · 支持剪贴板与本地文件" else "剪贴板导入 / 选择 .json 文件 / 远程订阅链接",
            onClick = onOpenImportSheet
        )
    }

    IosSettingsSection(title = "学期校准与缓存状态") {
        val syncLabel = if (schedule.lastSyncTimeMillis > 0L) {
            Instant.ofEpochMilli(schedule.lastSyncTimeMillis)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
        } else {
            "暂无云端同步记录"
        }
        Text(
            text = "当前数据：${if (state.cached.isDemo) "示例课表" else "本地离线课表"} · 共 ${schedule.courses.size} 组课程\n" +
                "第 1 周周一：${schedule.semesterStart}（${if (state.hasManualSemesterStartOverride) "已手动校准" else "自动识别"}）\n" +
                "上次同步：$syncLabel",
            fontSize = 12.sp,
            color = palette.textSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))
        IosPillTextField(
            value = manualStartInput,
            onValueChange = { manualStartInput = it },
            placeholder = "YYYY-MM-DD（自动对齐周一）",
            singleLine = true
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = { viewModel.setManualSemesterStartOverride(manualStartInput) },
                modifier = Modifier.weight(1f)
            ) {
                Text("校准首周日期")
            }
            if (state.hasManualSemesterStartOverride) {
                OutlinedButton(onClick = { viewModel.clearManualSemesterStartOverride() }) {
                    Text("恢复自动")
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        TextButton(
            onClick = { viewModel.resetToDemoData() },
            contentPadding = PaddingValues(0.dp)
        ) {
            Text("恢复示例课表", color = palette.textSecondary, fontSize = 13.sp)
        }
    }
}

@Composable
private fun PartnerSettingsContent(
    state: ScheduleUiState,
    viewModel: ScheduleViewModel,
    onPickPartnerFile: () -> Unit
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var smartInput by remember { mutableStateOf("") }
    var serverUrlInput by remember(state.shareApiBaseUrl) { mutableStateOf(state.shareApiBaseUrl) }
    var showAdvancedServer by remember { mutableStateOf(false) }

    IosSettingsSection(title = "共享我的课表（长期同步 & 一次性短码）") {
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
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "生成 8 位专属同步码，课表更新时自动推送给 TA（绝不上传个人备注）。",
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
                    .background(if (palette.isDark) Color(0x18FFFFFF) else Color(0x0A000000))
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
                        text = "8 位长期同步码 · 课表变动自动同步",
                        fontSize = 11.sp,
                        color = palette.textSecondary
                    )
                }
                FilledTonalButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(state.myShareSyncId))
                        Toast.makeText(context, "已复制 8 位同步码：${state.myShareSyncId}", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("复制", fontSize = 13.sp)
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(
                    onClick = { viewModel.resetMyShareSyncCode() },
                    enabled = !state.isSharingBusy,
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("重置同步码", fontSize = 13.sp)
                }
                TextButton(
                    onClick = { viewModel.stopAutoShareMySchedule() },
                    enabled = !state.isSharingBusy,
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("停止共享", color = palette.danger, fontSize = 13.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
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
                    .background(if (palette.isDark) Color(0x18FFFFFF) else Color(0x0A000000))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.generatedShareIsShortCode) state.generatedShareValue else state.generatedShareValue.take(26) + "…",
                        fontSize = if (state.generatedShareIsShortCode) 20.sp else 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.accent,
                        maxLines = 1
                    )
                    Text(
                        text = if (state.generatedShareIsShortCode) "24 小时内有效" else "纯本地离线压缩口令",
                        fontSize = 11.sp,
                        color = palette.textSecondary
                    )
                }
                FilledTonalButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(state.generatedShareValue))
                        Toast.makeText(context, "已复制到剪贴板", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("复制", fontSize = 13.sp)
                }
            }
        }
    }

    IosSettingsSection(title = "订阅 / 导入 TA 的课表") {
        if (state.partnerSyncId.isNotBlank()) {
            Text(
                text = if (state.partnerShareStopped) "对方已停止共享（已保留本地最后缓存）" else "当前已订阅同步码：${state.partnerSyncId}",
                fontSize = 12.sp,
                color = if (state.partnerShareStopped) palette.danger else palette.accent
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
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
                        viewModel.importPartnerSmartInput(clip)
                    }
                },
                enabled = !state.isSharingBusy,
                modifier = Modifier.weight(1f)
            ) {
                Text("粘贴并导入")
            }
            Button(
                onClick = { viewModel.importPartnerSmartInput(smartInput) },
                enabled = smartInput.isNotBlank() && !state.isSharingBusy,
                modifier = Modifier.weight(1f)
            ) {
                Text("立即导入")
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(onClick = onPickPartnerFile, contentPadding = PaddingValues(0.dp)) {
                Text("选择本地 .json 文件", fontSize = 13.sp)
            }
            TextButton(
                onClick = { showAdvancedServer = !showAdvancedServer },
                contentPadding = PaddingValues(0.dp)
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
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
            Spacer(modifier = Modifier.height(10.dp))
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
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(
                onClick = { viewModel.clearPartnerSchedule() },
                contentPadding = PaddingValues(0.dp)
            ) {
                Text("清除 TA 的课表与订阅", color = palette.danger, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun NotificationsSettingsContent(
    state: ScheduleUiState,
    viewModel: ScheduleViewModel,
    onRequestNotificationPermission: () -> Unit
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current

    IosSettingsSection(title = "课程提醒与自动化") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "上课提醒",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "上课前 ${state.classReminderLeadMinutes} 分钟弹出横幅/悬浮窗提醒教室与开课时间。",
                    fontSize = 12.sp,
                    color = palette.textSecondary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            IosSwitch(
                checked = state.classReminderEnabled,
                onCheckedChange = { wantEnable ->
                    if (wantEnable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !ClassAutomationManager.hasNotificationPermission(context)
                    ) {
                        onRequestNotificationPermission()
                    }
                    viewModel.setClassReminderEnabled(wantEnable)
                }
            )
        }

        if (state.classReminderEnabled) {
            Spacer(modifier = Modifier.height(10.dp))
            val leadOptions = listOf(10, 15, 20, 30)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (palette.isDark) Color(0x1EFFFFFF) else Color(0x0F000000))
                    .padding(3.dp)
            ) {
                leadOptions.forEach { mins ->
                    val selected = state.classReminderLeadMinutes == mins
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) palette.solidCard else Color.Transparent)
                            .clickable { viewModel.setClassReminderLeadMinutes(mins) }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "提前 ${mins} 分",
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) palette.textPrimary else palette.textSecondary
                        )
                    }
                }
            }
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
                    text = "上课自动静音",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "上课时自动切为震动静音（不触发勿扰，消息正常接收），下课自动恢复原音量。",
                    fontSize = 12.sp,
                    color = palette.textSecondary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            IosSwitch(
                checked = state.autoMuteEnabled,
                onCheckedChange = { viewModel.setAutoMuteEnabled(it) }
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
                    text = "课中实时进度通知",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "在锁屏与通知栏实时显示当前课程进度与下课倒计时（支持标准实况窗的系统将自动折叠展示）。",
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
                        onRequestNotificationPermission()
                    } else {
                        viewModel.setOngoingStatusNotificationEnabled(wantEnable)
                    }
                }
            )
        }
    }

    IosSettingsSection(title = "通知悬浮窗") {
        var hasOverlayPerm by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            hasOverlayPerm = Settings.canDrawOverlays(context)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "顶部悬浮窗提醒",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (hasOverlayPerm) {
                        "上课、考前、水电预警与出分时在屏幕顶部弹出轻量卡片（6 秒自动收起，零后台常驻）。"
                    } else {
                        "需授予「显示在其他应用上层」权限，开启后提醒将在顶部弹出悬浮卡片，点击直达对应页面。"
                    },
                    fontSize = 12.sp,
                    color = palette.textSecondary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            IosSwitch(
                checked = state.floatingNotificationEnabled && hasOverlayPerm,
                onCheckedChange = { wantEnable ->
                    if (wantEnable && !Settings.canDrawOverlays(context)) {
                        viewModel.setFloatingNotificationEnabled(true)
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                        runCatching { context.startActivity(intent) }
                            .onFailure {
                                Toast.makeText(context, "请到系统设置中授予悬浮窗权限", Toast.LENGTH_LONG).show()
                            }
                    } else {
                        viewModel.setFloatingNotificationEnabled(wantEnable)
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = {
                    if (!Settings.canDrawOverlays(context)) {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                        runCatching { context.startActivity(intent) }
                        Toast.makeText(context, "请先授予「悬浮窗」权限后再预览", Toast.LENGTH_SHORT).show()
                    } else {
                        viewModel.previewFloatingNotification()
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("预览悬浮窗", fontSize = 13.sp)
            }
            OutlinedButton(
                onClick = {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(intent) }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("系统横幅设置", fontSize = 13.sp)
            }
        }
    }

    IosSettingsSection(title = "学业与成绩提醒") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("考前提醒", fontSize = 15.sp, color = palette.textPrimary)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "考前 1 天 20:00 与考前 45 分钟推送考场与座位提醒",
                    fontSize = 12.sp,
                    color = palette.textSecondary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            IosSwitch(
                checked = state.examReminderEnabled,
                onCheckedChange = { wantEnable ->
                    if (wantEnable && !ClassAutomationManager.hasNotificationPermission(context) &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ) {
                        onRequestNotificationPermission()
                    }
                    viewModel.setExamReminderEnabled(wantEnable)
                }
            )
        }

        HorizontalDivider(
            thickness = 0.5.dp,
            color = palette.separator,
            modifier = Modifier.padding(vertical = 12.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("新出成绩提醒", fontSize = 15.sp, color = palette.textPrimary)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "后台自动同步检测到新发布科目成绩时立即通知（首次同步不刷屏）",
                    fontSize = 12.sp,
                    color = palette.textSecondary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            IosSwitch(
                checked = state.gradeAlertEnabled,
                onCheckedChange = { wantEnable ->
                    if (wantEnable && !ClassAutomationManager.hasNotificationPermission(context) &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ) {
                        onRequestNotificationPermission()
                    }
                    viewModel.setGradeAlertEnabled(wantEnable)
                }
            )
        }
    }
}

@Composable
private fun AppearanceSettingsContent(
    state: ScheduleUiState,
    viewModel: ScheduleViewModel,
    onPickWidgetBg: () -> Unit
) {
    val palette = LocalGlassPalette.current

    IosSettingsSection(title = "深色模式（外观主题）") {
        val modes = listOf("system" to "跟随系统", "light" to "浅色", "dark" to "纯黑夜间")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (palette.isDark) Color(0x1EFFFFFF) else Color(0x0F000000))
                .padding(3.dp)
        ) {
            modes.forEach { (key, label) ->
                val selected = state.themeMode == key
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) palette.solidCard else Color.Transparent)
                        .clickable { viewModel.setThemeMode(key) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) palette.textPrimary else palette.textSecondary
                    )
                }
            }
        }
    }

    IosSettingsSection(title = "界面材质与配色") {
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
                    !LiquidGlassSupport.isAgslSupported -> "需 Android 13+ 支持实时透镜折射，当前已平滑降级为纯色卡片。"
                    state.liquidGlassEnabled -> "已开启顶栏、底栏与全部桌面小组件的通透液态玻璃材质。"
                    else -> "已关闭，切换为原生纯色圆角卡片。"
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
    }

    IosSettingsSection(title = "桌面小组件") {
        IosNavigationRow(
            icon = IosIcons.Photo,
            title = "小组件自定义背景图",
            subtitle = if (state.hasCustomWidgetBg) "已启用离屏模糊玻璃背景（点击更换）" else "从相册选图并自动叠加顶栏同款液态玻璃材质",
            onClick = onPickWidgetBg
        )

        if (state.hasCustomWidgetBg) {
            Spacer(modifier = Modifier.height(8.dp))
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
                Text(text = "刷新全部桌面小组件", fontSize = 15.sp, color = palette.textPrimary)
                Text(text = "立即重绘 2×2、4×2、4×4 与宿舍水电卡片", fontSize = 12.sp, color = palette.textSecondary)
            }
            FilledTonalButton(onClick = { viewModel.refreshWidgetManually() }) {
                Icon(IosIcons.ArrowClockwise, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("刷新")
            }
        }
    }
}

@Composable
private fun AboutSettingsContent() {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val diagSummary = remember { buildDeviceDiagnostics() }
    var feedbackDesc by remember { mutableStateOf("") }

    IosSettingsSection(title = "应用信息") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "Drift", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
            Text(text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", fontSize = 13.sp, color = palette.textSecondary)
        }
    }

    IosSettingsSection(title = "免责声明与隐私说明") {
        Text(
            text = "1. 非官方第三方工具\n" +
                "Drift 为在校学生独立开发的非盈利个人辅助工具，与韩山师范学院官方及教务处、后勤集团、现代教育技术中心无任何隶属、授权或合作关系。\n\n" +
                "2. 数据准确性与提醒免责\n" +
                "课表、考试安排、成绩、宿舍水电余额及校园网状态均实时拉取自学校公开服务接口，受校园网/WebVPN 波动、系统维护、临时调课或接口变更影响，数据及提醒可能存在延迟或偏差。所有信息仅供参考，请务必以学校官方教务系统、学院通知及现场公告为准；开发者不对因数据误差、提醒未送达或延迟导致的迟到、漏课、漏考、断水断电等任何直接或间接后果承担责任。\n\n" +
                "3. 隐私与本地安全\n" +
                "本应用不设第三方账号数据库，不上传、不收集、不共享任何个人身份、课表、成绩或消费信息。登录凭证（Token）仅使用 Android Keystore 本地加密存储，绝不保存明文密码；除主动使用双人课表共享功能外，所有网络请求仅直接与学校官方服务器通信。\n\n" +
                "4. 合理使用与合规配合\n" +
                "本工具仅供个人日常学习与生活查询使用，请勿高频恶意请求或进行任何影响学校服务器正常运行的违规操作。如学校官方或相关管理部门提出异议，开发者将第一时间配合整改或停止维护。",
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = palette.textSecondary
        )
    }

    IosSettingsSection(title = "网络同步诊断日志（已自动脱敏）") {
        Text(
            text = "仅记录请求路径、HTTP 状态码、302 跳转与 Cookie 名称，绝不包含密码、手机号或凭证值，可用于排查外网 WebVPN 或短信登录问题。",
            fontSize = 12.sp,
            color = palette.textSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = {
                    val report = "$diagSummary\n\n--- 同步诊断日志 ---\n${SyncDiagnosticLog.exportText()}"
                    clipboard.setText(AnnotatedString(report))
                    Toast.makeText(context, "已复制脱敏诊断日志到剪贴板", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(IosIcons.DocOnDoc, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("复制诊断日志")
            }
            OutlinedButton(
                onClick = {
                    SyncDiagnosticLog.clear()
                    Toast.makeText(context, "已清空诊断日志", Toast.LENGTH_SHORT).show()
                }
            ) {
                Text("清空")
            }
        }
    }

    IosSettingsSection(title = "邮件问题反馈") {
        Text(
            text = "收件箱：$FEEDBACK_EMAIL\n发送时自动附带设备与版本信息（不含账号与私人课表）。",
            fontSize = 12.sp,
            color = palette.textSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))
        IosPillTextField(
            value = feedbackDesc,
            onValueChange = { feedbackDesc = it },
            placeholder = "请简述你遇到的问题或改进建议…",
            singleLine = false,
            minLines = 3
        )
        Spacer(modifier = Modifier.height(12.dp))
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
                    if (!sent) {
                        Toast.makeText(context, "未检测到邮件应用，可复制邮箱手动发送", Toast.LENGTH_LONG).show()
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(IosIcons.Paperplane, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("发送邮件反馈")
            }
        }
    }
}

private fun buildDeviceDiagnostics(): String {
    val device = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
    return "App 版本：Drift v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
        "Android 版本：Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
        "设备型号：$device"
}

private fun openEmailFeedback(context: Context, description: String, diagnostics: String): Boolean {
    val subject = "Drift v${BuildConfig.VERSION_NAME} 问题反馈"
    val recentLogs = SyncDiagnosticLog.exportText()
        .lineSequence()
        .toList()
        .takeLast(25)
        .joinToString("\n")
    val bodyText = buildString {
        appendLine("【问题描述】")
        appendLine(description.ifBlank { "（请在此补充问题描述）" })
        appendLine()
        appendLine("【设备与版本信息】")
        appendLine(diagnostics)
        appendLine()
        appendLine("【最近同步诊断日志】")
        append(recentLogs)
    }
    val mailtoUri = Uri.parse(
        "mailto:$FEEDBACK_EMAIL?subject=${Uri.encode(subject)}&body=${Uri.encode(bodyText)}"
    )
    val intent = Intent(Intent.ACTION_SENDTO, mailtoUri).apply {
        putExtra(Intent.EXTRA_EMAIL, arrayOf(FEEDBACK_EMAIL))
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, bodyText)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}

@Composable
private fun IosGroupedCard(content: @Composable ColumnScope.() -> Unit) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.solidCard)
            .border(BorderStroke(0.5.dp, palette.solidCardBorder), shape),
        content = content
    )
}

@Composable
private fun IosSettingsBadgeRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    value: String = "",
    valueColor: Color = LocalGlassPalette.current.textSecondary,
    badgeCount: Int = 0,
    onClick: () -> Unit
) {
    val palette = LocalGlassPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(29.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(badgeColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(17.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (badgeCount > 0) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(palette.danger),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeCount.coerceAtMost(9).toString(),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        } else if (value.isNotBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = value,
                fontSize = 14.sp,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = IosIcons.ChevronRight,
            contentDescription = null,
            tint = palette.textTertiary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun IosInsetDivider() {
    val palette = LocalGlassPalette.current
    HorizontalDivider(
        modifier = Modifier.padding(start = 59.dp),
        thickness = 0.5.dp,
        color = palette.separator
    )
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
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(palette.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(18.dp)
            )
        }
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
                color = palette.textSecondary
            )
        }
        Icon(
            imageVector = IosIcons.ChevronRight,
            contentDescription = null,
            tint = palette.textTertiary,
            modifier = Modifier.size(20.dp)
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
            ).forEach { (sourceKey, title) ->
                val active = currentSource == sourceKey
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) palette.solidCard else Color.Transparent)
                        .clickable { onSelect(sourceKey) }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = title,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) palette.textPrimary else palette.textSecondary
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
    val shape = RoundedCornerShape(20.dp)
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = palette.textSecondary,
            modifier = Modifier.padding(start = 14.dp, bottom = 6.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(palette.solidCard)
                .border(BorderStroke(0.5.dp, palette.solidCardBorder), shape)
                .padding(16.dp),
            content = content
        )
    }
}
