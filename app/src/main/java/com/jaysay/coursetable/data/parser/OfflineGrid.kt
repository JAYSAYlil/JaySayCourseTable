package com.jaysay.coursetable.data.parser

import com.jaysay.coursetable.data.model.Course
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

/** Only the fallback for a non-tabular sheet. Neither keys nor a filesystem path cross JNI. */
internal object OfflineGrid {
    private const val SIDE = 256
    private const val BYTES = 1_048_576
    private const val CELLS = 8192
    private const val WORDS = 12
    private val available by lazy {
        try {
            System.loadLibrary("offline_grid")
            true
        } catch (_: UnsatisfiedLinkError) { false }
    }

    private external fun infer(input: ByteArray, output: IntArray): Int

    fun detect(grid: MinimalXlsxReader.SheetGrid): ExcelParser.ParseResult? {
        if (!available || grid.lastRowNum !in 0 until SIDE) return null
        val spans = mutableMapOf<Int, MinimalXlsxReader.Merge>()
        val covered = BooleanArray(SIDE * SIDE)
        for (range in grid.merges) {
            if (range.row < 0 || range.col < 0 || range.row + range.height > SIDE || range.col + range.width > SIDE) return null
            spans[range.row * SIDE + range.col] = range
            for (r in range.row until range.row + range.height) {
                for (c in range.col until range.col + range.width) {
                    if (covered[r * SIDE + c]) return null
                    covered[r * SIDE + c] = true
                }
            }
        }

        var count = 0
        val encoded = ByteArrayOutputStream()
        DataOutputStream(encoded).use { stream ->
            for (r in 0..grid.lastRowNum) {
                for ((c, text) in grid.row(r).orEmpty()) {
                    if (c !in 0 until SIDE) return null
                    val key = r * SIDE + c
                    val span = spans[key]
                    if (covered[key] && span == null) continue
                    val value = text.toByteArray()
                    if (++count > CELLS || value.size > 4096 || encoded.size() + 10 + value.size > BYTES) return null
                    stream.writeShort(r)
                    stream.writeShort(c)
                    stream.writeShort(span?.height ?: 1)
                    stream.writeShort(span?.width ?: 1)
                    stream.writeShort(value.size)
                    stream.write(value)
                }
            }
        }
        val input = encoded.toByteArray()
        val output = IntArray(count * WORDS)
        val size = try { infer(input, output) } catch (_: UnsatisfiedLinkError) { return null }
        if (size !in 1..output.size || size % WORDS != 0) return null
        val courses = mutableListOf<Course>()
        val errors = mutableListOf<String>()
        val sources = mutableListOf<String>()
        for (i in 0 until size step WORDS) {
            val source = "R${output[i] + 1}C${output[i + 1] + 1}"
            val day = output[i + 2]
            val start = output[i + 3]
            val end = output[i + 4]
            val mask = output[i + 5]
            if (day !in 1..7 || start !in 1..30 || end !in start..30 || mask !in 1 until (1 shl 30)) {
                if (errors.size < 20) errors += "$source 的节次、周次或课程信息不明确，已跳过"
                continue
            }
            fun field(offset: Int): String {
                val begin = output[i + offset]
                val length = output[i + offset + 1]
                require(length in 0..512 && begin in 0..input.size - length)
                return String(input, begin, length, Charsets.UTF_8)
            }
            val name = field(6)
            if (name.isBlank() || courses.size >= 5000) return null
            sources += source
            courses += Course(
                courseId = "GRID-$source", courseName = name, classNumber = "", department = "", credits = 0f,
                weeks = (1..30).filter { mask and (1 shl (it - 1)) != 0 },
                dayOfWeek = day, startPeriod = start, endPeriod = end, teacher = field(8), classroom = field(10),
                courseType = "", courseCategory = "", isOnline = false, assessmentMethod = ""
            )
        }
        return ExcelParser.ParseResult(courses, errors, sources)
    }
}
