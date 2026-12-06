package com.drift.schedule.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    val utility = state.utility
    val threshold = state.utilityLowThreshold.toDouble()

    val lightMeter = utility.meters.firstOrNull { !it.isWater && !it.shortLabel.contains("空调") }
    val acMeter = utility.meters.firstOrNull { !it.isWater && it.shortLabel.contains("空调") }
    val waterMeter = utility.meters.firstOrNull { it.isWater }
    val netFee = utility.netFee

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
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = bottomContentPadding + 24.dp
                ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Large iOS Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "生活",
                        color = palette.textPrimary,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp
                    )
                    Text(
                        text = utility.roomLabel.ifBlank { "宿舍水电与校园网" },
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { viewModel.refreshUtilityBalances(silent = false) },
                    enabled = !state.isRefreshingUtility
                ) {
                    if (state.isRefreshingUtility) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = palette.accent
                        )
                    } else {
                        Icon(
                            imageVector = IosIcons.ArrowClockwise,
                            contentDescription = "刷新水电网费",
                            tint = palette.accent,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }

            if (!utility.hasData) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .iosCardSurface(liquidGlassEnabled = state.liquidGlassEnabled, cornerRadius = 20.dp)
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
                            text = if (state.credentials.isConfigured) "下拉刷新获取实时水电与网费" else "请先在「设置 → 校园账号」登录",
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
                // 2x2 iOS Utility Grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LifeMetricCard(
                        icon = IosIcons.Bolt,
                        iconBg = Color(0xFFFF9500),
                        title = lightMeter?.shortLabel ?: "照明插座",
                        value = lightMeter?.surplusText ?: "--",
                        unit = lightMeter?.unit ?: "度",
                        subtitle = if (lightMeter != null && lightMeter.surplus < threshold) "余额偏低，建议充值" else "宿舍照明与插座",
                        isWarning = lightMeter != null && lightMeter.surplus < threshold,
                        liquidGlassEnabled = state.liquidGlassEnabled,
                        modifier = Modifier.weight(1f)
                    )
                    LifeMetricCard(
                        icon = IosIcons.Bolt,
                        iconBg = Color(0xFF34C759),
                        title = acMeter?.shortLabel ?: "空调电费",
                        value = acMeter?.surplusText ?: "--",
                        unit = acMeter?.unit ?: "度",
                        subtitle = if (acMeter != null && acMeter.surplus < threshold) "余额偏低，建议充值" else "宿舍空调末端",
                        isWarning = acMeter != null && acMeter.surplus < threshold,
                        liquidGlassEnabled = state.liquidGlassEnabled,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LifeMetricCard(
                        icon = IosIcons.WaterDrop,
                        iconBg = Color(0xFF007AFF),
                        title = waterMeter?.shortLabel ?: "生活用水",
                        value = waterMeter?.surplusText ?: "--",
                        unit = waterMeter?.unit ?: "吨",
                        subtitle = if (waterMeter != null && waterMeter.surplus < threshold) "余量偏低，建议充值" else "宿舍生活水表",
                        isWarning = waterMeter != null && waterMeter.surplus < threshold,
                        liquidGlassEnabled = state.liquidGlassEnabled,
                        modifier = Modifier.weight(1f)
                    )

                    val daysLeft = netFee?.daysUntilExpire()
                    val netValue = when {
                        netFee == null -> "--"
                        netFee.expireDate.length >= 10 -> netFee.expireDate.substring(5, 10)
                        else -> "¥${netFee.leftMoneyText}"
                    }
                    val netUnit = if (netFee != null && netFee.expireDate.length >= 10) "到期" else ""
                    val netSub = when {
                        netFee == null -> "暂未获取校园网"
                        daysLeft != null && daysLeft >= 0L -> "剩 $daysLeft 天 · ${netFee.planName}"
                        daysLeft != null -> "已到期 · ${netFee.planName}"
                        else -> netFee.planName
                    }
                    LifeMetricCard(
                        icon = IosIcons.Wifi,
                        iconBg = Color(0xFF5856D6),
                        title = "校园网",
                        value = netValue,
                        unit = netUnit,
                        subtitle = netSub,
                        isWarning = netFee?.isExpiringSoon == true,
                        liquidGlassEnabled = state.liquidGlassEnabled,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Detailed iOS Grouped Summary Card
                val cardShape = RoundedCornerShape(20.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(palette.solidCard)
                        .border(BorderStroke(0.5.dp, palette.solidCardBorder), cardShape)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (netFee != null) {
                        LifeDetailRow(
                            label = "校园网套餐",
                            value = netFee.planName.ifBlank { "校园宽带" }
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
                        if (netFee.usedFlowGbText.isNotBlank()) {
                            LifeDetailRow(label = "本月已用流量", value = netFee.usedFlowGbText)
                            HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
                        }
                        if (netFee.maxOnlineCount > 0) {
                            LifeDetailRow(
                                label = "当前在线设备",
                                value = "${netFee.onlineCount} / ${netFee.maxOnlineCount} 台"
                            )
                            HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
                        }
                    }
                    val updatedLabel = if (utility.updatedAtMillis > 0L) {
                        Instant.ofEpochMilli(utility.updatedAtMillis)
                            .atZone(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
                    } else {
                        "未同步"
                    }
                    LifeDetailRow(label = "上次更新时间", value = updatedLabel)
                }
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
    isWarning: Boolean,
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
                    .background(if (isWarning) palette.danger else iconBg),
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
                color = if (isWarning) palette.danger else palette.textPrimary,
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
            color = if (isWarning) palette.danger else palette.textTertiary,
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
