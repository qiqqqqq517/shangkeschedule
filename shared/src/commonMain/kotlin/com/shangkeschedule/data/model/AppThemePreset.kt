package com.shangkeschedule.data.model

import androidx.compose.ui.graphics.Color
import com.shangkeschedule.data.model.schedule_style.BorderTypeProto
import com.shangkeschedule.data.model.schedule_style.ScheduleModeProto
import org.jetbrains.compose.resources.StringResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.theme_preset_claude
import shangkeschedule.shared.generated.resources.theme_preset_ios
import shangkeschedule.shared.generated.resources.theme_preset_soft

/**
 * App 主题预设：把全局配色种子色与课表视觉样式统一为一套主题。
 *
 * 当前保留三套主题（功能面**完全一致**，只换 UI 与动效）：
 * - [IOS]「通透」—— iOS 26 / Liquid Glass：Apple 系统色 + 玻璃材质 + 连续圆角。
 * - [SOFT]「柔绘」—— 柔绘风格：柔和晕染渐变 + 虚化圆角 + 薄涂质感 + 漫射柔光 +
 *   软模糊投影 + 低对比柔和配色。见 `ui/theme/SoftStyle.kt`。
 * - [CLAUDE]「书卷」—— Anthropic / Claude 设计系统：暖砂纸底 + 赤陶主色 + 衬线字体。
 *   **保持原样，不受其它主题改动影响。**
 *
 * 三套主题都参照「书卷」的功能位（页头 / 周次条 / 课程卡片流 / 明日预览 /
 * inset grouped 设置列表 / 弹窗 / 悬浮件）逐项对齐，位置与信息层级一致。
 *
 * 「经典」(ORIGINAL)、「云舒」(SLEEPY)、「利落」(TIMETABLE) 三套旧主题已删除；
 * 旧用户持久化的这些取值（含早期「通透」AIRY）在 [fromString] 里统一迁移，不会丢配置。
 */
enum class AppThemePreset(
    val value: String,
    val labelRes: StringResource,
    val seedColor: Color,
    val gridStyle: ScheduleGridStyle
) {
    IOS(
        value = "IOS",
        labelRes = Res.string.theme_preset_ios,
        seedColor = Color(0xFF2558E0),
        gridStyle = ScheduleGridStyle.IOS
    ),
    SOFT(
        value = "SOFT",
        labelRes = Res.string.theme_preset_soft,
        seedColor = Color(0xFF2B6B5A),
        gridStyle = ScheduleGridStyle.SOFT
    ),
    CLAUDE(
        value = "CLAUDE",
        labelRes = Res.string.theme_preset_claude,
        seedColor = Color(0xFF8E2B25),
        gridStyle = ClaudeGridStyle
    );

    companion object {
        /** 新装用户的默认主题：通透（iOS 26）。 */
        val default: AppThemePreset get() = IOS

        /**
         * 旧数据迁移：历史上存在过 ORIGINAL（经典）/ SLEEPY（云舒）/ TIMETABLE（利落）/
         * AIRY（早期通透）四个已删除取值，统一收敛到 [IOS]。
         */
        fun fromString(value: String?): AppThemePreset = when (value) {
            "ORIGINAL", "SLEEPY", "TIMETABLE", "AIRY" -> IOS
            else -> entries.find { it.value == value } ?: IOS
        }
    }
}

// --- CLAUDE（书卷 · 藏书典籍）主题专属课表样式 --------------------------------
// 20 色古典矿物颜料实底色池（浅色淡彩宣纸实底 / 深色古墨矿物暗底）。
// 所有配对墨色均在 CourseBlockColorUtil.PRESET_FILL_TEXT_MAP 中精确锁定，实测对比度 ≥ 7.6:1。
private val ClaudeGridStyle = ScheduleGridStyle(
    timeColumnWidthDp = 44f,
    dayHeaderHeightDp = 48f,
    sectionHeightDp = 76f,
    courseBlockCornerRadiusDp = 5f,
    courseBlockOuterPaddingDp = 1.5f,
    courseBlockInnerPaddingDp = 3f,
    courseBlockAlphaFloat = 1f,
    courseColorMaps = listOf(
        DualColor(light = Color(0xFFF4E3E1), dark = Color(0xFF361C19)), // 0 朱砂
        DualColor(light = Color(0xFFF4E8DC), dark = Color(0xFF332217)), // 1 赭石
        DualColor(light = Color(0xFFF4EDDA), dark = Color(0xFF2E2716)), // 2 藤黄
        DualColor(light = Color(0xFFEFECE0), dark = Color(0xFF2A2717)), // 3 秋香
        DualColor(light = Color(0xFFE8EDE0), dark = Color(0xFF212918)), // 4 苔绿
        DualColor(light = Color(0xFFE3ECE1), dark = Color(0xFF1C281C)), // 5 竹青
        DualColor(light = Color(0xFFE0ECE6), dark = Color(0xFF182922)), // 6 石绿
        DualColor(light = Color(0xFFE1ECEB), dark = Color(0xFF182928)), // 7 青瓷
        DualColor(light = Color(0xFFE0E9EE), dark = Color(0xFF19262E)), // 8 黛青
        DualColor(light = Color(0xFFE4EAF2), dark = Color(0xFF1B2430)), // 9 月蓝
        DualColor(light = Color(0xFFE6E7F2), dark = Color(0xFF1E2033)), // 10 群青
        DualColor(light = Color(0xFFEBE5F2), dark = Color(0xFF251E2E)), // 11 绛紫
        DualColor(light = Color(0xFFEFE5EF), dark = Color(0xFF2B1E2B)), // 12 紫菀
        DualColor(light = Color(0xFFF2E4EC), dark = Color(0xFF2E1C26)), // 13 藕荷
        DualColor(light = Color(0xFFF4E4E9), dark = Color(0xFF321B22)), // 14 绯红
        DualColor(light = Color(0xFFEDE6E0), dark = Color(0xFF28201C)), // 15 茶褐
        DualColor(light = Color(0xFFF1EAE1), dark = Color(0xFF2A231B)), // 16 驼色
        DualColor(light = Color(0xFFE7E7E2), dark = Color(0xFF22221D)), // 17 松烟
        DualColor(light = Color(0xFFE5E9EA), dark = Color(0xFF1D2527)), // 18 苍青
        DualColor(light = Color(0xFFF0E6E4), dark = Color(0xFF2B1F1D)), // 19 绛赭
    ),
    courseBlockFontScale = 1.12f,
    hideGridLines = false,
    hideSectionTime = false,
    hideDateUnderDay = false,
    showStartTime = false,
    hideLocation = false,
    hideTeacher = false,
    removeLocationAt = false,
    textAlignCenterHorizontal = false,
    textAlignCenterVertical = false,
    borderType = BorderTypeProto.BORDER_TYPE_SOLID,
    scheduleMode = ScheduleModeProto.SECTION_MODE,
    pageTextColorLong = null,
    courseTextColorLong = null,
    backgroundImagePath = null
)
