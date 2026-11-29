package com.sloth.runveal.chart

import kotlin.math.ceil
import kotlin.math.floor

/**
 * 고도 그래프의 Y축 — 하한·상한과 가운데 값. 라벨은 이 셋이다(아래에서 위로 [minM], [midM], [maxM]).
 *
 * [midM]은 **항상 5의 배수**다 — 두 경계가 10의 배수라 차도 10의 배수이고, 그 절반은 5의 배수가
 * 된다(0 하한 보호로 0~30이 되는 경우도 15다). 그래서 정수로 표시해도 값이 깎이지 않는다.
 */
data class ElevationAxis(val minM: Double, val maxM: Double, val midM: Double)

/** 축 경계를 맞추는 단위 — 최저는 내림, 최고는 올림. */
private const val SNAP_M = 10.0

/** 평지가 과장돼 보이지 않게 두는 최소 범위. */
private const val MIN_RANGE_M = 30.0

/**
 * 코스 고도의 최저·최고로 Y축을 정한다.
 *
 *  1. [minElevationM]은 [SNAP_M] 단위로 내리고, [maxElevationM]은 올린다.
 *  2. 그 범위가 [MIN_RANGE_M]보다 좁으면 **하한을 내려서** 넓힌다 — 평지가 과장돼 보이지 않게.
 *
 * 부족분을 위아래로 반씩 나누지 않는 이유: 반씩 나누면 두 경계가 10m 배수에서 벗어난다(20~40이
 * 15~45가 된다). 스냅된 두 값의 차는 늘 10의 배수라, 아래로만 넓히면 격자가 유지된다.
 *
 * **점 목록이 아니라 원시 최저·최고를 받는다** — 고도 점 모델이 플랫폼마다 달라서(iOS는 `iosMain`에
 * 있다) 공용 함수가 그 타입을 받을 수 없다. 양쪽이 각자 자기 모델에서 최저·최고를 구해 넘긴다.
 *
 * 비어 있는 데이터는 여기서 다루지 않는다 — 그릴 게 없으면 부르는 쪽이 **그래프 영역을 숨긴다.**
 */
fun elevationAxisOf(minElevationM: Double, maxElevationM: Double): ElevationAxis {
    var low = floor(minElevationM / SNAP_M) * SNAP_M
    var high = ceil(maxElevationM / SNAP_M) * SNAP_M
    if (high - low < MIN_RANGE_M) {
        low = high - MIN_RANGE_M
        // 사양에 없어 공통 세션이 정한 보호: 하한이 0 아래로 내려가면 0에서 멈추고 부족분을 위로
        // 넓힌다. 해수면 근처 코스에서 음수 고도 라벨이 뜨는 건 틀린 화면이다.
        if (low < 0.0) {
            low = 0.0
            high = MIN_RANGE_M
        }
    }
    return ElevationAxis(minM = low, maxM = high, midM = (low + high) / 2.0)
}
