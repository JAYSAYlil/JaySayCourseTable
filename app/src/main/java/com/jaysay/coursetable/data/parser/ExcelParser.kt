package com.jaysay.coursetable.data.parser

import android.content.Context
import android.net.Uri
import com.jaysay.coursetable.data.model.Course
import com.jaysay.coursetable.util.TimeUtils
import java.io.FilterInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.PushbackInputStream
import java.util.zip.ZipException
import org.xml.sax.SAXException

internal class ChooseSheet(val names: List<String>) : Exception()
internal class SheetSelection(private val name: String? = null, private val prompt: Boolean = false) {
    fun index(names: List<String>): Int {
        if (name != null) return names.indexOf(name).also { require(it >= 0) { "找不到所选工作表" } }
        if (prompt && names.size > 1) throw ChooseSheet(names)
        return 0
    }
}

object ExcelParser {
    private val requiredColumns = listOf("课程号", "课程名", "上课星期", "开始节次", "结束节次", "上课周次")
    private val headerAliases = mapOf(
        "课程编号" to "课程号", "课程代码" to "课程号",
        "课程名称" to "课程名",
        "星期" to "上课星期", "上课日期" to "上课星期",
        "起始节次" to "开始节次", "开始小节" to "开始节次",
        "终止节次" to "结束节次", "结束小节" to "结束节次",
        "周次" to "上课周次", "教学周" to "上课周次",
        "教师" to "上课教师", "任课教师" to "上课教师",
        "教室" to "教室名称", "上课教室" to "教室名称"
    )

    data class ParseResult(
        val courses: List<Course>,
        val errors: List<String>,
        val sources: List<String> = emptyList(),
        val sheetChoices: List<String> = emptyList()
    )

    fun parse(context: Context, uri: Uri, sheetName: String? = null, prompt: Boolean = false): ParseResult {
        return try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return ParseResult(emptyList(), listOf("无法打开文件，请重新选择或检查文件权限"))
            // 与备份导入对齐设置大小护栏，避免超大文件导致 OOM。
            BoundedInputStream(stream, MAX_FILE_BYTES).use { parseInternal(it, SheetSelection(sheetName, prompt)) }
        } catch (error: SecurityException) {
            ParseResult(emptyList(), listOf("无法读取文件，请重新授予文件访问权限"))
        } catch (error: Exception) {
            ParseResult(emptyList(), listOf(userFacingError(error)))
        }
    }

    /** 独立于 Android Uri 的入口，便于自动化测试真实 Excel。 */
    fun parse(inputStream: InputStream): ParseResult = readSheet(inputStream)

    internal fun readSheet(inputStream: InputStream, sheetName: String? = null, prompt: Boolean = false): ParseResult {
        return parseInternal(BoundedInputStream(inputStream, MAX_FILE_BYTES), SheetSelection(sheetName, prompt))
    }

    private fun parseInternal(input: InputStream, select: SheetSelection): ParseResult {
        return try {
            val pushback = PushbackInputStream(input, 8)
            val header = ByteArray(8)
            var read = 0
            while (read < 8) {
                val n = pushback.read(header, read, 8 - read)
                if (n < 0) break
                read += n
            }
            val isZip = read >= 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()
            val ole2Magic = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte())
            val isOle2 = read >= 4 && header.copyOfRange(0, 4).contentEquals(ole2Magic)
            if (read in 1..3 || (read >= 4 && !isZip && !isOle2)) {
                // 既不是 zip（xlsx）也不是 OLE2（xls）的容器一律拒绝。
                return ParseResult(emptyList(), listOf("文件解析失败：不是有效的 Excel 文件"))
            }
            if (read > 0) pushback.unread(header, 0, read)
            parseGrid(
                if (isOle2) {
                    // 学校教务系统常导出旧版 .xls：命中 OLE2 魔数后交给 POI-core 读取。
                    LegacyXlsReader.read(pushback, select = select)
                } else {
                    MinimalXlsxReader.read(pushback, GridBudget(), select)
                }
            )
        } catch (choice: ChooseSheet) {
            ParseResult(emptyList(), emptyList(), sheetChoices = choice.names)
        } catch (error: BoundedInputStream.FileTooLargeException) {
            ParseResult(emptyList(), listOf("文件超过 $MAX_FILE_MB MB，未读取"))
        } catch (error: MinimalXlsxReader.InvalidXlsxException) {
            ParseResult(emptyList(), listOf(error.message ?: "文件解析失败"))
        } catch (error: ZipException) {
            ParseResult(emptyList(), listOf("文件解析失败：Excel 压缩包损坏或不完整"))
        } catch (error: SAXException) {
            ParseResult(emptyList(), listOf("文件解析失败：Excel XML 结构损坏"))
        } catch (error: EOFException) {
            ParseResult(emptyList(), listOf("文件解析失败：文件内容不完整"))
        } catch (error: SecurityException) {
            ParseResult(emptyList(), listOf("无法读取文件，请重新授予文件访问权限"))
        } catch (error: Exception) {
            ParseResult(emptyList(), listOf(userFacingError(error)))
        }
    }

    /** 将底层 XML/ZIP/文件异常收敛为可操作且不泄露本地路径的提示。 */
    private fun userFacingError(error: Exception): String = when (error) {
        is ZipException -> "文件解析失败：Excel 压缩包损坏或不完整"
        is SAXException -> "文件解析失败：Excel XML 结构损坏"
        is EOFException -> "文件解析失败：文件内容不完整"
        is SecurityException -> "无法读取文件，请重新授予文件访问权限"
        else -> "文件解析失败：${error.message ?: error.javaClass.simpleName}"
    }

    private fun parseGrid(grid: MinimalXlsxReader.SheetGrid): ParseResult {
        val header = findHeader(grid)
            ?: return OfflineGrid.detect(grid) ?: ParseResult(emptyList(), listOf("前 10 行中未找到课表表头"))
        val missing = requiredColumns.filterNot(header.columns::containsKey)
        if (missing.isNotEmpty()) {
            return ParseResult(emptyList(), missing.map { "缺少必要列：$it" })
        }

        val courses = mutableListOf<Course>()
        val errors = mutableListOf<String>()
        val lastRow = minOf(grid.lastRowNum, MAX_ROWS + header.rowIndex)
        for (rowIndex in (header.rowIndex + 1)..lastRow) {
            val row = grid.row(rowIndex) ?: continue
            if (row.isEmpty()) continue
            parseRow(row, header.columns)
                .onSuccess { course -> if (course != null) courses.add(course) }
                .onFailure { error ->
                    if (errors.size < MAX_REPORTED_ERRORS) {
                        errors.add("第${rowIndex + 1}行：${error.message ?: "格式不正确"}")
                    }
                }
        }
        if (grid.lastRowNum > lastRow) errors.add("文件超过 $MAX_ROWS 行，超出部分未读取")
        return ParseResult(courses.distinctBy { it.uniqueKey }, errors)
    }

    /**
     * 限制总读取字节数的流：超出上限立即抛错，避免把整本超大工作簿读进内存后才失败。
     */
    private class BoundedInputStream(
        input: InputStream,
        private val maxBytes: Int
    ) : FilterInputStream(input) {
        private var count = 0

        class FileTooLargeException : IOException()

        override fun read(): Int {
            val value = super.read()
            if (value >= 0 && ++count > maxBytes) throw FileTooLargeException()
            return value
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) {
                count += n
                if (count > maxBytes) throw FileTooLargeException()
            }
            return n
        }
    }

    private data class Header(val rowIndex: Int, val columns: Map<String, Int>)

    private fun findHeader(grid: MinimalXlsxReader.SheetGrid): Header? {
        var best: Header? = null
        var bestMatches = 0
        for (rowIndex in 0..minOf(grid.lastRowNum, 9)) {
            val row = grid.row(rowIndex) ?: continue
            val columns = mutableMapOf<String, Int>()
            row.forEach { (columnIndex, raw) ->
                val canonical = canonicalHeader(raw)
                if (canonical.isNotEmpty()) columns.putIfAbsent(canonical, columnIndex)
            }
            val matches = requiredColumns.count(columns::containsKey)
            if (matches > bestMatches) {
                best = Header(rowIndex, columns)
                bestMatches = matches
            }
            if (matches == requiredColumns.size) return Header(rowIndex, columns)
        }
        return best?.takeIf { bestMatches >= 3 }
    }

    private fun parseRow(
        row: Map<Int, String>,
        columns: Map<String, Int>
    ): Result<Course?> = runCatching {
        fun value(key: String): String = columns[key]?.let(row::get)?.trim().orEmpty()

        val courseId = value("课程号")
        val courseName = value("课程名")
        if (courseId.isBlank() && courseName.isBlank()) return@runCatching null
        require(courseId.isNotBlank()) { "课程号为空" }
        require(courseName.isNotBlank()) { "课程名为空" }

        val day = TimeUtils.parseDayOfWeekOrNull(value("上课星期"))
            ?: error("无法识别上课星期“${value("上课星期")}”")
        val start = TimeUtils.parsePeriodOrNull(value("开始节次"))
            ?: error("无法识别开始节次“${value("开始节次")}”")
        val end = TimeUtils.parsePeriodOrNull(value("结束节次"))
            ?: error("无法识别结束节次“${value("结束节次")}”")
        require(end >= start) { "结束节次不能早于开始节次" }
        require(end <= MAX_PERIOD) { "节次不能超过 $MAX_PERIOD" }

        val weekText = value("上课周次")
        val weeks = TimeUtils.parseWeeks(weekText)
        require(weeks.isNotEmpty()) { "无法识别上课周次“$weekText”" }
        require(weeks.all { it in 1..MAX_WEEK }) { "周次必须在 1-$MAX_WEEK 之间" }

        Course(
            courseId = courseId,
            courseName = courseName,
            classNumber = value("课序号"),
            department = value("开课单位"),
            credits = value("学分").toFloatOrNull()?.takeIf { it.isFinite() } ?: 0f,
            weeks = weeks,
            dayOfWeek = day,
            startPeriod = start,
            endPeriod = end,
            teacher = value("上课教师"),
            classroom = value("教室名称"),
            courseType = value("课程性质"),
            courseCategory = value("课程类别"),
            isOnline = value("是否线上教学").let { it == "是" || it.equals("true", true) },
            assessmentMethod = value("重修重考")
        )
    }

    private val WHITESPACE_PATTERN = Regex("\\s+")

    private fun canonicalHeader(value: String): String {
        val normalized = value.replace("\uFEFF", "").replace(WHITESPACE_PATTERN, "").trim()
        return headerAliases[normalized] ?: normalized
    }

    private const val MAX_ROWS = 5_000
    private const val MAX_REPORTED_ERRORS = 20
    private const val MAX_WEEK = 30
    private const val MAX_PERIOD = 30
    private const val MAX_FILE_MB = 20
    private const val MAX_FILE_BYTES = MAX_FILE_MB * 1024 * 1024
}
