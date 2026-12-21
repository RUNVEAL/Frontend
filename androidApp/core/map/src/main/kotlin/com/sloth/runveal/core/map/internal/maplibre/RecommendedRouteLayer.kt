package com.sloth.runveal.core.map.internal.maplibre

import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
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
    /** 비선택 코스 두께(dp) — **선택된 코스를 20으로 굵힌 뒤에도 3 그대로 간다(2026-12-16 확정).**
     * 6.7배 차이지만 그게 의도다. [CORE_WIDTH_DP]를 줄일 때 비례해서 같이 줄이지 마라. */
    private const val ALT_WIDTH_DP = 3f
    private const val ALT_OPACITY = 0.7f

    /**
     * 선택된 코스 본선 두께(dp) — **화살표 직각 폭과 같다. 숫자를 따로 박지 마라.**
     *
     * 사용자가 "선이 화살표 끝에 딱 붙어야 한다"고 정했다(2026-12-16). 20dp였을 땐 양옆 3dp씩
     * 여유가 떠 보였다. 그 뒤 화살표가 피그마 원본 크기(6dp)로 내려가면서 선도 **6dp**가 됐다 —
     * 이 식 덕에 따로 고칠 게 없었다. [MAP_ROUTE_LINE_WIDTH_DP]에 묶어 두면 **화살표 크기를 바꿔도
     * 선이 저절로 따라온다** — 따로 적어 두면 둘이 조용히 어긋난다. 2026-12-21에 러닝 지도의 선들이
     * 전부 같은 값이 되면서 그 상수로 모았다.
     *
     * 왜 같은 값이 되는지: 시안은 위를 가리키는 viewBox 6 x 5.0004이고 스케일 기준이
     * "긴 변 6단위 = `SIZE_DP`"다. `iconRotate`가 진행 방향으로 돌리면 **진행 방향에 직각인 쪽이
     * 그 6단위**가 되어 **직각 폭 = `SIZE_DP`**다. 진행 방향 길이는 5.0004단위(1:1에서 5.0dp)로
     * 따로 간다.
     *
     * 더 줄이면 날개가 선 밖으로 비어져 나온다 — 화살표는 선 위에서 대비 2.3:1인데 어두운 지도
     * 배경 위에선 7.0:1이라, 삐져나온 부분이 묻히는 게 아니라 **튀어 보인다.** 이 값이 하한이다.
     */
    private val CORE_WIDTH_DP = MAP_ROUTE_LINE_WIDTH_DP

    /** 글로우는 본선에서 파생시킨다 — 본선보다 좁아지면 뒤로 숨어 안 보인다. 추천 결과 화면은
     * 글로우를 안 켜지만 **튜토리얼이 켜서**, 따라 올리지 않으면 거기서 조용히 사라진다.
     *
     * `+8`은 원래 관계를 그대로 복원한 식이다 — 처음이 본선 4 / 글로우 12였다. 우연히 맞은 게
     * 아니라 돌아온 것이다. */
    private val GLOW_WIDTH_DP = CORE_WIDTH_DP + 8f
    private const val GLOW_OPACITY = 0.5f
    private const val GLOW_BLUR_DP = 10f

    private val EMPTY_FEATURE_COLLECTION_JSON = FeatureCollection.fromFeatures(emptyList()).toJson()

    /**
     * [withGlow]는 튜토리얼만 켠다 — 위 주석 참고.
     *
     * [withArrows]는 선택된 코스 위에 진행 방향 화살표([RouteDirectionArrow])를 얹을지다. 화살표
     * 레이어는 **소스를 처음 만들 때만** 생기므로([ensureLayers]) 글로우처럼 매번 가시성을 다시
     * 정한다 — 같은 스타일에 여러 화면이 번갈아 와도 마지막 [apply]가 이긴다.
     */
    fun apply(
        style: Style,
        sourceId: String,
        routeGeoJson: String?,
        colors: MapColors,
        withGlow: Boolean,
        withArrows: Boolean,
        density: Float,
    ) {
        var source = style.getSourceAs<GeoJsonSource>(sourceId)
        if (source == null) {
            source = GeoJsonSource(sourceId)
            style.addSource(source)
            ensureLayers(style, sourceId, colors, density)
        }
        source.setGeoJson(routeGeoJson ?: EMPTY_FEATURE_COLLECTION_JSON)
        style.getLayer("$sourceId-selected-glow")?.setProperties(
            PropertyFactory.visibility(if (withGlow) Property.VISIBLE else Property.NONE),
        )
        style.getLayer("$sourceId-selected-arrow")?.setProperties(
            PropertyFactory.visibility(if (withArrows) Property.VISIBLE else Property.NONE),
        )
    }

    private fun ensureLayers(style: Style, sourceId: String, colors: MapColors, density: Float) {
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
        ensureArrowLayer(style, sourceId, colors, density)
    }

    /**
     * 선택된 코스 선을 따라 반복되는 진행 방향 화살표. 선 위에 얹으므로 마지막에 더한다.
     *
     * **자리와 방위각은 [RouteArrowPoints]가 미리 계산해서 피처에 실어 보낸다** — 여기서는
     * `symbolPlacement = point` + `iconRotate(bearing)`으로 그대로 꽂기만 한다. `line` 배치에
     * 맡기지 않는 이유는 그쪽 주석에 있다(왕복 구간 위상이 복불복이고, 코너에서 두 세그먼트의
     * 평균 방향으로 눕는다).
     *
     * **색은 `explored`로 가른다.** 레이어를 둘로 나누지 않고 `iconImage`를 expression으로 가르는
     * 이유는, 속성이 없는 피처가 **두 필터 어디에도 안 걸려 화살표가 통째로 사라지는** 사고를
     * 막기 위해서다 — 이 방식은 속성이 없으면 `else`로 떨어져 새 길(금색)이 된다. 적립이 없는
     * 사용자는 코스 전체가 새 길이고 그게 맞는 표시다.
     *
     * **`iconAllowOverlap`을 켠다.** 같은 길을 두 번 지나는 코스에서 두 겹의 화살표가 가까운
     * 자리에 서로 다른 방향으로 놓이는데, 끄면 MapLibre가 둘 중 하나만 남겨 어느 쪽 차례인지 알 수
     * 없게 된다 — 그 자리를 읽히게 하려고 넣은 화살표라 둘 다 보여야 한다.
     */
    private fun ensureArrowLayer(style: Style, sourceId: String, colors: MapColors, density: Float) {
        val layerId = "$sourceId-selected-arrow"
        if (style.getLayer(layerId) != null) return
        RouteDirectionArrow.ensureImages(style, colors, density)
        val layer = SymbolLayer(layerId, sourceId).withProperties(
            PropertyFactory.iconImage(
                Expression.switchCase(
                    Expression.eq(Expression.get("explored"), Expression.literal(true)),
                    Expression.literal(RouteDirectionArrow.imageId(RouteDirectionArrow.Tint.EXPLORED, RouteDirectionArrow.Placement.POINT)),
                    Expression.literal(RouteDirectionArrow.imageId(RouteDirectionArrow.Tint.NEW, RouteDirectionArrow.Placement.POINT)),
                ),
            ),
            // **점 배치다.** 자리와 방위각을 `RouteArrowPoints`가 미리 정해서 피처에 실어 보낸다 —
            // `symbolPlacement = line`에 맡기면 왕복 구간의 위상차를 통제할 수 없고 코너에서
            // 평균 방향으로 눕는다(그 주석 참고).
            PropertyFactory.symbolPlacement(Property.SYMBOL_PLACEMENT_POINT),
            PropertyFactory.iconRotate(Expression.get("bearing")),
            // 지도를 돌려도 화살표가 선을 따라 눕는다 — viewport 정렬이면 지도 회전과 따로 논다.
            //
            // ⚠ **생략하지 마라. 기본값(`auto`)이 배치 방식마다 다르다.**
            // ```
            //  symbolPlacement = line    auto -> map       (생략해도 선을 따라간다)
            //  symbolPlacement = point   auto -> viewport  (화면 기준! 지도를 돌리면 길을 안 따라간다)
            // ```
            // 지도 회전이 켜져 있어야 드러나서 **실기로도 놓치기 쉽다** — iOS가 line 시절 생략해
            // 뒀다가 point로 옮기며 터질 뻔했다(2026-12-20).
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        )
        // 같은 소스에 선 피처가 섞여 있으므로 `arrow`로 걸러야 한다 — 안 걸면 LineString의
        // 중심점에도 심볼이 하나씩 찍힌다.
        layer.setFilter(Expression.eq(Expression.get("arrow"), Expression.literal(true)))
        style.addLayer(layer)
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
