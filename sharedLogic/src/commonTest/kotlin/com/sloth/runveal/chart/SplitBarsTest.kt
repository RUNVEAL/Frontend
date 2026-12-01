package com.sloth.runveal.chart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SplitBarsTest {

    private fun assertRatios(expected: List<Double?>, actual: List<Double?>) {
        assertEquals(expected.size, actual.size, "개수")
        expected.forEachIndexed { index, want ->
            val got = actual[index]
            if (want == null) {
                assertEquals(null, got, "[$index]")
            } else {
                assertTrue(got != null && kotlin.math.abs(got - want) < 1e-9, "[$index] want=$want got=$got")
            }
        }
    }

    @Test
    fun `가장 느린 구간은 최소 비율 가장 빠른 구간은 1`() {
        val bars = splitBars(listOf(300.0, 500.0))
        assertRatios(listOf(1.0, SPLIT_BAR_MIN_RATIO), bars.ratios)
    }

    @Test
    fun `중간 구간은 선형 보간이다`() {
        // 300~500 사이 한가운데(400) → 0.3 + 0.7 * 0.5 = 0.65
        val bars = splitBars(listOf(300.0, 400.0, 500.0))
        assertRatios(listOf(1.0, 0.65, SPLIT_BAR_MIN_RATIO), bars.ratios)
    }

    @Test
    fun `평탄하면 전부 꽉 차고 강조는 없다`() {
        val bars = splitBars(listOf(400.0, 400.5, 400.8))
        assertRatios(listOf(1.0, 1.0, 1.0), bars.ratios)
        assertEquals(emptySet(), bars.emphasizedIndices)
    }

    @Test
    fun `톨러런스를 넘기면 길이가 펼쳐진다`() {
        val bars = splitBars(listOf(400.0, 402.0))
        assertRatios(listOf(1.0, SPLIT_BAR_MIN_RATIO), bars.ratios)
        assertEquals(setOf(0), bars.emphasizedIndices)
    }

    @Test
    fun `구간이 하나면 꽉 차고 강조한다`() {
        val bars = splitBars(listOf(420.0))
        assertRatios(listOf(1.0), bars.ratios)
        assertEquals(setOf(0), bars.emphasizedIndices)
    }

    @Test
    fun `동률은 둘 다 강조한다`() {
        val bars = splitBars(listOf(300.0, 300.5, 500.0))
        assertEquals(setOf(0, 1), bars.emphasizedIndices)
    }

    @Test
    fun `무효 구간은 막대를 그리지 않고 최저 최고 계산에서도 빠진다`() {
        val bars = splitBars(listOf(300.0, 0.0, 500.0))
        assertRatios(listOf(1.0, null, SPLIT_BAR_MIN_RATIO), bars.ratios)
    }

    @Test
    fun `무효 구간이 섞여도 강조는 유효한 가장 빠른 구간에 붙는다`() {
        val bars = splitBars(listOf(500.0, 0.0, 300.0))
        assertEquals(setOf(2), bars.emphasizedIndices)
    }

    @Test
    fun `유효 구간이 하나뿐이면 그 하나가 꽉 차고 강조된다`() {
        val bars = splitBars(listOf(0.0, 420.0, -10.0, Double.NaN))
        assertRatios(listOf(null, 1.0, null, null), bars.ratios)
        assertEquals(setOf(1), bars.emphasizedIndices)
    }

    @Test
    fun `전부 무효면 막대도 강조도 없다`() {
        val bars = splitBars(listOf(0.0, -1.0, Double.POSITIVE_INFINITY))
        assertRatios(listOf(null, null, null), bars.ratios)
        assertEquals(emptySet(), bars.emphasizedIndices)
    }

    @Test
    fun `빈 입력은 빈 결과다`() {
        val bars = splitBars(emptyList())
        assertEquals(emptyList(), bars.ratios)
        assertEquals(emptySet(), bars.emphasizedIndices)
    }

    @Test
    fun `순서는 입력과 같다`() {
        val bars = splitBars(listOf(500.0, 300.0, 400.0))
        assertRatios(listOf(SPLIT_BAR_MIN_RATIO, 1.0, 0.65), bars.ratios)
    }
}
