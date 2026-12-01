package com.sloth.runveal.core.map.internal.maplibre

import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection

/**
 * 추천 코스 레이어 — 소스 1개 + LineLayer 3개(선택 안 된 코스, 선택된 코스 중 달려본 길, 선택된
 * 코스 중 새 길). 피처의 `selected`·`explored` 속성으로 필터링한다. 두께는 [VisitedRoadLayer]처럼
 * 토큰에 없는 MapLibre 전용 튜닝이라 여기 상수로 유지한다.
 *
 * **선택된 코스는 2색이다** — 이미 달려본 구간은 흰색(`map/road-today`), 아직 안 가본 구간은
 * 금색(`map/road-new`). 코스 썸네일이 이미 하던 분할을 지도에도 그대로 가져온 것이다.
 *
 * **글로우는 기본으로 안 그린다(2026-12-02 사용자 결정).** 추천 코스·코스 상세에서 "일단 다 빼
 * 달라"고 해서다 — 러닝 중 화면·홈 지도의 글로우는 그대로다.
 *
 * **다만 튜토리얼 TU_03은 같은 레이어를 쓰면서 글로우를 유지한다.** 그 무대도
 * `MapConfig.SOURCE_RECOMMENDED_ROUTE`로 코스 셋을 그리는데, 시안이 강조된 코스에 번짐을 깔고
 * 있어 같이 걷어내면 튜토리얼 컷이 달라진다. 그래서 [apply]가 **매번** 글로우 가시성을 정한다 —
 * 레이어를 만들 때 한 번 정하지 않는 이유는 [ensureLayers]가 소스를 처음 만들 때만 돌아서, 같은
 * 스타일에 두 화면이 번갈아 오면 먼저 온 쪽 설정이 굳어버리기 때문이다. 어느 화면이 그리든 마지막
 * [apply]가 정하게 두면 그 함정이 없다(세 화면이 동시에 떠 있지 않다).
 *
 * [sourceId]를 호출하는 쪽이 넘긴다 — 코스 추천 결과(여러 코스)와 코스 상세(코스 하나)가 서로 다른
 * 소스를 쓰게 해서, 두 화면의 Compose 생명주기가 전환 시점에 겹쳐도 한쪽의 레이어 정리가 다른 쪽이
 * 막 그린 선을 지워버리는 경합이 생기지 않게 한다. 레이어 ID는 소스 ID에서 그대로 파생시킨다.
 */
internal object RecommendedRouteLayer {
    private const val ALT_WIDTH_DP = 3f
    private const val ALT_OPACITY = 0.7f

    private const val CORE_WIDTH_DP = 4f

    private const val GLOW_WIDTH_DP = 12f
    private const val GLOW_OPACITY = 0.5f
    private const val GLOW_BLUR_DP = 10f

    private val EMPTY_FEATURE_COLLECTION_JSON = FeatureCollection.fromFeatures(emptyList()).toJson()

    /** [withGlow]는 튜토리얼만 켠다 — 위 주석 참고. */
    fun apply(style: Style, sourceId: String, routeGeoJson: String?, colors: MapColors, withGlow: Boolean) {
        var source = style.getSourceAs<GeoJsonSource>(sourceId)
        if (source == null) {
            source = GeoJsonSource(sourceId)
            style.addSource(source)
            ensureLayers(style, sourceId, colors)
        }
        source.setGeoJson(routeGeoJson ?: EMPTY_FEATURE_COLLECTION_JSON)
        style.getLayer("$sourceId-selected-glow")?.setProperties(
            PropertyFactory.visibility(if (withGlow) Property.VISIBLE else Property.NONE),
        )
    }

    private fun ensureLayers(style: Style, sourceId: String, colors: MapColors) {
        addLineLayerIfMissing(
            style = style,
            sourceId = sourceId,
            layerId = "$sourceId-alt",
            colorInt = colors.recommendedRouteAlt,
            widthDp = ALT_WIDTH_DP,
            opacity = ALT_OPACITY,
            blurDp = 0f,
            selected = false,
            // 비선택 코스는 2색으로 안 가른다 — 회색 한 줄이라 `explored`를 안 본다.
            explored = null,
        )
        // 글로우는 2색을 가르지 않는다 — 코스 전체 아래 한 겹으로 깔린다(시안도 그렇다).
        addLineLayerIfMissing(
            style = style,
            sourceId = sourceId,
            layerId = "$sourceId-selected-glow",
            colorInt = colors.recommendedRouteSelectedGlow,
            widthDp = GLOW_WIDTH_DP,
            opacity = GLOW_OPACITY,
            blurDp = GLOW_BLUR_DP,
            selected = true,
            explored = null,
        )
        // 달려본 길을 먼저 깔고 새 길을 위에 올린다 — 두 구간이 한 점에서 만나는 자리에서
        // 금색이 이기게 해, "여기부터 새 길"이 끊겨 보이지 않는다.
        addLineLayerIfMissing(
            style = style,
            sourceId = sourceId,
            layerId = "$sourceId-selected-explored",
            colorInt = colors.recommendedRouteSelectedExplored,
            widthDp = CORE_WIDTH_DP,
            opacity = 1f,
            blurDp = 0f,
            selected = true,
            explored = true,
        )
        addLineLayerIfMissing(
            style = style,
            sourceId = sourceId,
            layerId = "$sourceId-selected",
            colorInt = colors.recommendedRouteSelected,
            widthDp = CORE_WIDTH_DP,
            opacity = 1f,
            blurDp = 0f,
            selected = true,
            explored = false,
        )
    }

    private fun addLineLayerIfMissing(
        style: Style,
        sourceId: String,
        layerId: String,
        colorInt: Int,
        widthDp: Float,
        opacity: Float,
        blurDp: Float,
        selected: Boolean,
        /** null이면 `explored`를 안 보고 `selected`만으로 거른다. */
        explored: Boolean?,
    ) {
        if (style.getLayer(layerId) != null) return
        val layer = LineLayer(layerId, sourceId).withProperties(
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            PropertyFactory.lineColor(colorInt),
            PropertyFactory.lineWidth(widthDp),
            PropertyFactory.lineOpacity(opacity),
            PropertyFactory.lineBlur(blurDp),
        )
        val selectedFilter = Expression.eq(Expression.get("selected"), Expression.literal(selected))
        layer.setFilter(
            if (explored == null) {
                selectedFilter
            } else {
                Expression.all(selectedFilter, Expression.eq(Expression.get("explored"), Expression.literal(explored)))
            },
        )
        style.addLayer(layer)
    }
}
