package com.sloth.runveal.ios

import com.sloth.runveal.chart.ElevationAxis
import com.sloth.runveal.chart.elevationAxisOf

/**
 * Swift가 쓰는 고도 그래프 Y축 계산 — [elevationAxisOf]를 그대로 감싼다. 계산식은 Android와 공유한다.
 *
 * 감싸는 이유는 [IosGeo]와 같다: `elevationAxisOf`는 **최상위 함수**라 Kotlin/Native가 파일 이름에서
 * 딴 클래스(`ElevationAxisKt`)에 매달아 내보낸다. 이 저장소의 Swift 코드에는 그렇게 부르는 선례가
 * 하나도 없고(공용 API는 전부 `object`를 거친다), **Swift는 CI에서만 컴파일**되므로 내보내진 이름을
 * 추측해 거는 건 한 바퀴를 날릴 위험이다. `object`로 감싸면 다른 브릿지와 똑같은 모양이 된다.
 */
object IosElevationAxis {

    /** 코스 고도의 최저·최고(m)로 Y축 하한·가운데·상한을 정한다. 규칙은 [elevationAxisOf]에 있다. */
    fun of(minElevationM: Double, maxElevationM: Double): ElevationAxis =
        elevationAxisOf(minElevationM = minElevationM, maxElevationM = maxElevationM)
}
