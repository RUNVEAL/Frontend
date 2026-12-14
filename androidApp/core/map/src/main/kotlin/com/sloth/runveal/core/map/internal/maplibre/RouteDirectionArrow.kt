package com.sloth.runveal.core.map.internal.maplibre

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import org.maplibre.android.maps.Style

/**
 * 코스 선 위에 반복해서 찍는 **진행 방향 화살표** 이미지.
 *
 * 시안 `direction_arrow`(`design/icons/direction_arrow.svg`)를 그대로 그린다 — 6x6 viewBox의 네
 * 점짜리 **속이 찬 다트**다. 벡터 에셋을 따로 만들지 않고 여기서 그리는 건 점 네 개짜리 도형이라서다
 * (러닝 마커처럼 결이 있는 그림이면 drawable을 썼다).
 *
 * **그 svg는 `design/icons/`에 커밋하지 않는다.** 그 폴더는 양쪽 아이콘 생성기가 같이 집어 가는데,
 * iOS 쪽(`gradle/runveal-icons-swift.gradle.kts`)이 "전부 24x24"를 전제로 뷰박스를 안 읽는다 —
 * viewBox 6짜리를 넣으면 **생성도 되고 컴파일도 통과하는데 그릴 때 1/4 크기로 구석에 박힌다.**
 * Android 생성기(`gradle/runveal-icons.gradle.kts`)는 viewBox를 캔버스 크기로 써서 멀쩡하지만,
 * 폴더를 공유하니 넣는 순간 iOS가 끌려간다. 그래서 좌표를 [POINTS]에 직접 적어 둔다.
 *
 * 시안 파일의 `fill`은 gold500이지만 색은 인자로 받는다 — 같은 모양을 두 색으로 등록해야 한다
 * (새 길 / 가본 길).
 */
internal object RouteDirectionArrow {
    /** `direction_arrow.svg`의 `<path>` 네 점. 팁이 오른쪽(C), 노치가 D다. */
    private val POINTS = listOf(
        0.152606f to 5.82849f,
        0.000015f to -0.000810f,
        5.21514f to 2.60812f,
        2.03207f to 3.19365f,
    )

    /** `direction_arrow.svg`의 viewBox 한 변. */
    private const val VIEW_BOX = 6f

    /**
     * 화살표 하나의 한 변(dp).
     *
     * **14는 chevron을 쓰던 시절에 고른 값을 그대로 둔 것이다.** 그때 근거는 "획 1.5를 2.5로
     * 굵혀야 24 viewBox에서 14dp로 줄여도 실처럼 안 얇아진다"였는데, 지금 도형은 속이 차서 획이라는
     * 개념이 없다 — 그 근거가 그대로 옮겨지지 않는다. 확정값이 아니다.
     */
    const val SIZE_DP = 14f

    /**
     * 화살표 사이 간격(dp) — **기기에서 보고 고른 값이다.**
     *
     * 러닝 중 줌(`MapConfig.RECORDING_ZOOM`)에서 화면을 가로지르는 코스 한 줄에 8~9개가 들어온다.
     * 더 촘촘하면 점선 대시와 화살표가 뒤섞여 선이 지저분해지고, 두 배로 띄우면 한 블록짜리 짧은
     * 구간에 화살표가 하나도 안 걸리는 자리가 생긴다.
     *
     * **추천 결과 화면은 줌이 다르다** — 코스 전체가 보이게 맞추므로 같은 56dp가 촘촘하게 보일 수
     * 있다. 이 값은 `symbolSpacing`이라 화면 픽셀 기준이어서 줌이 바뀌어도 간격 자체는 일정하지만,
     * 코스가 작게 그려지면 한 구간에 더 많이 들어간다.
     */
    const val SPACING_DP = 56f

    /** 스타일에 등록하는 이미지 이름 — 색마다 하나씩 둔다(심볼은 색 expression으로 틴트할 수 없다). */
    const val IMAGE_ID_NEW = "route-direction-arrow-new"
    const val IMAGE_ID_EXPLORED = "route-direction-arrow-explored"

    /** 두 색 이미지를 한 번만 등록한다. 이미 있으면 아무것도 안 한다. */
    fun ensureImages(style: Style, colors: MapColors, density: Float) {
        if (style.getImage(IMAGE_ID_NEW) == null) {
            style.addImage(IMAGE_ID_NEW, bitmap(colors.routeArrowNew, density))
        }
        if (style.getImage(IMAGE_ID_EXPLORED) == null) {
            style.addImage(IMAGE_ID_EXPLORED, bitmap(colors.routeArrowExplored, density))
        }
    }

    /**
     * **오른쪽을 가리키는 모양이어야 한다** — MapLibre가 선의 진행 방향을 0도로 보고 눕히므로,
     * 위나 아래를 가리키는 아이콘을 쓰면 화살표가 90도 틀어진다.
     *
     * **도형을 bbox 기준으로 상자 가운데에 맞춘다.** viewBox 좌표를 그대로 쓰면 도형이 x 0~5.215만
     * 채워 오른쪽 0.785가 비는데, MapLibre는 **이미지 중심**을 축으로 돌리므로 회전축이 글리프
     * 중심에서 (+0.392, +0.086)만큼 밀린 자리에 잡힌다 — 곡선에서 흔들려 보이고 선 위 위치도
     * 밀린다. 재중심을 넣으면 그 기준이 iOS(같은 처리를 한다)와도 같아진다.
     *
     * **비트맵만 [density]를 직접 곱한다.** 같은 레이어의 `lineWidth`·`symbolSpacing`은 MapLibre가
     * 화면 배율을 곱해 줘서 dp처럼 쓰면 되지만, `addImage`로 넣는 비트맵은 **물리 픽셀 그대로**
     * 그려진다 — 14를 넘기면 화면에서 14px(≈5dp)짜리 점이 된다.
     *
     * **이 보정은 Android에만 있다.** iOS는 `UIImage.scale`이 같은 일을 해 줘서 곱하지 않는다 —
     * 양쪽 코드를 나란히 놓고 "왜 한쪽만 density를 곱하나" 싶을 때 여기를 보면 된다.
     */
    private fun bitmap(colorInt: Int, density: Float): Bitmap {
        val size = (SIZE_DP * density).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val scale = size / VIEW_BOX
        val minX = POINTS.minOf { it.first }
        val maxX = POINTS.maxOf { it.first }
        val minY = POINTS.minOf { it.second }
        val maxY = POINTS.maxOf { it.second }
        val offsetX = (VIEW_BOX - (maxX - minX)) / 2f - minX
        val offsetY = (VIEW_BOX - (maxY - minY)) / 2f - minY

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = colorInt
        }
        val path = Path().apply {
            POINTS.forEachIndexed { index, (x, y) ->
                val px = (x + offsetX) * scale
                val py = (y + offsetY) * scale
                if (index == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }
        Canvas(bitmap).drawPath(path, paint)
        return bitmap
    }
}
