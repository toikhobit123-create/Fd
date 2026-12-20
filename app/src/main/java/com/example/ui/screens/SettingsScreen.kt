package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppSettings
import com.example.data.model.SessionStats
import com.example.ui.components.formatActiveTime
import com.example.ui.theme.MonoCoordStyle
import com.example.ui.theme.ThemeMode
import kotlin.math.roundToLong

@Composable
fun SettingsScreen(
    settings: AppSettings,
    stats: SessionStats,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetDefaultInterval: (Long) -> Unit,
    onSetDefaultHold: (Long) -> Unit,
    onSetJitterDefault: (Boolean) -> Unit,
    onSetHaptic: (Boolean) -> Unit,
    onSetShowCoords: (Boolean) -> Unit,
    onSetCountdown: (Boolean) -> Unit,
    onResetStats: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Cài đặt",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Tùy chỉnh tốc độ mặc định, giao diện và phản hồi",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Theme Card
            item {
                SettingsGroupCard(title = "Giao diện", icon = Icons.Rounded.Palette) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = ThemeMode.entries.size
                                )
                            ) {
                                Text(mode.labelVi, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            // Timing Defaults Card
            item {
                SettingsGroupCard(title = "Thông số chạm mặc định", icon = Icons.Rounded.Timer) {
                    SliderSettingRow(
                        label = "Khoảng cách giữa các lần chạm",
                        valueText = "${settings.defaultIntervalMs} ms",
                        value = settings.defaultIntervalMs.toFloat(),
                        valueRange = 50f..2000f,
                        onValueChange = { onSetDefaultInterval((it / 10f).roundToLong() * 10L) }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SliderSettingRow(
                        label = "Thời gian giữ mỗi cú chạm",
                        valueText = "${settings.defaultHoldMs} ms",
                        value = settings.defaultHoldMs.toFloat(),
                        valueRange = 20f..500f,
                        onValueChange = { onSetDefaultHold((it / 10f).roundToLong() * 10L) }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    ToggleSettingRow(
                        title = "Bật dao động ngẫu nhiên mặc định",
                        subtitle = "Tự động lệch ±25ms & ±px để mô phỏng thao tác tay tự nhiên",
                        checked = settings.enableJitterDefault,
                        onCheckedChange = onSetJitterDefault
                    )
                }
            }

            // Interaction & Visuals Card
            item {
                SettingsGroupCard(title = "Điều khiển & Hiển thị", icon = Icons.Rounded.Tune) {
                    ToggleSettingRow(
                        title = "Rung phản hồi khi chạm",
                        subtitle = "Cảm giác rung nhẹ mỗi lần thực thi thao tác",
                        checked = settings.hapticFeedback,
                        onCheckedChange = onSetHaptic
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 6.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    ToggleSettingRow(
                        title = "Hiện tọa độ trên mục tiêu",
                        subtitle = "Hiển thị giá trị X, Y theo tỷ lệ phần trăm",
                        checked = settings.showCoordinates,
                        onCheckedChange = onSetShowCoords
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 6.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    ToggleSettingRow(
                        title = "Đếm ngược 3 giây trước khi chạy",
                        subtitle = "Chuẩn bị trước khi bắt đầu tự động chạm hoặc phát lại",
                        checked = settings.countdownEnabled,
                        onCheckedChange = onSetCountdown
                    )
                }
            }

            // Stats Reset Card
            item {
                SettingsGroupCard(title = "Thống kê hoạt động", icon = Icons.Rounded.Refresh) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "${stats.totalTaps} lần chạm • ${stats.totalSwipes} lần vuốt",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Tổng thời gian chạy: ${formatActiveTime(stats.totalActiveSeconds)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onResetStats) {
                            Text("Đặt lại")
                        }
                    }
                }
            }

            // Safety Architecture Info
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Text(
                                text = "Quyền hệ thống & quyền riêng tư",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "TapFlow dùng quyền Hiển thị trên ứng dụng khác và Dịch vụ Trợ năng chỉ để hiện thanh điều khiển nổi và gửi thao tác chạm/vuốt do bạn cấu hình. Ứng dụng không đọc nội dung màn hình của app khác.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SliderSettingRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueText,
                style = MonoCoordStyle.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
