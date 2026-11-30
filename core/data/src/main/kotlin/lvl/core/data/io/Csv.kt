package lvl.core.data.io

/** RFC 4180 CSV: quoted fields, doubled quotes, line breaks inside quotes. */
object Csv {
    // Spreadsheet apps on Windows start UTF-8 files with one.
    private const val BYTE_ORDER_MARK = 0xFEFF.toChar()

    /**
     * The separator is read off the header line: Strong's newer export and spreadsheets in comma-decimal
     * locales use ';'. A header holds no numbers, so a ';' there can only be a separator.
     */
    fun parse(text: String): List<List<String>> {
        val body = text.removePrefix(BYTE_ORDER_MARK.toString())
        val header = body.lineSequence().firstOrNull().orEmpty()
        val sep = if (header.count { it == ';' } > header.count { it == ',' }) ';' else ','
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < body.length) {
            val c = body[i]
            when {
                quoted && c == '"' && body.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                c == '"' -> quoted = !quoted
                !quoted && c == sep -> { row += cell.toString(); cell.clear() }
                !quoted && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && body.getOrNull(i + 1) == '\n') i++
                    row += cell.toString(); cell.clear()
                    if (row.any { it.isNotBlank() }) rows += row
                    row = mutableListOf()
                }
                else -> cell.append(c)
            }
            i++
        }
        row += cell.toString()
        if (row.any { it.isNotBlank() }) rows += row
        return rows
    }

    fun line(cells: List<Any?>): String = cells.joinToString(",") { v ->
        val s = v?.toString().orEmpty()
        if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }
}
