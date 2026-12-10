package com.sloth.runveal.data.local

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 러닝 기록과 그 적립이 바뀔 때마다 올라가는 번호 — **"DB를 다시 읽어라"는 신호 하나**다.
 *
 * 홈 지도의 "가본 길"·동 탐험률·마이페이지 누적 거리는 전부 DB를 읽어 만든 값이라, 기록이 늘면
 * 다시 읽어야 한다. 예전엔 그 신호로 [com.sloth.runveal.result.TrackResultHolder]를 썼는데,
 * 그건 **"방금 끝난 러닝의 결과"**라서 앱에서 직접 뛴 경우에만 올라온다 — Health Connect로
 * 가져온 기록은 DB에 제대로 들어가고도 홈이 그대로였다(2026-12-07 제보).
 *
 * 역할을 가른다: `TrackResultHolder`는 **결과 화면이 뭘 그릴지**, 이 번호는 **읽는 쪽이 다시
 * 읽어야 하는지**다. 기록을 쓰는 경로가 늘어날 때(워치 동기화 등) 여기만 올려 주면 읽는 쪽은
 * 손댈 게 없다.
 *
 * ## 행마다 올리지 않는다
 * **작업 하나가 끝날 때 한 번만** 올린다(러닝 저장+매칭 한 번, 가져오기 전체 한 번). 마이페이지는
 * 홈 Map Shell **안의 탭**이라 가져오는 동안에도 홈이 composition에 살아 있어서, 행마다 올리면
 * 90일치를 가져오는 내내 동 오버레이를 수십 번 다시 만든다(한 번에 몇 초짜리다).
 *
 * 그래서 [TrackLocalStore]가 쓰기마다 자동으로 올리지 않는다 — 쓰는 쪽이 "작업이 끝났다"를
 * 아는 유일한 자리라 거기서 부른다.
 *
 * ## 지금은 Android만 쓴다
 * iOS에는 Health Connect 가져오기가 없어 드러날 경로가 아직 없다(2026-12-07 보류 결정). 다만
 * iOS 홈도 구조가 같아서(`HomeMapDataModel.swift`가 `watchTrackResult` 구독) 샘플 GPX 불러오기나
 * 워치 동기화가 붙으면 같은 문제가 난다 — 그때 iOS 쪽에서 이 번호를 올리고 구독하면 된다.
 * **이 파일이 commonMain에 있는 건 그 자리를 비워 두려는 것**이고, iOS 동작은 지금 그대로다.
 *
 * ## 프로세스가 새로 뜨면 0부터다
 * DB와 달리 이 번호는 안 남는다. 그래도 되는 이유는 **한 프로세스 안에서 "내가 읽은 뒤에
 * 바뀌었나"만 보면 되기 때문**이다 — 앱이 새로 뜨면 스플래시가 어차피 처음부터 다시 읽는다.
 */
object TrackStoreVersion {
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    /** 기록을 쓰는 작업이 **끝났을 때** 부른다. */
    fun bump() {
        _version.value += 1
    }
}
