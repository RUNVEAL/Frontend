package com.sloth.runveal.courserecommend

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.sloth.runveal.courserecommend.contract.CourseCreateEffect
import com.sloth.runveal.courserecommend.contract.CourseCreateIntent
import com.sloth.runveal.courserecommend.contract.CourseCreateState
import com.sloth.runveal.courserecommend.contract.DefaultCustomDistanceIndex
import com.sloth.runveal.courserecommend.contract.DefaultDistance
import com.sloth.runveal.courserecommend.contract.LocationSelectionTarget
import com.sloth.runveal.map.LatLon
import com.sloth.runveal.network.dong.DongApi
import com.sloth.runveal.network.dong.DongResult
import com.sloth.runveal.ui.mvi.MviViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val TAG = "CourseRecommendDebug"

class CourseCreateViewModel : MviViewModel<CourseCreateIntent, CourseCreateState, CourseCreateEffect>(
    initialState = CourseCreateState(),
) {
    private val recommender = CourseRecommender()
    private val dongApi = DongApi()

    /** 진행 중인 행정동 조회 — 지도를 연달아 탭하면 앞선 요청을 버린다. */
    private var placeNameJob: Job? = null

    override suspend fun handleIntent(intent: CourseCreateIntent) {
        when (intent) {
            CourseCreateIntent.StartLocationClicked ->
                setState { copy(locationSelectionTarget = LocationSelectionTarget.Start) }

            CourseCreateIntent.EndLocationClicked ->
                setState { copy(locationSelectionTarget = LocationSelectionTarget.End) }

            CourseCreateIntent.CancelLocationSelection -> {
                placeNameJob?.cancel()
                setState {
                    copy(
                        locationSelectionTarget = LocationSelectionTarget.None,
                        pickedLocation = null,
                        pickedPlaceName = null,
                    )
                }
            }

            CourseCreateIntent.ConfirmLocationSelection -> setState {
                when (locationSelectionTarget) {
                    LocationSelectionTarget.Start -> copy(
                        startLocation = selectedPlaceName,
                        startLatLon = pickedLocation ?: startLatLon,
                        locationSelectionTarget = LocationSelectionTarget.None,
                        pickedLocation = null,
                        pickedPlaceName = null,
                    )
                    LocationSelectionTarget.End -> copy(
                        endLocation = selectedPlaceName,
                        endLocationIsDefault = false,
                        endLatLon = pickedLocation ?: endLatLon,
                        locationSelectionTarget = LocationSelectionTarget.None,
                        pickedLocation = null,
                        pickedPlaceName = null,
                    )
                    LocationSelectionTarget.None -> this
                }
            }

            is CourseCreateIntent.CurrentLocationResolved -> {
                val location = intent.location
                setState { copy(currentLocation = location) }
            }

            is CourseCreateIntent.MapLocationPicked -> {
                val location = intent.location
                // 옛 이름을 지우고 넣는다 — 안 지우면 새로 찍은 자리에 먼 동 이름이 잠깐 남는다.
                setState { copy(pickedLocation = location, pickedPlaceName = null) }
                lookUpPlaceName(location)
            }

            CourseCreateIntent.OpenFilterSheet -> setState { copy(showFilterSheet = true) }
            CourseCreateIntent.CloseFilterSheet -> setState { copy(showFilterSheet = false) }

            is CourseCreateIntent.SelectPresetDistance -> {
                val distance = intent.distance
                setState { copy(selectedDistance = distance, isCustomDistanceSelected = false) }
            }

            CourseCreateIntent.SelectCustomDistanceChip -> setState { copy(isCustomDistanceSelected = true) }

            is CourseCreateIntent.ChangeCustomDistanceIndex -> {
                val index = intent.index
                setState { copy(customDistanceIndex = index) }
            }

            is CourseCreateIntent.SetAvoidVisitedPreferred -> {
                val preferred = intent.preferred
                setState { copy(avoidVisitedPreferred = preferred) }
            }

            is CourseCreateIntent.ToggleFilter -> {
                val filter = intent.filter
                setState {
                    val filters = if (filter in selectedFilters) selectedFilters - filter else selectedFilters + filter
                    copy(selectedFilters = filters)
                }
            }

            CourseCreateIntent.ResetFilterSheet -> setState {
                copy(
                    selectedDistance = DefaultDistance,
                    isCustomDistanceSelected = false,
                    customDistanceIndex = DefaultCustomDistanceIndex,
                    avoidVisitedPreferred = true,
                    selectedFilters = emptySet(),
                )
            }

            CourseCreateIntent.ApplyFilterSheet -> setState { copy(showFilterSheet = false) }

            is CourseCreateIntent.RecommendClicked -> recommendRoutes(intent.currentLocation)
        }
    }

    /**
     * 탭한 자리의 이름을 받아 온다(`GET /api/v1/dong`) — 도로명이 있으면 도로명, 없으면 동 이름이다
     * ([DongResponse.roadOrDongName]). 못 받으면 상태를 건드리지 않아서 화면은 플레이스홀더를
     * 그대로 둔다 — 위치를 고르는 일 자체는 이름 없이도 되므로 오류로 다루지 않는다.
     *
     * 지도를 연달아 탭하면 앞선 요청을 취소하고, 그래도 늦게 도착한 응답은 좌표가 그대로인지
     * 확인한 뒤에만 반영한다 — 취소가 응답 처리 직전에 걸리면 엉뚱한 자리의 이름이 박힌다.
     */
    private fun lookUpPlaceName(location: LatLon) {
        placeNameJob?.cancel()
        placeNameJob = viewModelScope.launch {
            when (val result = dongApi.fetchDong(lat = location.lat, lon = location.lon)) {
                is DongResult.Success -> setState {
                    if (pickedLocation == location) copy(pickedPlaceName = result.dong.roadOrDongName) else this
                }

                DongResult.OutOfServiceArea -> Log.i(TAG, "서비스 지역 밖 — 좌표를 그대로 보여준다")

                is DongResult.Failure -> Log.w(TAG, "동 조회 실패 — ${result.debugMessage}")
            }
        }
    }

    /** `docs/api/API.md` §3.3 — B0 설정값으로 `/api/v1/routes`를 호출하고, 성공·실패 모두
     * [CourseRecommendResultHolder]에 publish한 뒤 결과 화면으로 넘어간다. `selectedFilters`는 화면
     * 라벨(한글)이라 서버 필터 코드(`PARK`/`RIVERSIDE`/`GENTLE_SLOPE`)와 1:1로 안 맞아서 일단 안 보낸다.
     * `end`는 지도에서 도착지를 직접 고른 경우에만 보낸다 — 안 고르면(기본값 "출발지로 돌아오기")
     * `endLatLon`이 null이라 자동으로 순환(LOOP) 코스가 된다(§3.3.1).
     *
     * 출발지는 **고른 값 → 버튼을 누른 순간 받은 위치([freshLocation]) → 화면에 들어올 때 받아 둔
     * 위치([CourseCreateState.currentLocation])** 순으로 정한다. 셋 다 없으면(권한 없음·위치 서비스
     * 꺼짐 등) [TEMP_START_LOCATION]으로 떨어진다 — 예전엔 가운데 단계가 없어서, 버튼을 누른 순간
     * 측위가 실패하면 진입 때 멀쩡히 받아 둔 위치를 두고 임시 좌표(성수동)로 갔다. */
    private suspend fun recommendRoutes(freshLocation: LatLon?) {
        val settings = currentState.toSettings(freshLocation)
        // `recommend()`의 폴백도 같은 순서로 해결된 값을 받아야 한다 — `settings.startLatLon`이
        // 이미 그 순서로 정해져 있으니 그대로 넘긴다.
        CourseRecommendResultHolder.publish(recommender.recommend(settings, settings.startLatLon))
        // 로딩을 보여주려고 기다리지 않는다 — 빠르면 빠른 대로 넘어간다. 예전엔 최소 노출 900ms를
        // 붙잡아 뒀는데(응답이 너무 빨라 Lottie 컴포지션이 뜨기도 전에 화면이 넘어가 로딩이 거의
        // 안 보인다는 이유), 서버가 1초 안에 답하는 지금은 그 900ms가 그대로 체감 지연이 된다 —
        // 로딩이 덜 보이는 쪽을 택한다(2026-12-12 사용자 지시).
        sendEffect(CourseCreateEffect.NavigateToResult)
    }

    /**
     * 지금 패널에 고른 조건을 그대로 추천 입력으로 옮긴다 — 결과 화면에서 조건을 다시 바꿀 때도 같은
     * 값을 이어서 쓴다([CourseRecommendSettings]).
     *
     * 출발지를 안 골랐으면 이번에 실제로 쓴 현재 위치를 박아 둔다 — 안 그러면 결과 화면에서 조건만
     * 바꿔 다시 받을 때 출발지가 비어 임시 좌표로 떨어진다.
     *
     * [freshLocation]은 추천 버튼을 누른 순간 받은 위치다(없을 수 있다).
     */
    private fun CourseCreateState.toSettings(freshLocation: LatLon?): CourseRecommendSettings = CourseRecommendSettings(
        selectedDistance = selectedDistance,
        isCustomDistanceSelected = isCustomDistanceSelected,
        customDistanceIndex = customDistanceIndex,
        avoidVisitedPreferred = avoidVisitedPreferred,
        selectedFilters = selectedFilters,
        // 파라미터 이름이 `currentLocation`이면 상태의 같은 이름 프로퍼티를 가려서(이 함수는
        // `CourseCreateState`의 확장이다) 폴백 단계가 하나 사라진 걸 눈치채기 어렵다 —
        // `freshLocation`으로 갈라 두면 세 단계가 그대로 보인다.
        startLatLon = startLatLon ?: freshLocation ?: currentLocation,
        endLatLon = endLatLon,
    )

}
