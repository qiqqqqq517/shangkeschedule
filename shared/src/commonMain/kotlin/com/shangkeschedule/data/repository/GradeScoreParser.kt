package com.shangkeschedule.data.repository

import com.shangkeschedule.data.db.main.CurriculumCourse
import com.shangkeschedule.data.db.main.Grade
import com.shangkeschedule.data.model.CourseCategoryLexicon
import com.shangkeschedule.data.model.CreditRequirement
import com.shangkeschedule.data.model.GpaScale

/**
 * 成绩文本解析、等级/百分制绩点折算与类别归位纯函数集合。
 * 从 [GradeRepository] 拆出，保持同包 `internal` 顶层可见性，确保全仓与单测零破坏。
 */
private val GRADE_FULL_PERCENT_PATTERN = Regex("""^=?\s*(\d{1,3}(?:\.\d+)?)\s*分?$""")
private val GRADE_WHITESPACE = Regex("""\s+""")

/** 明确的「不及格」前缀表（与具体 GPA 制式无关）。 */
internal val FAIL_GRADE_PREFIXES = listOf("不及格", "不合格", "未通过", "失败", "不通过")

/** 明确的「已及格/获学分」中文与字母前缀表。 */
internal val PASS_GRADE_PREFIXES = listOf(
    "优秀", "良好", "中等", "及格", "合格", "通过", "达标", "A", "B", "C", "D", "P"
)

/** 合法成绩前缀词表（用于录入校验）。 */
private val VALID_GRADE_PREFIXES = listOf(
    "优秀", "良好", "中等", "及格", "不及格", "合格", "不合格", "通过", "不通过", "达标",
    "优", "良", "A", "B", "C", "D", "F"
)

/**
 * 线性 5.0 制的四个常量（取证见 `build_qa/ntu-gpa-rule.md`：南通大学实测 10/10 吻合）。
 */
internal const val LINEAR_5_ORIGIN = 80.0   // 基准分：80 分 → 3.0
internal const val LINEAR_5_STEP = 10.0     // 每 10 分涨 1.0
internal const val LINEAR_5_BASE = 3.0      // 基准分对应的绩点
internal const val LINEAR_5_PASS = 60.0     // 及格线；低于此计 0
internal const val LINEAR_5_MAX = 5.0       // 绩点上限（100 分恰好 5.0）

private const val MAX_PERCENT_SCORE = 100.0
private const val REP_SCORE_EXCELLENT = 95.0
private const val REP_SCORE_GOOD = 85.0

private val SCALE_4_THRESHOLDS = listOf(
    90.0 to 4.0,
    85.0 to 3.7,
    82.0 to 3.3,
    78.0 to 3.0,
    75.0 to 2.7,
    72.0 to 2.3,
    68.0 to 2.0,
    64.0 to 1.5,
    60.0 to 1.0
)

private val SCALE_5_THRESHOLDS = listOf(
    90.0 to 5.0,
    80.0 to 4.0,
    70.0 to 3.0,
    60.0 to 2.0
)

private data class LevelPointRule(
    val scale4Point: Double,
    val scale5Point: Double,
    val matches: (String) -> Boolean
)

private val STANDARD_LEVEL_RULES = listOf(
    LevelPointRule(scale4Point = 4.0, scale5Point = 5.0) {
        it.startsWith("优秀") || it == "优" || it.startsWith("A")
    },
    LevelPointRule(scale4Point = 3.7, scale5Point = 4.0) {
        it.startsWith("良好") || it == "良" || it.startsWith("B")
    },
    LevelPointRule(scale4Point = 2.7, scale5Point = 3.0) {
        it.startsWith("中等") || it == "中" || it.startsWith("C")
    },
    LevelPointRule(scale4Point = 1.5, scale5Point = 2.0) {
        it.startsWith("及格") || it.startsWith("合格") || it.startsWith("D")
    }
)

/** 判断规范化后的大写等级文本是否代表不及格（用于学分判定）。 */
internal fun isFailGradeText(upperText: String): Boolean =
    FAIL_GRADE_PREFIXES.any { upperText.startsWith(it) } ||
        upperText == "F" ||
        upperText.startsWith("F ")

/** 统一判定单条成绩是否挂科（百分制 < 60，或无百分制时本校绩点 <= 0，或命中不及格/不通过词表）。 */
internal fun isFailedGrade(grade: Grade): Boolean {
    val percent = grade.scoreValue ?: parseGradePercentScore(grade.scoreText)
    val normalized = grade.scoreText?.trim()?.replace(GRADE_WHITESPACE, " ")?.uppercase().orEmpty()
    return when {
        percent != null -> percent < LINEAR_5_PASS
        grade.gradePoint != null -> grade.gradePoint <= 0.0
        else -> isFailGradeText(normalized)
    }
}

/** 判断规范化后的大写等级文本是否用于 GPA 归零的失败等级。 */
private fun isGpaFailLevel(upperText: String): Boolean =
    upperText == "F" ||
        upperText.startsWith("F ") ||
        upperText.startsWith("不及格") ||
        upperText.startsWith("不合格") ||
        upperText.startsWith("未通过") ||
        upperText.startsWith("失败")

/** 整串解析百分制成绩（支持任意小数位、可选 "=" 前缀与 "分" 后缀，拒绝局部子串匹配）。 */
internal fun parseGradePercentScore(scoreText: String?): Double? =
    scoreText
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.let { GRADE_FULL_PERCENT_PATTERN.matchEntire(it)?.groupValues?.get(1)?.toDoubleOrNull() }
        ?.takeIf { it.isFinite() && it in 0.0..MAX_PERCENT_SCORE }

/** 统一验证成绩文本（与仓库层解析口径同源）。 */
internal fun isValidGradeScoreText(text: String): Boolean {
    val raw = text.trim()
    return raw.isNotEmpty() && (
        parseGradePercentScore(raw) != null ||
            VALID_GRADE_PREFIXES.any { raw.uppercase().startsWith(it) }
        )
}

/**
 * 百分制分数转绩点（顶层纯函数）。
 * - [GpaScale.SCALE_4] / [GpaScale.SCALE_5]：阶梯档查表；
 * - [GpaScale.LINEAR_5]：线性公式 `(score - 80) / 10 + 3.0`，封顶 5.0。
 */
internal fun gpaPointFromPercent(score: Double, scale: GpaScale): Double = when (scale) {
    GpaScale.SCALE_4 -> SCALE_4_THRESHOLDS.firstOrNull { score >= it.first }?.second ?: 0.0
    GpaScale.SCALE_5 -> SCALE_5_THRESHOLDS.firstOrNull { score >= it.first }?.second ?: 0.0
    GpaScale.LINEAR_5 -> {
        if (score >= LINEAR_5_PASS) {
            val point = (score - LINEAR_5_ORIGIN) / LINEAR_5_STEP + LINEAR_5_BASE
            point.coerceAtMost(LINEAR_5_MAX)
        } else {
            0.0
        }
    }
}

/**
 * 等级制成绩转绩点（顶层纯函数）；无法换算时返回 null。
 * 「通过 / 不通过」返回 null，避免凭空抬高或拉低 GPA。
 */
internal fun gpaPointFromLevel(scoreText: String?, scale: GpaScale): Double? {
    val text = scoreText?.trim()?.uppercase().orEmpty()
    return when {
        text.isEmpty() -> null
        isGpaFailLevel(text) -> 0.0
        scale == GpaScale.LINEAR_5 ->
            levelRepresentativeScore(text)?.let { gpaPointFromPercent(it, scale) }
        else -> mapStandardLevelPoint(text, isScale4 = scale == GpaScale.SCALE_4)
    }
}

private fun mapStandardLevelPoint(text: String, isScale4: Boolean): Double? =
    STANDARD_LEVEL_RULES.firstOrNull { it.matches(text) }?.let { rule ->
        if (isScale4) rule.scale4Point else rule.scale5Point
    }

/**
 * 等级 → 「该校线性制里的代表分数」，只认有实测依据的等级（优秀 95 / 良好 85）。
 */
internal fun levelRepresentativeScore(levelText: String?): Double? {
    val t = levelText?.trim()?.uppercase() ?: return null
    return when {
        t.startsWith("优秀") || t == "优" || t.startsWith("A") -> REP_SCORE_EXCELLENT
        t.startsWith("良好") || t == "良" || t.startsWith("B") -> REP_SCORE_GOOD
        else -> null
    }
}

/**
 * 把成绩归位到规范类别再分组（v4.76.16，顶层纯函数以便单测）。
 */
internal fun alignGradesToCategories(
    grades: List<Grade>,
    requirements: List<CreditRequirement>,
    curriculumCourses: List<CurriculumCourse>
): Map<String, List<Grade>> {
    val requirementByCategory = requirements.associateBy { it.category.trim() }
    val curriculumByCategory = curriculumCourses.groupBy { it.category?.trim().orEmpty() }
    val planNameToCategory = LinkedHashMap<String, String>()
    curriculumByCategory.forEach { (cat, plans) ->
        plans.forEach { plan ->
            val name = plan.courseName.trim()
            if (name.isNotEmpty() && !planNameToCategory.containsKey(name)) {
                planNameToCategory[name] = cat
            }
        }
    }
    return grades.groupBy { grade ->
        val raw = grade.category?.trim().orEmpty()
        val known = raw.isNotEmpty() &&
            (requirementByCategory.containsKey(raw) || curriculumByCategory.containsKey(raw))
        if (known) raw else planNameToCategory[grade.courseName.trim()] ?: raw
    }
}
