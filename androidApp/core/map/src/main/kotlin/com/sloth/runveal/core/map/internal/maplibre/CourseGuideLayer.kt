package com.sloth.runveal.core.map.internal.maplibre

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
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
 * 2026-12-14에 화살표가 2색이 됐지만 **(가)는 그대로 미해결이다.** 색이 갈리면 포개진 자리를
 * 눈으로 가를 여지가 생기긴 하는데, 같은 길을 두 번 지나는 코스는 두 겹이 **같은 구간이라 같은
 * 색**이다 — 애초에 문제가 되던 그 자리에서는 색이 단서가 되지 않는다.
 */
internal object CourseGuideLayer {
    private const val LINE_WIDTH_DP = 3f

    /** `lineWidth`의 배수 단위 — [대시, 간격]. 일반 점선보다 살짝 긴 대시, 간격은 촘촘하게. */
    private val LINE_DASH_PATTERN = arrayOf(1.4f, 0.5f)

    /**
     * 스타일에 등록하는 화살표 이미지 이름 — 소스와 무관하게 **색마다 하나씩** 둔다.
     *
     * 이미지를 둘 등록하는 건 MapLibre가 심볼을 색 expression으로 틴트할 수 없어서다. 대신
     * `iconImage`를 피처의 `explored` 속성으로 가른다 — 소스를 둘로 쪼개지 않은 이유는 안내선
     * GeoJSON이 이미 [com.sloth.runveal.core.map.buildRecommendedRouteGeoJson]으로 만들어져
     * 구간마다 `explored`가 실려 오기 때문이다. 추천 결과 화면의 2색 선이 보는 속성과 **같은
     * 속성·같은 근거**(`LiveRoadClassifier`)라, 같은 코스가 두 화면에서 다르게 갈릴 수 없다.
     */
    private const val ARROW_IMAGE_ID_NEW = "course-guide-arrow-new"
    private const val ARROW_IMAGE_ID_EXPLORED = "course-guide-arrow-explored"

    /**
     * 화살표 하나의 한 변(dp).
     *
     * **14는 chevron 시절에 고른 값을 그대로 둔 것이다.** 그때 근거는 "획 1.5를 2.5로 굵혀야
     * 24 viewBox에서 14dp로 줄여도 실처럼 안 얇아진다"였는데, 지금 쓰는
     * `design/icons/direction_arrow.svg`는 **속이 찬 네 점짜리 다트**라 획이라는 개념이 없다 —
     * 그 근거가 그대로 옮겨지지 않는다. 같은 14dp여도 더 묵직해 보일 수 있어 확정값이 아니다.
     */
    private const val ARROW_SIZE_DP = 14f

    /**
     * 화살표 사이 간격(dp) — **기기에서 보고 고른 값이다.**
     *
     * 러닝 중 줌([MapConfig.RECORDING_ZOOM])에서 화면을 가로지르는 코스 한 줄에 **8~9개**가
     * 들어온다. 더 촘촘하면 점선 대시와 화살표가 뒤섞여 선이 지저분해지고, 두 배로 띄우면 한
     * 블록짜리 짧은 구간에 화살표가 하나도 안 걸리는 자리가 생긴다.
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
        if (style.getImage(ARROW_IMAGE_ID_NEW) == null) {
            style.addImage(ARROW_IMAGE_ID_NEW, arrowBitmap(colors.courseGuideArrowNew, density))
        }
        if (style.getImage(ARROW_IMAGE_ID_EXPLORED) == null) {
            style.addImage(ARROW_IMAGE_ID_EXPLORED, arrowBitmap(colors.courseGuideArrowExplored, density))
        }
        val layer = SymbolLayer(layerId, sourceId).withProperties(
            // 구간마다 실려 오는 `explored`로 두 이미지를 가른다 — 속성이 없는 피처는 새 길로 본다
            // (적립이 없는 사용자는 코스 전체가 새 길이고, 그게 맞는 표시다).
            PropertyFactory.iconImage(
                Expression.switchCase(
                    Expression.eq(Expression.get("explored"), Expression.literal(true)),
                    Expression.literal(ARROW_IMAGE_ID_EXPLORED),
                    Expression.literal(ARROW_IMAGE_ID_NEW),
                ),
            ),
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
     * 시안 `direction_arrow`(`design/icons/direction_arrow.svg`)를 그대로 그린 비트맵 —
     * 6x6 viewBox의 네 점짜리 **속이 찬 다트**다. 벡터 에셋을 따로 만들지 않고 여기서 그리는 건
     * 점 네 개짜리 도형이라서다(러닝 마커처럼 결이 있는 그림이면 drawable을 썼다). 시안 파일의
     * `fill`은 gold500이지만 색은 [colorInt]로 받는다 — 같은 모양을 두 색으로 등록해야 한다.
     *
     * **그 svg는 `design/icons/`에 커밋하지 않는다.** 그 폴더는 양쪽 아이콘 생성기가 같이 집어
     * 가는데, iOS 쪽(`gradle/runveal-icons-swift.gradle.kts`)이 "전부 24x24"를 전제로 뷰박스를
     * 안 읽는다 — viewBox 6짜리를 넣으면 **생성은 되고 컴파일도 통과하는데 그릴 때 1/4 크기로
     * 구석에 박힌다.** Android 생성기는 viewBox를 읽어서 멀쩡하지만, 폴더를 공유하니 넣는 순간
     * iOS가 끌려간다. 그래서 좌표를 아래에 직접 적어 둔다(iOS도 같은 이유로 같게 했다).
     *
     * **오른쪽을 가리키는 모양이어야 한다** — MapLibre가 선의 진행 방향을 0도로 보고 눕히므로,
     * 위나 아래를 가리키는 아이콘을 쓰면 화살표가 90도 틀어진다.
     *
     * **비트맵만 [density]를 직접 곱한다.** 같은 레이어의 `lineWidth`·`symbolSpacing`은 MapLibre가
     * 화면 배율을 곱해 줘서 dp처럼 쓰면 되지만, `addImage`로 넣는 비트맵은 **물리 픽셀 그대로**
     * 그려진다 — 14를 넘기면 화면에서 14px(≈5dp)짜리 점이 된다.
     *
     * **이 보정은 Android에만 있다.** iOS는 `UIImage.scale`이 같은 일을 해 줘서 곱하지 않는다 —
     * 양쪽 코드를 나란히 놓고 "왜 한쪽만 density를 곱하나" 싶을 때 여기를 보면 된다.
     */
    private fun arrowBitmap(colorInt: Int, density: Float): Bitmap {
        val size = (ARROW_SIZE_DP * density).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val scale = size / VIEW_BOX
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = colorInt
        }
        val path = Path().apply {
            moveTo(0.152606f * scale, 5.82849f * scale)
            lineTo(0.000015f * scale, -0.000810f * scale)
            lineTo(5.21514f * scale, 2.60812f * scale)
            lineTo(2.03207f * scale, 3.19365f * scale)
            close()
        }
        Canvas(bitmap).drawPath(path, paint)
        return bitmap
    }

    /** `direction_arrow.svg`의 viewBox 한 변. */
    private const val VIEW_BOX = 6f
}
