package com.shangkeschedule.ui.settings.style

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.shangkeschedule.ui.components.AppAlertDialog
import com.shangkeschedule.data.model.ScheduleGridStyle
import com.shangkeschedule.data.model.schedule_style.BorderTypeProto
import com.shangkeschedule.data.model.schedule_style.ScheduleModeProto
import com.shangkeschedule.ui.components.AdvancedColorPicker
import com.shangkeschedule.ui.components.AppDangerDialog
import com.shangkeschedule.ui.components.AppDialogActions
import com.shangkeschedule.ui.components.AppGlassBottomSheet
import com.shangkeschedule.ui.components.AppSectionHeader
import com.shangkeschedule.ui.components.AppSegmentedControl
import com.shangkeschedule.ui.components.AppTextField
import com.shangkeschedule.ui.components.ColorPickerConfig
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appIconSize
import com.shangkeschedule.ui.theme.appShapes
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import dev.chrisbanes.haze.HazeState
import com.shangkeschedule.ui.schedule.MergedCourseBlock
import com.shangkeschedule.ui.schedule.WeeklyScheduleUiState
import com.shangkeschedule.ui.schedule.components.ScheduleGrid
import com.shangkeschedule.ui.schedule.components.ScheduleGridActions
import com.shangkeschedule.ui.schedule.components.ScheduleGridStyleComposed
import com.shangkeschedule.ui.schedule.components.ScheduleGridViewState
import com.shangkeschedule.ui.schedule.components.rememberScheduleGridState
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.action_cancel
import shangkeschedule.shared.generated.resources.a11y_edit
import shangkeschedule.shared.generated.resources.action_confirm
import shangkeschedule.shared.generated.resources.action_reset
import shangkeschedule.shared.generated.resources.action_reset_style
import shangkeschedule.shared.generated.resources.border_type_dashed
import shangkeschedule.shared.generated.resources.border_type_solid
import shangkeschedule.shared.generated.resources.desc_wallpaper_set
import shangkeschedule.shared.generated.resources.desc_wallpaper_unset
import shangkeschedule.shared.generated.resources.dialog_reset_message
import shangkeschedule.shared.generated.resources.dialog_reset_title
import shangkeschedule.shared.generated.resources.format_week_display
import shangkeschedule.shared.generated.resources.image_24px
import shangkeschedule.shared.generated.resources.label_border_type
import shangkeschedule.shared.generated.resources.label_corner_radius
import shangkeschedule.shared.generated.resources.label_day_header_height
import shangkeschedule.shared.generated.resources.label_font_scale
import shangkeschedule.shared.generated.resources.label_hide_date_under_day
import shangkeschedule.shared.generated.resources.label_hide_grid_lines
import shangkeschedule.shared.generated.resources.label_hide_location
import shangkeschedule.shared.generated.resources.label_hide_section_time
import shangkeschedule.shared.generated.resources.label_hide_teacher
import shangkeschedule.shared.generated.resources.label_inner_padding
import shangkeschedule.shared.generated.resources.label_none
import shangkeschedule.shared.generated.resources.label_opacity
import shangkeschedule.shared.generated.resources.label_outer_padding
import shangkeschedule.shared.generated.resources.label_range
import shangkeschedule.shared.generated.resources.label_remove_location_at
import shangkeschedule.shared.generated.resources.label_schedule_mode_24h
import shangkeschedule.shared.generated.resources.label_section_height
import shangkeschedule.shared.generated.resources.label_show_start_time
import shangkeschedule.shared.generated.resources.label_text_align_center_h
import shangkeschedule.shared.generated.resources.label_text_align_center_v
import shangkeschedule.shared.generated.resources.label_time_column_width
import shangkeschedule.shared.generated.resources.label_wallpaper
import shangkeschedule.shared.generated.resources.placeholder_input_value
import shangkeschedule.shared.generated.resources.refresh_24px
import shangkeschedule.shared.generated.resources.status_not_set
import shangkeschedule.shared.generated.resources.style_category_course_block
import shangkeschedule.shared.generated.resources.style_category_grid_size
import shangkeschedule.shared.generated.resources.style_category_interface
import kotlin.math.roundToInt
import kotlin.time.Clock

@Composable
fun SettingsListContent(
    currentStyle: ScheduleGridStyleComposed,
    viewModel: StyleSettingsViewModel,
    onWallpaperClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxSize(),
    scrollable: Boolean = true,
    /**
     * 当前被按住的滑块 id（v4.75.12）。非 null 时：其余条目 `alpha = 0f` 隐藏。
     *
     * ★为什么用 alpha 而不是 `if` 条件移除：按下瞬间会切换可见性，若条件移除节点，
     * 正在拖动的 Slider 节点会被 dispose，手势当场中断、值跳变。这里只改不透明度、
     * **完全不动布局尺寸**，保证拖动手感与滑块位置零变化。
     */
    activeSliderId: String? = null,
    /** 滑块按下 / 松开回调（v4.75.12）：true = 按下，false = 松开或手势取消。 */
    onSliderDragState: ((String, Boolean) -> Unit)? = null
) {
    var showResetDialog by remember { mutableStateOf(false) }

    // 非当前滑块时全部隐藏；按下期间仅 alpha 变化，尺寸恒定。
    //
    // ★ alpha(0f) 的条目**仍然会被命中并响应点击**（Compose 的 alpha 不影响命中测试），
    // 若只靠透明隐藏，用户在专注预览态点「看不见」的位置仍会误触发那一项
    // （实测：在圆角滑块全屏时点下方内部填充所在位置，会跳去调节内部填充）。
    //
    // ★ 修法不是在这里挂 pointerInput 吞事件：Compose 指针事件是**叶子优先**分发，
    // 挂在父级（SliderItem 根 Column）上的 pointerInput 永远晚于内部 Slider 收到事件，
    // 拦不住任何东西，还会因"父级消费"打断当前滑块（实测滑块直接拖不动）。
    // 正确位置见 StyleSliderItem 内部：把「是否允许响应按下」作为参数传下去，
    // 由 Slider **自己的** pointerInput 判断，隐藏项直接不上报、不响应。
    val dimmed = Modifier.alpha(if (activeSliderId == null) 1f else 0f)
    fun visOf(id: String): Modifier = if (activeSliderId == null || activeSliderId == id) {
        Modifier
    } else {
        Modifier.alpha(0f)
    }

    /** v4.76.3：是否为专注预览态下的「当前滑块」（决定是否加毛玻璃底衬）。 */
    fun isFocused(id: String): Boolean = activeSliderId == id

    /**
     * v4.76.4：预览态下只有当前滑块可交互；隐藏滑块必须停用，否则落在其位置的点击
     * 会被它接走并把activeSliderId 切过去。无预览态时全部可交互。
     */
    fun interactiveOf(id: String): Boolean = activeSliderId == null || activeSliderId == id

    if (showResetDialog) {
        // 危险操作统一走 AppDangerDialog（危险色胶囊确认钮）
        AppDangerDialog(
            onDismissRequest = { showResetDialog = false },
            title = stringResource(Res.string.dialog_reset_title),
            text = stringResource(Res.string.dialog_reset_message),
            confirmText = stringResource(Res.string.action_confirm),
            onConfirm = {
                viewModel.resetStyleSettings()
                showResetDialog = false
            },
            dismissText = stringResource(Res.string.action_cancel),
            onDismiss = { showResetDialog = false }
        )
    }

    val contentModifier = if (scrollable) {
        modifier.verticalScroll(rememberScrollState())
    } else {
        modifier
    }

    Column(
        modifier = contentModifier.padding(appSpacing().pageHorizontal),
        verticalArrangement = Arrangement.spacedBy(appSpacing().listGap)
    ) {
        OutlinedButton(
            onClick = { showResetDialog = true },
            modifier = Modifier.fillMaxWidth().then(dimmed),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = appColors().danger),
            border = BorderStroke(1.dp, appColors().danger.copy(alpha = RESET_BORDER_ALPHA))
        ) {
            Text(stringResource(Res.string.action_reset_style))
        }

        AppSectionHeader(stringResource(Res.string.style_category_interface), modifier = dimmed)
        WallpaperItem(
            path = currentStyle.backgroundImagePath,
            onClick = onWallpaperClick,
            onLongClick = { viewModel.removeWallpaper() },
            modifier = dimmed
        )
        StyleSwitchItem(
            label = stringResource(Res.string.label_schedule_mode_24h),
            checked = currentStyle.scheduleMode == ScheduleModeProto.TIME_24H_MODE,
            modifier = dimmed
        ) { isChecked ->
            val targetMode = if (isChecked) {
                ScheduleModeProto.TIME_24H_MODE
            } else {
                ScheduleModeProto.SECTION_MODE
            }
            viewModel.updateScheduleMode(targetMode)
        }
        StyleSwitchItem(
            stringResource(Res.string.label_hide_section_time),
            currentStyle.hideSectionTime,
            modifier = dimmed
        ) { viewModel.updateHideSectionTime(it) }
        StyleSwitchItem(
            stringResource(Res.string.label_hide_date_under_day),
            currentStyle.hideDateUnderDay,
            modifier = dimmed
        ) { viewModel.updateHideDateUnderDay(it) }
        StyleSwitchItem(
            label = stringResource(Res.string.label_hide_grid_lines),
            checked = currentStyle.hideGridLines,
            modifier = dimmed
        ) { viewModel.updateHideGridLines(it) }

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 4.dp).then(dimmed),
            color = appColors().divider,
            thickness = 0.5.dp
        )

        AppSectionHeader(stringResource(Res.string.style_category_grid_size), modifier = dimmed)
        GridSizeStyleSliders(
            currentStyle = currentStyle,
            viewModel = viewModel,
            activeSliderId = activeSliderId,
            onSliderDragState = onSliderDragState
        )

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 4.dp).then(dimmed),
            color = appColors().divider,
            thickness = 0.5.dp
        )

        AppSectionHeader(stringResource(Res.string.style_category_course_block), modifier = dimmed)
        CourseBlockStyleControls(
            currentStyle = currentStyle,
            viewModel = viewModel,
            dimmed = dimmed,
            activeSliderId = activeSliderId,
            onSliderDragState = onSliderDragState
        )
        Spacer(modifier = Modifier.height(appSpacing().contentBottom))
    }
}

private const val RESET_BORDER_ALPHA = 0.5f
private const val COLOR_INDEX_TEXT_ALPHA = 0.6f
private const val UNSET_STATUS_TEXT_ALPHA = 0.6f
private const val UNSET_WALLPAPER_ICON_ALPHA = 0.5f
private const val DAYS_IN_WEEK_LAST_INDEX = 6

@Composable
private fun GridSizeStyleSliders(
    currentStyle: ScheduleGridStyleComposed,
    viewModel: StyleSettingsViewModel,
    activeSliderId: String?,
    onSliderDragState: ((String, Boolean) -> Unit)?
) {
    fun visOf(id: String): Modifier =
        if (activeSliderId == null || activeSliderId == id) Modifier else Modifier.alpha(0f)

    fun isFocused(id: String): Boolean = activeSliderId == id
    fun interactiveOf(id: String): Boolean = activeSliderId == null || activeSliderId == id

    StyleSliderItem(
        stringResource(Res.string.label_section_height), currentStyle.sectionHeight.value, 40f..120f,
        sliderId = "section_height",
        onDragStateChange = onSliderDragState?.let { cb -> { active: Boolean -> cb("section_height", active) } },
        modifier = visOf("section_height"),
        isFocused = isFocused("section_height"),
        isInteractive = interactiveOf("section_height")
    ) { viewModel.updateSectionHeight(it) }
    StyleSliderItem(
        stringResource(Res.string.label_time_column_width), currentStyle.timeColumnWidth.value, 20f..80f,
        sliderId = "time_column_width",
        onDragStateChange = onSliderDragState?.let { cb -> { active: Boolean -> cb("time_column_width", active) } },
        modifier = visOf("time_column_width"),
        isFocused = isFocused("time_column_width"),
        isInteractive = interactiveOf("time_column_width")
    ) { viewModel.updateTimeColumnWidth(it) }
    StyleSliderItem(
        stringResource(Res.string.label_day_header_height), currentStyle.dayHeaderHeight.value, 30f..80f,
        sliderId = "day_header_height",
        onDragStateChange = onSliderDragState?.let { cb -> { active: Boolean -> cb("day_header_height", active) } },
        modifier = visOf("day_header_height"),
        isFocused = isFocused("day_header_height"),
        isInteractive = interactiveOf("day_header_height")
    ) { viewModel.updateDayHeaderHeight(it) }
}

@Composable
private fun CourseBlockStyleControls(
    currentStyle: ScheduleGridStyleComposed,
    viewModel: StyleSettingsViewModel,
    dimmed: Modifier,
    activeSliderId: String?,
    onSliderDragState: ((String, Boolean) -> Unit)?
) {
    fun visOf(id: String): Modifier =
        if (activeSliderId == null || activeSliderId == id) Modifier else Modifier.alpha(0f)

    fun isFocused(id: String): Boolean = activeSliderId == id
    fun interactiveOf(id: String): Boolean = activeSliderId == null || activeSliderId == id

    StyleSwitchItem(
        stringResource(Res.string.label_show_start_time),
        currentStyle.showStartTime,
        modifier = dimmed
    ) { viewModel.updateShowStartTime(it) }
    StyleSwitchItem(
        stringResource(Res.string.label_hide_location),
        currentStyle.hideLocation,
        modifier = dimmed
    ) { viewModel.updateHideLocation(it) }
    StyleSwitchItem(
        stringResource(Res.string.label_hide_teacher),
        currentStyle.hideTeacher,
        modifier = dimmed
    ) { viewModel.updateHideTeacher(it) }
    StyleSwitchItem(
        stringResource(Res.string.label_remove_location_at),
        currentStyle.removeLocationAt,
        modifier = dimmed
    ) { viewModel.updateRemoveLocationAt(it) }
    StyleSwitchItem(
        stringResource(Res.string.label_text_align_center_h),
        currentStyle.textAlignCenterHorizontal,
        modifier = dimmed
    ) { viewModel.updateTextAlignCenterHorizontal(it) }
    StyleSwitchItem(
        stringResource(Res.string.label_text_align_center_v),
        currentStyle.textAlignCenterVertical,
        modifier = dimmed
    ) { viewModel.updateTextAlignCenterVertical(it) }
    BorderTypeSelector(currentStyle.borderType, modifier = dimmed) { viewModel.updateBorderType(it) }

    StyleSliderItem(
        stringResource(Res.string.label_font_scale), currentStyle.fontScale, 0.5f..2.0f, 0.1f,
        sliderId = "font_scale",
        onDragStateChange = onSliderDragState?.let { cb -> { active: Boolean -> cb("font_scale", active) } },
        modifier = visOf("font_scale"),
        isFocused = isFocused("font_scale"),
        isInteractive = interactiveOf("font_scale")
    ) { viewModel.updateCourseBlockFontScale(it) }
    StyleSliderItem(
        stringResource(Res.string.label_corner_radius), currentStyle.courseBlockCornerRadius.value, 0f..24f, 1f,
        sliderId = "corner_radius",
        onDragStateChange = onSliderDragState?.let { cb -> { active: Boolean -> cb("corner_radius", active) } },
        modifier = visOf("corner_radius"),
        isFocused = isFocused("corner_radius"),
        isInteractive = interactiveOf("corner_radius")
    ) { viewModel.updateCornerRadius(it) }
    StyleSliderItem(
        stringResource(Res.string.label_inner_padding), currentStyle.courseBlockInnerPadding.value, 0f..12f, 1f,
        sliderId = "inner_padding",
        onDragStateChange = onSliderDragState?.let { cb -> { active: Boolean -> cb("inner_padding", active) } },
        modifier = visOf("inner_padding"),
        isFocused = isFocused("inner_padding"),
        isInteractive = interactiveOf("inner_padding")
    ) { viewModel.updateInnerPadding(it) }
    StyleSliderItem(
        stringResource(Res.string.label_outer_padding), currentStyle.courseBlockOuterPadding.value, 0f..8f, 1f,
        sliderId = "outer_padding",
        onDragStateChange = onSliderDragState?.let { cb -> { active: Boolean -> cb("outer_padding", active) } },
        modifier = visOf("outer_padding"),
        isFocused = isFocused("outer_padding"),
        isInteractive = interactiveOf("outer_padding")
    ) { viewModel.updateOuterPadding(it) }
    // 下限 = MIN_BLOCK_ALPHA（0.5）：与读取侧 toCompose() 的夹取保持同一口径。
    StyleSliderItem(
        stringResource(Res.string.label_opacity),
        currentStyle.courseBlockAlpha,
        ScheduleGridStyle.MIN_BLOCK_ALPHA..1f,
        0.05f,
        sliderId = "opacity",
        onDragStateChange = onSliderDragState?.let { cb -> { active: Boolean -> cb("opacity", active) } },
        modifier = visOf("opacity"),
        isFocused = isFocused("opacity"),
        isInteractive = interactiveOf("opacity")
    ) { viewModel.updateAlpha(it) }
}

@Composable
fun BorderTypeSelector(
    currentType: BorderTypeProto,
    modifier: Modifier = Modifier,
    onTypeChange: (BorderTypeProto) -> Unit
) {
    val types = listOf(
        BorderTypeProto.BORDER_TYPE_NONE to stringResource(Res.string.label_none),
        BorderTypeProto.BORDER_TYPE_SOLID to stringResource(Res.string.border_type_solid),
        BorderTypeProto.BORDER_TYPE_DASHED to stringResource(Res.string.border_type_dashed)
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            stringResource(Res.string.label_border_type),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        // 复用全局分段控件（与 24h 模式切换等分段语言一致）
        AppSegmentedControl(
            options = types.map { it.second },
            selectedIndex = types.indexOfFirst { it.first == currentType }.coerceAtLeast(0),
            onSelect = { index -> onTypeChange(types[index].first) }
        )
    }
}

@Composable
fun ColorSchemeSection(
    title: String,
    bgColor: Color,
    isDarkSection: Boolean,
    colors: List<Color>,
    onEditColor: (Int) -> Unit
) {
    // 功能色（豁免声明）：本区块模拟固定浅色/深色取色池背景，文字用纯黑/纯白
    // 是对池底色的对照色，不随主题 token 变化，属有意的功能性固定色。
    val contentColor = if (isDarkSection) Color.White else Color.Black

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(appShapes().chip)
            .background(bgColor)
            .padding(appSpacing().cardInner)
    ) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = contentColor)
        Spacer(modifier = Modifier.height(appSpacing().cardGap))

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(appSpacing().sectionTitleGap)
        ) {
            colors.forEachIndexed { index, color ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // AC2（v3.69.2）：色块可点击打开取色器，但块内没有文字 ——
                    // TalkBack 此前读到「未加标签，可点击」。补「编辑 + 序号」描述与按钮角色，
                    // 序号与下方可见的编号标签一致，用户才能知道自己点的是第几个颜色。
                    val editLabel = stringResource(Res.string.a11y_edit)
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(color)
                            .semantics {
                                contentDescription = "$editLabel ${index + 1}"
                                role = Role.Button
                            }
                            .clickable { onEditColor(index) }
                    )
                    Text(
                        "${index + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(COLOR_INDEX_TEXT_ALPHA),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun ScheduleGridContent(
    style: ScheduleGridStyleComposed,
    demoUiState: WeeklyScheduleUiState
) {
    val today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()) }
    val localDates = remember(demoUiState.firstDayOfWeek) {
        val targetDayOfWeek = DayOfWeek.entries.getOrNull(demoUiState.firstDayOfWeek - 1) ?: DayOfWeek.MONDAY
        var startOfWeek = today
        while (startOfWeek.dayOfWeek != targetDayOfWeek) {
            startOfWeek = startOfWeek.minus(1, DateTimeUnit.DAY)
        }
        (0..DAYS_IN_WEEK_LAST_INDEX).map { startOfWeek.plus(it, DateTimeUnit.DAY) }
    }
    val currentYearString = remember(today) { today.year.toString() }
    val dummyDates = remember(localDates) {
        localDates.map {
            val month = it.month.number.toString().padStart(2, '0')
            val day = it.day.toString().padStart(2, '0')
            "$month/$day"
        }
    }
    val dynamicTodayIndex = remember(localDates) { localDates.indexOf(today) }
    val previewWeekStr = stringResource(Res.string.format_week_display, 1)
    val previewScrollState = rememberScrollState()
    val gridState = rememberScheduleGridState(gridScrollState = previewScrollState)
    val gridViewState = remember(dummyDates, currentYearString, demoUiState, dynamicTodayIndex, previewWeekStr) {
        ScheduleGridViewState(
            dates = dummyDates,
            currentYear = currentYearString,
            currentWeek = previewWeekStr,
            timeSlots = demoUiState.timeSlots,
            mergedCourses = demoUiState.currentMergedCourses,
            showWeekends = demoUiState.showWeekends,
            todayIndex = dynamicTodayIndex,
            firstDayOfWeek = demoUiState.firstDayOfWeek,
            currentSectionIndex = -1
        )
    }

    val gridActions = remember {
        object : ScheduleGridActions {
            override fun onCourseBlockClicked(block: MergedCourseBlock) = Unit
            override fun onGridCellClicked(day: Int, section: Int) = Unit
            override fun onTimeSlotClicked() = Unit
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (style.backgroundImagePath.isNotEmpty()) {
            AsyncImage(
                model = style.backgroundImagePath,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter
            )
        }

        ScheduleGrid(
            state = gridState,
            viewState = gridViewState,
            actions = gridActions,
            style = style,
            modifier = Modifier
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .scrollable(
                    orientation = Orientation.Vertical,
                    state = ScrollableState { delta ->
                        previewScrollState.dispatchRawDelta(-delta)
                        delta
                    },
                    flingBehavior = ScrollableDefaults.flingBehavior()
                )
                .pointerInput(Unit) {
                    detectTapGestures(
                        onLongPress = {},
                        onTap = {}
                    )
                }
        )
    }
}

@Composable
fun StyleSwitchItem(
    label: String,
    checked: Boolean,
    /** 整行修饰符（v4.75.12）：供调用方在拖动滑块期间以 alpha 隐藏本项（不改布局尺寸）。 */
    modifier: Modifier = Modifier,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = modifier.fillMaxWidth().clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        com.shangkeschedule.ui.components.AppSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
fun WallpaperItem(
    path: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasWallpaper = path.isNotEmpty()

    Row(
        modifier = modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(Res.string.label_wallpaper), style = MaterialTheme.typography.bodyMedium)
            Text(
                text = if (hasWallpaper) stringResource(Res.string.desc_wallpaper_set)
                else stringResource(Res.string.desc_wallpaper_unset),
                style = MaterialTheme.typography.labelSmall,
                color = if (hasWallpaper) MaterialTheme.colorScheme.primary else appColors().textSecondary
            )
        }
        Icon(
            imageVector = vectorResource(Res.drawable.image_24px),
            contentDescription = null,
            tint = if (hasWallpaper) {
                MaterialTheme.colorScheme.primary
            } else {
                appColors().divider.copy(alpha = UNSET_WALLPAPER_ICON_ALPHA)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorPickerItem(
    label: String,
    currentColor: Color?,
    onColorChanged: (Color) -> Unit,
    onReset: () -> Unit,
    hazeState: HazeState? = null
) {
    var showSheet by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable { showSheet = true }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)

        if (currentColor != null) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(currentColor)
                    // 批 3：描边色改读 `dividerSoft` token（原 `divider.copy(alpha = 0.2f)` 就地降浓度）
                    .border(1.dp, appColors().dividerSoft, CircleShape)
            )
        } else {
            Text(
                text = stringResource(Res.string.status_not_set),
                style = MaterialTheme.typography.labelMedium,
                color = appColors().textSecondary.copy(alpha = UNSET_STATUS_TEXT_ALPHA)
            )
        }
    }

    if (showSheet) {
        AppGlassBottomSheet(
            hazeState = hazeState,
            onDismissRequest = { showSheet = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, bottom = 40.dp, top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(appSpacing().cardGap)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = appType().emphasisWeight
                    )

                    TextButton(onClick = {
                        onReset()
                        showSheet = false
                    }) {
                        Icon(
                            vectorResource(Res.drawable.refresh_24px),
                            contentDescription = null,
                            modifier = Modifier.size(appIconSize().small)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(Res.string.action_reset))
                    }
                }
                val pickerInitialColor = currentColor ?: MaterialTheme.colorScheme.primary

                AdvancedColorPicker(
                    initialColor = pickerInitialColor,
                    onColorChanged = onColorChanged,
                    config = ColorPickerConfig(
                        showAlpha = false,
                        showInputMode = true
                    )
                )
            }
        }
    }
}
