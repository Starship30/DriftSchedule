package com.drift.schedule.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drift.schedule.data.UtilityMeter
import com.drift.schedule.data.UtilityUsageStats
import com.drift.schedule.ui.theme.IosCircleIconButton
import com.drift.schedule.ui.theme.IosIcons
import com.drift.schedule.ui.theme.LocalGlassPalette
import com.drift.schedule.ui.theme.iosCardSurface
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LifeScreen(
    state: ScheduleUiState,
    viewModel: ScheduleViewModel,
    bottomContentPadding: Dp
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current
    val utility = state.utility
    var showRealDormDialog by remember { mutableStateOf(false) }

    val lightMeter = utility.meters.firstOrNull { !it.isWater && !it.shortLabel.contains("空调") }
    val acMeter = utility.meters.firstOrNull { !it.isWater && it.shortLabel.contains("空调") }
    val waterMeter = utility.meters.firstOrNull { it.isWater }
    val netFee = utility.netFee

    val orangeWarn = if (palette.isDark) Color(0xFFFF9F0A) else Color(0xFFFF9500)
    val redWarn = palette.danger

    fun meterWarningColor(meter: UtilityMeter?): Color? {
        if (meter == null) return null
        return when {
            meter.isCriticalBalance -> redWarn
            meter.isLowBalance -> orangeWarn
            else -> null
        }
    }

    fun formatUsageSubtitle(meter: UtilityMeter?, stats: UtilityUsageStats?): String {
        if (meter == null) return "未绑定表具"
        val baseName = meter.eqptName.ifBlank { meter.shortLabel }
        if (stats == null) return baseName
        return "$baseName · 日均 ${String.format("%.1f", stats.dailyAvg)}${meter.unit}（约${stats.estimatedDays}天）"
    }

    val updatedLabel = if (utility.updatedAtMillis > 0L) {
        Instant.ofEpochMilli(utility.updatedAtMillis)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
    } else {
        "未同步"
    }

    PullToRefreshBox(
        isRefreshing = state.isRefreshingUtility,
        onRefresh = { viewModel.refreshUtilityBalances(silent = false) },
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(bottom = bottomContentPadding + 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Unified iOS Centered Top Bar: Left Building (Dorm) | Center 校园生活 | Right Refresh
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                IosCircleIconButton(
                    icon = IosIcons.Building,
                    contentDescription = "绑定宿舍",
                    onClick = { showRealDormDialog = true },
                    modifier = Modifier.align(Alignment.CenterStart)
                )
                Text(
                    text = "校园生活",
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (state.isRefreshingUtility) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = palette.accent
                        )
                    }
                } else {
                    IosCircleIconButton(
                        icon = IosIcons.ArrowClockwise,
                        contentDescription = "刷新水电网费",
                        onClick = { viewModel.refreshUtilityBalances(silent = false) },
                        modifier = Modifier.align(Alignment.CenterEnd)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Dorm section header: Left blue bolt + dorm name | Right 更新于 MM-dd HH:mm
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = IosIcons.Bolt,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = state.customDormLabel.ifBlank { utility.roomLabel }.ifBlank { "未绑定宿舍" },
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "更新于 $updatedLabel",
                        color = palette.textTertiary,
                        fontSize = 12.sp
                    )
                }

                if (!utility.hasData) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .iosCardSurface(liquidGlassEnabled = false, cornerRadius = 16.dp)
                            .padding(vertical = 32.dp, horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = IosIcons.Bolt,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (state.credentials.isConfigured) "下拉刷新或点左上角绑定宿舍" else "请先在「设置 → 校园账号」登录",
                                color = palette.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "自动复用校园统一认证，无需额外输入密码",
                                color = palette.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                } else {
                    // 3 Uniform Pure-White Zero-Shadow Horizontal Utility Cards
                    val lightStats = lightMeter?.let { utility.usageStats[it.historyKey] }
                    LifeHorizontalMeterCard(
                        icon = IosIcons.Bolt,
                        iconTint = Color(0xFFFF9500),
                        iconBg = Color(0x1FFF9500),
                        title = "照明插座",
                        subtitle = formatUsageSubtitle(lightMeter, lightStats),
                        value = lightMeter?.surplusText ?: "--",
                        unit = lightMeter?.unit ?: "度",
                        warningColor = meterWarningColor(lightMeter)
                    )

                    val acStats = acMeter?.let { utility.usageStats[it.historyKey] }
                    LifeHorizontalMeterCard(
                        icon = IosIcons.Snowflake,
                        iconTint = Color(0xFF34C759),
                        iconBg = Color(0x1F34C759),
                        title = "空调电费",
                        subtitle = formatUsageSubtitle(acMeter, acStats),
                        value = acMeter?.surplusText ?: "--",
                        unit = acMeter?.unit ?: "度",
                        warningColor = meterWarningColor(acMeter)
                    )

                    val waterStats = waterMeter?.let { utility.usageStats[it.historyKey] }
                    LifeHorizontalMeterCard(
                        icon = IosIcons.WaterDrop,
                        iconTint = Color(0xFF007AFF),
                        iconBg = Color(0x1F007AFF),
                        title = "生活用水",
                        subtitle = formatUsageSubtitle(waterMeter, waterStats),
                        value = waterMeter?.surplusText ?: "--",
                        unit = waterMeter?.unit ?: "吨",
                        warningColor = meterWarningColor(waterMeter)
                    )

                    // Campus Network Self-Service Panel (Single Merged White Card)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = IosIcons.Wifi,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "校园网自助面板",
                            color = palette.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    val isUnpaidNet = netFee != null && netFee.expireDate.isBlank() && netFee.planName == "未开通套餐"
                    val balanceDouble = netFee?.leftMoney ?: 0.0
                    val isLowBalance = netFee == null || balanceDouble <= 5.0

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.solidCard)
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        netFee == null -> "暂未获取校园网"
                                        isUnpaidNet -> "未开通校园网套餐"
                                        else -> netFee.planName.ifBlank { "校园宽带" }
                                    },
                                    color = palette.textPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (!isUnpaidNet && !netFee?.expireDate.isNullOrBlank()) {
                                        "到期日：${netFee!!.expireDate}"
                                    } else {
                                        "暂未购买校园网套餐"
                                    },
                                    color = palette.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "账户余额",
                                    color = palette.textSecondary,
                                    fontSize = 11.sp
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (netFee != null) "¥${netFee.leftMoneyText}" else "¥--",
                                    color = if (isLowBalance) orangeWarn else palette.textPrimary,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(text = "已用流量", color = palette.textSecondary, fontSize = 11.sp)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = netFee?.usedFlowGbText?.ifBlank { "--" } ?: "--",
                                    color = palette.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(text = "在线终端", color = palette.textSecondary, fontSize = 11.sp)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (netFee != null && netFee.maxOnlineCount > 0) {
                                        "${netFee.onlineCount} / ${netFee.maxOnlineCount}"
                                    } else "--",
                                    color = palette.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                    }

                    // Quick Action: Launch WeChat (校园e码通)
                    if (utility.meters.isEmpty() && state.credentials.isConfigured) {
                        OutlinedButton(
                            onClick = { showRealDormDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                        Text(
                            text = "账号未自动绑定？点击选择真实宿舍",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.accent
                        )
                    }
                }

                Button(
                    onClick = {
                        val launchIntent = context.packageManager.getLaunchIntentForPackage("com.tencent.mm")
                        if (launchIntent != null) {
                            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(launchIntent) }
                        } else {
                            viewModel.postToast("未检测到微信客户端")
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = IosIcons.Paperplane,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "前往微信充值（校园e码通）",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                }
            }
        }
    }

    if (showRealDormDialog) {
        RealDormTreePickerDialog(
            viewModel = viewModel,
            onDismiss = { showRealDormDialog = false },
            onSelected = { label, roomIdsCsv ->
                viewModel.saveDormSelection(label, roomIdsCsv)
                showRealDormDialog = false
            }
        )
    }
}

@Composable
private fun RealDormTreePickerDialog(
    viewModel: ScheduleViewModel,
    onDismiss: () -> Unit,
    onSelected: (label: String, roomIdsCsv: String) -> Unit
) {
    val palette = LocalGlassPalette.current
    var step by remember { mutableIntStateOf(0) } // 0=区域, 1=楼栋, 2=楼层, 3=宿舍
    var loading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var areas by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var buildings by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var floors by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var rooms by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    var chosenArea by remember { mutableStateOf<Pair<String, String>?>(null) }
    var chosenBldg by remember { mutableStateOf<Pair<String, String>?>(null) }
    var chosenFloor by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(Unit) {
        loading = true
        errorMsg = null
        viewModel.fetchDormAreas()
            .onSuccess { areas = it }
            .onFailure { errorMsg = it.message ?: "读取学校区域列表失败" }
        loading = false
    }

    LaunchedEffect(chosenArea) {
        val area = chosenArea ?: return@LaunchedEffect
        loading = true
        errorMsg = null
        viewModel.fetchDormBuildings(area.first)
            .onSuccess { buildings = it }
            .onFailure { errorMsg = it.message ?: "读取楼栋列表失败" }
        loading = false
    }

    LaunchedEffect(chosenBldg) {
        val bldg = chosenBldg ?: return@LaunchedEffect
        loading = true
        errorMsg = null
        viewModel.fetchDormFloors(bldg.first)
            .onSuccess { floors = it }
            .onFailure { errorMsg = it.message ?: "读取楼层列表失败" }
        loading = false
    }

    LaunchedEffect(chosenFloor) {
        val bldg = chosenBldg ?: return@LaunchedEffect
        val floor = chosenFloor ?: return@LaunchedEffect
        loading = true
        errorMsg = null
        viewModel.fetchDormRooms(bldg.first, floor.first)
            .onSuccess { rooms = it }
            .onFailure { errorMsg = it.message ?: "读取宿舍列表失败" }
        loading = false
    }

    val stepTitle = when (step) {
        0 -> "选择区域（1/4）"
        1 -> "选择楼栋（2/4）"
        2 -> "选择楼层（3/4）"
        else -> "选择宿舍（4/4）"
    }
    val breadcrumb = listOfNotNull(chosenArea?.second, chosenBldg?.second, chosenFloor?.second)
        .joinToString(" · ")

    val currentList: List<Pair<String, String>> = when (step) {
        0 -> areas
        1 -> buildings
        2 -> floors
        else -> rooms.filterNot { it.second.endsWith("空调") }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.solidCard,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        title = {
            Column {
                Text(text = stepTitle, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                if (breadcrumb.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(text = breadcrumb, fontSize = 12.sp, color = palette.accent)
                }
            }
        },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
            ) {
                when {
                    loading -> {
                        CircularProgressIndicator(
                            color = palette.accent,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                    errorMsg != null -> {
                        Text(
                            text = errorMsg!!,
                            color = palette.danger,
                            fontSize = 13.sp,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                    currentList.isEmpty() -> {
                        Text(
                            text = "暂无可选数据",
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                        ) {
                            currentList.forEachIndexed { idx, item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            when (step) {
                                                0 -> {
                                                    chosenArea = item
                                                    chosenBldg = null
                                                    chosenFloor = null
                                                    step = 1
                                                }
                                                1 -> {
                                                    chosenBldg = item
                                                    chosenFloor = null
                                                    step = 2
                                                }
                                                2 -> {
                                                    chosenFloor = item
                                                    step = 3
                                                }
                                                else -> {
                                                    val baseName = item.second.removeSuffix("空调").trim()
                                                    val acPartner = rooms.firstOrNull {
                                                        it.first != item.first &&
                                                            (it.second == "${baseName}空调" || it.second == baseName)
                                                    }
                                                    val combinedIds = listOfNotNull(item.first, acPartner?.first)
                                                        .distinct()
                                                        .joinToString(",")
                                                    val fullLabel = listOfNotNull(
                                                        chosenArea?.second,
                                                        chosenBldg?.second,
                                                        baseName
                                                    ).joinToString(" · ")
                                                    onSelected(fullLabel, combinedIds)
                                                }
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.second,
                                        color = palette.textPrimary,
                                        fontSize = 15.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = IosIcons.ChevronRight,
                                        contentDescription = null,
                                        tint = palette.textTertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (idx < currentList.lastIndex) {
                                    HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (step > 0) {
                TextButton(onClick = { step -= 1 }) {
                    Text("上一步", color = palette.accent)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = palette.textSecondary)
            }
        }
    )
}

@Composable
private fun LifeHorizontalMeterCard(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    value: String,
    unit: String,
    warningColor: Color?
) {
    val palette = LocalGlassPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.solidCard)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = palette.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                color = warningColor ?: palette.textPrimary,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            if (unit.isNotBlank()) {
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = unit,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun LifeMetricCard(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    value: String,
    unit: String,
    subtitle: String,
    warningColor: Color?,
    liquidGlassEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    Column(
        modifier = modifier
            .iosCardSurface(liquidGlassEnabled = liquidGlassEnabled, cornerRadius = 20.dp)
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(warningColor ?: iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                color = palette.textSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                color = warningColor ?: palette.textPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                maxLines = 1
            )
            if (unit.isNotBlank()) {
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = unit,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = subtitle,
            color = warningColor ?: palette.textTertiary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LifeDetailRow(label: String, value: String) {
    val palette = LocalGlassPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = palette.textSecondary, fontSize = 14.sp)
        Text(
            text = value,
            color = palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
