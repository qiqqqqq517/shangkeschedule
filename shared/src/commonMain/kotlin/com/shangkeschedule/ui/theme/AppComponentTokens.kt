package com.shangkeschedule.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import com.shangkeschedule.data.model.AppThemePreset

// ============================================================================
// 全局 UI 优化批 1（v3.71.0）：图标尺寸与页头材质两组新 token
// 以及 A1 / V2 第二批（v3.69.0）：组件层参数型与结构型主题分支收口。
// 两组都是「组件只读 token，不得在组件层判断主题身份」。
// ============================================================================

/**
 * 图标尺寸 tokens：全站图标渲染尺寸收敛为三档。
 *
 * 背景：此前图标尺寸散落为 13 / 18 / 22 / 24dp 等多种非标值（同一语义的图标
 * 在不同页面大小不同），且未按网格取值。现统一为 small 16 / medium 20 / large 24，
 * 与 `touchMin = 48dp` 的最小触控区解耦（尺寸归尺寸，命中区归命中区）。
 */
data class AppIconTokens(
    /** 行内前置小图标、元信息图标。 */
    val small: Dp,
    /** 列表行主图标、顶栏操作图标。 */
    val medium: Dp,
    /** 页面级强调图标、空状态插图图标。 */
    val large: Dp
)

/** CompositionLocal：图标尺寸 tokens（默认 = 冰川）。 */
val LocalAppIconTokens = staticCompositionLocalOf { glacierIconTokens }

/** 组件层快捷访问图标尺寸 tokens。 */
@Composable
fun appIconSize(): AppIconTokens = LocalAppIconTokens.current

/** 按主题预设取图标尺寸 tokens。 */
fun appIconTokens(preset: AppThemePreset): AppIconTokens = when (preset) {
    AppThemePreset.INK -> inkIconTokens
    AppThemePreset.MIST -> mistIconTokens
    AppThemePreset.GLACIER -> glacierIconTokens
}

/**
 * 页面页头 tokens（[AppPageHeader]）：四个主页面统一页头后的参数差异。
 *
 * [titleSize] 三主题取值各自表达主题性格（墨卷 34sp / 松雾 30sp / 冰川 30sp）。
 */
data class AppPageHeaderTokens(
    val titleSize: TextUnit,
    val titleWeight: FontWeight,
    val titleLetterSpacing: TextUnit,
    val subtitleSize: TextUnit,
    /** 页头与其下方内容区的间距。 */
    val bottomGap: Dp
)

/** CompositionLocal：页头 tokens（默认 = 冰川）。 */
val LocalAppPageHeaderTokens = staticCompositionLocalOf { glacierPageHeaderTokens }

/** 组件层快捷访问页头 tokens。 */
@Composable
fun appPageHeader(): AppPageHeaderTokens = LocalAppPageHeaderTokens.current

/** 按主题预设取页头 tokens。 */
fun appPageHeaderTokens(preset: AppThemePreset): AppPageHeaderTokens = when (preset) {
    AppThemePreset.INK -> inkPageHeaderTokens
    AppThemePreset.MIST -> mistPageHeaderTokens
    AppThemePreset.GLACIER -> glacierPageHeaderTokens
}

/**
 * 顶栏材质 tokens：玻璃顶栏（`AppNavigationBar`）在松雾下的参数差异。
 */
data class AppNavBarTokens(
    val glassBlurRadius: Dp,
    val glassTintAlpha: Float,
    val titleFontWeight: FontWeight,
    val titleLetterSpacing: TextUnit,
    val bottomEdge: NavBarBottomEdge
)

/** 顶栏下缘形态：松雾为羽化渐变，其余为发丝线。 */
enum class NavBarBottomEdge {
    /** 羽化渐变：由极淡到透明，10dp 高。 */
    FEATHERED,

    /** 发丝线：0.5dp 高 + 分隔线色。 */
    HAIRLINE
}

/** CompositionLocal：顶栏材质 tokens（默认 = 冰川）。 */
val LocalAppNavBarTokens = staticCompositionLocalOf { glacierNavBarTokens }

/** 组件层快捷访问顶栏材质 tokens。 */
@Composable
fun appNavBar(): AppNavBarTokens = LocalAppNavBarTokens.current

/** 按主题预设取顶栏材质 tokens。 */
fun appNavBarTokens(preset: AppThemePreset): AppNavBarTokens = when (preset) {
    AppThemePreset.MIST -> mistNavBarTokens
    AppThemePreset.INK -> inkNavBarTokens
    AppThemePreset.GLACIER -> glacierNavBarTokens
}

/** CompositionLocal：当前是否松雾主题（供材质层做形态判定）。 */
val LocalIsMistTheme = staticCompositionLocalOf { false }

/**
 * 分区标题材质 tokens（[AppSectionHeader]）。
 */
data class AppSectionHeaderTokens(
    val textSize: TextUnit,
    val textWeight: FontWeight,
    val letterSpacing: TextUnit
)

/** CompositionLocal：分区标题材质 tokens（默认 = 冰川）。 */
val LocalAppSectionHeaderTokens = staticCompositionLocalOf { glacierSectionHeaderTokens }

/** 组件层快捷访问分区标题材质 tokens。 */
@Composable
fun appSectionHeader(): AppSectionHeaderTokens = LocalAppSectionHeaderTokens.current

/** 按主题预设取分区标题材质 tokens。 */
fun appSectionHeaderTokens(preset: AppThemePreset): AppSectionHeaderTokens = when (preset) {
    AppThemePreset.MIST -> mistSectionHeaderTokens
    AppThemePreset.INK -> inkSectionHeaderTokens
    AppThemePreset.GLACIER -> glacierSectionHeaderTokens
}

/**
 * 底部毛玻璃面板 tokens（[AppGlassBottomSheet]）：遮罩浓度、背板模糊、噪点、涂色 alpha。
 * [scrimAlpha] 为 null 表示交给 M3 默认值。
 */
data class AppBottomSheetTokens(
    val scrimAlpha: Float?,
    val blurRadius: Dp,
    val noiseFactor: Float,
    val tintAlpha: Float
)

/** CompositionLocal：底部面板材质 tokens（默认 = 冰川）。 */
val LocalAppBottomSheetTokens = staticCompositionLocalOf { glacierBottomSheetTokens }

/** 组件层快捷访问底部面板材质 tokens。 */
@Composable
fun appBottomSheet(): AppBottomSheetTokens = LocalAppBottomSheetTokens.current

/** 按主题预设取底部面板材质 tokens。 */
fun appBottomSheetTokens(preset: AppThemePreset): AppBottomSheetTokens = when (preset) {
    AppThemePreset.MIST -> mistBottomSheetTokens
    AppThemePreset.INK -> inkBottomSheetTokens
    AppThemePreset.GLACIER -> glacierBottomSheetTokens
}

/**
 * 开关 tokens（[AppSwitch]）：轨道 / 图标的选中与未选中色、外层圆角形态。
 */
data class AppSwitchTokens(
    val trackAlpha: Float,
    val uncheckedAlpha: Float,
    val featherRim: Boolean
)

/** CompositionLocal：开关 tokens（默认 = 冰川）。 */
val LocalAppSwitchTokens = staticCompositionLocalOf { glacierSwitchTokens }

/** 组件层快捷访问开关 tokens。 */
@Composable
fun appSwitch(): AppSwitchTokens = LocalAppSwitchTokens.current

/** 按主题预设取开关 tokens。 */
fun appSwitchTokens(preset: AppThemePreset): AppSwitchTokens = when (preset) {
    AppThemePreset.MIST -> mistSwitchTokens
    AppThemePreset.INK -> inkSwitchTokens
    AppThemePreset.GLACIER -> glacierSwitchTokens
}

/** 分段控件 tokens（[AppSegmentedControl]）：容器底 + 选中胶囊材质形态。 */
data class AppSegmentedTokens(
    val containerAlpha: Float,
    val pillStyle: SegmentedPillStyle
)

/** 分段控件选中胶囊的材质形态。 */
enum class SegmentedPillStyle {
    /** 松雾：软模糊投影 + 羽化描边环。 */
    SOFT_FEATHER,

    /** 冰川 / 墨卷：轻投影 + 圆形裁剪 + 卡底色。 */
    ELEVATED
}

/** CompositionLocal：分段控件 tokens（默认 = 冰川）。 */
val LocalAppSegmentedTokens = staticCompositionLocalOf { glacierSegmentedTokens }

/** 组件层快捷访问分段控件 tokens。 */
@Composable
fun appSegmented(): AppSegmentedTokens = LocalAppSegmentedTokens.current

/** 按主题预设取分段控件 tokens。 */
fun appSegmentedTokens(preset: AppThemePreset): AppSegmentedTokens = when (preset) {
    AppThemePreset.MIST -> mistSegmentedTokens
    AppThemePreset.INK -> inkSegmentedTokens
    AppThemePreset.GLACIER -> glacierSegmentedTokens
}

/**
 * 课表网格高亮 tokens：今天列 / 当前节次的淡底浓度、圆角块形态、内侧竖条开关。
 */
data class AppScheduleHighlightTokens(
    val todayColumnAlpha: Float,
    val activeSectionAlpha: Float,
    val useRoundedHighlight: Boolean,
    val useInnerBar: Boolean,
    val featherRim: Boolean
)

/** CompositionLocal：课表网格高亮 tokens（默认 = 冰川）。 */
val LocalAppScheduleHighlightTokens = staticCompositionLocalOf { glacierScheduleHighlightTokens }

/** 组件层快捷访问课表网格高亮 tokens。 */
@Composable
fun appScheduleHighlight(): AppScheduleHighlightTokens = LocalAppScheduleHighlightTokens.current

/** 按主题预设取课表网格高亮 tokens。 */
fun appScheduleHighlightTokens(preset: AppThemePreset): AppScheduleHighlightTokens = when (preset) {
    AppThemePreset.MIST -> mistScheduleHighlightTokens
    AppThemePreset.INK -> inkScheduleHighlightTokens
    AppThemePreset.GLACIER -> glacierScheduleHighlightTokens
}

/** 悬浮胶囊 tokens（[FloatingCourseBar] 等页内悬浮件）。 */
data class AppFloatingTokens(
    val surface: FloatingSurfaceStyle,
    val contentFallbackToSemantic: Boolean
)

/** 悬浮件表面语言。 */
enum class FloatingSurfaceStyle {
    /** 墨卷：不透明分组底 + 实色描边。 */
    OPAQUE_GROUPED,

    /** 松雾：薄涂卡底 + 软模糊投影 + 柔光 + 羽化环。 */
    SOFT_FEATHER,

    /** 冰川：本体透明，玻璃底由下垫 LiquidGlass 承担。 */
    GLASS_UNDERLAY
}

/** CompositionLocal：悬浮胶囊 tokens（默认 = 冰川）。 */
val LocalAppFloatingTokens = staticCompositionLocalOf { glacierFloatingTokens }

/** 组件层快捷访问悬浮胶囊 tokens。 */
@Composable
fun appFloating(): AppFloatingTokens = LocalAppFloatingTokens.current

/** 按主题预设取悬浮胶囊 tokens。 */
fun appFloatingTokens(preset: AppThemePreset): AppFloatingTokens = when (preset) {
    AppThemePreset.MIST -> mistFloatingTokens
    AppThemePreset.INK -> inkFloatingTokens
    AppThemePreset.GLACIER -> glacierFloatingTokens
}

/**
 * 分组卡 tokens。
 */
data class AppGroupCardTokens(
    val style: GroupCardStyle,
    val shadowElevation: Dp,
    val highlightBorderWidth: Dp
)

/** 分组卡表面语言。 */
enum class GroupCardStyle {
    /** 松雾：薄涂卡 + 软模糊投影 + 漫射柔光 + 羽化描边。 */
    SOFT_TEXTURE,

    /** 墨卷：宣纸分组底 + 收口圆角 + 实色细描边。 */
    PAPER_GROUPED,

    /** 冰川：白卡 + 玻璃高光内描边。 */
    GLASS_CARD
}

/** CompositionLocal：分组卡 tokens（默认 = 冰川）。 */
val LocalAppGroupCardTokens = staticCompositionLocalOf { glacierGroupCardTokens }

/** 组件层快捷访问分组卡 tokens。 */
@Composable
fun appGroupCard(): AppGroupCardTokens = LocalAppGroupCardTokens.current

/** 按主题预设取分组卡 tokens。 */
fun appGroupCardTokens(preset: AppThemePreset): AppGroupCardTokens = when (preset) {
    AppThemePreset.MIST -> mistGroupCardTokens
    AppThemePreset.INK -> inkGroupCardTokens
    AppThemePreset.GLACIER -> glacierGroupCardTokens
}

/**
 * 周次切换过渡 tokens。
 */
data class AppWeekPagerTokens(
    val sheen: WeekPagerSheen,
    val durationScale: Float,
    val linearEasing: Boolean
)

/** 周次切换的过渡形态。 */
enum class WeekPagerSheen {
    /** 整屏换气：无方向、无边界的明度起伏。 */
    BREATHE,

    /** 斜向扫光：收窄光带自左向右横扫。 */
    DIRECTIONAL
}

/** CompositionLocal：周次切换过渡 tokens（默认 = 冰川）。 */
val LocalAppWeekPagerTokens = staticCompositionLocalOf { glacierWeekPagerTokens }

/** 组件层快捷访问周次切换过渡 tokens。 */
@Composable
fun appWeekPager(): AppWeekPagerTokens = LocalAppWeekPagerTokens.current

/** 按主题预设取周次切换过渡 tokens。 */
fun appWeekPagerTokens(preset: AppThemePreset): AppWeekPagerTokens = when (preset) {
    AppThemePreset.MIST -> mistWeekPagerTokens
    AppThemePreset.INK -> inkWeekPagerTokens
    AppThemePreset.GLACIER -> glacierWeekPagerTokens
}

/**
 * 课程块装饰 tokens。
 */
data class AppCourseBlockTokens(
    val shadow: CourseBlockShadow,
    val border: CourseBlockBorder,
    val palette: CourseBlockPalette,
    val stripStartPadding: Dp,
    val featherRim: Boolean,
    val metaDividerThickness: Dp,
    val metaDividerAlpha: Float
)

/** 课程块投影语言。 */
enum class CourseBlockShadow {
    /** 松雾：软模糊投影。 */
    SOFT_BLUR,

    /** 冰川 / 墨卷：不加投影，靠材质与留白分层。 */
    NONE
}

/** 课程块描边策略。 */
enum class CourseBlockBorder {
    /** 允许实色 / 虚线描边（冰川 / 墨卷）。 */
    SOLID_ALLOWED,

    /** 禁止任何实色硬边描边（松雾）。 */
    NONE
}

/** 课程块取色口径。 */
enum class CourseBlockPalette {
    /** 淡底 + 左侧深色条。 */
    STRIP,

    /** 整块实色。 */
    SOLID
}

/** CompositionLocal：课程块装饰 tokens（默认 = 冰川）。 */
val LocalAppCourseBlockTokens = staticCompositionLocalOf { glacierCourseBlockTokens }

/** 组件层快捷访问课程块装饰 tokens。 */
@Composable
fun appCourseBlock(): AppCourseBlockTokens = LocalAppCourseBlockTokens.current

/** 按主题预设取课程块装饰 tokens。 */
fun appCourseBlockTokens(preset: AppThemePreset): AppCourseBlockTokens = when (preset) {
    AppThemePreset.MIST -> mistCourseBlockTokens
    AppThemePreset.INK -> inkCourseBlockTokens
    AppThemePreset.GLACIER -> glacierCourseBlockTokens
}
