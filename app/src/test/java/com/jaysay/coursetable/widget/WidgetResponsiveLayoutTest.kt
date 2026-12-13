package com.jaysay.coursetable.widget

import com.jaysay.coursetable.data.model.Course
import com.jaysay.coursetable.data.model.ScheduleDateException
import com.jaysay.coursetable.data.model.ScheduleExceptionType
import com.jaysay.coursetable.data.repository.TableData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.time.LocalDate
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.ceil

class WidgetResponsiveLayoutTest {

    @Test
    fun providerMetadataAllowsBidirectionalResizeAndSafeDefaultSpan() {
        val xmlFiles = listOf(
            resolveResFile("xml/course_widget_info.xml"),
            resolveResFile("xml/course_widget_info_frosted.xml")
        )
        xmlFiles.forEach { file ->
            val root = parseXml(file)
            assertEquals("180dp", root.getAttribute("android:minWidth"))
            assertEquals("110dp", root.getAttribute("android:minHeight"))
            assertEquals("110dp", root.getAttribute("android:minResizeWidth"))
            assertEquals("56dp", root.getAttribute("android:minResizeHeight"))
            assertEquals("3", root.getAttribute("android:targetCellWidth"))
            assertEquals("2", root.getAttribute("android:targetCellHeight"))
            assertEquals("horizontal|vertical", root.getAttribute("android:resizeMode"))
            assertFalse(
                "${file.name} 不应限制 maxResizeWidth",
                root.hasAttribute("android:maxResizeWidth")
            )
            assertFalse(
                "${file.name} 不应限制 maxResizeHeight",
                root.hasAttribute("android:maxResizeHeight")
            )
        }
    }

    @Test
    fun providerDimensionsWorkAcrossAllMainstreamOemGrids() {
        val minWidthDp = 180
        val minHeightDp = 110
        val minResizeWidthDp = 110
        val minResizeHeightDp = 56

        data class GridSpec(val cols: Int, val rows: Int)
        val grids = listOf(
            GridSpec(3, 5), GridSpec(3, 6),
            GridSpec(4, 5), GridSpec(4, 6), GridSpec(4, 7),
            GridSpec(5, 5), GridSpec(5, 6), GridSpec(5, 7),
            GridSpec(6, 7)
        )
        val screenConfigs = listOf(
            320f to 540f,
            360f to 620f,
            411f to 700f
        )

        for ((screenWidthDp, workspaceHeightDp) in screenConfigs) {
            val usableWidthDp = screenWidthDp - 16f
            for (grid in grids) {
                val cellWidth = usableWidthDp / grid.cols
                val cellHeight = workspaceHeightDp / grid.rows

                // 默认最小宽度不超过 3 列宽与整个桌面宽度
                assertTrue(
                    "屏宽 $screenWidthDp ${grid.cols}×${grid.rows} 默认宽应可放置",
                    minWidthDp <= usableWidthDp
                )
                // 默认最小高度在单格不足 110dp 的高密度桌面上（如 4×7 / 5×7 / 360dp 6 行）必须占 >= 2 行；
                // 即便单格自身已 >= 110dp（如大屏 3×6），默认分配高度也必须 >= minHeightDp。
                val defaultRowSpan = ceil(minHeightDp / cellHeight).toInt().coerceAtLeast(1)
                val defaultAllocatedHeight = defaultRowSpan * cellHeight
                assertTrue(
                    "屏宽 $screenWidthDp ${grid.cols}×${grid.rows} 默认分配高度应 >= ${minHeightDp}dp，实际 $defaultAllocatedHeight",
                    defaultAllocatedHeight >= minHeightDp
                )
                if (grid.rows >= 7 || cellHeight < minHeightDp) {
                    assertTrue(
                        "屏宽 $screenWidthDp ${grid.cols}×${grid.rows} (cellH=$cellHeight) 默认占行应 >= 2，实际 $defaultRowSpan",
                        defaultRowSpan >= 2
                    )
                }
                // 默认高度不超过 2 行高标准阈值（在常规屏幕上占 2 行）
                assertTrue(
                    "屏宽 $screenWidthDp ${grid.cols}×${grid.rows} (cellH=$cellHeight) 2 行应能容纳 minHeight",
                    minHeightDp <= cellHeight * 2f + 1f
                )
                // 手动缩放：常规屏宽下的网格最小可缩至 2 列 × 1 行（320dp 窄屏无 6 列桌面，若出现则 3 列 152dp 仍可缩）
                if (grid.cols <= 5 || screenWidthDp >= 360f) {
                    assertTrue(
                        "最小调整宽度应允许缩至 2 列 (${grid.cols}×${grid.rows}, screen=$screenWidthDp, cellW=$cellWidth)",
                        minResizeWidthDp <= cellWidth * 2f + 1f
                    )
                }
                assertTrue(
                    "最小调整高度应允许缩至 1 行 (${grid.cols}×${grid.rows}, cellH=$cellHeight)",
                    minResizeHeightDp <= cellHeight + 1f
                )
            }
        }
    }

    @Test
    fun solidAndFrostedLayoutsShareIdenticalStructureAndIds() {
        val solidMain = parseXml(resolveResFile("layout/widget_course_content.xml"))
        val frostedMain = parseXml(resolveResFile("layout/widget_course_frosted_content.xml"))
        assertEquals(collectIds(solidMain), collectIds(frostedMain))
        listOf(solidMain, frostedMain).forEach { root ->
            assertEquals("LinearLayout", root.tagName)
            assertEquals("LinearLayout", findById(root, "widget_today_column")?.tagName)
            assertEquals("LinearLayout", findById(root, "widget_tomorrow_column")?.tagName)
        }

        val solidItem = parseXml(resolveResFile("layout/widget_course_item_content.xml"))
        val frostedItem = parseXml(resolveResFile("layout/widget_course_item_frosted_content.xml"))
        assertEquals(collectIds(solidItem), collectIds(frostedItem))
        listOf(solidItem, frostedItem).forEach { root ->
            listOf(
                "widget_item_time",
                "widget_item_course_name",
                "widget_item_classroom",
                "widget_item_teacher"
            ).forEach { id ->
                assertEquals(
                    "$id 必须声明 ellipsize=end",
                    "end",
                    findById(root, id)?.getAttribute("android:ellipsize")
                )
            }
        }
    }

    @Test
    fun optionsResolverHandlesAospOemAndEmptyBundles() {
        // AOSP 竖屏：真实高度在 MAX_HEIGHT，MIN_HEIGHT 是横屏高度
        assertEquals(
            340 to 168,
            WidgetSizeResolver.resolveDimensionsDp(
                minWidthDp = 340,
                maxWidthDp = 580,
                minHeightDp = 92,
                maxHeightDp = 168,
                isLandscape = false
            )
        )
        assertEquals(
            WidgetWidthMode.EXPANDED to WidgetHeightMode.MEDIUM,
            WidgetSizeResolver.resolveModes(340, 580, 92, 168, isLandscape = false)
        )

        // AOSP 横屏：宽在 MAX_WIDTH，高在 MIN_HEIGHT
        assertEquals(
            580 to 92,
            WidgetSizeResolver.resolveDimensionsDp(340, 580, 92, 168, isLandscape = true)
        )
        assertEquals(
            WidgetWidthMode.EXPANDED to WidgetHeightMode.COMPACT,
            WidgetSizeResolver.resolveModes(340, 580, 92, 168, isLandscape = true)
        )

        // 国产桌面只填 MIN_*，MAX_* 为 0（复现用户截图 4×1 高度 72dp）
        assertEquals(
            348 to 72,
            WidgetSizeResolver.resolveDimensionsDp(348, 0, 72, 0, isLandscape = false)
        )
        assertEquals(
            WidgetWidthMode.EXPANDED to WidgetHeightMode.COMPACT,
            WidgetSizeResolver.resolveModes(348, 0, 72, 0, isLandscape = false)
        )

        // 横屏但 MAX_WIDTH=0 兜底
        assertEquals(
            240 to 80,
            WidgetSizeResolver.resolveDimensionsDp(240, 0, 80, 0, isLandscape = true)
        )

        // 首次添加全 0 空 Bundle：回退到紧凑宽 + 舒展高
        assertEquals(
            WidgetWidthMode.COMPACT.referenceWidthDp to WidgetHeightMode.EXPANDED.referenceHeightDp,
            WidgetSizeResolver.resolveDimensionsDp(0, 0, 0, 0, isLandscape = false)
        )
        assertEquals(
            WidgetWidthMode.COMPACT to WidgetHeightMode.EXPANDED,
            WidgetSizeResolver.resolveModes(0, 0, 0, 0, isLandscape = false)
        )
    }

    @Test
    fun cartesianSizeFGridMatchesEveryWidthAndHeightWithoutCrossAxisMisrouting() {
        val widths = ((60..800 step 10).toList() + listOf(109, 110, 180, 219, 220, 269, 270, 350, 360)).distinct()
        val heights = ((50..700 step 10).toList() + listOf(56, 72, 114, 115, 148, 174, 175, 190, 230)).distinct()

        for (w in widths) {
            for (h in heights) {
                val expected = WidgetWidthMode.fromMinWidth(w) to WidgetHeightMode.fromHeight(h)
                val actual = WidgetSizeResolver.matchCartesianBreakpoint(w.toFloat(), h.toFloat())
                assertEquals("尺寸 ${w}x${h}dp 断点匹配错误", expected, actual)
            }
        }

        // 重点关键场景显式断言
        assertEquals(
            WidgetWidthMode.EXPANDED to WidgetHeightMode.COMPACT,
            WidgetSizeResolver.matchCartesianBreakpoint(350f, 72f)
        )
        assertEquals(
            WidgetWidthMode.EXPANDED to WidgetHeightMode.MEDIUM,
            WidgetSizeResolver.matchCartesianBreakpoint(350f, 148f)
        )
        assertEquals(
            WidgetWidthMode.EXPANDED to WidgetHeightMode.EXPANDED,
            WidgetSizeResolver.matchCartesianBreakpoint(350f, 230f)
        )
        assertEquals(
            WidgetWidthMode.EXPANDED to WidgetHeightMode.EXPANDED,
            WidgetSizeResolver.matchCartesianBreakpoint(360f, 190f)
        )
        assertEquals(
            WidgetWidthMode.COMPACT to WidgetHeightMode.EXPANDED,
            WidgetSizeResolver.matchCartesianBreakpoint(96f, 200f)
        )
    }

    @Test
    fun verticalHeightBudgetFitsHeaderAndAtLeastOneFullCourseItemWithoutClipping() {
        val cases = listOf(
            WidgetHeightMode.COMPACT to 72f,   // 4×7 的 4×1 单行卡片（用户截图实测高度）
            WidgetHeightMode.MEDIUM to 140f,   // 4×7 的 4×2 紧凑双行卡片
            WidgetHeightMode.EXPANDED to 190f  // 5×6 的 5×2 宽松双行卡片
        )

        for ((heightMode, containerHeightDp) in cases) {
            val spec = WidgetLayoutSpecs.specFor(WidgetWidthMode.EXPANDED, heightMode)
            val headerHeightDp = spec.dateTextSizeSp * 1.32f + spec.headerBottomPaddingDp
            val dividerHeightDp = if (spec.showHeaderDivider) 1f else 0f
            val columnTitleHeightDp = if (spec.showColumnTitles) {
                11f * 1.3f + spec.columnTitleBottomPaddingDp
            } else {
                0f
            }
            val chromeHeightDp = spec.rootPadding.top +
                spec.rootPadding.bottom +
                headerHeightDp +
                dividerHeightDp +
                spec.columnsTopPaddingDp +
                columnTitleHeightDp
            val availableListHeightDp = containerHeightDp - chromeHeightDp

            val item = spec.itemSpec
            val itemTextLinesHeightDp = item.timeTextSizeSp * 1.3f +
                2f + item.courseNameTextSizeSp * 1.3f +
                (if (item.showClassroom) 3f + item.detailTextSizeSp * 1.3f else 0f) +
                (if (item.showTeacher) 1f + item.detailTextSizeSp * 1.3f else 0f)
            val singleItemHeightDp = item.itemPadding.top + item.itemPadding.bottom + itemTextLinesHeightDp

            assertTrue(
                "$heightMode ($containerHeightDp dp) 列表净高 $availableListHeightDp dp 不足以容纳 1 条卡片 ($singleItemHeightDp dp)",
                availableListHeightDp >= singleItemHeightDp
            )
        }
    }

    @Test
    fun compactEmptyTextStaysSingleLineAndExplainsCalendarStatus() {
        val regularDate = LocalDate.parse("2026-08-20")
        assertEquals("今日无课", WidgetCalendarPresentation.compactEmptyText("今日", "今日无课", null))

        val suspended = WidgetScheduleBuilder.build(
            TableData(
                name = "测试",
                courses = listOf(
                    Course(
                        courseId = "1", courseName = "课程", classNumber = "", department = "",
                        credits = 0f, weeks = listOf(1), dayOfWeek = 4, startPeriod = 1, endPeriod = 2,
                        teacher = "", classroom = "", courseType = "", courseCategory = "",
                        isOnline = false, assessmentMethod = ""
                    )
                ),
                semesterStart = "2026-08-17",
                excludedWeeks = listOf(1)
            ),
            tableIndex = 0,
            date = regularDate
        )
        assertEquals(
            "今日 · 停课周",
            WidgetCalendarPresentation.compactEmptyText("今日", "今日无课", suspended)
        )

        val dayOff = WidgetScheduleBuilder.build(
            TableData(
                name = "测试",
                courses = emptyList(),
                semesterStart = "2026-08-17",
                dateExceptions = listOf(
                    ScheduleDateException(
                        date = regularDate.toString(),
                        type = ScheduleExceptionType.DAY_OFF,
                        title = "国庆放假"
                    )
                )
            ),
            tableIndex = 0,
            date = regularDate
        )
        assertEquals(
            "明日 · 国庆放假",
            WidgetCalendarPresentation.compactEmptyText("明日", "明日无课", dayOff)
        )
    }

    private fun resolveResFile(relativePath: String): File {
        val fromApp = File("src/main/res/$relativePath")
        if (fromApp.isFile) return fromApp
        val fromRepo = File("app/src/main/res/$relativePath")
        if (fromRepo.isFile) return fromRepo
        throw IllegalStateException("未找到资源文件：$relativePath（cwd=${File(".").absolutePath}）")
    }

    private fun parseXml(file: File): Element {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        doc.documentElement.normalize()
        return doc.documentElement
    }

    private fun collectIds(root: Element): Set<String> {
        val result = linkedSetOf<String>()
        fun walk(el: Element) {
            val rawId = el.getAttribute("android:id")
            if (rawId.isNotEmpty()) {
                result.add(rawId.substringAfter('/'))
            }
            val children = el.childNodes
            for (i in 0 until children.length) {
                val node = children.item(i)
                if (node is Element) walk(node)
            }
        }
        walk(root)
        return result
    }

    private fun findById(root: Element, targetId: String): Element? {
        val rawId = root.getAttribute("android:id")
        if (rawId.endsWith("/$targetId")) return root
        val children = root.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node is Element) {
                val found = findById(node, targetId)
                if (found != null) return found
            }
        }
        return null
    }
}
