package com.example.linearcut

internal data class ReportBlock(val lines: List<String>, val heading: String? = null)

/** Paginate the wrapped report without detaching a bar's heading from its cuts. */
internal fun paginateReport(
    blocks: List<ReportBlock>,
    capacity: Int,
    wrap: (String) -> List<String>
): List<List<String>> {
    require(capacity > 0)
    val pager = ReportPager(capacity)
    for (block in blocks) {
        val heading = block.heading
        if (heading == null) {
            block.lines.flatMap { it.lines() }.flatMap(wrap).forEach { pager.append(listOf(it)) }
        } else {
            pager.appendBar(wrap(heading), block.lines.map(wrap))
        }
    }
    return pager.finish()
}

private class ReportPager(private val capacity: Int) {
    private val pages = mutableListOf<List<String>>()
    private var current = mutableListOf<String>()

    private fun flush() {
        if (current.isNotEmpty()) {
            pages.add(current)
            current = mutableListOf()
        }
    }

    fun append(lines: List<String>) {
        require(lines.size <= capacity)
        if (current.size + lines.size > capacity) flush()
        current.addAll(lines)
    }

    fun appendBar(heading: List<String>, rows: List<List<String>>) {
        require(heading.isNotEmpty() && heading.size < capacity)
        // Keep each wrapped cut on one page when possible. A very long row can
        // span pages, but each fragment must still have the bar's reference.
        val chunks = rows.flatMap { it.chunked(capacity - heading.size) }
        require(chunks.isNotEmpty())
        if (current.size + heading.size + chunks.first().size > capacity) flush()
        current.addAll(heading)
        for (chunk in chunks) {
            if (current.size + chunk.size > capacity) {
                flush()
                current.addAll(heading)
            }
            current.addAll(chunk)
        }
    }

    fun finish(): List<List<String>> {
        flush()
        return pages.toList()
    }
}
