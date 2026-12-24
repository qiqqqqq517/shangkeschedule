package com.shangkeschedule.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.shangkeschedule.data.model.AppThemePreset

// ============================================================================
// 主题化形状 / 间距 / 字阶 tokens（v3.30.0 通透主题全站 HIG 重构新增）
//
// 颜色 tokens 在 AppColorTokens.kt，组件级 tokens 在 AppComponentTokens.kt，
// 设置页 tokens 在 AppSettingsComponentTokens.kt；本文件保留基础结构 tokens
// 与统一表面渲染入口 [appSurface]。
// ============================================================================

/**
 * 形状 tokens：统一管理所有圆角形状。
 * 使用 RoundedCornerShape 而非 Shape 接口，保证可用于 MaterialTheme Shapes
 * （M3 Shapes 要求 CornerBasedShape 类型）。
 */
data class AppShapeTokens(
    val card: RoundedCornerShape,
    val sheetTop: RoundedCornerShape,
    val chip: RoundedCornerShape,
    val chipSmall: RoundedCornerShape,
    val chipSmallRadius: Dp,
    val menu: RoundedCornerShape,
    val capsule: RoundedCornerShape,
    val fab: RoundedCornerShape,
    val heroCard: RoundedCornerShape,
    /**
     * heroCard **内层元素**（徽标 / chip / 内嵌卡）的圆角 —— 同心圆角规则：
     * `outer - 内 padding` 折算（hero 卡内 padding 为 14dp），保证嵌套圆角视觉同心。
     * 三主题显式赋值：通透 22-14=8dp / 柔绘 28-14=14dp / 书卷 20-14=6dp。
     */
    val heroCardInner: RoundedCornerShape,
    val bubble: RoundedCornerShape
)

/** 间距 tokens：统一管理所有尺寸/间距/留白。 */
data class AppSpacingTokens(
    val pageHorizontal: Dp,
    val cardGap: Dp,
    val listGap: Dp,
    val cardInner: Dp,
    val rowMinHeight: Dp,
    /** 设置列表行最小高度 —— 独立于 [rowMinHeight]。 */
    val settingsRowMinHeight: Dp,
    val touchMin: Dp,
    val chipIcon: Dp,
    val fab: Dp,
    val navBarHorizontal: Dp,
    /** 玻璃底栏与系统导航栏之间的额外留白（系统安全区之外）。 */
    val navBarBottom: Dp,
    /** 页面内容区顶部留白（状态栏之下、页头之上）。 */
    val pageTop: Dp,
    /** 分区（section）之间的纵向间距。 */
    val sectionGap: Dp,
    /** 分区标题与其下方第一张卡片之间的间距。 */
    val sectionTitleGap: Dp,
    /** 列表内容底部的额外安全留白（底栏之上）。 */
    val contentBottom: Dp
)

/**
 * 设置系页面内容最大宽度（居中容器）。
 * R1-027b：原 8 文件 11 处 `widthIn(max = 640.dp)` 收归此处。
 */
val SettingsPageMaxWidth = 640.dp

/** 字阶 tokens：统一管理所有字号与字重语义。 */
data class AppTypeTokens(
    val bigNumber: TextUnit,
    val hero: TextUnit,
    val sectionTitle: TextUnit,
    val timeLabel: TextUnit,
    val badge: TextUnit,
    val pageTitle: TextUnit,
    val rowTitle: TextUnit,
    /** 设置项行标题字号与字重 —— 独立于 [rowTitle]。 */
    val settingsRowTitle: TextUnit,
    val settingsRowTitleWeight: FontWeight,
    val body: TextUnit,
    val caption: TextUnit,
    val hint: TextUnit,
    /** 时间/数字类文本的 OpenType 字体特性串 —— 三主题统一 `"tnum"`（等宽数字）。 */
    val timeFeature: String,
    /** 标题字重。三主题各自不同，按语义收口为 token。 */
    val titleWeight: FontWeight,
    /** 正文字重（常规 Normal）。 */
    val bodyWeight: FontWeight,
    /** 辅助文字字重（比正文略重一档，保证小字号下的可读性）。 */
    val captionWeight: FontWeight,
    /** 强调字重（页面主标题、主行动按钮、选中态强调）。 */
    val emphasisWeight: FontWeight
)

/** CompositionLocal：形状 tokens（默认 = 通透 / iOS 26 连续圆角阶梯）。 */
val LocalAppShapeTokens = staticCompositionLocalOf { iosShapeTokens }

/** CompositionLocal：间距 tokens（默认 = 通透 / iOS 26 8pt 网格）。 */
val LocalAppSpacingTokens = staticCompositionLocalOf { iosSpacingTokens }

/** CompositionLocal：字阶 tokens（默认 = 通透 / iOS 26 SF 字阶）。 */
val LocalAppTypeTokens = staticCompositionLocalOf { iosTypeTokens }

/** 组件层快捷访问形状 tokens。 */
@Composable
fun appShapes(): AppShapeTokens = LocalAppShapeTokens.current

/** 组件层快捷访问间距 tokens。 */
@Composable
fun appSpacing(): AppSpacingTokens = LocalAppSpacingTokens.current

/** 组件层快捷访问字阶 tokens。 */
@Composable
fun appType(): AppTypeTokens = LocalAppTypeTokens.current

/** 按主题预设取形状 tokens：通透走 iOS 26 连续圆角，柔绘走虚化大圆角，书卷走设计系统圆角阶梯。 */
fun appShapeTokens(preset: AppThemePreset): AppShapeTokens = when (preset) {
    AppThemePreset.CLAUDE -> claudeShapeTokens
    AppThemePreset.SOFT -> softShapeTokens
    else -> iosShapeTokens
}

/** 按主题预设取间距 tokens：通透走 iOS 26 8pt 网格，柔绘走干净留白，书卷走设计系统留白。 */
fun appSpacingTokens(preset: AppThemePreset): AppSpacingTokens = when (preset) {
    AppThemePreset.CLAUDE -> claudeSpacingTokens
    AppThemePreset.SOFT -> softSpacingTokens
    else -> iosSpacingTokens
}

/** 按主题预设取字阶 tokens：通透走 iOS 26 SF 字阶，柔绘走轻字重柔绘字阶，书卷走设计系统字阶。 */
fun appTypeTokens(preset: AppThemePreset): AppTypeTokens = when (preset) {
    AppThemePreset.CLAUDE -> claudeTypeTokens
    AppThemePreset.SOFT -> softTypeTokens
    else -> iosTypeTokens
}

// ============================================================================
// 统一表面渲染模式（三主题共用一套调度）
// ============================================================================

/**
 * 统一表面渲染入口。调用点不再各自判断主题，交给本函数按 [LocalThemePreset] 分派。
 *
 * @param shape 主题无关的基准形状（通透直接采用；书卷收口 14dp、柔绘取 appShapes().card）
 * @param containerColor 显式底色；为 null 时按主题取默认容器色（书卷暖米分组底 / 其余卡底）
 * @param elevation 柔绘软投影强度；书卷 / 通透**忽略**（无投影，规范 R7）
 * @param texture 柔绘是否叠手绘肌理（仅默认分组卡，避免干扰其上文字）
 * @param selected 选中态：书卷 / 通透改用主色描边表达，柔绘由底色承担
 */
@Composable
fun Modifier.appSurface(
    shape: Shape,
    containerColor: Color? = null,
    elevation: Dp = 10.dp,
    texture: Boolean = false,
    selected: Boolean = false
): Modifier {
    val preset = LocalThemePreset.current

    if (preset == AppThemePreset.SOFT) {
        val softShape = appShapes().card
        return this
            .softSurface(shape = softShape, containerColor = containerColor, elevation = elevation)
            .then(if (texture && containerColor == null) Modifier.softTexture(softShape) else Modifier)
    }

    // 书卷 / 通透：同一种「极轻投影 + 裁切 + 底色 + 边缘」调度，只差形状与边缘语言
    val tokens = appColors()
    val isClaude = preset == AppThemePreset.CLAUDE
    val resolvedShape: Shape = if (isClaude) RoundedCornerShape(14.dp) else shape
    val bg = containerColor ?: if (isClaude) claudeGroupBg() else tokens.cardBg
    val surface = this
        .clip(resolvedShape)
        .background(bg)
    return when {
        isClaude -> surface.border(
            width = if (selected) 2.dp else 0.5.dp,
            color = if (selected) tokens.primary else claudeGroupBorder(),
            shape = resolvedShape
        )
        selected -> surface.border(2.dp, tokens.primary, resolvedShape)
        else -> surface.iosGlassRim(resolvedShape)
    }
}
