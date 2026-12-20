package com.sloth.runveal.core.map.internal.maplibre

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import org.maplibre.android.maps.Style

/**
 * 코스 선 위에 반복해서 찍는 **진행 방향 화살표** 이미지.
 *
 * 시안은 두 파일인데 **도형이 완전히 같고 색만 다르다** — `new_direction_arrow.svg`
 * (`fill="#AD9F64"` = gold500)와 `visited_direction_arrow.svg`(`fill="#A79C98"` = neutral400).
 * 그래서 경로는 [POINTS] 하나만 두고 색은 토큰([MapColors.routeArrowNew]/[MapColors.routeArrowExplored])
 * 으로 받아 같은 모양을 두 번 굽는다. 두 파일의 `fill`이 그 두 토큰과 정확히 일치하는 걸 확인했으니
 * 색을 하드코딩하지 마라 — 토큰이 바뀌면 화살표도 같이 따라가야 한다.
 *
 * 벡터 에셋을 따로 만들지 않고 여기서 그리는 건 점 네 개짜리 도형이라서다(러닝 마커처럼 결이 있는
 * 그림이면 drawable을 썼다).
 *
 * **⚠ 이 두 svg를 `design/icons/`에 두지 마라 — 커밋이 아니라 폴더에 있기만 해도 빌드가 깨진다.**
 * `gradle/runveal-icons.gradle.kts`가 그 폴더를 **스캔**해서 아이콘을 생성하는데, 이 파일들은
 * Figma가 붙인 `<g clip-path>`/`<defs>`를 갖고 있어 생성기가 거부한다:
 * ```
 * :androidApp:core:designsystem:generateRunvealIcons FAILED
 *   new_direction_arrow.svg: 지원하지 않는 SVG 엘리먼트 <g> — path/circle만 지원
 * ```
 * iOS 생성기(`runveal-icons-swift.gradle.kts`)도 같은 폴더를 보고 "전부 24x24"를 전제하니 viewBox
 * 6x5는 그쪽에서도 어긋난다. 두 생성기 다 `design/icons`만 보므로 **원본은 `design/reference/`에
 * 둔다**(추적 안 함). 코드가 쓰는 건 아래 [POINTS] 좌표뿐이라 파일이 없어도 된다.
 */
internal object RouteDirectionArrow {
    /**
     * 시안 `<path>`의 네 점 — `M0 5.0004 L3 0 L6 5.0004 L3 3.786 Z`. **원본 그대로이고 위를
     * 가리킨다**(팁 `(3,0)`, 노치 `(3,3.786)`). 오른쪽으로 눕히는 건 [bitmap]이 한다.
     *
     * `x = 3` 좌우 대칭이라 면적 무게중심이 `(3.000, 2.9288)`, bbox 중심이 `(3.000, 2.5002)`로
     * **가로가 정확히 같다.** 세로 차이 0.4286(1:1 스케일에서 **0.43dp**)은 회전 뒤 **진행 방향
     * 축 위**에 놓여서 화살표가 선을 따라 앞뒤로 그만큼 밀릴 뿐 옆으로 비껴 앉지 않는다 — 그래서
     * 이 에셋은 따로 축을 잡아 줄 필요가 없다. 이전 비대칭 다트는 가로가 1.036 어긋나 "우측
     * 하단이 중심"으로 보였고, 그걸 잡으려고 넣었던 무게중심 회전축은 이 에셋에서 되돌렸다.
     */
    private val POINTS = listOf(
        0f to 5.0004f,
        3f to 0f,
        6f to 5.0004f,
        3f to 3.786f,
    )

    /** 시안 viewBox의 긴 변(`0 0 6 5`의 6) — [SIZE_DP]가 이 길이를 뜻한다. */
    private const val VIEW_BOX = 6f

    /**
     * 화살표 크기 기준(dp) — viewBox 6단위가 이만큼이 된다.
     *
     * **6 = 피그마 원본 크기 그대로(1:1)다**(2026-12-16 사용자 결정). 그 전엔 14라서 시안을 2.33배로
     * 키워 쓰고 있었다. 회전 뒤 상자가 5.0 × 6.0이라 화면에서 **진행 방향 5.0dp × 폭 6.0dp**가 된다.
     *
     * 이 값을 고치면 선 폭도 따라온다 — `RecommendedRouteLayer.CORE_WIDTH_DP`가 여기 묶여 있고
     * 글로우는 다시 거기서 파생된다. [SPACING_DP]만 따로 봐야 한다.
     */
    const val SIZE_DP = 6f

    /**
     * 화살표 사이 간격(dp).
     *
     * **실측이 아니라 비례로 낸 값이다**(2026-12-16). 56은 화살표가 14dp(진행 방향 11.67dp)일 때
     * 기기에서 보고 고른 값이었는데, 크기를 6dp(진행 방향 5.0dp)로 내리면서 그대로 두면 너무
     * 띄엄띄엄해진다. 길이 비로 맞춰 `56 × 5.0 / 11.67 ≈ 24`를 썼다 — **보고 정할 값이지 확정이
     * 아니다.**
     *
     * 원래 56을 고른 근거는 남겨 둔다: 러닝 중 줌(`MapConfig.RECORDING_ZOOM`)에서 화면을 가로지르는
     * 코스 한 줄에 8~9개가 들어왔다. 더 촘촘하면 점선 대시와 화살표가 뒤섞여 선이 지저분해지고,
     * 두 배로 띄우면 한 블록짜리 짧은 구간에 화살표가 하나도 안 걸리는 자리가 생겼다.
     *
     * **추천 결과 화면은 줌이 다르다** — 코스 전체가 보이게 맞추므로 같은 값이어도 한 구간에 더
     * 많이 들어와 촘촘해 보일 수 있다.
     */
    const val SPACING_DP = 24f

    /**
     * 심볼을 까는 방식 — **필요한 비트맵 기준 방향이 다르다.** [bitmap] 주석의 표가 근거다.
     *
     * 하나로 합치려다 사고가 났다(2026-12-20): 추천 코스 레이어를 [POINT]로 옮기면서 비트맵을
     * 원본 방향으로 되돌렸는데, 같은 이미지를 쓰던 러닝 중 코스 레이어는 [LINE]이라 거기서
     * 화살표가 90도 틀어졌다. 이제 **배치마다 따로 굽고 따로 등록한다.**
     */
    enum class Placement {
        /** `symbolPlacement = line` — MapLibre가 아이콘 x축을 선 진행 방향에 맞춘다. */
        LINE,

        /** `symbolPlacement = point` + `iconRotate(bearing)` — 북쪽 기준 절대 회전이다. */
        POINT,
    }

    /**
     * 화살표 색 — **쓰는 화면마다 규칙이 다르다.**
     * ```
     *  추천 결과 / 코스 상세   NEW + EXPLORED   2색. 선택된 코스 안에서 새 길과 가본 길을 가른다
     *  러닝 중 안내선          RUNNING          단색
     * ```
     * **러닝 중이 단색인 건 사용자가 준 에셋이 하나이기 때문이다**(`direction_arrow_running.svg`,
     * `fill = #F4EEEA` = neutral50). 2색으로 늘리려면 에셋이 하나 더 나와야 한다 — "추천 결과는
     * 2색인데 왜 여기만 하나지" 싶어서 `explored` 분기를 되살리지 마라.
     *
     * 도형은 셋 다 같다 — 세 svg의 `<path>`가 글자 하나까지 같고 `fill`만 다르다. 그래서 [POINTS]
     * 하나만 두고 색을 받아 굽는다.
     */
    enum class Tint {
        /** 아직 안 가본 길 — gold500. */
        NEW,

        /** 이미 달려본 길 — neutral400. */
        EXPLORED,

        /** 러닝 중 안내선 위 — neutral50. */
        RUNNING,
    }

    /**
     * 스타일에 등록하는 이미지 이름 — **색 × 배치**다.
     *
     * 색마다 따로 두는 건 심볼을 색 expression으로 틴트할 수 없어서고, 배치마다 따로 두는 건
     * 기준 방향이 달라서다([Placement]).
     */
    fun imageId(tint: Tint, placement: Placement): String =
        "route-direction-arrow-" + tint.name.lowercase() + "-" + placement.name.lowercase()

    /** 전부 한 번만 등록한다. 이미 있으면 아무것도 안 한다. */
    fun ensureImages(style: Style, colors: MapColors, density: Float) {
        for (placement in Placement.entries) {
            for (tint in Tint.entries) {
                val id = imageId(tint, placement)
                if (style.getImage(id) != null) continue
                style.addImage(id, bitmap(colors.arrowColor(tint), density, placement))
            }
        }
    }

    private fun MapColors.arrowColor(tint: Tint): Int = when (tint) {
        Tint.NEW -> routeArrowNew
        Tint.EXPLORED -> routeArrowExplored
        Tint.RUNNING -> routeArrowRunning
    }

    /**
     * 시안 도형을 [placement]가 요구하는 기준 방향으로 굽는다.
     *
     * ⚠ **배치 방식에 따라 필요한 기준 방향이 다르다.** 여기를 고치기 전에 이것부터 보라:
     * ```
     *  symbolPlacement = line    MapLibre가 아이콘의 x축을 선 진행 방향에 맞춘다 (0° = 오른쪽)
     *                            -> 에셋을 시계방향 90도 돌려 구워야 한다
     *  symbolPlacement = point   iconRotate가 북쪽 기준 **절대 회전**이다 (0° = 위)
     *    + iconRotate(bearing)   -> 원본 그대로 구워야 한다
     * ```
     * 추천 코스는 point 배치([RouteArrowPoints]), 러닝 중 코스는 line 배치다 — **둘 다 쓴다.**
     * point에 90도 돌려 구운 비트맵을 주면 거기에 `bearing`이 또 더해져 **정확히 90도 더 돈다**
     * (2026-12-20에 실제로 그렇게 보였다). 반대로 line에 원본을 주면 그만큼 모자라게 돈다.
     *
     * **`bearing − 90`으로 때우지 마라** — 읽는 사람이 "왜 90을 빼지"에서 막힌다. 방향은 비트맵을
     * 굽는 단계에서 정하고, 회전은 방위각 그대로 넘긴다.
     *
     * 원본 좌표에서 팁 `(3,0)`이 노치 `(3,3.786)`의 **바로 위**에 있어 축이 화면각 −90°(위쪽)다.
     * 상자는 시안 그대로 6 x 5.0004다.
     *
     * **비트맵만 [density]를 직접 곱한다.** 같은 레이어의 `lineWidth`·`symbolSpacing`은 MapLibre가
     * 화면 배율을 곱해 줘서 dp처럼 쓰면 되지만, `addImage`로 넣는 비트맵은 **물리 픽셀 그대로**
     * 그려진다 — 14를 넘기면 화면에서 14px(≈5dp)짜리 점이 된다.
     *
     * **이 보정은 Android에만 있다.** iOS는 `UIImage.scale`이 같은 일을 해 줘서 곱하지 않는다 —
     * 양쪽 코드를 나란히 놓고 "왜 한쪽만 density를 곱하나" 싶을 때 여기를 보면 된다.
     */
    private fun bitmap(colorInt: Int, density: Float, placement: Placement): Bitmap {
        val scale = SIZE_DP * density / VIEW_BOX
        val rotated = when (placement) {
            // 아이콘의 **위쪽이 북쪽** 기준이라 원본 그대로 둔다.
            Placement.POINT -> POINTS
            // 아이콘의 **x축이 진행 방향**이라 시계방향 90도로 눕힌다: (x, y) -> (-y, x).
            Placement.LINE -> POINTS.map { (x, y) -> -y to x }
        }
        val minX = rotated.minOf { it.first }
        val minY = rotated.minOf { it.second }
        val width = rotated.maxOf { it.first } - minX
        val height = rotated.maxOf { it.second } - minY
        val bitmap = Bitmap.createBitmap(
            (width * scale).toInt().coerceAtLeast(1),
            (height * scale).toInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = colorInt
        }
        val path = Path().apply {
            rotated.forEachIndexed { index, (x, y) ->
                val px = (x - minX) * scale
                val py = (y - minY) * scale
                if (index == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }
        Canvas(bitmap).drawPath(path, paint)
        return bitmap
    }
}
