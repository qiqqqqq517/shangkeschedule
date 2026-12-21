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
// 书卷主题（CLAUDE · 藏书典籍 Editorial Archival）样式层
//
// 全量焕新设计语言：
// - 色板 = 手工宣纸米黄底（#F3EDE1）+ 象牙书页卡（#FAF6EE）+ 朱砂印泥暗红主色（#8E2B25）
//          + 黛青钢蓝次色（#2A4B5C）；深色为深夜书斋沉香古墨褐（#181310）。
// - 材质 = 纯粹纸张实底 + 1dp 刊物装订细线，去多余彩色大渐变。
// - 圆角 = 锐利典籍书页阶梯：Hero 10 / 抽屉 14 / 卡片 8 / 控件 6 / 小标 4。
// - 字体 = 标题 Newsreader 衬线 34sp，正文 Lora 阅读衬线，UI Poppins。
// ============================================================================

// --- 浅色 primitive ---------------------------------------------------------

private val ClaudeBrand50 = Color(0xFFF5E5E2)
private val ClaudeBrand400 = Color(0xFF6D2220)
private val ClaudeBrand500 = Color(0xFF8E2B25)
private val ClaudeBadgeBrand500 = Color(0xFF8E2B25)
private val ClaudeBrand600 = Color(0xFF8A4E1F)
private val ClaudeBrand800 = Color(0xFF5E1A16)

private val ClaudeText500 = Color(0xFF5F5346)
private val ClaudeText700 = Color(0xFF3D332B)
private val ClaudeText800 = Color(0xFF241C16)

private val ClaudeBg50 = Color(0xFFFFFCF6)
private val ClaudeBg100 = Color(0xFFF3EDE1)
private val ClaudeBg200 = Color(0xFFFAF6EE)
private val ClaudeBg300 = Color(0xFFE6DECE)

private val ClaudeBorder300 = Color(0xFFCFC4B0)
private val ClaudeOutlineLight = Color(0xFF7A6E5C)
private val ClaudeOutlineVariantLight = Color(0xFFC9BEAA)

private val ClaudeSecondaryLight = Color(0xFF2A4B5C)
private val ClaudeSecondaryContainerLight = Color(0xFFE1EAEE)
private val ClaudeSuccess500 = Color(0xFF3F5B35)
private val ClaudeSuccess50 = Color(0xFFE5ECE0)
private val ClaudeTertiary500 = Color(0xFF4B633F)
private val ClaudeTertiary50 = Color(0xFFE6EDE1)
private val ClaudeError500 = Color(0xFF9E2520)
private val ClaudeError50 = Color(0xFFF7E3E1)

// --- 深色 primitive ---------------------------------------------------------

private val ClaudeDarkBrand50 = Color(0xFF3B201C)
private val ClaudeDarkBrand500 = Color(0xFFE4897B)
private val ClaudeDarkBrand600 = Color(0xFFE0A978)
private val ClaudeDarkBrand900 = Color(0xFFFAD5CE)
private val ClaudeDarkOnPrimary = Color(0xFF1D0F0C)

private val ClaudeDarkText500 = Color(0xFFBFAEA0)
private val ClaudeDarkText800 = Color(0xFFF4ECE0)

private val ClaudeDarkBg100 = Color(0xFF181310)
private val ClaudeDarkBg200 = Color(0xFF221C17)
private val ClaudeDarkBg300 = Color(0xFF2C241E)
private val ClaudeDarkBg400 = Color(0xFF362C24)

private val ClaudeDarkBorder300 = Color(0xFF3E332A)
private val ClaudeDarkOutline = Color(0xFF847563)
private val ClaudeDarkOutlineVariant = Color(0xFF463A30)

private val ClaudeDarkSecondary = Color(0xFF8EB6C7)
private val ClaudeDarkSecondaryContainer = Color(0xFF1E2F36)
private val ClaudeDarkSuccess500 = Color(0xFF9DBB8E)
private val ClaudeDarkSuccess50 = Color(0xFF222E1D)
private val ClaudeDarkError500 = Color(0xFFF08078)
private val ClaudeDarkError50 = Color(0xFF3B1E1B)

fun claudeLightColorScheme(): ColorScheme = lightColorScheme(
    primary = ClaudeBrand500,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = ClaudeBrand50,
    onPrimaryContainer = ClaudeBrand800,
    secondary = ClaudeSecondaryLight,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = ClaudeSecondaryContainerLight,
    onSecondaryContainer = Color(0xFF19313D),
    tertiary = ClaudeTertiary500,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = ClaudeTertiary50,
    onTertiaryContainer = Color(0xFF2A3D22),
    error = ClaudeError500,
    onError = Color(0xFFFFFFFF),
    errorContainer = ClaudeError50,
    onErrorContainer = Color(0xFF661411)
)

fun claudeDarkColorScheme(): ColorScheme = darkColorScheme(
    primary = ClaudeDarkBrand500,
    onPrimary = ClaudeDarkOnPrimary,
    primaryContainer = ClaudeDarkBrand50,
    onPrimaryContainer = ClaudeDarkBrand900,
    secondary = ClaudeDarkSecondary,
    onSecondary = Color(0xFF0E1C22),
    secondaryContainer = ClaudeDarkSecondaryContainer,
    onSecondaryContainer = Color(0xFFCCE3EC),
    tertiary = ClaudeDarkSuccess500,
    onTertiary = Color(0xFF121C0E),
    tertiaryContainer = ClaudeDarkSuccess50,
    onTertiaryContainer = Color(0xFFD5E6CC),
    error = ClaudeDarkError500,
    onError = Color(0xFF2B0E0C),
    errorContainer = ClaudeDarkError50,
    onErrorContainer = Color(0xFFFCD2CF)
)

fun claudeLightAppColorTokens(): AppColorTokens = AppColorTokens(
    pageBg = ClaudeBg100,
    cardBg = ClaudeBg200,
    cardBgElevated = ClaudeBg50,
    inputBg = ClaudeBg300,
    divider = ClaudeBorder300,
    dividerSoft = Color(0x14261E18),
    outline = ClaudeOutlineLight,
    outlineVariant = ClaudeOutlineVariantLight,
    textPrimary = ClaudeText800,
    textSecondary = ClaudeText500,
    textOnPrimary = Color(0xFFFFFFFF),
    primary = ClaudeBrand500,
    primarySoft = ClaudeBrand50,
    success = ClaudeSuccess500,
    successSoft = ClaudeSuccess50,
    info = ClaudeSecondaryLight,
    infoSoft = Color(0xFFE0EAEF),
    warning = ClaudeBrand600,
    warningSoft = Color(0xFFF5E8DC),
    amber = Color(0xFF6E5218),
    amberSoft = Color(0xFFF2EBD9),
    danger = ClaudeError500,
    dangerSoft = ClaudeError50,
    favorite = Color(0xFF7E324D),
    favoriteSoft = Color(0xFFF3E4EA),
    gradientStart = ClaudeBrand500,
    gradientEnd = ClaudeBrand400,
    navBarBg = Color(0xF5F2EBDF),
    navSelectedBg = Color(0x1E8E2B25),
    badgeBg = ClaudeBadgeBrand500,
    badgeFg = ClaudeBg200,
    snackbarBg = ClaudeText800,
    snackbarFg = ClaudeBg100,
    shadow = Color(0x16241C16)
)

fun claudeDarkAppColorTokens(): AppColorTokens = AppColorTokens(
    pageBg = ClaudeDarkBg100,
    cardBg = ClaudeDarkBg200,
    cardBgElevated = ClaudeDarkBg300,
    inputBg = ClaudeDarkBg400,
    divider = ClaudeDarkBorder300,
    dividerSoft = Color(0x14F4ECE0),
    outline = ClaudeDarkOutline,
    outlineVariant = ClaudeDarkOutlineVariant,
    textPrimary = ClaudeDarkText800,
    textSecondary = ClaudeDarkText500,
    textOnPrimary = ClaudeDarkOnPrimary,
    primary = ClaudeDarkBrand500,
    primarySoft = ClaudeDarkBrand50,
    success = ClaudeDarkSuccess500,
    successSoft = ClaudeDarkSuccess50,
    info = ClaudeDarkSecondary,
    infoSoft = ClaudeDarkSecondaryContainer,
    warning = ClaudeDarkBrand600,
    warningSoft = Color(0xFF382516),
    amber = Color(0xFFDBC07C),
    amberSoft = Color(0xFF332B16),
    danger = ClaudeDarkError500,
    dangerSoft = ClaudeDarkError50,
    favorite = Color(0xFFDC93AB),
    favoriteSoft = Color(0xFF361E27),
    gradientStart = Color(0xFF4B211E),
    gradientEnd = Color(0xFF2F3A40),
    navBarBg = Color(0xF51E1814),
    navSelectedBg = Color(0x29E4897B),
    badgeBg = ClaudeDarkBrand500,
    badgeFg = ClaudeDarkOnPrimary,
    snackbarBg = ClaudeDarkBg300,
    snackbarFg = ClaudeDarkText800,
    shadow = Color(0x66000000)
)

/** 书卷形状 tokens：锐利藏书票书页阶梯（Hero 10dp / 抽屉 14dp / 卡片 8dp / 控件 6dp / 小标 4dp）。 */
val claudeShapeTokens: AppShapeTokens = AppShapeTokens(
    card = RoundedCornerShape(8.dp),
    sheetTop = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
    chip = RoundedCornerShape(6.dp),
    chipSmall = RoundedCornerShape(4.dp),
    chipSmallRadius = 4.dp,
    menu = RoundedCornerShape(8.dp),
    capsule = RoundedCornerShape(50),
    fab = RoundedCornerShape(14.dp),
    heroCard = RoundedCornerShape(10.dp),
    heroCardInner = RoundedCornerShape(4.dp),
    bubble = RoundedCornerShape(
        topStart = 2.dp,
        topEnd = 10.dp,
        bottomStart = 10.dp,
        bottomEnd = 10.dp
    )
)

val claudeSpacingTokens: AppSpacingTokens = AppSpacingTokens(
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

val claudeTypeTokens: AppTypeTokens = AppTypeTokens(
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

val claudeIconTokens: AppIconTokens = AppIconTokens(
    small = 16.dp,
    medium = 20.dp,
    large = 24.dp
)

val claudePageHeaderTokens: AppPageHeaderTokens = AppPageHeaderTokens(
    titleSize = 34.sp,
    titleWeight = FontWeight.SemiBold,
    titleLetterSpacing = 0.sp,
    subtitleSize = 15.sp,
    bottomGap = 20.dp
)

val claudeNavBarTokens: AppNavBarTokens = AppNavBarTokens(
    glassBlurRadius = 12.dp,
    glassTintAlpha = 0.94f,
    titleFontWeight = FontWeight.SemiBold,
    titleLetterSpacing = 0.sp,
    bottomEdge = NavBarBottomEdge.HAIRLINE
)

val claudeSectionHeaderTokens: AppSectionHeaderTokens = AppSectionHeaderTokens(
    textSize = 12.5.sp,
    textWeight = FontWeight.SemiBold,
    letterSpacing = 0.04.em
)

val claudeBottomSheetTokens: AppBottomSheetTokens = AppBottomSheetTokens(
    scrimAlpha = 0.36f,
    blurRadius = 10.dp,
    noiseFactor = 0.0f,
    tintAlpha = 0.96f
)

val claudeSwitchTokens: AppSwitchTokens = AppSwitchTokens(
    trackAlpha = 1f,
    uncheckedAlpha = 1f,
    featherRim = false
)

val claudeSegmentedTokens: AppSegmentedTokens = AppSegmentedTokens(
    containerAlpha = 1f,
    pillStyle = SegmentedPillStyle.ELEVATED
)

val claudeScheduleHighlightTokens: AppScheduleHighlightTokens = AppScheduleHighlightTokens(
    todayColumnAlpha = 0.32f,
    activeSectionAlpha = 0.32f,
    useRoundedHighlight = false,
    useInnerBar = false,
    featherRim = false
)

val claudeFloatingTokens: AppFloatingTokens = AppFloatingTokens(
    surface = FloatingSurfaceStyle.OPAQUE_GROUPED,
    contentFallbackToSemantic = true
)

val claudeGroupCardTokens: AppGroupCardTokens = AppGroupCardTokens(
    style = GroupCardStyle.PAPER_GROUPED,
    shadowElevation = 0.dp,
    highlightBorderWidth = 1.dp
)

val claudeWeekPagerTokens: AppWeekPagerTokens = AppWeekPagerTokens(
    sheen = WeekPagerSheen.DIRECTIONAL,
    durationScale = 1f,
    linearEasing = false
)

/** 课程块：古典矿物实底 + 1dp 清晰刊物装订细框（无投影、无左侧粗条）。 */
val claudeCourseBlockTokens: AppCourseBlockTokens = AppCourseBlockTokens(
    shadow = CourseBlockShadow.NONE,
    border = CourseBlockBorder.SOLID_ALLOWED,
    palette = CourseBlockPalette.SOLID,
    stripStartPadding = 0.dp,
    featherRim = false,
    metaDividerThickness = 0.75.dp,
    metaDividerAlpha = 0.28f
)

internal val claudeSettingsRowTokens = AppSettingsRowTokens(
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

internal val claudeSettingsGroupTokens = AppSettingsGroupTokens(
    material = SettingsSurfaceMaterial.PAPER,
    cornerRadius = 8.dp,
    glassRim = false,
    texture = false,
    elevation = 0.dp
)

internal val claudeSettingsLabelTokens = AppSettingsLabelTokens(
    fontSize = 12.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 1.0.sp,
    uppercase = false,
    color = SettingsLabelColor.PRIMARY,
    startPadding = 2.dp
)

internal val claudeSettingsUserRowTokens = AppSettingsUserRowTokens(
    material = SettingsSurfaceMaterial.PAPER,
    cornerRadius = 8.dp,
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

internal val claudeSettingsPageTokens = AppSettingsPageTokens(
    topBar = SettingsTopBar.NONE,
    centerContent = false
)

@Composable
fun claudeGroupBg(): Color = if (LocalIsDarkTheme.current) ClaudeDarkBg200 else ClaudeBg200

@Composable
fun claudeGroupBorder(): Color = if (LocalIsDarkTheme.current) ClaudeDarkBorder300 else ClaudeBorder300

@Composable
fun claudeUiSans(): FontFamily = FontFamily(
    Font(Res.font.Poppins_Regular, FontWeight.Normal),
    Font(Res.font.Poppins_Medium, FontWeight.Medium),
    Font(Res.font.Poppins_SemiBold, FontWeight.SemiBold),
    Font(Res.font.Poppins_Bold, FontWeight.Bold)
)

@Composable
fun claudeDisplaySerif(): FontFamily = FontFamily(
    Font(Res.font.Newsreader_SemiBold, FontWeight.SemiBold)
)

@Composable
fun claudeReadingSerif(): FontFamily = FontFamily(
    Font(Res.font.Lora_Regular, FontWeight.Normal)
)

@Composable
fun claudeTypography(): Typography {
    val uiSans = claudeUiSans()
    val displaySerif = claudeDisplaySerif()
    val readingSerif = claudeReadingSerif()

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
