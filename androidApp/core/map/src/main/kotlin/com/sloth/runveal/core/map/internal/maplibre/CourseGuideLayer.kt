package com.sloth.runveal.core.map.internal.maplibre

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import com.sloth.runveal.map.MapConfig
import org.maplibre.android.maps.Style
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
 * 어느 쪽으로 가는 차례인지 알 수 없다. 선을 따라 같은 방향을 가리키는 화살표가 깔리면 그 자리에서
 * 두 겹이 서로 다른 방향을 가리켜 구분이 된다.
 */
internal object CourseGuideLayer {
    private const val LINE_WIDTH_DP = 3f

    /** `lineWidth`의 배수 단위 — [대시, 간격]. 일반 점선보다 살짝 긴 대시, 간격은 촘촘하게. */
    private val LINE_DASH_PATTERN = arrayOf(1.4f, 0.5f)

    /** 스타일에 등록하는 화살표 이미지 이름 — 소스와 무관하게 하나만 둔다. */
    private const val ARROW_IMAGE_ID = "course-guide-arrow"

    /**
     * 화살표 하나의 한 변(dp) — 14dp면 안내선(3dp)보다 또렷하면서 선을 덮지 않는다.
     *
     * 획 두께는 **viewBox(24) 기준**이다. 시안 `chevron`은 1.5인데 그대로 쓰면 14dp로 줄였을 때
     * 실처럼 얇아져 2.5로 굵혔다 — 리스트에서 24dp로 쓰던 아이콘을 지도 위 작은 심볼로 옮긴 값이다.
     */
    private const val ARROW_SIZE_DP = 14f
    private const val ARROW_STROKE_VIEW_BOX = 2.5f

    /**
     * 화살표 사이 간격(dp).
     *
     * **촘촘하면 점선이 지저분해지고 뜸하면 겹친 구간에서 못 읽는다.** 러닝 중 줌
     * ([MapConfig.RECORDING_ZOOM]) 기준으로 화면 세로에 대여섯 개가 들어오는 값을 골랐다 — 코스가
     * 한 블록을 돌아 나가는 동안 최소 한 개는 보인다.
     */
    private const val ARROW_SPACING_DP = 56f

    private val EMPTY_FEATURE_COLLECTION_JSON = FeatureCollection.fromFeatures(emptyList()).toJson()

    /** [density]는 화살표 비트맵을 만들 때만 쓴다 — 자세한 건 [arrowBitmap] 주석. */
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
        ensureArrowLayer(style, sourceId, colors, density, above = layerId)
    }

    /**
     * 선을 따라 반복되는 진행 방향 화살표.
     *
     * **방향은 좌표 순서가 정한다** — MapLibre가 `symbolPlacement = line`에서 심볼을 선의 진행
     * 방향으로 눕히므로, 안내선 GeoJSON이 출발→도착 순서여야 화살표가 갈 길을 가리킨다(튜토리얼
     * TU_04에서 좌표를 뒤집어 달리는 방향을 바꾼 것과 같은 성질이다). 코스 경로는 서버가 준
     * 순서 그대로 들어온다.
     *
     * **`iconAllowOverlap`을 켠다.** 겹치는 구간에서 두 겹의 화살표가 거의 같은 자리에 서로 다른
     * 방향으로 놓이는데, 끄면 MapLibre가 둘 중 하나만 남겨 **어느 쪽 차례인지 알 수 없게 된다** —
     * 그 자리를 읽히게 하려고 넣은 화살표라 둘 다 보여야 한다.
     */
    private fun ensureArrowLayer(style: Style, sourceId: String, colors: MapColors, density: Float, above: String) {
        val layerId = "$sourceId-arrow"
        if (style.getLayer(layerId) != null) return
        if (style.getImage(ARROW_IMAGE_ID) == null) {
            style.addImage(ARROW_IMAGE_ID, arrowBitmap(colors.courseGuide, density))
        }
        val layer = SymbolLayer(layerId, sourceId).withProperties(
            PropertyFactory.iconImage(ARROW_IMAGE_ID),
            PropertyFactory.symbolPlacement(Property.SYMBOL_PLACEMENT_LINE),
            // 지도를 돌려도 화살표가 선을 따라 눕는다 — viewport 정렬이면 지도 회전과 따로 논다.
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            PropertyFactory.symbolSpacing(ARROW_SPACING_DP),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        )
        style.addLayerAbove(layer, above)
    }

    /**
     * 시안 `chevron`(`design/icons/chevron.svg`)을 그대로 그린 비트맵 — 24x24 viewBox의
     * `M9 4.5 L16.5 12 L9 19.5`다. 벡터 에셋을 따로 만들지 않고 여기서 그리는 건 획 세 점짜리
     * 도형이라서다(러닝 마커처럼 결이 있는 그림이면 drawable을 썼다).
     *
     * **오른쪽을 가리키는 모양이어야 한다** — MapLibre가 선의 진행 방향을 0도로 보고 눕히므로,
     * 위나 아래를 가리키는 아이콘을 쓰면 화살표가 90도 틀어진다.
     *
     * **비트맵만 [density]를 직접 곱한다.** 같은 레이어의 `lineWidth`·`symbolSpacing`은 MapLibre가
     * 화면 배율을 곱해 줘서 dp처럼 쓰면 되지만, `addImage`로 넣는 비트맵은 **물리 픽셀 그대로**
     * 그려진다 — 14를 넘기면 화면에서 14px(≈5dp)짜리 점이 된다.
     */
    private fun arrowBitmap(colorInt: Int, density: Float): Bitmap {
        val size = (ARROW_SIZE_DP * density).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val scale = size / VIEW_BOX
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = ARROW_STROKE_VIEW_BOX * scale
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            color = colorInt
        }
        val path = Path().apply {
            moveTo(9f * scale, 4.5f * scale)
            lineTo(16.5f * scale, 12f * scale)
            lineTo(9f * scale, 19.5f * scale)
        }
        Canvas(bitmap).drawPath(path, paint)
        return bitmap
    }

    /** `chevron.svg`의 viewBox 한 변. */
    private const val VIEW_BOX = 24f
}
