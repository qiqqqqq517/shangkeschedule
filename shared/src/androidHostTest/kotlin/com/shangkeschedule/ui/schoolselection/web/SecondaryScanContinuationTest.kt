package com.shangkeschedule.ui.schoolselection.web

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 教务 WebView 成绩/学业双向顺带扫描续体回归测试：
 * 保证任何结束路径（成功、返回空、无适配钩子、未找到入口、超时、重复进入）都能且仅能触发一次收尾，
 * 避免用户被卡在教务页或残留顺带标记污染后续手动操作。
 */
class SecondaryScanContinuationTest {

    @Test
    fun armAndFinishInvokesContinuationExactlyOnceAndResetsActiveState() {
        val continuation = SecondaryScanContinuation()
        var doneCount = 0

        val started = continuation.armOrFinish(alreadyRunning = false) { doneCount++ }
        assertTrue(started)
        assertTrue(continuation.active)
        assertEquals(0, doneCount)

        assertTrue(continuation.finishIfActive())
        assertFalse(continuation.active)
        assertEquals(1, doneCount)

        // 重复触发不得再次执行收尾，也不应误判为顺带模式
        assertFalse(continuation.finishIfActive())
        assertEquals(1, doneCount)
    }

    @Test
    fun alreadyRunningFinishesImmediatelyWithoutArming() {
        val continuation = SecondaryScanContinuation()
        var doneCount = 0

        val started = continuation.armOrFinish(alreadyRunning = true) { doneCount++ }
        assertFalse(started)
        assertFalse(continuation.active)
        assertEquals(1, doneCount)
    }

    @Test
    fun inactiveContinuationDoesNothing() {
        val continuation = SecondaryScanContinuation()
        assertFalse(continuation.active)
        assertFalse(continuation.finishIfActive())
    }
}
