package com.sloth.runveal.tutorial

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TutorialExploreRatesTest {

    @Test
    fun `단계는 넷이다`() {
        assertEquals(4, TutorialExploreRates.stages.size)
    }

    @Test
    fun `모든 단계가 같은 동 집합을 담는다`() {
        val codes = TutorialExploreRates.stages.first().percents.keys
        assertEquals(25, codes.size)
        TutorialExploreRates.stages.forEach { assertEquals(codes, it.percents.keys) }
    }

    @Test
    fun `상단 숫자는 내 동네 값과 같다`() {
        TutorialExploreRates.stages.forEach { stage ->
            assertEquals(stage.myDongPercent, stage.percents.getValue(TutorialExploreRates.MY_DONG_CODE))
        }
    }

    @Test
    fun `내 동네가 단독 1등이다`() {
        // 가운데 큰 라벨이 하나로 정해져야 한다 — 동점이면 어느 동에 붙을지 알 수 없다.
        TutorialExploreRates.stages.forEach { stage ->
            val mine = stage.percents.getValue(TutorialExploreRates.MY_DONG_CODE)
            val others = stage.percents.filterKeys { it != TutorialExploreRates.MY_DONG_CODE }.values
            assertTrue(others.all { it < mine }, "1등이 흔들린다: ${stage.percents}")
        }
    }

    @Test
    fun `어느 동도 단계를 거치며 내려가지 않는다`() {
        // 달릴수록 밝아지는 연출이라 값이 줄면 그 동만 어두워져 거꾸로 보인다.
        TutorialExploreRates.stages.zipWithNext { before, after ->
            before.percents.forEach { (code, percent) ->
                assertTrue(after.percents.getValue(code) >= percent, "$code 가 내려갔다")
            }
        }
    }

    @Test
    fun `누적 거리는 전체를 넘지 않고 계속 늘어난다`() {
        TutorialExploreRates.stages.forEach {
            assertTrue(it.cumulativeKm <= TutorialExploreRates.TOTAL_KM)
        }
        TutorialExploreRates.stages.zipWithNext { before, after ->
            assertTrue(after.cumulativeKm > before.cumulativeKm)
        }
    }

    @Test
    fun `첫 단계는 내 동네만 켜져 있다`() {
        // 시안 S1 — 방금 5.2km 달린 직후라 나머지는 전부 0이다.
        val first = TutorialExploreRates.stages.first()
        assertEquals(4, first.myDongPercent)
        first.percents.filterKeys { it != TutorialExploreRates.MY_DONG_CODE }
            .forEach { (code, percent) -> assertEquals(0, percent, code) }
    }
}
