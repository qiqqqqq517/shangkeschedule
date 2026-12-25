package com.shangkeschedule.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.shangkeschedule.ui.theme.AnimationGroup
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.appBottomSheet
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appShapes
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * 主题化确认对话框：与 M3 [AlertDialog] **同名同默认值**的薄包装。
 *
 * 唯一差异是把 [rememberDialogEnterMotion] 叠到 `modifier` 上，使全站弹窗拥有统一的
 * 主题化入场并纳入「对话框」分组开关。调用方只需把 `AlertDialog(` 换成 `AppAlertDialog(`，
 * 其余参数（含 shape / containerColor / properties 等高级用法）原样透传。
 */
@Composable
fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    shape: Shape = AlertDialogDefaults.shape,
    containerColor: Color = AlertDialogDefaults.containerColor,
    iconContentColor: Color = contentColorFor(containerColor),
    titleContentColor: Color = contentColorFor(containerColor),
    textContentColor: Color = contentColorFor(containerColor),
    tonalElevation: Dp = AlertDialogDefaults.TonalElevation,
    properties: DialogProperties = DialogProperties()
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier.then(rememberDialogEnterMotion()),
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
        shape = shape,
        containerColor = containerColor,
        iconContentColor = iconContentColor,
        titleContentColor = titleContentColor,
        textContentColor = textContentColor,
        tonalElevation = tonalElevation,
        properties = properties
    )
}

/**
 * 危险操作确认对话框：标准标题/正文 + 危险色胶囊确认钮（AppDialogActions danger 变体）。
 * 替代散落各页的 error TextButton / 无危险色确认钮。
 */
@Composable
fun AppDangerDialog(
    onDismissRequest: () -> Unit,
    title: String,
    text: String,
    confirmText: String,
    onConfirm: () -> Unit,
    dismissText: String? = null,
    onDismiss: (() -> Unit)? = null
) {
    // 确认删除触觉反馈（v3.54.0）
    val haptics = rememberAppHaptics()
    AppAlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            AppDialogActions(
                confirmText = confirmText,
                onConfirm = {
                    haptics.confirm()
                    onConfirm()
                },
                dismissText = dismissText,
                onDismiss = onDismiss,
                danger = true
            )
        },
        dismissButton = {}
    )
}

/**
 * 毛玻璃底部面板（悬浮面板玻璃质感，v2 规范「克制毛玻璃」）。
 *
 * [hazeState] 非空时：面板容器透明，内容列施加背板模糊 + 卡底色 86% 半透明，
 * 拖拽把手与圆角形态与 M3 默认一致；为 null 时退化为普通实色面板（cardBg）。
 * 调用方需保证主窗口内容已用 hazeSource 标注（传入同一 HazeState），
 * 且 HazeState 从主组合创建后传入面板（跨 Dialog 窗口由 Haze 内部处理）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppGlassBottomSheet(
    hazeState: HazeState?,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = appColors()
    // A1/V2 第二批（v3.69.0）：松雾的遮罩/模糊/噪点/涂色四处参数差异收口为角色 token。
    val sheetLook = appBottomSheet()
    val motion = LocalAppMotion.current
    val sheetTokens = motion.tokens
    val sheetMotionEnabled = motion.isEnabled(AnimationGroup.BOTTOM_SHEET)
    var sheetEntered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { sheetEntered = true }
    val sheetProgress by animateFloatAsState(
        targetValue = if (sheetEntered) 1f else 0f,
        animationSpec = tween(sheetTokens.sheetEnterMs, easing = sheetTokens.expandEasing),
        label = "sheetEnter"
    )
    val sheetFactor = if (sheetMotionEnabled) sheetProgress else 1f
    val sheetModifier = modifier.graphicsLayer {
        alpha = sheetFactor
        translationY = sheetTokens.sheetSlideDp.toPx() * (1f - sheetFactor)
    }
    val scrim = sheetLook.scrimAlpha?.let { Color.Black.copy(alpha = it) } ?: BottomSheetDefaults.ScrimColor
    if (hazeState == null) {
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            sheetState = sheetState,
            containerColor = tokens.cardBg,
            shape = appShapes().sheetTop,
            scrimColor = scrim,
            modifier = sheetModifier,
            content = content
        )
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            sheetState = sheetState,
            containerColor = Color.Transparent,
            tonalElevation = 0.dp,
            shape = appShapes().sheetTop,
            scrimColor = scrim,
            modifier = sheetModifier
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .hazeEffect(hazeState) {
                        blurRadius = sheetLook.blurRadius
                        noiseFactor = sheetLook.noiseFactor
                        tints = listOf(HazeTint(tokens.cardBg.copy(alpha = sheetLook.tintAlpha)))
                        fallbackTint = HazeTint(tokens.cardBg)
                        backgroundColor = Color.Transparent
                    },
                content = content
            )
        }
    }
}
