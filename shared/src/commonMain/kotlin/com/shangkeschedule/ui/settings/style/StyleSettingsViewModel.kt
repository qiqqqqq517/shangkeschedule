package com.shangkeschedule.ui.settings.style

import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.style_demo_conflict_a
import shangkeschedule.shared.generated.resources.style_demo_conflict_b
import shangkeschedule.shared.generated.resources.style_demo_early_morning
import shangkeschedule.shared.generated.resources.style_demo_late_night_seminar
import shangkeschedule.shared.generated.resources.style_demo_position
import shangkeschedule.shared.generated.resources.style_demo_precise_rendering
import shangkeschedule.shared.generated.resources.style_demo_regular_course
import shangkeschedule.shared.generated.resources.style_demo_teacher
import org.jetbrains.compose.resources.getString
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shangkeschedule.data.db.main.Course
import com.shangkeschedule.data.db.main.CourseWithWeeks
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.data.model.DualColor
import com.shangkeschedule.data.model.ScheduleGridStyle
import com.shangkeschedule.data.model.schedule_style.BorderTypeProto
import com.shangkeschedule.data.model.schedule_style.ScheduleModeProto
import com.shangkeschedule.data.repository.AppSettingsRepository
import com.shangkeschedule.data.repository.StyleSettingsRepository
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.ui.schedule.MergedCourseBlock
import com.shangkeschedule.ui.schedule.WeeklyScheduleUiState
import com.shangkeschedule.ui.schedule.components.ScheduleGridStyleComposed
import com.shangkeschedule.ui.schedule.components.ScheduleGridStyleComposed.Companion.toComposedStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import org.koin.core.annotation.KoinViewModel
import org.koin.core.annotation.Named
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

private const val TAG = "StyleSettingsViewModel"

@OptIn(ExperimentalUuidApi::class)
@KoinViewModel
class StyleSettingsViewModel(
    private val styleRepository: StyleSettingsRepository,
    private val appSettingsRepository: AppSettingsRepository,
    private val fileSystem: FileSystem,
    @Named("FilesDir") private val filesDir: Path
) : ViewModel() {

    // 订阅样式设置
    // 优先使用内存缓存作为初始值，避免进入外观设置页时的加载闪烁
    val styleState: StateFlow<ScheduleGridStyleComposed> = styleRepository.styleFlow
        .map { it.toComposedStyle() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = (styleRepository.getCachedStyle() ?: ScheduleGridStyle.DEFAULT).toComposedStyle()
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val demoUiState: StateFlow<WeeklyScheduleUiState> = appSettingsRepository.getAppSettings()
        .flatMapLatest { settings ->
            val configFlow = settings.currentCourseTableId.let { tableId ->
                appSettingsRepository.getCourseTableConfigFlow(tableId)
            }

            combine(configFlow, styleRepository.styleFlow) { config, currentStyle ->
                val dummyTableId = Uuid.random().toString()
                val is24HourMode = currentStyle.scheduleMode == ScheduleModeProto.TIME_24H_MODE
                val todayDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date

                WeeklyScheduleUiState(
                    style = currentStyle.toComposedStyle(),
                    currentMergedCourses = createDemoCourses(dummyTableId, is24HourMode),
                    timeSlots = createDemoTimeSlots(dummyTableId),
                    showWeekends = config?.showWeekends ?: true,
                    totalWeeks = 20,
                    isSemesterSet = true,
                    semesterStartDate = todayDate,
                    firstDayOfWeek = 1,
                    currentWeekNumber = 1
                )
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = WeeklyScheduleUiState(showWeekends = true)
        )

    // --- 背景壁纸管理 API (完善的垃圾处理) ---

    /**
     * 更新或设置壁纸
     * 优化：直接接收裁切/压缩后的图片字节数组 (ByteArray)，避免在 ViewModel 中处理 UI 层的 ImageBitmap
     */
    fun saveCroppedWallpaper(imageBytes: ByteArray) = viewModelScope.launch(Dispatchers.IO) {
        try {
            val currentStyle = styleRepository.getStyleOnce()
            val currentPath = currentStyle.backgroundImagePath ?: ""

            val newFileName = "wallpaper_${Uuid.random()}.jpg"
            val newFile = filesDir / newFileName

            // 先写新文件 → 更新路径 → 最后删旧文件，与 saveProfileAvatar 是同一套
            // "先写新、再删旧"顺序。原实现先删旧：一旦写入抛异常、或进程在这两步之间被杀，
            // 用户原有壁纸会被永久销毁，而数据库里仍指向已删除的旧路径（背景变空白）。
            // 直接将字节写入文件
            fileSystem.write(newFile) {
                write(imageBytes)
            }

            styleRepository.setBackgroundImagePath(newFile.toString())

            if (currentPath.isNotEmpty()) {
                val oldPath = currentPath.toPath()
                if (fileSystem.exists(oldPath)) {
                    fileSystem.delete(oldPath)
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e(TAG, "保存壁纸失败", e)
        }
    }

    /**
     * 彻底移除壁纸
     * 逻辑：根据数据库记录的路径删除物理文件，然后清空记录。
     */
    fun removeWallpaper() = viewModelScope.launch(Dispatchers.IO) {
        try {
            val currentStyle = styleRepository.getStyleOnce()
            val pathStr = currentStyle.backgroundImagePath ?: ""

            if (pathStr.isNotEmpty()) {
                val path = pathStr.toPath()
                if (fileSystem.exists(path)) {
                    fileSystem.delete(path)
                }
            }
            styleRepository.setBackgroundImagePath("")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e(TAG, "移除壁纸失败", e)
        }
    }

    /**
     * 恢复默认设置 (但保护/保留壁纸)
     * 调用 Repository 中特殊处理过的重置函数，保留当前的背景图路径。
     */
    fun resetStyleSettings() = viewModelScope.launch {
        styleRepository.resetAllStyleSettingsExceptWallpaper()
    }

    // --- 尺寸与边距 API ---
    fun updateSectionHeight(height: Float) = viewModelScope.launch { styleRepository.setSectionHeight(height) }
    fun updateTimeColumnWidth(width: Float) = viewModelScope.launch { styleRepository.setTimeColumnWidth(width) }

    /** 更新日表头高度 (DayHeader) */
    fun updateDayHeaderHeight(height: Float) = viewModelScope.launch {
        styleRepository.setDayHeaderHeight(height)
    }

    fun updateCornerRadius(radius: Float) = viewModelScope.launch { styleRepository.setCourseBlockCornerRadius(radius) }
    fun updateOuterPadding(padding: Float) = viewModelScope.launch { styleRepository.setCourseBlockOuterPadding(padding) }

    /** 更新课程块内部填充 (InnerPadding) */
    fun updateInnerPadding(padding: Float) = viewModelScope.launch {
        styleRepository.setCourseBlockInnerPadding(padding)
    }

    /** 课程块不透明度：夹到 [ScheduleGridStyle.MIN_BLOCK_ALPHA]..1，避免写进「透明方块」区间。 */
    fun updateAlpha(alpha: Float) = viewModelScope.launch {
        styleRepository.setCourseBlockAlpha(alpha.coerceIn(ScheduleGridStyle.MIN_BLOCK_ALPHA, 1f))
    }

    // --- UI 渲染开关 API ---

    /** 更新是否隐藏网格线 */
    fun updateHideGridLines(hide: Boolean) = viewModelScope.launch {
        styleRepository.setHideGridLines(hide)
    }

    /** 更新是否隐藏左侧时间列的具体时间 */
    fun updateHideSectionTime(hide: Boolean) = viewModelScope.launch {
        styleRepository.setHideSectionTime(hide)
    }

    /** 更新是否隐藏星期栏下的日期 */
    fun updateHideDateUnderDay(hide: Boolean) = viewModelScope.launch {
        styleRepository.setHideDateUnderDay(hide)
    }

    /** 更新是否在课程块内显示开始时间 */
    fun updateShowStartTime(show: Boolean) = viewModelScope.launch {
        styleRepository.setShowStartTime(show)
    }

    /** 更新课表时间段展示模式（传统节次模式 vs 24小时绝对时间轴模式） */
    fun updateScheduleMode(mode: ScheduleModeProto) = viewModelScope.launch {
        styleRepository.setScheduleMode(mode)
    }

    /** * 更新课程块字体的缩放比例
     * @param scale 缩放倍数，通常范围在 0.5 - 2.0 之间
     */
    fun updateCourseBlockFontScale(scale: Float) = viewModelScope.launch {
        styleRepository.setCourseBlockFontScale(scale)
    }

    /** 更新是否隐藏课程块内的上课地点 */
    fun updateHideLocation(hide: Boolean) = viewModelScope.launch {
        styleRepository.setHideLocation(hide)
    }

    /** 更新是否隐藏课程块内的授课老师 */
    fun updateHideTeacher(hide: Boolean) = viewModelScope.launch {
        styleRepository.setHideTeacher(hide)
    }

    /** 更新是否移除地点前的 "@" 符号 */
    fun updateRemoveLocationAt(remove: Boolean) = viewModelScope.launch {
        styleRepository.setRemoveLocationAt(remove)
    }

    /** 更新文字是否水平居中 */
    fun updateTextAlignCenterHorizontal(center: Boolean) = viewModelScope.launch {
        styleRepository.setTextAlignCenterHorizontal(center)
    }

    /** 更新文字是否垂直居中 */
    fun updateTextAlignCenterVertical(center: Boolean) = viewModelScope.launch {
        styleRepository.setTextAlignCenterVertical(center)
    }

    /** 更新课程块边框类型 (无/实线/虚线) */
    fun updateBorderType(type: BorderTypeProto) = viewModelScope.launch {
        styleRepository.setBorderType(type)
    }

    /** 更新页面网格文字颜色 */
    fun updatePageTextColor(color: Color?) = viewModelScope.launch {
        styleRepository.setPageTextColor(color)
    }

    /** 更新课程块内部文字颜色 */
    fun updateCourseTextColor(color: Color?) = viewModelScope.launch {
        styleRepository.setCourseTextColor(color)
    }

    /**
     * 更新普通课程的主色
     * @param index UI 传递过来的颜色索引
     * @param color 新颜色
     * @param isDark 是否为深色模式下的颜色
     */
    fun updatePrimaryColor(index: Int, color: Color, isDark: Boolean) = viewModelScope.launch {
        // 1. 获取当前 Repository 中最新的样式快照
        val currentStyle = styleRepository.getStyleOnce()
        // 2. 将 Proto 转出的 List 转换为 MutableList 以便修改
        val updatedMaps = currentStyle.courseColorMaps.toMutableList()

        // 3. 安全检查：如果索引越界（比如初始列表为空），则填充默认值
        if (index >= updatedMaps.size) {
            repeat(index - updatedMaps.size + 1) {
                // 功能色（豁免声明）：越界占位用的中性灰，会被用户随即选择的颜色覆盖
                updatedMaps.add(DualColor(light = Color.Gray, dark = Color.Gray))
            }
        }

        // 4. 更新对应索引位置的颜色
        val oldPair = updatedMaps[index]
        updatedMaps[index] = if (isDark) {
            oldPair.copy(dark = color)
        } else {
            oldPair.copy(light = color)
        }

        // 5. 调用 Repository 的 setCourseColorMaps 接口写回 DataStore
        styleRepository.setCourseColorMaps(updatedMaps)
    }

    /**
     * 一键重置课程配色：把颜色池恢复为「当前主题预设」的配色。
     *
     * 主题预设配色在切换主题时会被快照写入 DataStore（见 `StyleSettingsRepository.applyStylePreset`），
     * 预设后续若更新，老用户读到的仍是旧快照；此入口让用户随时手动拉回预设配色。
     * 只重置颜色池，不动圆角 / 间距 / 壁纸等其它个性化项。
     */
    fun resetCourseColorMaps() = viewModelScope.launch {
        val preset = appSettingsRepository.getAppSettingsOnce().themePreset
        styleRepository.setCourseColorMaps(preset.gridStyle.courseColorMaps)
    }

    private suspend fun createDemoCourses(dummyTableId: String, is24HourMode: Boolean): List<MergedCourseBlock> {
        return if (is24HourMode) {
            listOf(
                // 24小时绝对时间模式：全部是自定义时间（自由时间），需要携带具体的时间字符串
                createBlock(
                    tableId = dummyTableId, day = 1, start = 0.0f, end = 1.75f, name = getString(Res.string.style_demo_late_night_seminar),
                    startSection = null, endSection = null,
                    isCustomTime = true, customStartTime = "00:00", customEndTime = "00:45",
                    colorInt = 0
                ),
                createBlock(
                    tableId = dummyTableId, day = 2, start = 0.5f, end = 2.0f, name = getString(Res.string.style_demo_early_morning),
                    startSection = null, endSection = null,
                    isCustomTime = true, customStartTime = "01:00", customEndTime = "02:00",
                    colorInt = 1
                )
            )
        } else {
            listOf(
                // 传统节次模式 1：标准节次课程（对应第1节到第2节），isCustomTime 为 false，不传时间字符串
                createBlock(
                    tableId = dummyTableId, day = 1, start = 0f, end = 2f, name = getString(Res.string.style_demo_regular_course),
                    startSection = 1, endSection = 2,
                    isCustomTime = false, customStartTime = null, customEndTime = null,
                    colorInt = 0
                ),
                // 传统节次模式 2：精准自由时间演示（在传统表格里按绝对时间乱飞的非标准课程），isCustomTime 为 true
                createBlock(
                    tableId = dummyTableId, day = 2, start = 0.618f, end = 2.5f, name = getString(Res.string.style_demo_precise_rendering),
                    startSection = null, endSection = null,
                    isCustomTime = true, customStartTime = "09:15", customEndTime = "11:05",
                    colorInt = 1
                ),
                // 传统节次模式 3：冲突课程 A（标准节次课程，对应第1节到第3节）
                createBlock(
                    tableId = dummyTableId, day = 3, start = 0f, end = 3f, name = getString(Res.string.style_demo_conflict_a),
                    startSection = 1, endSection = 3,
                    isCustomTime = false, customStartTime = null, customEndTime = null,
                    subColumn = 0f, totalColumns = 2f,
                    colorInt = 2
                ),
                // 传统节次模式 4：冲突课程 B（标准节次课程，对应第2节到第3节，非当前周降级显示）
                createBlock(
                    tableId = dummyTableId, day = 3, start = 1f, end = 3f, name = getString(Res.string.style_demo_conflict_b),
                    startSection = 2, endSection = 3,
                    isCustomTime = false, customStartTime = null, customEndTime = null,
                    subColumn = 1f, totalColumns = 2f,
                    isNonCurrentWeek = true,
                    colorInt = 3
                )
            )
        }
    }

    private suspend fun createBlock(
        tableId: String,
        day: Int,
        start: Float,
        end: Float,
        name: String,
        startSection: Int?,
        endSection: Int?,
        isCustomTime: Boolean,
        customStartTime: String?,
        customEndTime: String?,
        subColumn: Float = 0f,
        totalColumns: Float = 1f,
        isNonCurrentWeek: Boolean = false,
        colorInt: Int
    ): MergedCourseBlock {
        val course = Course(
            id = Uuid.random().toString(),
            courseTableId = tableId,
            name = name,
            teacher = getString(Res.string.style_demo_teacher),
            position = getString(Res.string.style_demo_position),
            day = day,
            startSection = startSection,
            endSection = endSection,
            isCustomTime = isCustomTime,
            customStartTime = customStartTime,
            customEndTime = customEndTime,
            colorInt = colorInt,
            remark = ""
        )

        return MergedCourseBlock(
            day = day,
            startSection = start,
            endSection = end,
            courses = listOf(CourseWithWeeks(course, emptyList())),
            needsProportionalRendering = isCustomTime,
            isVisualDemoted = isNonCurrentWeek,
            nonActiveRanges = listOf(subColumn to totalColumns)
        )
    }

    private fun createDemoTimeSlots(dummyTableId: String): List<TimeSlot> = listOf(
        TimeSlot(1, "08:20", "09:05", dummyTableId),
        TimeSlot(2, "09:15", "10:00", dummyTableId),
        TimeSlot(3, "10:20", "11:05", dummyTableId),
        TimeSlot(4, "11:15", "12:00", dummyTableId),
        TimeSlot(5, "14:00", "14:45", dummyTableId),
        TimeSlot(6, "14:55", "15:40", dummyTableId),
        TimeSlot(7, "16:00", "16:45", dummyTableId),
        TimeSlot(8, "16:55", "17:40", dummyTableId)
    )
}
