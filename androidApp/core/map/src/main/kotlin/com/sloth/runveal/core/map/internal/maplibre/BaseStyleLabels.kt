package com.sloth.runveal.core.map.internal.maplibre

import com.sloth.runveal.map.MapConfig
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory

/**
 * 기본 스타일(OpenFreeMap dark)에 내장된 라벨·경계선 중 무엇을 가릴지 정한다. 스타일이 로드된 직후
 * 한 번만 호출하면 된다.
 *
 *  - **지명 라벨·행정구역 경계선**: 모든 줌에서 숨긴다. 둘 다 동/시군구/시도 어느 줌에서든 우리
 *    자체 라벨·테두리와 겹쳐 보인다.
 *  - **도로 이름**: 숨기지 않는다. "지명 말고는 지도에 다 표기해 달라"는 사용자 요청으로 되살렸다.
 *    대신 글자만 한글로 바꿔 끼운다([useKoreanRoadNames]). 상수
 *    ([MapConfig.BASE_STYLE_ROAD_LABEL_LAYERS])는 되돌리기 쉽게 남겨 뒀다(iOS도 같은 상수를 쓴다).
 *
 * **알고 두는 것 — 동네 단위에서 도로 이름이 동 이름보다 또렷하다.** 베이스 스타일을
 * [MapConfig.ZOOM_IN_THRESHOLD] 아래에서 흐리게 까는 [BaseMapDimmer]는 **line·fill만** 건드리는데
 * 도로 이름은 symbol이라 딤이 안 걸린다. 실기에서 "GWANGNARU-RO 광나루로" 같은 글자가 동 이름·
 * 탐험률과 같은 밝기로 깔리는 걸 확인했고, **그대로 두기로 한 사용자 결정이다** — 먼저 다 켜 보고
 * 쓰면서 하나씩 줄여 나가기로 했다. 버그가 아니니 임의로 딤을 걸거나 줌을 자르지 않는다.
 */
internal object BaseStyleLabels {
    fun hide(style: Style) {
        (MapConfig.BASE_STYLE_PLACE_LABEL_LAYERS + MapConfig.BASE_STYLE_BOUNDARY_LAYERS).forEach { layerId ->
            style.getLayer(layerId)?.setProperties(PropertyFactory.visibility(Property.NONE))
        }
        useKoreanRoadNames(style)
    }

    /**
     * 도로 이름을 **한글만** 쓰게 바꾼다 — 사용자 결정이다.
     *
     * 기본 스타일은 `name:latin`과 `name:nonlatin`을 이어 붙여 그려서 `ACHASAN-RO 아차산로`,
     * `SEONGSUIL-RO 8-GIL 성수일로8길`처럼 한 줄에 두 번 적힌다. 우리 자체 라벨
     * ([PlaceLabelLayers])은 전부 `name` 하나만 쓰는데, 같은 길에서 기본 스타일 쪽이 자리를 먼저
     * 차지해 **우리 표기 의도가 가려졌다.** 글자를 바꿔 끼우는 것뿐이라 레이어 구성은 그대로다.
     */
    private fun useKoreanRoadNames(style: Style) {
        MapConfig.BASE_STYLE_ROAD_LABEL_LAYERS.forEach { layerId ->
            style.getLayer(layerId)?.setProperties(PropertyFactory.textField(Expression.get("name")))
        }
    }
}
