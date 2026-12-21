package com.shangkeschedule.navigation

import androidx.compose.runtime.snapshots.Snapshot
import androidx.navigation3.runtime.NavKey
import com.shangkeschedule.Destination
import com.shangkeschedule.isMainScreen

/**
 * per-tab 导航栈操作（v3.55.0）：单条 backStack 内按「段」管理——
 * 每个一级 Tab 的段（根 entry + 它推入的子页）连续存放，选中 Tab 的段恒为列表尾部。
 */
internal fun navigateInTabSegments(backStack: MutableList<NavKey>, dest: Destination) {
    if (!dest.isMainScreen) {
        if (backStack.lastOrNull() != dest) {
            backStack.add(dest)
        }
        return
    }
    val rootIndex = backStack.indexOfFirst { it == dest }
    if (rootIndex < 0) {
        // 该 Tab 首次到访：根入栈成为新尾段
        backStack.add(dest)
        return
    }
    val segEnd = tabSegmentEndIndex(backStack, rootIndex)
    if (segEnd == backStack.size) {
        // 已是选中 Tab：再点底栏图标 = 弹回该 Tab 根
        while (backStack.lastIndex > rootIndex) {
            backStack.removeAt(backStack.lastIndex)
        }
        return
    }
    // 切 Tab：原子快照内把目标段原位取出后追加到尾部，保留各 Tab 的滚动位置与子页栈
    val segment = backStack.subList(rootIndex, segEnd).toList()
    Snapshot.withMutableSnapshot {
        backStack.subList(rootIndex, segEnd).clear()
        backStack.addAll(segment)
    }
}

/**
 * 只弹当前 Tab 段内的子页：栈顶是根即到段底，不跨 Tab 弹回。
 */
internal fun popWithinCurrentTabSegment(backStack: MutableList<NavKey>) {
    if (backStack.isNotEmpty() && backStack.lastOrNull() !is Destination.MainDestination) {
        backStack.removeAt(backStack.lastIndex)
    }
}

/**
 * 页面自我摘栈（v4.64.27）：摘除本页及本页之下同属当前流程的连续二级页，段起点 Tab 根必须保留。
 */
internal fun removeFlowInCurrentTabSegment(backStack: MutableList<NavKey>, dest: Destination) {
    val index = backStack.indexOfLast { it == dest }
    if (index < 0) return
    var start = index
    while (start > 0 && (backStack[start - 1] as? Destination)?.isMainScreen != true) {
        start--
    }
    // start == 0 说明没有 Tab 根可兜底：宁可不摘，也不能清空返回栈
    if (start > 0) {
        Snapshot.withMutableSnapshot {
            repeat(index - start + 1) { backStack.removeAt(start) }
        }
    }
}

/**
 * [backStack] 中自 [rootIndex]（某一级 Tab 段的根）起的段尾边界：
 * 下一个主屏根的位置（其后无主屏根则为列表尾）。
 */
internal fun tabSegmentEndIndex(backStack: List<NavKey>, rootIndex: Int): Int {
    val nextRootOffset = backStack.drop(rootIndex + 1)
        .indexOfFirst { (it as? Destination)?.isMainScreen == true }
    return if (nextRootOffset < 0) backStack.size else rootIndex + 1 + nextRootOffset
}
