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
// 松雾主题（MIST）样式层
//
// - 浅色：温润奶油底 #F7F5EE + 奶白卡 #FFFEFA + 松雾青翠主色 #236B5E + 干花陶粉 #B06154
// - 深色：深林暗苔 #101714 / #18231E / #213029 + 浅翠青 #7AD0BC（textOnPrimary = #0B201A）
// - 圆角：有机阶梯 Hero 24dp / 抽屉 26dp / 卡片 20dp / 控件 14dp / 课表块 12dp
// ============================================================================

private val MistPageBgLight = Color(0xFFF7F5EE)
private val MistCardBgLight = Color(0xFFFFFEFA)
private val MistCardElevatedLight = Color(0xFFFFFFFF)
private val MistInputBgLight = Color(0xFFECE8DC)

private val MistTextPrimaryLight = Color(0xFF1D2C28)
private val MistTextSecondaryLight = Color(0xFF4D5E58)

private val MistPrimaryLight = Color(0xFF236B5E)
private val MistPrimaryDeepLight = Color(0xFF164F43)
internal val MistSecondaryLight = Color(0xFFB06154)

private val MistSuccessLight = Color(0xFF1F5E41)
internal val MistInfoLight = Color(0xFF1F4B66)
private val MistWarningLight = Color(0xFF703E1C)
private val MistAmberLight = Color(0xFF634A14)
private val MistDangerLight = Color(0xFFA84B42)
private val MistBadgeDangerLight = Color(0xFFA84B42)
private val MistFavoriteLight = Color(0xFF6F2E49)

private val MistPageBgDark = Color(0xFF101714)
private val MistCardBgDark = Color(0xFF18231E)
private val MistCardElevatedDark = Color(0xFF213029)
private val MistInputBgDark = Color(0xFF293B32)
private val MistTextPrimaryDark = Color(0xFFEDF4F0)
private val MistTextSecondaryDark = Color(0xFFA6BAB0)

private val MistPrimaryDark = Color(0xFF7AD0BC)
internal val MistSecondaryDark = Color(0xFFE6A698)
private val MistDarkOnPrimary = Color(0xFF0B201A)
private val MistLightPrimarySoft = Color(0xFFDDF0EA)
private val MistDarkPrimarySoft = Color(0xFF1E3830)
private val MistLightHeroEnd = Color(0xFF4F9485)
private val MistDarkHeroStart = Color(0xFF1D5549)
private val MistDarkHeroEnd = Color(0xFF367869)
private val MistLightNavBar = Color(0xF2FAF8F2)
private val MistDarkNavBar = Color(0xEE16201B)
private val MistLightDivider = Color(0x1D24302B)
private val MistDarkDivider = Color(0x20E8F2EC)
private val MistLightDividerSoft = Color(0x0E24302B)
private val MistDarkDividerSoft = Color(0x10E8F2EC)
private val MistLightOutline = Color(0x3A24302B)
private val MistDarkOutline = Color(0x3CE8F2EC)
private val MistLightOutlineVariant = Color(0x1824302B)
private val MistDarkOutlineVariant = Color(0x1AE8F2EC)
private val MistLightNavSelected = Color(0x1E236B5E)
private val MistDarkNavSelected = Color(0x2A7AD0BC)
private val MistLightSnackbarBg = Color(0xEB1D2C28)
private val MistDarkSnackbarBg = Color(0xF2213029)
private val MistLightShadow = Color(0x0C1D2C28)
private val MistDarkShadow = Color(0x32000000)
private val MistLightSecondarySoft = Color(0xFFF9E8E2)
private val MistLightOnSecondaryContainer = Color(0xFF72362C)
private val MistLightInfoSoft = Color(0xFFE2EFF7)
private val MistLightErrorContainer = Color(0x1FA84B42)
private val MistLightOnErrorContainer = Color(0xFF6B2828)
private val MistLightSuccessSoft = Color(0xFFE7F2DF)
private val MistLightWarningSoft = Color(0xFFFAECE0)
private val MistLightAmberSoft = Color(0xFFF8F1DC)
private val MistLightFavoriteSoft = Color(0xFFF8E7EE)
private val MistDarkOnPrimaryContainer = Color(0xFFC5ECE2)
private val MistDarkOnSecondary = Color(0xFF261410)
private val MistDarkOnSecondaryContainer = Color(0xFFF7E0DA)
private val MistDarkDangerSoft = Color(0xFF33211C)
private val MistDarkInfo = Color(0xFFA4D0EB)
private val MistDarkInfoSoft = Color(0xFF182A36)
private val MistDarkOnTertiaryContainer = Color(0xFFD5E9F4)
private val MistDarkDanger = Color(0xFFEB9B93)
private val MistDarkOnError = Color(0xFF2E1515)
private val MistDarkErrorContainer = Color(0x3DEB9B93)
private val MistDarkOnErrorContainer = Color(0xFFF5D8D8)
private val MistDarkSuccess = Color(0xFFB5DA9F)
private val MistDarkSuccessSoft = Color(0xFF1F2B1A)
private val MistDarkWarning = Color(0xFFF0BF99)
private val MistDarkWarningSoft = Color(0xFF312218)
private val MistDarkAmber = Color(0xFFEAD08E)
private val MistDarkAmberSoft = Color(0xFF2E2717)
private val MistDarkFavorite = Color(0xFFEBB1C9)
private val MistDarkFavoriteSoft = Color(0xFF311E27)

internal fun mistLightColorScheme(): ColorScheme = lightColorScheme(
    primary = MistPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = MistLightPrimarySoft,
    onPrimaryContainer = MistPrimaryDeepLight,
    secondary = MistSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = MistLightSecondarySoft,
    onSecondaryContainer = MistLightOnSecondaryContainer,
    tertiary = MistInfoLight,
    onTertiary = Color.White,
    tertiaryContainer = MistLightInfoSoft,
    onTertiaryContainer = MistInfoLight,
    error = MistDangerLight,
    onError = Color.White,
    errorContainer = MistLightErrorContainer,
    onErrorContainer = MistLightOnErrorContainer
)

internal fun mistDarkColorScheme(): ColorScheme = darkColorScheme(
    primary = MistPrimaryDark,
    onPrimary = MistDarkOnPrimary,
    primaryContainer = MistDarkPrimarySoft,
    onPrimaryContainer = MistDarkOnPrimaryContainer,
    secondary = MistSecondaryDark,
    onSecondary = MistDarkOnSecondary,
    secondaryContainer = MistDarkDangerSoft,
    onSecondaryContainer = MistDarkOnSecondaryContainer,
    tertiary = MistDarkInfo,
    onTertiary = MistDarkInfoSoft,
    tertiaryContainer = MistDarkInfoSoft,
    onTertiaryContainer = MistDarkOnTertiaryContainer,
    error = MistDarkDanger,
    onError = MistDarkOnError,
    errorContainer = MistDarkErrorContainer,
    onErrorContainer = MistDarkOnErrorContainer
)

internal fun mistLightAppColorTokens(): AppColorTokens = AppColorTokens(
    pageBg = MistPageBgLight,
    cardBg = MistCardBgLight,
    cardBgElevated = MistCardElevatedLight,
    inputBg = MistInputBgLight,
    divider = MistLightDivider,
    dividerSoft = MistLightDividerSoft,
    textPrimary = MistTextPrimaryLight,
    textSecondary = MistTextSecondaryLight,
    textOnPrimary = Color.White,
    primary = MistPrimaryLight,
    primarySoft = MistLightPrimarySoft,
    success = MistSuccessLight,
    successSoft = MistLightSuccessSoft,
    info = MistInfoLight,
    infoSoft = MistLightInfoSoft,
    warning = MistWarningLight,
    warningSoft = MistLightWarningSoft,
    amber = MistAmberLight,
    amberSoft = MistLightAmberSoft,
    danger = MistDangerLight,
    dangerSoft = MistLightSecondarySoft,
    favorite = MistFavoriteLight,
    favoriteSoft = MistLightFavoriteSoft,
    gradientStart = MistPrimaryLight,
    gradientEnd = MistLightHeroEnd,
    navBarBg = MistLightNavBar,
    navSelectedBg = MistLightNavSelected,
    badgeBg = MistBadgeDangerLight,
    badgeFg = Color.White,
    snackbarBg = MistLightSnackbarBg,
    snackbarFg = MistPageBgLight,
    shadow = MistLightShadow,
    outline = MistLightOutline,
    outlineVariant = MistLightOutlineVariant
)

internal fun mistDarkAppColorTokens(): AppColorTokens = AppColorTokens(
    pageBg = MistPageBgDark,
    cardBg = MistCardBgDark,
    cardBgElevated = MistCardElevatedDark,
    inputBg = MistInputBgDark,
    divider = MistDarkDivider,
    dividerSoft = MistDarkDividerSoft,
    textPrimary = MistTextPrimaryDark,
    textSecondary = MistTextSecondaryDark,
    textOnPrimary = MistDarkOnPrimary,
    primary = MistPrimaryDark,
    primarySoft = MistDarkPrimarySoft,
    success = MistDarkSuccess,
    successSoft = MistDarkSuccessSoft,
    info = MistDarkInfo,
    infoSoft = MistDarkInfoSoft,
    warning = MistDarkWarning,
    warningSoft = MistDarkWarningSoft,
    amber = MistDarkAmber,
    amberSoft = MistDarkAmberSoft,
    danger = MistDarkDanger,
    dangerSoft = MistDarkDangerSoft,
    favorite = MistDarkFavorite,
    favoriteSoft = MistDarkFavoriteSoft,
    gradientStart = MistDarkHeroStart,
    gradientEnd = MistDarkHeroEnd,
    navBarBg = MistDarkNavBar,
    navSelectedBg = MistDarkNavSelected,
    badgeBg = MistSecondaryDark,
    badgeFg = MistDarkOnSecondary,
    snackbarBg = MistDarkSnackbarBg,
    snackbarFg = MistTextPrimaryDark,
    shadow = MistDarkShadow,
    outline = MistDarkOutline,
    outlineVariant = MistDarkOutlineVariant
)

fun mistAppColorTokens(isDark: Boolean): AppColorTokens =
    if (isDark) mistDarkAppColorTokens() else mistLightAppColorTokens()

internal val mistShapeTokens = AppShapeTokens(
    card = RoundedCornerShape(20.dp),
    sheetTop = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    chip = RoundedCornerShape(14.dp),
    chipSmall = RoundedCornerShape(10.dp),
    chipSmallRadius = 10.dp,
    menu = RoundedCornerShape(18.dp),
    capsule = RoundedCornerShape(50),
    fab = RoundedCornerShape(50),
    heroCard = RoundedCornerShape(24.dp),
    heroCardInner = RoundedCornerShape(12.dp),
    bubble = RoundedCornerShape(
        topStart = 8.dp,
        topEnd = 20.dp,
        bottomStart = 20.dp,
        bottomEnd = 20.dp
    )
)

internal val mistSpacingTokens = AppSpacingTokens(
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

internal val mistTypeTokens = AppTypeTokens(
    bigNumber = 28.sp,
    hero = 32.sp,
    sectionTitle = 16.sp,
    timeLabel = 13.sp,
    badge = 11.sp,
    pageTitle = 30.sp,
    rowTitle = 16.sp,
    settingsRowTitle = 16.sp,
    settingsRowTitleWeight = FontWeight.Medium,
    body = 15.5.sp,
    caption = 13.sp,
    hint = 11.5.sp,
    timeFeature = "tnum",
    titleWeight = FontWeight.Medium,
    bodyWeight = FontWeight.Normal,
    captionWeight = FontWeight.Medium,
    emphasisWeight = FontWeight.SemiBold
)

internal val mistIconTokens = AppIconTokens(
    small = 16.dp,
    medium = 20.dp,
    large = 24.dp
)

internal val mistPageHeaderTokens = AppPageHeaderTokens(
    titleSize = 30.sp,
    titleWeight = FontWeight.Medium,
    titleLetterSpacing = 0.05.sp,
    subtitleSize = 15.sp,
    bottomGap = 16.dp
)

internal val mistNavBarTokens = AppNavBarTokens(
    glassBlurRadius = 20.dp,
    glassTintAlpha = 0.86f,
    titleFontWeight = FontWeight.Medium,
    titleLetterSpacing = 0.05.sp,
    bottomEdge = NavBarBottomEdge.FEATHERED
)

internal val mistSectionHeaderTokens = AppSectionHeaderTokens(
    textSize = 13.sp,
    textWeight = FontWeight.Medium,
    letterSpacing = 0.2.sp
)

internal val mistBottomSheetTokens = AppBottomSheetTokens(
    scrimAlpha = 0.24f,
    blurRadius = 16.dp,
    noiseFactor = 0.0f,
    tintAlpha = 0.92f
)

internal val mistSwitchTokens = AppSwitchTokens(
    trackAlpha = 0.85f,
    uncheckedAlpha = 0.82f,
    featherRim = true
)

internal val mistSegmentedTokens = AppSegmentedTokens(
    containerAlpha = 0.82f,
    pillStyle = SegmentedPillStyle.SOFT_FEATHER
)

internal val mistScheduleHighlightTokens = AppScheduleHighlightTokens(
    todayColumnAlpha = 0.88f,
    activeSectionAlpha = 0.80f,
    useRoundedHighlight = true,
    useInnerBar = true,
    featherRim = true
)

internal val mistFloatingTokens = AppFloatingTokens(
    surface = FloatingSurfaceStyle.SOFT_FEATHER,
    contentFallbackToSemantic = true
)

internal val mistGroupCardTokens = AppGroupCardTokens(
    style = GroupCardStyle.SOFT_TEXTURE,
    shadowElevation = 3.dp,
    highlightBorderWidth = 0.dp
)

internal val mistWeekPagerTokens = AppWeekPagerTokens(
    sheen = WeekPagerSheen.BREATHE,
    durationScale = 1.6f,
    linearEasing = true
)

/** 课程块：12dp 有机圆角 + 左侧柔和色条 + 极轻软模糊投影 + 丝绸羽化环。 */
internal val mistCourseBlockTokens = AppCourseBlockTokens(
    shadow = CourseBlockShadow.SOFT_BLUR,
    border = CourseBlockBorder.NONE,
    palette = CourseBlockPalette.STRIP,
    stripStartPadding = 3.5.dp,
    featherRim = true,
    metaDividerThickness = 0.5.dp,
    metaDividerAlpha = 0.10f
)

internal val mistSettingsRowTokens = AppSettingsRowTokens(
    dividerInset = 64.dp,
    dividerColor = SettingsDividerColor.DIVIDER_TOKEN,
    paddingHorizontal = 18.dp,
    paddingVertical = 11.dp,
    iconBoxSize = 32.dp,
    iconBoxRadius = 11.dp,
    iconMaterial = SettingsIconMaterial.SOFT_FEATHER,
    iconGap = 14.dp,
    titleSize = 15.5.sp,
    titleWeight = FontWeight.Normal,
    titleLetterSpacing = 0.05.sp,
    detailSize = 14.sp,
    chevronSize = 15.dp,
    chevronAlpha = 0.48f,
    trailingSlot = SettingsTrailingSlot.FIXED_56X32
)

internal val mistSettingsGroupTokens = AppSettingsGroupTokens(
    material = SettingsSurfaceMaterial.SOFT_BLUR,
    cornerRadius = 0.dp,
    glassRim = false,
    texture = false,
    elevation = 4.dp
)

internal val mistSettingsLabelTokens = AppSettingsLabelTokens(
    fontSize = 13.sp,
    fontWeight = FontWeight.Medium,
    letterSpacing = 0.5.sp,
    uppercase = false,
    color = SettingsLabelColor.SECONDARY,
    startPadding = 8.dp
)

internal val mistSettingsUserRowTokens = AppSettingsUserRowTokens(
    material = SettingsSurfaceMaterial.SOFT_BLUR,
    cornerRadius = 0.dp,
    elevation = 4.dp,
    paddingHorizontal = 18.dp,
    paddingVertical = 18.dp,
    avatarStyle = SettingsAvatarStyle.SOFT_GLOW_GRADIENT,
    avatarInitialColor = SettingsAvatarInitialColor.WHITE,
    avatarInitialWeight = FontWeight.Medium,
    nameSize = 17.sp,
    nameWeight = FontWeight.Medium,
    chevronSize = 15.dp,
    chevronAlpha = 0.48f
)

internal val mistSettingsPageTokens = AppSettingsPageTokens(
    topBar = SettingsTopBar.NONE,
    centerContent = true
)

@Composable
fun mistTypography(): Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = 0.2.sp
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = 0.15.sp
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 30.sp,
        letterSpacing = 0.1.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 26.sp,
        lineHeight = 34.sp,
        letterSpacing = 0.05.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 21.sp,
        lineHeight = 29.sp,
        letterSpacing = 0.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 17.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 17.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 23.sp,
        letterSpacing = 0.05.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.05.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.05.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.5.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.05.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.1.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.05.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.2.sp
    )
)
