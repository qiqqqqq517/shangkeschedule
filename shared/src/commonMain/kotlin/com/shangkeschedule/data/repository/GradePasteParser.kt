package com.shangkeschedule.data.repository

import com.shangkeschedule.data.model.CourseCategoryLexicon

/** 行内分隔：制表符、逗号、分号、竖线、连续空格、单个空格。 */
private val PASTE_TOKEN_SEPARATOR = Regex("""[\t,，;；]+|\s+""")

/** 等级制成绩词（用于粘贴解析时认出成绩列）。 */
private val PASTE_LEVEL_WORDS = listOf(
    "优秀", "良好", "中等", "及格", "不及格", "合格", "不合格",
    "通过", "不通过", "优", "良", "中", "差"
)

private const val MAX_PERCENT_SCORE = 100.0
private const val MIN_DECIMAL_PASTE_SCORE = 50.0
private const val MIN_INT_PASTE_SCORE = 1.0
private const val MAX_PASTE_CREDIT = 30.0

/**
 * 粘贴导入的成绩文本解析（顶层纯函数，脱离 Room 可直接单测）。
 */
internal fun parsePastedGradeText(text: String): List<ParsedGrade> =
    text.lineSequence().mapNotNull(::parseSingleGradeLine).toList()

private fun parseSingleGradeLine(rawLine: String): ParsedGrade? {
    val tokens = rawLine.replace('\u3000', ' ').replace('|', ' ').trim()
        .split(PASTE_TOKEN_SEPARATOR)
        .filter { it.isNotBlank() }
    val scoreIndex = if (tokens.size >= 2) findScoreTokenIndex(tokens) else -1
    if (scoreIndex <= 0) return null

    val creditMatch = ((scoreIndex - 1) downTo 1)
        .asSequence()
        .mapNotNull { i ->
            val value = tokens[i].toDoubleOrNull()
            if (value != null && value > 0.0 && value <= MAX_PASTE_CREDIT) i to value else null
        }
        .firstOrNull()
    val credit = creditMatch?.second
    val nameEnd = creditMatch?.first ?: scoreIndex

    val nameParts = tokens.subList(0, nameEnd).filterNot { token ->
        token.toDoubleOrNull() != null || token == "学分" || token == "成绩" || token == "分数"
    }
    val tailCategory = nameParts.lastOrNull()?.takeIf { CourseCategoryLexicon.matches(it) }
    val category = tailCategory
        ?: CourseCategoryLexicon.firstMatch(tokens.subList(nameEnd, scoreIndex))
    val name = (if (tailCategory != null) nameParts.dropLast(1) else nameParts).joinToString(" ").trim()
    return name.takeIf { it.isNotEmpty() }?.let {
        ParsedGrade(
            courseName = it,
            credit = credit,
            scoreText = tokens[scoreIndex],
            category = category?.trim()?.ifBlank { null }
        )
    }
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

private fun isNumericScoreToken(token: String): Boolean {
    val value = token.toDoubleOrNull()
    return value != null &&
        value in MIN_INT_PASTE_SCORE..MAX_PERCENT_SCORE &&
        (!token.contains('.') || value >= MIN_DECIMAL_PASTE_SCORE)
}
