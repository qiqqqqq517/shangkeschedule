package com.shangkeschedule.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ============================================================================
// 柔绘主题（Soft Draw）样式层
//
// 设计语言（用户给的关键词 → 工程化落地）：
//   · 柔和晕染渐变     → 页面底/卡片底全部用多层低饱和径向+线性渐变叠色，不用纯色平面
//   · 虚化圆角         → 圆角阶梯整体放大（卡片 24 / hero 28 / 控件 16 / chip 12），
//                        并在描边内侧再叠一层羽化高光，让边缘"化"开而不是硬切
//   · 无锐利硬边缘     → 全站禁用 1dp 实色描边：改用羽化渐变环 + 扩散投影
//   · 低对比度柔和配色 → 色阶跨度压缩（正文 #4A4756 而非 #000，辅助 #8B8798），
//                        语义色统一走低饱和马卡龙档，避免任何高饱和冲击
//   · 通透薄涂质感     → 卡片底色 alpha 压在 0.72~0.86 的"薄涂"区间，底层晕染透上来
//   · 朦胧细腻肌理     → softTexture() 叠一层极淡噪点/细纹，模拟手绘纸面
//   · 漫射柔光         → 卡片左上角一枚大面积低 alpha 径向光斑（漫射光源）
//   · 干净留白         → 间距整体放宽一档（页边距 22 / 卡距 18 / 行高 56）
//   · 卡片式布局       → 沿用书卷的 inset grouped 结构，只换材质
//   · 柔和阴影         → 双层投影（近距离 2dp 紧影 + 远距离 12dp 散影），alpha 极低
//   · 软模糊投影       → softShadow() 用 blur 做真正的软边投影，而非硬边 elevation
//   · 流畅色彩过渡     → 渐变节点 4~5 个、色相跨度 ≤ 30°，过渡连续无折点
//   · 轻量手绘柔绘纹理 → 卡片右下角一枚手绘感的柔和弧线水印
//   · 现代极简 UI      → 组件元素数量不增加，只改材质与边缘处理
//   · 高可读性         → 正文对比度仍 ≥ 7:1（低对比指的是"界面元素之间"，
//                        不是"文字与底色之间"——文字对比度单独守 7:1 底线）
//   · 精致细节         → 圆角、光斑位置、投影偏移全部按统一光照模型（光源左上 45°）
//
// 与「书卷」的关系：功能位完全一致（页头 / 分组 / 行 / 卡片 / 弹窗 / 悬浮件），
// 只替换材质、圆角、配色与动效。与「通透」的关系：同样都是书卷的功能超集，
// 但通透走 Apple 系统色 + Liquid Glass，柔绘走低饱和晕染 + 薄涂柔光。
// ============================================================================

// --- 柔绘色板（浅色）：低饱和 + 暖冷平衡 -------------------------------------

/** 页面底：暖雾紫 `#F5F1F8`。原 `#F4F3F7` 与通透 systemGroupedBackground `#F2F2F7`
 * 亮度/色相几乎重合（肉眼不可辨两主题）；现沿色相向暖紫偏移半档——柔绘的
 * 「暖雾画布」与通透的「系统灰」一眼可分，亮度维持同一区间（不重做深浅关系）。 */
private val SoftPageBgLight = Color(0xFFF7F3F8)
/** 卡片底：纯白 `#FFFFFF`。原 `#FCFBFD` 只比页面底亮 1 阶，整页灰蒙蒙缺层次；
 * 纯白卡放在暖雾页底上，形成「纸卡浮在雾面」的明确分层（柔绘的软投影再托一层）。 */
private val SoftCardBgLight = Color(0xFFFFFFFF)
/** 浮起卡：`#FCFAFE`，比纯白卡再暖半档，保持三级阶梯（雾底 < 白卡 < 暖浮卡）。 */
private val SoftCardElevatedLight = Color(0xFFFFFDFF)
/** 输入底：`#F1EDF6`，与暖雾页底同族、比页底深半档（原 `#EFEDF4` 偏灰蓝）。 */
private val SoftInputBgLight = Color(0xFFEDE5F1)

/** 正文：不用纯黑。低对比设计里"黑"会在柔和底色上形成硬边。 */
private val SoftTextPrimaryLight = Color(0xFF332B3C)
/**
 * 正文次级色。原 `#8B8798` 在柔绘浅色底上仅 **3.16:1**，远低于 WCAG 2.2 AA 的 4.5:1
 * —— 说明文字、时间戳、字段提示在柔绘主题下弱到难以辨认。
 *
 * 现取 `#666370`（沿原色相向暗方向位移，保持低饱和的柔绘设计语言不变）。
 * 数值来自**运行时探针实测**（`desktopApp` 的 `ContrastProbeKt` 直接调 `appColorTokens()`），
 * 非静态估算：柔绘浅色在 pageBg / cardBg / cardBgElevated / inputBg / navBarBg
 * 五种底色上分别为 **5.30 / 5.68 / 5.41 / 5.05 / 5.41**，全部 ≥4.5。
 * 复验：`:desktopApp:run "-PpreviewMainClass=com.shangkeschedule.ContrastProbeKt"`
 */
private val SoftTextSecondaryLight = Color(0xFF685D71)

/** 主色：低饱和雾蓝紫。浅色档加深到 `#4F5A8C`，压白字 5.03（原 3.65 未达 AA）；
 * 深色档提亮到 `#A8B0E4`，压白字 6.32（原 4.40 未达 AA）。 */
private val SoftPrimaryLight = Color(0xFF73548F)
private val SoftPrimaryDeepLight = Color(0xFF604276)

/** 语义色：统一降到马卡龙档（饱和度 ~35%），互相之间饱和度一致。 */
private val SoftSuccessLight = Color(0xFF5C8A6B)
private val SoftInfoLight = Color(0xFF5F849D)
private val SoftWarningLight = Color(0xFFAE8261)
private val SoftAmberLight = Color(0xFF8F7C55)
// 压 12% 淡底实测 4.25→4.52（#B45353→#AD5050，WCAG AA）。
private val SoftDangerLight = Color(0xFFAD5050)
/**
 * 徽标底色（角标数字背景）。**与 `SoftDangerLight` 分开** —— 后者同时是
 * `error` / `danger` 的语义色，不应为了角标对比度而改动。
 * 角标是 `labelSmall` 真实文本，白字需 ≥4.5:1；`#CC8A8A` 仅 2.77:1，
 * 取同色相 `#9E6262` 后实测 4.80:1。
 */
private val SoftBadgeDangerLight = Color(0xFF9E6262)
private val SoftFavoriteLight = Color(0xFF9E6C81)

// --- 柔绘色板（深色）：同样的低饱和逻辑，亮度反向 -----------------------------

private val SoftPageBgDark = Color(0xFF211C26)
private val SoftCardBgDark = Color(0xFF2D2634)
private val SoftCardElevatedDark = Color(0xFF382F40)
private val SoftInputBgDark = Color(0xFF403648)
private val SoftTextPrimaryDark = Color(0xFFF0E9F4)
// 深色档在**输入底**（inputBg #37343F，比卡片亮一档）上仅 4.33:1，取 `#A29EAE` 提至约 4.66:1。
private val SoftTextSecondaryDark = Color(0xFFBCAEC6)

/**
 * 柔绘锁定的 M3 ColorScheme（浅色）。
 *
 * 与通透一样绕过 MaterialKolor 派生：柔绘的主色是固定的雾蓝紫，
 * 不允许 Expressive 的色相旋转把它推成绿色或棕色系。
 */
internal fun softLightColorScheme(): ColorScheme = lightColorScheme(
    primary = SoftPrimaryLight,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFECE2F3),
    onPrimaryContainer = SoftPrimaryDeepLight,
    secondary = Color(0xFF9A93B8),
    onSecondary = SoftTextPrimaryLight,
    secondaryContainer = Color(0x1F9A93B8),
    onSecondaryContainer = Color(0xFF4E4870),
    tertiary = SoftInfoLight,
    onTertiary = SoftTextPrimaryLight,
    tertiaryContainer = Color(0x1F7FA8C4),
    onTertiaryContainer = Color(0xFF2F4E63),
    error = SoftDangerLight,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0x1FCC8A8A),
    onErrorContainer = Color(0xFF6B3B3B)
)

/**
 * 柔绘锁定的 M3 ColorScheme（深色）。
 */
internal fun softDarkColorScheme(): ColorScheme = darkColorScheme(
    primary = Color(0xFFD1B2E7),
    onPrimary = Color(0xFF2D1C38),
    primaryContainer = Color(0xFF493854),
    onPrimaryContainer = Color(0xFFF0DFFF),
    secondary = Color(0xFFB3ACCF),
    onSecondary = Color(0xFF23252F),
    secondaryContainer = Color(0x3DB3ACCF),
    onSecondaryContainer = Color(0xFFE6E2F2),
    tertiary = Color(0xFF9CC0D8),
    onTertiary = Color(0xFF1E2A33),
    tertiaryContainer = Color(0x3D9CC0D8),
    onTertiaryContainer = Color(0xFFD7E8F2),
    error = Color(0xFFDDA0A0),
    onError = Color(0xFF2A1E1E),
    errorContainer = Color(0x3DDDA0A0),
    onErrorContainer = Color(0xFFF2DADA)
)

/**
 * 柔绘浅色 tokens。
 *
 * 结构色（页面/卡片/输入/分隔）全部走低饱和柔绘色阶；
 * 语义色的 soft 档统一 0x1F（12%）——低饱和主色配低 alpha 淡底，
 * 保证「淡底 + 深字」的对比度仍然充足而又不刺眼。
 */
internal fun softLightAppColorTokens(): AppColorTokens = AppColorTokens(
    pageBg = SoftPageBgLight,
    cardBg = SoftCardBgLight,
    cardBgElevated = SoftCardElevatedLight,
    inputBg = SoftInputBgLight,
    divider = Color(0x1F4A4756),               // 低对比分隔线：12% 正文色，不用实色
    // hairline 级：同一色调浓度减半（0x1F ≈ 0.12 → 0x0F ≈ 0.06）
    dividerSoft = Color(0x0F4A4756),
    textPrimary = SoftTextPrimaryLight,
    textSecondary = SoftTextSecondaryLight,
    textOnPrimary = Color(0xFFFFFFFF),
    primary = SoftPrimaryLight,
    primarySoft = Color(0x1F7C86C9),
    success = SoftSuccessLight,
    successSoft = Color(0x1F7BAE8C),
    info = SoftInfoLight,
    infoSoft = Color(0x1F7FA8C4),
    warning = SoftWarningLight,
    warningSoft = Color(0x1FD9A97E),
    amber = SoftAmberLight,
    amberSoft = Color(0x1FD8C089),
    danger = SoftDangerLight,
    dangerSoft = Color(0x1FCC8A8A),
    favorite = SoftFavoriteLight,
    favoriteSoft = Color(0x1FC98FA8),
    gradientStart = SoftPrimaryLight,
    gradientEnd = Color(0xFF9A93B8),
    navBarBg = Color(0xE6F7F5FA),              // 底栏：薄涂半透明，柔光透上来
    navSelectedBg = Color(0x1F7C86C9),
    badgeBg = SoftBadgeDangerLight,
    badgeFg = Color(0xFFFFFFFF),
    snackbarBg = Color(0xE63A3742),
    snackbarFg = Color(0xFFF4F3F7),
    // 柔绘阴影：比通透更淡（漫射柔光的代价就是投影几乎不可见）
    shadow = Color(0x0A4A4756),
    // M3 自带描边组件读这个角色：柔绘用 20% 正文色的极淡描边，
    // 取代 Material 基线 #79747E 的 1dp 硬灰线（「无锐利硬边缘」的最后一块补丁）
    outline = Color(0x334A4756),
    // outlineVariant（默认 Divider / 未聚焦 Outlined 描边）：比 outline 再淡一档
    outlineVariant = Color(0x144A4756)
)

/**
 * 柔绘深色 tokens。
 */
internal fun softDarkAppColorTokens(): AppColorTokens = run {
    val primary = Color(0xFFD1B2E7)
    AppColorTokens(
        pageBg = SoftPageBgDark,
        cardBg = SoftCardBgDark,
        cardBgElevated = SoftCardElevatedDark,
        inputBg = SoftInputBgDark,
        divider = Color(0x1FE8E5EE),
        dividerSoft = Color(0x0FE8E5EE),
        textPrimary = SoftTextPrimaryDark,
        textSecondary = SoftTextSecondaryDark,
        textOnPrimary = Color(0xFF2D1C38),
        primary = primary,
        primarySoft = Color(0xFF493854),
        success = Color(0xFF97C4A6),
        successSoft = Color(0x3D97C4A6),
        info = Color(0xFF9CC0D8),
        infoSoft = Color(0x3D9CC0D8),
        warning = Color(0xFFE0BB96),
        warningSoft = Color(0x3DE0BB96),
        amber = Color(0xFFE0CD9E),
        amberSoft = Color(0x3DE0CD9E),
        danger = Color(0xFFDDA0A0),
        dangerSoft = Color(0x3DDDA0A0),
        favorite = Color(0xFFDBAAC0),
        favoriteSoft = Color(0x3FDBAAC0),
        gradientStart = primary,
        gradientEnd = Color(0xFFB3ACCF),
        navBarBg = Color(0xE62A2830),
        navSelectedBg = Color(0xFF493854),
        badgeBg = Color(0xFFDDA0A0),
        badgeFg = Color(0xFF2A1E1E),
        snackbarBg = Color(0xF23A3742),
        snackbarFg = Color(0xFFE8E5EE),
        shadow = Color(0x1F000000),
        outline = Color(0x3DE8E5EE),
        outlineVariant = Color(0x17E8E5EE)
    )
}

/**
 * 按深浅模式取柔绘颜色 tokens。
 */
fun softAppColorTokens(isDark: Boolean): AppColorTokens =
    if (isDark) softDarkAppColorTokens() else softLightAppColorTokens()

// ============================================================================
// 柔绘形状 / 间距 / 字阶 tokens
//
// 圆角整体比通透放大一档：虚化圆角是柔绘的身份特征（24 / 28 / 16 / 12）。
// 间距走**全局统一网格**（批 1）：与书卷、通透逐项同值（16 / 24 / 16 / 56 / 52）。
// ⚠️ 横向页边距与行高的取值规则（对齐书卷 / 通透的既有约定，勿随意放大）：
//   · pageHorizontal = 20dp，与书卷、通透**完全一致** —— 用户明确要求「每个导航条
//     一样宽」，三套主题的行宽必须逐像素相同，横向内边距不能各自为政；
// ⚠️ **2026-09-26 批 1 更正（原注释已作废）**：此处原写「留白感由纵向 cardGap /
//   listGap / cardInner 承担，不靠抬高行高实现」，即柔绘靠**更大间距**表达宽松。
//   现三主题间距统一取值（cardGap 18→16 / listGap 26→24 / cardInner 18→16），
//   ⇒ 柔绘的宽松感改由**材质层**承担：更大圆角阶梯（24 / 28）+ 软模糊投影 +
//   羽化描边环 + 轻一档字重。这是「统骨架、留个性」的既定取舍，不要再靠调大
//   间距找回宽松感。
// 字阶比通透略轻（字重降一档），配合低对比配色更柔。
// ============================================================================

internal val softShapeTokens = AppShapeTokens(
    card = RoundedCornerShape(24.dp),
    sheetTop = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    chip = RoundedCornerShape(12.dp),
    chipSmall = RoundedCornerShape(10.dp),
    chipSmallRadius = 10.dp,
    menu = RoundedCornerShape(18.dp),
    capsule = RoundedCornerShape(50),
    fab = RoundedCornerShape(50),
    heroCard = RoundedCornerShape(28.dp),
    // 同心：28 - 14（hero 内 padding）= 14dp
    heroCardInner = RoundedCornerShape(14.dp),
    bubble = RoundedCornerShape(
        topStart = 8.dp,
        topEnd = 22.dp,
        bottomStart = 22.dp,
        bottomEnd = 22.dp
    )
)

internal val softSpacingTokens = AppSpacingTokens(
    pageHorizontal = 20.dp,
    // 批 1：18 → 16，与书卷 / 通透统一（宽松感改由圆角 + 软投影承担，见文件头注释）
    cardGap = 16.dp,
    // 批 1：26 → 24
    listGap = 24.dp,
    // 批 1：18 → 16
    cardInner = 16.dp,
    // 批 1：52 → 56，与统一网格一致
    rowMinHeight = 56.dp,
    // A1/P2：设置列表行高度独立成 token（柔绘与通透一致 52dp）
    settingsRowMinHeight = 52.dp,
    touchMin = 48.dp,
    // 批 1：46 → 44，与书卷 / 通透统一
    chipIcon = 44.dp,
    // 批 1：58 → 56，与书卷 / 通透统一
    fab = 56.dp,
    navBarHorizontal = 16.dp,
    navBarBottom = 4.dp,
    // 留白节奏（批 1 新增）
    pageTop = 12.dp,
    sectionGap = 28.dp,
    sectionTitleGap = 12.dp,
    contentBottom = 32.dp
)

internal val softTypeTokens = AppTypeTokens(
    bigNumber = 26.sp,
    hero = 30.sp,
    sectionTitle = 16.sp,
    timeLabel = 13.sp,
    badge = 11.sp,
    pageTitle = 30.sp,
    rowTitle = 16.sp,
    // A1/P2：设置项行标题独立成 token（柔绘与通透一致 16sp / SemiBold）
    settingsRowTitle = 16.sp,
    settingsRowTitleWeight = FontWeight.SemiBold,
    body = 16.sp,
    caption = 13.sp,
    hint = 11.sp,
    timeFeature = "tnum",
    // 字重语义（批 1 新增）：柔绘整体轻一档 —— 标题 Medium（而非 SemiBold）、
    // 正文 Normal、辅助 Medium。这是柔绘「低对比柔和」的既定身份，不做跨主题统一。
    titleWeight = FontWeight.Medium,
    bodyWeight = FontWeight.Normal,
    captionWeight = FontWeight.Medium,
    // 强调字重：与其余两主题同值 Bold（柔绘的「轻」由 titleWeight 承担，
    // 强调位仍需足够对比以保住层级，不随身份一并弱化）
    emphasisWeight = FontWeight.Bold
)

/** 柔绘图标尺寸 tokens（批 1 新增）：三档 16 / 20 / 24，与书卷 / 通透同值。 */
internal val softIconTokens = AppIconTokens(
    small = 16.dp,
    medium = 20.dp,
    large = 24.dp
)

/** 柔绘页头 tokens（批 1 新增）：21sp Medium + 轻字距，副标题 16sp。 */
internal val softPageHeaderTokens = AppPageHeaderTokens(
    titleSize = 30.sp,
    titleWeight = FontWeight.Medium,
    titleLetterSpacing = (-0.1).sp,
    subtitleSize = 15.sp,
    bottomGap = 20.dp
)

// A1/V2（v3.69.0）：顶栏玻璃材质 —— 柔绘更虚化（22dp）、底色更淡（0.58）、
// 字重降一档（Medium）与字距收紧（-0.1sp），配合低对比配色更柔。
// 取值与原先 `AppTopAppBar.kt` 的 isSoft 分支逐项一致，观感不变。
internal val softNavBarTokens = AppNavBarTokens(
    glassBlurRadius = 18.dp,
    glassTintAlpha = 0.82f,
    titleFontWeight = FontWeight.Medium,
    titleLetterSpacing = (-0.1).sp,
    bottomEdge = NavBarBottomEdge.FEATHERED
)

// ============================================================================
// A1/V2 第二批（v3.69.0）：参数型主题分支的显式赋值（规范 R2）
//
// 全部取「原先 isSoft 为真时的分支」——逐项与改前一致，观感零变化。
// ============================================================================

/** 分区标题：柔绘 13sp Medium + 松字距 0.05sp（低对比配色用字重而非色差建立层级）。 */
internal val softSectionHeaderTokens = AppSectionHeaderTokens(
    textSize = 13.sp,
    textWeight = FontWeight.Medium,
    letterSpacing = 0.05.sp
)

/** 底部毛玻璃面板：柔绘遮罩更浅 26% / 模糊更弱 14dp / 噪点 0.06 / 涂色更实 0.90。 */
internal val softBottomSheetTokens = AppBottomSheetTokens(
    scrimAlpha = 0.26f,
    blurRadius = 14.dp,
    noiseFactor = 0.06f,
    tintAlpha = 0.90f
)

/** 开关：柔绘轨道降饱和（success 72% / inputBg 78%）+ 羽化描边环。 */
internal val softSwitchTokens = AppSwitchTokens(
    trackAlpha = 0.72f,
    uncheckedAlpha = 0.78f,
    featherRim = true
)

/** 分段控件：柔绘容器底压淡一档（0.78）+ 软模糊投影羽化胶囊。 */
internal val softSegmentedTokens = AppSegmentedTokens(
    containerAlpha = 0.78f,
    pillStyle = SegmentedPillStyle.SOFT_FEATHER
)

/**
 * 课表网格高亮：柔绘今天列 0.28 / 当前节次 0.26 淡底，
 * 当前节次换虚化圆角薄涂块 + 内侧渐变竖条 + 羽化环。
 *
 * ⚠️ [useRoundedHighlight] 只作用于**当前节次**（时间轴）；表头「今天列」是通栏色块，
 * 不加圆角 —— 表头列紧邻、羽化环会在列缝留下竖向亮带。
 */
internal val softScheduleHighlightTokens = AppScheduleHighlightTokens(
    todayColumnAlpha = 0.28f,
    activeSectionAlpha = 0.26f,
    useRoundedHighlight = true,
    useInnerBar = true,
    featherRim = true
)

/** 悬浮胶囊：柔绘薄涂卡底 + 软模糊投影 + 柔光 + 羽化环；文字色回落语义色。 */
internal val softFloatingTokens = AppFloatingTokens(
    surface = FloatingSurfaceStyle.SOFT_FEATHER,
    contentFallbackToSemantic = true
)

/** 分组卡：柔绘薄涂卡 + 手绘肌理 + 10dp 软投影；无实色描边（高亮由薄涂底表达）。 */
internal val softGroupCardTokens = AppGroupCardTokens(
    style = GroupCardStyle.SOFT_TEXTURE,
    shadowElevation = 2.dp,
    highlightBorderWidth = 0.dp
)

/** 周次切换：柔绘走整屏换气，时长 2× 且必须线性（sin 单峰曲线外不再套缓动）。 */
internal val softWeekPagerTokens = AppWeekPagerTokens(
    sheen = WeekPagerSheen.BREATHE,
    durationScale = 2f,
    linearEasing = true
)

/** 课程块：柔绘软模糊投影 8dp + 羽化描边环，元信息分隔线减淡到 0.5dp / 10%。 */
internal val softCourseBlockTokens = AppCourseBlockTokens(
    shadow = CourseBlockShadow.SOFT_BLUR,
    border = CourseBlockBorder.NONE,
    palette = CourseBlockPalette.STRIP,
    stripStartPadding = 4.dp,
    featherRim = true,
    metaDividerThickness = 0.5.dp,
    metaDividerAlpha = 0.10f
)

// ============================================================================
// A1 / V3（v3.69.0）：设置页组件族合一后的柔绘参数
// 逐条取自原 SoftSettingCell / SoftSettingsGroup / SoftGroupLabel / SoftUserRow。
// cornerRadius 为 0.dp：SOFT_BLUR 材质统一取 appShapes().card，不需要独立半径。
// ============================================================================

internal val softSettingsRowTokens = AppSettingsRowTokens(
    dividerInset = 62.dp,
    dividerColor = SettingsDividerColor.DIVIDER_TOKEN,
    paddingHorizontal = 18.dp,
    paddingVertical = 10.dp,
    iconBoxSize = 30.dp,
    iconBoxRadius = 10.dp,
    iconMaterial = SettingsIconMaterial.SOFT_FEATHER,
    iconGap = 14.dp,
    titleSize = 16.sp,
    titleWeight = FontWeight.Normal,
    titleLetterSpacing = (-0.05).sp,
    detailSize = 14.sp,
    chevronSize = 15.dp,
    chevronAlpha = 0.5f,
    trailingSlot = SettingsTrailingSlot.FIXED_56X32
)

internal val softSettingsGroupTokens = AppSettingsGroupTokens(
    material = SettingsSurfaceMaterial.SOFT_BLUR,
    cornerRadius = 0.dp,
    glassRim = false,
    texture = false,
    elevation = 4.dp
)

internal val softSettingsLabelTokens = AppSettingsLabelTokens(
    fontSize = 13.sp,
    fontWeight = FontWeight.Medium,
    letterSpacing = 0.4.sp,
    uppercase = false,
    color = SettingsLabelColor.SECONDARY,
    startPadding = 6.dp
)

internal val softSettingsUserRowTokens = AppSettingsUserRowTokens(
    material = SettingsSurfaceMaterial.SOFT_BLUR,
    cornerRadius = 0.dp,
    elevation = 4.dp,
    paddingHorizontal = 18.dp,
    paddingVertical = 18.dp,
    avatarStyle = SettingsAvatarStyle.SOFT_GLOW_GRADIENT,
    avatarInitialColor = SettingsAvatarInitialColor.WHITE,
    avatarInitialWeight = FontWeight.SemiBold,
    nameSize = 17.sp,
    nameWeight = FontWeight.Medium,
    chevronSize = 15.dp,
    chevronAlpha = 0.5f
)

internal val softSettingsPageTokens = AppSettingsPageTokens(
    topBar = SettingsTopBar.NONE,
    centerContent = true
)

// ============================================================================
// 柔绘材质：晕染底 / 薄涂卡 / 羽化描边 / 软模糊投影 / 漫射光斑 / 手绘纹理
// ============================================================================

/**
 * 柔和晕染渐变：多层低饱和径向色团 + 一层线性过渡。
 *
 * 用 4 个色团（左上主色 / 右上冷色 / 左下暖色 / 右下辅助色）在同一画布上叠色，
 * 彼此 alpha 0.06~0.14、色相跨度 ≤ 30°，于是过渡连续、没有可见的"折点"，
 * 这就是"柔和晕染"与"普通渐变"的区别。
 */
@Composable
fun Modifier.softWash(
    intensity: Float = 1f,
    tint: Color = appColors().primary
): Modifier {
    val isDark = LocalIsDarkTheme.current
    val base = appColors().pageBg
    val k = intensity.coerceIn(0f, 1.5f)
    // 深色下晕染力度压到一半：暗底上叠色更容易"脏"
    val a = if (isDark) 0.5f * k else 1f * k
    return this.drawBehind {
        drawRect(color = base)
        // ① 左上主色晕团
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    tint.copy(alpha = 0.14f * a),
                    tint.copy(alpha = 0.05f * a),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.18f, size.height * 0.10f),
                radius = size.maxDimension * 0.72f
            )
        )
        // ② 右上冷色晕团
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    SoftInfoLight.copy(alpha = 0.10f * a),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.92f, size.height * 0.22f),
                radius = size.maxDimension * 0.60f
            )
        )
        // ③ 左下暖色晕团
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    SoftWarningLight.copy(alpha = 0.08f * a),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.08f, size.height * 0.88f),
                radius = size.maxDimension * 0.58f
            )
        )
        // ④ 底部辅助色晕团 + 线性兜底，保证整面都有极淡过渡（不留死白）
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color(0xFF9A93B8).copy(alpha = 0.05f * a),
                    Color.Transparent
                ),
                start = Offset(0f, size.height),
                end = Offset(size.width, 0f)
            )
        )
    }
}

/**
 * 薄涂卡片材质：不透明底 + 漫射柔光 + 羽化高光边 + 软模糊投影。
 *
 * 「薄涂」的工程含义：卡片不是"一块实色板"，而是"一层薄薄的颜料"——
 * 底色略透（底层晕染能感知到）、上沿有一层漫射光、边缘是羽化而非硬描边。
 */
@Composable
fun Modifier.softSurface(
    shape: Shape,
    containerColor: Color? = null,
    elevation: Dp = 4.dp,
    wash: Boolean = true
): Modifier {
    val tokens = appColors()
    val isDark = LocalIsDarkTheme.current
    val bg = containerColor ?: tokens.cardBg
    val shapeObj = shape
    return this
        .softShadow(shape = shapeObj, elevation = elevation)
        .clip(shapeObj)
        .background(bg)
        .then(if (wash) Modifier.softGlow(shapeObj) else Modifier)
        .softFeatherRim(shapeObj, isDark)
}

/**
 * 软模糊投影：一层低 alpha 的扩散影，边缘完全化开（软模糊投影 / 柔和阴影）。
 *
 * 性能修正：原实现叠**两层** [Modifier.shadow]（近距紧影 + 远距散影），
 * 卡片每帧要为两层各建一个模糊渲染层，是柔绘卡顿的次要来源之一。
 * 现合并为单层（alpha 略提以补偿），模糊渲染层减半，观感仍是漫射落影。
 * 另加主题门禁：非柔绘主题直接 no-op，避免跨主题误叠。
 */
@Composable
fun Modifier.softShadow(
    shape: Shape,
    elevation: Dp = 4.dp
): Modifier {
    if (!LocalIsSoftTheme.current) return this
    val tokens = appColors()
    val isDark = LocalIsDarkTheme.current
    val alpha = if (isDark) 0.10f else 0.055f
    return this.shadow(
        elevation = elevation,
        shape = shape,
        clip = false,
        ambientColor = tokens.shadow.copy(alpha = alpha),
        spotColor = tokens.shadow.copy(alpha = alpha)
    )
}

/**
 * 漫射柔光：卡片左上角一枚大面积低 alpha 径向光斑。
 *
 * 统一光照模型：光源固定在**左上 45°**，所有柔绘材质共用同一个入射方向，
 * 这样界面上每个组件的受光面一致，观感才"干净"而不是"乱"。
 *
 * 力度刻意压得很低（0.30 → 0.08 → 透明）：柔绘卡片底色本身已经接近白，
 * 白上加白光只会把薄涂的雾蓝紫色洗掉，反而抬高与其他元素的对比度。
 */
@Composable
fun Modifier.softGlow(shape: Shape): Modifier {
    if (!LocalIsSoftTheme.current) return this
    val highlightAlpha = if (LocalIsDarkTheme.current) 0.035f else 0.16f
    return this.drawBehind {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = highlightAlpha),
                    Color.White.copy(alpha = 0.04f),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.18f, -size.height * 0.12f),
                radius = size.maxDimension * 0.92f
            )
        )
    }
}

/**
 * 羽化描边环：替代 1dp 实色 border，做到"无锐利硬边缘"。
 *
 * 实现要点（这是一处曾经的实现缺陷，务必按此实现，不要再改回整面蒙白）：
 *   · 只在**形状轮廓上**画一圈描边（`drawOutline` + `Stroke`），而不是给整块
 *     面积叠一层白色 —— 整面叠白会把卡片的薄涂底色冲成纯白，既丢了柔绘的
 *     低饱和调性，又反而把元素之间的对比度抬高；
 *   · 描边本身用**上亮下透的垂直渐变**，加上内缩一层的第二道淡描边，
 *     形成由边缘向内衰减的过渡 —— 于是"边"是化开的，看不到一条等色硬线；
 *   · 最后用 `BlendMode.Screen` 只提亮不发灰，符合"漫射柔光打在上沿"的观感。
 */
@Composable
fun Modifier.softFeatherRim(shape: Shape, isDark: Boolean = LocalIsDarkTheme.current): Modifier {
    if (!LocalIsSoftTheme.current) return this
    val dir = LocalLayoutDirection.current
    // 上沿受光最强、下沿几乎无光：光照方向与 softGlow 的左上 45° 保持一致
    val topAlpha = if (isDark) 0.10f else 0.28f
    val bottomAlpha = if (isDark) 0.04f else 0.06f
    val sideAlpha = if (isDark) 0.06f else 0.18f
    return this.drawWithContent {
        drawContent()
        // Outline → Path（common 代码里 drawOutline 不可用，统一走 drawPath）
        fun outlinePath(o: Outline): Path = Path().apply { addOutline(o) }

        val outline = shape.createOutline(size, dir, this)
        val brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = topAlpha),
                Color.White.copy(alpha = sideAlpha),
                Color.White.copy(alpha = bottomAlpha)
            )
        )
        // 外层：贴边的一道细高光
        drawPath(
            path = outlinePath(outline),
            brush = brush,
            style = Stroke(width = 1.2.dp.toPx()),
            blendMode = BlendMode.Screen
        )
        // 内层：内缩 1.6dp 的宽描边，低 alpha —— 让高光向卡片内部衰减，边缘"化"开
        val inset = 1.6.dp.toPx()
        if (size.width > inset * 4 && size.height > inset * 4) {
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
                            Color.White.copy(alpha = topAlpha * 0.34f),
                            Color.White.copy(alpha = sideAlpha * 0.30f),
                            Color.Transparent
                        )
                    ),
                    style = Stroke(width = 2.2.dp.toPx()),
                    blendMode = BlendMode.Screen
                )
            }
        }
    }
}

/**
 * 轻量手绘柔绘纹理：卡片右下角一枚极淡的柔和弧线水印 + 细颗粒。
 *
 * 这是"轻量手绘"的克制实现——不是真的画图案，而是用两段低 alpha 圆弧
 * 暗示笔触，叠加 3% 的颗粒模拟纸面肌理。整体 alpha ≤ 0.05，只为"朦胧细腻肌理"，
 * 不参与任何信息表达，也不影响文字对比度。
 */
@Composable
fun Modifier.softTexture(shape: Shape): Modifier {
    if (!LocalIsSoftTheme.current) return this
    val isDark = LocalIsDarkTheme.current
    val strokeAlpha = if (isDark) 0.045f else 0.055f
    val dotAlpha = if (isDark) 0.020f else 0.030f
    val stroke = appColors().primary
    return this.drawWithCache {
        // 颗粒点阵预编译：把整片点阵一次性写进一条 Path，绘制时只需一次 drawPath。
        // 此前是逐像素 drawCircle（步长 7px：一张大卡每帧上千次绘制调用，多卡同屏即掉帧），
        // 这是柔绘卡顿的**主因**。改为单条 Path 后绘制调用降为 1 次；
        // drawWithCache 保证点阵只在尺寸变化时重建，滚动/重绘不再重复生成。
        // 步长 7 → 10px 进一步压低顶点量，3% alpha 下肉眼观感不变。
        val step = 10f
        val dots = Path()
        var y = 0f
        while (y <= size.height) {
            var x = ((y / step).toInt() % 2) * (step / 2f)
            while (x <= size.width) {
                dots.addOval(Rect(x - 0.9f, y - 0.9f, x + 0.9f, y + 0.9f))
                x += step
            }
            y += step
        }
        onDrawBehind {
            // ① 右下角两道手绘感弧线
            drawArc(
                color = stroke.copy(alpha = strokeAlpha),
                startAngle = 200f,
                sweepAngle = 130f,
                useCenter = false,
                topLeft = Offset(size.width * 0.42f, size.height * 0.30f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.78f, size.height * 1.05f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = size.height * 0.06f)
            )
            drawArc(
                color = stroke.copy(alpha = strokeAlpha * 0.7f),
                startAngle = 200f,
                sweepAngle = 120f,
                useCenter = false,
                topLeft = Offset(size.width * 0.56f, size.height * 0.48f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.66f, size.height * 0.92f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = size.height * 0.045f)
            )
            // ② 极淡颗粒：一次填充整片点阵 Path
            drawPath(path = dots, color = Color.White.copy(alpha = dotAlpha))
        }
    }
}

// ============================================================================
// 柔绘字体：与通透同源（系统无衬线），但字重整体降一档、字距再松一点
// ============================================================================

@Composable
fun softTypography(): Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 38.sp,
        letterSpacing = 0.2.sp
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 33.sp,
        letterSpacing = 0.18.sp
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.14.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 33.sp,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 21.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.1).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 17.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.15).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 17.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.15).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.05).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.05).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.05.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.05.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp
    )
)
