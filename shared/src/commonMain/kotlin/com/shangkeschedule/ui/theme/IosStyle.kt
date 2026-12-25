package com.shangkeschedule.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ============================================================================
// 通透主题（IOS · 钴蓝冰白 / 冷石墨）样式层
//
// 严格对齐定稿视觉重构规格：
// - 浅色：冷中性冰白 #F6F8FC、纯白卡 #FFFFFF、轨道 #EEF2F8、0.5dp hairline 分隔、主色钴蓝 #2558E0
// - 深色：冷石墨 #0A0D13 / #131722 / #1E2430、主色 #6393F8（textOnPrimary = #0A0D13）
// - 圆角：Hero 20dp / 抽屉 18dp / 卡片 14dp / 按钮与胶囊 10dp / 课表块 7dp
// - 材质：86% 轻毛玻璃停靠底栏 + 钴蓝渐变 Hero + 极轻冷灰环境阴影
// ============================================================================

private val IosLabelLight = Color(0xFF111827)
private val IosLabelDark = Color(0xFFEFF2F7)

// 冷中性冰白 / 深石墨基底（定稿）
private val IosGroupedBgLight = Color(0xFFF6F8FC)
private val IosSecondaryGroupedBgLight = Color(0xFFFFFFFF)

private val IosGroupedBgDark = Color(0xFF0A0D13)
private val IosSecondaryGroupedBgDark = Color(0xFF131722)
private val IosTertiaryGroupedBgDark = Color(0xFF1E2430)

// 填充色家族
private val IosFillLight = Color(0xFFEEF2F8)
private val IosFillDark = Color(0xFF1E2430)

// 分隔线（0.5dp hairline）
private val IosSeparatorLight = Color(0x14111827)
private val IosSeparatorDark = Color(0x13FFFFFF)
private val IosNavBarLight = Color(0xF2FFFFFF)

// --- 通透主题核心语义色（浅 / 深） ------------------------------------------

private val IosBlueLight = Color(0xFF2558E0)
private val IosHeroEndLight = Color(0xFF4B7DF0)
private val IosGreenLight = Color(0xFF1E6E46)
private val IosOrangeLight = Color(0xFFA85A00)
private val IosRedLight = Color(0xFFD13B34)
private val IosBadgeRedLight = Color(0xFFD13B34)
private val IosIndigoLight = Color(0xFF4B56C0)

private val IosBlueDark = Color(0xFF6393F8)
private val IosHeroStartDark = Color(0xFF2149B0)
private val IosHeroEndDark = Color(0xFF3567D4)
private val IosGreenDark = Color(0xFF6EE7B7)
private val IosRedDark = Color(0xFFE85D56)
private val IosBadgeRedDark = Color(0xFFC4302F)
private val IosIndigoDark = Color(0xFF8EA0F8)

/** 通透主题锁定的 M3 ColorScheme（浅色）。 */
internal fun iosLightColorScheme(): ColorScheme = lightColorScheme(
    primary = IosBlueLight,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE8EEFC),
    onPrimaryContainer = Color(0xFF1D3E72),
    secondary = IosIndigoLight,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEEF0FA),
    onSecondaryContainer = Color(0xFF252D6B),
    tertiary = IosGreenLight,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFEAF3EE),
    onTertiaryContainer = Color(0xFF1E4D36),
    error = IosRedLight,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFAEEEE),
    onErrorContainer = Color(0xFF78292E)
)

/** 通透主题锁定的 M3 ColorScheme（深色）。 */
internal fun iosDarkColorScheme(): ColorScheme = darkColorScheme(
    primary = IosBlueDark,
    onPrimary = Color(0xFF0A0D13),
    primaryContainer = Color(0xFF1A2844),
    onPrimaryContainer = Color(0xFFC8DCFF),
    secondary = IosIndigoDark,
    onSecondary = IosGroupedBgDark,
    secondaryContainer = Color(0xFF1E243B),
    onSecondaryContainer = Color(0xFFD5DCFF),
    tertiary = IosGreenDark,
    onTertiary = Color(0xFF0A0D13),
    tertiaryContainer = Color(0xFF182921),
    onTertiaryContainer = Color(0xFFA4D6BC),
    error = IosRedDark,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFF2E1B1D),
    onErrorContainer = Color(0xFFF0B6B9)
)

/** 通透浅色 tokens：冷中性冰白与钴蓝层级。 */
internal fun iosLightAppColorTokens(): AppColorTokens = AppColorTokens(
    pageBg = IosGroupedBgLight,
    cardBg = IosSecondaryGroupedBgLight,
    cardBgElevated = IosSecondaryGroupedBgLight,
    inputBg = IosFillLight,
    divider = IosSeparatorLight,
    dividerSoft = Color(0x0A111827),
    outline = Color(0xFF7D889B),
    outlineVariant = Color(0x21111827),
    textPrimary = IosLabelLight,
    textSecondary = Color(0xFF556070),
    textOnPrimary = Color(0xFFFFFFFF),
    primary = IosBlueLight,
    primarySoft = Color(0xFFE8EEFC),
    success = Color(0xFF1E4D36),
    successSoft = Color(0xFFEAF3EE),
    info = Color(0xFF1B4E54),
    infoSoft = Color(0xFFE9F4F5),
    warning = Color(0xFF763918),
    warningSoft = Color(0xFFFAF0E8),
    amber = Color(0xFF664B12),
    amberSoft = Color(0xFFF9F3E1),
    danger = IosRedLight,
    dangerSoft = Color(0xFFFAEEEE),
    favorite = Color(0xFF482E6E),
    favoriteSoft = Color(0xFFF2EEF8),
    gradientStart = IosBlueLight,
    gradientEnd = IosHeroEndLight,
    navBarBg = IosNavBarLight,
    navSelectedBg = Color(0x172558E0),
    badgeBg = IosBadgeRedLight,
    badgeFg = Color(0xFFFFFFFF),
    snackbarBg = Color(0xEB111827),
    snackbarFg = Color(0xFFFFFFFF),
    shadow = Color(0x0F111827)
)

/** 通透深色 tokens：冷石墨深色层级。 */
internal fun iosDarkAppColorTokens(): AppColorTokens = AppColorTokens(
    pageBg = IosGroupedBgDark,
    cardBg = IosSecondaryGroupedBgDark,
    cardBgElevated = IosTertiaryGroupedBgDark,
    inputBg = IosFillDark,
    divider = IosSeparatorDark,
    dividerSoft = Color(0x0CFFFFFF),
    outline = Color(0xFF5E687A),
    outlineVariant = Color(0x24FFFFFF),
    textPrimary = IosLabelDark,
    textSecondary = Color(0xFF929CAE),
    textOnPrimary = Color(0xFF0A0D13),
    primary = IosBlueDark,
    primarySoft = Color(0xFF1A2844),
    success = Color(0xFFA4D6BC),
    successSoft = Color(0xFF182921),
    info = Color(0xFFA2D6DC),
    infoSoft = Color(0xFF17292B),
    warning = Color(0xFFEDC4A8),
    warningSoft = Color(0xFF2E2017),
    amber = Color(0xFFEAD59E),
    amberSoft = Color(0xFF2B2516),
    danger = IosRedDark,
    dangerSoft = Color(0xFF2E1B1D),
    favorite = Color(0xFFCEBBEB),
    favoriteSoft = Color(0xFF241D30),
    gradientStart = IosHeroStartDark,
    gradientEnd = IosHeroEndDark,
    navBarBg = Color(0xDB12161E),
    navSelectedBg = Color(0x266393F8),
    badgeBg = IosBadgeRedDark,
    badgeFg = Color(0xFFFFFFFF),
    snackbarBg = Color(0xF21E2430),
    snackbarFg = Color(0xFFEFF2F7),
    shadow = Color(0x52000000)
)

fun iosAppColorTokens(isDark: Boolean): AppColorTokens =
    if (isDark) iosDarkAppColorTokens() else iosLightAppColorTokens()

/** 通透形状 tokens（定稿：Hero 20dp / 抽屉 18dp / 卡片 14dp / 按钮 10dp / 课表块 7dp）。 */
internal val iosShapeTokens = AppShapeTokens(
    card = RoundedCornerShape(14.dp),
    sheetTop = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
    chip = RoundedCornerShape(10.dp),
    chipSmall = RoundedCornerShape(7.dp),
    chipSmallRadius = 7.dp,
    menu = RoundedCornerShape(14.dp),
    capsule = RoundedCornerShape(50),
    fab = RoundedCornerShape(50),
    heroCard = RoundedCornerShape(20.dp),
    heroCardInner = RoundedCornerShape(10.dp),
    bubble = RoundedCornerShape(
        topStart = 4.dp,
        topEnd = 16.dp,
        bottomStart = 16.dp,
        bottomEnd = 16.dp
    )
)

internal val iosSpacingTokens = AppSpacingTokens(
    pageHorizontal = 20.dp,
    cardGap = 16.dp,
    listGap = 24.dp,
    cardInner = 16.dp,
    rowMinHeight = 56.dp,
    settingsRowMinHeight = 52.dp,
    touchMin = 48.dp,
    chipIcon = 44.dp,
    fab = 56.dp,
    navBarHorizontal = 16.dp,
    navBarBottom = 4.dp,
    pageTop = 12.dp,
    sectionGap = 28.dp,
    sectionTitleGap = 12.dp,
    contentBottom = 32.dp
)

internal val iosTypeTokens = AppTypeTokens(
    bigNumber = 28.sp,
    hero = 34.sp,
    sectionTitle = 17.sp,
    timeLabel = 13.sp,
    badge = 11.sp,
    pageTitle = 30.sp,
    rowTitle = 17.sp,
    settingsRowTitle = 17.sp,
    settingsRowTitleWeight = FontWeight.SemiBold,
    body = 17.sp,
    caption = 13.sp,
    hint = 11.sp,
    timeFeature = "tnum",
    titleWeight = FontWeight.SemiBold,
    bodyWeight = FontWeight.Normal,
    captionWeight = FontWeight.Medium,
    emphasisWeight = FontWeight.Bold
)

internal val iosIconTokens = AppIconTokens(
    small = 16.dp,
    medium = 20.dp,
    large = 24.dp
)

internal val iosPageHeaderTokens = AppPageHeaderTokens(
    titleSize = 30.sp,
    titleWeight = FontWeight.SemiBold,
    titleLetterSpacing = (-0.41).sp,
    subtitleSize = 15.sp,
    bottomGap = 16.dp
)

internal val iosNavBarTokens = AppNavBarTokens(
    glassBlurRadius = 18.dp,
    glassTintAlpha = 0.82f,
    titleFontWeight = FontWeight.SemiBold,
    titleLetterSpacing = (-0.41).sp,
    bottomEdge = NavBarBottomEdge.HAIRLINE
)

internal val iosSectionHeaderTokens = AppSectionHeaderTokens(
    textSize = 13.sp,
    textWeight = FontWeight.SemiBold,
    letterSpacing = (-0.08).sp
)

internal val iosBottomSheetTokens = AppBottomSheetTokens(
    scrimAlpha = null,
    blurRadius = 20.dp,
    noiseFactor = 0.12f,
    tintAlpha = 0.86f
)

internal val iosSwitchTokens = AppSwitchTokens(
    trackAlpha = 1f,
    uncheckedAlpha = 1f,
    featherRim = false
)

internal val iosSegmentedTokens = AppSegmentedTokens(
    containerAlpha = 1f,
    pillStyle = SegmentedPillStyle.ELEVATED
)

internal val iosScheduleHighlightTokens = AppScheduleHighlightTokens(
    todayColumnAlpha = 0.95f,
    activeSectionAlpha = 0.4f,
    useRoundedHighlight = false,
    useInnerBar = false,
    featherRim = false
)

internal val iosFloatingTokens = AppFloatingTokens(
    surface = FloatingSurfaceStyle.GLASS_UNDERLAY,
    contentFallbackToSemantic = false
)

internal val iosGroupCardTokens = AppGroupCardTokens(
    style = GroupCardStyle.GLASS_CARD,
    shadowElevation = 1.dp,
    highlightBorderWidth = 0.5.dp
)

internal val iosWeekPagerTokens = AppWeekPagerTokens(
    sheen = WeekPagerSheen.DIRECTIONAL,
    durationScale = 1f,
    linearEasing = false
)

/** 课程块：去除左侧 4dp 竖条，采用整块柔和填充 + 0.5dp 同色系细描边。 */
internal val iosCourseBlockTokens = AppCourseBlockTokens(
    shadow = CourseBlockShadow.NONE,
    border = CourseBlockBorder.SOLID_ALLOWED,
    palette = CourseBlockPalette.SOLID,
    stripStartPadding = 0.dp,
    featherRim = false,
    metaDividerThickness = 0.5.dp,
    metaDividerAlpha = 0.22f
)

internal val iosSettingsRowTokens = AppSettingsRowTokens(
    dividerInset = 58.dp,
    dividerColor = SettingsDividerColor.DIVIDER_TOKEN,
    paddingHorizontal = 16.dp,
    paddingVertical = 10.dp,
    iconBoxSize = 28.dp,
    iconBoxRadius = 7.dp,
    iconMaterial = SettingsIconMaterial.SOLID,
    iconGap = 14.dp,
    titleSize = 16.sp,
    titleWeight = FontWeight.Normal,
    titleLetterSpacing = (-0.41).sp,
    detailSize = 15.sp,
    chevronSize = 15.dp,
    chevronAlpha = 0.6f,
    trailingSlot = SettingsTrailingSlot.FIXED_56X32
)

internal val iosSettingsGroupTokens = AppSettingsGroupTokens(
    material = SettingsSurfaceMaterial.CARD,
    cornerRadius = 0.dp,
    glassRim = true,
    texture = false,
    elevation = 0.dp
)

internal val iosSettingsLabelTokens = AppSettingsLabelTokens(
    fontSize = 13.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 0.6.sp,
    uppercase = true,
    color = SettingsLabelColor.SECONDARY,
    startPadding = 4.dp
)

internal val iosSettingsUserRowTokens = AppSettingsUserRowTokens(
    material = SettingsSurfaceMaterial.CARD,
    cornerRadius = 0.dp,
    elevation = 0.dp,
    paddingHorizontal = 16.dp,
    paddingVertical = 18.dp,
    avatarStyle = SettingsAvatarStyle.SYSTEM_GRADIENT,
    avatarInitialColor = SettingsAvatarInitialColor.WHITE,
    avatarInitialWeight = FontWeight.Bold,
    nameSize = 18.sp,
    nameWeight = FontWeight.SemiBold,
    chevronSize = 15.dp,
    chevronAlpha = 0.6f
)

internal val iosSettingsPageTokens = AppSettingsPageTokens(
    topBar = SettingsTopBar.LEADING_LARGE,
    centerContent = true
)

@Composable
fun iosGroupBg(): Color = if (LocalIsDarkTheme.current) {
    IosSecondaryGroupedBgDark
} else {
    IosSecondaryGroupedBgLight
}

@Composable
fun iosUiSans(): FontFamily = FontFamily.Default

@Composable
fun iosDisplaySans(): FontFamily = FontFamily.Default

@Composable
fun iosTypography(): Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = iosDisplaySans(),
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 41.sp,
        letterSpacing = 0.37.sp
    ),
    displayMedium = TextStyle(
        fontFamily = iosDisplaySans(),
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = 0.36.sp
    ),
    displaySmall = TextStyle(
        fontFamily = iosDisplaySans(),
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.35.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = iosDisplaySans(),
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = iosUiSans(),
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.26).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = iosUiSans(),
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.41).sp
    ),
    titleLarge = TextStyle(
        fontFamily = iosUiSans(),
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.41).sp
    ),
    titleMedium = TextStyle(
        fontFamily = iosUiSans(),
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.32).sp
    ),
    titleSmall = TextStyle(
        fontFamily = iosUiSans(),
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.24).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = iosUiSans(),
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.41).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = iosUiSans(),
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.24).sp
    ),
    bodySmall = TextStyle(
        fontFamily = iosUiSans(),
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.08).sp
    ),
    labelLarge = TextStyle(
        fontFamily = iosUiSans(),
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.24).sp
    ),
    labelMedium = TextStyle(
        fontFamily = iosUiSans(),
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.08).sp
    ),
    labelSmall = TextStyle(
        fontFamily = iosUiSans(),
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.07.sp
    )
)
