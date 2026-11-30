package com.sloth.runveal.chart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ElevationAxisTest {

    @Test
    fun `사용자 예시 20에서 40이면 10에서 40에 가운데 25`() {
        val axis = elevationAxisOf(minElevationM = 20.0, maxElevationM = 40.0)

        assertEquals(10.0, axis.minM)
        assertEquals(40.0, axis.maxM)
        assertEquals(25.0, axis.midM)
    }

    @Test
    fun `차가 정확히 30이면 넓히지 않는다`() {
        val axis = elevationAxisOf(minElevationM = 10.0, maxElevationM = 40.0)

        assertEquals(10.0, axis.minM)
        assertEquals(40.0, axis.maxM)
        assertEquals(25.0, axis.midM)
    }

    @Test
    fun `차가 30을 넘으면 스냅만 한다`() {
        val axis = elevationAxisOf(minElevationM = 5.0, maxElevationM = 48.0)

        // 5는 0으로 내리고 48은 50으로 올린다 — 이미 30보다 넓어서 그대로 쓴다.
        assertEquals(0.0, axis.minM)
        assertEquals(50.0, axis.maxM)
        assertEquals(25.0, axis.midM)
    }

    @Test
    fun `해수면 근처면 0에서 멈추고 위로 넓힌다`() {
        val axis = elevationAxisOf(minElevationM = 2.0, maxElevationM = 5.0)

        // 스냅하면 0~10이고 규칙대로면 하한이 -20이 된다 — 음수 라벨 대신 0~30으로 올려 잡는다.
        assertEquals(0.0, axis.minM)
        assertEquals(30.0, axis.maxM)
        assertEquals(15.0, axis.midM)
    }

    @Test
    fun `모든 점이 같은 고도면 그 값을 품은 30 범위`() {
        val axis = elevationAxisOf(minElevationM = 100.0, maxElevationM = 100.0)

        assertEquals(70.0, axis.minM)
        assertEquals(100.0, axis.maxM)
        assertEquals(85.0, axis.midM)
    }

    @Test
    fun `모든 점이 같고 낮은 고도면 0에서 시작한다`() {
        val axis = elevationAxisOf(minElevationM = 25.0, maxElevationM = 25.0)

        // 스냅 20~30 → 하한 0 → 음수가 아니라 그대로 0~30.
        assertEquals(0.0, axis.minM)
        assertEquals(30.0, axis.maxM)
    }

    @Test
    fun `이미 10의 배수면 스냅이 값을 바꾸지 않는다`() {
        val axis = elevationAxisOf(minElevationM = 30.0, maxElevationM = 90.0)

        assertEquals(30.0, axis.minM)
        assertEquals(90.0, axis.maxM)
        assertEquals(60.0, axis.midM)
    }

    @Test
    fun `산악 코스처럼 높아도 규칙이 같다`() {
        val axis = elevationAxisOf(minElevationM = 612.0, maxElevationM = 1943.0)

        assertEquals(610.0, axis.minM)
        assertEquals(1950.0, axis.maxM)
        assertEquals(1280.0, axis.midM)
    }

    @Test
    fun `가운데 값은 항상 5의 배수다`() {
        // 0.5m 간격으로 쓸어 봐도 가운데가 5의 배수에서 벗어나지 않는다 — 두 경계가 10의 배수라서다.
        var min = 0.0
        while (min <= 200.0) {
            var max = min
            while (max <= min + 200.0) {
                val axis = elevationAxisOf(minElevationM = min, maxElevationM = max)
                assertTrue(
                    axis.midM % 5.0 == 0.0,
                    "min=$min max=$max -> mid=${axis.midM}",
                )
                max += 0.5
            }
            min += 0.5
        }
    }

    @Test
    fun `범위는 늘 30 이상이다`() {
        var min = 0.0
        while (min <= 100.0) {
            val axis = elevationAxisOf(minElevationM = min, maxElevationM = min)
            assertTrue(axis.maxM - axis.minM >= 30.0, "min=$min -> ${axis.minM}~${axis.maxM}")
            min += 0.5
        }
    }

    @Test
    fun `하한은 0 아래로 내려가지 않는다`() {
        var min = 0.0
        while (min <= 40.0) {
            val axis = elevationAxisOf(minElevationM = min, maxElevationM = min + 1.0)
            assertTrue(axis.minM >= 0.0, "min=$min -> ${axis.minM}")
            min += 0.5
        }
    }
}
