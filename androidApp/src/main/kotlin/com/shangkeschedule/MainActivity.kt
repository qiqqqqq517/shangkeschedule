package com.shangkeschedule

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.Window
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.shangkeschedule.tool.runSuspendCatching
import androidx.lifecycle.repeatOnLifecycle
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.data.model.RefreshRateMode
import com.shangkeschedule.data.repository.AppSettingsRepository
import com.shangkeschedule.data.repository.MorningAlarmSemesterRepository
import com.shangkeschedule.data.repository.WidgetRepository
import com.shangkeschedule.service.notification.alarm.AlarmScheduler
import com.shangkeschedule.service.notification.migrate.LegacyAlarmMigrator
import com.shangkeschedule.service.notification.morning.MorningAlarmCoordinator
import com.shangkeschedule.service.notification.morning.MorningAlarmScheduler
import com.shangkeschedule.service.notification.schedule.NotificationRescheduleGate
import com.shangkeschedule.service.notification.schedule.NotificationScheduler
import com.shangkeschedule.tool.ExternalTextImport
import com.shangkeschedule.widget.WidgetRoute
import com.shangkeschedule.widget.WidgetRouteHandoff
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.math.abs

class MainActivity : AppCompatActivity(), KoinComponent {

    private val appSettingsRepository: AppSettingsRepository by inject()
    private val widgetRepository: WidgetRepository by inject()
    private val morningAlarmSemesterRepository: MorningAlarmSemesterRepository by inject()
    private var externalIntentConsumed = false

    /**
     * 早八前台补写用的前瞻天数。
     *
     * 与 `NotificationScheduler.WINDOW_DAYS` 同值：两处若不一致，前台补写看到的
     * 「下一条闹钟」会与后台重排算出的不同，状态上报与预览就会互相打脸。
     */
    private val morningWindowDays = NotificationScheduler.WINDOW_DAYS

    /** 复用同一个系统闹钟出口：请求码分配器是有状态的，不能每次 onResume 新建。 */
    private val alarmScheduler by lazy { AlarmScheduler(applicationContext) }

    private companion object {
        const val TAG = "MainActivity"
        const val STATE_EXTERNAL_INTENT_CONSUMED = "external_intent_consumed"
        const val REFRESH_RATE_TOLERANCE_HZ = 0.1f
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // 升级迁移（幂等）：尽早清掉旧版遗留闹钟/通知，避免新旧两套提醒并存
        runCatching { LegacyAlarmMigrator.migrateIfNeeded(applicationContext) }
            .onFailure { AppLog.w(TAG, "通知迁移失败", it) }

        // 屏幕刷新率（v3.56.0）：订阅设置流，档位变化时把窗口钉到对应的显示模式
        // （preferredDisplayModeId 比 preferredRefreshRate 提示更可靠——部分 ROM 会忽略纯 rate 提示）。
        // AUTO 档 = 解除钉定（回 0），交还系统自适应，静止画面可自行降频省电。
        // 收集限定在 STARTED 以上：后台不再消费设置流。
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                appSettingsRepository.getAppSettings().collect { settings ->
                    // 个别 ROM 对窗口显示模式赋值会抛异常（InvalidDisplayException 等）；
                    // 刷新率属体验优化，失败不得影响设置读取链与本 Activity。
                    runCatching { applyPreferredRefreshRate(window, settings.refreshRateMode) }
                        .onFailure { AppLog.w(TAG, "应用屏幕刷新率失败", it) }
                }
            }
        }

        // v4.66.0（L1）：外部选中文本导入。系统文本选择工具栏点「上课」时投递
        // `ACTION_PROCESS_TEXT`，文本在 `EXTRA_PROCESS_TEXT` 里 —— 冷启动走 onCreate、
        // 已在后台/前台时走 onNewIntent（launchMode=singleTask）。这里只做交接，
        // 由 AppNavigation 把「文本粘贴导入」页推到栈顶并预填。
        externalIntentConsumed = savedInstanceState?.getBoolean(STATE_EXTERNAL_INTENT_CONSUMED) == true
        if (!externalIntentConsumed) handleProcessTextIntent(intent)
        // v4.67.39：桌面组件点击路由。组件点开后应落到**对应的页面**（今日/课程表/日程），
        // 而不是一个无参数的默认页。冷启动走 onCreate、热启动走 onNewIntent，两条都要接。
        if (!externalIntentConsumed) handleWidgetRouteIntent(intent)

        setContent {
            App()
        }
    }

    /** 热启动（singleTask 复用本 Activity）时的外部文本入口。 */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        externalIntentConsumed = false
        handleProcessTextIntent(intent)
        handleWidgetRouteIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        // 交接位尚未被页面消费时，进程恢复仍应允许重新交接原始 Intent。
        outState.putBoolean(STATE_EXTERNAL_INTENT_CONSUMED, externalIntentConsumed &&
            ExternalTextImport.pending.value == null && WidgetRouteHandoff.pending.value == null)
        super.onSaveInstanceState(outState)
    }

    /**
     * 取桌面组件带来的路由并交给导航层；无路由 / 非法路由由 [WidgetRoute.sanitize] 收敛到回退页。
     *
     * 这里**只认自己的 extra**，不按 action 分发：组件的 PendingIntent 用的就是
     * `Intent(context, MainActivity)`（无 action），因此不能靠 action 区分来源，
     * 也不能靠 action 区分它与「灵动岛点通知打开 App」—— 后者不带本 extra，天然不受影响。
     */
    private fun handleWidgetRouteIntent(intent: Intent?) {
        if (intent == null) return
        val route = intent.getStringExtra(WidgetRoute.EXTRA_ROUTE) ?: return
        WidgetRouteHandoff.offer(route)
        intent.removeExtra(WidgetRoute.EXTRA_ROUTE)
        externalIntentConsumed = true
    }

    /**
     * 取 `ACTION_PROCESS_TEXT` 的选中文本交给导入页；其他 action / 空文本直接忽略。
     *
     * 调用方（文本选择工具栏）在可编辑选择区还允许回写处理结果，本应用是「导入到课表」，
     * 不修改原文，故不 setResult —— 选区内容保持不变。
     */
    private fun handleProcessTextIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_PROCESS_TEXT) return
        val selected = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
        if (selected.isNullOrBlank()) return
        ExternalTextImport.offer(selected)
        intent.removeExtra(Intent.EXTRA_PROCESS_TEXT)
        externalIntentConsumed = true
    }

    /**
     * 早八闹钟的**前台补救**时机。
     *
     * 写入系统时钟依赖 `startActivity(AlarmClock.ACTION_SET_ALARM)`，受 Android 10+
     * 后台启动限制（BAL）约束：后台调度会被系统**静默拦下**，此时
     * `MorningAlarmWriter` 返回 `Deferred` 且不登记（见 `ForegroundGate`）。
     *
     * 主路径是「拨动开关时前台立刻重排」（`SyncManager.triggerNotificationSync` 在前台
     * 直接内联跑 `NotificationScheduler.reschedule()`）；这里回到前台再补一次，
     * 覆盖「后台期间错过的写入」与「进程被杀后重进」两种情况。
     */
    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            runSuspendCatching {
                // 与 NotificationScheduler 共用整轮互斥锁，并在取锁后重读设置与课程，
                // 避免前台补写与 SyncManager/Worker 重排并发向系统时钟发重复请求。
                NotificationRescheduleGate.run {
                    val settings = appSettingsRepository.getAppSettingsOnce()
                    if (!settings.morningAlarmEnabled) return@run

                    val now = Clock.System.now()
                        .toLocalDateTime(TimeZone.currentSystemDefault())
                    val today = now.date
                    val courses = widgetRepository
                        .getWidgetCoursesByDateRange(
                            today.toString(),
                            today.plus(morningWindowDays, DateTimeUnit.DAY).toString()
                        )
                        .first()
                    MorningAlarmCoordinator(applicationContext, appSettingsRepository, morningAlarmSemesterRepository)
                        .run(settings, now) { current ->
                            MorningAlarmScheduler(applicationContext, alarmScheduler)
                                .sync(current, courses, morningWindowDays, today, now)
                        }
                }
            }.onFailure { AppLog.w(TAG, "前台补写早八闹钟失败", it) }
        }
    }

    private fun applyPreferredRefreshRate(window: Window, mode: RefreshRateMode) {
        val targetModeId = resolvePreferredDisplayModeId(window, mode) ?: return
        if (window.attributes.preferredDisplayModeId != targetModeId) {
            window.attributes = window.attributes.apply { preferredDisplayModeId = targetModeId }
        }
    }

    private fun resolvePreferredDisplayModeId(window: Window, mode: RefreshRateMode): Int? {
        val targetHz = when (mode) {
            RefreshRateMode.HZ_120 -> 120f
            RefreshRateMode.HZ_90 -> 90f
            RefreshRateMode.HZ_60 -> 60f
            RefreshRateMode.AUTO -> null
        }
        if (targetHz == null) return 0
        val currentDisplay = resolveDisplay(window)
        val best = currentDisplay?.let { disp ->
            val current = disp.mode
            val sameResolution = disp.supportedModes.filter {
                it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight
            }
            sameResolution
                .filter { it.refreshRate <= targetHz + REFRESH_RATE_TOLERANCE_HZ }
                .maxByOrNull { it.refreshRate }
                ?: sameResolution.minByOrNull { abs(it.refreshRate - targetHz) }
        }
        return best?.modeId
    }

    private fun resolveDisplay(window: Window): Display? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display
        } else {
            @Suppress("DEPRECATION")
            window.windowManager.defaultDisplay
        }
}
