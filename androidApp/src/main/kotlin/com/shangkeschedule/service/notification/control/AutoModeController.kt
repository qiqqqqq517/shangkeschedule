package com.shangkeschedule.service.notification.control

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioManager
import android.app.NotificationManager
import com.shangkeschedule.tool.AppLog
import androidx.core.content.edit
import androidx.core.content.getSystemService
import com.shangkeschedule.data.model.AutoControlMode
import com.shangkeschedule.service.PermissionNoticeNotifier

/** 仅恢复本应用记录过的系统状态；切换类型前先归还旧类型。 */
object AutoModeController {

    private const val TAG = "AutoModeController"

    /** 记录「进入自动模式前的状态」的 SharedPreferences 名。 */
    private const val PREFS_NAME = "auto_mode_controller"

    /** 静音分支：进入前的铃声模式。 */
    private const val KEY_RINGER_MODE_BEFORE = "ringer_mode_before"

    /** 勿扰分支：进入前的过滤档（XL-002 新增）。 */
    private const val KEY_DND_FILTER_BEFORE = "dnd_filter_before"

    /**
     * 切换自动模式。
     *
     * @param enableMode true = 进入勿扰/静音；false = 恢复正常
     * @return true 表示已施加**并经回读确认生效**；false 表示缺权限或系统未真正生效
     */
    @Synchronized
    fun toggle(context: Context, enableMode: Boolean, modeType: AutoControlMode): Boolean {
        // 所有入口共用锁，防止 START、END 与前台校准交错覆盖恢复记录。
        val othersRestored = AutoControlMode.entries
            .filter { !enableMode || it != modeType }
            .all { other ->
                when (other) {
                    AutoControlMode.DND -> toggleDnd(context, false)
                    AutoControlMode.SILENT -> toggleSilent(context, false)
                }
            }
        return when {
            !othersRestored -> false
            !enableMode -> true
            modeType == AutoControlMode.DND -> toggleDnd(context, true)
            else -> toggleSilent(context, true)
        }
    }

    /**
     * 勿扰模式切换：**需要**「勿扰访问」权限。
     * 未授权时给出可点击直达系统设置页的提示通知（用户侧可见、可恢复）。
     *
     * 关闭时**还原进入前的过滤档**而非无条件写 `INTERRUPTION_FILTER_ALL`：
     * 用户原本就开着勿扰（他自己的偏好），下课被强制关掉等于替他改了系统设置。
     * 进入前只记录一次（连续重排/校准不会覆盖记录），还原成功后清除。
     */
    @SuppressLint("UseKtx") // 需要显式校验 commit() 的 Boolean 返回值，core-ktx edit(commit=true) 会吞掉返回值
    private fun toggleDnd(context: Context, enableMode: Boolean): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val nm = context.getSystemService<NotificationManager>()
        val result = when {
            !enableMode && !prefs.contains(KEY_DND_FILTER_BEFORE) -> true
            nm == null -> {
                AppLog.w(TAG, "NotificationManager 不可用，勿扰切换跳过")
                false
            }
            !nm.isNotificationPolicyAccessGranted -> {
                AppLog.w(TAG, "勿扰访问权限未授予，已提示用户")
                PermissionNoticeNotifier.notifyDndMissing(context)
                false
            }
            else -> applyDndWithPermission(context, prefs, nm, enableMode)
        }
        return result
    }

    @SuppressLint("UseKtx")
    private fun applyDndWithPermission(
        context: Context,
        prefs: android.content.SharedPreferences,
        nm: NotificationManager,
        enableMode: Boolean
    ): Boolean {
        PermissionNoticeNotifier.clear(context, PermissionNoticeNotifier.NOTICE_ID_DND)
        val current = nm.currentInterruptionFilter
        return when {
            enableMode && current == NotificationManager.INTERRUPTION_FILTER_PRIORITY -> true
            !enableMode && current != NotificationManager.INTERRUPTION_FILTER_PRIORITY -> {
                // 用户已经自行调整过，记录不再拥有当前系统状态。
                prefs.edit { remove(KEY_DND_FILTER_BEFORE) }
                true
            }
            else -> {
                val applied = runDndFilterUpdate(prefs, nm, enableMode, current)
                applied != null && verifyDndUpdate(prefs, nm, enableMode, applied)
            }
        }
    }

    @SuppressLint("UseKtx")
    private fun runDndFilterUpdate(
        prefs: android.content.SharedPreferences,
        nm: NotificationManager,
        enableMode: Boolean,
        current: Int
    ): Int? = runCatching {
        if (enableMode) {
            // 先持久化恢复记录，再改变系统；原本已在目标档的分支已提前返回。
            if (!prefs.contains(KEY_DND_FILTER_BEFORE)) {
                check(prefs.edit().putInt(KEY_DND_FILTER_BEFORE, current).commit()) {
                    "无法持久化勿扰恢复记录"
                }
            }
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            NotificationManager.INTERRUPTION_FILTER_PRIORITY
        } else {
            // 只有存在本应用的记录才到达这里，不能用默认值推断状态归属。
            val restore = prefs.getInt(
                KEY_DND_FILTER_BEFORE,
                NotificationManager.INTERRUPTION_FILTER_ALL
            )
            nm.setInterruptionFilter(restore)
            restore
        }
    }.onFailure {
        AppLog.w(TAG, "勿扰切换被系统拒绝", it)
    }.getOrElse {
        AppLog.w(TAG, "勿扰切换异常，跳过还原")
        null
    }

    private fun verifyDndUpdate(
        prefs: android.content.SharedPreferences,
        nm: NotificationManager,
        enableMode: Boolean,
        applied: Int
    ): Boolean {
        val actual = nm.currentInterruptionFilter
        val matched = actual == applied
        if (!matched) {
            val action = if (enableMode) "勿扰写入后回读不一致" else "勿扰还原回读不一致"
            val tail = if (enableMode) "判定未生效" else "保留记录待重试"
            AppLog.w(TAG, "$action：期望=$applied 实际=$actual，$tail")
        } else if (!enableMode) {
            // 还原成功后才清记录：失败时保留记录，下一次 END 还能重试。
            prefs.edit { remove(KEY_DND_FILTER_BEFORE) }
        }
        return matched
    }

    /**
     * 静音模式切换：**不需要**「勿扰访问」权限（只改铃声模式）。
     * 个别 OEM 仍可能抛 [SecurityException]，此处兜住并记录，不让提醒链路崩掉。
     *
     * 关闭时**恢复进入前的铃声模式**，而不是无条件写 [AudioManager.RINGER_MODE_NORMAL]：
     * 用户原本用「仅振动/正常」是个人偏好，下课被强制切成 NORMAL 等于替他改了系统设置。
     * 进入前只记录一次（连续重排/校准不会覆盖记录），关闭成功后清除。
     */
    @SuppressLint("UseKtx") // 需要显式校验 commit() 的 Boolean 返回值，core-ktx edit(commit=true) 会吞掉返回值
    private fun toggleSilent(context: Context, enableMode: Boolean): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val audioManager = context.getSystemService<AudioManager>()
        return when {
            !enableMode && !prefs.contains(KEY_RINGER_MODE_BEFORE) -> true
            audioManager == null -> {
                AppLog.w(TAG, "AudioManager 不可用，静音切换跳过")
                false
            }
            else -> applySilentToggle(prefs, audioManager, enableMode)
        }
    }

    @SuppressLint("UseKtx")
    private fun applySilentToggle(
        prefs: android.content.SharedPreferences,
        audioManager: AudioManager,
        enableMode: Boolean
    ): Boolean {
        val current = audioManager.ringerMode
        return when {
            enableMode && current == AudioManager.RINGER_MODE_SILENT -> true
            !enableMode && current != AudioManager.RINGER_MODE_SILENT -> {
                prefs.edit { remove(KEY_RINGER_MODE_BEFORE) }
                true
            }
            else -> runSilentRingerUpdate(prefs, audioManager, enableMode, current)
        }
    }

    @SuppressLint("UseKtx")
    private fun runSilentRingerUpdate(
        prefs: android.content.SharedPreferences,
        audioManager: AudioManager,
        enableMode: Boolean,
        current: Int
    ): Boolean = try {
        if (enableMode) {
            if (!prefs.contains(KEY_RINGER_MODE_BEFORE)) {
                check(prefs.edit().putInt(KEY_RINGER_MODE_BEFORE, current).commit()) {
                    "无法持久化静音恢复记录"
                }
            }
            audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
            val ok = audioManager.ringerMode == AudioManager.RINGER_MODE_SILENT
            if (!ok) {
                AppLog.w(
                    TAG,
                    "静音写入后回读不一致：期望=${AudioManager.RINGER_MODE_SILENT} " +
                        "实际=${audioManager.ringerMode}，判定未生效"
                )
            }
            ok
        } else {
            // 仅归还本应用实际施加过的铃声状态。
            val restore = prefs.getInt(KEY_RINGER_MODE_BEFORE, AudioManager.RINGER_MODE_NORMAL)
            audioManager.ringerMode = restore
            val ok = audioManager.ringerMode == restore
            if (ok) {
                prefs.edit { remove(KEY_RINGER_MODE_BEFORE) }
            } else {
                AppLog.w(
                    TAG,
                    "铃声还原回读不一致：期望=$restore 实际=${audioManager.ringerMode}，保留记录待重试"
                )
            }
            ok
        }
    } catch (e: SecurityException) {
        AppLog.w(TAG, "静音模式切换被系统拒绝", e)
        false
    } catch (e: IllegalStateException) {
        AppLog.w(TAG, "静音模式切换失败", e)
        false
    } catch (e: IllegalArgumentException) {
        AppLog.w(TAG, "静音模式参数非法", e)
        false
    }
}
