package com.jaysay.coursetable.data.parser

/** One budget per import. Count actual and expanded cells before retaining them. */
internal class GridBudget(private val ai: Boolean = false) {
    private var remaining = if (ai) WorkbookTextExtractor.MAX_CELLS else 250_000
    private var characters = if (ai) WorkbookTextExtractor.MAX_TEXT_CHARS else 8 * 1024 * 1024
    val maxCell = if (ai) 2_000 else 32_767

    fun consume(row: Int, column: Int, value: String) {
        if (row !in 0..1_048_575 || column !in 0..16_383 || value.length > maxCell ||
            (ai && row >= WorkbookTextExtractor.MAX_ROWS) || --remaining < 0 || value.length > characters
        ) throw MinimalXlsxReader.InvalidXlsxException("工作表内容超出限制，请先拆分文件")
        characters -= value.length
    }
}
