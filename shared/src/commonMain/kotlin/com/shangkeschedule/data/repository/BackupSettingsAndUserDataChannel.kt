package com.shangkeschedule.data.repository

import androidx.room3.withWriteTransaction
import com.shangkeschedule.data.db.main.CourseNote
import com.shangkeschedule.data.db.main.CurriculumCourse
import com.shangkeschedule.data.db.main.Grade
import com.shangkeschedule.data.db.main.MAX_SECTIONS_LENGTH
import com.shangkeschedule.data.db.main.MainAppDatabase
import com.shangkeschedule.data.db.main.ScheduleEvent
import com.shangkeschedule.data.db.main.TodoItem
import com.shangkeschedule.data.model.AppSettingsModel
import com.shangkeschedule.data.model.AppThemeMode
import com.shangkeschedule.data.model.AppThemePreset
import com.shangkeschedule.data.model.AutoControlMode
import com.shangkeschedule.data.model.CourseImportExport
import com.shangkeschedule.data.model.CourseImportExport.AppSettingsBackupEnvelope
import com.shangkeschedule.data.model.CourseImportExport.AppSettingsBackupModel
import com.shangkeschedule.data.model.CourseImportExport.CourseNoteBackupModel
import com.shangkeschedule.data.model.CourseImportExport.CurriculumCourseBackupModel
import com.shangkeschedule.data.model.CourseImportExport.GradeBackupModel
import com.shangkeschedule.data.model.CourseImportExport.NoteImageBackupModel
import com.shangkeschedule.data.model.CourseImportExport.ScheduleEventBackupModel
import com.shangkeschedule.data.model.CourseImportExport.TodoBackupModel
import com.shangkeschedule.data.model.CourseImportExport.UserDataBackupEnvelope
import com.shangkeschedule.data.model.CreditRequirement
import com.shangkeschedule.data.model.GpaScale
import com.shangkeschedule.data.model.MorningAlarmMode
import com.shangkeschedule.data.model.MorningAlarmWeeklyTimes
import com.shangkeschedule.data.model.NextCardMode
import com.shangkeschedule.data.model.RefreshRateMode
import com.shangkeschedule.data.model.StartScreen
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.ui.schedule.ScheduleViewMode
import com.shangkeschedule.ui.theme.AnimationGroup
import com.shangkeschedule.ui.theme.AnimationStyle
import com.shangkeschedule.ui.theme.MotionSpeed
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import org.jetbrains.compose.resources.getString
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.backup_err_corrupted
import shangkeschedule.shared.generated.resources.backup_err_empty
import shangkeschedule.shared.generated.resources.backup_err_version_too_new

private const val MIN_NOTES_SCHEMA_VERSION = 3
private const val MIN_IMAGES_SCHEMA_VERSION = 5
private const val MAX_NOTE_IMAGE_COUNT = 10_000
private const val MAX_GLASS_BLUR_DP = 24f
private const val MAX_MORNING_ALARM_LEAD_MIN = 180
private val NOTE_IMAGE_KEY_REGEX = Regex("""image-[0-9]+""")

/**
 * 应用设置与全局用户数据（待办/日程/成绩/笔记/培养方案）备份/恢复通道（自 `BackupRepository` 拆分）。
 */
internal class BackupSettingsAndUserDataChannel(
    private val database: MainAppDatabase,
    private val courseTableRepository: CourseTableRepository,
    private val appSettingsRepository: AppSettingsRepository,
    private val courseNoteRepository: CourseNoteRepository
) {
    @OptIn(ExperimentalSerializationApi::class)
    suspend fun exportAppSettingsBytes(): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val settings = appSettingsRepository.getAppSettingsOnce()
            val backupModel = buildAppSettingsBackupModel(settings, courseNoteRepository)
            val envelope = AppSettingsBackupEnvelope(
                backupTimestamp = Clock.System.now().toEpochMilliseconds(),
                appVersionCode = BackupRepository.APP_SETTINGS_SCHEMA_VERSION,
                settings = backupModel
            )
            CourseImportExport.cbor.encodeToByteArray(AppSettingsBackupEnvelope.serializer(), envelope)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun restoreAppSettingsBytes(settingsBytes: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (settingsBytes.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException(getString(Res.string.backup_err_empty)))
            }
            val envelope = try {
                CourseImportExport.cbor.decodeFromByteArray(AppSettingsBackupEnvelope.serializer(), settingsBytes)
            } catch (_: SerializationException) {
                return@withContext Result.failure(IllegalStateException(getString(Res.string.backup_err_corrupted)))
            } catch (_: IllegalArgumentException) {
                return@withContext Result.failure(IllegalStateException(getString(Res.string.backup_err_corrupted)))
            }
            if (envelope.appVersionCode > BackupRepository.APP_SETTINGS_SCHEMA_VERSION) {
                return@withContext Result.failure(
                    IllegalStateException(getString(Res.string.backup_err_version_too_new))
                )
            }

            val bm = envelope.settings
            val currentSettings = appSettingsRepository.getAppSettingsOnce()
            val (resolvedAvatarPath, newAvatarPath) = resolveRestoredAvatarPath(
                bm = bm,
                currentAvatarPath = currentSettings.profileAvatarPath,
                courseNoteRepository = courseNoteRepository
            )
            // 指针有效性校验（E10）：确保 currentCourseTableId 指向本机存在的课表。
            val validTableIds = courseTableRepository.getAllCourseTables().first().map { it.id }.toSet()
            val resolvedCurrentTableId = bm.currentCourseTableId.takeIf { it.isNotBlank() && it in validTableIds }
                ?: currentSettings.currentCourseTableId.takeIf { it in validTableIds }
                ?: validTableIds.firstOrNull().orEmpty()

            val restoredSettings = buildRestoredAppSettings(
                current = currentSettings,
                bm = bm,
                resolvedCurrentTableId = resolvedCurrentTableId,
                resolvedAvatarPath = resolvedAvatarPath
            ).let { applyRestoredAlarmAndCredit(it, currentSettings, bm) }
            persistRestoredSettings(currentSettings.profileAvatarPath, newAvatarPath, restoredSettings)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun applyRestoredAlarmAndCredit(
        base: AppSettingsModel,
        current: AppSettingsModel,
        bm: AppSettingsBackupModel
    ): AppSettingsModel = base.copy(
        morningAlarmEnabled = bm.morningAlarmEnabled ?: current.morningAlarmEnabled,
        morningAlarmLeadMinutes = (bm.morningAlarmLeadMinutes ?: current.morningAlarmLeadMinutes)
            .coerceIn(0, MAX_MORNING_ALARM_LEAD_MIN),
        morningAlarmMode = MorningAlarmMode.parseOrNull(bm.morningAlarmMode) ?: current.morningAlarmMode,
        morningAlarmWeeklyTimes = bm.morningAlarmWeeklyTimes?.let(MorningAlarmWeeklyTimes::normalize)
            ?: current.morningAlarmWeeklyTimes,
        creditRequirements = bm.creditRequirements?.let { CreditRequirement.decode(it) } ?: current.creditRequirements,
        gpaScale = parseEnumOrDefault(bm.gpaScale, current.gpaScale),
        nextClassNotificationEnabled = bm.nextClassNotificationEnabled ?: current.nextClassNotificationEnabled,
        examCountdownReminderEnabled = bm.examCountdownReminderEnabled ?: current.examCountdownReminderEnabled
    )

    private suspend fun persistRestoredSettings(
        previousAvatarPath: String,
        newAvatarPath: String?,
        restoredSettings: AppSettingsModel
    ) {
        try {
            appSettingsRepository.insertOrUpdateAppSettings(restoredSettings)
            appSettingsRepository.updateSupplementalSettingsAtomically(restoredSettings)
        } catch (e: Exception) {
            if (newAvatarPath != null) courseNoteRepository.deleteAvatar(newAvatarPath)
            throw e
        }
        if (newAvatarPath != null && previousAvatarPath.isNotBlank() && previousAvatarPath != newAvatarPath) {
            courseNoteRepository.deleteAvatar(previousAvatarPath)
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun exportUserDataBytes(): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val (notes, images) = exportNotesAndImages(database, courseNoteRepository)
            val envelope = UserDataBackupEnvelope(
                backupTimestamp = Clock.System.now().toEpochMilliseconds(),
                appVersionCode = CourseImportExport.USER_DATA_SCHEMA_VERSION,
                todos = database.todoDao().getAllTodosOnce().map {
                    TodoBackupModel(
                        id = it.id, date = it.date, title = it.title, note = it.note,
                        time = it.time, done = it.done, sortOrder = it.sortOrder,
                        createdAt = it.createdAt, updatedAt = it.updatedAt
                    )
                },
                events = database.scheduleEventDao().getAllEventsOnce().map {
                    ScheduleEventBackupModel(
                        id = it.id, date = it.date, title = it.title, category = it.category,
                        isAllDay = it.isAllDay, startTime = it.startTime, endTime = it.endTime,
                        location = it.location, note = it.note, done = it.done,
                        createdAt = it.createdAt, updatedAt = it.updatedAt
                    )
                },
                grades = database.gradeDao().getAllGradesOnce().map {
                    GradeBackupModel(
                        id = it.id, semester = it.semester, courseName = it.courseName,
                        credit = it.credit, scoreText = it.scoreText, scoreValue = it.scoreValue,
                        gradePoint = it.gradePoint, category = it.category, isRetake = it.isRetake,
                        note = it.note, source = it.source, createdAt = it.createdAt, updatedAt = it.updatedAt
                    )
                },
                notes = notes,
                curriculumCourses = database.curriculumCourseDao().getAllOnce().map {
                    CurriculumCourseBackupModel(
                        id = it.id, courseName = it.courseName, category = it.category,
                        credit = it.credit, suggestedTerm = it.suggestedTerm, source = it.source,
                        createdAt = it.createdAt, updatedAt = it.updatedAt
                    )
                },
                noteImages = images
            )
            CourseImportExport.cbor.encodeToByteArray(UserDataBackupEnvelope.serializer(), envelope)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e(BACKUP_LOG_TAG, "用户数据备份失败", e)
            null
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun restoreUserDataBytes(
        bytes: ByteArray,
        preRestoreNotes: List<CourseNote>? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val writtenImages = mutableListOf<String>()
        var committed = false
        try {
            if (bytes.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException(getString(Res.string.backup_err_empty)))
            }
            val envelope = try {
                CourseImportExport.cbor.decodeFromByteArray(UserDataBackupEnvelope.serializer(), bytes)
            } catch (_: SerializationException) {
                return@withContext Result.failure(IllegalStateException(getString(Res.string.backup_err_corrupted)))
            } catch (_: IllegalArgumentException) {
                return@withContext Result.failure(IllegalStateException(getString(Res.string.backup_err_corrupted)))
            }
            if (envelope.appVersionCode > CourseImportExport.USER_DATA_SCHEMA_VERSION) {
                return@withContext Result.failure(
                    IllegalStateException(getString(Res.string.backup_err_version_too_new))
                )
            }
            val imagePaths = stageBackupNoteImages(envelope, courseNoteRepository, writtenImages)
            database.withWriteTransaction {
                restoreTodosAndEventsLocked(database, envelope)
                restoreCourseNotesLocked(
                    database = database,
                    envelope = envelope,
                    imagePaths = imagePaths,
                    preRestoreNotes = preRestoreNotes,
                    courseNoteRepository = courseNoteRepository
                )
                restoreGradesAndCurriculumLocked(database, envelope)
            }
            committed = true
            Result.success(Unit)
        } catch (e: CancellationException) {
            // R40-11：协程取消信号必须原样重抛。
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            if (!committed && writtenImages.isNotEmpty()) {
                courseNoteRepository.deleteImages(writtenImages.joinToString("\n"))
            }
        }
    }

    suspend fun restoreRetainedLocalNotes(preRestoreNotes: List<CourseNote>) {
        database.withWriteTransaction {
            restoreRetainedLocalNotesLocked(database, preRestoreNotes, courseNoteRepository)
        }
    }
}

private inline fun <reified T : Enum<T>> parseEnumOrDefault(raw: String?, default: T): T =
    raw?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: default

private suspend fun buildAppSettingsBackupModel(
    settings: AppSettingsModel,
    courseNoteRepository: CourseNoteRepository
): AppSettingsBackupModel = AppSettingsBackupModel(
    currentCourseTableId = settings.currentCourseTableId,
    reminderEnabled = settings.reminderEnabled,
    remindBeforeMinutes = settings.remindBeforeMinutes,
    skippedDates = settings.skippedDates,
    autoModeEnabled = settings.autoModeEnabled,
    autoControlMode = settings.autoControlMode.name,
    compatWearableSync = settings.compatWearableSync,
    showNonCurrentWeekCourses = settings.showNonCurrentWeekCourses,
    startScreen = settings.startScreen.name,
    themeMode = settings.themeMode.name,
    themePreset = settings.themePreset.name,
    developerModeEnabled = settings.developerModeEnabled,
    coupleScheduleEnabled = settings.coupleScheduleEnabled,
    coupleShowTimeRanges = settings.coupleShowTimeRanges,
    selfCourseColorIndex = settings.selfCourseColorIndex,
    crushCourseColorIndex = settings.crushCourseColorIndex,
    scheduleViewMode = settings.scheduleViewMode.name,
    glassBlurRadiusDp = settings.glassBlurRadiusDp,
    glassRefractionEnabled = settings.glassRefractionEnabled,
    glassRefractionHeightDp = settings.glassRefractionHeightDp,
    glassRefractionAmountDp = settings.glassRefractionAmountDp,
    glassRefractionDispersion = settings.glassRefractionDispersion,
    glassRefractionDepthEffect = settings.glassRefractionDepthEffect,
    animationStyle = settings.animationStyle.name,
    disabledAnimationGroups = settings.disabledAnimationGroups.map { it.name }.toSet(),
    dynamicIslandEnabled = settings.dynamicIslandEnabled,
    reduceMotionEnabled = settings.reduceMotionEnabled,
    motionSpeed = settings.motionSpeed.name,
    nextCardMode = settings.nextCardMode.name,
    refreshRateMode = settings.refreshRateMode.name,
    profileNickname = settings.profileNickname,
    profileSchool = settings.profileSchool,
    profileCollege = settings.profileCollege,
    profileMajor = settings.profileMajor,
    profileGrade = settings.profileGrade,
    profileSignature = settings.profileSignature,
    profileAvatarPath = settings.profileAvatarPath,
    profileAvatarImage = courseNoteRepository.readAvatar(settings.profileAvatarPath)
        ?.let { NoteImageBackupModel(it) },
    morningAlarmEnabled = settings.morningAlarmEnabled,
    morningAlarmLeadMinutes = settings.morningAlarmLeadMinutes,
    morningAlarmMode = settings.morningAlarmMode.name,
    morningAlarmWeeklyTimes = MorningAlarmWeeklyTimes.normalize(settings.morningAlarmWeeklyTimes),
    creditRequirements = CreditRequirement.encode(settings.creditRequirements),
    gpaScale = settings.gpaScale.name,
    nextClassNotificationEnabled = settings.nextClassNotificationEnabled,
    examCountdownReminderEnabled = settings.examCountdownReminderEnabled
)

private suspend fun resolveRestoredAvatarPath(
    bm: AppSettingsBackupModel,
    currentAvatarPath: String,
    courseNoteRepository: CourseNoteRepository
): Pair<String, String?> {
    val avatarImageBytes = bm.profileAvatarImage?.bytes
    return if (avatarImageBytes != null) {
        val saved = courseNoteRepository.saveAvatar(avatarImageBytes)
        if (saved != null) {
            saved to saved
        } else {
            courseNoteRepository.ownedAvatarPath(currentAvatarPath)?.toString().orEmpty() to null
        }
    } else {
        val resolved = courseNoteRepository.ownedAvatarPath(bm.profileAvatarPath)?.toString()
            ?: courseNoteRepository.ownedAvatarPath(currentAvatarPath)?.toString()
            ?: ""
        resolved to null
    }
}

private fun buildRestoredAppSettings(
    current: AppSettingsModel,
    bm: AppSettingsBackupModel,
    resolvedCurrentTableId: String,
    resolvedAvatarPath: String
): AppSettingsModel = applyRestoredAlarmAndProfileSettings(
    base = current.copy(
        currentCourseTableId = resolvedCurrentTableId,
        reminderEnabled = bm.reminderEnabled,
        remindBeforeMinutes = bm.remindBeforeMinutes,
        skippedDates = bm.skippedDates,
        autoModeEnabled = bm.autoModeEnabled,
        autoControlMode = parseEnumOrDefault(bm.autoControlMode, current.autoControlMode),
        compatWearableSync = bm.compatWearableSync,
        showNonCurrentWeekCourses = bm.showNonCurrentWeekCourses,
        startScreen = parseEnumOrDefault(bm.startScreen, current.startScreen),
        themeMode = parseEnumOrDefault(bm.themeMode, current.themeMode),
        themePreset = bm.themePreset?.let { AppThemePreset.fromString(it) } ?: current.themePreset,
        developerModeEnabled = bm.developerModeEnabled,
        coupleScheduleEnabled = bm.coupleScheduleEnabled,
        coupleShowTimeRanges = bm.coupleShowTimeRanges ?: current.coupleShowTimeRanges,
        selfCourseColorIndex = bm.selfCourseColorIndex,
        crushCourseColorIndex = bm.crushCourseColorIndex,
        scheduleViewMode = parseEnumOrDefault(bm.scheduleViewMode, current.scheduleViewMode),
        glassBlurRadiusDp = bm.glassBlurRadiusDp?.coerceIn(0f, MAX_GLASS_BLUR_DP) ?: current.glassBlurRadiusDp,
        glassRefractionEnabled = bm.glassRefractionEnabled ?: current.glassRefractionEnabled,
        glassRefractionHeightDp = bm.glassRefractionHeightDp ?: current.glassRefractionHeightDp,
        glassRefractionAmountDp = bm.glassRefractionAmountDp ?: current.glassRefractionAmountDp,
        glassRefractionDispersion = bm.glassRefractionDispersion ?: current.glassRefractionDispersion,
        glassRefractionDepthEffect = bm.glassRefractionDepthEffect ?: current.glassRefractionDepthEffect,
        animationStyle = parseEnumOrDefault(bm.animationStyle, current.animationStyle)
    ),
    current = current,
    bm = bm,
    resolvedAvatarPath = resolvedAvatarPath
)

private fun applyRestoredAlarmAndProfileSettings(
    base: AppSettingsModel,
    current: AppSettingsModel,
    bm: AppSettingsBackupModel,
    resolvedAvatarPath: String
): AppSettingsModel = base.copy(
    disabledAnimationGroups = bm.disabledAnimationGroups
        ?.mapNotNull { runCatching { AnimationGroup.valueOf(it) }.getOrNull() }
        ?.toSet()
        ?: current.disabledAnimationGroups,
    dynamicIslandEnabled = bm.dynamicIslandEnabled ?: current.dynamicIslandEnabled,
    reduceMotionEnabled = bm.reduceMotionEnabled ?: current.reduceMotionEnabled,
    motionSpeed = parseEnumOrDefault(bm.motionSpeed, current.motionSpeed),
    nextCardMode = parseEnumOrDefault(bm.nextCardMode, current.nextCardMode),
    refreshRateMode = parseEnumOrDefault(bm.refreshRateMode, current.refreshRateMode),
    profileNickname = bm.profileNickname ?: current.profileNickname,
    profileSchool = bm.profileSchool ?: current.profileSchool,
    profileCollege = bm.profileCollege ?: current.profileCollege,
    profileMajor = bm.profileMajor ?: current.profileMajor,
    profileGrade = bm.profileGrade ?: current.profileGrade,
    profileSignature = bm.profileSignature ?: current.profileSignature,
    profileAvatarPath = resolvedAvatarPath
)

private suspend fun exportNotesAndImages(
    database: MainAppDatabase,
    courseNoteRepository: CourseNoteRepository
): Pair<List<CourseNoteBackupModel>, Map<String, NoteImageBackupModel>> {
    val images = linkedMapOf<String, NoteImageBackupModel>()
    val imageKeys = mutableMapOf<String, String>()
    var imageBytes = 0L
    val notes = database.courseNoteDao().getAllNotesOnce().map { note ->
        val imageRefs = note.imagePaths?.split('\n')?.filter { it.isNotBlank() }?.map { rawPath ->
            val path = rawPath.trim()
            imageKeys.getOrPut(path) {
                val bytes = courseNoteRepository.readImage(path) ?: error("笔记附件缺失，备份已中止")
                imageBytes += bytes.size
                require(bytes.size <= MAX_NOTE_IMAGE_BYTES && imageBytes <= MAX_NOTE_IMAGES_BYTES) {
                    "笔记附件超过备份容量上限"
                }
                val key = "image-${images.size}"
                images[key] = NoteImageBackupModel(bytes)
                key
            }
        }?.joinToString("\n")
        CourseNoteBackupModel(
            id = note.id, courseId = note.courseId, date = note.date, sections = note.sections,
            title = note.title, content = note.content, imagePaths = imageRefs,
            createdAt = note.createdAt, updatedAt = note.updatedAt
        )
    }
    return notes to images
}

private suspend fun stageBackupNoteImages(
    envelope: UserDataBackupEnvelope,
    courseNoteRepository: CourseNoteRepository,
    writtenImages: MutableList<String>
): Map<String, String> {
    val hasNoteImages = envelope.notes.orEmpty().any { !it.imagePaths.isNullOrBlank() }
    require(envelope.appVersionCode < MIN_IMAGES_SCHEMA_VERSION || envelope.noteImages != null || !hasNoteImages) {
        "笔记附件缺失"
    }
    val images = envelope.noteImages ?: return emptyMap()
    val totalImageBytes = images.values.sumOf { it.bytes.size.toLong() }
    require(images.size <= MAX_NOTE_IMAGE_COUNT && totalImageBytes <= MAX_NOTE_IMAGES_BYTES) {
        "笔记附件超过备份容量上限"
    }
    require(images.all { (key, image) ->
        NOTE_IMAGE_KEY_REGEX.matches(key) && image.bytes.size <= MAX_NOTE_IMAGE_BYTES
    }) { "笔记附件格式非法" }
    val referenced = envelope.notes.orEmpty()
        .flatMap { it.imagePaths?.split('\n').orEmpty() }
        .filter { it.isNotBlank() }
        .toSet()
    require(referenced.all { it in images }) { "笔记附件缺失" }
    val imagePaths = mutableMapOf<String, String>()
    for (key in referenced) {
        val saved = courseNoteRepository.saveImage("restore", images.getValue(key).bytes)
            ?: error("笔记附件恢复失败")
        writtenImages += saved
        imagePaths[key] = saved
    }
    return imagePaths
}

private suspend fun restoreTodosAndEventsLocked(
    database: MainAppDatabase,
    envelope: UserDataBackupEnvelope
) {
    database.todoDao().deleteAllTodos()
    database.scheduleEventDao().deleteAllEvents()
    if (envelope.todos.isNotEmpty()) {
        database.todoDao().insertAll(
            envelope.todos.map {
                TodoItem(
                    id = it.id, date = it.date, title = it.title, note = it.note,
                    time = it.time, done = it.done, sortOrder = it.sortOrder,
                    createdAt = it.createdAt, updatedAt = it.updatedAt
                )
            }
        )
    }
    if (envelope.events.isNotEmpty()) {
        database.scheduleEventDao().insertAll(
            envelope.events.map {
                ScheduleEvent(
                    id = it.id, date = it.date, title = it.title, category = it.category,
                    isAllDay = it.isAllDay, startTime = it.startTime, endTime = it.endTime,
                    location = it.location, note = it.note, done = it.done,
                    createdAt = it.createdAt, updatedAt = it.updatedAt
                )
            }
        )
    }
}

private suspend fun restoreCourseNotesLocked(
    database: MainAppDatabase,
    envelope: UserDataBackupEnvelope,
    imagePaths: Map<String, String>,
    preRestoreNotes: List<CourseNote>?,
    courseNoteRepository: CourseNoteRepository
) {
    val restoredNotes = envelope.notes
    when {
        restoredNotes != null -> {
            val existingCourseIds = database.courseDao().getAllCourseIdsOnce().toHashSet()
            // R40-06：先过滤再删，且删插原子化，避免孤儿笔记造成本机笔记被清空。
            val insertableNotes = restoredNotes
                .filter { it.courseId in existingCourseIds }
                .map {
                    CourseNote(
                        id = it.id, courseId = it.courseId, date = it.date,
                        // R68-01：恢复侧对 sections 做长度钳制。
                        sections = it.sections?.take(MAX_SECTIONS_LENGTH)?.trim()?.takeIf { s -> s.isNotEmpty() },
                        title = it.title, content = it.content,
                        imagePaths = if (envelope.noteImages != null) {
                            it.imagePaths?.split('\n')?.filter { ref -> ref.isNotBlank() }
                                ?.map { ref -> imagePaths.getValue(ref) }?.joinToString("\n")
                        } else {
                            courseNoteRepository.retainOwnedImages(it.imagePaths)
                        },
                        createdAt = it.createdAt, updatedAt = it.updatedAt
                    )
                }
            if (insertableNotes.isNotEmpty() || restoredNotes.isEmpty()) {
                database.withWriteTransaction {
                    database.courseNoteDao().deleteAll()
                    if (insertableNotes.isNotEmpty()) database.courseNoteDao().insertAll(insertableNotes)
                }
            }
        }
        envelope.appVersionCode < MIN_NOTES_SCHEMA_VERSION -> {
            if (!preRestoreNotes.isNullOrEmpty()) {
                restoreRetainedLocalNotesLocked(database, preRestoreNotes, courseNoteRepository)
            }
        }
        else -> error(getString(Res.string.backup_err_corrupted))
    }
}

private suspend fun restoreGradesAndCurriculumLocked(
    database: MainAppDatabase,
    envelope: UserDataBackupEnvelope
) {
    envelope.grades?.let { restoredGrades ->
        database.gradeDao().deleteAll()
        if (restoredGrades.isNotEmpty()) {
            database.gradeDao().insertAll(
                restoredGrades.map {
                    val reparsedScore = if (!it.scoreText.isNullOrBlank()) {
                        parseGradePercentScore(it.scoreText)
                    } else {
                        it.scoreValue
                    }
                    Grade(
                        id = it.id, semester = it.semester, courseName = it.courseName,
                        credit = it.credit, scoreText = it.scoreText, scoreValue = reparsedScore,
                        gradePoint = it.gradePoint?.takeIf { gp -> gp.isFinite() && gp >= 0.0 },
                        category = it.category, isRetake = it.isRetake, note = it.note,
                        source = it.source, createdAt = it.createdAt, updatedAt = it.updatedAt
                    )
                }
            )
        }
    }
    envelope.curriculumCourses?.let { restoredCurriculum ->
        database.curriculumCourseDao().deleteAll()
        if (restoredCurriculum.isNotEmpty()) {
            database.curriculumCourseDao().insertAll(
                restoredCurriculum.map {
                    CurriculumCourse(
                        id = it.id, courseName = it.courseName, category = it.category,
                        credit = it.credit, suggestedTerm = it.suggestedTerm,
                        source = it.source, createdAt = it.createdAt, updatedAt = it.updatedAt
                    )
                }
            )
        }
    }
}

private suspend fun restoreRetainedLocalNotesLocked(
    database: MainAppDatabase,
    preRestoreNotes: List<CourseNote>,
    courseNoteRepository: CourseNoteRepository
) {
    val existingCourseIds = database.courseDao().getAllCourseIdsOnce().toHashSet()
    val unmatched = preRestoreNotes.filter { it.courseId !in existingCourseIds }
    if (unmatched.isNotEmpty()) {
        throw IllegalStateException("旧版备份缺少课堂笔记字段，且有 ${unmatched.size} 条本机笔记无法匹配备份课程，已中止恢复")
    }
    val retained = preRestoreNotes.map { note ->
        note.copy(imagePaths = courseNoteRepository.retainOwnedImages(note.imagePaths))
    }
    database.courseNoteDao().deleteAll()
    database.courseNoteDao().insertAll(retained)
}
