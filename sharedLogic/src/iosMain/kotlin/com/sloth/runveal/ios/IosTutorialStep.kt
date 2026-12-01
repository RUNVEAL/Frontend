package com.sloth.runveal.ios

import com.sloth.runveal.tutorial.TutorialStep

/**
 * 공용 [TutorialStep]을 Swift에서 **가르기 위한 창구** — `IosTutorial`·`IosOnboarding`과 같은 자리다.
 *
 * **왜 감싸는가.** Kotlin enum은 Swift에 **클래스로** 건너오고, 그 엔트리 이름이 ObjC로 내보내질 때
 * 어떻게 바뀌는지를 Swift 쪽에서 믿을 수 없었다. 실제로 CI가 두 라운드를 썼다:
 *
 * 1. `step == .makeCourse` → `type 'NSObject' has no member 'makeCourse'`
 *    (`==`가 NSObject 연산자로 뽑혀 암시적 멤버의 문맥 타입이 NSObject까지 올라갔다.)
 * 2. `step == TutorialStep.makeCourse` → `type 'TutorialStep' has no member 'makeCourse'`
 *    (타입은 찾았는데 **엔트리 이름이 그게 아니었다.** `home`처럼 한 단어는 통과했다.)
 *
 * **Mac이 없어 생성된 ObjC 헤더를 볼 수 없으므로** 이름을 또 추측하지 않는다. 대신 판정을 Kotlin
 * 쪽에서 하고 Swift에는 **평범한 문자열**만 넘긴다 — 내보내기 규칙이 어떻든 상관없어진다.
 *
 * **단계가 늘면 여기서 깨진다.** [tagOf]의 `when`이 `else` 없이 전부 다루므로, 공용 enum에 단계를
 * 더하면 **Kotlin 컴파일이 실패한다**(`compileIosMainKotlinMetadata`가 로컬에서 바로 잡는다).
 * Swift 쪽 `TutorialStepKind`에 case를 빠뜨리면 그 단계의 무대가 안 뜨는 식으로 조용히 넘어가는데,
 * 그 전에 이쪽이 먼저 막아 준다.
 */
object IosTutorialStep {

    /**
     * Swift가 단계를 가르는 데 쓰는 태그.
     *
     * **공용 enum 이름을 그대로 쓰지 않고 따로 적는다** — 엔트리 이름이 바뀌어도 이 문자열은 그대로
     * 둘 수 있어야 Swift 쪽(`TutorialStepKind`의 rawValue)이 함께 깨지지 않는다. Swift enum의
     * 기본 rawValue(= case 이름)와 맞춰 뒀다.
     */
    fun tagOf(step: TutorialStep): String = when (step) {
        TutorialStep.Home -> "home"
        TutorialStep.MakeCourse -> "makeCourse"
        TutorialStep.CourseRecommend -> "courseRecommend"
        TutorialStep.Running -> "running"
        TutorialStep.HomeDong -> "homeDong"
        TutorialStep.ExploreRate -> "exploreRate"
        TutorialStep.Finish -> "finish"
    }

    /** 첫 단계 — Swift가 엔트리 이름을 직접 적지 않아도 되게 여기서 준다. */
    val first: TutorialStep get() = TutorialStep.entries.first()
}
