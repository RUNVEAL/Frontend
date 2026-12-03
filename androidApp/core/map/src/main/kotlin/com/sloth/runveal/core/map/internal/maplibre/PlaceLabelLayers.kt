package com.sloth.runveal.core.map.internal.maplibre

import com.sloth.runveal.map.MapConfig
import com.sloth.runveal.map.PlaceLabelSpec
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.PropertyValue
import org.maplibre.android.style.layers.SymbolLayer

/**
 * **장소 이름**을 띄운다 — 역·정류장·주차장, 카페·약국·병원, 공원·경기장, 음식점·은행·학교,
 * 미술관·종교시설, 그리고 강·산·큰길.
 *
 * **줌 구분이 없다** — 어느 분류를 띄울지는 공용 데이터([MapConfig.PLACE_LABEL_SPECS])가 정하고
 * 거기 `minZoom`이 전부 0이다(2026-12-03 사용자 지시). 여기선 그걸 MapLibre 레이어로 옮기기만
 * 한다(iOS는 같은 데이터로 NSPredicate를 만든다). **줌 단계를 되살리려면 이 파일이 아니라 그
 * 공용 데이터를 고친다.**
 *
 * **베이스 스타일(`openfreemap/dark`)에는 이 레이어들이 아예 없다.** 스타일의 심볼 레이어는
 * `water_name`·`highway_name_*`·`place_*`뿐이고, 그중 우리가 숨기는 것 말고 남는 건 호수 이름
 * 하나다. 타일 소스에는 데이터가 다 들어 있어서([BaseStyleDarkCorrection]이 없는
 * `landcover_grass`를 추가하는 것과 같은 방식) 레이어를 직접 꽂는다.
 *
 * **라벨 충돌**: 우리 동/시군구 라벨이 이겨야 한다. 두 가지로 받친다.
 *  1. 이 레이어들을 **스타일 로드 직후** 올린다 — 동 라벨은 그 뒤 effect에서 올라와 위에 쌓인다.
 *     심볼 배치는 위 레이어부터 진행되므로 위에 있는 동 라벨이 자리를 먼저 차지한다.
 *  2. 상수 [MapConfig.PLACE_LABEL_SORT_KEY]를 큰 값으로 준다. sortKey는 **낮은 쪽이 먼저
 *     배치**되는데 동 라벨은 `-탐험률`(최소 -100), 메인 동 라벨은 -1000이다. sortKey가 레이어를
 *     넘어 비교되면 우리 라벨이 이기고, 레이어 안에서만 비교되면 아무 변화도 없다.
 *
 * **그리는 순서는 반대다** — 동 채움·테두리·빛 이미지는 [DongOverlayLayer]가 **이 레이어들 아래에**
 * 끼워 넣어서(`addLayerBelow`) 글자를 덮지 않게 한다. 여기서 올리는 순서를 바꾸면 그쪽 앵커
 * (`PLACE_LABEL_SPECS.first()`)가 가리키는 레이어가 달라지니 같이 봐야 한다.
 *
 * `textAllowOverlap`은 켜지 않는다 — 켜면 "겹칠 때 탐험률 높은 동만 남긴다"는 규칙이 깨진다.
 */
internal object PlaceLabelLayers {

    private val LABEL_FONT = arrayOf("Noto Sans Regular")

    private const val LABEL_HALO_WIDTH_DP = 1.2f

    /** 스타일 로드 직후 한 번만 부르면 된다 — 줌 범위는 레이어 자체에 박혀 있어 다시 맞출 게 없다
     * (지금은 하한이 전부 0이라 더더욱 다시 맞출 게 없다). */
    fun show(style: Style, colors: MapColors) {
        MapConfig.PLACE_LABEL_SPECS.forEach { spec ->
            if (style.getLayer(spec.layerId) != null) return@forEach
            style.addLayer(buildLayer(spec, colors))
        }
    }

    private fun buildLayer(spec: PlaceLabelSpec, colors: MapColors): SymbolLayer {
        val props = mutableListOf<PropertyValue<*>>(
            PropertyFactory.textField(Expression.get("name")),
            PropertyFactory.textFont(LABEL_FONT),
            PropertyFactory.textSize(spec.textSizeSp.toFloat()),
            PropertyFactory.textLetterSpacing(MapConfig.MAP_LABEL_LETTER_SPACING_EM.toFloat()),
            PropertyFactory.textColor(colors.poiLabel),
            PropertyFactory.textHaloColor(colors.poiLabelHalo),
            PropertyFactory.textHaloWidth(LABEL_HALO_WIDTH_DP),
            // 아이콘은 그리지 않으므로 글자를 그 자리에 중앙 정렬한다 — 오프셋을 줄 기준점이 없다.
            PropertyFactory.textAllowOverlap(false),
            PropertyFactory.symbolSortKey(Expression.literal(MapConfig.PLACE_LABEL_SORT_KEY.toFloat())),
        )
        if (spec.alongLine) {
            // 강·도로는 선이라 글자를 선 위에 눕힌다 — 점 배치로 두면 선 한가운데에 한 번만 찍힌다.
            props += PropertyFactory.symbolPlacement(Property.SYMBOL_PLACEMENT_LINE)
        }

        val layer = SymbolLayer(spec.layerId, MapConfig.SOURCE_BASE_STYLE).withProperties(*props.toTypedArray())
        layer.setSourceLayer(spec.sourceLayer)
        layer.setFilter(classFilter(spec))
        // 0이면 하한이 없는 것과 같다 — MapLibre의 기본 minzoom이 0이다. 필드를 남겨 둔 건 줌
        // 단계를 되살릴 때 구조를 다시 만들지 않아도 되게 하기 위해서다.
        layer.minZoom = spec.minZoom.toFloat()
        return layer
    }

    /**
     * [PlaceLabelSpec.field]가 [PlaceLabelSpec.values] 중 하나이고 이름이 있는 것만.
     *
     * `Expression.`in`()` 대신 eq를 or로 묶는다 — 백틱이 필요한 이름이라 읽기 나쁘고, 버전에 따라
     * 인자 형태가 달라 조용히 안 맞을 수 있다([BaseStyleLabels]와 같은 기준).
     */
    private fun classFilter(spec: PlaceLabelSpec): Expression = Expression.all(
        Expression.has("name"),
        Expression.any(
            *spec.values
                .map { Expression.eq(Expression.get(spec.field), Expression.literal(it)) }
                .toTypedArray(),
        ),
    )
}
