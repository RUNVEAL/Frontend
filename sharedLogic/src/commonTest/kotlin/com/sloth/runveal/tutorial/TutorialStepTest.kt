package com.sloth.runveal.tutorial

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TutorialStepTest {

    @Test
    fun `순서는 시안의 TU 01부터 TU 07까지다`() {
        assertEquals(
            listOf(
                TutorialStep.Home,
                TutorialStep.MakeCourse,
                TutorialStep.CourseRecommend,
                TutorialStep.Running,
                TutorialStep.HomeDong,
                TutorialStep.ExploreRate,
                TutorialStep.Finish,
            ),
            TutorialStep.entries.toList(),
        )
    }

    @Test
    fun `next가 선언 순서를 따라간다`() {
        var step: TutorialStep? = TutorialStep.Home
        val visited = mutableListOf<TutorialStep>()
        while (step != null) {
            visited += step
            step = step.next()
        }
        assertEquals(TutorialStep.entries.toList(), visited)
    }

    @Test
    fun `마지막 단계의 next는 null이다`() {
        assertNull(TutorialStep.Finish.next())
    }

    @Test
    fun `isLast는 마지막 단계에서만 참이다`() {
        assertTrue(TutorialStep.Finish.isLast)
        TutorialStep.entries.filter { it != TutorialStep.Finish }.forEach { assertFalse(it.isLast) }
    }

    @Test
    fun `단계는 일곱이다`() {
        assertEquals(7, TutorialStep.entries.size)
    }
}
