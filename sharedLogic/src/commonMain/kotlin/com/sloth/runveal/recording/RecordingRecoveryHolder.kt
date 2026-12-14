package com.sloth.runveal.recording

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 끊긴 러닝을 복구해 저장했다는 사실 — 홈 화면이 이걸 보고 한 번 알린다.
 *
 * 복구 자체는 사용자에게 묻지 않고 그냥 한다(끊긴 지점까지 저장). 다만 **말은 해 줘야 한다** —
 * 기록 목록에 자기가 끝내지 않은 러닝이 소리 없이 생기면 그게 더 이상하고, 원인(배터리 절전)을
 * 짚어 줄 자리도 여기뿐이다.
 *
 * [consume]으로 비우는 1회성 값이다 — 홈에 돌아올 때마다 다시 뜨면 안 된다.
 */
object RecordingRecoveryHolder {
    private val _notice = MutableStateFlow<RecoveredRunNotice?>(null)
    val notice: StateFlow<RecoveredRunNotice?> = _notice.asStateFlow()

    fun publish(notice: RecoveredRunNotice) {
        _notice.value = notice
    }

    fun consume() {
        _notice.value = null
    }
}

/** 복구해서 저장한 러닝의 요약 — 알림 문구에 쓸 만큼만 담는다. */
data class RecoveredRunNotice(
    val trackId: String,
    val distanceMeters: Double,
    val elapsedMs: Long,
)
