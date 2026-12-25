package com.shangkeschedule.data.parser

import okio.BufferedSource
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.openZip
import kotlin.random.Random

/**
 * 轻量 .xlsx（Office Open XML）解析器。
 *
 * 仅依赖 okio：将字节数据落盘为临时文件 → openZip 读取 → 正则提取
 * xl/sharedStrings.xml（共享字符串表）与 xl/worksheets/sheetN.xml（工作表），
 * 还原为二维字符串网格 [row][col] 交给 UniversalScheduleParser.parseExcelGrid 识别课程。
 *
 * 支持：
 * - t="s" 共享字符串 / t="inlineStr" 内联字符串 / t="str" 公式结果 / 数值单元格
 * - 富文本 runs（<si> 内多个 <r><t>）拼接
 * - XML 实体反转义（含 &#10; 换行，保留单元格内换行）
 * - 稀疏行/列（r="A1" 引用定位，缺省时顺序递增）
 * - 多工作表时取第一个 sheetN.xml
 *
 * 旧版二进制 .xls 不在本解析器范围内（需在 Office/WPS 中另存为 .xlsx）。
 */
object ExcelScheduleParser {
    // ========== 预编译正则 ==========
    // 原实现把 Regex 写在函数体/逐行逐格循环里，大 xlsx 会放大成万级重复编译。
    private val RE_SHEET_PATH = Regex("""/xl/worksheets/sheet\d+\.xml$""")
    private val RE_SHEET_NUM = Regex("""sheet(\d+)\.xml$""")
    private val RE_SI = Regex("""<si(?:\s[^>]*)?>(.*?)</si>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val RE_T = Regex("""<t(?:\s[^>]*)?>(.*?)</t>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val RE_SHEET_DATA = Regex("""<sheetData(?:\s[^>]*)?>(.*?)</sheetData>""", setOf(RegexOption.DOT_MATCHES_ALL))
    /** 合并区域声明：`<mergeCell ref="A2:A4"/>`（N14）。 */
    /**
     * 合并区域声明：`<mergeCell ref="A2:A4"/>`（N14）。
     *
     * ⚠️ 必须写 `ref="` 而不是 `\br="`：属性名是 `ref`，`r` 后面紧跟 `e`（都是词字符），
     * 二者之间**没有词边界** ⇒ `\br="` 永远匹配不到。首版即栽在这里（本仓测试夹具实测）。
     */
    private val RE_MERGE_CELL = Regex("""<mergeCell\b[^>]*ref="([A-Z]+)(\d+):([A-Z]+)(\d+)"""")
    private val RE_ROW = Regex("""<row(?:\s[^>]*)?>(.*?)</row>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val RE_ROW_INDEX = Regex("""\br="(\d+)"""")
    private val RE_CELL = Regex("""<c\b([^>]*?)(/>|>(.*?)</c>)""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val RE_CELL_REF = Regex("""\br="([A-Z]+)(\d+)"""")
    /**
     * 单元格类型属性。
     *
     * ⚠️ 字符类**必须含大写**：OOXML 的内联字符串类型是 `t="inlineStr"`（驼峰，含大写 S）。
     * 原实现写作 `[a-z]+`，匹配不上 `inlineStr` ⇒ 解析器里那条 `"inlineStr" -> ...` 分支
     * 是**死代码**：类型读成 null 后落到 `else` 去找 `<v>`，而内联字符串用的是 `<is><t>`，
     * 于是整格读成空串。由本仓 ExcelMergedCellTest 的夹具实测发现（2026-10-08）。
     */
    private val RE_CELL_TYPE = Regex("""\bt="([A-Za-z]+)"""")
    private val RE_V = Regex("""<v(?:\s[^>]*)?>(.*?)</v>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val RE_TRAILING_ZERO = Regex("""^\d+\.0+$""")
    private val RE_HEX_ENTITY = Regex("""&#x([0-9a-fA-F]+);""")
    private val RE_DEC_ENTITY = Regex("""&#(\d+);""")


    //FIX:xlsx 的 r="0"/超大行列引用若不做上限校验，会触发索引越界或一次性分配海量空行导致 OOM
    private const val MAX_SHEET_ROWS = 20_000
    private const val MAX_SHEET_COLS = 1_000

    //FIX:单个内部 XML（sharedStrings.xml / sheetN.xml）解压后超过上限即中止，防 zip 炸弹式 xlsx 占满内存
    private const val MAX_XML_BYTES = 64L * 1024 * 1024
    private const val XML_READ_CHUNK_BYTES = 64L * 1024
    private const val UNICODE_BMP_MAX = 0xFFFF
    private const val UNICODE_MAX_CODE_POINT = 0x10FFFF
    private const val UNICODE_SURROGATE_MIN = 0xD800
    private const val UNICODE_SURROGATE_MAX = 0xDFFF
    private const val UNICODE_SURROGATE_LOW_BASE = 0xDC00
    private const val UNICODE_SUPPLEMENTARY_BASE = 0x10000
    private const val UNICODE_SURROGATE_SHIFT = 10
    private const val UNICODE_SURROGATE_MASK = 0x3FF

    /** ZIP 魔数判断（xlsx 本质是 ZIP 容器） */
    fun isZipBytes(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()

    /**
     * 从 .xlsx 字节中提取二维网格。
     * @param cacheDir 用于临时落盘的缓存目录（okio Path）
     */
    fun extractGrid(bytes: ByteArray, cacheDir: Path): List<List<String>> {
        require(bytes.isNotEmpty()) { "文件内容为空" }
        require(isZipBytes(bytes)) {
            "不是有效的 .xlsx 文件（旧版 .xls 为二进制格式，请先另存为 .xlsx）"
        }

        val fs = FileSystem.SYSTEM
        val tempPath = cacheDir / "xlsx_import_${Random.nextLong(100000, 999999)}.tmp"
        fs.createDirectories(cacheDir)
        fs.write(tempPath) { write(bytes) }
        try {
            val zipFs = fs.openZip(tempPath)
            try {
                val entries = mutableListOf<Path>().also { listAllFiles(zipFs, "/".toPath(), it) }

                val sharedStrings = entries
                    .firstOrNull { it.toString().endsWith("xl/sharedStrings.xml") }
                    ?.let { readSharedStrings(zipFs.read(it) { readUtf8Capped(MAX_XML_BYTES) }) }
                    ?: emptyList()

                val sheetEntry = entries
                    .filter { RE_SHEET_PATH.containsMatchIn(it.toString()) }
                    .minByOrNull { RE_SHEET_NUM.find(it.toString())?.groupValues?.get(1)?.toIntOrNull() ?: 999 }
                requireNotNull(sheetEntry) { "xlsx 中未找到工作表" }

                return parseSheetXml(zipFs.read(sheetEntry) { readUtf8Capped(MAX_XML_BYTES) }, sharedStrings)
            } finally {
                zipFs.close()
            }
        } finally {
            runCatching { fs.delete(tempPath) }
        }
    }

    /**
     * 分块读取内部 XML，并对解压后总长设限。
     * FIX: 原实现直接 readUtf8()，损坏或恶意 xlsx 可用超大条目一次性耗尽内存。
     */
    private fun BufferedSource.readUtf8Capped(maxBytes: Long): String {
        val buffer = okio.Buffer()
        var total = 0L
        while (true) {
            val bytesRead = read(buffer, XML_READ_CHUNK_BYTES)
            if (bytesRead == -1L) break
            total += bytesRead
            if (total > maxBytes) {
                throw IllegalArgumentException("xlsx 内部 XML 过大，已中止解析")
            }
        }
        return buffer.readUtf8()
    }

    // ========== Zip 内部遍历 ==========

    private fun listAllFiles(fs: FileSystem, dir: Path, out: MutableCollection<Path>) {
        val children = runCatching { fs.list(dir) }.getOrDefault(emptyList())
        for (child in children) {
            if (runCatching { fs.metadata(child).isDirectory }.getOrDefault(false)) {
                listAllFiles(fs, child, out)
            } else {
                out.add(child)
            }
        }
    }

    // ========== sharedStrings.xml ==========

    /**
     * 提取共享字符串表。每个 <si> 为一个条目；条目内可能含多个 <r><t> 富文本 run，
     * 全部拼接为单个字符串。空白单元格在结果中保留为 ""（下标对齐 <si> 顺序）。
     */
    private fun readSharedStrings(xml: String): List<String> {
        val result = mutableListOf<String>()
        RE_SI
            .findAll(xml)
            .forEach { siMatch ->
                val inner = siMatch.groupValues[1]
                val sb = StringBuilder()
                RE_T
                    .findAll(inner)
                    .forEach { tMatch -> sb.append(tMatch.groupValues[1]) }
                result.add(unescapeXml(sb.toString()))
            }
        return result
    }

    // ========== sheetN.xml ==========

    private fun parseSheetXml(xml: String, sharedStrings: List<String>): List<List<String>> {
        val sheetData = RE_SHEET_DATA.find(xml)?.groupValues?.get(1) ?: ""
        val grid = mutableListOf<MutableList<String>>()
        var autoRow = 0

        for (rowMatch in RE_ROW.findAll(sheetData)) {
            autoRow++
            parseAndStoreSheetRow(rowMatch, autoRow, sharedStrings, grid)
        }

        // N14：按「合并区域各格取左上格值」回填空格，不覆盖已有值
        applyMergeCells(xml, grid)
        return grid.map { row -> row.toList() }
    }

    private fun parseAndStoreSheetRow(
        rowMatch: MatchResult,
        autoRow: Int,
        sharedStrings: List<String>,
        grid: MutableList<MutableList<String>>
    ) {
        val rowXml = rowMatch.groupValues[1]
        val rowIndex = RE_ROW_INDEX.find(rowMatch.groupValues[0])
            ?.groupValues?.get(1)?.toIntOrNull() ?: autoRow
        if (rowIndex !in 1..MAX_SHEET_ROWS) return

        val cells = parseRowCells(rowXml, sharedStrings)
        ensureRowCapacity(grid, rowIndex)
        if (cells.isNotEmpty()) {
            val width = cells.keys.max() + 1
            grid[rowIndex - 1] = MutableList(width) { c -> cells[c] ?: "" }
        }
    }

    private fun parseRowCells(rowXml: String, sharedStrings: List<String>): Map<Int, String> {
        val cells = mutableMapOf<Int, String>()
        var autoCol = 0
        for (cellMatch in RE_CELL.findAll(rowXml)) {
            autoCol++
            val parsed = parseSingleCell(cellMatch, autoCol, sharedStrings)
            if (parsed != null) {
                cells[parsed.first] = parsed.second
            }
        }
        return cells
    }

    private fun parseSingleCell(
        cellMatch: MatchResult,
        autoCol: Int,
        sharedStrings: List<String>
    ): Pair<Int, String>? {
        val attrs = cellMatch.groupValues[1]
        val inner = cellMatch.groupValues[3]
        val ref = RE_CELL_REF.find(attrs)
        val refCol = ref?.groupValues?.get(1)?.let { columnLettersToIndex(it) }
        // 显式列引用非法时不能退回 autoCol，避免静默错位
        val colIndex = if (ref != null) refCol else autoCol - 1
        return if (colIndex != null && colIndex in 0 until MAX_SHEET_COLS) {
            val type = RE_CELL_TYPE.find(attrs)?.groupValues?.get(1)
            val value = resolveCellValue(type, inner, sharedStrings)
            colIndex to normalizeValue(unescapeXml(value))
        } else {
            null
        }
    }

    private fun resolveCellValue(type: String?, inner: String, sharedStrings: List<String>): String =
        when (type) {
            "s" -> RE_V.find(inner)?.groupValues?.get(1)
                ?.trim()?.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: ""
            "inlineStr" -> RE_T.findAll(inner).joinToString("") { it.groupValues[1] }
            else -> RE_V.find(inner)?.groupValues?.get(1) ?: ""
        }

    private fun isValidMergeBounds(c1: Int, r1: Int, c2: Int, r2: Int): Boolean {
        val colsValid = c1 in 0..c2 && c2 < MAX_SHEET_COLS
        val rowsValid = r1 in 1..r2 && r2 <= MAX_SHEET_ROWS
        return colsValid && rowsValid
    }

    private fun applyMergeCells(xml: String, grid: MutableList<MutableList<String>>) {
        for (m in RE_MERGE_CELL.findAll(xml)) {
            applySingleMergeCell(m, grid)
        }
    }

    private fun applySingleMergeCell(m: MatchResult, grid: MutableList<MutableList<String>>) {
        val c1 = columnLettersToIndex(m.groupValues[1])
        val r1 = m.groupValues[2].toIntOrNull()
        val c2 = columnLettersToIndex(m.groupValues[3])
        val r2 = m.groupValues[4].toIntOrNull()
        if (r1 != null && r2 != null && isValidMergeBounds(c1, r1, c2, r2)) {
            val anchor = grid.getOrNull(r1 - 1)?.getOrNull(c1)
            if (!anchor.isNullOrEmpty()) {
                fillMergedRegion(grid, r1, r2, c1, c2, anchor)
            }
        }
    }

    private fun fillMergedRegion(
        grid: MutableList<MutableList<String>>,
        r1: Int,
        r2: Int,
        c1: Int,
        c2: Int,
        anchor: String
    ) {
        for (r in r1..r2) {
            ensureRowCapacity(grid, r)
            val rowList = grid[r - 1]
            while (rowList.size <= c2) rowList.add("")
            for (c in c1..c2) {
                if (rowList[c].isEmpty()) rowList[c] = anchor
            }
        }
    }

    private fun ensureRowCapacity(grid: MutableList<MutableList<String>>, rowIndex: Int) {
        while (grid.size < rowIndex) grid.add(mutableListOf())
    }

    // ========== 工具 ==========

    private fun columnLettersToIndex(letters: String): Int {
        if (letters.length > 4) return -1
        var index = 0
        for (c in letters.uppercase()) {
            index = index * 26 + (c - 'A' + 1)
        }
        return index - 1
    }

    /** 数值清洗："1.0" → "1"，"3.5" 保持，其余原样 */
    private fun normalizeValue(v: String): String {
        val t = v.trim()
        return if (RE_TRAILING_ZERO.matches(t)) t.substringBefore('.') else t
    }

    private fun decodeXmlCodePoint(cp: Int): String? = when {
        cp <= 0 || cp > UNICODE_MAX_CODE_POINT || cp in UNICODE_SURROGATE_MIN..UNICODE_SURROGATE_MAX -> null
        cp <= UNICODE_BMP_MAX -> cp.toChar().toString()
        else -> {
            val offset = cp - UNICODE_SUPPLEMENTARY_BASE
            val high = (UNICODE_SURROGATE_MIN + (offset ushr UNICODE_SURROGATE_SHIFT)).toChar()
            val low = (UNICODE_SURROGATE_LOW_BASE + (offset and UNICODE_SURROGATE_MASK)).toChar()
            charArrayOf(high, low).concatToString()
        }
    }

    private fun unescapeXml(s: String): String {
        if (!s.contains('&')) return s
        var out = s
        // 数字实体（含 &#10; 换行及补充平面 Unicode 代理对还原）
        RE_HEX_ENTITY.findAll(out).toList().forEach { m ->
            m.groupValues[1].toIntOrNull(16)?.let(::decodeXmlCodePoint)?.let { out = out.replace(m.value, it) }
        }
        RE_DEC_ENTITY.findAll(out).toList().forEach { m ->
            m.groupValues[1].toIntOrNull()?.let(::decodeXmlCodePoint)?.let { out = out.replace(m.value, it) }
        }
        return out
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
    }
}
