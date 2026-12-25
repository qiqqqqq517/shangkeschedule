package com.shangkeschedule.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.Font
import shangkeschedule.shared.generated.resources.Lora_Regular
import shangkeschedule.shared.generated.resources.Newsreader_SemiBold
import shangkeschedule.shared.generated.resources.Poppins_Bold
import shangkeschedule.shared.generated.resources.Poppins_Medium
import shangkeschedule.shared.generated.resources.Poppins_Regular
import shangkeschedule.shared.generated.resources.Poppins_SemiBold
import shangkeschedule.shared.generated.resources.Res

// ============================================================================
// 墨卷主题（INK）样式层
//
// - 浅色：温润宣纸底 #F6F2E9 + 象牙纸卡 #FCF9F2 + 朱砂主色 #A33627 + 靛蓝次色 #284B63
// - 深色：深夜沉香墨褐 #15120F / #1F1A16 / #2A231E + 暖朱砂 #E8846F（textOnPrimary = #1F0D09）
// - 圆角：刊物阶梯 Hero 12dp / 抽屉 16dp / 卡片 10dp / 控件 8dp / 课表块 6dp
// ============================================================================

private val InkBrand50 = Color(0xFFF7E5E1)
private val InkBrand400 = Color(0xFF7E261B)
private val InkBrand500 = Color(0xFFA33627)
private val InkBadgeBrand500 = Color(0xFFA33627)
private val InkBrand600 = Color(0xFF703912)
private val InkBrand800 = Color(0xFF7A1F18)

private val InkText500 = Color(0xFF574C41)
private val InkText800 = Color(0xFF1E1813)

private val InkBg50 = Color(0xFFFFFDF8)
private val InkBg100 = Color(0xFFF6F2E9)
private val InkBg200 = Color(0xFFFCF9F2)
private val InkBg300 = Color(0xFFEAE3D5)

private val InkBorder300 = Color(0xFFD7CEBC)
private val InkOutlineLight = Color(0xFF7A6E5E)
private val InkOutlineVariantLight = Color(0xFFC8BEAC)

private val InkSecondaryLight = Color(0xFF284B63)
private val InkSecondaryContainerLight = Color(0xFFE2ECF3)
private val InkOnSecondaryContainerLight = Color(0xFF19313D)
private val InkSuccess500 = Color(0xFF2A4E28)
private val InkSuccess50 = Color(0xFFE4EFE2)
private val InkTertiary500 = Color(0xFF384F1E)
private val InkTertiary50 = Color(0xFFEAF0E1)
private val InkOnTertiaryContainerLight = Color(0xFF2A3D22)
private val InkError500 = Color(0xFFA33627)
private val InkError50 = Color(0xFFF8E6E3)
private val InkOnErrorContainerLight = Color(0xFF661411)

private val InkDarkBrand50 = Color(0xFF3C201B)
private val InkDarkBrand500 = Color(0xFFE8846F)
private val InkDarkBrand600 = Color(0xFFEBC09A)
private val InkDarkBrand900 = Color(0xFFFCD9D0)
private val InkDarkOnPrimary = Color(0xFF1F0D09)

private val InkDarkText500 = Color(0xFFC0B0A0)
private val InkDarkText800 = Color(0xFFF5EFE6)

private val InkDarkBg100 = Color(0xFF15120F)
private val InkDarkBg200 = Color(0xFF1F1A16)
private val InkDarkBg300 = Color(0xFF2A231E)
private val InkDarkBg400 = Color(0xFF342C26)

private val InkDarkBorder300 = Color(0xFF3E352D)
private val InkDarkOutline = Color(0xFF847566)
private val InkDarkOutlineVariant = Color(0xFF483D34)

private val InkDarkSecondary = Color(0xFF8EB6C7)
private val InkDarkOnSecondary = Color(0xFF0E1C22)
private val InkDarkSecondaryContainer = Color(0xFF182630)
private val InkDarkOnSecondaryContainer = Color(0xFFCCE3EC)
private val InkDarkSuccess500 = Color(0xFFABD4A5)
private val InkDarkOnTertiary = Color(0xFF121C0E)
private val InkDarkSuccess50 = Color(0xFF1B2A1B)
private val InkDarkOnTertiaryContainer = Color(0xFFD5E6CC)
private val InkDarkError500 = Color(0xFFF6B5AC)
private val InkDarkOnError = Color(0xFF2B0E0C)
private val InkDarkError50 = Color(0xFF381A17)
private val InkDarkOnErrorContainer = Color(0xFFFCD2CF)
private val InkLightDividerSoft = Color(0x141E1813)
private val InkDarkDividerSoft = Color(0x16F5EFE6)
private val InkLightNavBar = Color(0xF5F6F2E9)
private val InkDarkNavBar = Color(0xF51A1613)
private val InkLightNavSelected = Color(0x1EA33627)
private val InkDarkNavSelected = Color(0x2AE8846F)
private val InkDarkGradStart = Color(0xFF4E221C)
private val InkDarkGradEnd = Color(0xFF2B363E)
private val InkLightShadow = Color(0x141E1813)
private val InkDarkShadow = Color(0x66000000)
private val InkLightWarningSoft = Color(0xFFF8ECDF)
private val InkLightAmber = Color(0xFF60460E)
private val InkLightAmberSoft = Color(0xFFF7F0DB)
private val InkLightFavorite = Color(0xFF642549)
private val InkLightFavoriteSoft = Color(0xFFF6E7F0)
private val InkDarkWarningSoft = Color(0xFF342115)
private val InkDarkAmber = Color(0xFFEBD08A)
private val InkDarkAmberSoft = Color(0xFF302714)
private val InkDarkFavorite = Color(0xFFE8B2D0)
private val InkDarkFavoriteSoft = Color(0xFF2F1B27)

fun inkLightColorScheme(): ColorScheme = lightColorScheme(
    primary = InkBrand500,
    onPrimary = Color.White,
    primaryContainer = InkBrand50,
    onPrimaryContainer = InkBrand800,
    secondary = InkSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = InkSecondaryContainerLight,
    onSecondaryContainer = InkOnSecondaryContainerLight,
    tertiary = InkTertiary500,
    onTertiary = Color.White,
    tertiaryContainer = InkTertiary50,
    onTertiaryContainer = InkOnTertiaryContainerLight,
    error = InkError500,
    onError = Color.White,
    errorContainer = InkError50,
    onErrorContainer = InkOnErrorContainerLight
)

fun inkDarkColorScheme(): ColorScheme = darkColorScheme(
    primary = InkDarkBrand500,
    onPrimary = InkDarkOnPrimary,
    primaryContainer = InkDarkBrand50,
    onPrimaryContainer = InkDarkBrand900,
    secondary = InkDarkSecondary,
    onSecondary = InkDarkOnSecondary,
    secondaryContainer = InkDarkSecondaryContainer,
    onSecondaryContainer = InkDarkOnSecondaryContainer,
    tertiary = InkDarkSuccess500,
    onTertiary = InkDarkOnTertiary,
    tertiaryContainer = InkDarkSuccess50,
    onTertiaryContainer = InkDarkOnTertiaryContainer,
    error = InkDarkError500,
    onError = InkDarkOnError,
    errorContainer = InkDarkError50,
    onErrorContainer = InkDarkOnErrorContainer
)

fun inkLightAppColorTokens(): AppColorTokens = AppColorTokens(
    pageBg = InkBg100,
    cardBg = InkBg200,
    cardBgElevated = InkBg50,
    inputBg = InkBg300,
    divider = InkBorder300,
    dividerSoft = InkLightDividerSoft,
    outline = InkOutlineLight,
    outlineVariant = InkOutlineVariantLight,
    textPrimary = InkText800,
    textSecondary = InkText500,
    textOnPrimary = Color.White,
    primary = InkBrand500,
    primarySoft = InkBrand50,
    success = InkSuccess500,
    successSoft = InkSuccess50,
    info = InkSecondaryLight,
    infoSoft = InkSecondaryContainerLight,
    warning = InkBrand600,
    warningSoft = InkLightWarningSoft,
    amber = InkLightAmber,
    amberSoft = InkLightAmberSoft,
    danger = InkError500,
    dangerSoft = InkError50,
    favorite = InkLightFavorite,
    favoriteSoft = InkLightFavoriteSoft,
    gradientStart = InkBrand500,
    gradientEnd = InkBrand400,
    navBarBg = InkLightNavBar,
    navSelectedBg = InkLightNavSelected,
    badgeBg = InkBadgeBrand500,
    badgeFg = InkBg50,
    snackbarBg = InkText800,
    snackbarFg = InkBg100,
    shadow = InkLightShadow
)

fun inkDarkAppColorTokens(): AppColorTokens = AppColorTokens(
    pageBg = InkDarkBg100,
    cardBg = InkDarkBg200,
    cardBgElevated = InkDarkBg300,
    inputBg = InkDarkBg400,
    divider = InkDarkBorder300,
    dividerSoft = InkDarkDividerSoft,
    outline = InkDarkOutline,
    outlineVariant = InkDarkOutlineVariant,
    textPrimary = InkDarkText800,
    textSecondary = InkDarkText500,
    textOnPrimary = InkDarkOnPrimary,
    primary = InkDarkBrand500,
    primarySoft = InkDarkBrand50,
    success = InkDarkSuccess500,
    successSoft = InkDarkSuccess50,
    info = InkDarkSecondary,
    infoSoft = InkDarkSecondaryContainer,
    warning = InkDarkBrand600,
    warningSoft = InkDarkWarningSoft,
    amber = InkDarkAmber,
    amberSoft = InkDarkAmberSoft,
    danger = InkDarkError500,
    dangerSoft = InkDarkError50,
    favorite = InkDarkFavorite,
    favoriteSoft = InkDarkFavoriteSoft,
    gradientStart = InkDarkGradStart,
    gradientEnd = InkDarkGradEnd,
    navBarBg = InkDarkNavBar,
    navSelectedBg = InkDarkNavSelected,
    badgeBg = InkDarkBrand500,
    badgeFg = InkDarkOnPrimary,
    snackbarBg = InkDarkBg300,
    snackbarFg = InkDarkText800,
    shadow = InkDarkShadow
)

fun inkAppColorTokens(isDark: Boolean): AppColorTokens =
    if (isDark) inkDarkAppColorTokens() else inkLightAppColorTokens()

/** 墨卷形状 tokens（Hero 12dp / 抽屉 16dp / 卡片 10dp / 控件 8dp / 小标 5dp）。 */
val inkShapeTokens: AppShapeTokens = AppShapeTokens(
    card = RoundedCornerShape(10.dp),
    sheetTop = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
    chip = RoundedCornerShape(8.dp),
    chipSmall = RoundedCornerShape(5.dp),
    chipSmallRadius = 5.dp,
    menu = RoundedCornerShape(10.dp),
    capsule = RoundedCornerShape(50),
    fab = RoundedCornerShape(14.dp),
    heroCard = RoundedCornerShape(12.dp),
    heroCardInner = RoundedCornerShape(5.dp),
    bubble = RoundedCornerShape(
        topStart = 2.dp,
        topEnd = 10.dp,
        bottomStart = 10.dp,
        bottomEnd = 10.dp
    )
)

val inkSpacingTokens: AppSpacingTokens = AppSpacingTokens(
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
    sectionTitleGap = 10.dp,
    contentBottom = 32.dp
)

val inkTypeTokens: AppTypeTokens = AppTypeTokens(
    bigNumber = 28.sp,
    hero = 36.sp,
    sectionTitle = 17.sp,
    timeLabel = 12.sp,
    badge = 11.sp,
    pageTitle = 34.sp,
    rowTitle = 17.sp,
    settingsRowTitle = 15.sp,
    settingsRowTitleWeight = FontWeight.Medium,
    body = 15.sp,
    caption = 13.sp,
    hint = 12.sp,
    timeFeature = "tnum",
    titleWeight = FontWeight.SemiBold,
    bodyWeight = FontWeight.Normal,
    captionWeight = FontWeight.Medium,
    emphasisWeight = FontWeight.Bold
)

val inkIconTokens: AppIconTokens = AppIconTokens(
    small = 16.dp,
    medium = 20.dp,
    large = 24.dp
)

val inkPageHeaderTokens: AppPageHeaderTokens = AppPageHeaderTokens(
    titleSize = 34.sp,
    titleWeight = FontWeight.SemiBold,
    titleLetterSpacing = 0.sp,
    subtitleSize = 15.sp,
    bottomGap = 16.dp
)

val inkNavBarTokens: AppNavBarTokens = AppNavBarTokens(
    glassBlurRadius = 12.dp,
    glassTintAlpha = 0.94f,
    titleFontWeight = FontWeight.SemiBold,
    titleLetterSpacing = 0.sp,
    bottomEdge = NavBarBottomEdge.HAIRLINE
)

val inkSectionHeaderTokens: AppSectionHeaderTokens = AppSectionHeaderTokens(
    textSize = 12.5.sp,
    textWeight = FontWeight.SemiBold,
    letterSpacing = 0.04.em
)

val inkBottomSheetTokens: AppBottomSheetTokens = AppBottomSheetTokens(
    scrimAlpha = 0.36f,
    blurRadius = 10.dp,
    noiseFactor = 0.0f,
    tintAlpha = 0.96f
)

val inkSwitchTokens: AppSwitchTokens = AppSwitchTokens(
    trackAlpha = 1f,
    uncheckedAlpha = 1f,
    featherRim = false
)

val inkSegmentedTokens: AppSegmentedTokens = AppSegmentedTokens(
    containerAlpha = 1f,
    pillStyle = SegmentedPillStyle.ELEVATED
)

val inkScheduleHighlightTokens: AppScheduleHighlightTokens = AppScheduleHighlightTokens(
    todayColumnAlpha = 0.90f,
    activeSectionAlpha = 0.85f,
    useRoundedHighlight = false,
    useInnerBar = false,
    featherRim = false
)

val inkFloatingTokens: AppFloatingTokens = AppFloatingTokens(
    surface = FloatingSurfaceStyle.OPAQUE_GROUPED,
    contentFallbackToSemantic = true
)

val inkGroupCardTokens: AppGroupCardTokens = AppGroupCardTokens(
    style = GroupCardStyle.PAPER_GROUPED,
    shadowElevation = 0.dp,
    highlightBorderWidth = 1.dp
)

val inkWeekPagerTokens: AppWeekPagerTokens = AppWeekPagerTokens(
    sheen = WeekPagerSheen.DIRECTIONAL,
    durationScale = 1f,
    linearEasing = false
)

/** 课程块：东方矿物宣纸实底 + 1dp 刊物装订细框。 */
val inkCourseBlockTokens: AppCourseBlockTokens = AppCourseBlockTokens(
    shadow = CourseBlockShadow.NONE,
    border = CourseBlockBorder.SOLID_ALLOWED,
    palette = CourseBlockPalette.SOLID,
    stripStartPadding = 0.dp,
    featherRim = false,
    metaDividerThickness = 0.75.dp,
    metaDividerAlpha = 0.28f
)

internal val inkSettingsRowTokens = AppSettingsRowTokens(
    dividerInset = 54.dp,
    dividerColor = SettingsDividerColor.SCRIM,
    paddingHorizontal = 14.dp,
    paddingVertical = 0.dp,
    iconBoxSize = 28.dp,
    iconBoxRadius = 5.dp,
    iconMaterial = SettingsIconMaterial.FLAT,
    iconGap = 12.dp,
    titleSize = 15.sp,
    titleWeight = FontWeight.Medium,
    titleLetterSpacing = 0.sp,
    detailSize = 14.sp,
    chevronSize = 16.dp,
    chevronAlpha = 0.72f,
    trailingSlot = SettingsTrailingSlot.INLINE
)

internal val inkSettingsGroupTokens = AppSettingsGroupTokens(
    material = SettingsSurfaceMaterial.PAPER,
    cornerRadius = 10.dp,
    glassRim = false,
    texture = false,
    elevation = 0.dp
)

internal val inkSettingsLabelTokens = AppSettingsLabelTokens(
    fontSize = 12.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 1.0.sp,
    uppercase = false,
    color = SettingsLabelColor.SECONDARY,
    startPadding = 2.dp
)

internal val inkSettingsUserRowTokens = AppSettingsUserRowTokens(
    material = SettingsSurfaceMaterial.PAPER,
    cornerRadius = 10.dp,
    elevation = 0.dp,
    paddingHorizontal = 16.dp,
    paddingVertical = 18.dp,
    avatarStyle = SettingsAvatarStyle.SOLID,
    avatarInitialColor = SettingsAvatarInitialColor.PRIMARY,
    avatarInitialWeight = FontWeight.SemiBold,
    nameSize = 17.sp,
    nameWeight = FontWeight.SemiBold,
    chevronSize = 16.dp,
    chevronAlpha = 0.72f
)

internal val inkSettingsPageTokens = AppSettingsPageTokens(
    topBar = SettingsTopBar.NONE,
    centerContent = false
)

@Composable
fun inkUiSans(): FontFamily = FontFamily(
    Font(Res.font.Poppins_Regular, FontWeight.Normal),
    Font(Res.font.Poppins_Medium, FontWeight.Medium),
    Font(Res.font.Poppins_SemiBold, FontWeight.SemiBold),
    Font(Res.font.Poppins_Bold, FontWeight.Bold)
)

@Composable
fun inkDisplaySerif(): FontFamily = FontFamily(
    Font(Res.font.Newsreader_SemiBold, FontWeight.SemiBold)
)

@Composable
fun inkReadingSerif(): FontFamily = FontFamily(
    Font(Res.font.Lora_Regular, FontWeight.Normal)
)

@Composable
fun inkTypography(): Typography {
    val uiSans = inkUiSans()
    val displaySerif = inkDisplaySerif()
    val readingSerif = inkReadingSerif()

    return remember(uiSans, displaySerif, readingSerif) {
        Typography(
            displayLarge = TextStyle(
                fontFamily = displaySerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 36.sp,
                lineHeight = 44.sp,
                letterSpacing = 0.sp
            ),
            displayMedium = TextStyle(
                fontFamily = displaySerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 32.sp,
                lineHeight = 40.sp,
                letterSpacing = 0.sp
            ),
            displaySmall = TextStyle(
                fontFamily = displaySerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 28.sp,
                lineHeight = 36.sp,
                letterSpacing = 0.sp
            ),
            headlineLarge = TextStyle(
                fontFamily = displaySerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 24.sp,
                lineHeight = 32.sp,
                letterSpacing = 0.sp
            ),
            headlineMedium = TextStyle(
                fontFamily = uiSans,
                fontWeight = FontWeight.SemiBold,
                fontSize = 22.sp,
                lineHeight = 30.sp,
                letterSpacing = 0.sp
            ),
            headlineSmall = TextStyle(
                fontFamily = uiSans,
                fontWeight = FontWeight.SemiBold,
                fontSize = 20.sp,
                lineHeight = 28.sp,
                letterSpacing = 0.sp
            ),
            titleLarge = TextStyle(
                fontFamily = uiSans,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
                lineHeight = 26.sp,
                letterSpacing = 0.sp
            ),
            titleMedium = TextStyle(
                fontFamily = uiSans,
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                letterSpacing = 0.sp
            ),
            titleSmall = TextStyle(
                fontFamily = uiSans,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.sp
            ),
            bodyLarge = TextStyle(
                fontFamily = readingSerif,
                fontWeight = FontWeight.Normal,
                fontSize = 16.sp,
                lineHeight = 26.sp,
                letterSpacing = 0.2.sp
            ),
            bodyMedium = TextStyle(
                fontFamily = uiSans,
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 22.sp,
                letterSpacing = 0.1.sp
            ),
            bodySmall = TextStyle(
                fontFamily = uiSans,
                fontWeight = FontWeight.Normal,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.1.sp
            ),
            labelLarge = TextStyle(
                fontFamily = uiSans,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.sp
            ),
            labelMedium = TextStyle(
                fontFamily = uiSans,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.15.sp
            ),
            labelSmall = TextStyle(
                fontFamily = uiSans,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.15.sp
            )
        )
    }
}
