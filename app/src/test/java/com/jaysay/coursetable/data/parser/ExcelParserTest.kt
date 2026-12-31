package com.jaysay.coursetable.data.parser

import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test
import org.apache.poi.hssf.usermodel.HSSFWorkbook
import org.apache.poi.ss.usermodel.Row
import org.apache.poi.ss.usermodel.Sheet
import org.apache.poi.ss.usermodel.Workbook
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ExcelParserTest {
    @Test
    fun parsesSyntheticXlsxWithoutExternalFiles() {
        val bytes = createSyntheticWorkbook(XSSFWorkbook())
        val result = ByteArrayInputStream(bytes).use(ExcelParser::parse)

        assertTrue("No valid courses; errors=${result.errors}", result.courses.isNotEmpty())
        assertTrue("Unexpected row errors: ${result.errors}", result.errors.isEmpty())
        val course = result.courses.single()
        assertTrue(course.courseId == "DEMO-001")
        assertTrue(course.courseName == "示例课程")
        assertTrue(course.teacher == "示例教师")
        assertTrue(course.classroom == "示例教室")
        assertTrue(course.weeks == listOf(1, 2, 3, 4))
    }

    @Test
    fun parsesLegacyXlsWorkbook() {
        val bytes = createSyntheticWorkbook(HSSFWorkbook())
        val result = ByteArrayInputStream(bytes).use(ExcelParser::parse)

        assertTrue("Unexpected errors: ${result.errors}", result.errors.isEmpty())
        assertEquals(1, result.courses.size)
    }

    @Test
    fun parsesOneThousandSyntheticRows() {
        val bytes = createSyntheticWorkbook(XSSFWorkbook(), rowCount = 1_000)

        val result = ByteArrayInputStream(bytes).use(ExcelParser::parse)

        assertTrue("Unexpected row errors: ${result.errors}", result.errors.isEmpty())
        assertEquals(1_000, result.courses.size)
        assertEquals("DEMO-1000", result.courses.last().courseId)
    }

    @Test
    fun formatsIntegerPeriodsFromNumericCells() {
        val bytes = XSSFWorkbook().use { workbook ->
            val sheet = workbook.createSheet("数值节次")
            writeHeaders(sheet.createRow(0))
            val row = sheet.createRow(1)
            row.createCell(0).setCellValue("NUM-001")
            row.createCell(1).setCellValue("数值课程")
            row.createCell(2).setCellValue("星期三")
            row.createCell(3).setCellValue(3.0)
            row.createCell(4).setCellValue(5.0)
            row.createCell(5).setCellValue("1-4周")
            workbook.toBytes()
        }

        val result = ByteArrayInputStream(bytes).use(ExcelParser::parse)

        assertTrue("Unexpected row errors: ${result.errors}", result.errors.isEmpty())
        val course = result.courses.single()
        // 整数不能被读成 "3.0"（节次解析取数字位，"3.0" 会变成 30）。
        assertEquals(3, course.startPeriod)
        assertEquals(5, course.endPeriod)
    }

    @Test
    fun usesCachedFormulaValues() {
        val bytes = XSSFWorkbook().use { workbook ->
            val sheet = workbook.createSheet("公式课程")
            writeHeaders(sheet.createRow(0))
            val row = sheet.createRow(1)
            row.createCell(0).setCellValue("F-001")
            val nameCell = row.createCell(1)
            nameCell.setCellFormula("\"公式课程\"")
            row.createCell(2).setCellValue("星期五")
            val startCell = row.createCell(3)
            startCell.setCellFormula("1+2")
            val endCell = row.createCell(4)
            endCell.setCellFormula("2+2")
            row.createCell(5).setCellValue("1-2周")
            val evaluator = workbook.creationHelper.createFormulaEvaluator()
            listOf(nameCell, startCell, endCell).forEach(evaluator::evaluateFormulaCell)
            workbook.toBytes()
        }

        val result = ByteArrayInputStream(bytes).use(ExcelParser::parse)

        assertTrue("Unexpected row errors: ${result.errors}", result.errors.isEmpty())
        val course = result.courses.single()
        assertEquals("公式课程", course.courseName)
        assertEquals(3, course.startPeriod)
        assertEquals(4, course.endPeriod)
    }

    @Test
    fun reportsCorruptZipWithActionableMessage() {
        val bytes = byteArrayOf(
            'P'.code.toByte(), 'K'.code.toByte(), 3, 4, 0, 0, 0, 0
        )

        val result = ByteArrayInputStream(bytes).use(ExcelParser::parse)

        assertEquals(listOf("文件解析失败：不是有效的 xlsx 文件"), result.errors)
        assertTrue(result.courses.isEmpty())
    }

    @Test
    fun expandsMergedCellValuesForHeaderLayouts() {
        val bytes = XSSFWorkbook().use { workbook ->
            val sheet = workbook.createSheet("合并表头")
            sheet.createRow(0).createCell(0).setCellValue("合并标题")
            sheet.addMergedRegion(org.apache.poi.ss.util.CellRangeAddress(0, 0, 0, 1))
            workbook.toBytes()
        }

        val grid = MinimalXlsxReader.read(bytes.inputStream())

        assertEquals("合并标题", grid.row(0)?.get(0))
        assertEquals("合并标题", grid.row(0)?.get(1))
    }

    @Test
    fun skipsHiddenFirstSheetAndReadsFirstVisibleSheet() {
        val bytes = XSSFWorkbook().use { workbook ->
            workbook.createSheet("隐藏说明").createRow(0).createCell(0).setCellValue("说明")
            val visible = workbook.createSheet("正式课表")
            visible.createRow(0).createCell(0).setCellValue("正式数据")
            workbook.setSheetHidden(0, true)
            workbook.toBytes()
        }

        val grid = MinimalXlsxReader.read(bytes.inputStream())

        assertEquals("正式数据", grid.row(0)?.get(0))
    }

    @Test
    fun formats1904DateSystemCorrectly() {
        val original = XSSFWorkbook().use { workbook ->
            val sheet = workbook.createSheet("1904日期")
            val style = workbook.createCellStyle().apply { dataFormat = 14 }
            sheet.createRow(0).createCell(0).apply {
                setCellValue(1.0)
                cellStyle = style
            }
            workbook.toBytes()
        }
        val bytes = replaceZipEntry(original, "xl/workbook.xml") { xml ->
            xml.replace(Regex("date1904=\"[^\"]*\""), "date1904=\"1\"")
        }

        val grid = MinimalXlsxReader.read(bytes.inputStream())

        assertEquals("1904/1/2", grid.row(0)?.get(0))
    }

    private fun writeHeaders(headerRow: Row) {
        val headers = listOf(
            "课程代码",
            "课程名称",
            "星期",
            "起始节次",
            "终止节次",
            "教学周",
            "教师",
            "教室"
        )
        headers.forEachIndexed { index, value -> headerRow.createCell(index).setCellValue(value) }
    }

    private fun createSyntheticWorkbook(workbook: Workbook, rowCount: Int = 1): ByteArray = workbook.use {
        val sheet = it.createSheet("示例课表")
        sheet.createRow(0).createCell(0).setCellValue("完全虚构的自动化测试数据")
        writeHeaders(sheet.createRow(2))

        repeat(rowCount) { rowIndex ->
            val number = rowIndex + 1
            val suffix = if (rowCount == 1) "" else number.toString()
            val dataRow = sheet.createRow(3 + rowIndex)
            listOf(
                "DEMO-${number.toString().padStart(3, '0')}",
                "示例课程$suffix",
                "星期${listOf("一", "二", "三", "四", "五", "六", "日")[rowIndex % 7]}",
                "${rowIndex % 10 + 1}",
                "${rowIndex % 10 + 1}",
                "1-4周",
                "示例教师",
                "示例教室$suffix"
            ).forEachIndexed { index, value -> dataRow.createCell(index).setCellValue(value) }
        }

        it.toBytes()
    }

    private fun Workbook.toBytes(): ByteArray = ByteArrayOutputStream().use { output ->
        write(output)
        output.toByteArray()
    }

    private fun replaceZipEntry(
        source: ByteArray,
        name: String,
        transform: (String) -> String
    ): ByteArray = ByteArrayOutputStream().use { output ->
        ZipInputStream(source.inputStream()).use { input ->
            ZipOutputStream(output).use { zip ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val data = input.readBytes()
                    zip.putNextEntry(ZipEntry(entry.name))
                    if (entry.name == name) {
                        zip.write(transform(data.toString(Charsets.UTF_8)).toByteArray(Charsets.UTF_8))
                    } else {
                        zip.write(data)
                    }
                    zip.closeEntry()
                }
            }
        }
        output.toByteArray()
    }

    @Test fun rejectsUnsafeMarkupAndExtremeNumericExpansionBeforeMaterializing() {
        val original = XSSFWorkbook().use { wb ->
            wb.createSheet().createRow(0).createCell(0).setCellValue(123.0)
            wb.toBytes()
        }
        for (value in listOf("1E100000", "1E-100000")) {
            val bytes = replaceZipEntry(original, "xl/worksheets/sheet1.xml") { it.replace("123.0", value) }
            org.junit.Assert.assertThrows(MinimalXlsxReader.InvalidXlsxException::class.java) {
                MinimalXlsxReader.read(bytes.inputStream())
            }
        }
        val dtd = replaceZipEntry(original, "xl/workbook.xml") { it.replace("<workbook ", "<!DOCTYPE workbook><workbook ") }
        org.junit.Assert.assertThrows(MinimalXlsxReader.InvalidXlsxException::class.java) {
            MinimalXlsxReader.read(dtd.inputStream())
        }
    }

    @Test fun sheetPickerOffersOnlyVisibleWorksheetsAndChecksSelectedName() {
        for (workbook in listOf<org.apache.poi.ss.usermodel.Workbook>(HSSFWorkbook(), XSSFWorkbook())) {
            val bytes = workbook.use { book ->
                book.createSheet("A").createRow(0).createCell(0).setCellValue("说明")
                book.createSheet("hidden")
                book.setSheetHidden(1, true)
                val sheet = book.createSheet("B")
                writeHeaders(sheet.createRow(0))
                listOf("X", "物理", "周二", "1", "2", "1-8周").forEachIndexed { i, value ->
                    (sheet.getRow(1) ?: sheet.createRow(1)).createCell(i).setCellValue(value)
                }
                java.io.ByteArrayOutputStream().also(book::write).toByteArray()
            }
            assertEquals(listOf("A", "B"), ExcelParser.readSheet(bytes.inputStream(), prompt = true).sheetChoices)
            assertEquals("物理", ExcelParser.readSheet(bytes.inputStream(), "B").courses.single().courseName)
            assertTrue(ExcelParser.readSheet(bytes.inputStream(), "missing").courses.isEmpty())
        }
    }

    @Test fun nativeMatrixRecognitionAcrossBothReaders() {
        org.junit.Assume.assumeTrue(java.lang.Boolean.getBoolean("testOfflineGrid"))
        for (workbook in listOf<org.apache.poi.ss.usermodel.Workbook>(HSSFWorkbook(), XSSFWorkbook())) {
            val bytes = workbook.use { book ->
                val sheet = book.createSheet("Grid")
                val head = sheet.createRow(0)
                head.createCell(1).setCellValue("星期一")
                head.createCell(2).setCellValue("周二")
                val first = sheet.createRow(1)
                first.createCell(0).setCellValue("第1节")
                sheet.createRow(2).createCell(0).setCellValue("第2节")
                first.createCell(1).setCellValue("课程：数学\n任课教师：王老师\n教室：A101\n1-6周(单)")
                first.createCell(2).setCellValue("周次缺失")
                sheet.addMergedRegion(org.apache.poi.ss.util.CellRangeAddress(1,2,1,1))
                java.io.ByteArrayOutputStream().also(book::write).toByteArray()
            }
            val result = ExcelParser.parse(bytes.inputStream())
            assertEquals(result.errors.toString(), 1, result.courses.size)
            val course = result.courses.single()
            assertEquals("数学", course.courseName)
            assertEquals("王老师", course.teacher)
            assertEquals("A101", course.classroom)
            assertEquals(listOf(1,3,5), course.weeks)
            assertEquals(1, course.startPeriod)
            assertEquals(2, course.endPeriod)
            assertEquals(listOf("R2C2"), result.sources)
            assertTrue(result.errors.single().contains("R2C3"))
        }
    }

    @Test fun legacyXlsStillRecalculatesStaleFormulaCells() {
        val bytes = HSSFWorkbook().use { wb ->
            val sheet = wb.createSheet("手动公式")
            writeHeaders(sheet.createRow(0))
            val row = sheet.createRow(1)
            listOf("C001","示例课","周一","1","2","1-5周").forEachIndexed { i, value ->
                row.createCell(i).setCellValue(value)
            }
            val input = row.createCell(8).apply { setCellValue(1.0) }
            val end = row.getCell(4).apply { setCellFormula("I2+1") }
            wb.creationHelper.createFormulaEvaluator().evaluateFormulaCell(end)
            input.setCellValue(3.0)
            java.io.ByteArrayOutputStream().also(wb::write).toByteArray()
        }
        assertEquals(4, ExcelParser.parse(bytes.inputStream()).courses.single().endPeriod)
    }

    @Test fun invalidExplicitCellAddressCannotSilentlySlideIntoARequiredColumn() {
        val original = createSyntheticWorkbook(XSSFWorkbook())
        val malformed = replaceZipEntry(original, "xl/worksheets/sheet1.xml") {
            it.replace("r=\"B4\"", "r=\"XFE4\"")
        }
        val result = ExcelParser.parse(malformed.inputStream())
        assertTrue(result.courses.isEmpty())
        assertTrue(result.errors.isNotEmpty())
    }
}
