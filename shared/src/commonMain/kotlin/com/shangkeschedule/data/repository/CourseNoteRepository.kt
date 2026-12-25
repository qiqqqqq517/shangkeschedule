package com.shangkeschedule.data.repository

import com.shangkeschedule.data.db.main.CourseNote
import com.shangkeschedule.data.db.main.CourseNoteDao
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.tool.runSuspendCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import org.koin.core.annotation.Named
import org.koin.core.annotation.Single
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * 课堂笔记仓库（v4.66.0）。
 *
 * 除了笔记文本本身，还负责图片附件的落盘与回收：
 * - 图片写在 `filesDir/notes/` 下（文件名 `<笔记 id>_<时间戳>.jpg`），数据库里只存绝对路径；
 * - 删除笔记时顺带删掉它的图片文件，避免 `notes/` 目录无限膨胀；
 * - 图片路径写进笔记行，因此随课程级联删除时，行会消失，但**孤儿文件仍需由
 *   [deleteNote] 或 [deleteImages] 清理**（级联删除发生在 SQLite 侧，仓库拿不到通知；
 *   应用启动时的清理见 `ResourceInitializerManager` 之外的本仓库 [pruneOrphanImages]）。
 */
@Single
class CourseNoteRepository(
    private val courseNoteDao: CourseNoteDao,
    private val fileSystem: FileSystem,
    @Named("FilesDir") private val filesDir: Path
) {

    /** 笔记图片目录：`filesDir/notes`。 */
    private val notesDir: Path get() = filesDir / "notes"

    fun getAllNotes(): Flow<List<CourseNote>> = courseNoteDao.getAllNotes()

    fun getNotesForCourse(courseId: String): Flow<List<CourseNote>> =
        courseNoteDao.getNotesForCourse(courseId)

    fun getNoteCount(): Flow<Int> = courseNoteDao.countFlow()

    suspend fun getNoteOnce(noteId: String): CourseNote? = courseNoteDao.getNoteOnce(noteId)

    suspend fun getAllNotesOnce(): List<CourseNote> = courseNoteDao.getAllNotesOnce()

    suspend fun saveNote(note: CourseNote) = courseNoteDao.upsert(note)

    suspend fun insertAll(notes: List<CourseNote>) = courseNoteDao.insertAll(notes)

    suspend fun deleteAll() = courseNoteDao.deleteAll()

    /**
     * 保存一张笔记图片，返回可直接交给 `AsyncImage(model = ...)` 的绝对路径；失败返回 null。
     *
     * 复用 [com.shangkeschedule.ui.components.cropImageBitmapNative] 的输出（三端统一 JPEG），
     * 因此扩展名固定 `.jpg`。
     */
    @OptIn(ExperimentalUuidApi::class)
    suspend fun saveImage(noteId: String, bytes: ByteArray): String? = withContext(Dispatchers.Default) {
        runSuspendCatching {
            fileSystem.createDirectories(notesDir)
            // 文件名不使用外部 noteId；随机身份避免同毫秒多图互相覆盖。
            val target = notesDir / "${Uuid.random()}.jpg"
            try {
                fileSystem.write(target) { write(bytes) }
            } catch (e: IOException) {
                runCatching { fileSystem.delete(target) }
                throw e
            }
            target.toString()
        }.getOrElse { e ->
            // N15（2026-10-07）：原实现是 `getOrNull()`，**静默吞掉**写盘失败（含磁盘满、目录不可写），
            // 而调用方仍提示「已保存」⇒ 用户以为图片已存下，实际丢失且无从察觉。
            // 返回语义保持 null 不变（调用方据此决定 UI 提示），但至少把真因写进日志。
            AppLog.w(TAG, "笔记图片写盘失败（noteId=$noteId, ${bytes.size} B）", e)
            null
        }
    }

    /** 只接受笔记目录中的普通文件，canonicalize 同时阻止 .. 和符号链接越界。 */
    internal fun ownedImagePath(value: String): Path? = runCatching {
        val target = fileSystem.canonicalize(value.toPath())
        target.takeIf {
            it.parent == fileSystem.canonicalize(notesDir) && fileSystem.metadata(it).isRegularFile
        }
    }.getOrNull()

    suspend fun readImage(value: String): ByteArray? = withContext(Dispatchers.Default) {
        val target = ownedImagePath(value) ?: return@withContext null
        require((fileSystem.metadata(target).size ?: 0) <= 16L * 1024 * 1024) { "笔记图片过大" }
        fileSystem.read(target) { readByteArray() }
    }

    internal fun retainOwnedImages(imagePaths: String?): String? = imagePaths?.split('\n')
        ?.mapNotNull { ownedImagePath(it.trim())?.toString() }
        ?.distinct()?.takeIf { it.isNotEmpty() }?.joinToString("\n")

    /** 校验头像路径位于应用私有 filesDir 根目录且以 avatar_ 开头的常规文件（阻止 .. 与误判壁纸/配置）。 */
    internal fun ownedAvatarPath(value: String?): Path? = runCatching {
        val raw = value?.trim().orEmpty()
        if (raw.isEmpty()) return@runCatching null
        val target = fileSystem.canonicalize(raw.toPath())
        val baseDir = fileSystem.canonicalize(filesDir)
        target.takeIf {
            it.parent == baseDir &&
                it.name.startsWith(AVATAR_FILE_PREFIX) &&
                fileSystem.metadata(it).isRegularFile
        }
    }.getOrNull()

    internal suspend fun readAvatar(value: String?, maxBytes: Long = MAX_AVATAR_BYTES): ByteArray? =
        withContext(Dispatchers.Default) {
            val target = ownedAvatarPath(value) ?: return@withContext null
            val size = fileSystem.metadataOrNull(target)?.size ?: return@withContext null
            if (size !in 1L..maxBytes) return@withContext null
            fileSystem.read(target) { readByteArray() }
        }

    @OptIn(ExperimentalUuidApi::class)
    internal suspend fun saveAvatar(bytes: ByteArray, maxBytes: Long = MAX_AVATAR_BYTES): String? =
        withContext(Dispatchers.Default) {
            if (bytes.isEmpty() || bytes.size.toLong() > maxBytes) return@withContext null
            runSuspendCatching {
                fileSystem.createDirectories(filesDir)
                val target = filesDir / "${AVATAR_FILE_PREFIX}${Uuid.random()}.jpg"
                try {
                    fileSystem.write(target) { write(bytes) }
                } catch (e: IOException) {
                    runCatching { fileSystem.delete(target) }
                    throw e
                }
                target.toString()
            }.getOrElse { e ->
                AppLog.w(TAG, "头像恢复写盘失败（${bytes.size} B）", e)
                null
            }
        }

    internal suspend fun deleteAvatar(value: String?) = withContext(Dispatchers.Default) {
        val target = ownedAvatarPath(value) ?: return@withContext
        runCatching { fileSystem.delete(target) }
    }

    /** 删除一条笔记，并回收它的图片文件。 */
    suspend fun deleteNote(note: CourseNote) {
        courseNoteDao.deleteById(note.id)
        note.imagePaths?.let { deleteImages(it) }
    }

    /** 删除 [imagePaths]（`'\n'` 分隔的绝对路径）指向的图片文件；不存在的路径静默跳过。 */
    suspend fun deleteImages(imagePaths: String) = withContext(Dispatchers.Default) {
        imagePaths.split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { path ->
                runSuspendCatching {
                    val target = ownedImagePath(path) ?: return@runSuspendCatching
                    fileSystem.delete(target)
                }
            }
    }

    /**
     * 清理孤儿图片（v4.66.0）。
     *
     * 课程被删除时，笔记行由外键 CASCADE 清掉，仓库收不到任何回调，`notes/` 里的图片
     * 文件就成了孤儿。这里按「数据库里还在引用的路径集合」反向清理目录，
     * 由应用启动时的资源初始化阶段调用一次即可。
     *
     * 保存笔记是「先落盘图片、再把路径写进行」两步（见 `CourseNoteViewModel.saveNote`）。
     * 启动清理的数据库快照若恰好落在这两步之间，刚写入的图片会因为「库里还没有引用」
     * 被误判成孤儿删掉 —— 用户刚添加的照片静默丢失，且无法恢复。因此只清理「静置」
     * 够久的文件：比 [ORPHAN_GRACE_MILLIS] 更新的、以及读不到时间戳的，一律保留，
     * 交给下次启动再判（真孤儿最多多留一轮启动，在途图片不可能被误删）。
     */
    suspend fun pruneOrphanImages() = withContext(Dispatchers.Default) {
        runSuspendCatching {
            if (!fileSystem.exists(notesDir)) return@runSuspendCatching
            // 静置期基准要在读取数据库「引用集」之前取，才能覆盖本次清理开始后才落盘的在途图片。
            val cutoff = Clock.System.now().toEpochMilliseconds() - ORPHAN_GRACE_MILLIS
            val alive = courseNoteDao.getAllNotesOnce()
                .mapNotNull { it.imagePaths }
                .flatMap { it.split('\n') }
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet()
            fileSystem.list(notesDir).forEach { path ->
                if (path.toString() in alive) return@forEach
                val writtenAt = fileSystem.metadataOrNull(path)?.lastModifiedAtMillis
                if (writtenAt == null || writtenAt >= cutoff) return@forEach
                runCatching { fileSystem.delete(path) }
            }
        }
    }

    /** 生成一个新的笔记 id（本地，不依赖服务端）。 */
    @OptIn(ExperimentalUuidApi::class)
    fun newNoteId(): String = Uuid.random().toString()

    private companion object {
        /** N15：日志 TAG。 */
        const val TAG = "CourseNoteRepository"

        /**
         * 孤儿图片判定静置期（10 分钟）。
         *
         * 取值远大于「一张图片落盘 → 笔记行落库」的间隔（毫秒级），又远小于两次启动之间的
         * 正常间隔：真实孤儿最多多留一轮启动，而在途写入的图片不可能被误删。
         */
        const val ORPHAN_GRACE_MILLIS = 10 * 60 * 1000L

        /** 头像附件备份容量上限（8 MiB）。 */
        const val MAX_AVATAR_BYTES = 8L * 1024 * 1024

        /** 头像文件名前缀（与 SettingsViewModel 归属校验同源）。 */
        const val AVATAR_FILE_PREFIX = "avatar_"
    }
}
