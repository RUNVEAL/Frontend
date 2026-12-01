package com.sloth.runveal.map

/**
 * 베이스 타일에서 이름을 띄울 한 묶음 — **"어느 분류를 어느 줌부터 보일지"만** 담는다.
 *
 * 필터 표현식은 플랫폼 API가 달라 공유할 수 없어서(Android는 MapLibre Expression, iOS는
 * NSPredicate) 각 플랫폼이 이 데이터로 자기 표현식을 만든다. 그래서 여기엔 식이 아니라
 * **타일 레이어 이름·필드 이름·값 목록**만 있다.
 *
 * @param layerId 우리가 추가하는 레이어 ID — 양 플랫폼이 같은 ID를 쓴다.
 * @param minZoom 이 줌부터 보인다.
 * @param sourceLayer 베이스 타일(OpenMapTiles)의 소스 레이어 이름.
 * @param field 분류를 가르는 필드 — `poi`는 `subclass`, 나머지는 `class`다.
 * @param values [field]가 이 값 중 하나인 피처만 이름을 띄운다.
 * @param textSizeSp 글자 크기(sp) — 동 라벨(11)보다 작게 둬서 주인공을 가리지 않는다.
 * @param alongLine 선 geometry를 따라 글자를 눕힐지(강·도로). 점 geometry는 false.
 */
data class PlaceLabelSpec(
    val layerId: String,
    val minZoom: Double,
    val sourceLayer: String,
    val field: String,
    val values: List<String>,
    val textSizeSp: Double,
    val alongLine: Boolean,
)
