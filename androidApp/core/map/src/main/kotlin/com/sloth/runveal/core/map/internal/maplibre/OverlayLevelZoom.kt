package com.sloth.runveal.core.map.internal.maplibre

import com.sloth.runveal.core.map.MapOverlayLevel
import com.sloth.runveal.core.map.RegionTier
import com.sloth.runveal.map.MapConfig

/**
 * 보기 단위([MapOverlayLevel])를 레이어 줌 범위로 옮긴다.
 *
 * 숨길 때 가시성 프로퍼티가 아니라 줌 범위를 쓰는 이유: 이 레이어들은 원래부터 minZoom/maxZoom으로
 * 보이는 구간을 정하고 있다. 한 가지 방식으로 두면 "지금 왜 안 보이나"를 한 곳만 보고 알 수 있다.
 */

/** MapLibre가 쓰는 최대 줌보다 큰 값 — minZoom에 주면 영구히 숨고, maxZoom에 주면 상한이 없어진다. */
internal const val ZOOM_ABOVE_MAX = 30f

/** minZoom에 주면 하한이 없어지고(항상 보임), maxZoom에 주면 영구히 숨는다. */
internal const val ZOOM_BELOW_MIN = 0f

/**
 * 길 단위 전용 레이어(가본 길 선, 베이스 POI 라벨)의 minZoom.
 *
 * 길 단위면 줌아웃에서도 보여야 하므로 하한을 없애고, 동네 단위면 줌인에서도 숨어야 하므로 줌
 * 범위 밖으로 민다. null(홈 밖 화면)이면 예전처럼 줌인 구간에서만 보인다.
 */
internal fun roadLayerMinZoom(level: MapOverlayLevel?): Float = when (level) {
    MapOverlayLevel.Road -> ZOOM_BELOW_MIN
    MapOverlayLevel.Dong -> ZOOM_ABOVE_MAX
    null -> MapConfig.ZOOM_IN_THRESHOLD.toFloat()
}

/**
 * 동네 단위 전용 레이어(행정동 경계·채움·빛)의 maxZoom.
 *
 * 동네 단위면 줌인에서도 보여야 하므로 상한을 없앤다 — minZoom([MapConfig.SIGUNGU_SWITCH_ZOOM])은
 * 그대로 둬서 더 축소하면 시군구/시도로 넘어가는 계층은 유지한다. 길 단위면 숨긴다.
 */
internal fun dongLayerMaxZoom(level: MapOverlayLevel?): Float = when (level) {
    MapOverlayLevel.Dong -> ZOOM_ABOVE_MAX
    MapOverlayLevel.Road -> ZOOM_BELOW_MIN
    null -> MapConfig.ZOOM_IN_THRESHOLD.toFloat()
}

/**
 * 읍·면·동 레이어의 minZoom — 히스테리시스를 **임계값을 옮기는** 방식으로 만든다.
 *
 * 읍·면·동을 보는 중이면 경계가 [MapConfig.SIGUNGU_SHOW_ZOOM]이고(그 아래로 내려가야 시·군·구로
 * 넘어감), 시·군·구를 보는 중이면 [MapConfig.DONG_RESTORE_ZOOM]이다(그 위로 올라가야 돌아옴).
 * 값을 주석에 적지 않는다 — 사양이 바뀌며 이미 한 번 내려갔다. MapLibre의 줌 범위 메커니즘을 그대로 쓰므로 전환이
 * 지도에서 바로 일어나고, 앱이 드는 상태는 "지금 어느 단계인가"([RegionTier]) 하나뿐이다.
 *
 * 가시성 프로퍼티를 앱이 직접 토글하는 대안을 쓰지 않은 이유: 동 빛 이미지가 동마다 레이어를
 * 따로 만들어서(`dong-glow-img-<admCd2>`) 매번 접두사로 스타일 레이어를 훑어야 한다. 임계값
 * 방식이면 같은 숫자만 넣어 주면 된다.
 *
 * 홈이 아닌 화면(level == null)은 예전처럼 [MapConfig.SIGUNGU_SWITCH_ZOOM] 기준이다.
 */
internal fun dongLayerMinZoom(level: MapOverlayLevel?, tier: RegionTier): Float = when (level) {
    null -> MapConfig.SIGUNGU_SWITCH_ZOOM.toFloat()
    MapOverlayLevel.Road -> ZOOM_ABOVE_MAX
    MapOverlayLevel.Dong -> regionSwitchZoom(tier)
}

/**
 * 시·군·구 레이어의 maxZoom — 읍·면·동 레이어의 하한([dongLayerMinZoom])과 **같은 값**이어야 한다.
 * 어긋나면 그 사이 줌에서 둘이 같이 보이거나 둘 다 안 보인다.
 */
internal fun sigunguLayerMaxZoom(level: MapOverlayLevel?, tier: RegionTier): Float = when (level) {
    null -> MapConfig.SIGUNGU_SWITCH_ZOOM.toFloat()
    MapOverlayLevel.Road -> ZOOM_BELOW_MIN
    MapOverlayLevel.Dong -> regionSwitchZoom(tier)
}

/** 지금 단계에서 읍·면·동과 시·군·구를 가르는 줌 — 단계에 따라 움직인다(그게 히스테리시스다). */
private fun regionSwitchZoom(tier: RegionTier): Float = when (tier) {
    RegionTier.Dong -> MapConfig.SIGUNGU_SHOW_ZOOM.toFloat()
    RegionTier.Sigungu -> MapConfig.DONG_RESTORE_ZOOM.toFloat()
}
