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
 * 러닝 중("이 코스로 러닝 시작") 지도에 그리는 추천 코스 안내선 — 회색 실선 + 그 위에 **진행 방향
 * 화살표**다. [RecommendedRouteLayer]처럼 glow/selected로 여러 겹 두지는 않는다.
 *
 * **화살표를 넣은 이유는 겹치는 구간이다.** 같은 길을 두 번 지나는 코스에서는 선만 봐서는 지금
 * 어느 쪽으로 가는 차례인지 알 수 없다. 턴바이턴 안내가 없어서 가진 단서가 그 선 한 겹뿐이다.
 *
 * ## 이 레이어가 받는 GeoJSON은 추천 결과 화면과 **같은 빌더가 만든다**
 * `RecordingScreen`이 `buildRecommendedRouteGeoJson(...)`을 그대로 부른다 — 즉 화살표 Point
 * 피처(`arrow`/`bearing`/`distanceM`/`explored`)가 **이미 실려 온다.** 여기서 하는 일은 그걸 그릴
 * 심볼 레이어를 만드는 것뿐이고, **자리와 방위각이 추천 결과 화면과 저절로 일치한다**(같은
 * `RouteArrowPoints` 결과다). 따로 계산하지 마라.
 *
 * ## 지나간 구간에는 안 그린다 (2026-12-21 사용자 요청)
 * 화살표 레이어 필터가 `distanceM > passedMeters`다 — [setPassedMeters]. **이게 오래 미해결이던
 * 겹침 문제의 답이기도 하다**: 아래 기록의 후보 (가)가 요청으로 확정된 것이고, 포개진 자리에
 * 한 방향만 남아 "어느 쪽 차례인지" 혼동이 사라진다.
 *
 * ---
 * ### 예전 기록 — 두 겹이 포개지는 자리 (2026-12-02)
 * 두 겹이 **거의 포개지는** 자리에서는 화살표가 →, ←로 번갈아 찍혀 **오히려 헷갈렸다.**
 * [ensureArrowLayer]의 `iconAllowOverlap`을 끄는 건 답이 아니다 — 한쪽만 남아 "어느 쪽 차례인지
 * 모름"이 되어 더 나빠진다. 후보가 둘이었다.
 *  - **(가) 아직 안 지난 구간에만 화살표를 그린다** — **2026-12-21 사용자 요청으로 확정, 구현됐다.**
 *  - **(나) `iconOffset`으로 화살표를 선 옆으로 밀어** 두 겹을 떼어 놓는다 — **안 쓴다.** 그 뒤
 *    화살표가 `symbolPlacement = point`로 바뀌어 **간격과 위상을 코드가 직접 정하게 됐고**
 *    ([com.sloth.runveal.guide.RouteArrowPoints]), 겹침 구간에서 두 가닥을 100m 엇갈려 깔아
 *    포개짐 자체가 없어졌다. 옆으로 밀 이유가 남지 않았다.
 */
internal object CourseGuideLayer {
    /**
     * 안내선 두께(dp) — **화살표 폭에 묶는다. 숫자를 따로 박지 마라.**
     *
     * 처음엔 "지나간 길"(`VisitedRoadLayer`의 3dp)과 같게 가려 했는데, 화살표가 6dp라 **선보다
     * 두 배 넓어 날개가 좌우로 1.5dp씩 삐져나왔다.** 2026-12-21 사용자가 **"선은 추천 코스랑
     * 동일하게"** 로 정해서 [RecommendedRouteLayer]와 같은 방식이 됐다 — 거기도 선 폭이
     * [RouteDirectionArrow.SIZE_DP]에 묶여 있고, 2026-12-16의 "선이 화살표 끝에 딱 붙어야 한다"가
     * 그대로 적용된 셈이다.
     *
     * 묶어 두면 **화살표 크기를 바꿔도 선이 저절로 따라온다** — 따로 적어 두면 둘이 조용히 어긋난다.
     *
     * 2026-12-21에 "오늘 달린 길"까지 같은 값이 되면서 [MAP_ROUTE_LINE_WIDTH_DP] 한 곳으로 모았다 —
     * 유래(화살표 폭)와 지금 이 값을 공유하는 선 전부가 거기 적혀 있다.
     */
    private val LINE_WIDTH_DP = MAP_ROUTE_LINE_WIDTH_DP

    private val EMPTY_FEATURE_COLLECTION_JSON = FeatureCollection.fromFeatures(emptyList()).toJson()

    /**
     * [passedMeters]는 코스를 실제로 지나간 거리(`CourseProgressTracker.passedMeters`)다 — 그보다
     * 뒤에 있는 화살표는 안 그린다.
     *
     * **[setPassedMeters]와 실행 순서가 어긋나도 괜찮게 만들어 뒀다.** 여기서도 필터를 걸고,
     * [setPassedMeters]는 레이어가 없으면 아무것도 안 한다 — 둘 중 뭐가 먼저 돌아도 결과가 같다.
     * (이 파일은 레이어 순서에서도 Compose 효과 실행 순서에 안 기댄다. 아래 `addLayerAbove` 참고.)
     */
    fun apply(
        style: Style,
        sourceId: String,
        geoJson: String?,
        colors: MapColors,
        density: Float,
        passedMeters: Double,
    ) {
        var source = style.getSourceAs<GeoJsonSource>(sourceId)
        if (source == null) {
            source = GeoJsonSource(sourceId)
            style.addSource(source)
            ensureLayers(style, sourceId, colors, density)
        }
        source.setGeoJson(geoJson ?: EMPTY_FEATURE_COLLECTION_JSON)
        setPassedMeters(style, sourceId, passedMeters)
    }

    /**
     * 지나간 만큼을 반영해 **필터만** 갱신한다 — 매초 불린다.
     *
     * GeoJSON을 다시 만들지 않는 게 요점이다. 코스는 러닝 내내 안 바뀌는데 매초 다시 만들면 긴
     * 코스에서 파싱 비용만 든다. 바뀌는 건 숫자 하나뿐이라 필터만 다시 건다.
     *
     * 레이어가 아직 없으면 아무것도 안 한다 — [apply]가 만들 때 같은 값으로 걸어 준다.
     */
    fun setPassedMeters(style: Style, sourceId: String, passedMeters: Double) {
        style.getLayerAs<SymbolLayer>("$sourceId-arrow")?.setFilter(arrowFilter(passedMeters))
    }

    /** `arrow` 속성으로 선 피처를 걸러 내고, 그중 **아직 안 지난** 것만 남긴다. */
    private fun arrowFilter(passedMeters: Double): Expression = Expression.all(
        Expression.eq(Expression.get("arrow"), Expression.literal(true)),
        Expression.gt(Expression.get("distanceM"), Expression.literal(passedMeters)),
    )

    private fun ensureLayers(style: Style, sourceId: String, colors: MapColors, density: Float) {
        val layerId = "$sourceId-line"
        if (style.getLayer(layerId) != null) return
        val layer = LineLayer(layerId, sourceId).withProperties(
            // 실선이라 ROUND다 — 점선이던 시절엔 대시 끝을 각지게 두려고 BUTT였는데, 실선에서
            // BUTT를 쓰면 꺾이는 자리마다 이음매가 패여 보인다.
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            PropertyFactory.lineColor(colors.courseGuide),
            PropertyFactory.lineWidth(LINE_WIDTH_DP),
        )
        // "오늘 달린 길" 바로 위에 그린다 — Compose 효과 실행 순서에 기대지 않고 명시적으로 고정한다.
        if (style.getLayer(MapConfig.LAYER_VISITED_ROAD_LINE) != null) {
            style.addLayerAbove(layer, MapConfig.LAYER_VISITED_ROAD_LINE)
        } else {
            style.addLayer(layer)
        }
        ensureArrowLayer(style, sourceId, colors, density, above = layerId)
    }

    /**
     * 안내선 위 진행 방향 화살표.
     *
     * **자리와 방위각은 피처에 실려 온다** — `symbolPlacement = point` + `iconRotate(bearing)`으로
     * 그대로 꽂기만 한다([com.sloth.runveal.guide.RouteArrowPoints]). `line` 배치에 맡기지 않는
     * 이유는 그쪽 주석에 있다(왕복 구간 위상이 코스마다 복불복이고, 코너에서 두 세그먼트의 평균
     * 방향으로 눕는다).
     *
     * **단색이다.** 추천 결과 화면은 `explored`로 2색을 가르는데 여기는 안 가른다 — 사용자가 준
     * 에셋이 하나다([RouteDirectionArrow.Tint]).
     *
     * **대비**(배경 `bg.map` neutral900 기준):
     * ```
     *  화살표 neutral50 vs 안내선 neutral600    4.70:1   <- 화살표가 선 안에 꽉 들어찬다
     *  안내선 neutral600 vs 지도 배경            3.57:1
     * ```
     * 화살표 폭(6dp)과 선 폭이 같아져서 **배경과 직접 맞닿는 자리가 없다** — 선 위 대비만 보면 된다.
     *
     * **`iconAllowOverlap`을 켠다.** 겹치는 구간에서 두 겹의 화살표가 가까운 자리에 놓이는데,
     * 끄면 MapLibre가 둘 중 하나만 남겨 **어느 쪽 차례인지 알 수 없게 된다.**
     */
    private fun ensureArrowLayer(style: Style, sourceId: String, colors: MapColors, density: Float, above: String) {
        val layerId = "$sourceId-arrow"
        if (style.getLayer(layerId) != null) return
        RouteDirectionArrow.ensureImages(style, colors, density)
        val layer = SymbolLayer(layerId, sourceId).withProperties(
            PropertyFactory.iconImage(
                RouteDirectionArrow.imageId(RouteDirectionArrow.Tint.RUNNING, RouteDirectionArrow.Placement.POINT),
            ),
            PropertyFactory.symbolPlacement(Property.SYMBOL_PLACEMENT_POINT),
            PropertyFactory.iconRotate(Expression.get("bearing")),
            // ⚠ **생략하지 마라. 기본값(`auto`)이 배치 방식마다 다르다.**
            // ```
            //  symbolPlacement = line    auto -> map       (생략해도 선을 따라간다)
            //  symbolPlacement = point   auto -> viewport  (화면 기준! 지도를 돌리면 길을 안 따라간다)
            // ```
            // 지도 회전이 켜져 있어야 드러나서 **실기로도 놓치기 쉽다**(2026-12-20 iOS에서 발견).
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        )
        // 아직 아무것도 안 지난 상태로 시작한다 — 실제 값은 [apply]가 곧바로 덮어쓴다.
        layer.setFilter(arrowFilter(0.0))
        style.addLayerAbove(layer, above)
    }
}
