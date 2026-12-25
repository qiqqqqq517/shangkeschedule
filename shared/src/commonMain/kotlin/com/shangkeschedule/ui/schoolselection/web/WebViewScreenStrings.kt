package com.shangkeschedule.ui.schoolselection.web

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.stringResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.action_close
import shangkeschedule.shared.generated.resources.empty_classroom_capacity
import shangkeschedule.shared.generated.resources.empty_classroom_copied
import shangkeschedule.shared.generated.resources.empty_classroom_copy
import shangkeschedule.shared.generated.resources.empty_classroom_dialog_hint
import shangkeschedule.shared.generated.resources.empty_classroom_dialog_title
import shangkeschedule.shared.generated.resources.empty_classroom_locate_found
import shangkeschedule.shared.generated.resources.empty_classroom_locate_not_found
import shangkeschedule.shared.generated.resources.empty_classroom_no_result
import shangkeschedule.shared.generated.resources.empty_classroom_scanning
import shangkeschedule.shared.generated.resources.grade_import_no_result
import shangkeschedule.shared.generated.resources.scan_timeout
import shangkeschedule.shared.generated.resources.status_disabled
import shangkeschedule.shared.generated.resources.status_enabled
import shangkeschedule.shared.generated.resources.study_import_grade_none
import shangkeschedule.shared.generated.resources.study_import_no_adapter
import shangkeschedule.shared.generated.resources.study_import_no_result
import shangkeschedule.shared.generated.resources.study_import_reading
import shangkeschedule.shared.generated.resources.study_nav_timeout
import shangkeschedule.shared.generated.resources.study_page_not_found
import shangkeschedule.shared.generated.resources.study_scan_timeout
import shangkeschedule.shared.generated.resources.title_enter_url
import shangkeschedule.shared.generated.resources.title_loading
import shangkeschedule.shared.generated.resources.toast_devtools_enabled_format
import shangkeschedule.shared.generated.resources.toast_executing_import_script
import shangkeschedule.shared.generated.resources.toast_import_script_not_found
import shangkeschedule.shared.generated.resources.toast_load_import_script_failed
import shangkeschedule.shared.generated.resources.toast_navigating_to_timetable
import shangkeschedule.shared.generated.resources.toast_no_script_manual_import
import shangkeschedule.shared.generated.resources.toast_switched_to_desktop
import shangkeschedule.shared.generated.resources.toast_switched_to_phone
import shangkeschedule.shared.generated.resources.toast_timetable_entry_not_found
import shangkeschedule.shared.generated.resources.webview_load_error_detail
import shangkeschedule.shared.generated.resources.webview_load_error_fmt
import shangkeschedule.shared.generated.resources.webview_load_error_generic

internal data class WebViewScreenStrings(
    val titleEnterUrl: String,
    val titleLoading: String,
    val toastSwitchedToDesktop: String,
    val toastSwitchedToPhone: String,
    val toastNoManualImport: String,
    val toastExecutingImport: String,
    val toastImportNotFoundFmt: String,
    val toastLoadImportFailedFmt: String,
    val toastNavigatingToTimetable: String,
    val toastTimetableEntryNotFound: String,
    val loadErrorGeneric: String,
    val loadErrorDetail: String,
    val loadErrorFmt: String,
    val toastDevToolsEnabled: String,
    val toastDevToolsDisabled: String,
    val toastGradeNoResult: String,
    val toastEmptyNoResult: String,
    val toastEmptyLocateFound: String,
    val toastEmptyLocateNotFound: String,
    val toastEmptyCopied: String,
    val emptyDialogTitle: String,
    val emptyDialogHint: String,
    val emptyCopyText: String,
    val emptyCloseText: String,
    val emptyCapacityPattern: String,
    val statusReadingEmpty: String,
    val toastStudyNoAdapter: String,
    val toastStudyNoResult: String,
    val toastStudyTimeout: String,
    val toastStudyGradeNone: String,
    val toastStudyNavTimeout: String,
    val toastScanTimeout: String,
    val toastStudyPageNotFound: String,
    val statusReadingStudy: String
)

@Composable
internal fun rememberWebViewScreenStrings(): WebViewScreenStrings {
    val statusEnabled = stringResource(Res.string.status_enabled)
    val statusDisabled = stringResource(Res.string.status_disabled)
    return WebViewScreenStrings(
        titleEnterUrl = stringResource(Res.string.title_enter_url),
        titleLoading = stringResource(Res.string.title_loading),
        toastSwitchedToDesktop = stringResource(Res.string.toast_switched_to_desktop),
        toastSwitchedToPhone = stringResource(Res.string.toast_switched_to_phone),
        toastNoManualImport = stringResource(Res.string.toast_no_script_manual_import),
        toastExecutingImport = stringResource(Res.string.toast_executing_import_script),
        toastImportNotFoundFmt = stringResource(Res.string.toast_import_script_not_found, "%s"),
        toastLoadImportFailedFmt = stringResource(Res.string.toast_load_import_script_failed, "%s"),
        toastNavigatingToTimetable = stringResource(Res.string.toast_navigating_to_timetable),
        toastTimetableEntryNotFound = stringResource(Res.string.toast_timetable_entry_not_found),
        loadErrorGeneric = stringResource(Res.string.webview_load_error_generic),
        loadErrorDetail = stringResource(Res.string.webview_load_error_detail),
        loadErrorFmt = stringResource(Res.string.webview_load_error_fmt, "%s"),
        toastDevToolsEnabled = stringResource(Res.string.toast_devtools_enabled_format, statusEnabled),
        toastDevToolsDisabled = stringResource(Res.string.toast_devtools_enabled_format, statusDisabled),
        toastGradeNoResult = stringResource(Res.string.grade_import_no_result),
        toastEmptyNoResult = stringResource(Res.string.empty_classroom_no_result),
        toastEmptyLocateFound = stringResource(Res.string.empty_classroom_locate_found),
        toastEmptyLocateNotFound = stringResource(Res.string.empty_classroom_locate_not_found),
        toastEmptyCopied = stringResource(Res.string.empty_classroom_copied),
        emptyDialogTitle = stringResource(Res.string.empty_classroom_dialog_title),
        emptyDialogHint = stringResource(Res.string.empty_classroom_dialog_hint),
        emptyCopyText = stringResource(Res.string.empty_classroom_copy),
        emptyCloseText = stringResource(Res.string.action_close),
        emptyCapacityPattern = stringResource(Res.string.empty_classroom_capacity),
        statusReadingEmpty = stringResource(Res.string.empty_classroom_scanning),
        toastStudyNoAdapter = stringResource(Res.string.study_import_no_adapter),
        toastStudyNoResult = stringResource(Res.string.study_import_no_result),
        toastStudyTimeout = stringResource(Res.string.study_scan_timeout),
        toastStudyGradeNone = stringResource(Res.string.study_import_grade_none),
        toastStudyNavTimeout = stringResource(Res.string.study_nav_timeout),
        toastScanTimeout = stringResource(Res.string.scan_timeout),
        toastStudyPageNotFound = stringResource(Res.string.study_page_not_found),
        statusReadingStudy = stringResource(Res.string.study_import_reading)
    )
}
