package com.sloth.runveal.courserecommend.contract

import com.sloth.runveal.courserecommend.CourseRecommendSettings
import com.sloth.runveal.map.LatLon
import com.sloth.runveal.ui.mvi.UiState

/** `RouteDto` 하나를 [RunvealCourseCard][com.sloth.runveal.designsystem.component.list.RunvealCourseCard]가
 * 그대로 쓸 수 있게 포맷한 모델. */
data class RouteCardUiModel(
    val routeId: String,
    /** "코스 A", "코스 B" ... 라벨의 글자 부분. 전체 문구는 화면에서 string resource로 조합한다. */
    val courseLabel: String,
    val tags: List<String>,
    val distanceValue: String,
    val distanceUnit: String,
    val timeValue: String,
    val timeUnit: String,
    val elevationValue: String,
    val elevationUnit: String,
    val newRoadValue: String,
    val newRoadUnit: String,
    /** `RouteDto.path`를 지도에 그릴 수 있게 변환한 좌표. 지도에 선을 그리고 카메라를 맞추는 데 쓴다. */
    val path: List<LatLon>,
    /** `RouteDto.type == "LOOP"` — 출발/도착이 같다. 지도에 도착 마커를 따로 안 띄울 때 쓴다. */
    val isLoop: Boolean,
    /** 지도 선을 2색으로 그리려고 가른 구간
     * ([CourseRouteSplitter][com.sloth.runveal.courserecommend.CourseRouteSplitter]). 분류가
     * 끝나기 전에는 비어 있고, 그동안은 코스 전체가 금색으로 그려진다. */
    val exploredPaths: List<List<LatLon>> = emptyList(),
    val newPaths: List<List<LatLon>> = emptyList(),
)

sealed interface CourseRecommendResultState : UiState {
    data object Loading : CourseRecommendResultState

    data class Ready(
        val routes: List<RouteCardUiModel>,
        /** 코스가 0개일 때 보여줄 안내 문구(§6.3) — 코스가 있으면 null. */
        val emptyMessage: String?,
        /** 지도 위 코스 리스트에서 선택된 카드. 코스가 있으면 첫 코스가 기본 선택. */
        val selectedRouteId: String? = null,
        /** 이 결과를 만든 B0 설정값 — 앱바 아래 칩으로 그대로 보여준다. */
        val settings: CourseRecommendSettings,
        /** 코스 조건 설정 시트에서 고치고 있는 값. null이면 시트가 닫혀 있다 — 적용해야 [settings]가
         * 바뀌므로, 닫으면 고치던 값은 그냥 버려진다. */
        val filterDraft: CourseRecommendSettings? = null,
        /** 바꾼 조건으로 다시 추천받는 중 — 그동안 로딩을 덮어 보여준다. */
        val isReloading: Boolean = false,
    ) : CourseRecommendResultState
}
