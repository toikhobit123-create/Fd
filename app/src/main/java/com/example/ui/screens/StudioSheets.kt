package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.GestureStep
import com.example.data.model.GestureType
import com.example.ui.components.formatDurationMs
import com.example.ui.state.StudioUiState
import com.example.ui.theme.ModeMultiColor
import com.example.ui.theme.ModeSwipeColor
import com.example.ui.theme.MonoCoordStyle
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StepEditorSheet(
    step: GestureStep,
    stepNumber: Int,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onSave: (delayMs: Long, durationMs: Long) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var delayMs by remember(step.id) { mutableLongStateOf(step.delayAfterMs) }
    var durationMs by remember(step.id) { mutableLongStateOf(step.durationMs) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (step.type == GestureType.TAP) ModeMultiColor else ModeSwipeColor,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "$stepNumber",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                    Column {
                        Text(
                            text = if (step.type == GestureType.TAP) "Điểm chạm #$stepNumber" else "Thao tác vuốt #$stepNumber",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "X ${(step.startX * 100).roundToInt()}%  •  Y ${(step.startY * 100).roundToInt()}%",
                            style = MonoCoordStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row {
                    IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Đưa lên")
                    }
                    IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Đưa xuống")
                    }
                }
            }

            // Delay slider
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Độ trễ sau thao tác này", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        formatDurationMs(delayMs),
                        style = MonoCoordStyle.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = delayMs.toFloat(),
                    onValueChange = { delayMs = ((it / 10f).roundToLong() * 10L).coerceAtLeast(20L) },
                    valueRange = 20f..3000f
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(50L, 100L, 250L, 500L, 1000L)) { preset ->
                        FilterChip(
                            selected = delayMs == preset,
                            onClick = { delayMs = preset },
                            label = { Text(formatDurationMs(preset)) }
                        )
                    }
                }
            }

            // Duration slider
            Column {
                val maxDur = if (step.type == GestureType.SWIPE) 2000f else 600f
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        if (step.type == GestureType.SWIPE) "Thời lượng vuốt" else "Thời gian giữ tay",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "${durationMs}ms",
                        style = MonoCoordStyle.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = durationMs.toFloat().coerceIn(20f, maxDur),
                    onValueChange = { durationMs = ((it / 10f).roundToLong() * 10L).coerceAtLeast(20L) },
                    valueRange = 20f..maxDur
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onDelete()
                        onDismiss()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Xóa bước")
                }

                Button(
                    onClick = {
                        onSave(delayMs, durationMs)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1.4f)
                ) {
                    Text("Áp dụng")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioConfigSheet(
    state: StudioUiState,
    onUpdateConfig: (loopCount: Int, speed: Float, jitterMs: Long, jitterPx: Float) -> Unit,
    onApplyGlobalInterval: (intervalMs: Long, holdMs: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var loopCount by remember(state.loopCount) { mutableIntStateOf(state.loopCount) }
    var speed by remember(state.speedMultiplier) { mutableFloatStateOf(state.speedMultiplier) }
    var jitterMs by remember(state.jitterMs) { mutableLongStateOf(state.jitterMs) }
    var jitterPx by remember(state.jitterPx) { mutableFloatStateOf(state.jitterPx) }
    var quickInterval by remember {
        mutableLongStateOf(state.steps.firstOrNull()?.delayAfterMs ?: 250L)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Cấu hình tốc độ & lặp",
                style = MaterialTheme.typography.titleLarge
            )

            // Loop Count
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Số lượt lặp", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(0 to "Vô hạn", 1 to "1 lượt", 5 to "5 lượt", 10 to "10 lượt", 50 to "50 lượt", 100 to "100 lượt")) { (value, label) ->
                        FilterChip(
                            selected = loopCount == value,
                            onClick = { loopCount = value },
                            label = { Text(label) }
                        )
                    }
                }
            }

            // Playback Speed
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Tốc độ phát lại", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${String.format(java.util.Locale.US, "%.2f", speed)}x",
                        style = MonoCoordStyle.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f, 4.0f)) { mult ->
                        FilterChip(
                            selected = speed == mult,
                            onClick = { speed = mult },
                            label = { Text("${mult}x") }
                        )
                    }
                }
            }

            // Global interval quick apply
            if (state.steps.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Đặt nhanh khoảng trễ chung", style = MaterialTheme.typography.titleSmall)
                        Text(
                            formatDurationMs(quickInterval),
                            style = MonoCoordStyle.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Slider(
                        value = quickInterval.toFloat().coerceIn(20f, 2000f),
                        onValueChange = { quickInterval = ((it / 10f).roundToLong() * 10L).coerceAtLeast(20L) },
                        valueRange = 20f..2000f
                    )
                    TextButton(
                        onClick = {
                            onApplyGlobalInterval(quickInterval, state.steps.firstOrNull()?.durationMs ?: 60L)
                        },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("Áp dụng ${formatDurationMs(quickInterval)} cho tất cả ${state.steps.size} bước")
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Random jitter
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Dao động thời gian (±ms)", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "±${jitterMs}ms",
                        style = MonoCoordStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = jitterMs.toFloat(),
                    onValueChange = { jitterMs = (it / 5f).roundToLong() * 5L },
                    valueRange = 0f..150f
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Độ lệch vị trí tự nhiên", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "±${(jitterPx * 100).roundToInt()}%",
                        style = MonoCoordStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = jitterPx,
                    onValueChange = { jitterPx = (it * 200f).roundToInt() / 200f },
                    valueRange = 0f..0.04f
                )
            }

            Button(
                onClick = {
                    onUpdateConfig(loopCount, speed, jitterMs, jitterPx)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Lưu cấu hình")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineSheet(
    steps: List<GestureStep>,
    onEditStep: (String) -> Unit,
    onDeleteStep: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Chuỗi thao tác (${steps.size})", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Chạm vào một bước để sửa độ trễ hoặc xóa",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (steps.isNotEmpty()) {
                    TextButton(onClick = onClearAll) {
                        Icon(
                            Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Xóa hết", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (steps.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Chưa có bước nào. Hãy thêm điểm hoặc nhấn Ghi.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(steps, key = { _, step -> step.id }) { idx, step ->
                        val color = if (step.type == GestureType.TAP) ModeMultiColor else ModeSwipeColor
                        Surface(
                            onClick = {
                                onDismiss()
                                onEditStep(step.id)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = color.copy(alpha = 0.16f),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "${idx + 1}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = color
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (step.type == GestureType.TAP) Icons.Rounded.TouchApp else Icons.Rounded.Gesture,
                                            contentDescription = null,
                                            tint = color,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = step.type.labelVi,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = "(${(step.startX * 100).roundToInt()}%, ${(step.startY * 100).roundToInt()}%)",
                                            style = MonoCoordStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "Giữ ${step.durationMs}ms  •  Trễ sau ${formatDurationMs(step.delayAfterMs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onDeleteStep(step.id) }) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Xóa bước ${idx + 1}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
fun SaveScriptDialog(
    initialName: String,
    isUpdating: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isUpdating) "Cập nhật kịch bản" else "Lưu kịch bản mới")
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Tên kịch bản") },
                placeholder = { Text("Ví dụ: Chạm nhanh 3 mục tiêu") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(name)
                    onDismiss()
                },
                enabled = name.isNotBlank()
            ) {
                Text("Lưu")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}
