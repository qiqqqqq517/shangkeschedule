package com.shangkeschedule.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appShapes
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.a11y_switch_color_mode
import shangkeschedule.shared.generated.resources.color_picker_label_alpha
import shangkeschedule.shared.generated.resources.color_picker_label_hue
import shangkeschedule.shared.generated.resources.color_picker_label_saturation
import shangkeschedule.shared.generated.resources.color_picker_label_value
import shangkeschedule.shared.generated.resources.color_picker_mode_input
import shangkeschedule.shared.generated.resources.color_picker_mode_visual
import shangkeschedule.shared.generated.resources.color_picker_title_edit
import shangkeschedule.shared.generated.resources.color_picker_title_precise
import shangkeschedule.shared.generated.resources.edit_24px
import shangkeschedule.shared.generated.resources.tune_24px
import kotlin.time.Duration.Companion.milliseconds

private const val MIN_VISIBLE_VALUE = 0.01f
private const val INTERACTION_RESET_DELAY_MS = 500L
private const val PERCENT_SCALE = 100
private const val RGB_MAX = 255
private const val RGB_MAX_F = 255f
private const val HUE_MAX_DEG = 360f
private const val THUMB_SHADOW_ALPHA = 0.2f
private const val THUMB_BORDER_ALPHA = 0.8f

private val HUE_RAINBOW_COLORS = listOf(
    Color.Red,
    Color.Yellow,
    Color.Green,
    Color.Cyan,
    Color.Blue,
    Color.Magenta,
    Color.Red
)

@Composable
fun AdvancedColorPicker(
    initialColor: Color,
    onColorChanged: (Color) -> Unit,
    config: ColorPickerConfig = ColorPickerConfig(),
    previewContent: @Composable (() -> Unit)? = null
) {
    val initialHsv = remember(initialColor) { ColorInternalUtils.colorToHsv(initialColor) }
    var h by remember { mutableFloatStateOf(initialHsv[0]) }
    var s by remember { mutableFloatStateOf(initialHsv[1]) }
    var v by remember { mutableFloatStateOf(initialHsv[2]) }
    var a by remember { mutableFloatStateOf(initialColor.alpha) }
    var isUserInteracting by remember { mutableStateOf(false) }

    LaunchedEffect(initialColor) {
        if (!isUserInteracting) {
            val currentLocalColor = ColorInternalUtils.hsvToColor(h, s, v, a)
            if (initialColor.toArgb() != currentLocalColor.toArgb()) {
                val hsv = ColorInternalUtils.colorToHsv(initialColor)
                if (hsv[2] > MIN_VISIBLE_VALUE) {
                    h = hsv[0]
                    s = hsv[1]
                }
                v = hsv[2]
                a = initialColor.alpha
            }
        }
    }

    var isInputMode by remember { mutableStateOf(false) }
    val currentColor = remember(h, s, v, a) { ColorInternalUtils.hsvToColor(h, s, v, a) }

    LaunchedEffect(currentColor) {
        if (isUserInteracting) {
            onColorChanged(currentColor)
        }
    }

    LaunchedEffect(isUserInteracting) {
        if (isUserInteracting) {
            delay(INTERACTION_RESET_DELAY_MS.milliseconds)
            isUserInteracting = false
        }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(appSpacing().cardInner)) {
        previewContent?.let {
            Box(modifier = Modifier.fillMaxWidth().padding(bottom = appSpacing().cardGap)) { it() }
        }
        ColorPickerHeader(
            isInputMode = isInputMode,
            showInputMode = config.showInputMode,
            onToggleMode = { isInputMode = !isInputMode }
        )
        Spacer(modifier = Modifier.height(appSpacing().listGap))

        if (!isInputMode) {
            HsvColorSlidersSection(
                h = h,
                s = s,
                v = v,
                a = a,
                config = config,
                onHsvChange = { nh, ns, nv, na ->
                    isUserInteracting = true
                    h = nh
                    s = ns
                    v = nv
                    a = na
                }
            )
        } else {
            RgbInputSection(currentColor, config.showAlpha) { newColor ->
                isUserInteracting = true
                val newHsv = ColorInternalUtils.colorToHsv(newColor)
                h = newHsv[0]
                s = newHsv[1]
                v = newHsv[2]
                a = newColor.alpha
            }
        }

        if (config.showHex) {
            ColorHexBadge(color = currentColor)
        }
    }
}

@Composable
private fun ColorPickerHeader(
    isInputMode: Boolean,
    showInputMode: Boolean,
    onToggleMode: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column {
            Text(
                text = if (isInputMode) {
                    stringResource(Res.string.color_picker_title_precise)
                } else {
                    stringResource(Res.string.color_picker_title_edit)
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = appType().emphasisWeight
            )
            Text(
                text = if (isInputMode) {
                    stringResource(Res.string.color_picker_mode_input)
                } else {
                    stringResource(Res.string.color_picker_mode_visual)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (showInputMode) {
            val iconRes = if (isInputMode) Res.drawable.tune_24px else Res.drawable.edit_24px
            IconButton(onClick = onToggleMode) {
                Icon(
                    imageVector = vectorResource(iconRes),
                    contentDescription = stringResource(Res.string.a11y_switch_color_mode)
                )
            }
        }
    }
}

@Composable
private fun HsvColorSlidersSection(
    h: Float,
    s: Float,
    v: Float,
    a: Float,
    config: ColorPickerConfig,
    onHsvChange: (Float, Float, Float, Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (config.showHue) {
            ColorLabel(stringResource(Res.string.color_picker_label_hue), "${h.toInt()}°")
            InternalGradientSlider(
                value = h,
                onValueChange = { onHsvChange(it, s, v, a) },
                range = 0f..HUE_MAX_DEG,
                gradient = Brush.horizontalGradient(HUE_RAINBOW_COLORS)
            )
        }
        if (config.showSaturation) {
            ColorLabel(stringResource(Res.string.color_picker_label_saturation), "${(s * PERCENT_SCALE).toInt()}%")
            val satColors = listOf(
                ColorInternalUtils.hsvToColor(h, 0f, v),
                ColorInternalUtils.hsvToColor(h, 1f, v)
            )
            InternalGradientSlider(
                value = s,
                onValueChange = { onHsvChange(h, it, v, a) },
                range = 0f..1f,
                gradient = Brush.horizontalGradient(satColors)
            )
        }
        if (config.showValue) {
            ColorLabel(stringResource(Res.string.color_picker_label_value), "${(v * PERCENT_SCALE).toInt()}%")
            val valColors = listOf(Color.Black, ColorInternalUtils.hsvToColor(h, s, 1f))
            InternalGradientSlider(
                value = v,
                onValueChange = { onHsvChange(h, s, it, a) },
                range = 0f..1f,
                gradient = Brush.horizontalGradient(valColors)
            )
        }
        if (config.showAlpha) {
            ColorLabel(stringResource(Res.string.color_picker_label_alpha), "${(a * PERCENT_SCALE).toInt()}%")
            val alphaColors = listOf(Color.Transparent, ColorInternalUtils.hsvToColor(h, s, v, 1f))
            InternalGradientSlider(
                value = a,
                onValueChange = { onHsvChange(h, s, v, it) },
                range = 0f..1f,
                gradient = Brush.horizontalGradient(alphaColors)
            )
        }
    }
}

@Composable
private fun ColorHexBadge(color: Color) {
    Spacer(modifier = Modifier.height(appSpacing().sectionGap))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(color = appColors().primarySoft, shape = MaterialTheme.shapes.small) {
            Text(
                text = ColorInternalUtils.colorToHex(color),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = appType().emphasisWeight
            )
        }
    }
}

@Composable
private fun InternalGradientSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    gradient: Brush,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    // thumb 圆心在轨道两端各内缩一个 thumb 外半径，保证整枚 thumb 始终落在轨道内。
    val thumbRadiusOuter = with(density) { 12.dp.toPx() }
    val thumbRadiusInner = with(density) { 10.dp.toPx() }
    val strokeWidthPx = with(density) { 2.dp.toPx() }
    val trackInsetH = with(density) { 12.dp.toPx() }

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().height(32.dp)
    ) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        val thumbMinX = trackInsetH + thumbRadiusOuter
        val thumbMaxX = maxOf(thumbMinX, widthPx - trackInsetH - thumbRadiusOuter)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .clip(appShapes().chipSmall)
                .background(gradient)
                .pointerInput(range, widthPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val updateValue = { offset: Offset ->
                            val ratio = (offset.x / widthPx).coerceIn(0f, 1f)
                            val newValue = ratio * (range.endInclusive - range.start) + range.start
                            onValueChange(newValue)
                        }
                        updateValue(down.position)
                        drag(down.id) { change ->
                            updateValue(change.position)
                            if (change.positionChange() != Offset.Zero) change.consume()
                        }
                    }
                }
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val fraction = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
            val thumbX = thumbMinX + fraction * (thumbMaxX - thumbMinX)
            val centerY = heightPx / 2
            val center = Offset(thumbX, centerY)
            drawCircle(Color.Black.copy(alpha = THUMB_SHADOW_ALPHA), radius = thumbRadiusOuter, center = center)
            drawCircle(Color.White, radius = thumbRadiusInner, center = center)
            drawCircle(
                color = Color.Gray.copy(alpha = THUMB_BORDER_ALPHA),
                radius = thumbRadiusInner,
                center = center,
                style = Stroke(width = strokeWidthPx)
            )
        }
    }
}

@Composable
private fun RgbInputSection(color: Color, showAlpha: Boolean, onColorChanged: (Color) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RgbInputField("R", (color.red * RGB_MAX).toInt(), Modifier.weight(1f)) {
            onColorChanged(color.copy(red = it / RGB_MAX_F))
        }
        RgbInputField("G", (color.green * RGB_MAX).toInt(), Modifier.weight(1f)) {
            onColorChanged(color.copy(green = it / RGB_MAX_F))
        }
        RgbInputField("B", (color.blue * RGB_MAX).toInt(), Modifier.weight(1f)) {
            onColorChanged(color.copy(blue = it / RGB_MAX_F))
        }
        if (showAlpha) {
            RgbInputField("A", (color.alpha * RGB_MAX).toInt(), Modifier.weight(1f)) {
                onColorChanged(color.copy(alpha = it / RGB_MAX_F))
            }
        }
    }
}

@Composable
private fun RgbInputField(
    label: String,
    value: Int,
    modifier: Modifier,
    onValueChange: (Int) -> Unit
) {
    var inputText by remember { mutableStateOf(value.toString()) }
    LaunchedEffect(value) {
        if (value.toString() != inputText) {
            inputText = value.toString()
        }
    }

    AppTextField(
        value = inputText,
        onValueChange = { text ->
            if (text.isEmpty()) {
                inputText = ""
                onValueChange(0)
            } else if (text.all { it.isDigit() }) {
                val parsed = text.toIntOrNull()
                if (parsed != null && parsed in 0..RGB_MAX) {
                    inputText = text
                    onValueChange(parsed)
                }
            }
        },
        label = label,
        modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true
    )
}

@Composable
private fun ColorLabel(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = appColors().textSecondary)
        Text(value, style = MaterialTheme.typography.labelSmall, fontWeight = appType().emphasisWeight)
    }
}
