package com.sloth.runveal.core.map.internal.maplibre

import com.sloth.runveal.map.MapConfig
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection

/**
 * 러닝 중("이 코스로 러닝 시작") 지도에 그리는 추천 코스 안내선 — 흰색 점선 + 그 위에 반복되는
 * **진행 방향 화살표**다. [RecommendedRouteLayer]처럼 glow/selected로 여러 겹 두지는 않는다.
 *
 * **화살표를 넣은 이유는 겹치는 구간이다.** 같은 길을 두 번 지나는 코스에서는 점선만 봐서는 지금
 * 어느 쪽으로 가는 차례인지 알 수 없다. 턴바이턴 안내가 없어서 가진 단서가 그 점선 한 겹뿐이다.
 * 선을 따라 화살표를 깔면 두 겹이 서로 다른 방향을 가리켜 구분이 된다.
 *
 * ---
 * **⚠ 2026-12-02 보류. 디자인이 나오면 거기 맞춰 다시 만든다 — 이 구현은 그때까지 머지하지 않는다.**
 *
 * 그때 다시 알아내지 않아도 되게, 밖에서 눈으로 확인한 것을 남긴다.
 *
 * **아직 안 풀린 문제 — 이게 핵심이다.** 두 겹이 **거의 포개지는** 자리에서는 화살표가 →, ←로
 * 번갈아 찍혀 **오히려 헷갈린다.** 어느 화살표가 어느 겹의 것인지 눈으로 가를 수 없다. 두 겹이
 * 몇 px이라도 떨어져 있으면(평행한 다른 구간 등) 의도대로 잘 읽히는데, 포개지면 그렇지 않다.
 * [ensureArrowLayer]의 `iconAllowOverlap`을 끄는 건 **답이 아니다** — 한쪽만 남아 "어느 쪽 차례인지
 * 모름"이 되어 더 나빠진다. 풀려면 다른 축이 필요하고, 후보가 둘이다.
 *  - **(가) 아직 안 지난 구간에만 화살표를 그린다** — 그러면 포개진 자리에도 한 방향만 남는다.
 *    러닝 화면이 이미 `CourseProgressTracker`로 "코스를 실제로 지나간 만큼"을 세고 있어
 *    (`RecordingScreen`) 그 값을 쓰면 된다. **유력한 쪽이다.**
 *  - **(나) `iconOffset`으로 화살표를 선 옆으로 밀어** 두 겹을 떼어 놓는다.
 *
 * **2026-12-14 러닝 중 적용도 보류됐다 — 화살표는 추천 코스 화면으로 옮겼다**
 * ([RecommendedRouteLayer]). 안내선 흰 점선은 그대로고 화살표만 안 그린다([ensureLayers]에서
 * [ensureArrowLayer] 호출을 주석 처리한 한 줄이 전부다). 아래 내용은 되살릴 때 쓰라고 남긴다.
 *
 * 화살표가 2색이 됐지만 **(가)는 그대로 미해결이다.** 색이 갈리면 포개진 자리를
 * 눈으로 가를 여지가 생기긴 하는데, 같은 길을 두 번 지나는 코스는 두 겹이 **같은 구간이라 같은
 * 색**이다 — 애초에 문제가 되던 그 자리에서는 색이 단서가 되지 않는다.
 */
internal object CourseGuideLayer {
    private const val LINE_WIDTH_DP = 3f

    /** `lineWidth`의 배수 단위 — [대시, 간격]. 일반 점선보다 살짝 긴 대시, 간격은 촘촘하게. */
    private val LINE_DASH_PATTERN = arrayOf(1.4f, 0.5f)

    private val EMPTY_FEATURE_COLLECTION_JSON = FeatureCollection.fromFeatures(emptyList()).toJson()

    /** [density]는 화살표 비트맵을 만들 때만 쓴다([RouteDirectionArrow]) — 지금은 화살표를
     * 안 그리므로 쓰이지 않지만, 되살릴 때 호출부를 다시 고치지 않도록 인자는 남겨 둔다. */
    fun apply(style: Style, sourceId: String, geoJson: String?, colors: MapColors, density: Float) {
        var source = style.getSourceAs<GeoJsonSource>(sourceId)
        if (source == null) {
            source = GeoJsonSource(sourceId)
            style.addSource(source)
            ensureLayer(style, sourceId, colors, density)
        }
        source.setGeoJson(geoJson ?: EMPTY_FEATURE_COLLECTION_JSON)
    }

    private fun ensureLayer(style: Style, sourceId: String, colors: MapColors, density: Float) {
        val layerId = "$sourceId-line"
        if (style.getLayer(layerId) != null) return
        val layer = LineLayer(layerId, sourceId).withProperties(
            PropertyFactory.lineCap(Property.LINE_CAP_BUTT),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            PropertyFactory.lineColor(colors.courseGuide),
            PropertyFactory.lineWidth(LINE_WIDTH_DP),
            PropertyFactory.lineDasharray(LINE_DASH_PATTERN),
        )
        // "오늘 달린 길" 바로 위에 그린다 — Compose 효과 실행 순서에 기대지 않고 명시적으로 고정한다.
        if (style.getLayer(MapConfig.LAYER_VISITED_ROAD_LINE) != null) {
            style.addLayerAbove(layer, MapConfig.LAYER_VISITED_ROAD_LINE)
        } else {
            style.addLayer(layer)
        }
        // 화살표는 그리지 않는다 — 아래 [ensureArrowLayer]를 부르지 않는 것이 유일한 스위치다.
        // 되살리려면 이 줄의 주석을 풀면 된다(보류 사유는 이 파일 머리 주석).
        // ensureArrowLayer(style, sourceId, colors, density, above = layerId)
    }

    /**
     * 선을 따라 반복되는 진행 방향 화살표.
     *
     * **방향은 좌표 순서가 정한다** — MapLibre가 `symbolPlacement = line`에서 심볼을 선의 진행
     * 방향으로 눕히므로, 안내선 GeoJSON이 출발→도착 순서여야 화살표가 갈 길을 가리킨다(튜토리얼
     * TU_04에서 좌표를 뒤집어 달리는 방향을 바꾼 것과 같은 성질이다).
     *
     * 코스 경로는 **서버가 준 순서 그대로** 들어와서 뒤집을 필요가 없었다 — 실기에서 코스 진행
     * 0%로 출발점에 서서 보니 화살표가 코스가 뻗어 나가는 쪽을 가리키고, 돌아오는 겹은 출발점
     * 쪽을 가리켰다.
     *
     * **`iconAllowOverlap`을 켠다.** 겹치는 구간에서 두 겹의 화살표가 거의 같은 자리에 서로 다른
     * 방향으로 놓이는데, 끄면 MapLibre가 둘 중 하나만 남겨 **어느 쪽 차례인지 알 수 없게 된다** —
     * 그 자리를 읽히게 하려고 넣은 화살표라 둘 다 보여야 한다.
     */
    private fun ensureArrowLayer(style: Style, sourceId: String, colors: MapColors, density: Float, above: String) {
        val layerId = "$sourceId-arrow"
        if (style.getLayer(layerId) != null) return
        RouteDirectionArrow.ensureImages(style, colors, density)
        val layer = SymbolLayer(layerId, sourceId).withProperties(
            // 구간마다 실려 오는 `explored`로 두 이미지를 가른다 — 속성이 없는 피처는 새 길로 본다
            // (적립이 없는 사용자는 코스 전체가 새 길이고, 그게 맞는 표시다).
            PropertyFactory.iconImage(
                Expression.switchCase(
                    Expression.eq(Expression.get("explored"), Expression.literal(true)),
                    Expression.literal(RouteDirectionArrow.imageId(explored = true, placement = RouteDirectionArrow.Placement.LINE)),
                    Expression.literal(RouteDirectionArrow.imageId(explored = false, placement = RouteDirectionArrow.Placement.LINE)),
                ),
            ),
            PropertyFactory.symbolPlacement(Property.SYMBOL_PLACEMENT_LINE),
            // 지도를 돌려도 화살표가 선을 따라 눕는다 — viewport 정렬이면 지도 회전과 따로 논다.
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            PropertyFactory.symbolSpacing(RouteDirectionArrow.SPACING_DP),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        )
        style.addLayerAbove(layer, above)
    }

}
