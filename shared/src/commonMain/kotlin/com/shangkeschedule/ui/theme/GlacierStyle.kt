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
// 冰川主题（GLACIER）样式层
//
// - 浅色：冰川白蓝 #F4F7FB、纯白卡 #FFFFFF、冰雾槽 #EBF0F7、晴空蓝 #1A64F0 → #4B8CF8
// - 深色：深海曜石 #080C14 / #111827 / #1A2336、晴空蓝 #6EA4FF（textOnPrimary = #061224）
// - 圆角：Hero 22dp / 抽屉 20dp / 卡片 16dp / 按钮与胶囊 11dp / 课表块 8dp
// ============================================================================

private val GlacierLabelLight = Color(0xFF0F172A)
private val GlacierLabelDark = Color(0xFFF1F5F9)

private val GlacierGroupedBgLight = Color(0xFFF4F7FB)
private val GlacierSecondaryGroupedBgLight = Color(0xFFFFFFFF)

private val GlacierGroupedBgDark = Color(0xFF080C14)
private val GlacierSecondaryGroupedBgDark = Color(0xFF111827)
private val GlacierTertiaryGroupedBgDark = Color(0xFF1A2336)

private val GlacierFillLight = Color(0xFFEBF0F7)
private val GlacierFillDark = Color(0xFF1E293D)

private val GlacierSeparatorLight = Color(0x17111827)
private val GlacierSeparatorDark = Color(0x18FFFFFF)
private val GlacierNavBarLight = Color(0xF2FFFFFF)

private val GlacierBlueLight = Color(0xFF1A64F0)
private val GlacierHeroEndLight = Color(0xFF4B8CF8)
private val GlacierGreenLight = Color(0xFF154E3A)
private val GlacierRedLight = Color(0xFFCF353A)
private val GlacierBadgeRedLight = Color(0xFFCF353A)
private val GlacierIndigoLight = Color(0xFF253780)

private val GlacierBlueDark = Color(0xFF6EA4FF)
private val GlacierHeroStartDark = Color(0xFF1B45A8)
private val GlacierHeroEndDark = Color(0xFF2E64D8)
private val GlacierGreenDark = Color(0xFF9EDDC4)
private val GlacierRedDark = Color(0xFFE85D56)
private val GlacierBadgeRedDark = Color(0xFFC73838)
private val GlacierIndigoDark = Color(0xFFB8C7FA)
private val GlacierDarkOnPrimary = Color(0xFF061224)
private val GlacierDarkOnError = Color(0xFF28080A)
private val GlacierLightPrimarySoft = Color(0xFFE6EFFD)
private val GlacierDarkPrimarySoft = Color(0xFF162645)
private val GlacierLightTextSecondary = Color(0xFF4B586D)
private val GlacierDarkTextSecondary = Color(0xFF9AA8BC)
private val GlacierLightOutline = Color(0xFF758296)
private val GlacierDarkOutline = Color(0xFF606E82)
private val GlacierLightOutlineVariant = Color(0x22111827)
private val GlacierDarkOutlineVariant = Color(0x26FFFFFF)
private val GlacierLightDividerSoft = Color(0x0B111827)
private val GlacierDarkDividerSoft = Color(0x0EFFFFFF)
private val GlacierLightNavSelected = Color(0x1A1A64F0)
private val GlacierDarkNavSelected = Color(0x286EA4FF)
private val GlacierDarkNavBar = Color(0xE0111827)
private val GlacierLightSnackbarBg = Color(0xEB0F172A)
private val GlacierDarkSnackbarBg = Color(0xF21E293D)
private val GlacierLightShadow = Color(0x100F172A)
private val GlacierDarkShadow = Color(0x5A000000)
private val GlacierLightOnPrimaryContainer = Color(0xFF163C7A)
private val GlacierLightSecondaryContainer = Color(0xFFEAEFFE)
private val GlacierLightOnSecondaryContainer = Color(0xFF1E2B66)
private val GlacierLightSuccessSoft = Color(0xFFE6F4EE)
private val GlacierLightDangerSoft = Color(0xFFFCEBEC)
private val GlacierLightOnErrorContainer = Color(0xFF7B252E)
private val GlacierLightInfo = Color(0xFF124E57)
private val GlacierLightInfoSoft = Color(0xFFE4F5F7)
private val GlacierLightWarning = Color(0xFF7A3812)
private val GlacierLightWarningSoft = Color(0xFFFEF0E5)
private val GlacierLightAmber = Color(0xFF68490E)
private val GlacierLightAmberSoft = Color(0xFFFCF4DD)
private val GlacierLightFavorite = Color(0xFF492B7C)
private val GlacierLightFavoriteSoft = Color(0xFFF1ECFD)
private val GlacierDarkOnPrimaryContainer = Color(0xFFB3D1FF)
private val GlacierDarkSecondaryContainer = Color(0xFF1A213A)
private val GlacierDarkOnSecondaryContainer = Color(0xFFDCE4FF)
private val GlacierDarkSuccessSoft = Color(0xFF142A23)
private val GlacierDarkDangerSoft = Color(0xFF321A1D)
private val GlacierDarkOnErrorContainer = Color(0xFFF5B5BC)
private val GlacierDarkInfo = Color(0xFF9ADCE3)
private val GlacierDarkInfoSoft = Color(0xFF13292D)
private val GlacierDarkWarning = Color(0xFFF5C29B)
private val GlacierDarkWarningSoft = Color(0xFF312015)
private val GlacierDarkAmber = Color(0xFFF0D68F)
private val GlacierDarkAmberSoft = Color(0xFF2E2614)
private val GlacierDarkFavorite = Color(0xFFD2BFF9)
private val GlacierDarkFavoriteSoft = Color(0xFF251D36)

/** 冰川主题锁定的 M3 ColorScheme（浅色）。 */
internal fun glacierLightColorScheme(): ColorScheme = lightColorScheme(
    primary = GlacierBlueLight,
    onPrimary = Color.White,
    primaryContainer = GlacierLightPrimarySoft,
    onPrimaryContainer = GlacierLightOnPrimaryContainer,
    secondary = GlacierIndigoLight,
    onSecondary = Color.White,
    secondaryContainer = GlacierLightSecondaryContainer,
    onSecondaryContainer = GlacierLightOnSecondaryContainer,
    tertiary = GlacierGreenLight,
    onTertiary = Color.White,
    tertiaryContainer = GlacierLightSuccessSoft,
    onTertiaryContainer = GlacierGreenLight,
    error = GlacierRedLight,
    onError = Color.White,
    errorContainer = GlacierLightDangerSoft,
    onErrorContainer = GlacierLightOnErrorContainer
)

/** 冰川主题锁定的 M3 ColorScheme（深色）。 */
internal fun glacierDarkColorScheme(): ColorScheme = darkColorScheme(
    primary = GlacierBlueDark,
    onPrimary = GlacierDarkOnPrimary,
    primaryContainer = GlacierDarkPrimarySoft,
    onPrimaryContainer = GlacierDarkOnPrimaryContainer,
    secondary = GlacierIndigoDark,
    onSecondary = GlacierGroupedBgDark,
    secondaryContainer = GlacierDarkSecondaryContainer,
    onSecondaryContainer = GlacierDarkOnSecondaryContainer,
    tertiary = GlacierGreenDark,
    onTertiary = GlacierGroupedBgDark,
    tertiaryContainer = GlacierDarkSuccessSoft,
    onTertiaryContainer = GlacierGreenDark,
    error = GlacierRedDark,
    onError = GlacierDarkOnError,
    errorContainer = GlacierDarkDangerSoft,
    onErrorContainer = GlacierDarkOnErrorContainer
)

/** 冰川浅色 tokens。 */
internal fun glacierLightAppColorTokens(): AppColorTokens = AppColorTokens(
    pageBg = GlacierGroupedBgLight,
    cardBg = GlacierSecondaryGroupedBgLight,
    cardBgElevated = GlacierSecondaryGroupedBgLight,
    inputBg = GlacierFillLight,
    divider = GlacierSeparatorLight,
    dividerSoft = GlacierLightDividerSoft,
    outline = GlacierLightOutline,
    outlineVariant = GlacierLightOutlineVariant,
    textPrimary = GlacierLabelLight,
    textSecondary = GlacierLightTextSecondary,
    textOnPrimary = Color.White,
    primary = GlacierBlueLight,
    primarySoft = GlacierLightPrimarySoft,
    success = GlacierGreenLight,
    successSoft = GlacierLightSuccessSoft,
    info = GlacierLightInfo,
    infoSoft = GlacierLightInfoSoft,
    warning = GlacierLightWarning,
    warningSoft = GlacierLightWarningSoft,
    amber = GlacierLightAmber,
    amberSoft = GlacierLightAmberSoft,
    danger = GlacierRedLight,
    dangerSoft = GlacierLightDangerSoft,
    favorite = GlacierLightFavorite,
    favoriteSoft = GlacierLightFavoriteSoft,
    gradientStart = GlacierBlueLight,
    gradientEnd = GlacierHeroEndLight,
    navBarBg = GlacierNavBarLight,
    navSelectedBg = GlacierLightNavSelected,
    badgeBg = GlacierBadgeRedLight,
    badgeFg = Color.White,
    snackbarBg = GlacierLightSnackbarBg,
    snackbarFg = Color.White,
    shadow = GlacierLightShadow
)

/** 冰川深色 tokens。 */
internal fun glacierDarkAppColorTokens(): AppColorTokens = AppColorTokens(
    pageBg = GlacierGroupedBgDark,
    cardBg = GlacierSecondaryGroupedBgDark,
    cardBgElevated = GlacierTertiaryGroupedBgDark,
    inputBg = GlacierFillDark,
    divider = GlacierSeparatorDark,
    dividerSoft = GlacierDarkDividerSoft,
    outline = GlacierDarkOutline,
    outlineVariant = GlacierDarkOutlineVariant,
    textPrimary = GlacierLabelDark,
    textSecondary = GlacierDarkTextSecondary,
    textOnPrimary = GlacierDarkOnPrimary,
    primary = GlacierBlueDark,
    primarySoft = GlacierDarkPrimarySoft,
    success = GlacierGreenDark,
    successSoft = GlacierDarkSuccessSoft,
    info = GlacierDarkInfo,
    infoSoft = GlacierDarkInfoSoft,
    warning = GlacierDarkWarning,
    warningSoft = GlacierDarkWarningSoft,
    amber = GlacierDarkAmber,
    amberSoft = GlacierDarkAmberSoft,
    danger = GlacierRedDark,
    dangerSoft = GlacierDarkDangerSoft,
    favorite = GlacierDarkFavorite,
    favoriteSoft = GlacierDarkFavoriteSoft,
    gradientStart = GlacierHeroStartDark,
    gradientEnd = GlacierHeroEndDark,
    navBarBg = GlacierDarkNavBar,
    navSelectedBg = GlacierDarkNavSelected,
    badgeBg = GlacierBadgeRedDark,
    badgeFg = Color.White,
    snackbarBg = GlacierDarkSnackbarBg,
    snackbarFg = GlacierLabelDark,
    shadow = GlacierDarkShadow
)

fun glacierAppColorTokens(isDark: Boolean): AppColorTokens =
    if (isDark) glacierDarkAppColorTokens() else glacierLightAppColorTokens()

/** 冰川形状 tokens（Hero 22dp / 抽屉 20dp / 卡片 16dp / 按钮 11dp / 课表块 8dp）。 */
internal val glacierShapeTokens = AppShapeTokens(
    card = RoundedCornerShape(16.dp),
    sheetTop = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    chip = RoundedCornerShape(11.dp),
    chipSmall = RoundedCornerShape(8.dp),
    chipSmallRadius = 8.dp,
    menu = RoundedCornerShape(16.dp),
    capsule = RoundedCornerShape(50),
    fab = RoundedCornerShape(50),
    heroCard = RoundedCornerShape(22.dp),
    heroCardInner = RoundedCornerShape(10.dp),
    bubble = RoundedCornerShape(
        topStart = 4.dp,
        topEnd = 16.dp,
        bottomStart = 16.dp,
        bottomEnd = 16.dp
    )
)

internal val glacierSpacingTokens = AppSpacingTokens(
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

internal val glacierTypeTokens = AppTypeTokens(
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

internal val glacierIconTokens = AppIconTokens(
    small = 16.dp,
    medium = 20.dp,
    large = 24.dp
)

internal val glacierPageHeaderTokens = AppPageHeaderTokens(
    titleSize = 30.sp,
    titleWeight = FontWeight.SemiBold,
    titleLetterSpacing = (-0.41).sp,
    subtitleSize = 15.sp,
    bottomGap = 16.dp
)

internal val glacierNavBarTokens = AppNavBarTokens(
    glassBlurRadius = 18.dp,
    glassTintAlpha = 0.82f,
    titleFontWeight = FontWeight.SemiBold,
    titleLetterSpacing = (-0.41).sp,
    bottomEdge = NavBarBottomEdge.HAIRLINE
)

internal val glacierSectionHeaderTokens = AppSectionHeaderTokens(
    textSize = 13.sp,
    textWeight = FontWeight.SemiBold,
    letterSpacing = (-0.08).sp
)

internal val glacierBottomSheetTokens = AppBottomSheetTokens(
    scrimAlpha = null,
    blurRadius = 20.dp,
    noiseFactor = 0.12f,
    tintAlpha = 0.86f
)

internal val glacierSwitchTokens = AppSwitchTokens(
    trackAlpha = 1f,
    uncheckedAlpha = 1f,
    featherRim = false
)

internal val glacierSegmentedTokens = AppSegmentedTokens(
    containerAlpha = 1f,
    pillStyle = SegmentedPillStyle.ELEVATED
)

internal val glacierScheduleHighlightTokens = AppScheduleHighlightTokens(
    todayColumnAlpha = 0.95f,
    activeSectionAlpha = 0.4f,
    useRoundedHighlight = false,
    useInnerBar = false,
    featherRim = false
)

internal val glacierFloatingTokens = AppFloatingTokens(
    surface = FloatingSurfaceStyle.GLASS_UNDERLAY,
    contentFallbackToSemantic = false
)

internal val glacierGroupCardTokens = AppGroupCardTokens(
    style = GroupCardStyle.GLASS_CARD,
    shadowElevation = 1.dp,
    highlightBorderWidth = 0.5.dp
)

internal val glacierWeekPagerTokens = AppWeekPagerTokens(
    sheen = WeekPagerSheen.DIRECTIONAL,
    durationScale = 1f,
    linearEasing = false
)

/** 课程块：整块柔和填充 + 0.5dp 同色系细描边。 */
internal val glacierCourseBlockTokens = AppCourseBlockTokens(
    shadow = CourseBlockShadow.NONE,
    border = CourseBlockBorder.SOLID_ALLOWED,
    palette = CourseBlockPalette.SOLID,
    stripStartPadding = 0.dp,
    featherRim = false,
    metaDividerThickness = 0.5.dp,
    metaDividerAlpha = 0.22f
)

internal val glacierSettingsRowTokens = AppSettingsRowTokens(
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

internal val glacierSettingsGroupTokens = AppSettingsGroupTokens(
    material = SettingsSurfaceMaterial.CARD,
    cornerRadius = 0.dp,
    glassRim = true,
    texture = false,
    elevation = 0.dp
)

internal val glacierSettingsLabelTokens = AppSettingsLabelTokens(
    fontSize = 13.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 0.6.sp,
    uppercase = true,
    color = SettingsLabelColor.SECONDARY,
    startPadding = 4.dp
)

internal val glacierSettingsUserRowTokens = AppSettingsUserRowTokens(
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

internal val glacierSettingsPageTokens = AppSettingsPageTokens(
    topBar = SettingsTopBar.LEADING_LARGE,
    centerContent = true
)

@Composable
fun glacierGroupBg(): Color = if (LocalIsDarkTheme.current) {
    GlacierSecondaryGroupedBgDark
} else {
    GlacierSecondaryGroupedBgLight
}

@Composable
fun glacierUiSans(): FontFamily = FontFamily.Default

@Composable
fun glacierDisplaySans(): FontFamily = FontFamily.Default

@Composable
fun glacierTypography(): Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = glacierDisplaySans(),
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 41.sp,
        letterSpacing = 0.37.sp
    ),
    displayMedium = TextStyle(
        fontFamily = glacierDisplaySans(),
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = 0.36.sp
    ),
    displaySmall = TextStyle(
        fontFamily = glacierDisplaySans(),
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.35.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = glacierDisplaySans(),
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = glacierUiSans(),
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.26).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = glacierUiSans(),
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.41).sp
    ),
    titleLarge = TextStyle(
        fontFamily = glacierUiSans(),
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.41).sp
    ),
    titleMedium = TextStyle(
        fontFamily = glacierUiSans(),
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.32).sp
    ),
    titleSmall = TextStyle(
        fontFamily = glacierUiSans(),
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.24).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = glacierUiSans(),
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.41).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = glacierUiSans(),
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.24).sp
    ),
    bodySmall = TextStyle(
        fontFamily = glacierUiSans(),
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.08).sp
    ),
    labelLarge = TextStyle(
        fontFamily = glacierUiSans(),
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.24).sp
    ),
    labelMedium = TextStyle(
        fontFamily = glacierUiSans(),
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.08).sp
    ),
    labelSmall = TextStyle(
        fontFamily = glacierUiSans(),
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.07.sp
    )
)
