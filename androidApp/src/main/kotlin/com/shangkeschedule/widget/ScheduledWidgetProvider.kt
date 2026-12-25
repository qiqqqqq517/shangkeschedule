package com.shangkeschedule.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.service.launchAsync
import kotlinx.coroutines.Dispatchers

abstract class ScheduledWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // 系统会给 8 个 receiver 同时各发一次 onUpdate；标为 SYSTEM_NUDGE 以便与正在进行的
        // 渲染合并，消除同一份数据的重复渲染（v3.66.3）。
        refreshInBackground(context, WidgetRefreshReason.SYSTEM_NUDGE)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        // 尺寸变化会改变「可容纳条数」，必须真正重算，不能当作可丢弃的系统提醒（v3.66.3）
        refreshInBackground(context, WidgetRefreshReason.REQUIRED)
    }

    /**
     * 四个 Provider 此前逐字重复「首个组件添加 → 排期后台刷新」「最后一个移除 → 取消排期」，
     * 现统一收敛到基类（v3.69.5）。
     */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WorkManagerHelper.schedulePeriodicWork(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WorkManagerHelper.onWidgetDisabled(context)
    }

    /**
     * 渲染链路移出主线程（v3.66.3）。
     *
     * 原实现为 `Dispatchers.Main.immediate`，使 DB 读取、4 组 RemoteViews 构造以及组间
     * 3 次 300ms 节流全部压在主线程上；而 `goAsync()` 只提供约 10s 预算，主线程一旦被阻塞
     * 就会直接拖慢刷新甚至被系统掐断。渲染本身不触碰任何 View（只构造 RemoteViews 描述对象），
     * 因此放在 Default 上是安全的；现统一委托给 `launchAsync` 管理 `goAsync()` 回收与异常边界。
     */
    private fun refreshInBackground(context: Context, reason: WidgetRefreshReason) {
        launchAsync(
            tag = TAG,
            dispatcher = Dispatchers.Default,
            onError = { error -> AppLog.e(TAG, "桌面小组件刷新失败", error) }
        ) {
            updateAllWidgets(context, reason)
        }
    }

    private companion object {
        const val TAG = "ScheduledWidgetProvider"
    }
}
