package com.shangkeschedule.tool

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler

/**
 * 协程安全的 `runCatching`：遇到 [CancellationException] 自动重抛，
 * 避免吞掉结构化并发的取消信号。
 */
inline fun <R> runSuspendCatching(block: () -> R): Result<R> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e)
}

/** 统一协程未捕获异常处理器：记录错误日志，避免静默丢失崩溃上下文。 */
fun appCoroutineExceptionHandler(tag: String): CoroutineExceptionHandler =
    CoroutineExceptionHandler { _, error ->
        AppLog.e(tag, "未捕获协程异常", error)
    }
