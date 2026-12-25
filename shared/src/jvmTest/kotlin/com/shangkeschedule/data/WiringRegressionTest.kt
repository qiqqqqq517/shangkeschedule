package com.shangkeschedule.data

import androidx.compose.ui.graphics.Color
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import com.shangkeschedule.data.db.main.*
import com.shangkeschedule.data.di.AppStorage
import com.shangkeschedule.data.model.*
import com.shangkeschedule.data.codec.ThemeShareCodec
import com.shangkeschedule.data.codec.ThemeShareContent
import com.shangkeschedule.data.model.CourseImportExport.ImportCourseJsonModel
import com.shangkeschedule.data.model.schedule_style.ScheduleGridStyleProto
import com.shangkeschedule.data.repository.*
import com.shangkeschedule.ui.settings.SettingsViewModel
import com.shangkeschedule.ui.settings.import.TextImportViewModel
import com.shangkeschedule.ui.settings.style.StyleSettingsViewModel
import com.shangkeschedule.ui.share.ThemeApplyState
import com.shangkeschedule.ui.share.ThemeShareViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.*
import okio.FileSystem
import okio.Path.Companion.toPath
import java.nio.file.Files
import kotlin.test.*
import kotlin.time.Clock

private class WiringMemoryStore<T>(initial: T) : DataStore<T> {
    private val state = MutableStateFlow(initial)
    private val mutex = Mutex()
    var delayWrites = false
    override val data: Flow<T> = state
    override suspend fun updateData(transform: suspend (T) -> T): T = mutex.withLock {
        if (delayWrites) delay(60)
        transform(state.value).also { state.value = it }
    }
}

/** 真实 Room / ViewModel 回归：验证跨日期作息、并发设置和解析结果归属。 */
class WiringRegressionTest {
    private val root = Files.createTempDirectory("wiring-regression-").toString().toPath()
    private val storage = object : AppStorage {
        override val filesDir = root / "files"
        override val cacheDir = root / "cache"
        override fun getDatabasePath(dbName: String) = (root / dbName).toString()
    }
    private val db = createMainDatabase(storage)
    private val memory = WiringMemoryStore(emptyPreferences())
    private val settings = AppSettingsRepository(memory, WiringMemoryStore(emptyPreferences()), db.courseTableDao(), db.courseTableConfigDao())
    private val style = StyleSettingsRepository(WiringMemoryStore(ScheduleGridStyleProto()), settings)
    private val slots = TimeSlotRepository(db, db.timeSlotDao(), db.timeSlotSchemeDao(), db.courseTableConfigDao(), db.courseDao())
    private val conversion = CourseConversionRepository(db, db.courseDao(), db.courseWeekDao(), db.timeSlotDao(), settings, style, slots)
    private val tables = CourseTableRepository(db, db.courseTableDao(), db.courseDao(), db.courseWeekDao(), slots, settings)
    private val viewModels = ViewModelStore()
    private val jobs = mutableListOf<Job>()
    private fun <T : ViewModel> keep(vm: T): T = vm.also {
        viewModels.put(jobs.size.toString(), vm)
        jobs += vm.viewModelScope.coroutineContext[Job]!!
    }

    @BeforeTest fun setup() = runBlocking {
        tables.getAllCourseTables().first { it.isNotEmpty() }
        db.courseTableDao().insert(CourseTable("sample", "回归课表", 1))
        settings.insertOrUpdateAppSettings(AppSettingsModel(currentCourseTableId = "sample"))
    }

    @AfterTest fun cleanup() = runBlocking {
        viewModels.clear()
        jobs.forEach { it.join() }
        tables.close()
        style.close()
        settings.close()
        db.close()
        FileSystem.SYSTEM.deleteRecursively(root)
    }

    @Test fun concurrentAppearanceChangesKeepBothFields() = runBlocking {
        val vm = keep(SettingsViewModel(settings, style, FileSystem.SYSTEM, storage.filesDir))
        withTimeout(5000) { vm.uiState.first { it.isReady } }
        memory.delayWrites = true
        withContext(Dispatchers.Main) {
            vm.onThemeModeChanged(AppThemeMode.DARK)
            vm.onStartScreenChanged(StartScreen.TODAY_SCHEDULE)
        }
        withTimeout(5000) {
            settings.getAppSettings().first { it.startScreen == StartScreen.TODAY_SCHEDULE }
        }
        assertEquals(AppThemeMode.DARK, settings.getAppSettingsOnce().themeMode,
            "启动页修改不得回退刚写入的主题")
    }

    @Test fun changedInputCannotReceivePreviousParseResult() = runBlocking {
        val vm = keep(TextImportViewModel(conversion, tables, storage))
        withContext(Dispatchers.Main) {
            vm.updateInputText("课程,教师,教室,星期,节次,周次\n课程A,甲,A101,1,1-2,1-16")
            vm.parseInput()
            vm.updateInputText("用户刚输入的新文本B")
        }
        withTimeout(5000) { vm.uiState.first { !it.isLoading } }
        // 让已调度的旧任务有机会完成；旧代码会在此期间回填 A。
        delay(300)
        assertEquals("用户刚输入的新文本B", vm.uiState.value.inputText)
        assertNull(vm.uiState.value.parseResult, "旧输入的结果不能关联到新输入")
        assertNull(vm.uiState.value.error)
    }

    @Test fun wholeSemesterIcsSelectsSchemeForEachCourseDate() = runBlocking {
        val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        val tomorrow = today.plus(1, DateTimeUnit.DAY)
        db.courseTableConfigDao().insertOrUpdate(CourseTableConfig("sample",
            semesterStartDate = today.toString(), semesterTotalWeeks = 3, autoSwitchScheme = true))
        db.timeSlotDao().insertAll(listOf(
            TimeSlot(1, "08:00", "08:45", "sample"),
            TimeSlot(1, "09:00", "09:45", "sample", schemeId = "special")
        ))
        val monthDay = "%02d-%02d".format(tomorrow.month.number, tomorrow.day)
        db.timeSlotSchemeDao().insertOrUpdate(TimeSlotScheme("sample", "special", monthDay, monthDay))
        db.courseDao().insertAll(listOf(Course("lesson", "sample", "测试课", "教师", "A101",
            tomorrow.dayOfWeek.isoDayNumber, 1, 1, false, null, null, 0)))
        db.courseWeekDao().insertAll((1..3).map { CourseWeek("lesson", it) })
        val ics = assertNotNull(conversion.exportToIcsString("sample", 15))
        val dayText = tomorrow.toString().replace("-", "")
        assertTrue(ics.contains("DTSTART;TZID=Asia/Shanghai:${dayText}T090000"),
            "切换日必须按该日作息导出，不能沿用今天的 08:00")
        assertTrue(ics.contains("T080000"), "其余周仍沿用默认方案")
    }

    @Test fun renamingInactiveTableEmitsBackupChangeEvenWhenRowCountIsUnchanged() = runBlocking {
        db.courseTableDao().insert(CourseTable("inactive", "旧名称", 2))
        val subscribed = CompletableDeferred<Unit>()
        val changed = async {
            var initial = true
            db.courseTableDao().observeBackupChanges().first {
                if (initial) { initial = false; subscribed.complete(Unit); false } else true
            }
        }
        subscribed.await()
        db.courseTableDao().update(CourseTable("inactive", "新名称", 2))
        withTimeout(3000) { changed.await() }
        assertEquals("新名称", db.courseTableDao().getCourseTableById("inactive")?.name)
    }

    @Test fun changingInactiveSchemeEmitsBackupChange() = runBlocking {
        db.courseTableDao().insert(CourseTable("inactive", "非当前课表", 2))
        val subscribed = CompletableDeferred<Unit>()
        val changed = async {
            var initial = true
            db.courseTableDao().observeBackupChanges().first {
                if (initial) { initial = false; subscribed.complete(Unit); false } else true
            }
        }
        subscribed.await()
        db.timeSlotDao().insertAll(listOf(TimeSlot(1, "10:00", "10:45", "inactive")))
        withTimeout(3000) { changed.await() }
        Unit
    }

    @Test fun moveCourseSingleWeekOccurrenceUpdatesOriginalAndInsertsCloneAtomically() = runBlocking {
        val original = Course(
            id = "orig",
            courseTableId = "sample",
            name = "线性代数",
            teacher = "张老师",
            position = "B201",
            day = 1,
            startSection = 1,
            endSection = 2,
            isCustomTime = false,
            customStartTime = null,
            customEndTime = null,
            colorInt = 0
        )
        tables.upsertCourse(original, listOf(1, 2, 3))
        val moved = original.copy(id = "cloned", day = 3, startSection = 3, endSection = 4)
        tables.moveCourseSingleWeekOccurrence(
            originalCourse = original,
            remainingWeeks = listOf(1, 3),
            movedCourse = moved,
            targetWeek = 2
        )
        val all = db.courseDao().getCoursesWithWeeksByTableId("sample").first()
        val storedOriginal = assertNotNull(all.firstOrNull { it.course.id == "orig" })
        val storedMoved = assertNotNull(all.firstOrNull { it.course.id == "cloned" })
        assertEquals(listOf(1, 3), storedOriginal.weeks.map { it.weekNumber }.sorted())
        assertEquals(listOf(2), storedMoved.weeks.map { it.weekNumber })
        assertEquals(3, storedMoved.course.day)
        assertEquals(3, storedMoved.course.startSection)
        assertEquals(4, storedMoved.course.endSection)
    }

    @Test fun deleteCoursesOnDatesPrunesOrphanCourseRows() = runBlocking {
        val singleWeek = Course(
            id = "single",
            courseTableId = "sample",
            name = "单周实验",
            teacher = "李老师",
            position = "C101",
            day = 2,
            startSection = 1,
            endSection = 2,
            isCustomTime = false,
            customStartTime = null,
            customEndTime = null,
            colorInt = 0
        )
        val multiWeek = singleWeek.copy(id = "multi", name = "多周理论")
        tables.upsertCourse(singleWeek, listOf(1))
        tables.upsertCourse(multiWeek, listOf(1, 2))

        tables.deleteCoursesOnDates("sample", listOf(1 to 2))

        val remaining = db.courseDao().getCoursesWithWeeksByTableId("sample").first()
        assertNull(remaining.firstOrNull { it.course.id == "single" })
        val keptMulti = assertNotNull(remaining.firstOrNull { it.course.id == "multi" })
        assertEquals(listOf(2), keptMulti.weeks.map { it.weekNumber })
    }

    @Test fun tweakOverwritePrunesOrphanTargetCourseRows() = runBlocking {
        val source = Course(
            id = "src",
            courseTableId = "sample",
            name = "源课程",
            teacher = "甲",
            position = "A101",
            day = 1,
            startSection = 1,
            endSection = 2,
            isCustomTime = false,
            customStartTime = null,
            customEndTime = null,
            colorInt = 0
        )
        val singleTarget = source.copy(id = "target-single", name = "单周目标", day = 3)
        val multiTarget = source.copy(id = "target-multi", name = "多周目标", day = 3)
        tables.upsertCourse(source, listOf(1))
        tables.upsertCourse(singleTarget, listOf(1))
        tables.upsertCourse(multiTarget, listOf(1, 2))

        assertTrue(
            tables.tweakCoursesOnDate(
                mode = CourseTableRepository.TweakMode.OVERWRITE,
                courseTableId = "sample",
                fromWeek = 1,
                fromDay = 1,
                toWeek = 1,
                toDay = 3
            )
        )

        val remaining = db.courseDao().getCoursesWithWeeksByTableId("sample").first()
        assertNull(remaining.firstOrNull { it.course.id == "target-single" })
        val keptTarget = assertNotNull(remaining.firstOrNull { it.course.id == "target-multi" })
        assertEquals(listOf(2), keptTarget.weeks.map { it.weekNumber })
        val movedSource = assertNotNull(remaining.firstOrNull { it.course.id == "src" })
        assertEquals(3, movedSource.course.day)
        assertEquals(listOf(1), movedSource.weeks.map { it.weekNumber })
    }

    @Test fun moveCourseSingleWeekOccurrenceDeletesOriginalWhenRemainingWeeksEmpty() = runBlocking {
        val original = Course(
            id = "only-one-week",
            courseTableId = "sample",
            name = "单次讲座",
            teacher = "王老师",
            position = "报告厅",
            day = 1,
            startSection = 5,
            endSection = 6,
            isCustomTime = false,
            customStartTime = null,
            customEndTime = null,
            colorInt = 1
        )
        tables.upsertCourse(original, listOf(2))
        val moved = original.copy(id = "moved-copy", day = 4)
        tables.moveCourseSingleWeekOccurrence(
            originalCourse = original,
            remainingWeeks = emptyList(),
            movedCourse = moved,
            targetWeek = 3
        )

        val all = db.courseDao().getCoursesWithWeeksByTableId("sample").first()
        assertNull(all.firstOrNull { it.course.id == "only-one-week" })
        val storedMoved = assertNotNull(all.firstOrNull { it.course.id == "moved-copy" })
        assertEquals(4, storedMoved.course.day)
        assertEquals(listOf(3), storedMoved.weeks.map { it.weekNumber })
    }

    @Test fun importCoursesFromListReturnsActualImportedCountExcludingEmptyWeeks() = runBlocking {
        val importedCount = conversion.importCoursesFromList(
            "sample",
            listOf(
                ImportCourseJsonModel(
                    name = "有效课程",
                    teacher = "张老师",
                    position = "A101",
                    day = 1,
                    startSection = 1,
                    endSection = 2,
                    weeks = listOf(1, 2)
                ),
                ImportCourseJsonModel(
                    name = "无周次课程",
                    teacher = "李老师",
                    position = "B202",
                    day = 2,
                    startSection = 3,
                    endSection = 4,
                    weeks = emptyList()
                )
            )
        )
        assertEquals(1, importedCount)
        val stored = db.courseDao().getCoursesWithWeeksByTableId("sample").first()
        assertEquals(listOf("有效课程"), stored.map { it.course.name })
    }

    @Test fun importGradesAndCurriculumSanitizeBlankAndOverlongInputs() = runBlocking {
        val grades = GradeRepository(db, db.gradeDao())
        grades.addGrade(
            semester = "2026-1",
            courseName = "数据结构",
            credit = 3.0,
            scoreText = "88",
            gradePoint = 3.7,
            category = "必修"
        )
        grades.importGrades(
            listOf(
                Grade(
                    id = "incoming-1",
                    semester = "2026-1",
                    courseName = "数据结构",
                    credit = null,
                    scoreText = "   ",
                    scoreValue = null,
                    gradePoint = Double.NaN,
                    category = "  ",
                    note = "  ",
                    source = Grade.SOURCE_PASTE,
                    createdAt = 1L,
                    updatedAt = 1L
                ),
                Grade(
                    id = "incoming-2",
                    semester = "2026-1",
                    courseName = "操作系统",
                    credit = 3.0,
                    scoreText = "  ",
                    scoreValue = null,
                    gradePoint = -1.0,
                    category = "  ",
                    note = "  ",
                    source = Grade.SOURCE_PASTE,
                    createdAt = 1L,
                    updatedAt = 1L
                )
            )
        )
        val ds = assertNotNull(grades.getAllGradesOnce().firstOrNull { it.courseName == "数据结构" })
        assertEquals("88", ds.scoreText)
        assertEquals(3.7, ds.gradePoint)
        assertEquals("必修", ds.category)
        val os = assertNotNull(grades.getAllGradesOnce().firstOrNull { it.courseName == "操作系统" })
        assertNull(os.scoreText)
        assertNull(os.gradePoint)
        assertNull(os.category)
        assertNull(os.note)

        val curriculum = CurriculumRepository(db, db.curriculumCourseDao())
        val overlongName = "超".repeat(CurriculumCourse.MAX_COURSE_NAME_LENGTH + 15)
        curriculum.importCourses(
            listOf(
                CurriculumCourse(
                    id = "c1",
                    courseName = overlongName,
                    category = "  必修  ",
                    credit = 2.0,
                    suggestedTerm = "  第1学期  ",
                    source = CurriculumCourse.SOURCE_PASTE,
                    createdAt = 1L,
                    updatedAt = 1L
                )
            )
        )
        val truncated = overlongName.take(CurriculumCourse.MAX_COURSE_NAME_LENGTH)
        curriculum.importCourses(
            listOf(
                CurriculumCourse(
                    id = "c2",
                    courseName = truncated,
                    category = "  ",
                    credit = -3.0,
                    suggestedTerm = "  ",
                    source = CurriculumCourse.SOURCE_PASTE,
                    createdAt = 2L,
                    updatedAt = 2L
                )
            )
        )
        val storedCurriculum = curriculum.getAllOnce()
        assertEquals(1, storedCurriculum.size)
        assertEquals(truncated, storedCurriculum.single().courseName)
        assertEquals("必修", storedCurriculum.single().category)
        assertEquals(2.0, storedCurriculum.single().credit)
        assertEquals("第1学期", storedCurriculum.single().suggestedTerm)
    }

    @Test fun failedImportToNewTableDeletesOrphanTable() = runBlocking {
        val vm = keep(TextImportViewModel(conversion, tables, storage))
        withContext(Dispatchers.Main) {
            vm.updateInputText("课程,教师,教室,星期,节次,周次\n样本课,甲,A101,1,1-2,1-4")
            vm.parseInput()
        }
        withTimeout(5000) { vm.uiState.first { it.parseResult != null && !it.isLoading } }
        val invalidCourse = ImportCourseJsonModel(
            name = "非法时间课",
            teacher = "甲",
            position = "A101",
            day = 1,
            startSection = 1,
            endSection = 2,
            weeks = listOf(1, 2),
            isCustomTime = true,
            customStartTime = "10:00",
            customEndTime = "09:00"
        )
        val errDeferred = CompletableDeferred<String>()
        withContext(Dispatchers.Main) {
            vm.updateParsedCourses(listOf(invalidCourse))
            vm.importToNewTable(
                tableName = "失败课表",
                onSuccess = { errDeferred.complete("UNEXPECTED_SUCCESS") },
                onError = { errDeferred.complete(it) }
            )
        }
        val errMsg = withTimeout(5000) { errDeferred.await() }
        assertNotEquals("UNEXPECTED_SUCCESS", errMsg)
        withTimeout(5000) { vm.uiState.first { !it.isLoading } }
        val allTables = tables.getAllCourseTables().first()
        assertNull(allTables.firstOrNull { it.name == "失败课表" }, "导入失败时不得残留空课表")
    }

    @Test fun notPassedGradeCountsAsFailedInSummaryStudyProgressAndHelper() = runBlocking {
        val grades = GradeRepository(db, db.gradeDao())
        val notPassed = grades.addGrade("2026-1", "军事理论", 1.0, "不通过")
        val passed = grades.addGrade("2026-1", "体育", 1.0, "通过")
        val ambiguous = grades.addGrade("2026-1", "讨论课", 1.0, "Foo")

        val summary = grades.computeSummary(listOf(notPassed, passed, ambiguous), GpaScale.SCALE_4)
        assertNull(summary.gpa)
        assertEquals(1, summary.failedCount)
        assertEquals(1.0, summary.totalCredits)

        val study = grades.computeStudyProgress(listOf(notPassed, passed, ambiguous), emptyList())
        assertEquals(1, study.totalFailedCourses)

        assertTrue(isFailedGrade(notPassed))
        assertFalse(isFailedGrade(passed))
        assertFalse(isFailedGrade(ambiguous))
    }

    @Test fun themeShareApplyRejectsInvalidSchemaVersionAndPreservesConcurrentSettings() = runBlocking {
        settings.updateStartScreen(StartScreen.TODAY_SCHEDULE)
        val vm = keep(ThemeShareViewModel(style, settings, storage))
        withTimeout(5000) { vm.uiState.first { !it.isLoading } }

        val invalidCode = ThemeShareCodec.encode(
            ThemeShareContent(
                preset = "SOFT",
                themeMode = "DARK",
                styleBytes = style.exportRawStyleBytes(),
                styleSchemaVersion = 0
            )
        )
        withContext(Dispatchers.Main) { vm.apply(invalidCode) }
        withTimeout(5000) { vm.uiState.first { it.applyState == ThemeApplyState.INVALID_CODE } }
        assertEquals(StartScreen.TODAY_SCHEDULE, settings.getAppSettingsOnce().startScreen)

        val validLegacyCode = ThemeShareCodec.encode(
            ThemeShareContent(
                preset = "SOFT",
                themeMode = "DARK",
                styleBytes = style.exportRawStyleBytes(),
                styleSchemaVersion = StyleSettingsRepository.STYLE_SCHEMA_VERSION
            )
        )
        withContext(Dispatchers.Main) {
            vm.consumeApplyState()
            vm.apply(validLegacyCode)
        }
        withTimeout(5000) { vm.uiState.first { it.applyState == ThemeApplyState.APPLIED } }
        val updated = settings.getAppSettingsOnce()
        assertEquals(AppThemePreset.MIST, updated.themePreset)
        assertEquals(AppThemeMode.DARK, updated.themeMode)
        assertEquals(StartScreen.TODAY_SCHEDULE, updated.startScreen)
    }

    @Test fun avatarAndWallpaperOwnershipRejectsUnrelatedFilesInFilesDir() = runBlocking {
        FileSystem.SYSTEM.createDirectories(storage.filesDir)
        val unrelated = storage.filesDir / "settings.json"
        val avatarOld = storage.filesDir / "avatar_old.jpg"
        val wallpaperOld = storage.filesDir / "wallpaper_old.jpg"
        FileSystem.SYSTEM.write(unrelated) { writeUtf8("keep") }
        FileSystem.SYSTEM.write(avatarOld) { write(byteArrayOf(1, 2, 3)) }
        FileSystem.SYSTEM.write(wallpaperOld) { write(byteArrayOf(4, 5, 6)) }

        val noteRepo = CourseNoteRepository(db.courseNoteDao(), FileSystem.SYSTEM, storage.filesDir)
        assertNotNull(noteRepo.ownedAvatarPath(avatarOld.toString()))
        assertNull(noteRepo.ownedAvatarPath(unrelated.toString()))
        assertNull(noteRepo.ownedAvatarPath(wallpaperOld.toString()))

        val settingsVm = keep(SettingsViewModel(settings, style, FileSystem.SYSTEM, storage.filesDir))
        val styleVm = keep(StyleSettingsViewModel(style, settings, FileSystem.SYSTEM, storage.filesDir))

        settings.updateProfileAvatarPath(unrelated.toString())
        style.setBackgroundImagePath(unrelated.toString())
        withContext(Dispatchers.Main) {
            settingsVm.removeProfileAvatar()
            styleVm.removeWallpaper()
        }
        withTimeout(5000) {
            settings.getAppSettings().first { it.profileAvatarPath.isEmpty() }
            style.styleFlow.first { it.backgroundImagePath.isNullOrEmpty() }
        }
        assertTrue(FileSystem.SYSTEM.exists(unrelated), "不得删除非头像/非壁纸文件 settings.json")

        settings.updateProfileAvatarPath(avatarOld.toString())
        style.setBackgroundImagePath(wallpaperOld.toString())
        withContext(Dispatchers.Main) {
            settingsVm.removeProfileAvatar()
            styleVm.removeWallpaper()
        }
        withTimeout(5000) {
            settings.getAppSettings().first { it.profileAvatarPath.isEmpty() }
            style.styleFlow.first { it.backgroundImagePath.isNullOrEmpty() }
        }
        withTimeout(5000) {
            while (FileSystem.SYSTEM.exists(avatarOld) || FileSystem.SYSTEM.exists(wallpaperOld)) {
                delay(20)
            }
        }
        assertFalse(FileSystem.SYSTEM.exists(avatarOld))
        assertFalse(FileSystem.SYSTEM.exists(wallpaperOld))

        withContext(Dispatchers.Main) {
            styleVm.updatePrimaryColor(-1, Color.Red, isDark = false)
        }
        delay(100)
        assertTrue(FileSystem.SYSTEM.exists(unrelated))
    }

    @Test fun saveCroppedWallpaperAndAvatarCreateDirReplaceOwnedAndSkipEmpty() = runBlocking {
        FileSystem.SYSTEM.deleteRecursively(storage.filesDir)
        val settingsVm = keep(SettingsViewModel(settings, style, FileSystem.SYSTEM, storage.filesDir))
        val styleVm = keep(StyleSettingsViewModel(style, settings, FileSystem.SYSTEM, storage.filesDir))

        withContext(Dispatchers.Main) {
            settingsVm.saveProfileAvatar(byteArrayOf())
            styleVm.saveCroppedWallpaper(byteArrayOf())
        }
        delay(150)
        assertEquals("", settings.getAppSettingsOnce().profileAvatarPath)
        assertTrue(style.getStyleOnce().backgroundImagePath.isNullOrEmpty())

        withContext(Dispatchers.Main) {
            settingsVm.saveProfileAvatar(byteArrayOf(1, 2, 3))
            styleVm.saveCroppedWallpaper(byteArrayOf(4, 5, 6))
        }
        val firstAvatar = withTimeout(5000) {
            settings.getAppSettings().map { it.profileAvatarPath }.first { it.isNotEmpty() }
        }
        val firstWallpaper = withTimeout(5000) {
            style.styleFlow.map { it.backgroundImagePath.orEmpty() }.first { it.isNotEmpty() }
        }
        val keepFile = storage.filesDir / "keep_me.txt"
        FileSystem.SYSTEM.write(keepFile) { writeUtf8("safe") }

        withContext(Dispatchers.Main) {
            settingsVm.saveProfileAvatar(byteArrayOf(7, 8, 9))
            styleVm.saveCroppedWallpaper(byteArrayOf(10, 11, 12))
        }
        val secondAvatar = withTimeout(5000) {
            settings.getAppSettings().map { it.profileAvatarPath }.first { it.isNotEmpty() && it != firstAvatar }
        }
        val secondWallpaper = withTimeout(5000) {
            style.styleFlow.map { it.backgroundImagePath.orEmpty() }.first { it.isNotEmpty() && it != firstWallpaper }
        }
        withTimeout(5000) {
            val oldAvatarPath = firstAvatar.toPath()
            val oldWallpaperPath = firstWallpaper.toPath()
            while (FileSystem.SYSTEM.exists(oldAvatarPath) || FileSystem.SYSTEM.exists(oldWallpaperPath)) {
                delay(20)
            }
        }
        assertTrue(FileSystem.SYSTEM.exists(secondAvatar.toPath()))
        assertTrue(FileSystem.SYSTEM.exists(secondWallpaper.toPath()))
        assertTrue(FileSystem.SYSTEM.exists(keepFile))
    }
}
