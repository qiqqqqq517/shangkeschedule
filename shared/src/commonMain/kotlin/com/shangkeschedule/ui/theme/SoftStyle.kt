package com.shangkeschedule.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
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
// 柔绘主题（SOFT · 晨雾青苔 Morning Sage & Cream）样式层
//
// 全量焕新设计语言（彻底告别旧雾紫与密集点阵波点）：
// - 色板 = 温润燕麦奶油底 + 柔暖奶白卡 + 晨雾青苔主色 + 干花陶粉点缀；
//          深色采用静谧夜林深墨绿（#141916），绝不落入普通灰黑。
// - 材质 = 有机水彩三色漫射晕染 + 蓬松大圆角 + 暖象牙丝绸羽化边缘 + 极轻软影。
// - 圆角 = 治愈蓬松阶梯：Hero 30 / 抽屉 30 / 卡片 26 / 控件 16 / 小标 12。
// - 字阶 = 温润中字重（Medium 标题 + 舒展行高 + 温和字距）。
// ============================================================================

private val SoftPageBgLight = Color(0xFFF5F3EC)
private val SoftCardBgLight = Color(0xFFFFFEFA)
private val SoftCardElevatedLight = Color(0xFFFFFFFF)
private val SoftInputBgLight = Color(0xFFEAE7DC)

private val SoftTextPrimaryLight = Color(0xFF24302B)
private val SoftTextSecondaryLight = Color(0xFF52625B)

private val SoftPrimaryLight = Color(0xFF2B6B5A)
private val SoftPrimaryDeepLight = Color(0xFF1B493D)
private val SoftSecondaryLight = Color(0xFFA6685B)

private val SoftSuccessLight = Color(0xFF2E6E4F)
private val SoftInfoLight = Color(0xFF3E6880)
private val SoftWarningLight = Color(0xFF9A5E2B)
private val SoftAmberLight = Color(0xFF7E6222)
private val SoftDangerLight = Color(0xFFA84646)
private val SoftBadgeDangerLight = Color(0xFF9E4F45)
private val SoftFavoriteLight = Color(0xFF9B5067)

private val SoftPageBgDark = Color(0xFF141916)
private val SoftCardBgDark = Color(0xFF1D2520)
private val SoftCardElevatedDark = Color(0xFF26312A)
private val SoftInputBgDark = Color(0xFF2F3D34)
private val SoftTextPrimaryDark = Color(0xFFEDF2EC)
private val SoftTextSecondaryDark = Color(0xFFA8B9AE)

private val SoftPrimaryDark = Color(0xFF86CEB6)
private val SoftSecondaryDark = Color(0xFFDFA496)

internal fun softLightColorScheme(): ColorScheme = lightColorScheme(
    primary = SoftPrimaryLight,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDFEFE9),
    onPrimaryContainer = SoftPrimaryDeepLight,
    secondary = SoftSecondaryLight,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF5E6E1),
    onSecondaryContainer = Color(0xFF5E3228),
    tertiary = SoftInfoLight,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE3EDF2),
    onTertiaryContainer = Color(0xFF234254),
    error = SoftDangerLight,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0x1FA84646),
    onErrorContainer = Color(0xFF6B2828)
)

internal fun softDarkColorScheme(): ColorScheme = darkColorScheme(
    primary = SoftPrimaryDark,
    onPrimary = Color(0xFF11251E),
    primaryContainer = Color(0xFF223A32),
    onPrimaryContainer = Color(0xFFC9EDE0),
    secondary = SoftSecondaryDark,
    onSecondary = Color(0xFF2E1B16),
    secondaryContainer = Color(0xFF3A2824),
    onSecondaryContainer = Color(0xFFF7E0DA),
    tertiary = Color(0xFF9DC2D6),
    onTertiary = Color(0xFF172730),
    tertiaryContainer = Color(0xFF20323C),
    onTertiaryContainer = Color(0xFFD5E9F4),
    error = Color(0xFFE49A9A),
    onError = Color(0xFF2E1515),
    errorContainer = Color(0x3DE49A9A),
    onErrorContainer = Color(0xFFF5D8D8)
)

private val SOFT_NAV_BAR_LIGHT = Color(0xF0FAF8F2)

internal fun softLightAppColorTokens(): AppColorTokens = AppColorTokens(
    pageBg = SoftPageBgLight,
    cardBg = SoftCardBgLight,
    cardBgElevated = SoftCardElevatedLight,
    inputBg = SoftInputBgLight,
    divider = Color(0x1F2D3A34),
    dividerSoft = Color(0x0F2D3A34),
    textPrimary = SoftTextPrimaryLight,
    textSecondary = SoftTextSecondaryLight,
    textOnPrimary = Color(0xFFFFFFFF),
    primary = SoftPrimaryLight,
    primarySoft = Color(0xFFDFEFE9),
    success = SoftSuccessLight,
    successSoft = Color(0x1F2E6E4F),
    info = SoftInfoLight,
    infoSoft = Color(0x1F3E6880),
    warning = SoftWarningLight,
    warningSoft = Color(0x1F9A5E2B),
    amber = SoftAmberLight,
    amberSoft = Color(0x1F7E6222),
    danger = SoftDangerLight,
    dangerSoft = Color(0x1FA84646),
    favorite = SoftFavoriteLight,
    favoriteSoft = Color(0x1F9B5067),
    gradientStart = SoftPrimaryLight,
    gradientEnd = Color(0xFF5B9682),
    navBarBg = SOFT_NAV_BAR_LIGHT,
    navSelectedBg = Color(0x212B6B5A),
    badgeBg = SoftBadgeDangerLight,
    badgeFg = Color(0xFFFFFFFF),
    snackbarBg = Color(0xEB26322D),
    snackbarFg = Color(0xFFF5F3EC),
    shadow = Color(0x0D24302B),
    outline = Color(0x3D2D3A34),
    outlineVariant = Color(0x182D3A34)
)

internal fun softDarkAppColorTokens(): AppColorTokens = AppColorTokens(
    pageBg = SoftPageBgDark,
    cardBg = SoftCardBgDark,
    cardBgElevated = SoftCardElevatedDark,
    inputBg = SoftInputBgDark,
    divider = Color(0x20E8EFEA),
    dividerSoft = Color(0x10E8EFEA),
    textPrimary = SoftTextPrimaryDark,
    textSecondary = SoftTextSecondaryDark,
    textOnPrimary = Color(0xFF11251E),
    primary = SoftPrimaryDark,
    primarySoft = Color(0xFF223A32),
    success = Color(0xFF8ECEAA),
    successSoft = Color(0x3D8ECEAA),
    info = Color(0xFF93C0D9),
    infoSoft = Color(0x3D93C0D9),
    warning = Color(0xFFE5B88E),
    warningSoft = Color(0x3DE5B88E),
    amber = Color(0xFFE0CA8B),
    amberSoft = Color(0x3DE0CA8B),
    danger = Color(0xFFE49A9A),
    dangerSoft = Color(0x3DE49A9A),
    favorite = Color(0xFFDF9EB3),
    favoriteSoft = Color(0x3DDF9EB3),
    gradientStart = Color(0xFF265C4D),
    gradientEnd = Color(0xFF3D7A68),
    navBarBg = Color(0xEB19201C),
    navSelectedBg = Color(0x2D86CEB6),
    badgeBg = SoftSecondaryDark,
    badgeFg = Color(0xFF2A1814),
    snackbarBg = Color(0xF226312B),
    snackbarFg = Color(0xFFEDF2EC),
    shadow = Color(0x2E000000),
    outline = Color(0x3CE8EFEA),
    outlineVariant = Color(0x1AE8EFEA)
)

fun softAppColorTokens(isDark: Boolean): AppColorTokens =
    if (isDark) softDarkAppColorTokens() else softLightAppColorTokens()

internal val softShapeTokens = AppShapeTokens(
    card = RoundedCornerShape(26.dp),
    sheetTop = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
    chip = RoundedCornerShape(16.dp),
    chipSmall = RoundedCornerShape(12.dp),
    chipSmallRadius = 12.dp,
    menu = RoundedCornerShape(20.dp),
    capsule = RoundedCornerShape(50),
    fab = RoundedCornerShape(50),
    heroCard = RoundedCornerShape(30.dp),
    heroCardInner = RoundedCornerShape(16.dp),
    bubble = RoundedCornerShape(
        topStart = 10.dp,
        topEnd = 24.dp,
        bottomStart = 24.dp,
        bottomEnd = 24.dp
    )
)

internal val softSpacingTokens = AppSpacingTokens(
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

internal val softTypeTokens = AppTypeTokens(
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

internal val softIconTokens = AppIconTokens(
    small = 16.dp,
    medium = 20.dp,
    large = 24.dp
)

internal val softPageHeaderTokens = AppPageHeaderTokens(
    titleSize = 30.sp,
    titleWeight = FontWeight.Medium,
    titleLetterSpacing = 0.05.sp,
    subtitleSize = 15.sp,
    bottomGap = 16.dp
)

internal val softNavBarTokens = AppNavBarTokens(
    glassBlurRadius = 20.dp,
    glassTintAlpha = 0.86f,
    titleFontWeight = FontWeight.Medium,
    titleLetterSpacing = 0.05.sp,
    bottomEdge = NavBarBottomEdge.FEATHERED
)

internal val softSectionHeaderTokens = AppSectionHeaderTokens(
    textSize = 13.sp,
    textWeight = FontWeight.Medium,
    letterSpacing = 0.2.sp
)

internal val softBottomSheetTokens = AppBottomSheetTokens(
    scrimAlpha = 0.24f,
    blurRadius = 16.dp,
    noiseFactor = 0.0f,
    tintAlpha = 0.92f
)

internal val softSwitchTokens = AppSwitchTokens(
    trackAlpha = 0.85f,
    uncheckedAlpha = 0.82f,
    featherRim = true
)

internal val softSegmentedTokens = AppSegmentedTokens(
    containerAlpha = 0.82f,
    pillStyle = SegmentedPillStyle.SOFT_FEATHER
)

internal val softScheduleHighlightTokens = AppScheduleHighlightTokens(
    todayColumnAlpha = 0.24f,
    activeSectionAlpha = 0.24f,
    useRoundedHighlight = true,
    useInnerBar = true,
    featherRim = true
)

internal val softFloatingTokens = AppFloatingTokens(
    surface = FloatingSurfaceStyle.SOFT_FEATHER,
    contentFallbackToSemantic = true
)

internal val softGroupCardTokens = AppGroupCardTokens(
    style = GroupCardStyle.SOFT_TEXTURE,
    shadowElevation = 3.dp,
    highlightBorderWidth = 0.dp
)

internal val softWeekPagerTokens = AppWeekPagerTokens(
    sheen = WeekPagerSheen.BREATHE,
    durationScale = 1.6f,
    linearEasing = true
)

/** 课程块：蓬松 18dp 圆角 + 4dp 左侧柔和色条 + 极轻软模糊投影 + 丝绸羽化环。 */
internal val softCourseBlockTokens = AppCourseBlockTokens(
    shadow = CourseBlockShadow.SOFT_BLUR,
    border = CourseBlockBorder.NONE,
    palette = CourseBlockPalette.STRIP,
    stripStartPadding = 4.dp,
    featherRim = true,
    metaDividerThickness = 0.5.dp,
    metaDividerAlpha = 0.10f
)

internal val softSettingsRowTokens = AppSettingsRowTokens(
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
    letterSpacing = 0.5.sp,
    uppercase = false,
    color = SettingsLabelColor.SECONDARY,
    startPadding = 8.dp
)

internal val softSettingsUserRowTokens = AppSettingsUserRowTokens(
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

internal val softSettingsPageTokens = AppSettingsPageTokens(
    topBar = SettingsTopBar.NONE,
    centerContent = true
)

// ============================================================================
// 柔绘材质（焕新版）：纯净水彩三色漫射晕染 + 丝绸羽化边缘 + 极轻软影
// 彻底去除旧版密集点阵波点与重弧线水印，大幅提升画面纯净度与绘制性能。
// ============================================================================

@Composable
fun Modifier.softWash(
    intensity: Float = 1f,
    tint: Color = appColors().primary
): Modifier {
    val isDark = LocalIsDarkTheme.current
    val base = appColors().pageBg
    val k = intensity.coerceIn(0f, 1.5f)
    val a = if (isDark) 0.42f * k else 1f * k
    val warmPeach = if (isDark) SoftSecondaryDark else SoftSecondaryLight
    val mistBlue = if (isDark) Color(0xFF6B9BB5) else SoftInfoLight
    return this.drawBehind {
        drawRect(color = base)
        // ① 左上晨雾青苔轻晕（克制浓度，保持浅色底面纯净）
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    tint.copy(alpha = 0.06f * a),
                    tint.copy(alpha = 0.02f * a),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.14f, size.height * 0.06f),
                radius = size.maxDimension * 0.62f
            )
        )
        // ② 右上暖杏陶粉极轻晕染
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    warmPeach.copy(alpha = 0.045f * a),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.94f, size.height * 0.16f),
                radius = size.maxDimension * 0.52f
            )
        )
        // ③ 左下雾海蓝极轻晕染
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    mistBlue.copy(alpha = 0.03f * a),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.12f, size.height * 0.88f),
                radius = size.maxDimension * 0.50f
            )
        )
    }
}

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
    return this
        .softShadow(shape = shape, elevation = elevation)
        .clip(shape)
        .background(bg)
        .then(if (wash) Modifier.softGlow(shape) else Modifier)
        .softFeatherRim(shape, isDark)
}

@Composable
fun Modifier.softShadow(
    shape: Shape,
    elevation: Dp = 4.dp
): Modifier {
    if (!LocalIsSoftTheme.current) return this
    val tokens = appColors()
    val isDark = LocalIsDarkTheme.current
    val alpha = if (isDark) 0.14f else 0.06f
    return this.shadow(
        elevation = elevation,
        shape = shape,
        clip = false,
        ambientColor = tokens.shadow.copy(alpha = alpha),
        spotColor = tokens.shadow.copy(alpha = alpha)
    )
}

@Composable
fun Modifier.softGlow(shape: Shape): Modifier {
    if (!LocalIsSoftTheme.current) return this
    val isDark = LocalIsDarkTheme.current
    val tint = if (isDark) Color(0xFFC9EDE0) else Color(0xFFFFFDF7)
    val highlightAlpha = if (isDark) 0.04f else 0.22f
    return this.drawBehind {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    tint.copy(alpha = highlightAlpha),
                    tint.copy(alpha = highlightAlpha * 0.28f),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.16f, -size.height * 0.14f),
                radius = size.maxDimension * 0.88f
            )
        )
    }
}

@Composable
fun Modifier.softFeatherRim(shape: Shape, isDark: Boolean = LocalIsDarkTheme.current): Modifier {
    if (!LocalIsSoftTheme.current) return this
    val dir = LocalLayoutDirection.current
    val rimColor = if (isDark) Color(0xFFD5E6DC) else Color(0xFFFFFCF5)
    val topAlpha = if (isDark) 0.12f else 0.42f
    val sideAlpha = if (isDark) 0.06f else 0.20f
    val bottomAlpha = if (isDark) 0.03f else 0.05f
    return this.drawWithContent {
        drawContent()
        fun outlinePath(o: Outline): Path = Path().apply { addOutline(o) }
        val outline = shape.createOutline(size, dir, this)
        drawPath(
            path = outlinePath(outline),
            brush = Brush.verticalGradient(
                colors = listOf(
                    rimColor.copy(alpha = topAlpha),
                    rimColor.copy(alpha = sideAlpha),
                    rimColor.copy(alpha = bottomAlpha)
                )
            ),
            style = Stroke(width = 1.dp.toPx()),
            blendMode = BlendMode.Screen
        )
        val inset = 1.4.dp.toPx()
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
                            rimColor.copy(alpha = topAlpha * 0.30f),
                            rimColor.copy(alpha = sideAlpha * 0.25f),
                            Color.Transparent
                        )
                    ),
                    style = Stroke(width = 1.8.dp.toPx()),
                    blendMode = BlendMode.Screen
                )
            }
        }
    }
}

/**
 * 轻量水彩晕染肌理（焕新版）：彻底移除旧版密集波点网格与粗重弧线，
 * 仅在右下角叠一层极柔的青苔/陶粉双色水彩轻晕，保持纯净通透的呼吸感。
 */
@Composable
fun Modifier.softTexture(shape: Shape): Modifier {
    if (!LocalIsSoftTheme.current) return this
    val isDark = LocalIsDarkTheme.current
    val primary = appColors().primary
    val secondary = if (isDark) SoftSecondaryDark else SoftSecondaryLight
    val washAlpha = if (isDark) 0.045f else 0.055f
    return this.drawWithCache {
        val brushPrimary = Brush.radialGradient(
            colors = listOf(primary.copy(alpha = washAlpha), Color.Transparent),
            center = Offset(size.width * 0.88f, size.height * 0.82f),
            radius = size.maxDimension * 0.52f
        )
        val brushSecondary = Brush.radialGradient(
            colors = listOf(secondary.copy(alpha = washAlpha * 0.72f), Color.Transparent),
            center = Offset(size.width * 0.14f, size.height * 0.12f),
            radius = size.maxDimension * 0.44f
        )
        onDrawBehind {
            drawRect(brush = brushPrimary)
            drawRect(brush = brushSecondary)
        }
    }
}

@Composable
fun softTypography(): Typography = Typography(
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
