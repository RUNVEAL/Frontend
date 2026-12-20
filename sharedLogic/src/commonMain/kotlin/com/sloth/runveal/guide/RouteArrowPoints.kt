package com.sloth.runveal.guide

import com.sloth.runveal.map.GeoMath
import com.sloth.runveal.map.LatLon
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 코스 선 위에 찍을 **화살표 자리와 방위각을 코드에서 미리 계산**한다 — `symbolPlacement = line`에
 * 맡기지 않는다.
 *
 * ## 목표는 하나다 — **한 줄 위에서 화살표 간격이 고르게**
 * 방향이 번갈아 나오는 건(`► ◄ ► ◄`) 괜찮다. 왕복이면 그게 맞다. 고칠 건 **뭉침과 빈 구간**이다.
 *
 * ## 왜 직접 까는가
 * MapLibre가 선을 따라 깔면 **왕복 구간에서 가는 쪽과 오는 쪽의 위상차를 우리가 통제할 수 없다.**
 * 둘 다 같은 규칙으로 깔리는데 그 차이가 "되돌아오기까지의 코스 길이 mod 간격"으로 정해져서,
 * 0에 가까우면 `►`와 `◄`가 포개지고 간격 절반쯤이면 보기 좋게 번갈아 선다 — 코스마다 복불복이다.
 *
 * 덤으로 **코너에서 화살표가 틀어지던 것도 사라진다** — `symbolPlacement = line`은 심볼이 꺾이는
 * 지점 근처에 놓이면 두 세그먼트의 평균 방향으로 눕히는데(러닝 화면 실측에서 직선 구간은 선과
 * ±3.3°였지만 코너는 35° 벌어졌다), 여기서는 방위각을 우리가 정한다.
 *
 * ## 전에 이걸로 안 됐던 이유 (2026-12-20 측정)
 * 처음엔 "되돌아오는 쪽을 **간격의 절반만큼** 민다"로 했는데 세 군데서 어긋났다. 합성 왕복 코스
 * (동쪽 1000m 갔다 4m 옆으로 복귀)로 잰 **실제 간격**이다:
 * ```
 *  왕복 한 덩어리   48 52 48 52 ... 100 2      <- 겹침 구간만 50m, 반환점에 2m 뭉침
 *  왕복 15조각      90 50 90 50 ...            <- 조각마다 위상 초기화
 *  직선 5조각       100 100 100 170 ... 119    <- 조각 경계마다 빈 구간
 * ```
 *  1. **반 칸 밀기로는 밀도가 안 맞는다.** 겹침 구간은 두 가닥이 합쳐지므로 각 가닥이 100m면
 *     합쳐서 50m — 다른 구간의 두 배로 촘촘하다. 그래서 **겹침에서는 각 가닥을 200m로 벌리고
 *     100m 엇갈리게** 놓는다. 합치면 전 구간 100m로 같아진다.
 *  2. **반 칸은 "절반"이 아니라 임의의 위상이었다.** 되돌아오는 쪽 화살표의 **공간 위치**는
 *     "반환점까지의 코스 길이 mod 간격"이 정하는데, 거기에 고정값 50m를 더해 봐야 또 다른 임의의
 *     값이 될 뿐이다. 지금은 **먼저 지나간 가닥의 화살표 사이 중점**을 직접 찾아 거기 놓는다.
 *  3. **조각마다 따로 깔고 있었다.** 호출부가 `exploredPaths`/`newPaths` 조각마다 이 함수를 불러서
 *     조각이 바뀔 때마다 위상이 처음부터 다시 시작했고, 50m 못 되는 조각은 화살표가 아예 없었다.
 *     이제 **코스 전체를 한 번에** 깔고 색(`explored`)은 깔고 나서 [isOnPaths]로 붙인다.
 *
 * ## 대가 — 간격이 월드 좌표 기준이 된다
 * `symbolSpacing`은 **화면 픽셀** 기준이라 줌이 바뀌어도 밀집도가 일정한데, 점을 미리 깔면
 * **미터 기준**이라 **줌아웃하면 뭉치고 줌인하면 벌어진다.** 줌 구간별로 레이어를 나누는(LOD)
 * 방법이 있지만 지금은 넣지 않았다 — 보고 정할 일이다.
 */
object RouteArrowPoints {

    /**
     * 화살표 사이 간격(m) — **합쳐서 본 간격**이다. 겹침 구간이든 아니든 한 줄 위에서 이 값이 된다.
     * 화면 기준이 아니라 **월드 기준**이다(위 주석의 대가 참고).
     *
     * **제안값이고 실기로 조정해야 한다.** 처음엔 40m였는데 4.8km 코스에 120개가 깔려 전체 맞춤
     * 줌에서 **톱니 무늬 선**으로 보였다. 100m면 같은 코스에 약 48개로, 화면 기준(24dp)이던 시절의
     * 체감("화면을 가로지르는 한 줄에 8~9개")에 가깝다.
     *
     * 겹침 구간의 가닥별 간격(200m)과 엇갈림(100m)은 전부 이 값에서 파생된다 — 숫자를 따로 박지 마라.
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

    /**
     * 공간상 이보다 가까운 화살표 둘은 하나만 남긴다 — **뭉침 방지 안전망**.
     *
     * 겹침 판정은 반환점 근처에서 반드시 뚫린다: 코스상 [MIN_COURSE_SEPARATION_METERS] 안쪽은
     * 짝으로 안 세므로 반환점 ±75m는 "안 겹침"으로 깔리고, 가는 쪽 마지막과 오는 쪽 첫 화살표가
     * 몇 m 사이로 붙어 설 수 있다(측정에서 **2m**까지 붙었다).
     *
     * 겹침 구간에서 제대로 엇갈린 화살표는 50m 간격이라 이 값(30m)에 안 걸린다 — 진짜 뭉침만 잡는다.
     */
    private const val MIN_SPATIAL_GAP_METERS = 30.0

    /** [isOnPaths]에서 화살표가 그 조각 위에 있다고 볼 거리(m). */
    private const val ON_PATH_METERS = 8.0

    /**
     * [isOnPaths]에서 **같은 방향**으로 볼 각도 차. 왕복 구간은 두 가닥이 [OVERLAP_METERS] 안에
     * 겹쳐 있어 거리만으로는 가는 쪽과 오는 쪽을 못 가른다 — 방위각까지 봐야 색이 안 뒤집힌다.
     */
    private const val SAME_DIRECTION_DEGREES = 60.0

    /**
     * 코스 위 화살표 한 개 — [bearingDegrees]는 북쪽 0에서 시계방향이다.
     *
     * [courseMeters]는 **코스 시작에서 이 화살표까지의 거리**다. 러닝 중 "아직 안 지난 구간에만
     * 화살표를 그리기" 위해 `CourseProgressTracker.passedMeters`와 비교하는 값이다.
     *
     * **왜 필드로 들고 다니나** — 호출하는 쪽이 [point]를 코스에 되투영해서 구하면 될 것 같지만,
     * **왕복 구간에서는 같은 좌표가 코스상 두 자리에 걸려 어느 가닥인지 못 가른다. 하필 이 기능이
     * 필요한 바로 그 자리에서 틀린다.** [build] 안에서는 이미 알고 있는 값이라 그냥 실어 보낸다.
     */
    data class Arrow(val point: LatLon, val bearingDegrees: Double, val courseMeters: Double)

    /**
     * [path](**코스 전체**)를 따라 화살표를 깐다. 조각마다 부르지 마라 — 위 주석 3번.
     *
     * 색은 여기서 정하지 않는다. 깔고 나서 [isOnPaths]로 "이미 달려본 조각 위인지"를 묻는다.
     */
    fun build(path: List<LatLon>): List<Arrow> {
        if (path.size < 2) return emptyList()
        val cumulative = DoubleArray(path.size)
        for (i in 1..path.lastIndex) {
            cumulative[i] = cumulative[i - 1] + GeoMath.distanceMeters(path[i - 1], path[i])
        }
        val total = cumulative.last()
        if (total <= 0.0) return emptyList()

        // 겹침 판정에 쓸 촘촘한 표본 — 화살표 후보끼리만 비교하면 두 가닥의 후보가 서로 어긋나
        // 있을 때 놓친다.
        val scan = ArrayList<Sample>()
        var scanMeters = 0.0
        while (scanMeters <= total) {
            scan += sample(path, cumulative, scanMeters)
            scanMeters += SCAN_STEP_METERS
        }
        val partner = findPartners(scan)

        // ── 1차: 안 겹치는 구간과 **먼저 지나간 가닥**을 깐다 ──────────────────────────────
        // 되돌아오는 가닥은 여기서 건너뛴다(2차가 중점에 맞춰 깐다). 건너뛸 때도 걸음은 한 칸씩
        // 나아가서, 겹침 구간을 빠져나온 뒤에도 위상이 끊기지 않고 이어지게 한다.
        val placed = ArrayList<Placed>()
        val primaryMeters = ArrayList<Double>()
        var at = SPACING_METERS / 2
        while (at < total) {
            val index = scanIndexAt(at, scan.size)
            val pair = partner[index]
            when {
                pair < 0 -> {
                    placed += Placed(sample(path, cumulative, at))
                    at += SPACING_METERS
                }
                // 짝이 뒤에 있다 = 내가 먼저 지나간 가닥이다. 합쳐서 100m가 되게 200m로 벌린다.
                pair > index -> {
                    placed += Placed(sample(path, cumulative, at))
                    primaryMeters += at
                    at += SPACING_METERS * 2
                }
                else -> at += SPACING_METERS
            }
        }

        // ── 2차: 되돌아오는 가닥을 **먼저 지나간 가닥의 화살표 사이 중점**에 놓는다 ─────────
        // 코스 길이에 고정값을 더하는 방식으로는 위상이 안 맞는다(위 주석 2번). 짝 지점의 코스
        // 길이가 중점을 지나는 순간을 잡으면 공간상 정확히 한가운데에 선다.
        //
        // 떨어진 두 겹침 구간 사이는 중점으로 치지 않는다 — 그 사이엔 겹치지 않는 구간이 끼어
        // 있어서 "중점"이 엉뚱한 자리가 된다.
        val midpoints = primaryMeters.zipWithNext()
            .filter { (a, b) -> b - a <= SPACING_METERS * 2.5 }
            .map { (a, b) -> (a + b) / 2.0 }
        for (i in 0 until scan.lastIndex) {
            val a = partner[i]
            val b = partner[i + 1]
            // 둘 다 "되돌아오는 가닥"일 때만 — 가닥이 바뀌는 자리에서 헛치지 않게 한다.
            if (a < 0 || b < 0 || a > i || b > i + 1) continue
            val low = minOf(scan[a].meters, scan[b].meters)
            val high = maxOf(scan[a].meters, scan[b].meters)
            if (midpoints.any { it > low && it <= high }) placed += Placed(scan[i])
        }

        placed.sortBy { it.sample.meters }
        return dedupe(placed)
    }

    /**
     * [arrow]가 [paths] 중 한 조각 **위에 같은 방향으로** 놓여 있는지 — 화살표 색을 가를 때 쓴다.
     *
     * 거리만 보면 왕복 구간에서 가는 쪽 화살표가 오는 쪽 조각에 걸려 색이 뒤집힌다. 두 가닥이
     * [OVERLAP_METERS] 안에 있기 때문이다 — 그래서 방위각도 같이 본다.
     */
    fun isOnPaths(arrow: Arrow, paths: List<List<LatLon>>): Boolean = paths.any { path ->
        (0 until path.lastIndex).any { i ->
            distanceToSegmentMeters(arrow.point, path[i], path[i + 1]) <= ON_PATH_METERS &&
                angleDifference(bearingDegrees(path[i], path[i + 1]), arrow.bearingDegrees) <= SAME_DIRECTION_DEGREES
        }
    }

    /** 코스상 멀리 떨어졌는데 공간상 붙어 버린 화살표를 걷어낸다 — [MIN_SPATIAL_GAP_METERS]. */
    private fun dedupe(placed: List<Placed>): List<Arrow> {
        val kept = ArrayList<Placed>(placed.size)
        for (candidate in placed) {
            val tooClose = kept.any {
                GeoMath.distanceMeters(it.sample.point, candidate.sample.point) < MIN_SPATIAL_GAP_METERS
            }
            if (!tooClose) kept += candidate
        }
        return kept.map { Arrow(it.sample.point, it.sample.bearing, it.sample.meters) }
    }

    /**
     * 표본마다 "같은 길을 반대 방향으로 지나는 짝"의 표본 번호. 없으면 -1.
     *
     * 거리 비교는 하버사인 대신 **코스 첫 점 기준 평면 좌표**로 한다 — 12m를 가리는 데는 충분히
     * 정확하고(수 km 범위에서 오차가 cm 단위다), 표본 수의 제곱만큼 도니 비용이 눈에 띈다.
     */
    private fun findPartners(scan: List<Sample>): IntArray {
        val n = scan.size
        val partner = IntArray(n) { -1 }
        if (n == 0) return partner
        val latScale = 111_320.0
        val lonScale = 111_320.0 * cos(scan[0].point.lat / 180.0 * PI)
        val xs = DoubleArray(n) { (scan[it].point.lon - scan[0].point.lon) * lonScale }
        val ys = DoubleArray(n) { (scan[it].point.lat - scan[0].point.lat) * latScale }
        val limit = OVERLAP_METERS * OVERLAP_METERS
        val minSteps = (MIN_COURSE_SEPARATION_METERS / SCAN_STEP_METERS).toInt()
        for (i in 0 until n) {
            var best = -1
            var bestDistance = limit
            for (j in 0 until n) {
                if (abs(j - i) < minSteps) continue
                val dx = xs[j] - xs[i]
                if (dx > OVERLAP_METERS || dx < -OVERLAP_METERS) continue
                val dy = ys[j] - ys[i]
                if (dy > OVERLAP_METERS || dy < -OVERLAP_METERS) continue
                val distanceSquared = dx * dx + dy * dy
                if (distanceSquared > bestDistance) continue
                if (!isOpposite(scan[i].bearing, scan[j].bearing)) continue
                best = j
                bestDistance = distanceSquared
            }
            partner[i] = best
        }
        return partner
    }

    private fun isOpposite(a: Double, b: Double): Boolean = angleDifference(a, b) >= OPPOSITE_BEARING_DEGREES

    /** 두 방위각의 차(0..180). */
    private fun angleDifference(a: Double, b: Double): Double = abs((b - a + 540.0) % 360.0 - 180.0)

    private class Sample(val meters: Double, val point: LatLon, val bearing: Double)

    private class Placed(val sample: Sample)

    private fun scanIndexAt(meters: Double, size: Int): Int =
        (meters / SCAN_STEP_METERS).toInt().coerceIn(0, size - 1)

    /** 코스 시작에서 [meters] 지점의 좌표와 그 자리의 진행 방위각. */
    private fun sample(path: List<LatLon>, cumulative: DoubleArray, meters: Double): Sample {
        val index = segmentIndexAt(cumulative, meters)
        val a = path[index]
        val b = path[index + 1]
        val segmentLength = cumulative[index + 1] - cumulative[index]
        val t = if (segmentLength <= 0.0) 0.0 else ((meters - cumulative[index]) / segmentLength).coerceIn(0.0, 1.0)
        val point = LatLon(lat = a.lat + (b.lat - a.lat) * t, lon = a.lon + (b.lon - a.lon) * t)
        return Sample(meters, point, bearingDegrees(a, b))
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

    /** 점에서 선분까지의 거리(m) — 평면 근사. 수십 m 범위를 재는 데만 쓴다. */
    private fun distanceToSegmentMeters(point: LatLon, a: LatLon, b: LatLon): Double {
        val lonScale = 111_320.0 * cos(a.lat / 180.0 * PI)
        val px = (point.lon - a.lon) * lonScale
        val py = (point.lat - a.lat) * 111_320.0
        val bx = (b.lon - a.lon) * lonScale
        val by = (b.lat - a.lat) * 111_320.0
        val lengthSquared = bx * bx + by * by
        val t = if (lengthSquared <= 0.0) 0.0 else ((px * bx + py * by) / lengthSquared).coerceIn(0.0, 1.0)
        val dx = px - bx * t
        val dy = py - by * t
        return sqrt(dx * dx + dy * dy)
    }

    /** 북쪽 0에서 시계방향 0..360. MapLibre `iconRotate`가 쓰는 것과 같은 기준이다. */
    private fun bearingDegrees(from: LatLon, to: LatLon): Double {
        val lat1 = from.lat / 180.0 * PI
        val lat2 = to.lat / 180.0 * PI
        val dLon = (to.lon - from.lon) / 180.0 * PI
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return (atan2(y, x) / PI * 180.0 + 360.0) % 360.0
    }
}
