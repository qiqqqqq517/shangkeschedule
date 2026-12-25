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

/** 行内分隔：制表符、逗号、分号、竖线、连续空格、单个空格。 */
private val PASTE_TOKEN_SEPARATOR = Regex("""[\t,，;；]+|\s+""")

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

/** 等级制成绩词（用于粘贴解析时认出成绩列）。 */
private val PASTE_LEVEL_WORDS = listOf(
    "优秀", "良好", "中等", "及格", "不及格", "合格", "不合格",
    "通过", "不通过", "优", "良", "中", "差"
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
private const val MIN_DECIMAL_PASTE_SCORE = 50.0
private const val MIN_INT_PASTE_SCORE = 1.0
private const val MAX_PASTE_CREDIT = 30.0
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

/** 判断规范化后的大写等级文本是否代表不及格（用于学分判定）。 */
internal fun isFailGradeText(upperText: String): Boolean =
    FAIL_GRADE_PREFIXES.any { upperText.startsWith(it) } ||
        upperText == "F" ||
        upperText.startsWith("F ")

/** 判断规范化后的大写等级文本是否用于 GPA 归零的失败等级。 */
private fun isGpaFailLevel(upperText: String): Boolean =
    upperText.startsWith("F") ||
        upperText.startsWith("不及格") ||
        upperText.startsWith("不合格") ||
        upperText.startsWith("未通过") ||
        upperText.startsWith("失败")

/** 整串解析百分制成绩（支持任意小数位、可选 "=" 前缀与 "分" 后缀，拒绝局部子串匹配）。 */
internal fun parseGradePercentScore(scoreText: String?): Double? {
    val raw = scoreText?.trim().orEmpty()
    if (raw.isEmpty()) return null
    val match = GRADE_FULL_PERCENT_PATTERN.matchEntire(raw) ?: return null
    val value = match.groupValues[1].toDoubleOrNull() ?: return null
    return value.takeIf { it.isFinite() && it in 0.0..MAX_PERCENT_SCORE }
}

/** 统一验证成绩文本（与仓库层解析口径同源）。 */
internal fun isValidGradeScoreText(text: String): Boolean {
    val raw = text.trim()
    if (raw.isEmpty()) return false
    if (parseGradePercentScore(raw) != null) return true
    val normalized = raw.uppercase()
    return VALID_GRADE_PREFIXES.any { normalized.startsWith(it) }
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
    if (text.isEmpty()) return null
    if (isGpaFailLevel(text)) return 0.0
    if (scale == GpaScale.LINEAR_5) {
        return levelRepresentativeScore(text)?.let { gpaPointFromPercent(it, scale) }
    }
    return mapStandardLevelPoint(text, isScale4 = scale == GpaScale.SCALE_4)
}

private fun mapStandardLevelPoint(text: String, isScale4: Boolean): Double? = when {
    text.startsWith("优秀") || text == "优" || text.startsWith("A") -> if (isScale4) 4.0 else 5.0
    text.startsWith("良好") || text == "良" || text.startsWith("B") -> if (isScale4) 3.7 else 4.0
    text.startsWith("中等") || text == "中" || text.startsWith("C") -> if (isScale4) 2.7 else 3.0
    text.startsWith("及格") || text.startsWith("合格") || text.startsWith("D") -> if (isScale4) 1.5 else 2.0
    text.startsWith("通过") || text.startsWith("不通过") -> null
    else -> null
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

private fun isNumericScoreToken(token: String): Boolean {
    val value = token.toDoubleOrNull() ?: return false
    if (value !in MIN_INT_PASTE_SCORE..MAX_PERCENT_SCORE) return false
    return !token.contains('.') || value >= MIN_DECIMAL_PASTE_SCORE
}

private fun findScoreTokenIndex(tokens: List<String>): Int {
    for (i in tokens.indices.reversed()) {
        val token = tokens[i]
        if (isNumericScoreToken(token) || PASTE_LEVEL_WORDS.any { token.startsWith(it) }) {
            return i
        }
    }
    return -1
}

private fun parseSingleGradeLine(rawLine: String): ParsedGrade? {
    val line = rawLine.replace('\u3000', ' ').replace('|', ' ').trim()
    if (line.isEmpty()) return null
    val tokens = line.split(PASTE_TOKEN_SEPARATOR).filter { it.isNotBlank() }
    if (tokens.size < 2) return null

    val scoreIndex = findScoreTokenIndex(tokens)
    if (scoreIndex <= 0) return null
    val scoreText = tokens[scoreIndex]

    var credit: Double? = null
    var nameEnd = scoreIndex
    for (i in (scoreIndex - 1) downTo 1) {
        val value = tokens[i].toDoubleOrNull() ?: continue
        if (value > 0.0 && value <= MAX_PASTE_CREDIT) {
            credit = value
            nameEnd = i
            break
        }
    }

    val nameParts = tokens.subList(0, nameEnd).filterNot { token ->
        token.toDoubleOrNull() != null || token == "学分" || token == "成绩" || token == "分数"
    }
    val tailCategory = nameParts.lastOrNull()?.takeIf { CourseCategoryLexicon.matches(it) }
    val category = tailCategory
        ?: CourseCategoryLexicon.firstMatch(tokens.subList(nameEnd, scoreIndex))
    val finalNameParts = if (tailCategory != null) nameParts.dropLast(1) else nameParts

    val name = finalNameParts.joinToString(" ").trim()
    if (name.isEmpty()) return null
    return ParsedGrade(
        courseName = name,
        credit = credit,
        scoreText = scoreText,
        category = category?.trim()?.ifBlank { null }
    )
}

/**
 * 粘贴导入的成绩文本解析（顶层纯函数，脱离 Room 可直接单测）。
 */
internal fun parsePastedGradeText(text: String): List<ParsedGrade> =
    text.lineSequence().mapNotNull(::parseSingleGradeLine).toList()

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
