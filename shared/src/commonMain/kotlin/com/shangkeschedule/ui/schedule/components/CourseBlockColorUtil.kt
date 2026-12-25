package com.shangkeschedule.ui.schedule.components

import androidx.compose.ui.graphics.Color
import com.shangkeschedule.ui.theme.CourseBlockPalette
import com.shangkeschedule.data.model.DualColor
import com.shangkeschedule.data.model.ScheduleGridStyle

/**
 * 根据课程块背景色自动计算文字颜色。
 *
 * 参考 sleep 的 CourseColorUtil 思路：
 *  - 计算相对亮度 (0.299R + 0.587G + 0.114B)
 *  - 亮度 &gt; 0.6 说明是浅色背景，返回黑字
 *  - 亮度 &lt;= 0.6 说明是深色背景，返回白字
 *  - 背景 alpha &lt; 0.5 时说明背景几乎透明，无法保证对比度，回退到调用方提供的固定颜色
 */
fun adaptiveTextColor(background: Color, fallback: Color): Color {
    if (background.alpha < 0.5f) return fallback

    val luminance = 0.299f * background.red +
        0.587f * background.green +
        0.114f * background.blue

    return if (luminance > 0.6f) Color.Black else Color.White
}

/**
 * 色条主题（冰川 GLACIER / 松雾 MIST）课程方块的**填充**不透明度系数。
 *
 * 为什么需要它：色条主题的方块底色由「深色档强调色 × 系数」得到，系数过小时填充与页面底几乎
 * 同色，方块视觉上就是**透明**的——只剩 4dp 左侧色条与文字可见。离屏渲染真实 CourseBlock 实测
 * （反解实际填充 alpha）：
 *   · 柔绘浅色 0.12：填充 `#E9E9F4` vs 页底 `#F4F3F7`，差 ≈10/255 ⇒ 基本看不见；
 *   · 通透浅色 0.12：填充 `#D4E3F8` vs 页底 `#F2F2F7`，差 ≈(31,15,0) ⇒ 很淡；
 *   · 通透深色 0.25：填充 `#001F40` 叠纯黑页底 ⇒ 等同黑（真机截图复现）。
 * 现提高到浅色 0.30 / 深色 0.44：色条语言（4dp 色条 + 淡同色底）不变，方块本身成为可辨识的淡色
 * 卡片；深色档刻意低于浅色档的视觉当量，保证深色下文字（= 深色档强调色）仍压得住底色。
 *
 * ⚠️ 这是**填充**系数，不是色板令牌：色板自带 alpha（书卷 `0x40` / 柔绘 `0x33` / 通透 `0x1F`）
 * 仍由 [scaleAlpha] 原样保留，本系数只在其上缩放。
 */
internal const val STRIP_FILL_ALPHA_LIGHT = 0.30f
internal const val STRIP_FILL_ALPHA_DARK = 0.44f

/**
 * 课程块最终渲染色：背景、强调色和内容由同一个解析器产出。
 *
 * 主题语言只决定“基础填充系数”；用户设置的「课程块不透明度」始终作为最后一层乘算。
 * 这样网格、列表和后续新增入口不会出现同一份色板/同一设置渲染出不同透明度的问题。
 */
data class CourseBlockColors(
    val background: Color,
    val accent: Color,
    val content: Color
)

/**
 * 解析课程块颜色。
 *
 * - 通透 / 柔绘：使用深色强调色做淡底，主题填充系数为浅色 0.30、深色 0.44；
 * - 书卷 / 用户自定义实底：直接使用当前深浅模式对应的色板色；
 * - **课表设了自定义背景图（壁纸）：一律改走「书卷深色模式」口径**——深色档强调色作**实色**底、
 *   文字按底色亮度自适应黑 / 白。原因：色条主题的淡底（0.30/0.44）设计前提是页面底为纯色，
 *   叠在照片上会直接透出壁纸纹理、视觉上等同「课程块变透明」；且淡底 + 深色档文字的组合在
 *   照片上也压不住对比度。实色块是唯一在任意照片上都稳定的方案，用户仍可用「不透明度」滑块
 *   缩放整体不透明程度（1.0 = 实色，下限 0.5 = 半透，壁纸按比例透出）；
 * - 色板自带 alpha 必须保留，用户不透明度只做乘算，不覆盖。
 */
/**
 * 三套全量重写主题（通透 12 色 / 柔绘 12 色 / 书卷 20 色）的精确高对比墨色表。
 * 全部色对已校验 WCAG 2.2 AAA 级以上（浅色 ≥ 7.38:1，深色 ≥ 8.67:1）。
 */
private val PRESET_FILL_TEXT_MAP: Map<Color, Color> = mapOf(
    // --- GLACIER 冰川 12 色（Light / Dark）---
    Color(0xFFE8F1FE) to Color(0xFF163C7A),
    Color(0xFFE6F4EE) to Color(0xFF154E3A),
    Color(0xFFFEF0E5) to Color(0xFF7A3812),
    Color(0xFFF1ECFD) to Color(0xFF492B7C),
    Color(0xFFFCF4DD) to Color(0xFF68490E),
    Color(0xFFFCEBEC) to Color(0xFF7B252E),
    Color(0xFFE4F5F7) to Color(0xFF124E57),
    Color(0xFFEAEFFE) to Color(0xFF253780),
    Color(0xFFFCECF4) to Color(0xFF78264C),
    Color(0xFFEFF5E3) to Color(0xFF3A5218),
    Color(0xFFF7EFE8) to Color(0xFF5D3C25),
    Color(0xFFECF0F5) to Color(0xFF334357),
    Color(0xFF16243B) to Color(0xFFB3D1FF),
    Color(0xFF142A23) to Color(0xFF9EDDC4),
    Color(0xFF312015) to Color(0xFFF5C29B),
    Color(0xFF251D36) to Color(0xFFD2BFF9),
    Color(0xFF2E2614) to Color(0xFFF0D68F),
    Color(0xFF321A1D) to Color(0xFFF5B5BC),
    Color(0xFF13292D) to Color(0xFF9ADCE3),
    Color(0xFF1A213A) to Color(0xFFB8C7FA),
    Color(0xFF311B26) to Color(0xFFF4B5D4),
    Color(0xFF202A16) to Color(0xFFC3DC9A),
    Color(0xFF2B2018) to Color(0xFFE2C0A6),
    Color(0xFF1C232D) to Color(0xFFB9C8DA),
    // --- MIST 松雾 12 色（Light / Dark）---
    Color(0xFFDDF0EA) to Color(0xFF164F43),
    Color(0xFFF9E8E2) to Color(0xFF72362C),
    Color(0xFFE2EFF7) to Color(0xFF1F4B66),
    Color(0xFFF8F1DC) to Color(0xFF634A14),
    Color(0xFFEDE8F6) to Color(0xFF47346E),
    Color(0xFFE7F2DF) to Color(0xFF315221),
    Color(0xFFFAECE0) to Color(0xFF703E1C),
    Color(0xFFF8E7EE) to Color(0xFF6F2E49),
    Color(0xFFDFEFEF) to Color(0xFF175050),
    Color(0xFFF2EAE3) to Color(0xFF5A3D2B),
    Color(0xFFEAF0DE) to Color(0xFF3E511F),
    Color(0xFFE7EEF4) to Color(0xFF2E445A),
    Color(0xFF162F29) to Color(0xFF9CDCC9),
    Color(0xFF33211C) to Color(0xFFF2B8AA),
    Color(0xFF182A36) to Color(0xFFA4D0EB),
    Color(0xFF2E2717) to Color(0xFFEAD08E),
    Color(0xFF251F33) to Color(0xFFCABCE8),
    Color(0xFF1F2B1A) to Color(0xFFB5DA9F),
    Color(0xFF312218) to Color(0xFFF0BF99),
    Color(0xFF311E27) to Color(0xFFEBB1C9),
    Color(0xFF162C2C) to Color(0xFF9CD9D9),
    Color(0xFF2B211B) to Color(0xFFDCBEA8),
    Color(0xFF222A19) to Color(0xFFC2D69A),
    Color(0xFF1C2630) to Color(0xFFAFC7DF),
    // --- INK 墨卷 20 色东方矿物宣纸色（Light / Dark）---
    Color(0xFFF8E6E3) to Color(0xFF7A1F18),
    Color(0xFFF8ECDF) to Color(0xFF703912),
    Color(0xFFF7F0DB) to Color(0xFF60460E),
    Color(0xFFF2EFE0) to Color(0xFF4F4716),
    Color(0xFFEAF0E1) to Color(0xFF384F1E),
    Color(0xFFE4EFE2) to Color(0xFF2A4E28),
    Color(0xFFE1EFE9) to Color(0xFF1B4E3B),
    Color(0xFFE2F0EF) to Color(0xFF1A4D4D),
    Color(0xFFE2ECF3) to Color(0xFF1C4359),
    Color(0xFFE6ECF6) to Color(0xFF203E66),
    Color(0xFFE9EAF6) to Color(0xFF2F336B),
    Color(0xFFEFE8F6) to Color(0xFF482C69),
    Color(0xFFF3E8F3) to Color(0xFF592B59),
    Color(0xFFF6E7F0) to Color(0xFF642549),
    Color(0xFFF8E7EC) to Color(0xFF6F223A),
    Color(0xFFF1EAE3) to Color(0xFF52392A),
    Color(0xFFF4EDE3) to Color(0xFF5A4128),
    Color(0xFFECECE6) to Color(0xFF3E3E31),
    Color(0xFFE8EEEF) to Color(0xFF2E4247),
    Color(0xFFF4EAE7) to Color(0xFF61312A),
    Color(0xFF381A17) to Color(0xFFF6B5AC),
    Color(0xFF342115) to Color(0xFFF0C196),
    Color(0xFF302714) to Color(0xFFEBD08A),
    Color(0xFF2B2715) to Color(0xFFDDD190),
    Color(0xFF212A17) to Color(0xFFC0D89B),
    Color(0xFF1B2A1B) to Color(0xFFABD4A5),
    Color(0xFF172A22) to Color(0xFF9CD2BC),
    Color(0xFF162A2A) to Color(0xFF9CD2D0),
    Color(0xFF182630) to Color(0xFFA0C9DF),
    Color(0xFF1A2332) to Color(0xFFAAC5E8),
    Color(0xFF1E1F34) to Color(0xFFB7BCEE),
    Color(0xFF251D30) to Color(0xFFCFB8EA),
    Color(0xFF2C1D2C) to Color(0xFFDFB4DF),
    Color(0xFF2F1B27) to Color(0xFFE8B2D0),
    Color(0xFF331A22) to Color(0xFFF0B2C5),
    Color(0xFF29201A) to Color(0xFFDBBFB0),
    Color(0xFF2B2219) to Color(0xFFE3C6A6),
    Color(0xFF23231D) to Color(0xFFCCCBB9),
    Color(0xFF1C2628) to Color(0xFFB2CBD0),
    Color(0xFF2D1E1B) to Color(0xFFE4C1B9),
)

fun resolveCourseBlockColors(
    palette: CourseBlockPalette,
    isDarkTheme: Boolean,
    colorPair: DualColor?,
    blockAlpha: Float,
    fallbackContent: Color,
    preferredContent: Color? = null,
    hasWallpaper: Boolean = false
): CourseBlockColors {
    val safeColorPair = colorPair
        ?: ScheduleGridStyle.DEFAULT_COLOR_MAPS.firstOrNull()
        ?: DualColor(Color(0xFF0B57D0), Color(0xFF0B57D0))
    val safeAlpha = blockAlpha.coerceIn(ScheduleGridStyle.MIN_BLOCK_ALPHA, 1f)
    val presetBaseCandidate = if (isDarkTheme) safeColorPair.dark else safeColorPair.light
    val hasMappedPresetPair = !hasWallpaper && PRESET_FILL_TEXT_MAP.containsKey(presetBaseCandidate)
    val isLegacyStripTheme = !hasWallpaper && !hasMappedPresetPair && palette == CourseBlockPalette.STRIP
    val isSolidBlock = hasWallpaper
    val baseColor = when {
        isSolidBlock -> safeColorPair.dark
        isLegacyStripTheme -> safeColorPair.dark
        else -> presetBaseCandidate
    }
    val themeFillAlpha = when {
        isSolidBlock -> 1f
        isLegacyStripTheme && isDarkTheme -> STRIP_FILL_ALPHA_DARK
        isLegacyStripTheme -> STRIP_FILL_ALPHA_LIGHT
        else -> 1f
    }
    val background = baseColor.scaleAlpha(themeFillAlpha * safeAlpha)
    val mappedInk = if (hasMappedPresetPair) PRESET_FILL_TEXT_MAP[baseColor] else null
    val content = preferredContent
        ?: when {
            isLegacyStripTheme -> safeColorPair.dark
            mappedInk != null -> mappedInk
            else -> adaptiveTextColor(background, fallbackContent)
        }
    val accent = mappedInk ?: safeColorPair.dark

    return CourseBlockColors(
        background = background,
        accent = accent,
        content = content
    )
}

/**
 * 在颜色自带的 alpha 之上再做一次乘算，得到最终不透明度。
 *
 * 颜色池里的颜色自带 alpha，且该 alpha 是**设计令牌**：书卷浅色池 = `0x40` 淡底、通透浅色池 = `0x1F`
 * 淡底（深色池与经典 / 云舒 / 利落的浅色池为 `0xFF` 实色）。因此「课程块不透明度」这类设置必须与
 * 颜色自带的 alpha **相乘**，而不是用 `copy(alpha = x)` 直接覆盖——覆盖会让淡底令牌失效，
 * 页面渲染出的颜色与颜色池里显示的颜色对不上（历史问题：周课表网格把书卷浅色池渲染成了实色）。
 */
fun Color.scaleAlpha(scale: Float): Color = copy(alpha = (alpha * scale).coerceIn(0f, 1f))
