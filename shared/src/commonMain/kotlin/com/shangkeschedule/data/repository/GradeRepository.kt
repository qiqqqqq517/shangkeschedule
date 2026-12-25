package com.shangkeschedule.data.repository

import androidx.room3.withWriteTransaction
import com.shangkeschedule.data.db.main.CurriculumCourse
import com.shangkeschedule.data.db.main.Grade
import com.shangkeschedule.data.db.main.GradeDao
import com.shangkeschedule.data.db.main.MainAppDatabase
import com.shangkeschedule.data.model.CreditRequirement
import com.shangkeschedule.data.model.GpaScale
import com.shangkeschedule.data.model.PendingCurriculumCourse
import com.shangkeschedule.data.model.StudyCategoryProgress
import com.shangkeschedule.data.model.StudyProgress
import kotlinx.coroutines.flow.Flow
import org.koin.core.annotation.Single
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * 成绩页顶部汇总数据（按当前绩点制实时换算，不落库）。
 *
 * @param gpa 学分加权绩点；没有可计算的课程（无分数或无学分）时为 null。
 *   每门课的绩点优先取**本校绩点**（[Grade.gradePoint]，教务系统按本校规则算出），
 *   本校没给时才按当前绩点制由分数换算（v4.75.0）。
 * @param averageScore 未加权平均分（仅统计百分制成绩）；无可统计课程时为 null。
 * @param totalCredits 已通过课程的学分合计（不含不及格与重修记录）。
 * @param courseCount **已出分**门数（不含重修记录，也不含只记课程不记分数的空成绩行）。
 *   R40-13：此前直接取记录数，空成绩行也被计入，与同屏平均分的样本口径不一致。
 * @param failedCount 不及格门数。
 * @param schoolPointCount 参与加权绩点、且绩点**取自本校**的课程门数（v4.75.0）。
 * @param convertedPointCount 参与加权绩点、绩点由**本机换算**的课程门数（v4.75.0）。
 *   两者一起用于界面上的口径说明，避免用户拿一个混合口径的数字去和学校对账却不知情。
 */
data class GradeSummary(
    val gpa: Double?,
    val averageScore: Double?,
    val totalCredits: Double,
    val courseCount: Int,
    val failedCount: Int,
    val schoolPointCount: Int = 0,
    val convertedPointCount: Int = 0
) {
    /** 加权绩点是否**完全**来自本校口径（决定界面说「教务口径」还是「含换算」）。 */
    val gpaFromSchoolOnly: Boolean
        get() = schoolPointCount > 0 && convertedPointCount == 0

    /** 是否一门课的绩点都取不到本校值。 */
    val gpaConvertedOnly: Boolean
        get() = convertedPointCount > 0 && schoolPointCount == 0
}

/**
 * 粘贴文本解析出的单条成绩草稿。导入前会在 UI 上以可编辑列表展示，
 * 用户确认后才写入数据库——解析只是启发式，不能当作权威结果。
 *
 * @param courseName 解析出的课程名。
 * @param credit 解析出的学分；无法判定时为 null。
 * @param scoreText 解析出的成绩原文（"92" / "优秀"）。
 * @param category 解析出的课程性质（"必修" / "专业选修"…）；无法判定时为 null（v4.75.0）。
 *   此前这条链路完全不解析性质，粘贴导入的成绩 100% 落进「未分类」，
 *   学业情况页因此只剩一行「未分类」——看起来就像「只统计总门数、不统计具体分类」。
 */
data class ParsedGrade(
    val courseName: String,
    val credit: Double?,
    val scoreText: String,
    val category: String? = null
)

/**
 * 成绩 / GPA 数据仓库。
 *
 * 职责：
 * 1. 成绩记录的增删改查（手动录入、粘贴解析导入、教务抓取导入三种来源）；
 * 2. 按当前绩点制把成绩换算成绩点，并计算加权 GPA / 平均分 / 总学分；
 * 3. 提供粘贴文本的本地解析（不联网、不外发任何数据）。
 *
 * 设计取舍：**绩点与 GPA 一律实时计算，不写回数据库**。
 * 用户随时可以切换 4.0 / 5.0 制式，若把绩点存进表里，切换后旧行就是脏数据。
 */
@OptIn(ExperimentalUuidApi::class)
@Single
class GradeRepository(
    private val database: MainAppDatabase,
    private val gradeDao: GradeDao
) {

    /** 全部成绩（按学期倒序）。 */
    fun getAllGrades(): Flow<List<Grade>> = gradeDao.getAllGrades()

    /** 指定学期的成绩。 */
    fun getGradesBySemester(semester: String): Flow<List<Grade>> = gradeDao.getGradesBySemester(semester)

    /** 全部成绩的一次性快照。 */
    suspend fun getAllGradesOnce(): List<Grade> = gradeDao.getAllGradesOnce()

    /** 已有成绩的学期列表（倒序）。 */
    fun getSemesters(): Flow<List<String>> = gradeDao.getSemesters()

    /**
     * 手动新增一条成绩。
     *
     * @param semester 学期标签（自由文本，如 "2025-2026-1"）。
     * @param courseName 课程名（自动截断到 100 字）。
     * @param credit 学分；null 表示未填。
     * @param scoreText 成绩原文（"92" / "优秀"）；null 表示只记课程不记分数。
     * @param gradePoint 本校教务给出的绩点；手动录入时一般为 null（v4.75.0）。
     */
    suspend fun addGrade(
        semester: String,
        courseName: String,
        credit: Double?,
        scoreText: String?,
        gradePoint: Double? = null,
        category: String? = null,
        isRetake: Boolean = false,
        note: String? = null
    ): Grade {
        val now = Clock.System.now().toEpochMilliseconds()
        val grade = Grade(
            id = Uuid.random().toString(),
            semester = semester.trim(),
            courseName = courseName.trim().take(100),
            credit = credit,
            scoreText = scoreText?.trim()?.ifBlank { null },
            scoreValue = scoreValueOf(scoreText),
            gradePoint = gradePoint.sanitizeGradePoint(),
            category = category?.trim()?.ifBlank { null },
            isRetake = isRetake,
            note = note?.trim()?.ifBlank { null },
            source = Grade.SOURCE_MANUAL,
            createdAt = now,
            updatedAt = now
        )
        database.withWriteTransaction {
            gradeDao.insertAll(listOf(grade))
        }
        return grade
    }

    /**
     * 更新一条成绩（重新解析分数值，保持来源不变）。
     *
     * R40-02 / R41-04：**分数被改动时必须作废教务口径的本校绩点**。
     * 旧实现直接取 `grade.gradePoint`（= 旧值）无失效判断，于是「92 分/绩点 3.9」被改成
     * 「59 分」后仍是 `gradePoint=3.9` ⇒ `computeSummary` 把不及格课计入已修学分、failedCount 不增，
     * 界面同时出现「不及格」与「绩点 3.9 · 教务」两个互斥徽章。
     *
     * 判据用**实际生效的分数**（解析后比较，不是比较原始文本）：改分数段（92→59）判改动；
     * 「92」→「92.0」只是书写差异，解析后同为 92.0，不作废 —— 否则用户在编辑框里补个「.0」
     * 就会把教务口径的绩点悄悄丢掉。分数未变则保留 gradePoint。
     */
    suspend fun updateGrade(grade: Grade) {
        database.withWriteTransaction {
            val existing = gradeDao.getByIdOnce(grade.id)
            val newScoreText = grade.scoreText?.trim()?.ifBlank { null }
            val newScoreValue = scoreValueOf(newScoreText)
            val scoreChanged = if (existing != null) {
                isScoreChanged(existing.scoreText, existing.scoreValue, newScoreText, newScoreValue)
            } else {
                isScoreChanged(grade.scoreText, grade.scoreValue, newScoreText, newScoreValue)
            }
            val updated = grade.copy(
                semester = grade.semester.trim(),
                courseName = grade.courseName.trim().take(100),
                scoreText = newScoreText,
                scoreValue = newScoreValue,
                gradePoint = if (scoreChanged) null else grade.gradePoint.sanitizeGradePoint(),
                category = grade.category?.trim()?.ifBlank { null },
                note = grade.note?.trim()?.ifBlank { null },
                updatedAt = Clock.System.now().toEpochMilliseconds()
            )
            if (existing != null) {
                gradeDao.update(updated)
            } else {
                gradeDao.insertAll(listOf(updated))
            }
        }
    }

    /** 删除一条成绩。 */
    suspend fun deleteGrade(gradeId: String) {
        database.withWriteTransaction {
            gradeDao.deleteById(gradeId)
        }
    }

    /** 清空全部成绩（调用方必须二次确认）。 */
    suspend fun deleteAllGrades() {
        database.withWriteTransaction {
            gradeDao.deleteAll()
        }
    }

    /**
     * 批量导入成绩（粘贴解析结果 / 教务抓取结果）。
     *
     * 去重规则：按「学期 + 课程名」匹配已有记录；命中则覆盖分数与学分（保留原 id 与创建时间），
     * 未命中则插入。这样重复导入同一份成绩不会翻倍，补考后再次抓取也能直接刷新分数。
     * 传入 [Grade] 的 id 由调用方生成，命中已有记录时会被忽略。
     */
    suspend fun importGrades(items: List<Grade>) {
        if (items.isEmpty()) return
        val now = Clock.System.now().toEpochMilliseconds()
        database.withWriteTransaction {
            items.forEach { incoming ->
                val semester = incoming.semester.trim()
                val courseName = incoming.courseName.trim().take(100)
                if (semester.isEmpty() || courseName.isEmpty()) return@forEach
                val existing = gradeDao.findByNameOnce(semester, courseName)
                val incomingScoreText = incoming.scoreText?.trim()?.ifBlank { null }
                val incomingGradePoint = incoming.gradePoint.sanitizeGradePoint()
                val incomingCategory = incoming.category?.trim()?.ifBlank { null }
                val incomingNote = incoming.note?.trim()?.ifBlank { null }
                if (existing != null) {
                    val scoreText = incomingScoreText ?: existing.scoreText
                    val scoreValue = if (incomingScoreText != null || incoming.scoreValue != null) {
                        scoreValueOf(incomingScoreText) ?: incoming.scoreValue
                    } else {
                        existing.scoreValue
                    }
                    val scoreChanged = isScoreChanged(
                        oldScoreText = existing.scoreText,
                        oldScoreValue = existing.scoreValue,
                        newScoreText = scoreText,
                        newScoreValue = scoreValue
                    )
                    gradeDao.update(
                        existing.copy(
                            credit = incoming.credit ?: existing.credit,
                            scoreText = scoreText,
                            scoreValue = scoreValue,
                            category = incomingCategory ?: existing.category,
                            note = incomingNote ?: existing.note,
                            // 本校绩点：教务这次给了就以教务为准（补考/成绩更正后绩点会变），
                            // 未给且实际分数不变才保留旧绩点；补考/更正分数后作废旧值。
                            gradePoint = incomingGradePoint ?: existing.gradePoint.takeUnless { scoreChanged },
                            // N11（2026-10-07）：原实现**漏写 isRetake**，导致重修标记永远落不到已存在的那行上。
                            // 而 GPA / 平均分统计按 `!it.isRetake` 过滤（见本文件 GPA 与平均分计算），
                            // 于是「同名同学期的重修课」会被**永久排除在 GPA 之外**且毫无提示 —— 用户看到的是
                            // 「这门课明明有成绩，却没算进绩点」。
                            // 语义：任一来源标记为重修即视为重修（true 可覆盖 false，不可反向清除）。
                            isRetake = incoming.isRetake || existing.isRetake,
                            updatedAt = now
                        )
                    )
                } else {
                    gradeDao.insertAll(
                        listOf(
                            incoming.copy(
                                semester = semester,
                                courseName = courseName,
                                scoreText = incomingScoreText,
                                scoreValue = incoming.scoreValue ?: scoreValueOf(incomingScoreText),
                                gradePoint = incomingGradePoint,
                                category = incomingCategory,
                                note = incomingNote,
                                createdAt = now,
                                updatedAt = now
                            )
                        )
                    )
                }
            }
        }
    }

    private fun Double?.sanitizeGradePoint(): Double? = this?.takeIf { it.isFinite() && it >= 0.0 }

    /**
     * 构造一条待导入的成绩记录（供粘贴导入 / 抓取导入复用）。
     *
     * @param semester 目标学期标签。
     * @param courseName 课程名。
     * @param credit 学分。
     * @param scoreText 成绩原文。
     * @param source [Grade.SOURCE_PASTE] 或 [Grade.SOURCE_IMPORT]。
     * @param gradePoint 本校教务给出的绩点；不适用时 null（v4.75.0）。
     */
    fun buildGrade(
        semester: String,
        courseName: String,
        credit: Double?,
        scoreText: String?,
        source: String,
        gradePoint: Double? = null,
        category: String? = null
    ): Grade {
        val now = Clock.System.now().toEpochMilliseconds()
        return Grade(
            id = Uuid.random().toString(),
            semester = semester.trim(),
            courseName = courseName.trim().take(100),
            credit = credit,
            scoreText = scoreText?.trim()?.ifBlank { null },
            scoreValue = scoreValueOf(scoreText),
            gradePoint = gradePoint.sanitizeGradePoint(),
            category = category?.trim()?.ifBlank { null },
            source = source,
            createdAt = now,
            updatedAt = now
        )
    }

    /**
     * 按当前绩点制计算汇总数据。
     *
     * 计算口径（UI 上有一行说明文案同步展示，避免用户误解）：
     * - 只统计**非重修**记录（重修会让同一门课被计两次）；
     * - 加权 GPA = Σ(绩点 × 学分) / Σ学分，仅统计「有绩点且有学分」的课程；
     * - **每门课的绩点优先取本校值** [Grade.gradePoint]（教务系统按本校规则算出，
     *   各校档位 / 是否含重修 / 等级制折算规则都不同，本机换算表不可能对上）；
     *   本校没给（手动录入、老数据、粘贴导入）时才按当前绩点制由分数换算。
     *   两类各计多少门一并返回（[GradeSummary.schoolPointCount] /
     *   [GradeSummary.convertedPointCount]），界面据此注明口径，不让用户拿一个混合口径的数字去对账。
     * - 「通过 / 不通过」这类不计绩点的成绩，只计入 [GradeSummary.totalCredits]；
     * - 未加权平均分只统计百分制成绩（语义未变，仍是算术平均）。
     */
    fun computeSummary(grades: List<Grade>, scale: GpaScale): GradeSummary {
        val counted = grades.filter { !it.isRetake }
        var weightedPoints = 0.0
        var weightedCredits = 0.0
        var scoreSum = 0.0
        var scoreCount = 0
        var totalCredits = 0.0
        var failedCount = 0
        // R40-13：真正有成绩（分数可解析或成绩文本非空）的门数。
        var gradedCourseCount = 0
        var schoolPointCount = 0
        var convertedPointCount = 0

        counted.forEach { grade ->
            val schoolPoint = grade.gradePoint
            val point = schoolPoint ?: pointOf(grade, scale)
            val credit = grade.credit ?: 0.0
            if (point != null) {
                if (point <= 0.0) failedCount++
                if (credit > 0.0) {
                    weightedPoints += point * credit
                    weightedCredits += credit
                    if (schoolPoint != null) schoolPointCount++ else convertedPointCount++
                }
                if (point > 0.0) totalCredits += credit
            } else {
                totalCredits += earnedCreditWithoutPoint(grade)
                if (isUnpointedFailure(grade)) failedCount++
            }
            val percent = grade.scoreValue
            if (percent != null) {
                scoreSum += percent
                scoreCount++
            }
            // R40-13：「已出分门数」此前直接取 counted.size（只过滤 !isRetake），
            // 于是**留空成绩**的课程行也被计入 —— 而空成绩是允许的
            //（UI 校验只拦 isNotBlank && !isValid 的组合，仓库层 KDoc 明写「null 表示只记课程不记分数」）。
            // 后果：同屏「已出分门数 12」与「平均分 87.3（实为 11 门）」口径不一致。
            // 判据与上面的平均分样本同源：有解析分数或非空成绩文本才算「已出分」。
            if (isGraded(grade)) gradedCourseCount++
        }

        return GradeSummary(
            gpa = if (weightedCredits > 0.0) weightedPoints / weightedCredits else null,
            averageScore = if (scoreCount > 0) scoreSum / scoreCount else null,
            totalCredits = totalCredits,
            courseCount = gradedCourseCount,
            failedCount = failedCount,
            schoolPointCount = schoolPointCount,
            convertedPointCount = convertedPointCount
        )
    }

    /**
     * 单门课用于汇总的绩点及其口径（v4.75.0）。
     *
     * @param point 绩点；无法判定时为 null。
     * @param fromSchool true = 取自本校教务（[Grade.gradePoint]），false = 本机按绩点制换算。
     */
    fun effectivePointOf(grade: Grade, scale: GpaScale): Pair<Double?, Boolean> {
        val school = grade.gradePoint
        return if (school != null) school to true else pointOf(grade, scale) to false
    }

    /**
     * 汇总「学业情况」：按课程类别统计已获 / 要求 / 未获学分，以及应修 / 已修 / 未修门数（A2）。
     *
     * 与 [computeSummary] 的分工：后者回答「考得怎么样」（绩点 / 平均分），
     * 本函数回答「培养方案修到哪了」（学分进度 + 门数进度）。
     *
     * 已获学分 = 该类别下**及格**课程的学分之和（百分制 ≥ 60，或等级制「优秀 / 良好 / 中等 / 及格」，
     * 或「通过 / 合格 / 达标」这类达标表述）；
     * 不及格课程不产生学分，但计入 [StudyCategoryProgress.failedCount]，让用户看出差在哪一类。
     * 重修记录与 [computeSummary] 一致地排除，避免同一门课被算两次学分。
     *
     * 门数分三类，**语义刻意不同**（v4.75.0）：
     * - [StudyCategoryProgress.courseCount] = 本机**已有成绩**的门数（变更前唯一的门数口径）；
     * - [StudyCategoryProgress.requiredCourses] = 培养方案要求的**应修门数**（用户手填或钩子从教务读出）；
     * - [StudyCategoryProgress.plannedCourses] / [StudyCategoryProgress.pendingCourses] =
     *   培养方案**课程清单**里的门数与其中**还没出现在成绩表里**的门数。
     *   此前只有第一类，于是「还没修 / 还没出成绩的课程」在页面上根本不存在，
     *   用户看到的永远只是「已经考过几门」——这正是「不统计所有需要上的课程」的成因。
     *
     * @param requirements 用户在学业情况页维护的类别要求。没有成绩的类别同样保留，
     *   这样「先立目标、后出成绩」的用法成立。
     * @param curriculumCourses 培养方案课程清单（`curriculum_courses` 表）；空列表 = 还没导入。
     *   与成绩按**课程名**（去空白后精确匹配）对齐，清单里有、成绩里没有的即为「未修」。
     */
    fun computeStudyProgress(
        grades: List<Grade>,
        requirements: List<CreditRequirement>,
        curriculumCourses: List<CurriculumCourse> = emptyList()
    ): StudyProgress {
        // 与 computeSummary 共用已出分判据：未出分与重修记录都不计入已修，也不从待修清单中移除
        val counted = grades.filter { !it.isRetake && isGraded(it) }
        val requirementByCategory = requirements.associateBy { it.category.trim() }
        val curriculumByCategory = curriculumCourses.groupBy { it.category?.trim().orEmpty() }

        // v4.76.16：先归位到规范类别再分组（详见顶层函数 alignGradesToCategories 的注释）。
        val gradesByCategory = alignGradesToCategories(counted, requirements, curriculumCourses)
        // 「已出成绩」的课程名集合，**按类别分开**维护（R40-09）。
        // 不及格的课由 failedCount 单独提示，不再重复算作「未修」。
        val gradedNamesByCategory = gradesByCategory.mapValues { (_, list) ->
            list.map { it.courseName.trim() }.filter { it.isNotEmpty() }
        }
        // 跨类别兜底：类别名不一致时，若全局只有一个类别含该课程名，仍按已修处理。
        val gradeCountByCategory = gradesByCategory

        val categories = (
            requirementByCategory.keys + gradesByCategory.keys + curriculumByCategory.keys
            ).map { key ->
            val requirement = requirementByCategory[key]
            val items = gradesByCategory[key].orEmpty()
            var earned = 0.0
            var failed = 0
            items.forEach { grade ->
                val percent = grade.scoreValue ?: scoreValueOf(grade.scoreText)
                val hasScore = percent != null || !grade.scoreText.isNullOrBlank()
                // 等级制（优秀 / 良好 / 中等 / 及格）没有百分制分数，但同样是及格：
                // 能按等级词折算出 > 0 的绩点即算通过，避免把及格课报成挂科。
                // R40-08：复用与 computeSummary 同一套「已及格」判据，
                // 避免「总览学分」与「分类学分」两处口径再次分叉（旧实现固定用 SCALE_4 试折算，
                // 且只认「通过 / 合格 / 达标」，5.0 制下「中等 / 及格」会被判成挂科）。
                val passed = isCreditEarned(grade.scoreText, percent)
                when {
                    // 及格：只累加学分，不作为「差了多少」的负担
                    passed -> earned += grade.credit ?: 0.0
                    // 仅明确判定为挂科（不及格/不通过/<60/绩点<=0）才计入挂科数，与 computeSummary / isFailedGrade 口径一致
                    hasScore && isFailedGrade(grade) -> failed++
                }
            }
            val planItems = curriculumByCategory[key].orEmpty()
            val gradedHere = gradedNamesByCategory[key].orEmpty().toSet()
            val pendingList = planItems
                .filter { plan ->
                    val courseName = plan.courseName.trim()
                    if (courseName.isEmpty()) return@filter false
                    if (courseName in gradedHere) return@filter false
                    // R40-09 跨类别兜底：同名课程只出现在别的类别时仍算已修，
                    // 避免「已修门数」与「已获学分」因类别名不一致而各说各话。
                    val elsewhere = gradeCountByCategory.filterKeys { it != key }
                        .values.count { group -> group.any { g -> g.courseName.trim() == courseName } }
                    elsewhere == 0
                }
                .map {
                    PendingCurriculumCourse(
                        courseName = it.courseName.trim(),
                        category = key,
                        credit = it.credit,
                        suggestedTerm = it.suggestedTerm
                    )
                }
            StudyCategoryProgress(
                category = key,
                displayName = requirement?.effectiveDisplayName.orEmpty(),
                requiredCredits = requirement?.requiredCredits ?: 0.0,
                earnedCredits = earned,
                courseCount = items.size,
                failedCount = failed,
                requiredCourses = requirement?.requiredCourses,
                plannedCourses = planItems.size,
                pendingCourses = pendingList.size,
                pendingCourseList = pendingList
            )
        }.sortedWith(
            compareByDescending<StudyCategoryProgress> { it.requiredCredits }
                .thenBy { it.category }
        )

        return StudyProgress(
            categories = categories,
            totalRequiredCredits = categories.sumOf { it.requiredCredits },
            totalEarnedCredits = categories.sumOf { it.earnedCredits },
            totalCourses = counted.size,
            totalFailedCourses = categories.sumOf { it.failedCount },
            hasAnyGrade = counted.isNotEmpty(),
            totalPlannedCourses = curriculumCourses.count { it.courseName.trim().isNotEmpty() },
            totalPendingCourses = categories.sumOf { it.pendingCourses }
        )
    }

    /**
     * 把单条成绩换算成绩点；无法换算（如「通过」）时返回 null。
     *
     * 优先用百分制分数换算；分数缺失时按等级词换算。
     */
    fun pointOf(grade: Grade, scale: GpaScale): Double? {
        val percent = grade.scoreValue ?: scoreValueOf(grade.scoreText)
        if (percent != null) return pointFromPercent(percent, scale)
        return pointFromLevel(grade.scoreText, scale)
    }

    /**
     * 百分制分数转绩点。实现见顶层纯函数 [gpaPointFromPercent]
     * （阶梯档 / 线性档两类曲线的区别与取证见那里的注释）。
     */
    fun pointFromPercent(score: Double, scale: GpaScale): Double =
        gpaPointFromPercent(score, scale)

    /**
     * 等级制成绩转绩点；无法换算（如「通过」）时返回 null。
     * 实现见顶层纯函数 [gpaPointFromLevel]。
     */
    fun pointFromLevel(scoreText: String?, scale: GpaScale): Double? =
        gpaPointFromLevel(scoreText, scale)

    /**
     * 一段文本转百分制分数；无法解析（等级制、纯文字）时返回 null。
     * 允许 "92"、"92.5"、"=92"、"92分" 这类常见写法。
     */
    fun scoreValueOf(scoreText: String?): Double? = parseGradePercentScore(scoreText)

    private fun earnedCreditWithoutPoint(grade: Grade): Double =
        if (isCreditEarned(grade.scoreText, grade.scoreValue)) grade.credit ?: 0.0 else 0.0

    private fun isUnpointedFailure(grade: Grade): Boolean =
        !isCreditEarned(grade.scoreText, grade.scoreValue) && isFailGradeText(normalizeLevelText(grade.scoreText))

    private fun isGraded(grade: Grade): Boolean {
        val percent = grade.scoreValue ?: scoreValueOf(grade.scoreText)
        return percent != null || !grade.scoreText.isNullOrBlank()
    }

    private fun normalizeLevelText(text: String?): String =
        text?.trim()?.replace(Regex("\\s+"), " ")?.uppercase().orEmpty()

    private fun isScoreChanged(
        oldScoreText: String?,
        oldScoreValue: Double?,
        newScoreText: String?,
        newScoreValue: Double?
    ): Boolean {
        val resolvedOld = scoreValueOf(oldScoreText) ?: oldScoreValue
        return when {
            resolvedOld != null || newScoreValue != null -> resolvedOld != newScoreValue
            else -> normalizeLevelText(oldScoreText) != normalizeLevelText(newScoreText)
        }
    }

    /**
     * 是否为「通过」类（不计绩点但算学分）的成绩文本。
     *
     * @deprecated 保留给既有语义引用；学分判据请用 [isCreditEarned]。
     */
    private fun isPassed(scoreText: String?): Boolean {
        val text = scoreText?.trim() ?: return false
        return text.startsWith("通过") || text.startsWith("合格") || text.startsWith("达标")
    }

    /**
     * 该成绩文本是否代表**已及格**（无论能否折算绩点）。
     *
     * R40-08：判据必须独立于绩点折算。原先学分是否计入取决于 `point != null`，
     * 于是「不能折算绩点」被当成了「没拿到学分」的代理量 —— 在线性 5.0 制下这是错的：
     * 「中等 / 及格」刻意不折算（无实测依据），但它们**显然已及格**，学分必须计入。
     *
     * 覆盖：百分制 ≥ 及格线按 [LINEAR_5_PASS] 的同一阈值判断（60），
     * 其余按「不及格类」前缀否定，其余等级词（优秀/良好/中等/及格/合格/通过/达标/P）视为及格。
     * 判定不出（空文本、纯文字）时返回 false —— 与「不计入」的保守方向一致。
     */
    private fun isCreditEarned(scoreText: String?, scoreValue: Double?): Boolean {
        if (scoreValue != null) return scoreValue >= LINEAR_5_PASS
        val text = scoreText?.trim()?.uppercase().orEmpty()
        if (text.isEmpty() || isFailGradeText(text)) return false
        return PASS_GRADE_PREFIXES.any { text.startsWith(it) }
    }

    /**
     * 解析用户粘贴的教务成绩页文本（本地解析，不联网）。
     * 具体解析逻辑位于同包 [GradeScoreParser.kt] 的 [parsePastedGradeText]。
     */
    fun parsePastedGrades(text: String): List<ParsedGrade> = parsePastedGradeText(text)
}
