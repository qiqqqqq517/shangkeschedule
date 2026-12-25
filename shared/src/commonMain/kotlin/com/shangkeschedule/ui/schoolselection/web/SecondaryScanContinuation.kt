package com.shangkeschedule.ui.schoolselection.web

/**
 * 成绩 / 学业导入完成后的二级顺带扫描续体协调器。
 *
 * 确保顺带发起的二级扫描在任何结束分支（成功、返回空、落库失败、钩子抛错、无适配脚本、
 * 脚本未声明钩子、入口未找到、导航超时、扫描超时或已有扫描运行中）都必定且仅执行一次收尾回调，
 * 避免用户被卡在教务页或残留顺带状态污染后续手动操作。
 */
internal class SecondaryScanContinuation {
    var active: Boolean = false
        private set

    private var onDone: (() -> Unit)? = null

    /**
     * 登记一次顺带扫描的收尾续体；若目标扫描已在运行则直接执行 [done] 返回 false，不重复发起。
     */
    fun armOrFinish(alreadyRunning: Boolean, done: () -> Unit): Boolean {
        if (alreadyRunning) {
            done()
            return false
        }
        active = true
        onDone = done
        return true
    }

    /** 若当前处于顺带扫描模式，复位状态并执行一次收尾回调，返回是否曾处于顺带模式。 */
    fun finishIfActive(): Boolean {
        val wasActive = active
        val pending = onDone
        active = false
        onDone = null
        pending?.invoke()
        return wasActive
    }
}
