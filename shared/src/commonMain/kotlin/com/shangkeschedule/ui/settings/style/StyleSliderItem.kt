package com.shangkeschedule.ui.settings.style

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.shangkeschedule.ui.components.AppAlertDialog
import com.shangkeschedule.ui.components.AppDialogActions
import com.shangkeschedule.ui.components.AppTextField
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appType
import kotlin.math.abs
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.action_cancel
import shangkeschedule.shared.generated.resources.action_confirm
import shangkeschedule.shared.generated.resources.label_range
import shangkeschedule.shared.generated.resources.placeholder_input_value

/** 进入全屏预览所需的累计水平位移阈值（px）。 */
private const val HORIZONTAL_DRAG_ENTER_THRESHOLD = 14f

/** 判定水平意图时，累计水平量相对累计竖直量的最小倍数。 */
private const val HORIZONTAL_DOMINANCE_RATIO = 1.4f

/** 竖直滚动代理的启动阈值（px）与方向优势比。 */
private const val VERTICAL_SCROLL_SLOP = 12f
private const val VERTICAL_DOMINANCE_RATIO = 1.2f

/** 设置列表的滚动状态，供滑块做「竖直滚动代理」。未 provide 时自动关闭。 */
val LocalSettingsScrollState = staticCompositionLocalOf<ScrollState?> { null }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StyleSliderItem(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    stepValue: Float = 1f,
    onValueChangeFinished: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    isFocused: Boolean = false,
    isInteractive: Boolean = true,
    sliderId: String? = null,
    onDragStateChange: ((Boolean) -> Unit)? = null,
    scrollState: ScrollState? = LocalSettingsScrollState.current,
    onValueChange: (Float) -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }
    val isIntegerStep = stepValue >= 1f
    val formatValue: (Float) -> String = { v -> formatSliderValue(v, isIntegerStep) }

    val steps = remember(range, stepValue) {
        if (stepValue > 0f) {
            ((range.endInclusive - range.start) / stepValue).toInt() - 1
        } else 0
    }

    if (showDialog) {
        SliderValueInputDialog(
            label = label,
            value = value,
            range = range,
            stepValue = stepValue,
            isIntegerStep = isIntegerStep,
            onDismiss = { showDialog = false },
            onConfirm = { steppedValue ->
                onValueChange(steppedValue)
                onValueChangeFinished?.invoke()
                showDialog = false
            }
        )
    }

    val backdropAlpha = if (isFocused) 0.88f else 0f
    // 节点结构恒定（永远 Box + Surface + Column），底衬只切 alpha，避免拖动中节点重建打断手势
    Box(modifier = modifier) {
        Surface(
            modifier = Modifier.matchParentSize(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface.copy(alpha = backdropAlpha),
            tonalElevation = 0.dp,
            shadowElevation = if (isFocused) 6.dp else 0.dp
        ) {}
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = MaterialTheme.typography.bodyMedium)
                Box(
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.extraSmall)
                        .clickable { showDialog = true }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = formatValue(value),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = appType().emphasisWeight
                    )
                }
            }
            StyleSliderControl(
                value = value,
                range = range,
                steps = steps,
                isInteractive = isInteractive,
                sliderId = sliderId,
                scrollState = scrollState,
                onDragStateChange = onDragStateChange,
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StyleSliderControl(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    isInteractive: Boolean,
    sliderId: String?,
    scrollState: ScrollState?,
    onDragStateChange: ((Boolean) -> Unit)?,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)?
) {
    val tokens = appColors()
    val thumbSize = 22.dp
    val trackHeight = 22.dp
    // 回调经 rememberUpdatedState 读取，pointerInput key 只绑定恒定的 sliderId
    val currentDragStateChange by rememberUpdatedState(onDragStateChange)
    val currentInteractive by rememberUpdatedState(isInteractive)

    Slider(
        value = value,
        onValueChange = onValueChange,
        enabled = isInteractive,
        onValueChangeFinished = { onValueChangeFinished?.invoke() },
        valueRange = range,
        steps = if (steps > 0) steps else 0,
        modifier = Modifier
            .height(32.dp)
            // Initial pass 竖直滚动代理：命中竖直意图时直接驱动外层 ScrollState 并消费事件
            .pointerInput(sliderId, scrollState) {
                val st = scrollState
                if (sliderId != null && st != null && currentInteractive) {
                    awaitPointerEventScope {
                        var accX = 0f
                        var accY = 0f
                        var scrolling = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull()
                            if (change == null) {
                                // 暂无指针事件时等待下一帧
                            } else if (!change.pressed) {
                                accX = 0f; accY = 0f; scrolling = false
                            } else {
                                val delta = change.position - change.previousPosition
                                if (delta != Offset.Zero) {
                                    accX += abs(delta.x)
                                    accY += abs(delta.y)
                                    if (!scrolling &&
                                        accY > VERTICAL_SCROLL_SLOP &&
                                        accY > accX * VERTICAL_DOMINANCE_RATIO
                                    ) {
                                        scrolling = true
                                    }
                                    if (scrolling) {
                                        st.dispatchRawDelta(-delta.y)
                                        change.consume()
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // 旁听按下 / 抬起：仅水平意图越过阈值才进入专注预览态
            .pointerInput(sliderId) {
                if (sliderId != null && currentInteractive) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var entered = false
                        var accX = 0f
                        var accY = 0f
                        var pointerDown = true
                        while (pointerDown) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change != null) {
                                pointerDown = change.pressed
                                val delta = change.position - change.previousPosition
                                if (delta != Offset.Zero) {
                                    accX += abs(delta.x)
                                    accY += abs(delta.y)
                                    if (!entered &&
                                        accX > HORIZONTAL_DRAG_ENTER_THRESHOLD &&
                                        accX > accY * HORIZONTAL_DOMINANCE_RATIO
                                    ) {
                                        entered = true
                                        currentDragStateChange?.invoke(true)
                                    }
                                    if (entered && abs(delta.y) > abs(delta.x)) change.consume()
                                }
                            } else {
                                pointerDown = event.changes.any { it.pressed }
                            }
                        }
                        if (entered) currentDragStateChange?.invoke(false)
                    }
                }
            },
        thumb = {
            Surface(
                modifier = Modifier.size(thumbSize).alpha(0f),
                shape = CircleShape,
                color = Color.Transparent
            ) {}
        },
        track = { _ ->
            val density = LocalDensity.current
            val trackBase = MaterialTheme.colorScheme.primary
            val inactiveColor = trackBase.copy(alpha = 0.18f)
            val activeColor = trackBase.copy(alpha = 0.55f)
            val thumbFill = tokens.cardBg
            val thumbBorder = tokens.divider

            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth().height(trackHeight)
            ) {
                val fraction = if (range.endInclusive > range.start) {
                    ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                } else 0f

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val g = computeSliderTrackGeometry(
                        canvasWidthPx = size.width,
                        trackHeightPx = size.height,
                        fraction = fraction
                    )
                    val corner = CornerRadius(g.thumbRadius)
                    drawRoundRect(
                        color = inactiveColor,
                        topLeft = Offset(g.trackLeft, 0f),
                        size = Size(g.trackRight - g.trackLeft, size.height),
                        cornerRadius = corner
                    )
                    drawRoundRect(
                        color = activeColor,
                        topLeft = Offset(g.trackLeft, 0f),
                        size = Size(g.fillEnd - g.trackLeft, size.height),
                        cornerRadius = corner
                    )
                    drawCircle(
                        color = thumbFill,
                        radius = g.thumbRadius,
                        center = Offset(g.thumbCenter, size.height / 2f)
                    )
                    drawCircle(
                        color = thumbBorder,
                        radius = g.thumbRadius,
                        center = Offset(g.thumbCenter, size.height / 2f),
                        style = Stroke(width = with(density) { 0.5.dp.toPx() })
                    )
                }
            }
        }
    )
}

@Composable
private fun SliderValueInputDialog(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    stepValue: Float,
    isIntegerStep: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Float) -> Unit
) {
    var textFieldValue by remember { mutableStateOf(formatSliderValue(value, isIntegerStep)) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(label) },
        text = {
            Column {
                Text(
                    text = "${stringResource(Res.string.label_range)}: " +
                        "${formatSliderValue(range.start, isIntegerStep)} - " +
                        formatSliderValue(range.endInclusive, isIntegerStep),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                AppTextField(
                    value = textFieldValue,
                    onValueChange = { input ->
                        if (isIntegerStep) {
                            if (input.all { it.isDigit() }) textFieldValue = input
                        } else {
                            if (input.all { it.isDigit() || it == '.' }) textFieldValue = input
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (isIntegerStep) KeyboardType.Number
                        else KeyboardType.Decimal
                    ),
                    placeholder = stringResource(Res.string.placeholder_input_value)
                )
            }
        },
        confirmButton = {
            AppDialogActions(
                confirmText = stringResource(Res.string.action_confirm),
                onConfirm = {
                    val newValue = textFieldValue.toFloatOrNull() ?: return@AppDialogActions
                    val clampedValue = newValue.coerceIn(range.start, range.endInclusive)
                    val steppedValue = if (stepValue > 0f) {
                        val count = ((clampedValue - range.start) / stepValue).roundToInt()
                        range.start + count * stepValue
                    } else clampedValue
                    onConfirm(steppedValue)
                },
                dismissText = stringResource(Res.string.action_cancel),
                onDismiss = onDismiss
            )
        },
        dismissButton = {}
    )
}

private fun formatSliderValue(value: Float, isIntegerStep: Boolean): String =
    if (isIntegerStep) {
        "${value.toInt()}"
    } else {
        val rounded = (value * 10).roundToInt() / 10.0
        if (rounded % 1.0 == 0.0) "${rounded.toInt()}.0" else "$rounded"
    }
