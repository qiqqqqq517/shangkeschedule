package com.shangkeschedule.ui.settings.time

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.data.db.main.TimeSlotScheme
import com.shangkeschedule.ui.components.AppCard
import com.shangkeschedule.ui.components.AppSectionHeader
import com.shangkeschedule.ui.components.AppSwitch
import com.shangkeschedule.ui.components.ToastManager
import com.shangkeschedule.ui.theme.GroupCardStyle
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appGroupCard
import com.shangkeschedule.ui.theme.appIconSize
import com.shangkeschedule.ui.theme.appShapes
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import com.shangkeschedule.ui.theme.glacierGlassRim
import com.shangkeschedule.ui.theme.mistSurface
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.a11y_delete_scheme
import shangkeschedule.shared.generated.resources.a11y_delete_time_slot
import shangkeschedule.shared.generated.resources.a11y_edit_scheme_dates
import shangkeschedule.shared.generated.resources.action_new_scheme
import shangkeschedule.shared.generated.resources.action_restore_default
import shangkeschedule.shared.generated.resources.auto_switch_item_title
import shangkeschedule.shared.generated.resources.check_24px
import shangkeschedule.shared.generated.resources.chevron_right_24px
import shangkeschedule.shared.generated.resources.default_scheme_name
import shangkeschedule.shared.generated.resources.delete_24px
import shangkeschedule.shared.generated.resources.desc_auto_switch_scheme
import shangkeschedule.shared.generated.resources.edit_24px
import shangkeschedule.shared.generated.resources.hint_scheme_in_use
import shangkeschedule.shared.generated.resources.label_break_duration_minutes
import shangkeschedule.shared.generated.resources.label_class_duration_minutes
import shangkeschedule.shared.generated.resources.text_scheme_dates_range
import shangkeschedule.shared.generated.resources.text_scheme_dates_range_cross_year
import shangkeschedule.shared.generated.resources.text_scheme_dates_unset
import shangkeschedule.shared.generated.resources.time_slot_section_number
import shangkeschedule.shared.generated.resources.title_auto_switch_scheme
import shangkeschedule.shared.generated.resources.title_default_duration_settings
import shangkeschedule.shared.generated.resources.title_scheme_selector
import shangkeschedule.shared.generated.resources.toast_break_duration_non_negative
import shangkeschedule.shared.generated.resources.toast_class_duration_positive

/** 作息方案选择器：展示当前方案，支持切换、新建与删除方案。 */
@Composable
fun SchemeSelector(
    currentSchemeId: String,
    schemeIds: List<String>,
    schemeMetas: List<TimeSlotScheme>,
    onSwitch: (String) -> Unit,
    onCreate: () -> Unit,
    onDelete: (String) -> Unit,
    onEditDates: (String) -> Unit
) {
    val titleSchemeSelector = stringResource(Res.string.title_scheme_selector)
    val defaultSchemeName = stringResource(Res.string.default_scheme_name)
    val actionNewScheme = stringResource(Res.string.action_new_scheme)
    val a11yDeleteScheme = stringResource(Res.string.a11y_delete_scheme)
    val a11yEditSchemeDates = stringResource(Res.string.a11y_edit_scheme_dates)
    val textSchemeDatesUnset = stringResource(Res.string.text_scheme_dates_unset)

    val sortedSchemes = remember(schemeIds) {
        schemeIds.sortedWith(
            compareBy<String> { it != TimeSlot.DEFAULT_SCHEME_ID }.thenBy { it }
        )
    }
    var expanded by remember { mutableStateOf(false) }

    fun displayName(schemeId: String): String =
        if (schemeId == TimeSlot.DEFAULT_SCHEME_ID) defaultSchemeName else schemeId

    Column(modifier = Modifier.fillMaxWidth()) {
        AppSectionHeader(titleSchemeSelector)
        AppCard(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = true }
                    .padding(horizontal = appSpacing().cardInner, vertical = appSpacing().sectionTitleGap)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(appShapes().capsule)
                            .border(1.dp, appColors().divider, appShapes().capsule)
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = displayName(currentSchemeId),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.sp,
                                fontWeight = appType().captionWeight
                            ),
                            color = appColors().textPrimary
                        )
                    }
                    Text(
                        text = stringResource(Res.string.hint_scheme_in_use),
                        style = MaterialTheme.typography.bodyMedium,
                        color = appColors().textSecondary
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Icon(
                        imageVector = vectorResource(Res.drawable.chevron_right_24px),
                        contentDescription = null,
                        tint = appColors().textSecondary,
                        modifier = Modifier.size(appIconSize().small).alpha(0.7f)
                    )
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    sortedSchemes.forEach { scheme ->
                        val meta = schemeMetas.firstOrNull { it.schemeId == scheme }
                        val start = meta?.startMonthDay
                        val end = meta?.endMonthDay
                        val rangeText = if (start != null && end != null) {
                            val crossYear = TimeSlotScheme.parseMonthDay(start) > TimeSlotScheme.parseMonthDay(end)
                            if (crossYear) {
                                stringResource(Res.string.text_scheme_dates_range_cross_year, start, end)
                            } else {
                                stringResource(Res.string.text_scheme_dates_range, start, end)
                            }
                        } else {
                            textSchemeDatesUnset
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    expanded = false
                                    if (scheme != currentSchemeId) onSwitch(scheme)
                                }
                                .padding(horizontal = appSpacing().cardInner, vertical = appSpacing().sectionTitleGap),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayName(scheme),
                                    style = if (scheme == currentSchemeId) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    text = rangeText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = appColors().textSecondary
                                )
                            }
                            if (scheme == currentSchemeId) {
                                Icon(
                                    vectorResource(Res.drawable.check_24px),
                                    contentDescription = null,
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }
                            IconButton(onClick = {
                                expanded = false
                                onEditDates(scheme)
                            }) {
                                Icon(vectorResource(Res.drawable.edit_24px), contentDescription = a11yEditSchemeDates)
                            }
                            if (scheme != TimeSlot.DEFAULT_SCHEME_ID) {
                                IconButton(onClick = {
                                    expanded = false
                                    onDelete(scheme)
                                }) {
                                    Icon(vectorResource(Res.drawable.delete_24px), contentDescription = a11yDeleteScheme)
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = appColors().divider, thickness = 0.5.dp)
                    DropdownMenuItem(
                        text = { Text(actionNewScheme) },
                        onClick = {
                            expanded = false
                            onCreate()
                        }
                    )
                }
            }
        }
    }
}

/** 默认时长设置。 */
@Composable
fun DefaultDurationSettings(
    defaultClassDuration: Int,
    onClassDurationChange: (Int) -> Unit,
    defaultBreakDuration: Int,
    onBreakDurationChange: (Int) -> Unit
) {
    val titleDefaultDurationSettings = stringResource(Res.string.title_default_duration_settings)
    val labelClassDuration = stringResource(Res.string.label_class_duration_minutes)
    val toastClassDurationPositive = stringResource(Res.string.toast_class_duration_positive)
    val labelBreakDuration = stringResource(Res.string.label_break_duration_minutes)
    val toastBreakDurationNonNegative = stringResource(Res.string.toast_break_duration_non_negative)

    Column(modifier = Modifier.fillMaxWidth()) {
        AppSectionHeader(titleDefaultDurationSettings)
        AppCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DurationNumberField(
                    label = labelClassDuration,
                    value = if (defaultClassDuration == 0) "" else defaultClassDuration.toString(),
                    onValueChange = { newValueStr ->
                        val newIntValue = newValueStr.toIntOrNull()
                        if (newValueStr.isEmpty()) {
                            onClassDurationChange(0)
                        } else if (newIntValue != null && newIntValue > 0) {
                            onClassDurationChange(newIntValue)
                        } else if (newIntValue != null) {
                            ToastManager.show(toastClassDurationPositive)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                Box(modifier = Modifier.width(0.5.dp).height(44.dp).background(appColors().divider))
                DurationNumberField(
                    label = labelBreakDuration,
                    value = if (defaultBreakDuration == -1) "" else defaultBreakDuration.toString(),
                    onValueChange = { newValueStr ->
                        val newIntValue = newValueStr.toIntOrNull()
                        if (newValueStr.isEmpty()) {
                            onBreakDurationChange(-1)
                        } else if (newIntValue != null && newIntValue >= 0) {
                            onBreakDurationChange(newIntValue)
                        } else if (newIntValue != null) {
                            ToastManager.show(toastBreakDurationNonNegative)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DurationNumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = appColors()
    var isFocused by remember { mutableStateOf(false) }
    Column(
        modifier = modifier.padding(horizontal = appSpacing().cardInner, vertical = appSpacing().sectionTitleGap),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 13.sp,
                fontWeight = appType().captionWeight
            ),
            color = colors.textSecondary
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 22.sp,
                fontWeight = appType().titleWeight,
                lineHeight = 26.sp,
                fontFeatureSettings = appType().timeFeature,
                color = if (isFocused) colors.primary else colors.textPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clip(appShapes().chipSmall)
                .background(colors.inputBg)
                .border(
                    width = if (isFocused) 1.dp else 0.5.dp,
                    color = if (isFocused) colors.primary else colors.divider,
                    shape = appShapes().chipSmall
                )
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .onFocusChanged { isFocused = it.isFocused }
        )
    }
}

/** 单个时间段列表项。 */
@Composable
fun TimeSlotItem(
    timeSlot: TimeSlot,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val a11yDeleteTimeSlot = stringResource(Res.string.a11y_delete_time_slot)
    val colors = appColors()

    AppCard(modifier = Modifier.fillMaxWidth(), onClick = onEditClick) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(appSpacing().sectionTitleGap)
                ) {
                    Text(
                        text = stringResource(Res.string.time_slot_section_number, timeSlot.number.toString()),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = appType().titleWeight
                        ),
                        color = colors.textPrimary,
                        maxLines = 1
                    )
                    if (!timeSlot.alias.isNullOrBlank()) {
                        Text(
                            text = timeSlot.alias.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = "${timeSlot.startTime} – ${timeSlot.endTime}",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        letterSpacing = 0.02.sp
                    ),
                    color = colors.textSecondary,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Box(
                modifier = Modifier.size(48.dp).clickable(onClick = onDeleteClick),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.inputBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = vectorResource(Res.drawable.delete_24px),
                        contentDescription = a11yDeleteTimeSlot,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(appIconSize().small)
                    )
                }
            }
        }
    }
}

/** 「恢复默认」整宽卡片钮。 */
@Composable
internal fun RestoreDefaultButton(onClick: () -> Unit) {
    val colors = appColors()
    val card = appGroupCard()
    val shape = if (card.style == GroupCardStyle.PAPER_GROUPED) RoundedCornerShape(14.dp) else appShapes().card
    val containerModifier = when (card.style) {
        GroupCardStyle.SOFT_TEXTURE -> Modifier.mistSurface(
            shape = shape,
            containerColor = colors.cardBgElevated,
            elevation = 6.dp
        )
        GroupCardStyle.PAPER_GROUPED -> Modifier
            .clip(shape)
            .background(colors.cardBgElevated)
            .border(0.5.dp, colors.divider, shape)
        GroupCardStyle.GLASS_CARD -> Modifier
            .clip(shape)
            .background(colors.cardBgElevated)
            .glacierGlassRim(shape)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(containerModifier)
            .clickable(onClick = onClick)
            .padding(horizontal = appSpacing().cardInner, vertical = appSpacing().sectionTitleGap),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(Res.string.action_restore_default),
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 16.sp,
                fontWeight = appType().captionWeight
            ),
            color = colors.primary
        )
    }
}

/** 自动切换作息方案开关。 */
@Composable
fun AutoSwitchToggle(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val titleAutoSwitchScheme = stringResource(Res.string.title_auto_switch_scheme)
    val itemTitle = stringResource(Res.string.auto_switch_item_title)
    val descAutoSwitchScheme = stringResource(Res.string.desc_auto_switch_scheme)
    val colors = appColors()

    Column(modifier = Modifier.fillMaxWidth()) {
        AppSectionHeader(titleAutoSwitchScheme)
        AppCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = appSpacing().cardInner, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = itemTitle,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = appType().captionWeight
                        ),
                        color = colors.textPrimary
                    )
                    Text(
                        text = descAutoSwitchScheme,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                AppSwitch(checked = enabled, onCheckedChange = onToggle)
            }
        }
    }
}
