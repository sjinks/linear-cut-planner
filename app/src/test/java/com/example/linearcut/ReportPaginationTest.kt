package com.example.linearcut

import org.junit.Assert.assertEquals
import org.junit.Test

class ReportPaginationTest {
    @Test fun wrappedBarHeadingMovesWithFirstCutAndRepeatsOnContinuation() {
        val blocks = listOf(
            ReportBlock(listOf("summary 1", "summary 2", "summary 3")),
            ReportBlock(listOf("cut 1|second line", "cut 2", "cut 3|second line"), "[1.2] #3|long label"),
            ReportBlock(listOf("cut 4"), "[1.3] #1")
        )
        val pages = paginateReport(blocks, 5) { it.split('|') }
        assertEquals(
            listOf(
                listOf("summary 1", "summary 2", "summary 3"),
                listOf("[1.2] #3", "long label", "cut 1", "second line", "cut 2"),
                listOf("[1.2] #3", "long label", "cut 3", "second line"),
                listOf("[1.3] #1", "cut 4")
            ),
            pages
        )
    }

    @Test fun oversizedCutKeepsItsBarIdentityOnEveryPage() {
        val pages = paginateReport(
            listOf(ReportBlock(listOf("first|second|third|fourth|fifth"), "[1.1] #1")),
            3
        ) { it.split('|') }
        assertEquals(
            listOf(
                listOf("[1.1] #1", "first", "second"),
                listOf("[1.1] #1", "third", "fourth"),
                listOf("[1.1] #1", "fifth")
            ),
            pages
        )
    }
}
