package com.sloth.runveal.tutorial

/**
 * 튜토리얼 [TutorialStep.ExploreRate] 한 단계분 — 그 순간 지도가 보여줄 숫자 전부.
 *
 * @property myDongPercent 상단 "N% 탐험했어요" — [TutorialExploreRates.MY_DONG_CODE]의 값과 같다.
 * @property cumulativeKm 상단 "누적 N km".
 * @property percents 동 코드(`adm_cd2`) → 탐험률(%). `tutorial_dong.geojson`의 25개 동을 모두 담는다.
 */
data class TutorialExploreStage(
    val myDongPercent: Int,
    val cumulativeKm: Double,
    val percents: Map<String, Int>,
)

/**
 * 탐험률이 오르는 연출([TutorialStep.ExploreRate])이 쓰는 값. **양 플랫폼이 같은 그림을 그려야 해서
 * 공용에 둔다** — 경계(`tutorial_dong.geojson`)·코스(`tutorial_course.geojson`)와 같은 이유다.
 *
 * 시안 `[UT반영] 튜토리얼 프로토타입` → `프로토타입 구현용`의 네 프레임(`TU_06`, `TU_06-1/-2/-3`)에서
 * **라벨 텍스트를 직접 읽어** 옮겼다. **벡터 레이어 이름(`dong/송정동 14%`)은 쓰면 안 된다** — 네
 * 프레임 전부 같은 이름이라 단계별 값이 들어 있지 않다(디자이너가 한 번 붙이고 안 고친 이름이다).
 *
 * 시안은 `성수동`·`행당동`처럼 법정동으로 묶여 있는데 **앱은 행정동을 보여주므로 행정동으로 펼쳤다**:
 * - 묶여 있던 동은 속한 행정동에 **같은 값**을 넣는다(행당동 → 행당1·2동, 금호동 → 금호1가·4가동,
 *   자양동 → 자양1~4동, 답십리동 → 답십리1·2동, 장안동 → 장안1·2동).
 * - 예외가 **성수동**이다. 가운데 큰 라벨(`내 동네`)은 하나여야 하는데 넷에 같은 값을 넣으면 어느
 *   동이 1등인지 정해지지 않는다. 그래서 [MY_DONG_CODE](성수1가1동)가 시안의 성수동 값을 그대로
 *   받고, 나머지 성수 셋은 **한 단계 뒤 값**을 받는다(S2의 성수 셋 = S1의 성수 값). 성수 일대가
 *   가장 밝은 덩어리로 보이면서도 1등이 흔들리지 않는다.
 *
 * 누적 거리는 시안에 S1 5.2 / S2 16.0 / S3 33.0 / **S4도 33.0**으로 적혀 있는데, S4는 시안 누락으로
 * 보여 다른 단계와 같은 규칙(`퍼센트 × 전체`)으로 **49.1**을 넣었다. S1은 "방금 튜토리얼 코스를
 * 달렸다"는 뜻이라 **코스 A의 길이를 그대로** 쓴다 — 에셋을 도로에 맞춘 좌표로 바꾸면서 5.2에서
 * **5.1**이 됐다. `5.1 / 94.4 = 5.4%`라 표시 퍼센트 4%와는 여전히 어긋나는데, 그건 시안이 정한
 * 숫자라 그대로 둔다.
 */
object TutorialExploreRates {

    /** 가운데 큰 라벨이 붙는 "내 동네" — 성수1가1동. */
    const val MY_DONG_CODE: String = "1120065000"

    /** 상단 "전체 N km" — 네 단계 내내 고정이다. */
    const val TOTAL_KM: Double = 94.4

    /** 성수1가1동을 뺀 나머지 성수 셋. 위 KDoc의 "한 단계 뒤" 규칙을 받는다. */
    private val OTHER_SEONGSU = listOf("1120066000", "1120067000", "1120069000")

    /** 시안에서 묶여 있던 동 → 그 값을 나눠 받는 행정동들. */
    private val GROUPED: Map<String, List<String>> = mapOf(
        "행당동" to listOf("1120056000", "1120057000"),
        "금호동" to listOf("1120059000", "1120062000"),
        "자양동" to listOf("1121582000", "1121583000", "1121584000", "1121584700"),
        "답십리동" to listOf("1123060000", "1123061000"),
        "장안동" to listOf("1123065000", "1123066000"),
    )

    /** 시안에서 행정동과 1:1인 동. */
    private val SINGLE: Map<String, String> = mapOf(
        "응봉동" to "1120058000",
        "사근동" to "1120055000",
        "송정동" to "1120072000",
        "용답동" to "1120079000",
        "마장동" to "1120054000",
        "왕십리도선동" to "1120053500",
        "화양동" to "1121571000",
        "압구정동" to "1168054500",
        "청담동" to "1168056500",
    )

    /** 시안 네 프레임에서 읽은 값. 성수동은 [MY_DONG_CODE] 몫이라 여기 없다. */
    private val BY_STAGE: List<Map<String, Int>> = listOf(
        // S1 — 성수동만 4%, 나머지 전부 0. "방금 5.1km(코스 A) 달렸다" 상태다.
        mapOf(
            "자양동" to 0, "사근동" to 0, "응봉동" to 0, "화양동" to 0, "압구정동" to 0,
            "송정동" to 0, "용답동" to 0, "행당동" to 0, "금호동" to 0, "장안동" to 0,
            "청담동" to 0, "마장동" to 0, "왕십리도선동" to 0, "답십리동" to 0,
        ),
        // S2
        mapOf(
            "자양동" to 12, "사근동" to 8, "응봉동" to 4, "화양동" to 9, "압구정동" to 8,
            "송정동" to 1, "용답동" to 2, "행당동" to 1, "금호동" to 1, "장안동" to 0,
            "청담동" to 0, "마장동" to 0, "왕십리도선동" to 0, "답십리동" to 0,
        ),
        // S3
        mapOf(
            "자양동" to 24, "사근동" to 17, "응봉동" to 16, "화양동" to 12, "압구정동" to 14,
            "송정동" to 12, "용답동" to 6, "행당동" to 6, "금호동" to 8, "장안동" to 2,
            "청담동" to 8, "마장동" to 2, "왕십리도선동" to 1, "답십리동" to 1,
        ),
        // S4
        mapOf(
            "자양동" to 42, "사근동" to 36, "응봉동" to 30, "화양동" to 27, "압구정동" to 25,
            "송정동" to 23, "용답동" to 18, "행당동" to 15, "금호동" to 10, "장안동" to 10,
            "청담동" to 8, "마장동" to 7, "왕십리도선동" to 4, "답십리동" to 4,
        ),
    )

    /** 시안 성수동 값 — 상단 숫자이기도 하다. */
    private val MY_DONG_BY_STAGE = listOf(4, 17, 35, 52)

    private val CUMULATIVE_KM_BY_STAGE = listOf(5.1, 16.0, 33.0, 49.1)

    /**
     * 아직 아무것도 안 달린 상태 — 25개 동이 전부 0%이고 누적도 0km다.
     *
     * 마무리 단계(TU_07)가 쓴다. 거기서 카드가 "이제 0%에서 시작해요"라고 말하는데, 바로 앞
     * 단계에서 52%까지 밝아진 지도가 그대로 남아 있으면 말과 그림이 어긋난다 — 튜토리얼 동안
     * 보여 준 진행은 **연출이지 사용자의 기록이 아니라는 것**을 지도로도 말한다.
     */
    val emptyStage: TutorialExploreStage by lazy {
        TutorialExploreStage(
            myDongPercent = 0,
            cumulativeKm = 0.0,
            percents = stages.first().percents.mapValues { 0 },
        )
    }

    /** 네 단계. 첫 단계부터 차례로 보여주고, 마지막에서 멈춘다. */
    val stages: List<TutorialExploreStage> = BY_STAGE.indices.map { index ->
        val percents = buildMap {
            put(MY_DONG_CODE, MY_DONG_BY_STAGE[index])
            val behind = if (index == 0) 0 else MY_DONG_BY_STAGE[index - 1]
            OTHER_SEONGSU.forEach { put(it, behind) }
            BY_STAGE[index].forEach { (name, percent) ->
                SINGLE[name]?.let { put(it, percent) }
                GROUPED[name]?.forEach { put(it, percent) }
            }
        }
        TutorialExploreStage(
            myDongPercent = MY_DONG_BY_STAGE[index],
            cumulativeKm = CUMULATIVE_KM_BY_STAGE[index],
            percents = percents,
        )
    }
}
