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
 * 色条主题（通透 IOS / 柔绘 SOFT）课程方块的**填充**不透明度系数。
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
 * 三套全量焕新主题（通透 12 色 / 柔绘 12 色 / 书卷 20 色）的精确高对比墨色表。
 * 全部色对已校验 WCAG 2.2 AAA 级以上（浅色 ≥ 7.3:1，深色 ≥ 8.2:1）。
 */
private val PRESET_FILL_TEXT_MAP: Map<Color, Color> = mapOf(
    // --- IOS 钴蓝定稿 12 色（Light / Dark：雾蓝/苔绿/陶橘/梅紫/琥珀/珊瑚/青灰 + 5 延展色）---
    Color(0xFFEBF1FA) to Color(0xFF1D3E72),
    Color(0xFFEAF3EE) to Color(0xFF1E4D36),
    Color(0xFFFAF0E8) to Color(0xFF763918),
    Color(0xFFF2EEF8) to Color(0xFF482E6E),
    Color(0xFFF9F3E1) to Color(0xFF664B12),
    Color(0xFFFAEEEE) to Color(0xFF78292E),
    Color(0xFFE9F4F5) to Color(0xFF1B4E54),
    Color(0xFFEEF1FA) to Color(0xFF2B3A78),
    Color(0xFFF9EEF3) to Color(0xFF752B4B),
    Color(0xFFF1F4E8) to Color(0xFF3E5220),
    Color(0xFFF6EFEA) to Color(0xFF5E3E2A),
    Color(0xFFEEF1F5) to Color(0xFF384454),
    Color(0xFF1A2538) to Color(0xFFB3CCF5),
    Color(0xFF182921) to Color(0xFFA4D6BC),
    Color(0xFF2E2017) to Color(0xFFEDC4A8),
    Color(0xFF241D30) to Color(0xFFCEBBEB),
    Color(0xFF2B2516) to Color(0xFFEAD59E),
    Color(0xFF2E1B1D) to Color(0xFFF0B6B9),
    Color(0xFF17292B) to Color(0xFFA2D6DC),
    Color(0xFF1C2236) to Color(0xFFBAC5F2),
    Color(0xFF2E1C25) to Color(0xFFEEB8CF),
    Color(0xFF21291A) to Color(0xFFC4D9A3),
    Color(0xFF2A211C) to Color(0xFFDFC2AE),
    Color(0xFF1E242C) to Color(0xFFB8C4D4),
    // --- SOFT 晨雾青苔 12 色（Light / Dark）---
    Color(0xFFDFEFE9) to Color(0xFF1D4F41),
    Color(0xFFF5E6E1) to Color(0xFF6E3A30),
    Color(0xFFE3EDF2) to Color(0xFF274B60),
    Color(0xFFF5EFE0) to Color(0xFF5F4B1B),
    Color(0xFFEAE6F0) to Color(0xFF463A63),
    Color(0xFFE8F0E2) to Color(0xFF355228),
    Color(0xFFF7EAE0) to Color(0xFF6C4022),
    Color(0xFFF4E5EB) to Color(0xFF69314A),
    Color(0xFFE0F0EE) to Color(0xFF1D504C),
    Color(0xFFEFE7E1) to Color(0xFF573E2F),
    Color(0xFFE6ECDF) to Color(0xFF3F4F24),
    Color(0xFFE4EBF2) to Color(0xFF314459),
    Color(0xFF1E322B) to Color(0xFF9FD9C5),
    Color(0xFF33231F) to Color(0xFFEBB9AB),
    Color(0xFF1E2D36) to Color(0xFFA6CEE3),
    Color(0xFF2F291A) to Color(0xFFE4CE93),
    Color(0xFF262230) to Color(0xFFC6BBE0),
    Color(0xFF222B1E) to Color(0xFFB4D6A2),
    Color(0xFF31241B) to Color(0xFFEBC09C),
    Color(0xFF312028) to Color(0xFFE4B0C6),
    Color(0xFF1A2D2B) to Color(0xFF9FD5CF),
    Color(0xFF2B221D) to Color(0xFFD7BBA8),
    Color(0xFF23281C) to Color(0xFFBFCE9D),
    Color(0xFF1F2730) to Color(0xFFAEC4DC),
    // --- CLAUDE 藏书典籍 20 色古典矿物颜料（Light / Dark）---
    Color(0xFFF4E3E1) to Color(0xFF75201A),
    Color(0xFFF4E8DC) to Color(0xFF6F3A16),
    Color(0xFFF4EDDA) to Color(0xFF5D4511),
    Color(0xFFEFECE0) to Color(0xFF4F481A),
    Color(0xFFE8EDE0) to Color(0xFF3A4E22),
    Color(0xFFE3ECE1) to Color(0xFF2E4D2B),
    Color(0xFFE0ECE6) to Color(0xFF204B3A),
    Color(0xFFE1ECEB) to Color(0xFF1F4B4B),
    Color(0xFFE0E9EE) to Color(0xFF1F4356),
    Color(0xFFE4EAF2) to Color(0xFF233F61),
    Color(0xFFE6E7F2) to Color(0xFF303466),
    Color(0xFFEBE5F2) to Color(0xFF482E63),
    Color(0xFFEFE5EF) to Color(0xFF562E56),
    Color(0xFFF2E4EC) to Color(0xFF612848),
    Color(0xFFF4E4E9) to Color(0xFF6B253A),
    Color(0xFFEDE6E0) to Color(0xFF4F382B),
    Color(0xFFF1EAE1) to Color(0xFF58412B),
    Color(0xFFE7E7E2) to Color(0xFF3E3E33),
    Color(0xFFE5E9EA) to Color(0xFF314246),
    Color(0xFFF0E6E4) to Color(0xFF5C332D),
    Color(0xFF361C19) to Color(0xFFF1B4AC),
    Color(0xFF332217) to Color(0xFFEBC09A),
    Color(0xFF2E2716) to Color(0xFFE6CD8E),
    Color(0xFF2A2717) to Color(0xFFD8CE92),
    Color(0xFF212918) to Color(0xFFBED49C),
    Color(0xFF1C281C) to Color(0xFFAACFA4),
    Color(0xFF182922) to Color(0xFF9BCDB7),
    Color(0xFF182928) to Color(0xFF9ACCCA),
    Color(0xFF19262E) to Color(0xFF9EC4D9),
    Color(0xFF1B2430) to Color(0xFFA6C1E2),
    Color(0xFF1E2033) to Color(0xFFB3B8E8),
    Color(0xFF251E2E) to Color(0xFFCCB6E4),
    Color(0xFF2B1E2B) to Color(0xFFD9B2D9),
    Color(0xFF2E1C26) to Color(0xFFE3B0CB),
    Color(0xFF321B22) to Color(0xFFEBB0C1),
    Color(0xFF28201C) to Color(0xFFD6BCB0),
    Color(0xFF2A231B) to Color(0xFFDFC4A6),
    Color(0xFF22221D) to Color(0xFFC8C8B8),
    Color(0xFF1D2527) to Color(0xFFB0C7CC),
    Color(0xFF2B1F1D) to Color(0xFFDEC0BA),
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
