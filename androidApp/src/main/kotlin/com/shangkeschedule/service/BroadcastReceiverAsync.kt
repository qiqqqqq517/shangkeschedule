package com.shangkeschedule.service

import android.content.BroadcastReceiver
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.tool.runSuspendCatching
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** Android 广播 ANR 阈值为 10s，默认 8.5s 有界超时确保 `pendingResult.finish()` 必能及时归还。 */
private const val DEFAULT_BROADCAST_TIMEOUT_MS = 8_500L

/**
 * 统一的 `BroadcastReceiver` 异步执行助手：
 * - 自动申请 [BroadcastReceiver.goAsync] 并确保 `pendingResult?.finish()`（兼容单测/直调返回 null）；
 * - 默认施加有界超时（8.5s），防止后台任务挂起触发系统 Broadcast ANR；
 * - 统一挂载 `SupervisorJob` + [CoroutineExceptionHandler]；
 * - 遇非超时 [kotlinx.coroutines.CancellationException] 显式重抛，并在结束时取消临时作用域避免泄漏。
 */
internal fun BroadcastReceiver.launchAsync(
    tag: String,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    timeoutMs: Long = DEFAULT_BROADCAST_TIMEOUT_MS,
    onError: (Throwable) -> Unit = { error -> AppLog.e(tag, "广播异步任务失败", error) },
    block: suspend CoroutineScope.() -> Unit
) {
    val pendingResult: BroadcastReceiver.PendingResult? = goAsync()
    val handler = CoroutineExceptionHandler { _, error -> onError(error) }
    val scope = CoroutineScope(SupervisorJob() + dispatcher + handler)
    scope.launch {
        try {
            runSuspendCatching {
                withTimeout(timeoutMs) { block() }
            }.onFailure { error ->
                if (error is TimeoutCancellationException) {
                    AppLog.w(tag, "广播异步任务超过 ${timeoutMs}ms 已提前中止，避免 Broadcast ANR", error)
                } else {
                    onError(error)
                }
            }
        } catch (e: TimeoutCancellationException) {
            AppLog.w(tag, "广播异步任务超过 ${timeoutMs}ms 已提前中止，避免 Broadcast ANR", e)
        } finally {
            try {
                pendingResult?.finish()
            } finally {
                scope.cancel()
            }
        }
    }
}
