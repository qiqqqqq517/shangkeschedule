package com.shangkeschedule.ui.settings.style

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shangkeschedule.data.model.DualColor
import com.shangkeschedule.data.model.ScheduleGridStyle
import com.shangkeschedule.data.model.schedule_style.BorderTypeProto
import com.shangkeschedule.data.model.schedule_style.ScheduleModeProto
import com.shangkeschedule.data.repository.AppSettingsRepository
import com.shangkeschedule.data.repository.StyleSettingsRepository
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.tool.runSuspendCatching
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
private const val WALLPAPER_FILE_PREFIX = "wallpaper_"

private fun ownedWallpaperFile(fileSystem: FileSystem, filesDir: Path, rawPath: String): Path? = runCatching {
    if (rawPath.isBlank()) return@runCatching null
    val target = fileSystem.canonicalize(rawPath.toPath())
    val baseDir = fileSystem.canonicalize(filesDir)
    target.takeIf {
        it.parent == baseDir &&
            it.name.startsWith(WALLPAPER_FILE_PREFIX) &&
            fileSystem.metadata(it).isRegularFile
    }
}.getOrNull()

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
                    currentMergedCourses = createStyleDemoCourses(dummyTableId, is24HourMode),
                    timeSlots = createStyleDemoTimeSlots(dummyTableId),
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
        if (imageBytes.isEmpty()) return@launch
        val newFile = filesDir / "${WALLPAPER_FILE_PREFIX}${Uuid.random()}.jpg"
        var writtenNew = false
        var committed = false
        try {
            runSuspendCatching {
                val currentStyle = styleRepository.getStyleOnce()
                val currentPath = currentStyle.backgroundImagePath ?: ""
                fileSystem.createDirectories(filesDir)
                // 先写新文件 → 更新路径 → 最后删经归属校验的旧文件，避免中途失败销毁原壁纸。
                fileSystem.write(newFile) { write(imageBytes) }
                writtenNew = true
                styleRepository.setBackgroundImagePath(newFile.toString())
                committed = true
                val oldFile = ownedWallpaperFile(fileSystem, filesDir, currentPath)
                if (oldFile != null && oldFile != newFile) {
                    runCatching { fileSystem.delete(oldFile) }
                }
            }.onFailure { e ->
                AppLog.e(TAG, "保存壁纸失败", e)
            }
        } finally {
            if (writtenNew && !committed) {
                runCatching { fileSystem.delete(newFile) }
            }
        }
    }

    /**
     * 彻底移除壁纸：先清空路径引用，再删除经归属校验的旧壁纸文件。
     */
    fun removeWallpaper() = viewModelScope.launch(Dispatchers.IO) {
        runSuspendCatching {
            val pathStr = styleRepository.getStyleOnce().backgroundImagePath ?: ""
            styleRepository.setBackgroundImagePath("")
            ownedWallpaperFile(fileSystem, filesDir, pathStr)?.let { oldFile ->
                runCatching { fileSystem.delete(oldFile) }
            }
        }.onFailure { e ->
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
    fun updateOuterPadding(padding: Float) = viewModelScope.launch {
        styleRepository.setCourseBlockOuterPadding(padding)
    }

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
        if (index < 0) return@launch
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
}
