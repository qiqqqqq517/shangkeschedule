package com.shangkeschedule.ui.theme

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// ============================================================================
// 松雾材质特效：纯净水彩三色漫射晕染 + 丝绸羽化边缘 + 极轻软影
// 从 MistStyle.kt 独立拆分以保持单文件函数数量精简、绘制清晰。
// ============================================================================

private val MistWashBlueDark = Color(0xFF6B9BB5)
private val MistGlowTintDark = Color(0xFFC9EDE0)
private val MistGlowTintLight = Color(0xFFFFFDF7)
private val MistRimColorDark = Color(0xFFD5E6DC)
private val MistRimColorLight = Color(0xFFFFFCF5)

private const val MIST_WASH_MAX_INTENSITY = 1.5f
private const val MIST_WASH_DARK_SCALE = 0.42f
private const val MIST_WASH_PRIMARY_CORE_ALPHA = 0.048f
private const val MIST_WASH_PRIMARY_MID_ALPHA = 0.016f
private const val MIST_WASH_PRIMARY_CX = 0.14f
private const val MIST_WASH_PRIMARY_CY = 0.06f
private const val MIST_WASH_PRIMARY_RADIUS = 0.62f
private const val MIST_WASH_PEACH_ALPHA = 0.036f
private const val MIST_WASH_PEACH_CX = 0.94f
private const val MIST_WASH_PEACH_CY = 0.16f
private const val MIST_WASH_PEACH_RADIUS = 0.52f
private const val MIST_WASH_BLUE_ALPHA = 0.024f
private const val MIST_WASH_BLUE_CX = 0.12f
private const val MIST_WASH_BLUE_CY = 0.88f
private const val MIST_WASH_BLUE_RADIUS = 0.50f

private const val MIST_SHADOW_ALPHA_DARK = 0.14f
private const val MIST_SHADOW_ALPHA_LIGHT = 0.06f

private const val MIST_GLOW_ALPHA_DARK = 0.04f
private const val MIST_GLOW_ALPHA_LIGHT = 0.22f
private const val MIST_GLOW_MID_FACTOR = 0.28f
private const val MIST_GLOW_CX = 0.16f
private const val MIST_GLOW_CY = -0.14f
private const val MIST_GLOW_RADIUS = 0.88f

private const val MIST_RIM_TOP_DARK = 0.12f
private const val MIST_RIM_TOP_LIGHT = 0.42f
private const val MIST_RIM_SIDE_DARK = 0.06f
private const val MIST_RIM_SIDE_LIGHT = 0.20f
private const val MIST_RIM_BOTTOM_DARK = 0.03f
private const val MIST_RIM_BOTTOM_LIGHT = 0.05f
private const val MIST_RIM_INNER_MIN_FACTOR = 4f
private const val MIST_RIM_INNER_TOP_FACTOR = 0.30f
private const val MIST_RIM_INNER_SIDE_FACTOR = 0.25f

private const val MIST_TEX_ALPHA_DARK = 0.045f
private const val MIST_TEX_ALPHA_LIGHT = 0.055f
private const val MIST_TEX_PRIMARY_CX = 0.88f
private const val MIST_TEX_PRIMARY_CY = 0.82f
private const val MIST_TEX_PRIMARY_RADIUS = 0.52f
private const val MIST_TEX_SECONDARY_FACTOR = 0.72f
private const val MIST_TEX_SECONDARY_CX = 0.14f
private const val MIST_TEX_SECONDARY_CY = 0.12f
private const val MIST_TEX_SECONDARY_RADIUS = 0.44f

@Composable
fun Modifier.mistWash(
    intensity: Float = 1f,
    tint: Color = appColors().primary
): Modifier {
    val isDark = LocalIsDarkTheme.current
    val base = appColors().pageBg
    val k = intensity.coerceIn(0f, MIST_WASH_MAX_INTENSITY)
    val a = if (isDark) MIST_WASH_DARK_SCALE * k else k
    val warmPeach = if (isDark) MistSecondaryDark else MistSecondaryLight
    val mistBlue = if (isDark) MistWashBlueDark else MistInfoLight
    return this.drawBehind {
        drawRect(color = base)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    tint.copy(alpha = MIST_WASH_PRIMARY_CORE_ALPHA * a),
                    tint.copy(alpha = MIST_WASH_PRIMARY_MID_ALPHA * a),
                    Color.Transparent
                ),
                center = Offset(size.width * MIST_WASH_PRIMARY_CX, size.height * MIST_WASH_PRIMARY_CY),
                radius = size.maxDimension * MIST_WASH_PRIMARY_RADIUS
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    warmPeach.copy(alpha = MIST_WASH_PEACH_ALPHA * a),
                    Color.Transparent
                ),
                center = Offset(size.width * MIST_WASH_PEACH_CX, size.height * MIST_WASH_PEACH_CY),
                radius = size.maxDimension * MIST_WASH_PEACH_RADIUS
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    mistBlue.copy(alpha = MIST_WASH_BLUE_ALPHA * a),
                    Color.Transparent
                ),
                center = Offset(size.width * MIST_WASH_BLUE_CX, size.height * MIST_WASH_BLUE_CY),
                radius = size.maxDimension * MIST_WASH_BLUE_RADIUS
            )
        )
    }
}

@Composable
fun Modifier.mistSurface(
    shape: Shape,
    containerColor: Color? = null,
    elevation: Dp = 4.dp,
    wash: Boolean = true
): Modifier {
    val tokens = appColors()
    val isDark = LocalIsDarkTheme.current
    val bg = containerColor ?: tokens.cardBg
    return this
        .mistShadow(shape = shape, elevation = elevation)
        .clip(shape)
        .background(bg)
        .then(if (wash) Modifier.mistGlow(shape) else Modifier)
        .mistFeatherRim(shape, isDark)
}

@Composable
fun Modifier.mistShadow(
    shape: Shape,
    elevation: Dp = 4.dp
): Modifier {
    if (!LocalIsMistTheme.current) return this
    val tokens = appColors()
    val isDark = LocalIsDarkTheme.current
    val alpha = if (isDark) MIST_SHADOW_ALPHA_DARK else MIST_SHADOW_ALPHA_LIGHT
    return this.shadow(
        elevation = elevation,
        shape = shape,
        clip = false,
        ambientColor = tokens.shadow.copy(alpha = alpha),
        spotColor = tokens.shadow.copy(alpha = alpha)
    )
}

@Composable
fun Modifier.mistGlow(shape: Shape): Modifier {
    if (!LocalIsMistTheme.current) return this
    val isDark = LocalIsDarkTheme.current
    val tint = if (isDark) MistGlowTintDark else MistGlowTintLight
    val highlightAlpha = if (isDark) MIST_GLOW_ALPHA_DARK else MIST_GLOW_ALPHA_LIGHT
    return this.drawBehind {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    tint.copy(alpha = highlightAlpha),
                    tint.copy(alpha = highlightAlpha * MIST_GLOW_MID_FACTOR),
                    Color.Transparent
                ),
                center = Offset(size.width * MIST_GLOW_CX, size.height * MIST_GLOW_CY),
                radius = size.maxDimension * MIST_GLOW_RADIUS
            )
        )
    }
}

@Composable
fun Modifier.mistFeatherRim(shape: Shape, isDark: Boolean = LocalIsDarkTheme.current): Modifier {
    if (!LocalIsMistTheme.current) return this
    val dir = LocalLayoutDirection.current
    val rimColor = if (isDark) MistRimColorDark else MistRimColorLight
    val topAlpha = if (isDark) MIST_RIM_TOP_DARK else MIST_RIM_TOP_LIGHT
    val sideAlpha = if (isDark) MIST_RIM_SIDE_DARK else MIST_RIM_SIDE_LIGHT
    val bottomAlpha = if (isDark) MIST_RIM_BOTTOM_DARK else MIST_RIM_BOTTOM_LIGHT
    return this.drawWithContent {
        drawContent()
        fun outlinePath(o: Outline): Path = Path().apply { addOutline(o) }
        val outline = shape.createOutline(size, dir, this)
        drawPath(
            path = outlinePath(outline),
            brush = Brush.verticalGradient(
                colors = listOf(
                    rimColor.copy(alpha = topAlpha),
                    rimColor.copy(alpha = sideAlpha),
                    rimColor.copy(alpha = bottomAlpha)
                )
            ),
            style = Stroke(width = 1.dp.toPx()),
            blendMode = BlendMode.Screen
        )
        val inset = 1.4.dp.toPx()
        val minExtent = inset * MIST_RIM_INNER_MIN_FACTOR
        if (size.width > minExtent && size.height > minExtent) {
            val inner = shape.createOutline(
                Size(size.width - inset * 2, size.height - inset * 2),
                dir,
                this
            )
            translate(left = inset, top = inset) {
                drawPath(
                    path = outlinePath(inner),
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            rimColor.copy(alpha = topAlpha * MIST_RIM_INNER_TOP_FACTOR),
                            rimColor.copy(alpha = sideAlpha * MIST_RIM_INNER_SIDE_FACTOR),
                            Color.Transparent
                        )
                    ),
                    style = Stroke(width = 1.8.dp.toPx()),
                    blendMode = BlendMode.Screen
                )
            }
        }
    }
}

/** 轻量水彩晕染肌理：仅在角落叠两层极柔双色水彩轻晕，保持纯净通透的呼吸感。 */
@Composable
fun Modifier.mistTexture(shape: Shape): Modifier {
    if (!LocalIsMistTheme.current) return this
    val isDark = LocalIsDarkTheme.current
    val primary = appColors().primary
    val secondary = if (isDark) MistSecondaryDark else MistSecondaryLight
    val washAlpha = if (isDark) MIST_TEX_ALPHA_DARK else MIST_TEX_ALPHA_LIGHT
    return this.drawWithCache {
        val brushPrimary = Brush.radialGradient(
            colors = listOf(primary.copy(alpha = washAlpha), Color.Transparent),
            center = Offset(size.width * MIST_TEX_PRIMARY_CX, size.height * MIST_TEX_PRIMARY_CY),
            radius = size.maxDimension * MIST_TEX_PRIMARY_RADIUS
        )
        val brushSecondary = Brush.radialGradient(
            colors = listOf(secondary.copy(alpha = washAlpha * MIST_TEX_SECONDARY_FACTOR), Color.Transparent),
            center = Offset(size.width * MIST_TEX_SECONDARY_CX, size.height * MIST_TEX_SECONDARY_CY),
            radius = size.maxDimension * MIST_TEX_SECONDARY_RADIUS
        )
        onDrawBehind {
            drawRect(brush = brushPrimary)
            drawRect(brush = brushSecondary)
        }
    }
}
