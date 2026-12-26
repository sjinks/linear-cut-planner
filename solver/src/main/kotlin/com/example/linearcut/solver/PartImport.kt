package com.example.linearcut.solver

import java.util.UUID

/** Strict CSV/TSV parser. Column mapping is explicit, zero-based; labels may be omitted. */
object PartImport {
    data class Mapping(val label: Int?, val length: Int, val quantity: Int)
    data class Preview(val rows: List<PartRow>, val errors: List<String>)

    fun records(text: String, delimiter: Char): List<List<String>> {
        require(delimiter == ',' || delimiter == '\t' || delimiter == ';') { "Unsupported delimiter" }
        require(text.toByteArray(Charsets.UTF_8).size <= 1024 * 1024) { "Input too large" }
        val records = mutableListOf<List<String>>()
        val row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var closed = false
        var i = 0
        val input = text.removePrefix("\uFEFF")
        fun finishField() {
            require(row.size < 100) { "Too many columns" }
            row.add(field.toString())
            field.clear()
            closed = false
        }
        fun finishRow() {
            finishField()
            records.add(row.toList())
            row.clear()
            require(records.size <= 501) { "Too many CSV rows" }
        }
        while (i < input.length) {
            val c = input[i++]
            if (quoted) {
                if (c == '"') {
                    if (i < input.length && input[i] == '"') {
                        field.append('"')
                        i++
                    } else {
                        quoted = false
                        closed = true
                    }
                } else {
                    field.append(c)
                }
            } else {
                when (c) {
                    '"' -> {
                        require(field.isEmpty() && !closed) { "Unexpected quote in row ${records.size + 1}" }
                        quoted =
                            true
                    }

                    delimiter -> finishField()

                    '\n', '\r' -> {
                        if (c == '\r' && i < input.length && input[i] == '\n') i++
                        finishRow()
                    }

                    else -> {
                        require(!closed) { "Text after quote in row ${records.size + 1}" }
                        field.append(c)
                    }
                }
            }
        }
        require(!quoted) { "Unclosed quote in row ${records.size + 1}" }
        if (field.isNotEmpty() || row.isNotEmpty() || closed) finishRow()
        return records
    }

    fun parts(
        text: String,
        unit: UnitKind,
        delimiter: Char = ',',
        mapping: Mapping? = null,
        header: Boolean = true,
        decimalSeparator: Char = '.'
    ): Preview {
        require(decimalSeparator == '.' || decimalSeparator == ',') { "Unsupported decimal separator" }
        val records = records(text, delimiter)
        if (records.isEmpty()) return Preview(emptyList(), listOf("No records"))
        val columns = records.first().size
        val map = mapping ?: if (header) {
            val names = records.first().map { it.trim().lowercase(java.util.Locale.ROOT) }
            if (names != listOf("label", "length", "quantity")) {
                return Preview(emptyList(), listOf("Choose the label, length and quantity columns"))
            }
            Mapping(0, 1, 2)
        } else {
            return Preview(emptyList(), listOf("Choose the input columns"))
        }
        val indices = listOfNotNull(map.label, map.length, map.quantity)
        if (indices.any { it !in 0 until columns } || indices.distinct().size != indices.size) {
            return Preview(emptyList(), listOf("Map each field to a different existing column"))
        }
        val rows = mutableListOf<PartRow>()
        val errors = mutableListOf<String>()
        for ((n, r) in records.drop(if (header) 1 else 0).withIndex()) {
            val rowNumber = n + if (header) 2 else 1
            if (r.size != columns) {
                errors.add("Row $rowNumber: expected $columns columns")
                continue
            }
            val label = map.label?.let { r[it] }.orEmpty()
            val length = runCatching {
                val raw = r[map.length]
                require((if (decimalSeparator == '.') ',' else '.') !in raw)
                Lengths.parse(raw, unit, decimalSeparator)
            }.getOrNull()?.takeIf { it > 0 }
            val quantity = r[map.quantity].trim().toIntOrNull()?.takeIf { it in 1..500 }
            if (label.codePointCount(0, label.length) > 100) errors.add("Row $rowNumber: label too long")
            if (length == null) errors.add("Row $rowNumber: invalid length")
            if (quantity == null) errors.add("Row $rowNumber: invalid quantity")
            if (label.codePointCount(0, label.length) <= 100 && length != null && quantity != null) {
                rows.add(PartRow(UUID.randomUUID().toString(), label, length, quantity))
            }
        }
        if (rows.sumOf { it.quantity.toLong() } > 500) errors.add("Maximum 500 pieces")
        if (rows.isEmpty() && errors.isEmpty()) errors.add("No part rows")
        return Preview(rows, errors)
    }
}
