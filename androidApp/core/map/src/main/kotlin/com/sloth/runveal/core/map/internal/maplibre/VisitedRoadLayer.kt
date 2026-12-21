package com.sloth.runveal.core.map.internal.maplibre

import com.sloth.runveal.core.map.MapOverlayLevel
import com.sloth.runveal.map.MapConfig
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection

/**
 * 가본 길 선 레이어 — 소스 1개 + LineLayer(코어, [glowColor]를 주면 글로우 2개 더). [sourceId]를
 * 호출하는 쪽이 넘겨서, 홈 지도의 누적 "가본 길"과 러닝 중 실시간 선(이미 가본 구간/새 구간)이 서로
 * 다른 소스·레이어를 쓰게 한다 — 레이어 ID는 소스 ID에서 그대로 파생시킨다([RecommendedRouteLayer]와
 * 같은 패턴). 블러·두께·줌 보간 값은 토큰에 없는 MapLibre 전용 튜닝이라 여기 상수로 유지한다.
 * [MapConfig.ZOOM_IN_THRESHOLD](줌인 러닝 포커스 전환 기준)보다 축소하면 숨긴다 — 그보다 축소된
 * 뷰는 동/시군구/시도 완주율 테두리를 보여주는 용도라 길 하나하나가 겹쳐 지저분해 보인다.
 */
internal object VisitedRoadLayer {
    /**
     * 글로우 폭(dp) — **코어가 굵어져도 그대로 둔다**(2026-12-21).
     *
     * 코어가 3dp였을 땐 양옆으로 6.5dp씩 번졌고 6dp가 된 지금은 5.0dp씩이다. 비율을 지키려면 32로
     * 올려야 하는데, 보이는 번짐의 크기는 폭보다 [GLOW_BLUR_DP](14dp)가 정해서 **올려도 더 밝아질
     * 뿐 넓어지지 않는다.** 실기로 보고 그대로 두기로 했다.
     */
    private const val GLOW_WIDTH_DP = 16f
    private const val GLOW_OPACITY = 0.45f
    private const val GLOW_BLUR_DP = 14f

    /**
     * 선 두께(dp) — **공통 값이다**([MAP_ROUTE_LINE_WIDTH_DP]). 2026-12-21에 사용자가 러닝 지도의
     * 선을 전부 같게 정하면서 3dp에서 올라왔다. 여기만 되돌리면 안내선과 어긋난다.
     *
     * **이 상수는 세 소스가 공유한다** — 러닝 중 "오늘 달린 길"/"새로 탐험한 길"뿐 아니라
     * **홈 지도의 누적 "가본 길"**(`SOURCE_VISITED_ROAD`)도 같이 굵어진다. 같은 길이 화면마다 다른
     * 두께로 보이지 않게 하려고 묶어 둔 것이다.
     */
    private val CORE_WIDTH_DP = MAP_ROUTE_LINE_WIDTH_DP
    private const val CORE_OPACITY = 1f

    private const val ZOOM_SMALL = 12.0
    private const val ZOOM_BASE = 16.0
    private const val SMALL_SCALE = 0.4f

    private val EMPTY_FEATURE_COLLECTION_JSON = FeatureCollection.fromFeatures(emptyList()).toJson()

    fun apply(
        style: Style,
        sourceId: String,
        geoJson: String?,
        coreColor: Int,
        glowColor: Int? = null,
        /** null이면 줌이 가시성을 정한다(홈 밖 화면) — [MapOverlayLevel] 참고. */
        overlayLevel: MapOverlayLevel? = null,
    ) {
        var source = style.getSourceAs<GeoJsonSource>(sourceId)
        if (source == null) {
            source = GeoJsonSource(sourceId)
            style.addSource(source)
            ensureLayers(style, sourceId, coreColor, glowColor)
        }
        source.setGeoJson(geoJson ?: EMPTY_FEATURE_COLLECTION_JSON)
        // 레이어는 처음 한 번만 만들어지므로(ensureLayers), 보기 단위가 바뀔 때는 줌 범위만 다시 맞춘다.
        updateZoomRange(style, sourceId, overlayLevel)
    }

    private fun updateZoomRange(style: Style, sourceId: String, overlayLevel: MapOverlayLevel?) {
        val minZoom = roadLayerMinZoom(overlayLevel)
        listOf("$sourceId-glow-outer", "$sourceId-glow-mid", "$sourceId-line").forEach { layerId ->
            style.getLayerAs<LineLayer>(layerId)?.minZoom = minZoom
        }
    }

    private fun ensureLayers(style: Style, sourceId: String, coreColor: Int, glowColor: Int?) {
        if (glowColor != null) {
            addLineLayerIfMissing(style, sourceId, "$sourceId-glow-outer", glowColor, GLOW_WIDTH_DP, GLOW_OPACITY, GLOW_BLUR_DP)
            addLineLayerIfMissing(style, sourceId, "$sourceId-glow-mid", glowColor, GLOW_WIDTH_DP / 2, GLOW_OPACITY, GLOW_BLUR_DP / 2)
        }
        addLineLayerIfMissing(style, sourceId, "$sourceId-line", coreColor, CORE_WIDTH_DP, CORE_OPACITY, 0f)
    }

    private fun addLineLayerIfMissing(style: Style, sourceId: String, layerId: String, colorInt: Int, widthDp: Float, opacity: Float, blurDp: Float) {
        if (style.getLayer(layerId) != null) return
        val layer = LineLayer(layerId, sourceId).withProperties(
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            PropertyFactory.lineColor(colorInt),
            PropertyFactory.lineWidth(zoomInterpolated(widthDp)),
            PropertyFactory.lineOpacity(opacity),
            PropertyFactory.lineBlur(zoomInterpolated(blurDp)),
        )
        layer.minZoom = MapConfig.ZOOM_IN_THRESHOLD.toFloat()
        style.addLayer(layer)
    }

    private fun zoomInterpolated(baseDp: Float): Expression = Expression.interpolate(
        Expression.linear(),
        Expression.zoom(),
        Expression.stop(ZOOM_SMALL, Expression.literal(baseDp * SMALL_SCALE)),
        Expression.stop(ZOOM_BASE, Expression.literal(baseDp)),
    )
}
