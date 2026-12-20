package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AutomationMode
import com.example.ui.theme.ModeMultiColor
import com.example.ui.theme.ModeRecordColor
import com.example.ui.theme.ModeSingleColor
import com.example.ui.theme.ModeSwipeColor
import java.util.Locale

fun AutomationMode.accentColor(): Color = when (this) {
    AutomationMode.SINGLE -> ModeSingleColor
    AutomationMode.MULTI -> ModeMultiColor
    AutomationMode.SWIPE -> ModeSwipeColor
    AutomationMode.RECORD -> ModeRecordColor
}

fun AutomationMode.icon(): ImageVector = when (this) {
    AutomationMode.SINGLE -> Icons.Rounded.TouchApp
    AutomationMode.MULTI -> Icons.Rounded.LinearScale
    AutomationMode.SWIPE -> Icons.Rounded.Gesture
    AutomationMode.RECORD -> Icons.Rounded.FiberManualRecord
}

fun formatDurationMs(ms: Long): String {
    return if (ms >= 1000L) {
        String.format(Locale.US, "%.1fs", ms / 1000f)
    } else {
        "${ms}ms"
    }
}

fun formatActiveTime(seconds: Long): String {
    return when {
        seconds < 60 -> "${seconds}g"
        seconds < 3600 -> "${seconds / 60}p ${seconds % 60}g"
        else -> "${seconds / 3600}h ${(seconds % 3600) / 60}p"
    }
}

fun formatRelativeTimeVi(timestampMs: Long?): String {
    if (timestampMs == null) return "Chưa chạy"
    val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60 -> "Vừa xong"
        diffSec < 3600 -> "${diffSec / 60} phút trước"
        diffSec < 86400 -> "${diffSec / 3600} giờ trước"
        else -> "${diffSec / 86400} ngày trước"
    }
}

@Composable
fun ModeBadgePill(
    mode: AutomationMode,
    modifier: Modifier = Modifier,
) {
    val accent = mode.accentColor()
    Surface(
        modifier = modifier,
        color = accent.copy(alpha = 0.14f),
        shape = RoundedCornerShape(99.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = mode.icon(),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = mode.shortName,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = accent,
            )
        }
    }
}

@Composable
fun SafeModeInfoDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = "Chế độ an toàn trong ứng dụng",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "TapFlow hoạt động hoàn toàn an toàn bên trong bàn điều khiển của ứng dụng:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(10.dp))
                SafePointRow("Không yêu cầu quyền Trợ năng (Accessibility Service)")
                SafePointRow("Không yêu cầu quyền vẽ đè màn hình khác")
                SafePointRow("Toàn bộ kịch bản được lưu cục bộ ngay trên thiết bị")
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Bạn có thể thiết kế chuỗi điểm chạm, ghi lại cử chỉ tay thật, kiểm tra tốc độ CPS với bảng mục tiêu thử nghiệm và lưu trữ không giới hạn.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Đã hiểu")
            }
        }
    )
}

@Composable
private fun SafePointRow(text: String) {
    Row(
        modifier = Modifier.padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Shield,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
