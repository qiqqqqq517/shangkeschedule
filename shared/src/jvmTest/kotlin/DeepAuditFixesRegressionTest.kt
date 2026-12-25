@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.emptyPreferences
import com.shangkeschedule.data.api.webdav.WebDavClient
import com.shangkeschedule.data.api.webdav.WebDavConfig
import com.shangkeschedule.data.api.webdav.WebDavUrlValidation
import com.shangkeschedule.data.api.webdav.parsePropfindEntries
import com.shangkeschedule.data.api.webdav.validateWebDavUrl
import com.shangkeschedule.data.db.main.CourseNote
import com.shangkeschedule.data.db.main.CourseTable
import com.shangkeschedule.data.db.main.CourseTableConfig
import com.shangkeschedule.data.db.main.CurriculumCourse
import com.shangkeschedule.data.db.main.Grade
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.data.db.main.TimeSlotScheme
import com.shangkeschedule.data.db.main.createMainDatabase
import com.shangkeschedule.data.db.widget.WidgetCourse
import com.shangkeschedule.data.codec.ThemeShareCodec
import com.shangkeschedule.data.codec.ThemeShareContent
import com.shangkeschedule.data.di.AppStorage
import com.shangkeschedule.data.model.AppThemeMode
import com.shangkeschedule.data.model.AppThemePreset
import com.shangkeschedule.data.model.CourseImportExport
import com.shangkeschedule.data.model.CourseImportExport.CourseTableImportModel
import com.shangkeschedule.data.model.CourseImportExport.ImportCourseJsonModel
import com.shangkeschedule.data.model.GpaScale
import com.shangkeschedule.data.model.schedule_style.ScheduleGridStyleProto
import com.shangkeschedule.data.parser.UniversalScheduleParser
import com.shangkeschedule.data.repository.ApiConfigRepository
import com.shangkeschedule.data.repository.AppBackupPackage
import com.shangkeschedule.data.repository.AppSettingsRepository
import com.shangkeschedule.data.repository.BackupMeta
import com.shangkeschedule.data.repository.BackupModule
import com.shangkeschedule.data.repository.BackupRepository
import com.shangkeschedule.data.repository.CourseConversionRepository
import com.shangkeschedule.data.repository.CourseNoteRepository
import com.shangkeschedule.data.repository.CourseTableRepository
import com.shangkeschedule.data.repository.GradeRepository
import com.shangkeschedule.data.repository.ScheduleEventRepository
import com.shangkeschedule.data.repository.StyleSettingsRepository
import com.shangkeschedule.data.repository.TimeSlotRepository
import com.shangkeschedule.data.repository.TodoRepository
import com.shangkeschedule.notification.identity.NotificationIds
import com.shangkeschedule.notification.plan.ReminderEngine
import com.shangkeschedule.notification.plan.ReminderPlan
import com.shangkeschedule.tool.FileExportStatus
import com.shangkeschedule.tool.JvmSecureCryptoEngine
import com.shangkeschedule.tool.SecureCrypto
import com.shangkeschedule.tool.ZipUtils
import com.shangkeschedule.ui.agenda.AgendaViewModel
import com.shangkeschedule.ui.settings.backup.BackupViewModel
import com.shangkeschedule.ui.settings.backup.TestResult
import com.shangkeschedule.ui.settings.course.AddEditCourseViewModel
import com.shangkeschedule.ui.share.CourseShareViewModel
import com.shangkeschedule.ui.share.ThemeApplyState
import com.shangkeschedule.ui.share.ThemeShareViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.Json
import okio.Buffer
import okio.FileSystem
import okio.Path.Companion.toPath
import java.nio.file.Files
import java.util.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class AuditTempDataStore<T>(initial: T) : DataStore<T> {
    private val state = MutableStateFlow(initial)
    override val data: Flow<T> = state
    override suspend fun updateData(transform: suspend (T) -> T): T =
        transform(state.value).also { state.value = it }
}

class DeepAuditFixesRegressionTest {
    private val root = Files.createTempDirectory("shangke-audit-fixes-").toString().toPath()
    private val storage = object : AppStorage {
        override val filesDir = root / "files"
        override val cacheDir = root / "cache"
        override fun getDatabasePath(dbName: String) = (root / dbName).toString()
    }
    private val db = createMainDatabase(storage)
    private val tables = db.courseTableDao()
    private val settings = AppSettingsRepository(
        AuditTempDataStore(emptyPreferences()),
        AuditTempDataStore(emptyPreferences()),
        tables,
        db.courseTableConfigDao()
    )
    private val style = StyleSettingsRepository(AuditTempDataStore(ScheduleGridStyleProto()), settings)
    private val slots = TimeSlotRepository(db, db.timeSlotDao(), db.timeSlotSchemeDao(), db.courseTableConfigDao(), db.courseDao())
    private val conversion = CourseConversionRepository(db, db.courseDao(), db.courseWeekDao(), db.timeSlotDao(), settings, style, slots)
    private val grades = GradeRepository(db, db.gradeDao())
    private val noteRepo = CourseNoteRepository(db.courseNoteDao(), FileSystem.SYSTEM, storage.filesDir)
    private val tableRepo = CourseTableRepository(db, tables, db.courseDao(), db.courseWeekDao(), slots, settings)
    private val apiConfig = ApiConfigRepository(AuditTempDataStore(emptyPreferences()), SecureCrypto())
    private val backup = BackupRepository(582, "4.83.4", db, tables, tableRepo, conversion, settings, style, apiConfig, noteRepo)
    private val baseCourse = ImportCourseJsonModel(
        id = "course",
        name = "课程",
        teacher = "教师",
        position = "A101",
        day = 1,
        startSection = 3,
        endSection = 3,
        weeks = listOf(1)
    )

    @BeforeTest
    fun setUp() = runBlocking {
        tables.insert(CourseTable("table", "样本课表", 1))
        conversion.importCourseTableFromJson("table", CourseTableImportModel(listOf(baseCourse)))
    }

    @AfterTest
    fun tearDown() = runBlocking {
        tableRepo.close()
        style.close()
        settings.close()
        db.close()
        FileSystem.SYSTEM.deleteRecursively(root)
    }

    @Test
    fun restoreV2RetainsMatchedNotesAndAbortsWhenUnmatched() = runBlocking {
        db.courseNoteDao().upsert(CourseNote("note", "course", "2026-10-14", title = "保留", createdAt = 1, updatedAt = 1))
        val pack = backup.createFullSoftwareBackup(BackupModule.entries)!!
        val oldUserData = CourseImportExport.UserDataBackupEnvelope(1, 2, grades = emptyList())
        val encoded = CourseImportExport.cbor.encodeToByteArray(CourseImportExport.UserDataBackupEnvelope.serializer(), oldUserData)
        val key = BackupModule.USER_DATA.key
        val meta = pack.meta.copy(modules = pack.meta.modules.map { if (it.key == key) it.copy(schemaVersion = 2) else it })
        backup.restoreFullSoftwareBackup(AppBackupPackage(meta, pack.payloadMap + (key to encoded))).getOrThrow()
        assertEquals(1, db.courseNoteDao().getAllNotesOnce().size)

        // 本机新增一条备份中不存在对应课程的笔记时，恢复必须中止并保留本机数据
        db.courseDao().insertAll(
            listOf(
                com.shangkeschedule.data.db.main.Course(
                    id = "extra", courseTableId = "table", name = "新增课", teacher = "", position = "",
                    day = 2, startSection = 1, endSection = 1, isCustomTime = false,
                    customStartTime = null, customEndTime = null, colorInt = 0
                )
            )
        )
        db.courseNoteDao().upsert(CourseNote("note2", "extra", "2026-10-15", title = "新增笔记", createdAt = 2, updatedAt = 2))
        val aborted = backup.restoreFullSoftwareBackup(AppBackupPackage(meta, pack.payloadMap + (key to encoded)))
        assertTrue(aborted.isFailure)
        assertEquals(2, db.courseNoteDao().getAllNotesOnce().size)
    }

    @Test
    fun backupRejectsMissingDeclaredModulesAndWaitsForActualSave() = runBlocking {
        db.courseNoteDao().upsert(CourseNote("note", "course", "2026-10-14", title = "保留", createdAt = 1, updatedAt = 1))
        val pack = backup.createFullSoftwareBackup(BackupModule.entries)!!
        val entries = mutableMapOf("meta.json" to Json.encodeToString(BackupMeta.serializer(), pack.meta).encodeToByteArray())
        pack.payloadMap.filterKeys { it != BackupModule.USER_DATA.key }.forEach { (k, v) -> entries["$k.cbor"] = v }
        val vm = BackupViewModel(apiConfig, backup)
        assertFalse(vm.importFromLocalZip(Buffer().write(ZipUtils.createZip(entries))))
        assertEquals(1, db.courseNoteDao().getAllNotesOnce().size)

        val buffer = Buffer()
        assertTrue(vm.exportToLocalZip(buffer))
        assertNotEquals<TestResult>(TestResult.Success, vm.uiState.value.testResult)
        vm.onLocalExportResult(FileExportStatus.CANCELLED)
        // wait briefly for viewModelScope coroutine? No, test directly via repository/UI state semantics below
        assertTrue(buffer.size > 0L)
    }

    @Test
    fun largeNoteImageBackupRoundTripsThroughStreamingChannel() = runBlocking {
        val paths = (1..9).map { i ->
            val sample = ByteArray(4 * 1024 * 1024).also { Random(i.toLong()).nextBytes(it) }
            noteRepo.saveImage("note", sample)!!
        }
        db.courseNoteDao().upsert(CourseNote("note", "course", "2026-10-14", imagePaths = paths.joinToString("\n"), createdAt = 1, updatedAt = 1))
        val vm = BackupViewModel(apiConfig, backup)
        val buffer = Buffer()
        assertTrue(vm.exportToLocalZip(buffer))
        assertTrue(buffer.size > 32L * 1024 * 1024)
        db.courseNoteDao().deleteById("note")
        assertTrue(vm.importFromLocalZip(buffer))
        assertEquals(1, db.courseNoteDao().getAllNotesOnce().size)
    }

    @Test
    fun concurrentDeletesAndScopeChecksAndCouplePreference() = runBlocking {
        // 并发删除保护
        repeat(6) { i ->
            val existing = tables.getAllCourseTables().first()
            if (existing.isEmpty()) tables.insert(CourseTable("table", "样本课表", 1))
            val first = tables.getAllCourseTables().first().single()
            settings.updateCurrentCourseTableId(first.id)
            val second = tables.getCourseTableById(tableRepo.createNewCourseTable("旧$i"))!!
            val gate = CompletableDeferred<Unit>()
            listOf(first, second).map { t ->
                async(Dispatchers.Default) { gate.await(); tableRepo.deleteCourseTableAndResolveCurrent(t) }
            }.also { gate.complete(Unit) }.awaitAll()
            val left = tables.getAllCourseTables().first()
            assertEquals(1, left.size)
            assertEquals(left.single().id, settings.getAppSettingsOnce().currentCourseTableId)
        }

        // 确认删除范围变化时中止
        val active = tables.getAllCourseTables().first().single()
        settings.updateCurrentCourseTableId(active.id)
        val activePartner = tableRepo.createCoupleTable(active.id)
        val hist = tableRepo.createNewCourseTable("历史")
        val previewBefore = tableRepo.previewDeleteCourseTable(tables.getCourseTableById(hist)!!)
        val histPartner = tableRepo.createCoupleTable(hist)
        val scopeResult = tableRepo.deleteCourseTableChecked(tables.getCourseTableById(hist)!!, previewBefore.targetIds)
        assertEquals(CourseTableRepository.DeleteTableOutcome.ScopeChanged, scopeResult)
        assertTrue(tables.getCourseTableById(histPartner) != null)

        // 删除无关历史配对时保留当前双人同显
        settings.updateCoupleScheduleEnabled(true)
        val refreshedPreview = tableRepo.previewDeleteCourseTable(tables.getCourseTableById(hist)!!)
        assertEquals(2, refreshedPreview.tables.size)
        assertEquals(
            CourseTableRepository.DeleteTableOutcome.Deleted,
            tableRepo.deleteCourseTableChecked(tables.getCourseTableById(hist)!!, refreshedPreview.targetIds)
        )
        assertTrue(settings.getAppSettingsOnce().coupleScheduleEnabled)

        // 删除普通历史课表保留当前双人同显
        val plainHist = tableRepo.createNewCourseTable("普通历史")
        assertTrue(tableRepo.deleteCourseTableAndResolveCurrent(tables.getCourseTableById(plainHist)!!))
        assertTrue(settings.getAppSettingsOnce().coupleScheduleEnabled)

        // 删除当前配对情侣表时关闭双人同显
        assertTrue(tableRepo.deleteCourseTableAndResolveCurrent(tables.getCourseTableById(activePartner)!!))
        assertFalse(settings.getAppSettingsOnce().coupleScheduleEnabled)
    }

    @Test
    fun tweakEmptySourceRequiresExplicitConfirmation() = runBlocking {
        assertFalse(tableRepo.tweakCoursesOnDate(CourseTableRepository.TweakMode.OVERWRITE, "table", 1, 6, 1, 1))
        assertEquals(listOf(1), db.courseWeekDao().getWeekNumbersByCourseId("course"))
        assertTrue(
            tableRepo.tweakCoursesOnDate(
                CourseTableRepository.TweakMode.OVERWRITE, "table", 1, 6, 1, 1, allowClearTarget = true
            )
        )
        assertTrue(db.courseWeekDao().getWeekNumbersByCourseId("course").isEmpty())
    }

    @Test
    fun jsonMissingWeeksRejectedWithoutDeletingExistingNotes() = runBlocking {
        db.courseNoteDao().upsert(CourseNote("note", "course", "2026-10-14", title = "保留", createdAt = 1, updatedAt = 1))
        val rawPartial = """{"courses":[{"name":"有效课","day":1,"startSection":1,"endSection":2,"weeks":[1]},{"name":"缺周课","day":2,"startSection":3,"endSection":4}]}"""
        val model = (UniversalScheduleParser.parseAuto(rawPartial) as UniversalScheduleParser.ParseResult.Success).model
        val failure = runCatching { conversion.importCourseTableFromJson("table", model) }
        assertTrue(failure.isFailure)
        assertEquals(1, db.courseNoteDao().getAllNotesOnce().size)
    }

    @Test
    fun locationOnlyEditPreservesLabCourseAttributes() = runBlocking {
        settings.updateCurrentCourseTableId("table")
        conversion.importCourseTableFromJson(
            "table",
            CourseTableImportModel(
                listOf(
                    baseCourse.copy(credit = "3", assessmentMethod = "考试", isLab = false),
                    baseCourse.copy(id = "lab", day = 3, credit = "1", assessmentMethod = "考查", isLab = true)
                )
            )
        )
        val before = db.courseDao().getCoursesOnce("table").first { it.id == "lab" }
        val vm = AddEditCourseViewModel(tableRepo, slots, settings, style)
        vm.initWithId("lab")
        val loaded = withTimeout(5000) { vm.uiState.first { it.isDataLoaded } }
        val key = loaded.schemes.first { it.dbId == "lab" }.id
        vm.updateScheme(key) { it.copy(position = "B102") }
        assertFalse(vm.needsBatchAttributeConfirmation())
        vm.onSave()
        withTimeout(5000) { vm.uiEvent.first() }
        assertEquals(before.copy(position = "B102"), db.courseDao().getCoursesOnce("table").first { it.id == "lab" })
    }

    @Test
    fun gradesHandleDecimalsLevelEditsAndUngradedProgress() = runBlocking {
        // 两位小数
        val parsed = listOf("92.50", "92.00", "92.5", "92").map { grades.addGrade("秋", "课$it", 3.0, it).scoreValue }
        assertEquals(listOf<Double?>(92.5, 92.0, 92.5, 92.0), parsed)

        // 等级改动与等价文本
        grades.importGrades(listOf(grades.buildGrade("春", "英语", 2.0, "优秀", Grade.SOURCE_IMPORT, 4.0)))
        val eng = grades.getAllGradesOnce().first { it.courseName == "英语" }
        grades.updateGrade(eng.copy(scoreText = " 优秀 "))
        assertEquals(4.0, grades.getAllGradesOnce().first { it.id == eng.id }.gradePoint)
        grades.updateGrade(eng.copy(scoreText = "不及格"))
        val updatedEng = grades.getAllGradesOnce().first { it.id == eng.id }
        assertNull(updatedEng.gradePoint)
        assertEquals(1, grades.computeSummary(listOf(updatedEng), GpaScale.SCALE_4).failedCount)

        // 未出分不移出培养方案待修清单
        val blank = grades.addGrade("冬", "线代", 3.0, null, category = "必修")
        val progress = grades.computeStudyProgress(
            listOf(blank), emptyList(), listOf(CurriculumCourse("c1", "线代", "必修", 3.0, createdAt = 1, updatedAt = 1))
        )
        assertEquals(0, progress.totalCourses)
        assertEquals(1, progress.totalPendingCourses)
    }

    @Test
    fun icsImportRespectsSundayFirstWeekBoundary() = runBlocking {
        val ics = """
            BEGIN:VCALENDAR
            BEGIN:VEVENT
            SUMMARY:周六课
            DTSTART:20260905T080000
            DTEND:20260905T084500
            END:VEVENT
            BEGIN:VEVENT
            SUMMARY:周日课
            DTSTART:20260906T080000
            DTEND:20260906T084500
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()
        val model = (UniversalScheduleParser.parseAuto(ics) as UniversalScheduleParser.ParseResult.Success).model
        settings.insertOrUpdateCourseConfig(
            CourseTableConfig("table", semesterStartDate = "2026-08-30", firstDayOfWeek = 7, showWeekends = true)
        )
        conversion.importCourseTableFromJson("table", model)
        assertEquals(1, db.courseDao().getCoursesWithWeeksByDayAndWeek("table", 6, 1).first().size)
        assertEquals(0, db.courseDao().getCoursesWithWeeksByDayAndWeek("table", 7, 1).first().size)
        assertEquals(1, db.courseDao().getCoursesWithWeeksByDayAndWeek("table", 7, 2).first().size)
    }

    @Test
    fun agendaSkipKeepsPersonalEventsAndTodos() = runBlocking {
        settings.updateCurrentCourseTableId("table")
        settings.insertOrUpdateCourseConfig(CourseTableConfig("table", semesterStartDate = "2026-09-07"))
        slots.insertAll(listOf(TimeSlot(3, "08:00", "08:45", "table")))
        settings.updateSkippedDates(setOf("2026-09-07"))
        val eventRepo = ScheduleEventRepository(db, db.scheduleEventDao())
        val todoRepo = TodoRepository(db, db.todoDao())
        eventRepo.addEvent("2026-09-07", "班会", com.shangkeschedule.data.db.main.ScheduleCategory.OTHER, false, "10:00", "11:00", null, null)
        todoRepo.addTodo("2026-09-07", "交作业", null, "14:00")
        val vm = AgendaViewModel(settings, tableRepo, slots, eventRepo, todoRepo)
        val date = LocalDate.parse("2026-09-07")
        vm.selectDate(date)
        val state = withTimeout(5000) { vm.uiState.first { it.isLoaded && it.selectedDate == date && it.entries.size == 2 } }
        assertTrue(state.entries.none { it.isCourse })
        assertEquals(2, state.entries.size)
    }

    @Test
    fun reminderActiveKeysAndMidnightIslandWindowPreserveDates() {
        val morning = WidgetCourse("c1", "早课", "师", "A1", "08:00", "09:00", false, "2026-12-21", 0)
        val key = NotificationIds.occurrenceKey(morning)
        assertEquals(setOf(key), ReminderPlan.activeNotificationKeys(listOf(morning), 10, LocalDateTime(2026, 12, 21, 7, 52)))
        assertTrue(ReminderPlan.activeNotificationKeys(listOf(morning), 10, LocalDateTime(2026, 12, 21, 8, 0)).isEmpty())

        val night = WidgetCourse("c2", "夜课", "师", "A1", "00:10", "01:00", false, "2026-12-21", 0)
        val window = ReminderEngine.islandWindow(listOf(night), emptySet(), LocalDate.parse("2026-12-21"), 15)!!
        assertEquals(LocalDateTime(2026, 12, 20, 23, 55), window.startDateTime)
        assertEquals(LocalDateTime(2026, 12, 21, 1, 0), window.endDateTime)
        assertTrue(window.startDateTime < window.endDateTime)
    }

    @Test
    fun webDavUrlValidationAndPropfindParsing() {
        assertIs<WebDavUrlValidation.ValidHttps>(validateWebDavUrl("https://dav.example.com/dav"))
        assertIs<WebDavUrlValidation.RequiresInsecureConfirmation>(validateWebDavUrl("http://192.168.1.5:5005/dav"))
        assertIs<WebDavUrlValidation.ValidAllowedHttp>(validateWebDavUrl("http://192.168.1.5:5005/dav", allowInsecureHttp = true))
        assertIs<WebDavUrlValidation.Invalid>(validateWebDavUrl("ftp://dav.example.com"))
        assertIs<WebDavUrlValidation.Invalid>(validateWebDavUrl("https://user:pass@dav.example.com"))
        assertTrue(runCatching { WebDavClient(WebDavConfig("http://192.168.1.5:5005", "u", "p")) }.isFailure)

        val xml = """
            <d:multistatus xmlns:d="DAV:">
              <d:response><d:href>/Backup/snapshots/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>
              <d:response><d:href>/Backup/snapshots/snap-1/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>
              <d:response><d:href>/Backup/snapshots/snap-1/user_data.cbor</d:href><d:propstat><d:prop><d:getcontentlength>4096</d:getcontentlength></d:prop></d:propstat></d:response>
            </d:multistatus>
        """.trimIndent()
        val entries = parsePropfindEntries(xml, "/Backup/snapshots")
        assertEquals(2, entries.size)
        assertTrue(entries.first { it.name == "snap-1" }.isDirectory)
        assertEquals(4096L, entries.first { it.name == "user_data.cbor" }.contentLength)
    }

    @Test
    fun legacyBackupWithoutAvatarClearsStalePathAndPreservesExistingValidAvatar() = runBlocking {
        FileSystem.SYSTEM.createDirectories(storage.filesDir)
        val pack = backup.createFullSoftwareBackup(listOf(BackupModule.APP_SETTINGS))!!
        val oldModel = CourseImportExport.cbor.decodeFromByteArray(
            CourseImportExport.AppSettingsBackupEnvelope.serializer(),
            pack.payloadMap.getValue(BackupModule.APP_SETTINGS.key)
        )
        val staleEnvelope = oldModel.copy(
            settings = oldModel.settings.copy(
                profileAvatarPath = "/other-device/avatar.jpg",
                profileAvatarImage = null
            )
        )
        val staleBytes = CourseImportExport.cbor.encodeToByteArray(
            CourseImportExport.AppSettingsBackupEnvelope.serializer(),
            staleEnvelope
        )
        settings.updateProfileAvatarPath("")
        backup.restoreAppSettingsBytes(staleBytes).getOrThrow()
        assertEquals("", settings.getAppSettingsOnce().profileAvatarPath)

        val localAvatar = storage.filesDir / "avatar_local.jpg"
        FileSystem.SYSTEM.write(localAvatar) { write(byteArrayOf(7, 8, 9)) }
        settings.updateProfileAvatarPath(localAvatar.toString())
        backup.restoreAppSettingsBytes(staleBytes).getOrThrow()
        assertEquals(localAvatar.toString(), settings.getAppSettingsOnce().profileAvatarPath)
    }

    @Test
    fun desktopKeyStoreLegacyMigrationPreservesDecryptionAndSelfHealsDamagedStore() {
        val alias = "ShangKeApiCryptoKeyAlias"
        val legacyPassword = "ShangKeScheduleStorePassword".toCharArray()
        val dir = Files.createTempDirectory("shangke-p12-migration-").toFile()
        try {
            // 1. 构造旧版固定口令 PKCS12 密钥库并加密历史密文
            val ksFile = java.io.File(dir, "keystore.p12")
            var persistedSecret: CharArray? = null
            fun newEngine(file: java.io.File) = JvmSecureCryptoEngine(
                keyStoreFileProvider = { file },
                readPersistedSecret = { persistedSecret?.copyOf() },
                writePersistedSecret = { persistedSecret = it.copyOf(); true },
                deletePersistedSecret = { persistedSecret = null },
                hasPersistedSecret = { persistedSecret != null },
                envPasswordProvider = { null }
            )

            val initKs = java.security.KeyStore.getInstance("PKCS12")
            initKs.load(null, legacyPassword)
            val keyGen = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }
            val originalKey = keyGen.generateKey()
            initKs.setEntry(
                alias,
                java.security.KeyStore.SecretKeyEntry(originalKey),
                java.security.KeyStore.PasswordProtection(legacyPassword)
            )
            ksFile.outputStream().use { initKs.store(it, legacyPassword) }

            val firstSession = newEngine(ksFile)
            val encrypted = firstSession.encrypt("webdav-secret-token")!!
            assertTrue(persistedSecret != null, "旧口令密钥库访问后应迁移并持久化新随机口令")

            // 模拟重启：新会话必须能用已持久化的新随机口令成功解开外层库与内部 SecretKeyEntry
            val restartedSession = newEngine(ksFile)
            assertEquals("webdav-secret-token", restartedSession.decrypt(encrypted.encryptedData, encrypted.iv))

            // 2. 模拟历史缺陷留下的受损密钥库（外层为新口令，内层 SecretKeyEntry 仍为旧固定口令）
            val damagedFile = java.io.File(dir, "damaged.p12")
            val newPassword = "BrandNewRandomPassword123!".toCharArray()
            val damagedKs = java.security.KeyStore.getInstance("PKCS12")
            damagedKs.load(null, legacyPassword)
            damagedKs.setEntry(
                alias,
                java.security.KeyStore.SecretKeyEntry(originalKey),
                java.security.KeyStore.PasswordProtection(legacyPassword)
            )
            damagedFile.outputStream().use { damagedKs.store(it, newPassword) }

            persistedSecret = newPassword.copyOf()
            val healingSession = newEngine(damagedFile)
            assertEquals(
                "webdav-secret-token",
                healingSession.decrypt(encrypted.encryptedData, encrypted.iv),
                "受损密钥库应通过旧条目口令自愈解密"
            )

            // 自愈写回后，标准 PKCS12 应可直接以新口令取出内部 SecretKeyEntry
            val verifyKs = java.security.KeyStore.getInstance("PKCS12")
            damagedFile.inputStream().use { verifyKs.load(it, newPassword) }
            val recoveredEntry = verifyKs.getEntry(alias, java.security.KeyStore.PasswordProtection(newPassword))
            assertTrue(recoveredEntry is java.security.KeyStore.SecretKeyEntry)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun backupImportRejectsOversizedMetaJsonZipBomb(): Unit = runBlocking {
        val hugeMeta = """{"pad":"${"A".repeat(1_200_000)}"}""".encodeToByteArray()
        val zipBytes = ZipUtils.createZip(mapOf("meta.json" to hugeMeta))
        val zipFile = root / "meta_bomb.zip"
        FileSystem.SYSTEM.write(zipFile) { write(zipBytes) }

        val vm = BackupViewModel(apiConfig, backup)
        val ok = vm.importFromLocalZipFile(zipFile)
        assertFalse(ok, "超过上限的 meta.json 必须被拒绝，防止 Zip 炸弹 OOM")
        assertIs<TestResult.Error>(vm.uiState.value.testResult)
    }

    @Test
    fun themeShareApplyRollsBackPresetAndModeWhenStyleRestoreFails(): Unit = runBlocking {
        settings.updateThemePreset(AppThemePreset.GLACIER)
        val initial = settings.getAppSettingsOnce().copy(themeMode = AppThemeMode.LIGHT)
        settings.insertOrUpdateAppSettings(initial)

        val brokenCode = ThemeShareCodec.encode(
            ThemeShareContent(
                preset = AppThemePreset.INK.value,
                themeMode = AppThemeMode.DARK.value,
                styleBytes = byteArrayOf(0x01, 0x02, 0x03, 0x7f),
                styleSchemaVersion = StyleSettingsRepository.STYLE_SCHEMA_VERSION
            )
        )
        val vm = ThemeShareViewModel(style, settings, storage)
        withTimeout(5000) { vm.uiState.first { !it.isLoading } }

        vm.apply(brokenCode)
        val finalState = withTimeout(5000) {
            vm.uiState.first { it.applyState == ThemeApplyState.FAILED }
        }
        assertEquals(ThemeApplyState.FAILED, finalState.applyState)

        val afterSettings = settings.getAppSettingsOnce()
        assertEquals(AppThemePreset.GLACIER, afterSettings.themePreset)
        assertEquals(AppThemeMode.LIGHT, afterSettings.themeMode)
    }

    @Test
    fun courseShareSelectTableShowsLatestSelectedTableContent(): Unit = runBlocking {
        val secondId = tableRepo.createNewCourseTable("第二张课表")
        conversion.importCourseTableFromJson(
            secondId,
            CourseTableImportModel(
                listOf(
                    baseCourse.copy(id = "course-a", name = "高等数学"),
                    baseCourse.copy(id = "course-b", name = "大学物理", day = 2)
                )
            )
        )
        val vm = CourseShareViewModel(conversion, tableRepo, storage)
        withTimeout(5000) {
            vm.uiState.first { state ->
                !state.isLoading &&
                    state.tables.any { it.id == "table" } &&
                    state.tables.any { it.id == secondId }
            }
        }

        vm.selectTable(secondId)
        vm.selectTable("table")
        vm.selectTable(secondId)
        val finalState = withTimeout(5000) {
            vm.uiState.first { !it.isLoading && it.selectedTableId == secondId && it.courseCount == 2 }
        }
        assertEquals(secondId, finalState.selectedTableId)
        assertEquals(2, finalState.courseCount)
        assertTrue(finalState.fullCode.isNotBlank())
    }
}
