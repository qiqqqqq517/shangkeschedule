package com.shangkeschedule.service

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28], application = Application::class)
class BroadcastReceiverAsyncTest {

    private class DummyReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = Unit
    }

    @Test
    fun launchAsyncHandlesNullGoAsyncAndCompletes() {
        val receiver = DummyReceiver()
        val executed = CountDownLatch(1)
        receiver.launchAsync(
            tag = "BroadcastReceiverAsyncTest",
            dispatcher = Dispatchers.Default,
            timeoutMs = 2_000L
        ) {
            executed.countDown()
        }
        assertTrue("goAsync() 返回 null 时仍应完成异步块", executed.await(2, TimeUnit.SECONDS))
    }

    @Test
    fun launchAsyncEnforcesTimeoutWithoutHanging() {
        val receiver = DummyReceiver()
        val cancelled = CountDownLatch(1)
        receiver.launchAsync(
            tag = "BroadcastReceiverAsyncTest",
            dispatcher = Dispatchers.Default,
            timeoutMs = 150L
        ) {
            try {
                delay(5_000L)
            } finally {
                cancelled.countDown()
            }
        }
        assertTrue("超时后协程应被取消并进入 finally 清理", cancelled.await(2, TimeUnit.SECONDS))
    }
}
