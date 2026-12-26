package com.sloth.runveal.result

import com.sloth.runveal.map.LatLon
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 러닝 중 주기적으로 갱신되는 **도로에 맞춰진 경로선** — `TrackingService`(androidMain)가 녹화 중
 * 일정 간격으로 [com.sloth.runveal.match.LocalRoadSnapper]로 깔아 [publish]한다. 지도 쪽
 * (`HomeScreen`)이 이 값이 있으면 원본 GPS 점 대신 이 경로로 "지금 달리는 선"을 그린다.
 *
 * 경로가 **조각 목록**인 이유: 선이 끊기는 자리가 있다. 2026-12-26 전에는 서버 매칭 결과에서
 * GPS와 동떨어진 부분을 잘라내느라([com.sloth.runveal.match.MatchedPathFilter]) 나뉘었는데, 지금은
 * **로컬 스냅이 이웃 구간으로 못 걸어간 자리**에서 나뉜다. 사유는 바뀌었지만 결론은 같다 — 다시
 * 이어 붙이면 그 구간을 직선으로 바꿔 그릴 뿐이라 조각째로 들고 다닌다.
 * (`MatchedPathFilter`는 **러닝 종료 시 서버 매칭에서 여전히 쓴다** — 없어진 게 아니다.)
 *
 * 다음 갱신이 올 때까지는 마지막 선을 그대로 유지한다 — 갱신 간격보다 짧은 주기로 다시 그리는 화면
 * 쪽이 그 사이엔 원본 점으로 자연스럽게 이어 그린다. 새 러닝을 시작하면 [clear]로 지난 러닝의 선이
 * 남지 않게 한다.
 */
object LiveMatchHolder {
    private val _state = MutableStateFlow<List<List<LatLon>>?>(null)
    val state: StateFlow<List<List<LatLon>>?> = _state.asStateFlow()

    fun publish(paths: List<List<LatLon>>) {
        _state.value = paths
    }

    fun clear() {
        _state.value = null
    }
}
