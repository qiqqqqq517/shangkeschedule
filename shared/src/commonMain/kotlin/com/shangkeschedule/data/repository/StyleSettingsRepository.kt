package com.shangkeschedule.data.repository

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.datastore.core.DataStore
import androidx.datastore.core.okio.OkioSerializer
import com.shangkeschedule.data.model.AppThemePreset
import com.shangkeschedule.data.model.DualColor
import com.shangkeschedule.data.model.ScheduleGridStyle
import com.shangkeschedule.data.model.schedule_style.BorderTypeProto
import com.shangkeschedule.data.model.schedule_style.ScheduleGridStyleProto
import com.shangkeschedule.data.model.schedule_style.ScheduleModeProto
import com.shangkeschedule.data.model.toCompose
import com.shangkeschedule.data.model.toProto
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.tool.appCoroutineExceptionHandler
import com.shangkeschedule.tool.runSuspendCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import okio.BufferedSink
import okio.BufferedSource
import org.koin.core.annotation.Single

/** DataStore 文件名常量 */
const val SCHEDULE_STYLE_DATASTORE_FILE_NAME = "schedule_style_settings.pb"

/**
 * 已知的「历史预设调色板」→ 当前主题预设。
 *
 * 用途见 [StyleSettingsRepository.upgradeLegacyPresetPalette]：把老用户 DataStore 里快照的旧配色
 * 升级为当前预设配色。
 *
 * 历史预设调色板全部平滑迁移至当前三大主题（冰川 GLACIER / 松雾 MIST / 墨卷 INK）。
 */
private val LEGACY_PRESET_PALETTES: List<Pair<List<DualColor>, AppThemePreset>> = listOf(
    // 历史旧 12 色（赤陶/珊瑚/红/玫瑰等暖色色差偏小）
    listOf(
        DualColor(Color(0x40C96442), Color(0xFFC96442)),
        DualColor(Color(0x409C87F5), Color(0xFF9C87F5)),
        DualColor(Color(0x40788C5D), Color(0xFF788C5D)),
        DualColor(Color(0x40E88672), Color(0xFFE88672)),
        DualColor(Color(0x40A8863C), Color(0xFFA8863C)),
        DualColor(Color(0x405A8FB0), Color(0xFF5A8FB0)),
        DualColor(Color(0x40D65450), Color(0xFFD65450)),
        DualColor(Color(0x407A8A4F), Color(0xFF7A8A4F)),
        DualColor(Color(0x405F9A5A), Color(0xFF5F9A5A)),
        DualColor(Color(0x40D86485), Color(0xFFD86485)),
        DualColor(Color(0x409A6B4E), Color(0xFF9A6B4E)),
        DualColor(Color(0x404E8F8A), Color(0xFF4E8F8A)),
    ) to AppThemePreset.GLACIER,
    // 历史 20 色（赤红/赭石/琥珀环绕色盘）
    listOf(
        DualColor(Color(0x40913030), Color(0xFFD04343)),
        DualColor(Color(0x40EE4B04), Color(0xFF9B4A27)),
        DualColor(Color(0x40FFA51D), Color(0xFFD09843)),
        DualColor(Color(0x40E5DA76), Color(0xFF9B8F27)),
        DualColor(Color(0x405E7502), Color(0xFFB4D043)),
        DualColor(Color(0x4088F31E), Color(0xFF619B27)),
        DualColor(Color(0x406BAF5B), Color(0xFF5FD043)),
        DualColor(Color(0x4026FF3B), Color(0xFF279B32)),
        DualColor(Color(0x4002B048), Color(0xFF43D07C)),
        DualColor(Color(0x4001593F), Color(0xFF279B78)),
        DualColor(Color(0x401EC0C0), Color(0xFF43D0D0)),
        DualColor(Color(0x406FD4FF), Color(0xFF27789B)),
        DualColor(Color(0x400062F1), Color(0xFF437CD0)),
        DualColor(Color(0x404A5191), Color(0xFF27329B)),
        DualColor(Color(0x40968CBC), Color(0xFF5F43D0)),
        DualColor(Color(0x408F39E6), Color(0xFF61279B)),
        DualColor(Color(0x40E478FF), Color(0xFFB443D0)),
        DualColor(Color(0x40F5CEF1), Color(0xFF9B278F)),
        DualColor(Color(0x40D50D85), Color(0xFFD04398)),
        DualColor(Color(0x40EF628D), Color(0xFF9B274A)),
    ) to AppThemePreset.GLACIER,
    // 历史马卡龙 12 色（已删除）
    listOf(
        DualColor(Color(0xFFFFCDD2), Color(0xFFD32F2F)),
        DualColor(Color(0xFFF8BBD0), Color(0xFFC2185B)),
        DualColor(Color(0xFFE1BEE7), Color(0xFF7B1FA2)),
        DualColor(Color(0xFFD1C4E9), Color(0xFF512DA8)),
        DualColor(Color(0xFFC5CAE9), Color(0xFF303F9F)),
        DualColor(Color(0xFFBBDEFB), Color(0xFF1976D2)),
        DualColor(Color(0xFFB2EBF2), Color(0xFF0097A7)),
        DualColor(Color(0xFFB2DFDB), Color(0xFF00796B)),
        DualColor(Color(0xFFC8E6C9), Color(0xFF388E3C)),
        DualColor(Color(0xFFDCEDC8), Color(0xFF689F38)),
        DualColor(Color(0xFFFFF9C4), Color(0xFFFBC02D)),
        DualColor(Color(0xFFFFE0B2), Color(0xFFF57C00)),
    ) to AppThemePreset.GLACIER,
    // 历史 Material 12 色（已删除）
    listOf(
        DualColor(Color(0xFFEADDFF), Color(0xFF4F378B)),
        DualColor(Color(0xFFD1E4FF), Color(0xFF00497D)),
        DualColor(Color(0xFFB7F397), Color(0xFF295D09)),
        DualColor(Color(0xFFFFD8E4), Color(0xFF633B48)),
        DualColor(Color(0xFFFFDBC8), Color(0xFF783200)),
        DualColor(Color(0xFFD7E3F7), Color(0xFF3B4858)),
        DualColor(Color(0xFFF2DAFF), Color(0xFF523F5F)),
        DualColor(Color(0xFFBCEBEB), Color(0xFF1E4E4E)),
        DualColor(Color(0xFFE9E4AA), Color(0xFF4A481D)),
        DualColor(Color(0xFFFFF9C4), Color(0xFF7A5B00)),
        DualColor(Color(0xFFFFD8D8), Color(0xFF8C1D18)),
        DualColor(Color(0xFFE3F2E9), Color(0xFF1B5E20)),
    ) to AppThemePreset.GLACIER,
    // 旧深海蓝 12 色（v4.84.0）→ 迁移至新版冰川 12 色
    listOf(
        DualColor(Color(0xFF2165A6), Color(0xFF8ABCED)),
        DualColor(Color(0xFF2F715C), Color(0xFF91C9AE)),
        DualColor(Color(0xFF86561D), Color(0xFFE0BB86)),
        DualColor(Color(0xFF65578D), Color(0xFFC0B1E1)),
        DualColor(Color(0xFFAE4449), Color(0xFFE6A0A5)),
        DualColor(Color(0xFF945071), Color(0xFFDBAAC2)),
        DualColor(Color(0xFF276C87), Color(0xFF9CCBDD)),
        DualColor(Color(0xFF465C99), Color(0xFFADBCE8)),
        DualColor(Color(0xFF7C601F), Color(0xFFD8C188)),
        DualColor(Color(0xFF765438), Color(0xFFD1AE91)),
        DualColor(Color(0xFF28777C), Color(0xFF90CED1)),
        DualColor(Color(0xFF5C6772), Color(0xFFB1BEC9)),
    ) to AppThemePreset.GLACIER,
    // 旧冰川晴空草稿 12 色 → 迁移至新版冰川 12 色
    listOf(
        DualColor(Color(0xFFE3EEFF), Color(0xFF132542)),
        DualColor(Color(0xFFDCF3F7), Color(0xFF0F2A33)),
        DualColor(Color(0xFFE0F4EC), Color(0xFF102921)),
        DualColor(Color(0xFFFCEEE0), Color(0xFF2F2014)),
        DualColor(Color(0xFFEFEAFF), Color(0xFF211A36)),
        DualColor(Color(0xFFFAF1D9), Color(0xFF2B2412)),
        DualColor(Color(0xFFFCE8E8), Color(0xFF311819)),
        DualColor(Color(0xFFFBE7F3), Color(0xFF2E1726)),
        DualColor(Color(0xFFE5F0E2), Color(0xFF182615)),
        DualColor(Color(0xFFE4F2F0), Color(0xFF122726)),
        DualColor(Color(0xFFF4ECE6), Color(0xFF291E18)),
        DualColor(Color(0xFFE8EEF5), Color(0xFF1A222E)),
    ) to AppThemePreset.GLACIER,
    // 上一代钴蓝低饱和 12 色（v4.84.1）→ 迁移至新版冰川 12 色
    listOf(
        DualColor(Color(0xFFEBF1FA), Color(0xFF1A2538)),
        DualColor(Color(0xFFEAF3EE), Color(0xFF182921)),
        DualColor(Color(0xFFFAF0E8), Color(0xFF2E2017)),
        DualColor(Color(0xFFF2EEF8), Color(0xFF241D30)),
        DualColor(Color(0xFFF9F3E1), Color(0xFF2B2516)),
        DualColor(Color(0xFFFAEEEE), Color(0xFF2E1B1D)),
        DualColor(Color(0xFFE9F4F5), Color(0xFF17292B)),
        DualColor(Color(0xFFEEF1FA), Color(0xFF1C2236)),
        DualColor(Color(0xFFF9EEF3), Color(0xFF2E1C25)),
        DualColor(Color(0xFFF1F4E8), Color(0xFF21291A)),
        DualColor(Color(0xFFF6EFEA), Color(0xFF2A211C)),
        DualColor(Color(0xFFEEF1F5), Color(0xFF1E242C)),
    ) to AppThemePreset.GLACIER,
    // 旧雾紫 12 色 → 迁移至新版松雾 12 色
    listOf(
        DualColor(Color(0xFF73548F), Color(0xFFD1B2E7)),
        DualColor(Color(0xFF537460), Color(0xFFA6C9B1)),
        DualColor(Color(0xFF90643E), Color(0xFFE0BB96)),
        DualColor(Color(0xFF91566F), Color(0xFFDBAAC0)),
        DualColor(Color(0xFF4E7186), Color(0xFFA6C9DA)),
        DualColor(Color(0xFF6C5C82), Color(0xFFC2B3D3)),
        DualColor(Color(0xFF80662F), Color(0xFFD8C28E)),
        DualColor(Color(0xFF925353), Color(0xFFE1AAAA)),
        DualColor(Color(0xFF4E7369), Color(0xFFA7C9BD)),
        DualColor(Color(0xFF685185), Color(0xFFC6B2DE)),
        DualColor(Color(0xFF7E5E46), Color(0xFFD6BFA8)),
        DualColor(Color(0xFF4F6486), Color(0xFFAEBFDC)),
    ) to AppThemePreset.MIST,
    // 上一代晨雾青苔 12 色（v4.84.1）→ 迁移至新版松雾 12 色
    listOf(
        DualColor(Color(0xFFDFEFE9), Color(0xFF1E322B)),
        DualColor(Color(0xFFF5E6E1), Color(0xFF33231F)),
        DualColor(Color(0xFFE3EDF2), Color(0xFF1E2D36)),
        DualColor(Color(0xFFF5EFE0), Color(0xFF2F291A)),
        DualColor(Color(0xFFEAE6F0), Color(0xFF262230)),
        DualColor(Color(0xFFE8F0E2), Color(0xFF222B1E)),
        DualColor(Color(0xFFF7EAE0), Color(0xFF31241B)),
        DualColor(Color(0xFFF4E5EB), Color(0xFF312028)),
        DualColor(Color(0xFFE0F0EE), Color(0xFF1A2D2B)),
        DualColor(Color(0xFFEFE7E1), Color(0xFF2B221D)),
        DualColor(Color(0xFFE6ECDF), Color(0xFF23281C)),
        DualColor(Color(0xFFE4EBF2), Color(0xFF1F2730)),
    ) to AppThemePreset.MIST,
    // 旧 0x59 环绕 20 色 → 迁移至新版墨卷 20 色
    listOf(
        DualColor(Color(0x59913030), Color(0xFFD04343)),
        DualColor(Color(0x59EE4B04), Color(0xFF9B4A27)),
        DualColor(Color(0x59FFA51D), Color(0xFFD09843)),
        DualColor(Color(0x59E5DA76), Color(0xFF9B8F27)),
        DualColor(Color(0x595E7502), Color(0xFFB4D043)),
        DualColor(Color(0x5988F31E), Color(0xFF619B27)),
        DualColor(Color(0x596BAF5B), Color(0xFF5FD043)),
        DualColor(Color(0x5926FF3B), Color(0xFF279B32)),
        DualColor(Color(0x5902B048), Color(0xFF43D07C)),
        DualColor(Color(0x5901593F), Color(0xFF279B78)),
        DualColor(Color(0x591EC0C0), Color(0xFF43D0D0)),
        DualColor(Color(0x596FD4FF), Color(0xFF27789B)),
        DualColor(Color(0x590062F1), Color(0xFF437CD0)),
        DualColor(Color(0x594A5191), Color(0xFF27329B)),
        DualColor(Color(0x59968CBC), Color(0xFF5F43D0)),
        DualColor(Color(0x598F39E6), Color(0xFF61279B)),
        DualColor(Color(0x59E478FF), Color(0xFFB443D0)),
        DualColor(Color(0x59F5CEF1), Color(0xFF9B278F)),
        DualColor(Color(0x59D50D85), Color(0xFFD04398)),
        DualColor(Color(0x59EF628D), Color(0xFF9B274A)),
    ) to AppThemePreset.INK,
    // 上一代藏书典籍 20 色（v4.84.1）→ 迁移至新版墨卷 20 色
    listOf(
        DualColor(Color(0xFFF4E3E1), Color(0xFF361C19)),
        DualColor(Color(0xFFF4E8DC), Color(0xFF332217)),
        DualColor(Color(0xFFF4EDDA), Color(0xFF2E2716)),
        DualColor(Color(0xFFEFECE0), Color(0xFF2A2717)),
        DualColor(Color(0xFFE8EDE0), Color(0xFF212918)),
        DualColor(Color(0xFFE3ECE1), Color(0xFF1C281C)),
        DualColor(Color(0xFFE0ECE6), Color(0xFF182922)),
        DualColor(Color(0xFFE1ECEB), Color(0xFF182928)),
        DualColor(Color(0xFFE0E9EE), Color(0xFF19262E)),
        DualColor(Color(0xFFE4EAF2), Color(0xFF1B2430)),
        DualColor(Color(0xFFE6E7F2), Color(0xFF1E2033)),
        DualColor(Color(0xFFEBE5F2), Color(0xFF251E2E)),
        DualColor(Color(0xFFEFE5EF), Color(0xFF2B1E2B)),
        DualColor(Color(0xFFF2E4EC), Color(0xFF2E1C26)),
        DualColor(Color(0xFFF4E4E9), Color(0xFF321B22)),
        DualColor(Color(0xFFEDE6E0), Color(0xFF28201C)),
        DualColor(Color(0xFFF1EAE1), Color(0xFF2A231B)),
        DualColor(Color(0xFFE7E7E2), Color(0xFF22221D)),
        DualColor(Color(0xFFE5E9EA), Color(0xFF1D2527)),
        DualColor(Color(0xFFF0E6E4), Color(0xFF2B1F1D)),
    ) to AppThemePreset.INK,
)

/**
 * 样式配置的 DataStore 序列化器，基于 Wire 协议与 Okio 跨平台流实现。
 */
object ScheduleStyleSerializer : OkioSerializer<ScheduleGridStyleProto> {
    override val defaultValue: ScheduleGridStyleProto
        get() = ScheduleGridStyleProto()

    override suspend fun readFrom(source: BufferedSource): ScheduleGridStyleProto {
        return try {
            ScheduleGridStyleProto.ADAPTER.decode(source)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // 样式损坏回落默认值时必须留痕（v3.54.0）：否则「用户样式丢失」类反馈无从定位
            AppLog.e("ScheduleStyleSerializer", "课表样式数据损坏，已回落默认样式", e)
            defaultValue
        }
    }

    override suspend fun writeTo(t: ScheduleGridStyleProto, sink: BufferedSink) {
        ScheduleGridStyleProto.ADAPTER.encode(sink, t)
    }
}

/**
 * 样式备份信封，包含版本号及序列化后的字节数据。
 */
@Serializable
data class StyleBackupEnvelope(
    val backupTimestamp: Long,
    val appVersionCode: Int,
    val styleProtoBytes: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is StyleBackupEnvelope) return false

        if (backupTimestamp != other.backupTimestamp) return false
        if (appVersionCode != other.appVersionCode) return false
        if (!styleProtoBytes.contentEquals(other.styleProtoBytes)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = backupTimestamp.hashCode()
        result = 31 * result + appVersionCode
        result = 31 * result + styleProtoBytes.contentHashCode()
        return result
    }
}

/**
 * 样式设置的数据仓库，负责与 Proto DataStore 进行交互及状态管理。
 */
@Single
class StyleSettingsRepository(
    private val dataStore: DataStore<ScheduleGridStyleProto>,
    /**
     * 仅用于「持久化配色为空时回落当前主题预设色板」（见 [styleFlow] / [getStyleOnce]）。
     * 依赖方向为 样式 → 应用设置，单向无环。
     */
    private val appSettingsRepository: AppSettingsRepository
) {

    companion object {
        /** 当前样式备份的版本号 */
        const val STYLE_SCHEMA_VERSION = 1
    }

    // 内存缓存：避免进入外观设置页时因异步加载导致初始值闪烁
    private val styleCache = MutableStateFlow<ScheduleGridStyle?>(null)

    /** 仓库私有作用域：替代 GlobalScope，生命周期仍为进程级单例，但可测试、可追踪。 */
    private val preloadScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + appCoroutineExceptionHandler("StyleSettingsRepository")
    )

    /** 停止缓存预热与共享流，再释放底层数据源。 */
    internal suspend fun close() { preloadScope.coroutineContext[Job]?.cancelAndJoin() }

    init {
        // 异步预热缓存
        preloadScope.launch {
            try {
                upgradeLegacyPresetPalette()
                val current = dataStore.data
                    .map { it.toCompose(currentPaletteFallback()) }
                    .first()
                styleCache.value = current
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // 预热失败，后续仍可从 dataStore 读取
                AppLog.i("StyleSettingsRepository", "预热样式缓存失败，后续从 DataStore 读取", e)
            }
        }
    }

    /**
     * 持久化配色为空时的回落色板 = **当前主题预设**的课表配色。
     *
     * 新装用户从未切换过主题 ⇒ 样式 proto 为空，回落当前主题预设色板，避免主题与配色错配。
     */
    private suspend fun currentPaletteFallback(): List<DualColor> =
        appSettingsRepository.getAppSettingsOnce().themePreset.gridStyle.courseColorMaps

    /**
     * 一次性把「历史预设调色板」升级为当前预设调色板。
     *
     * 背景：用户选择主题时 [applyStylePreset] 会把整套样式（含 `course_color_maps`）快照进 DataStore，
     * 而读取时 `toCompose()` 优先采用持久化值。于是修改预设调色板对老用户无效，必须在此平滑迁移。
     *
     * 策略：仅当持久化配色与某个「历史预设调色板」逐色完全一致时才替换为新配色；
     * 用户手动改过颜色（与任何历史预设都不完全一致）时原样保留，不覆盖用户的选择。
     */
    suspend fun upgradeLegacyPresetPalette() {
        val proto = dataStore.data.first()
        if (proto.course_color_maps.isEmpty()) return

        val persisted = proto.course_color_maps.map { it.toCompose() }
        val matchedPreset = LEGACY_PRESET_PALETTES
            .firstOrNull { (legacyPalette, _) -> legacyPalette == persisted }
            ?.second
            ?: return

        val upgraded = matchedPreset.gridStyle.courseColorMaps.map { it.toProto() }
        if (upgraded == proto.course_color_maps) return
        updateStyle { it.copy(course_color_maps = upgraded) }
    }

    // --- 备份与恢复扩展 API ---

    /**
     * 仅导出当前原生的样式配置字节数组，排除壁纸路径。
     */
    suspend fun exportRawStyleBytes(): ByteArray {
        val currentProto = dataStore.data.first()
        val exportProto = currentProto.copy(background_image_path = "")
        return ScheduleGridStyleProto.ADAPTER.encode(exportProto)
    }

    /**
     * 将还原的字节数组与本地壁纸路径合并后写入 DataStore。
     */
    suspend fun restoreRawStyleBytes(bytes: ByteArray): Result<Unit> = runSuspendCatching {
        val backupProto = ScheduleGridStyleProto.ADAPTER.decode(bytes)
        // N3：**读-改-写必须在同一个 updateData 块内**。
        // 旧实现先在块外 `dataStore.data.first()` 取当前值、再在块内整体写入 finalProto ⇒
        // 两次调用之间若有别的样式写入（设置页改配色/壁纸、自动同步），那次写入会被
        // 本次恢复的旧快照**静默覆盖**（DataStore 的 updateData 是原子的，但块外的读不是）。
        // 现改为在 updateData 的 lambda 里读 current，只覆盖「备份带来的字段」、
        // 保留本机壁纸路径 —— 与 StyleSettingsRepository.updateStyle 的口径一致。
        dataStore.updateData { current ->
            backupProto.copy(background_image_path = current.background_image_path)
        }
    }

    /**
     * 获取当前样式的单次快照。
     */
    suspend fun getStyleOnce(): ScheduleGridStyle {
        val fallback = currentPaletteFallback()
        return dataStore.data.map { it.toCompose(fallback) }.first()
    }

    /**
     * 响应式样式数据流（**共享热流 + 去重**）。
     *
     * 与主题设置合并：持久化配色为空时回落**当前主题预设**色板（见 [currentPaletteFallback]），
     * 用户切换主题后立即反映，不会停留在上一次的回落色板。
     *
     * N4（2026-10-08 修复）：此前是**裸 combine 冷流**，两处代价：
     *  ① 全仓 17 处订阅各自重放上游 —— 每次 subscribe 都对 DataStore 与全量设置各取一次快照，
     *     并各跑一次 `toCompose`（其中含逐色板映射，不是零成本）；
     *  ② 缺 `distinctUntilChanged` —— `getAppSettings()` 发的是**整个设置模型**，
     *     于是任何**无关设置**（开关某通知、改个未读状态）都会让 styleFlow 重新发射，
     *     下游 17 个订阅者全部触发一次重组，而样式其实一点没变。
     *
     * 现按 [AppSettingsRepository.sharedAppSettings] 的既有惯例收敛为共享热流：
     * `distinctUntilChanged` 吃掉样式未变的重复发射；`shareIn(WhileSubscribed(5000))`
     * 把上游收敛为一条，订阅归零 5s 后自动停止（与全仓其余共享流口径一致）。
     * `replay = 1` 保证新订阅者立刻拿到当前样式，行为对调用方不变。
     */
    private val sharedStyleFlow: Flow<ScheduleGridStyle> = combine(
        dataStore.data,
        appSettingsRepository.getAppSettings()
    ) { proto, settings ->
        proto.toCompose(settings.themePreset.gridStyle.courseColorMaps)
    }.distinctUntilChanged()
        .onEach { style -> styleCache.value = style }
        .shareIn(
            scope = preloadScope,
            started = SharingStarted.WhileSubscribed(5_000),
            replay = 1
        )

    /**
     * 响应式样式数据流（对外入口，见 [sharedStyleFlow] 的说明与 N4 修复记录）。
     *
     * 注意：`styleCache` 的更新挂在共享流上 ⇒ 仅在**有订阅者**时随上游刷新；
     * 无订阅者期间由 [init] 的预热与各写入路径（`updateStyle` 等）各自维护，
     * 与改造前的可观察行为一致（改造前 `onEach` 也只在被收集时执行）。
     */
    val styleFlow: Flow<ScheduleGridStyle> get() = sharedStyleFlow

    /**
     * 获取内存缓存的样式（可能为 null，用于 ViewModel 初始值）。
     */
    fun getCachedStyle(): ScheduleGridStyle? = styleCache.value

    private suspend fun updateStyle(
        transform: (ScheduleGridStyleProto) -> ScheduleGridStyleProto
    ) {
        dataStore.updateData { currentProto ->
            transform(currentProto)
        }
    }

    // --- 原子化公共写入 API (Setters) ---

    /** 设置时间列宽度 (DP) */
    suspend fun setTimeColumnWidth(widthDp: Float) = updateStyle {
        it.copy(time_column_width_dp = widthDp)
    }

    /** 设置日表头高度 (DP) */
    suspend fun setDayHeaderHeight(heightDp: Float) = updateStyle {
        it.copy(day_header_height_dp = heightDp)
    }

    /** 设置节次高度 (DP) */
    suspend fun setSectionHeight(heightDp: Float) = updateStyle {
        it.copy(section_height_dp = heightDp)
    }

    /** 设置课程块圆角半径 (DP) */
    suspend fun setCourseBlockCornerRadius(radiusDp: Float) = updateStyle {
        it.copy(course_block_corner_radius_dp = radiusDp)
    }

    /** 设置课程块外部边距 (DP) */
    suspend fun setCourseBlockOuterPadding(paddingDp: Float) = updateStyle {
        it.copy(course_block_outer_padding_dp = paddingDp)
    }

    /** 设置课程块内部填充 (DP) */
    suspend fun setCourseBlockInnerPadding(paddingDp: Float) = updateStyle {
        it.copy(course_block_inner_padding_dp = paddingDp)
    }

    /** 设置课程块透明度 */
    suspend fun setCourseBlockAlpha(alpha: Float) = updateStyle {
        it.copy(course_block_alpha_float = alpha)
    }

    /** 设置课程颜色映射列表 */
    suspend fun setCourseColorMaps(maps: List<DualColor>) {
        updateStyle {
            it.copy(course_color_maps = maps.map { dc -> dc.toProto() })
        }
    }

    /**
     * 一键应用某个完整视觉预设。
     *
     * 保留用户自己的壁纸与时间轴模式（传统节次/24小时），避免切换外观时
     * 意外清掉背景图或改变展示逻辑。
     */
    suspend fun applyStylePreset(style: ScheduleGridStyle) = updateStyle { currentProto ->
        val wallpaper = currentProto.background_image_path
        val scheduleMode = currentProto.schedule_mode
        style.toProto().copy(
            background_image_path = wallpaper,
            schedule_mode = scheduleMode
        )
    }

    /** 设置是否隐藏左侧时间列的具体时间 */
    suspend fun setHideSectionTime(hide: Boolean) = updateStyle {
        it.copy(hide_section_time = hide)
    }

    /** 设置是否隐藏星期栏下的日期 */
    suspend fun setHideDateUnderDay(hide: Boolean) = updateStyle {
        it.copy(hide_date_under_day = hide)
    }

    /** 设置是否隐藏网格线 */
    suspend fun setHideGridLines(hide: Boolean) = updateStyle {
        it.copy(hide_grid_lines = hide)
    }

    /** 设置是否在课程格内显示开始时间 */
    suspend fun setShowStartTime(show: Boolean) = updateStyle {
        it.copy(show_start_time = show)
    }

    /** 设置课程块字体缩放比例 */
    suspend fun setCourseBlockFontScale(scale: Float) = updateStyle {
        it.copy(course_block_font_scale = scale)
    }

    /** 设置是否隐藏上课地点 */
    suspend fun setHideLocation(hide: Boolean) = updateStyle {
        it.copy(hide_location = hide)
    }

    /** 设置是否隐藏授课老师 */
    suspend fun setHideTeacher(hide: Boolean) = updateStyle {
        it.copy(hide_teacher = hide)
    }

    /** 设置是否移除地点前的 @ 符号 */
    suspend fun setRemoveLocationAt(remove: Boolean) = updateStyle {
        it.copy(remove_location_at = remove)
    }

    /** 设置文字水平居中 */
    suspend fun setTextAlignCenterHorizontal(center: Boolean) = updateStyle {
        it.copy(text_align_center_horizontal = center)
    }

    /** 设置文字垂直居中 */
    suspend fun setTextAlignCenterVertical(center: Boolean) = updateStyle {
        it.copy(text_align_center_vertical = center)
    }

    /** 设置边框类型 */
    suspend fun setBorderType(type: BorderTypeProto) = updateStyle {
        it.copy(border_type = type)
    }

    /** 设置课表展示模式 */
    suspend fun setScheduleMode(mode: ScheduleModeProto) = updateStyle {
        it.copy(schedule_mode = mode)
    }

    /** 设置页面文本颜色 */
    suspend fun setPageTextColor(color: Color?) = updateStyle {
        it.copy(page_text_color_long = color?.toArgb()?.toLong())
    }

    /** 设置课程块文字颜色 */
    suspend fun setCourseTextColor(color: Color?) = updateStyle {
        it.copy(course_text_color_long = color?.toArgb()?.toLong())
    }

    /** 设置背景壁纸路径 */
    suspend fun setBackgroundImagePath(path: String) = updateStyle {
        it.copy(background_image_path = path)
    }

    /** 重置样式设置但保留壁纸 */
    suspend fun resetAllStyleSettingsExceptWallpaper() {
        dataStore.updateData { currentProto ->
            val currentPath = currentProto.background_image_path
            ScheduleGridStyleProto().copy(background_image_path = currentPath)
        }
    }
}
