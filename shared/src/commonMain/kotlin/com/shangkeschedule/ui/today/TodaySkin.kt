package com.shangkeschedule.ui.today

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import com.shangkeschedule.ui.theme.LocalIsDarkTheme
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.glacierUiSans
import com.shangkeschedule.ui.theme.inkReadingSerif
import kotlinx.datetime.number
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.today_countdown_label
import shangkeschedule.shared.generated.resources.today_meta_credit
import shangkeschedule.shared.generated.resources.today_meta_room
import shangkeschedule.shared.generated.resources.today_meta_teacher
import shangkeschedule.shared.generated.resources.today_meta_time
import shangkeschedule.shared.generated.resources.today_next_label
import shangkeschedule.shared.generated.resources.today_note_type
import shangkeschedule.shared.generated.resources.today_sections_format
import shangkeschedule.shared.generated.resources.today_sheet_close
import shangkeschedule.shared.generated.resources.today_sheet_edit
import shangkeschedule.shared.generated.resources.today_status_done
import shangkeschedule.shared.generated.resources.today_status_live
import shangkeschedule.shared.generated.resources.today_status_upcoming
import shangkeschedule.shared.generated.resources.today_tomorrow_format
import shangkeschedule.shared.generated.resources.today_type_lab
import shangkeschedule.shared.generated.resources.today_type_theory
import shangkeschedule.shared.generated.resources.today_view_all

internal data class TodayTimelinePalette(
    val gradient: List<Color>,
    val border: Color,
    val title: Color,
    val meta: Color,
    val badgeBg: Color,
    val badgeFg: Color,
    val dot: Color
)

private val MistAltAccentDark = Color(0xFFE6A698)
private val MistAltAccentLight = Color(0xFFB06154)
private val MistAltBgDark = Color(0xFF33211C)
private val MistAltBgLight = Color(0xFFF9E8E2)

internal const val TODAY_FINISHED_COURSE_CONTENT_ALPHA = 1f

@Composable
internal fun refinedTodayPalette(peach: Boolean, material: TodayCardMaterial): TodayTimelinePalette {
    val colors = appColors()
    val isDark = LocalIsDarkTheme.current
    val altAccent: Color
    val altBg: Color
    when (material) {
        TodayCardMaterial.GLASS -> {
            altAccent = colors.info
            altBg = colors.infoSoft
        }
        TodayCardMaterial.SOFT -> {
            altAccent = if (isDark) MistAltAccentDark else MistAltAccentLight
            altBg = if (isDark) MistAltBgDark else MistAltBgLight
        }
        TodayCardMaterial.PAPER -> {
            altAccent = colors.info
            altBg = colors.infoSoft
        }
    }
    val accent = if (peach) altAccent else colors.primary
    return TodayTimelinePalette(
        gradient = listOf(colors.cardBg, colors.cardBg),
        border = colors.divider,
        title = colors.textPrimary,
        meta = colors.textSecondary,
        badgeBg = if (peach) altBg else colors.primarySoft,
        badgeFg = accent,
        dot = accent
    )
}

/** 今日页卡面材质角色（PAPER 书卷 / SOFT 柔绘 / GLASS 通透）。 */
internal enum class TodayCardMaterial {
    PAPER,
    SOFT,
    GLASS,
}

/** 今日页三主题差异参数集合。 */
internal class TodayCardStyle(
    val accent50: Color,
    val accent100: Color,
    val accent500: Color,
    val accent700: Color,
    val accent800: Color,
    val nextCardDark: TodayTimelinePalette,
    val material: TodayCardMaterial,
    val semanticEventColors: Boolean,
    val timelineCardHeroShape: Boolean,
    val titleFont: FontFamily,
    val sectionLabelFont: FontFamily,
    val palettePlain: TodayTimelinePalette,
    val palettePeach: TodayTimelinePalette,
    val statusLive: StringResource,
    val statusDone: StringResource,
    val statusUpcoming: StringResource,
    val metaTime: StringResource,
    val metaRoom: StringResource,
    val metaTeacher: StringResource,
    val metaCredit: StringResource,
    val sheetClose: StringResource,
    val sheetEdit: StringResource,
    val countdownLabel: StringResource,
    val sectionsFormat: StringResource,
    val noteType: StringResource,
    val typeLab: StringResource,
    val typeTheory: StringResource,
)

/** 今日页骨架的三主题差异注入点。 */
internal interface TodaySkin {
    @Composable
    fun cardStyle(): TodayCardStyle

    @Composable
    fun tomorrowDateText(state: TodayUiState.Success): String =
        stringResource(Res.string.today_tomorrow_format, state.tomorrowDate.month.number, state.tomorrowDate.day)

    @Composable
    fun nextLabelText(): String = stringResource(Res.string.today_next_label)

    @Composable
    fun viewAllText(): String = stringResource(Res.string.today_view_all)
}

@Composable
private fun buildTodayCardStyle(
    material: TodayCardMaterial,
    semanticEventColors: Boolean,
    timelineCardHeroShape: Boolean,
    styleFont: FontFamily
): TodayCardStyle {
    val colors = appColors()
    val palettePlain = refinedTodayPalette(peach = false, material = material)
    val palettePeach = refinedTodayPalette(peach = true, material = material)
    val nextCardDark = palettePlain.copy(
        gradient = listOf(colors.cardBgElevated, colors.cardBgElevated)
    )
    return remember(styleFont, palettePlain, palettePeach, nextCardDark) {
        TodayCardStyle(
            accent50 = colors.cardBg,
            accent100 = colors.primarySoft,
            accent500 = colors.primary,
            accent700 = colors.primary,
            accent800 = colors.textPrimary,
            nextCardDark = nextCardDark,
            material = material,
            semanticEventColors = semanticEventColors,
            timelineCardHeroShape = timelineCardHeroShape,
            titleFont = styleFont,
            sectionLabelFont = styleFont,
            palettePlain = palettePlain,
            palettePeach = palettePeach,
            statusLive = Res.string.today_status_live,
            statusDone = Res.string.today_status_done,
            statusUpcoming = Res.string.today_status_upcoming,
            metaTime = Res.string.today_meta_time,
            metaRoom = Res.string.today_meta_room,
            metaTeacher = Res.string.today_meta_teacher,
            metaCredit = Res.string.today_meta_credit,
            sheetClose = Res.string.today_sheet_close,
            sheetEdit = Res.string.today_sheet_edit,
            countdownLabel = Res.string.today_countdown_label,
            sectionsFormat = Res.string.today_sections_format,
            noteType = Res.string.today_note_type,
            typeLab = Res.string.today_type_lab,
            typeTheory = Res.string.today_type_theory,
        )
    }
}

/** 墨卷（INK）：纸感实边框 + 衬线标题。 */
internal object InkTodaySkin : TodaySkin {
    @Composable
    override fun cardStyle(): TodayCardStyle = buildTodayCardStyle(
        material = TodayCardMaterial.PAPER,
        semanticEventColors = false,
        timelineCardHeroShape = false,
        styleFont = inkReadingSerif()
    )
}

/** 松雾（MIST）：mistShadow/mistFeatherRim 材质 + 语义事件色。 */
internal object MistTodaySkin : TodaySkin {
    @Composable
    override fun cardStyle(): TodayCardStyle = buildTodayCardStyle(
        material = TodayCardMaterial.SOFT,
        semanticEventColors = true,
        timelineCardHeroShape = true,
        styleFont = glacierUiSans()
    )
}

/** 冰川（GLACIER）：玻璃高光描边 + heroCard 卡形。 */
internal object GlacierTodaySkin : TodaySkin {
    @Composable
    override fun cardStyle(): TodayCardStyle = buildTodayCardStyle(
        material = TodayCardMaterial.GLASS,
        semanticEventColors = false,
        timelineCardHeroShape = true,
        styleFont = glacierUiSans()
    )
}
