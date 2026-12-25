package com.shangkeschedule.data.model

import androidx.compose.ui.graphics.Color
import com.shangkeschedule.data.model.schedule_style.BorderTypeProto
import com.shangkeschedule.data.model.schedule_style.ScheduleModeProto
import org.jetbrains.compose.resources.StringResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.theme_preset_glacier
import shangkeschedule.shared.generated.resources.theme_preset_ink
import shangkeschedule.shared.generated.resources.theme_preset_mist

/**
 * App 主题预设：把全局配色种子色与课表视觉样式统一为一套主题。
 *
 * 当前保留三套主题（功能面完全一致，只换 UI 与动效）：
 * - [GLACIER]「冰川」—— 冰川白蓝页底 + 纯白卡 + 晴空蓝主色 + 清晰连续圆角。
 * - [MIST]「松雾」—— 温润奶油页底 + 松雾青翠主色 + 干花陶粉点缀 + 柔和漫射质感。
 * - [INK]「墨卷」—— 温润宣纸页底 + 朱砂主色 + 靛蓝次色 + 衬线排版。
 *
 * 三套主题共用同一套功能位（页头 / 周次条 / 课程卡片流 / 明日预览 /
 * 分组设置列表 / 弹窗 / 悬浮件），位置与信息层级完全一致。
 */
enum class AppThemePreset(
    val value: String,
    val labelRes: StringResource,
    val seedColor: Color,
    val gridStyle: ScheduleGridStyle
) {
    GLACIER(
        value = "GLACIER",
        labelRes = Res.string.theme_preset_glacier,
        seedColor = Color(0xFF1A64F0),
        gridStyle = ScheduleGridStyle.GLACIER
    ),
    MIST(
        value = "MIST",
        labelRes = Res.string.theme_preset_mist,
        seedColor = Color(0xFF236B5E),
        gridStyle = ScheduleGridStyle.MIST
    ),
    INK(
        value = "INK",
        labelRes = Res.string.theme_preset_ink,
        seedColor = Color(0xFFA33627),
        gridStyle = InkGridStyle
    );

    companion object {
        /** 新装用户的默认主题：冰川。 */
        val default: AppThemePreset get() = GLACIER

        /** 按持久化字符串还原预设，兼容历史版本枚举名与旧分享串；未知值回落默认主题。 */
        fun fromString(value: String?): AppThemePreset = when (value) {
            "GLACIER", "IOS", "ORIGINAL", "SLEEPY", "TIMETABLE", "AIRY" -> GLACIER
            "MIST", "SOFT" -> MIST
            "INK", "CLAUDE" -> INK
            else -> entries.find { it.value == value } ?: default
        }
    }
}

// --- INK（墨卷）主题专属课表样式 --------------------------------------------
// 20 色东方矿物宣纸色池（浅色淡彩宣纸实底 / 深色古墨矿物暗底）。
// 所有配对墨色均在 CourseBlockColorUtil.PRESET_FILL_TEXT_MAP 中精确锁定，WCAG AAA ≥ 7.7:1。
private val InkGridStyle = ScheduleGridStyle(
    timeColumnWidthDp = 44f,
    dayHeaderHeightDp = 48f,
    sectionHeightDp = 70f,
    courseBlockCornerRadiusDp = 6f,
    courseBlockOuterPaddingDp = 1.5f,
    courseBlockInnerPaddingDp = 3f,
    courseBlockAlphaFloat = 1f,
    courseColorMaps = listOf(
        DualColor(light = Color(0xFFF8E6E3), dark = Color(0xFF381A17)), // 0 朱砂
        DualColor(light = Color(0xFFF8ECDF), dark = Color(0xFF342115)), // 1 赭石
        DualColor(light = Color(0xFFF7F0DB), dark = Color(0xFF302714)), // 2 藤黄
        DualColor(light = Color(0xFFF2EFE0), dark = Color(0xFF2B2715)), // 3 秋香
        DualColor(light = Color(0xFFEAF0E1), dark = Color(0xFF212A17)), // 4 苔绿
        DualColor(light = Color(0xFFE4EFE2), dark = Color(0xFF1B2A1B)), // 5 竹青
        DualColor(light = Color(0xFFE1EFE9), dark = Color(0xFF172A22)), // 6 石绿
        DualColor(light = Color(0xFFE2F0EF), dark = Color(0xFF162A2A)), // 7 青瓷
        DualColor(light = Color(0xFFE2ECF3), dark = Color(0xFF182630)), // 8 黛青
        DualColor(light = Color(0xFFE6ECF6), dark = Color(0xFF1A2332)), // 9 月蓝
        DualColor(light = Color(0xFFE9EAF6), dark = Color(0xFF1E1F34)), // 10 群青
        DualColor(light = Color(0xFFEFE8F6), dark = Color(0xFF251D30)), // 11 绛紫
        DualColor(light = Color(0xFFF3E8F3), dark = Color(0xFF2C1D2C)), // 12 紫菀
        DualColor(light = Color(0xFFF6E7F0), dark = Color(0xFF2F1B27)), // 13 藕荷
        DualColor(light = Color(0xFFF8E7EC), dark = Color(0xFF331A22)), // 14 绯红
        DualColor(light = Color(0xFFF1EAE3), dark = Color(0xFF29201A)), // 15 茶褐
        DualColor(light = Color(0xFFF4EDE3), dark = Color(0xFF2B2219)), // 16 驼色
        DualColor(light = Color(0xFFECECE6), dark = Color(0xFF23231D)), // 17 松烟
        DualColor(light = Color(0xFFE8EEEF), dark = Color(0xFF1C2628)), // 18 苍青
        DualColor(light = Color(0xFFF4EAE7), dark = Color(0xFF2D1E1B)), // 19 绛赭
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
