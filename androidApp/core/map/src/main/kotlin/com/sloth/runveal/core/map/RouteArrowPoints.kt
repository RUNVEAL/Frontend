package com.sloth.runveal.core.map

import com.sloth.runveal.map.GeoMath
import com.sloth.runveal.map.LatLon
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * 코스 선 위에 찍을 **화살표 자리와 방위각을 코드에서 미리 계산**한다 — `symbolPlacement = line`에
 * 맡기지 않는다.
 *
 * ## 왜 직접 까는가
 * MapLibre가 선을 따라 깔면 **왕복 구간에서 가는 쪽과 오는 쪽의 위상차를 우리가 통제할 수 없다.**
 * 둘 다 같은 규칙으로 깔리는데 그 차이가 "되돌아오기까지의 코스 길이 mod 간격"으로 정해져서,
 * 0에 가까우면 `>`와 `<`가 포개지고 간격 절반쯤이면 보기 좋게 번갈아 선다 — 코스마다 복불복이다.
 *
 * 점을 미리 깔면 **되돌아오는 쪽을 간격의 절반만큼 밀어** 한 줄 위에서 `> < > <`가 정확히 번갈아
 * 서게 할 수 있다. 덤으로 **코너에서 화살표가 틀어지던 것도 사라진다** — `symbolPlacement = line`은
 * 심볼이 꺾이는 지점 근처에 놓이면 두 세그먼트의 평균 방향으로 눕히는데(러닝 화면 실측에서 직선
 * 구간은 선과 ±3.3°였지만 코너는 35° 벌어졌다), 여기서는 방위각을 우리가 정한다.
 *
 * ## 대가 — 간격이 월드 좌표 기준이 된다
 * `symbolSpacing`은 **화면 픽셀** 기준이라 줌이 바뀌어도 밀집도가 일정한데, 점을 미리 깔면
 * **미터 기준**이라 **줌아웃하면 뭉치고 줌인하면 벌어진다.** 줌 구간별로 레이어를 나누는(LOD)
 * 방법이 있지만 지금은 넣지 않았다 — 보고 정할 일이다.
 *
 * 아래 수치는 전부 **제안값이고 실제 코스로 보고 조정해야 한다.**
 */
internal object RouteArrowPoints {

    /**
     * 화살표 사이 간격(m). 화면 기준이 아니라 **월드 기준**이다 — 위 주석의 대가 참고.
     *
     * **제안값이고 실기로 조정해야 한다.** 처음엔 40m였는데 4.8km 코스에 120개가 깔려 전체 맞춤
     * 줌에서 **톱니 무늬 선**으로 보였다. 100m면 같은 코스에 약 48개로, 화면 기준(24dp)이던 시절의
     * 체감("화면을 가로지르는 한 줄에 8~9개")에 가깝다.
     *
     * 반 칸 어긋내기는 이 값에서 파생된다 — 숫자를 따로 박지 마라.
     */
    private const val SPACING_METERS = 100.0

    /** 겹침을 찾을 때 코스를 훑는 간격(m). 촘촘할수록 정확하지만 비교 횟수가 는다. */
    private const val SCAN_STEP_METERS = 5.0

    /** 두 지점이 이만큼 가까우면 "같은 길"로 본다. 보도 폭과 GPS 경로 오차를 감안한 값이다. */
    private const val OVERLAP_METERS = 12.0

    /**
     * 겹침으로 인정하려면 코스상 거리가 이만큼은 떨어져 있어야 한다 — 바로 앞뒤 점은 당연히
     * 가까우므로 그것까지 겹침으로 세면 코스 전체가 왕복으로 판정된다.
     */
    private const val MIN_COURSE_SEPARATION_METERS = 150.0

    /** 방위각이 이 각도 이상 반대면 "되돌아오는 쪽"이다. */
    private const val OPPOSITE_BEARING_DEGREES = 140.0

    /** 코스 위 화살표 한 개 — [bearing]은 북쪽 0에서 시계방향이다. */
    data class Arrow(val point: LatLon, val bearingDegrees: Double, val explored: Boolean)

    /**
     * [path]를 따라 화살표를 깐다. [explored]는 그 구간이 이미 가본 길인지 — 색을 가르는 데만 쓴다.
     *
     * 되돌아오는 쪽은 간격의 **절반만큼** 밀어서, 겹친 자리에서 두 방향 화살표가 번갈아 서게 한다.
     */
    fun build(path: List<LatLon>, explored: Boolean): List<Arrow> {
        if (path.size < 2) return emptyList()
        val cumulative = DoubleArray(path.size)
        for (i in 1..path.lastIndex) {
            cumulative[i] = cumulative[i - 1] + GeoMath.distanceMeters(path[i - 1], path[i])
        }
        val total = cumulative.last()
        if (total <= 0.0) return emptyList()

        // 겹침 판정에 쓸 촘촘한 표본 — 후보끼리만 비교하면 두 겹의 후보가 서로 어긋나 있을 때 놓친다.
        val scan = buildList {
            var m = 0.0
            while (m <= total) {
                add(m to sample(path, cumulative, m))
                m += SCAN_STEP_METERS
            }
        }

        val arrows = mutableListOf<Arrow>()
        var meters = SPACING_METERS / 2
        while (meters < total) {
            val here = sample(path, cumulative, meters)
            // **앞서 지나간 구간**과 겹치면 이쪽(나중)을 민다. 둘 다 밀면 상대 위치가 그대로다.
            val overlapsEarlier = scan.any { (otherMeters, other) ->
                otherMeters < meters - MIN_COURSE_SEPARATION_METERS &&
                    GeoMath.distanceMeters(here.point, other.point) <= OVERLAP_METERS &&
                    isOpposite(here.bearing, other.bearing)
            }
            val placeAt = if (overlapsEarlier) meters + SPACING_METERS / 2 else meters
            if (placeAt < total) {
                val placed = sample(path, cumulative, placeAt)
                arrows += Arrow(placed.point, placed.bearing, explored)
            }
            meters += SPACING_METERS
        }
        return arrows
    }

    private fun isOpposite(a: Double, b: Double): Boolean =
        abs((b - a + 540.0) % 360.0 - 180.0) >= OPPOSITE_BEARING_DEGREES

    private class Sample(val point: LatLon, val bearing: Double)

    /** 코스 시작에서 [meters] 지점의 좌표와 그 자리의 진행 방위각. */
    private fun sample(path: List<LatLon>, cumulative: DoubleArray, meters: Double): Sample {
        val index = segmentIndexAt(cumulative, meters)
        val a = path[index]
        val b = path[index + 1]
        val segmentLength = cumulative[index + 1] - cumulative[index]
        val t = if (segmentLength <= 0.0) 0.0 else ((meters - cumulative[index]) / segmentLength).coerceIn(0.0, 1.0)
        val point = LatLon(lat = a.lat + (b.lat - a.lat) * t, lon = a.lon + (b.lon - a.lon) * t)
        return Sample(point, bearingDegrees(a, b))
    }

    private fun segmentIndexAt(cumulative: DoubleArray, meters: Double): Int {
        var low = 0
        var high = cumulative.lastIndex - 1
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (cumulative[mid] <= meters) low = mid else high = mid - 1
        }
        return low.coerceIn(0, cumulative.lastIndex - 1)
    }

    /** 북쪽 0에서 시계방향 0..360. MapLibre `iconRotate`가 쓰는 것과 같은 기준이다. */
    private fun bearingDegrees(from: LatLon, to: LatLon): Double {
        val lat1 = from.lat / 180.0 * Math.PI
        val lat2 = to.lat / 180.0 * Math.PI
        val dLon = (to.lon - from.lon) / 180.0 * Math.PI
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return (atan2(y, x) / Math.PI * 180.0 + 360.0) % 360.0
    }
}
