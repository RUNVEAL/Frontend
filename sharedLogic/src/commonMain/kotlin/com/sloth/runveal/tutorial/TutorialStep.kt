package com.sloth.runveal.tutorial

/**
 * 튜토리얼 단계 — 온보딩이 끝난 뒤 한 번 보여 주는 7단계 안내의 순서다(시안 `[UT반영] 튜토리얼
 * 프로토타입`의 TU_01~TU_07).
 *
 * **화면 단위**다. 시안의 각 단계는 "말풍선 없는 컷 → 있는 컷"으로 두 장이고 [Running]·[ExploreRate]는
 * 그보다 여러 장인데, **그 컷들을 이 enum에 담지 않았다** — 컷은 한 단계 안의 연출이라 **탭 한 번에
 * 시퀀스가 재생되는지 컷마다 탭인지**가 정해지면 그 단계 화면이 자기 안에서 다루면 된다. 여기에
 * 넣으면 그 결정이 공용 모듈로 새고, 양 플랫폼이 연출을 다르게 하기도 어려워진다.
 *
 * 순서는 선언 순서다 — [next]가 그걸 따른다.
 */
enum class TutorialStep {
    /** TU_01 — 홈(길 단위). */
    Home,

    /** TU_02 — 홈 위에 올라온 코스 만들기 패널. */
    MakeCourse,

    /** TU_03 — 추천 코스 결과. */
    CourseRecommend,

    /** TU_04 — 러닝 중. */
    Running,

    /** TU_05 — 홈(동네 단위). */
    HomeDong,

    /** TU_06 — 탐험률이 올라가는 연출. */
    ExploreRate,

    /** TU_07 — 마무리. */
    Finish,
    ;

    /** 마지막 단계인지 — 여기서 탭하면 튜토리얼이 끝난다. */
    val isLast: Boolean get() = this == entries.last()

    /** 다음 단계. 마지막이면 `null`이고, 그때는 부르는 쪽이 [TutorialStore.markCompleted]로 끝낸다. */
    fun next(): TutorialStep? = entries.getOrNull(ordinal + 1)
}
