package com.sloth.runveal.data.local

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class CoverageRevisionTest {

    @Test
    fun `같은 내용이면 같은 값이다`() {
        assertEquals(
            CoverageRevision.of(mapOf(1L to "1100", 2L to "0011")),
            CoverageRevision.of(mapOf(1L to "1100", 2L to "0011")),
        )
    }

    @Test
    fun `넣은 순서가 달라도 같은 값이다`() {
        assertEquals(
            CoverageRevision.of(linkedMapOf(1L to "1100", 2L to "0011", 3L to "1111")),
            CoverageRevision.of(linkedMapOf(3L to "1111", 2L to "0011", 1L to "1100")),
        )
    }

    @Test
    fun `마스크가 바뀌면 값이 바뀐다`() {
        assertNotEquals(
            CoverageRevision.of(mapOf(1L to "1100")),
            CoverageRevision.of(mapOf(1L to "1110")),
        )
    }

    @Test
    fun `구간이 늘면 값이 바뀐다`() {
        assertNotEquals(
            CoverageRevision.of(mapOf(1L to "1100")),
            CoverageRevision.of(mapOf(1L to "1100", 2L to "")),
        )
    }

    @Test
    fun `총량이 같아도 분포가 다르면 값이 다르다`() {
        // 두 구간 사이에서 커버리지를 맞바꿨다 — 합만 보는 방식으로는 구분되지 않는 경우다.
        assertNotEquals(
            CoverageRevision.of(mapOf(1L to "1100", 2L to "0011")),
            CoverageRevision.of(mapOf(1L to "0011", 2L to "1100")),
        )
    }

    @Test
    fun `빈 적립은 고정된 값이고 적립이 하나라도 있으면 다르다`() {
        assertEquals(CoverageRevision.of(emptyMap()), CoverageRevision.of(emptyMap()))
        assertNotEquals(CoverageRevision.of(emptyMap()), CoverageRevision.of(mapOf(1L to "")))
    }
}
