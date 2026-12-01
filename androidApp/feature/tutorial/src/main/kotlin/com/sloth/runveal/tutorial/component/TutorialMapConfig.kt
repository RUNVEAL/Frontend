package com.sloth.runveal.tutorial.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.sloth.runveal.core.map.DongOverlayGeoJson
import com.sloth.runveal.core.map.LocalMapState
import com.sloth.runveal.core.map.MapOverlayLevel
import com.sloth.runveal.dong.DongPolygonPart

/**
 * 일곱 단계가 **함께 쓰는 지도 하나**의 설정.
 *
 * **무대마다 지도를 따로 만들지 않는다.** 그렇게 두면 단계가 갈릴 때마다 `MapView`·GL 컨텍스트·
 * 스타일이 통째로 다시 서는데, 실측으로 첫 렌더까지 **480~940ms**가 걸렸다(에뮬레이터 Pixel 6 /
 * API 31). 전환(300ms)은 그보다 훨씬 짧아서 **화면이 다 밝아진 뒤에도 지도만 한참 검게 남았다가
 * 뒤늦게 채워진다** — 사용자가 "뚝뚝 끊긴다"고 한 게 이거다. 지도를 하나로 두면 전환에 지도
 * 초기화가 아예 없어서 옮길 카메라만 남는다.
 *
 * 지도는 [com.sloth.runveal.tutorial.TutorialScreen]이 쥐고, 무대는 [TutorialMapSetup]으로 자기
 * 단계가 어떻게 보여야 하는지만 선언한다 —
 * [MapLayers][com.sloth.runveal.core.map.MapLayers]로 선을 선언하는 것과 같은 방식이다. 카메라는
 * 무대가 [LocalMapState][com.sloth.runveal.core.map.LocalMapState]로 직접 옮긴다.
 */
@Stable
class TutorialMapConfig {

    /** 동 경계 오버레이. TU_06은 재생 중에 네 번 갈아 끼운다. */
    var dongOverlay by mutableStateOf<DongOverlayGeoJson?>(null)
        internal set

    /** 동 빛 이미지를 만드는 폴리곤 — [dongOverlay]와 짝이다. */
    var dongGlowPolygonParts by mutableStateOf<Map<String, List<DongPolygonPart>>>(emptyMap())
        internal set

    /** 가운데 큰 라벨이 붙을 동. */
    var mainDongCode by mutableStateOf<String?>(null)
        internal set

    /** 줌아웃해도 "줌인 상태" 밝기로 고정할지 — 코스 추천·러닝 중 화면의 규칙이다. */
    var keepZoomedInStyle by mutableStateOf(false)
        internal set
}

/** [TutorialScreen][com.sloth.runveal.tutorial.TutorialScreen] 안에서만 제공된다. */
val LocalTutorialMapConfig = staticCompositionLocalOf<TutorialMapConfig> {
    error("TutorialMapConfig가 제공되지 않았다. 튜토리얼 화면 안에서만 쓸 수 있다.")
}

/**
 * 지금 무대가 공유 지도에 바라는 모습. 단계가 갈리면 다음 무대가 자기 값으로 덮는다 — 주지 않은
 * 인자는 기본값(오버레이 없음·줌인 고정 끔)으로 되돌아가므로, 앞 단계가 켜 둔 게 남지 않는다.
 */
@Composable
fun TutorialMapSetup(
    dongOverlay: DongOverlayGeoJson? = null,
    dongGlowPolygonParts: Map<String, List<DongPolygonPart>> = emptyMap(),
    mainDongCode: String? = null,
    keepZoomedInStyle: Boolean = false,
    /** 홈의 보기 단위 토글이 쥐는 값. null이면 줌이 레이어 가시성을 정한다(홈 밖 화면의 규칙). */
    overlayLevel: MapOverlayLevel? = null,
) {
    val config = LocalTutorialMapConfig.current
    val mapState = LocalMapState.current
    // 합성이 끝난 뒤에 쓴다 — 그려지는 도중에 상태를 바꾸면 같은 프레임 안에서 다시 합성된다.
    SideEffect {
        config.dongOverlay = dongOverlay
        config.dongGlowPolygonParts = dongGlowPolygonParts
        config.mainDongCode = mainDongCode
        config.keepZoomedInStyle = keepZoomedInStyle
        mapState.overlayLevel = overlayLevel
    }
}

/**
 * 딤·말풍선·강조 링이 **함께** 떠오른 정도(0~1).
 *
 * 단계가 바뀌면 [com.sloth.runveal.tutorial.TutorialScreen]이 `기본 화면
 * [TutorialStyle.STAGE_BARE_MILLIS] → 디졸브 [TutorialStyle.ACCENT_DISSOLVE_MILLIS]`로 0에서 1까지
 * 올린다. 무대마다 따로 재면 셋이 따로 놀고, 무대 인자로 내리면 네 무대가 전부 같은 값을 한 단계씩
 * 더 받아 넘겨야 해서 화면이 깔아 준다.
 */
val LocalTutorialAccentAlpha = staticCompositionLocalOf { 1f }
