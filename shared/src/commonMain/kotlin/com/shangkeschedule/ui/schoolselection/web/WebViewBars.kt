package com.shangkeschedule.ui.schoolselection.web

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shangkeschedule.ui.components.AppErrorState
import com.shangkeschedule.ui.components.AppSwitch
import com.shangkeschedule.ui.components.AppTextField
import com.shangkeschedule.ui.components.TelegramMenu
import com.shangkeschedule.ui.components.TelegramMenuItem
import com.shangkeschedule.ui.components.ThemedLoadingIndicator
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appIconSize
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.a11y_back
import shangkeschedule.shared.generated.resources.a11y_cancel_editing
import shangkeschedule.shared.generated.resources.a11y_devtools
import shangkeschedule.shared.generated.resources.a11y_enter_url
import shangkeschedule.shared.generated.resources.a11y_load
import shangkeschedule.shared.generated.resources.a11y_more_options
import shangkeschedule.shared.generated.resources.action_execute_import
import shangkeschedule.shared.generated.resources.action_navigate_to_timetable
import shangkeschedule.shared.generated.resources.action_refresh
import shangkeschedule.shared.generated.resources.action_retry
import shangkeschedule.shared.generated.resources.action_switch_to_desktop_mode
import shangkeschedule.shared.generated.resources.action_switch_to_phone_mode
import shangkeschedule.shared.generated.resources.action_use_current_url
import shangkeschedule.shared.generated.resources.arrow_back_24px
import shangkeschedule.shared.generated.resources.arrow_forward_24px
import shangkeschedule.shared.generated.resources.build_24px
import shangkeschedule.shared.generated.resources.desktop_windows_24px
import shangkeschedule.shared.generated.resources.empty_classroom_locate
import shangkeschedule.shared.generated.resources.empty_classroom_scan
import shangkeschedule.shared.generated.resources.grade_import_recognize
import shangkeschedule.shared.generated.resources.item_devtools_debug
import shangkeschedule.shared.generated.resources.link_24px
import shangkeschedule.shared.generated.resources.more_vert_24px
import shangkeschedule.shared.generated.resources.phone_android_24px
import shangkeschedule.shared.generated.resources.placeholder_enter_url_full
import shangkeschedule.shared.generated.resources.refresh_24px
import shangkeschedule.shared.generated.resources.study_import_recognize

/** 内嵌 WebView 顶栏（含地址编辑与溢出菜单）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WebViewTopBar(
    pageTitle: String,
    inputUrl: String,
    isEditingUrl: Boolean,
    expanded: Boolean,
    isDesktopMode: Boolean,
    isDeveloperModeEnabled: Boolean,
    isDevToolsEnabled: Boolean,
    onInputUrlChange: (String) -> Unit,
    onBackClick: () -> Unit,
    onSearch: (String) -> Unit,
    onEnterEditUrl: () -> Unit,
    onExpandedChange: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onUseCurrentUrl: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onToggleDevTools: () -> Unit
) {
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onBackClick) {
                Icon(
                    vectorResource(Res.drawable.arrow_back_24px),
                    contentDescription = stringResource(
                        if (isEditingUrl) Res.string.a11y_cancel_editing else Res.string.a11y_back
                    )
                )
            }
        },
        title = {
            if (isEditingUrl) {
                AppTextField(
                    value = inputUrl,
                    onValueChange = onInputUrlChange,
                    placeholder = stringResource(Res.string.placeholder_enter_url_full),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { onSearch(inputUrl) }),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                )
            } else {
                Text(
                    text = pageTitle,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        actions = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isEditingUrl) {
                    IconButton(
                        onClick = { onSearch(inputUrl) },
                        enabled = isValidEditableWebUrl(inputUrl)
                    ) {
                        Icon(
                            vectorResource(Res.drawable.arrow_forward_24px),
                            contentDescription = stringResource(Res.string.a11y_load)
                        )
                    }
                } else {
                    IconButton(onClick = onEnterEditUrl) {
                        Icon(
                            vectorResource(Res.drawable.link_24px),
                            contentDescription = stringResource(Res.string.a11y_enter_url)
                        )
                    }
                }

                IconButton(onClick = { onExpandedChange(true) }) {
                    Icon(
                        vectorResource(Res.drawable.more_vert_24px),
                        contentDescription = stringResource(Res.string.a11y_more_options)
                    )
                }

                TelegramMenu(
                    expanded = expanded,
                    onDismissRequest = { onExpandedChange(false) }
                ) {
                    TelegramMenuItem(
                        icon = vectorResource(Res.drawable.refresh_24px),
                        text = stringResource(Res.string.action_refresh),
                        onClick = {
                            onRefresh()
                            onExpandedChange(false)
                        }
                    )
                    TelegramMenuItem(
                        icon = vectorResource(Res.drawable.link_24px),
                        text = stringResource(Res.string.action_use_current_url),
                        onClick = {
                            onUseCurrentUrl()
                            onExpandedChange(false)
                        }
                    )
                    if (!isDesktopPlatform) {
                        val switchTextId = if (isDesktopMode) Res.string.action_switch_to_phone_mode else Res.string.action_switch_to_desktop_mode
                        val switchIcon = vectorResource(if (isDesktopMode) Res.drawable.phone_android_24px else Res.drawable.desktop_windows_24px)
                        TelegramMenuItem(
                            icon = switchIcon,
                            text = stringResource(switchTextId),
                            onClick = {
                                onToggleDesktopMode()
                                onExpandedChange(false)
                            }
                        )
                    }
                    if (isDeveloperModeEnabled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable {
                                    onToggleDevTools()
                                    onExpandedChange(false)
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = vectorResource(Res.drawable.build_24px),
                                    contentDescription = stringResource(Res.string.a11y_devtools),
                                    tint = appColors().textSecondary,
                                    modifier = Modifier.size(appIconSize().medium)
                                )
                                Text(
                                    text = stringResource(Res.string.item_devtools_debug),
                                    modifier = Modifier.padding(start = 14.dp),
                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = appType().body),
                                    fontWeight = appType().captionWeight,
                                    color = appColors().textPrimary
                                )
                            }
                            AppSwitch(checked = isDevToolsEnabled, onCheckedChange = null)
                        }
                    }
                }
            }
        }
    )
}

/** 内嵌 WebView 底部操作栏（按用途分流）。 */
@Composable
internal fun WebViewBottomBar(
    isCourseMode: Boolean,
    isGradeMode: Boolean,
    isEmptyClassroomMode: Boolean,
    isStudyMode: Boolean,
    canExecuteImport: Boolean,
    gradeScanRunning: Boolean,
    emptyScanRunning: Boolean,
    studyScanRunning: Boolean,
    onExecuteImport: () -> Unit,
    onNavigateToTimetable: () -> Unit,
    onStartGradeScan: () -> Unit,
    onLocateEmptyClassroom: () -> Unit,
    onStartEmptyClassroomScan: () -> Unit,
    onStartStudyScan: () -> Unit
) {
    BottomAppBar(
        modifier = Modifier.fillMaxWidth().imePadding(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        content = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = appSpacing().pageHorizontal),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isCourseMode) {
                    Button(
                        onClick = onExecuteImport,
                        enabled = canExecuteImport,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(Res.string.action_execute_import))
                    }
                    OutlinedButton(
                        onClick = onNavigateToTimetable,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(Res.string.action_navigate_to_timetable))
                    }
                }
                if (isGradeMode) {
                    Button(
                        onClick = onStartGradeScan,
                        enabled = !gradeScanRunning,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(Res.string.grade_import_recognize))
                    }
                }
                if (isEmptyClassroomMode) {
                    OutlinedButton(
                        onClick = onLocateEmptyClassroom,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(Res.string.empty_classroom_locate))
                    }
                    Button(
                        onClick = onStartEmptyClassroomScan,
                        enabled = !emptyScanRunning,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(Res.string.empty_classroom_scan))
                    }
                }
                if (isStudyMode) {
                    Button(
                        onClick = onStartStudyScan,
                        enabled = !studyScanRunning,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(Res.string.study_import_recognize))
                    }
                }
            }
        }
    )
}

/** 底部运行态提示条。 */
@Composable
internal fun WebViewRunningBanner(
    text: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = appSpacing().pageHorizontal, vertical = appSpacing().listGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ThemedLoadingIndicator(modifier = Modifier.size(16.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = appType().body),
            color = appColors().textSecondary
        )
    }
}

/** 导入失败常驻提示条（含重试按钮）。 */
@Composable
internal fun WebViewImportFailedBanner(
    reason: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = appSpacing().pageHorizontal, vertical = appSpacing().listGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = reason,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = appType().body),
            color = appColors().textSecondary,
            modifier = Modifier.weight(1f)
        )
        Button(onClick = onRetry) {
            Text(stringResource(Res.string.action_retry))
        }
    }
}

/** 页面加载失败全屏覆盖层。 */
@Composable
internal fun WebViewLoadErrorOverlay(
    message: String,
    detail: String,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center
    ) {
        AppErrorState(
            hint = "$message\n$detail",
            fillScreen = true,
            onRetry = onRetry
        )
    }
}
