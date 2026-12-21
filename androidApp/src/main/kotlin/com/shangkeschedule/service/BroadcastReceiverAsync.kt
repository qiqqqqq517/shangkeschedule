package com.shangkeschedule.service

import android.content.BroadcastReceiver
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 统一的 `BroadcastReceiver` 异步执行助手：
 * - 自动申请 [BroadcastReceiver.goAsync] 并确保 `pendingResult.finish()`；
 * - 统一挂载 `SupervisorJob` + [CoroutineExceptionHandler]；
 * - 遇 [CancellationException] 显式重抛，并在结束时取消临时作用域避免泄漏。
 */
internal fun BroadcastReceiver.launchAsync(
    tag: String,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    onError: (Throwable) -> Unit = { error -> Log.e(tag, "广播异步任务失败", error) },
    block: suspend CoroutineScope.() -> Unit
) {
    val pendingResult = goAsync()
    val handler = CoroutineExceptionHandler { _, error -> onError(error) }
    val scope = CoroutineScope(SupervisorJob() + dispatcher + handler)
    scope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            onError(e)
        } finally {
            try {
                pendingResult.finish()
            } finally {
                scope.cancel()
            }
        }
    }
}
