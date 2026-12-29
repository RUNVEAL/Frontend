package com.sloth.runveal.match

import com.sloth.runveal.data.local.RoadSegmentLocator
import com.sloth.runveal.db.RunvealDatabase
import com.sloth.runveal.dong.SegmentCoverageMatcher
import com.sloth.runveal.map.GeoMath
import com.sloth.runveal.map.LatLon
import kotlin.math.ceil

/**
 * 러닝 중 GPS 점을 **로컬 도로 인덱스에 붙여** 그릴 선을 만든다 — `POST /api/v1/match`(LIVE)를
 * 대신한다.
 *
 * ## 왜 로컬로 옮겼나 — 서버 부하다
 * 지금까지는 10초마다 **그때까지의 점 전부**를 서버에 다시 보냈다. 30분 러닝에 180회·32,580점이고,
 * 업로드가 러닝 길이의 **제곱으로** 늘었다 — 서버가 같은 구간을 매번 처음부터 다시 매칭했다.
 * 로컬로 옮기면 러닝 중 동적 매칭이 **0회**가 된다(종료 시 1회만 남는다).
 * 근거와 수치는 `docs/2026-12-26/러닝중-도로매칭-로컬화-검토.md`.
 *
 * ## 그냥 GPS 원본을 그리면 안 되는 이유
 * 도심에서 GPS는 건물 반사로 수십 m씩 튄다. 원본을 그대로 그리면 **달린 적 없는 건물 안을
 * 가로지르는 선**이 나온다(2026-12-26 사용자 지적). 스냅은 "나중에 하면 좋은 것"이 아니라
 * **서버 호출을 없애기 위한 전제 조건**이다.
 *
 * ## 커브를 어떻게 살리나 — 구간에서 구간으로 걷는다
 * 실측(`docs/api/samples/segments-G1.sample.json`, 구 하나 6,969구간)이 설계를 정했다.
 * ```
 *  구간 길이    median 28m   p25 12m   p75 51m
 *  조각당 정점   median 2     p90 5        <- 한 구간 안에는 따라갈 곡선이 거의 없다
 *  끝점 공유    94.1% 가 다른 구간과 좌표까지 정확히 일치 (3차 교차로 2,634곳)
 *  조각 수      90.8% 가 LineString 하나. 나머지 9.2% 가 MultiLineString
 * ```
 * **커브는 짧은 구간들이 사슬처럼 이어져 만들어진다.** 그래서 연속한 두 점이 다른 구간에 붙으면
 * 끝점이 일치하는 **이웃을 따라 걸어간다**. GPS 간격 15~20m에 구간 median 28m라 보통 1~2홉이다.
 *
 * **경로 탐색이 아니다** — 비용 함수도 휴리스틱도 우선순위 큐도 없다. [hopLimit]까지 펴 보고
 * 못 닿으면 **넓히지 않고 포기**한다(= 선을 끊는다).
 *
 * ## 그래프의 단위는 구간이 아니라 **조각**이다
 * MultiLineString 구간(9.2%)의 조각들은 서로 떨어져 있을 수 있다. 구간 단위로 이으면 떨어진 두
 * 조각을 **가지도 않은 직선으로 연결**하게 된다. 조각 단위로 보면 그 사고가 없고, 9.2%를 통째로
 * 버리지 않아도 된다.
 *
 * ## 상태를 들고 있다 — 새 점만 처리한다
 * 틱마다 누적 전체를 다시 계산하면 서버가 하던 낭비를 로컬에서 되풀이하는 꼴이다. [snap]은 아직 안
 * 본 점만 처리한다(`RecordingScreen`의 `CourseProgressTracker.advance()`와 같은 패턴). 러닝 하나당
 * 점당 도로 조회 **한 번**이다.
 *
 * 러닝 하나에 인스턴스 하나다. 다시 쓰려면 [reset].
 */
class LocalRoadSnapper(private val roads: Roads) {

    /**
     * 스냅이 도로망에 묻는 것 전부 — DB를 직접 들지 않는 건 **가짜 도로망으로 규칙을 검증**하기
     * 위해서다(`LocalRoadSnapperTest`). 실제 구현은 [DatabaseRoads].
     */
    interface Roads {
        /** [point]가 올라탄 구간과 그 구간 위의 스냅된 좌표. 도로에서 멀면 null. */
        fun locate(point: LatLon): Hit?

        /** [segmentId]의 원본 좌표 — MultiLineString 조각 구조 그대로. */
        fun lines(segmentId: Long): List<List<LatLon>>

        /** [point] 바로 근처에 바운딩 박스가 걸치는 구간 ID — 이웃 후보를 추리는 용도다. */
        fun segmentIdsNear(point: LatLon): List<Long>

        /**
         * [point]를 **지정한 구간 위에** 붙인다. 그 구간에서 멀면(스냅 거리 밖) null.
         * [locate]와 달리 "가장 가까운 구간"을 새로 고르지 않는다 — sticky 판정용이다.
         */
        fun snapOnto(segmentId: Long, point: LatLon): Hit?
    }

    data class Hit(val segmentId: Long, val snapped: LatLon)

    private val finished = mutableListOf<List<LatLon>>()
    private var current = mutableListOf<LatLon>()

    /** 아직 "이상치냐 도로 밖이냐"를 못 정한 원본 점들 — [UNSNAPPED_RUN_THRESHOLD]로 판정한다. */
    private val pendingRaw = mutableListOf<LatLon>()

    private var lastHit: Hit? = null
    private var consumed = 0

    /** 도로에 못 붙은 점이 연속 몇 개인지 — 호출부가 "이 구 인덱스가 없나" 의심하는 데 쓴다. */
    var unsnappedStreak: Int = 0
        private set

    /** 한 점이라도 도로에 붙었는지 — 인덱스가 들어왔는지 가늠하는 데 쓴다. */
    var hasSnapped: Boolean = false
        private set

    /** 처음부터 다시 깔 수 있게 비운다 — [snapAll]이 쓴다. */
    fun reset() {
        finished.clear()
        current = mutableListOf()
        pendingRaw.clear()
        lastHit = null
        consumed = 0
        unsnappedStreak = 0
        hasSnapped = false
    }

    /**
     * [allPoints] 중 **아직 안 본 점만** 처리하고 지금까지 만든 선을 돌려준다.
     *
     * 돌려주는 모양이 조각 목록인 건 [com.sloth.runveal.result.LiveMatchHolder]가 원래 그 모양이라
     * 화면이 그대로 받기 때문이다 — 선이 끊기는 자리를 표현하는 데 새 자료구조가 필요 없다.
     */
    fun snap(allPoints: List<LatLon>): List<List<LatLon>> {
        while (consumed < allPoints.size) {
            append(allPoints[consumed])
            consumed++
        }
        return paths()
    }

    /**
     * 처음부터 전부 다시 깐다 — **러닝 도중 그 구 도로 인덱스가 도착했을 때** 부른다.
     *
     * 안 그러면 다운로드가 끝나기 전 구간이 영영 원본 선으로 남는다(= 그 구간이 건물 위 선이다).
     * 점이 수백 개라 다시 까는 비용은 한 번뿐이다.
     */
    fun snapAll(allPoints: List<LatLon>): List<List<LatLon>> {
        reset()
        return snap(allPoints)
    }

    private fun paths(): List<List<LatLon>> =
        (finished + listOf(current.toList())).filter { it.size >= 2 }

    private fun append(raw: LatLon) {
        // **직전 구간에 붙어 있기(sticky).** 새 점이 직전 구간에서도 스냅 거리 안이면 구간을 바꾸지
        // 않는다 — 교차로에서 "가장 가까운 구간 하나"만 보면 직각 도로가 더 가까울 수 있고, 그러면
        // 달린 적 없는 골목이 선으로 남는다(2026-12-26 실기에서 25m짜리 유령 골목을 봤다).
        //
        // 진짜 회전은 막지 않는다 — 꺾고 나서 한두 점은 아직 옛 구간 15m 안이라 붙잡히지만, 멀어지면
        // 놓고 그 공백은 [walk]가 메운다. 지연이 한 점이고 없애는 건 유령 골목이다.
        //
        // ⚠ **대신 나란한 도로에서는 첫 스냅이 러닝 전체를 결정한다.** 대로와 이면도로가 10m 간격이면
        // 둘 다 계속 스냅 거리 안이라 놓을 일이 없어, 틀린 쪽을 잡으면 끝까지 거기 박힌다.
        // **지그재그보다 일관된 오류가 낫다고 보고 고른 트레이드오프지 공짜가 아니다** — sticky가
        // 없으면 두 도로를 왔다 갔다 해서 더 눈에 띈다. 적립은 이 선을 안 쓰므로 영향이 없다.
        val hit = lastHit?.let { roads.snapOnto(it.segmentId, raw) } ?: roads.locate(raw)
        if (hit == null) {
            onUnsnapped(raw)
            return
        }
        unsnappedStreak = 0
        hasSnapped = true
        // 도로 밖을 달리다 돌아왔다 — 원본 조각을 닫고 스냅 조각을 새로 연다.
        if (pendingRaw.size >= UNSNAPPED_RUN_THRESHOLD) closeCurrent(carryBoundary = true)
        pendingRaw.clear()

        val previous = lastHit
        when {
            previous == null -> current += hit.snapped
            // 같은 구간 위를 움직였다 — 조각당 정점이 median 2(= 직선)라 사이에 넣을 점이 없다.
            previous.segmentId == hit.segmentId -> current += hit.snapped
            else -> {
                val bridge = walk(previous, hit)
                if (bridge == null) {
                    // 못 닿았다. **간격으로 갈라서 처리한다 — 직선이 다 같은 직선이 아니다.**
                    //
                    // 실측해 보니 못 닿는 자리의 성격이 둘이다(2026-12-26).
                    // ```
                    //  짧은 간격(20m 안팎)  두 점 다 도로에 제대로 붙었는데 **나란한 별개의 길**에
                    //                       붙었다 — 큰 길이 방향별 way 둘로 들어와 끝점이 수십~수백 m
                    //                       떨어져 있다(실측 14.9~184m). 그 사이를 잇는 직선은 차로
                    //                       폭만큼만 옆으로 틀어지고 **건물 위를 지나지 않는다**
                    //  긴 간격(터널·GPS 소실) 블록을 통째로 가로지른다 — 없애려던 "건물 위 선"의
                    //                       큰 버전이다. 끊는 게 맞다
                    // ```
                    // 가르는 거리는 **[hopLimit]이 전제한 거리를 그대로 쓴다** — 상한 홉 수만큼
                    // 구간을 걸었을 때의 길이다. 새 상수를 만들면 둘이 조용히 어긋난다.
                    //
                    // 실측(2026-12-26): 못 닿은 5건(간격 16~28m)이 전부 이어져 **그로 인한 끊김이
                    // 0**이 됐고, 늘어난 길이 49m가 이어 붙인 간격 합 47m와 거의 같다 — 옆으로
                    // 새지 않고 간격만큼만 늘었다.
                    if (GeoMath.distanceMeters(previous.snapped, hit.snapped) > MAX_HOP_LIMIT * MEDIAN_SEGMENT_METERS) {
                        closeCurrent()
                    }
                } else {
                    current.addAll(bridge)
                }
                current += hit.snapped
            }
        }
        lastHit = hit
    }

    private fun onUnsnapped(raw: LatLon) {
        unsnappedStreak++
        pendingRaw += raw
        when {
            // 임계를 넘는 순간 "도로 밖"으로 확정하고, 그때까지 스냅해 둔 선을 끊는다 — 스냅된 선과
            // 원본 선을 한 조각에 섞으면 그 이음매가 도로를 가로지른다.
            pendingRaw.size == UNSNAPPED_RUN_THRESHOLD -> {
                closeCurrent(carryBoundary = true)
                current.addAll(pendingRaw)
                lastHit = null
            }
            pendingRaw.size > UNSNAPPED_RUN_THRESHOLD -> current += raw
            // 아직 이상치일 수 있다 — 다음 점이 도로에 붙으면 통째로 버린다.
        }
    }

    /**
     * 지금 조각을 닫는다. [carryBoundary]면 **마지막 점을 다음 조각의 첫 점으로 넘긴다.**
     *
     * ## 왜 넘기나 — 안 넘기면 전환마다 한 샘플이 빈다
     * 스냅 조각은 점 N에서 끝나고 원본 조각은 점 N+1부터 시작한다. 그 사이가 **그려지지 않는다.**
     * 러닝 줌에서 한 샘플은 조깅 14m(화면 55px) · 걷기 5m(20px)이고, 선 폭이 16px이라 **선 굵기만
     * 한 구멍**으로 보인다. 도로 밖 구간 하나마다 들어갈 때·나올 때 **둘씩** 생긴다.
     *
     * 점 하나짜리 조각이 [paths]의 `size >= 2`에 걸려 **통째로 사라지던 것**도 같이 풀린다 —
     * 그 점이 다음 조각의 첫 점으로 살아남는다.
     *
     * **새 규칙이 아니다.** `LiveRoadClassifier`가 흰색/금색을 가를 때 같은 문제를 같은 방법으로
     * 풀어 뒀다("색이 바뀌는 지점을 양쪽 구간이 공유해야 선이 안 끊겨 보인다").
     *
     * ⚠ **못 닿아서 끊는 자리에서는 넘기지 않는다.** 거기는 "어떻게 지나갔는지 모른다"라서 비워
     * 두는 것이고, 이어 붙이면 블록을 가로지르는 직선이 된다 — 없애려던 그 선이다.
     */
    private fun closeCurrent(carryBoundary: Boolean = false) {
        val boundary = current.lastOrNull()
        if (current.size >= 2) finished += current.toList()
        current = mutableListOf()
        if (carryBoundary && boundary != null) current += boundary
    }

    /**
     * 두 점 사이에 허용할 홉 수 — **고정값이 아니라 거리에서 끌어낸다.**
     *
     * 이상치를 버리면([UNSNAPPED_RUN_THRESHOLD]) 남은 두 점의 간격이 그만큼 벌어진다. 상한이
     * 고정이면 **이상치를 지운 보상으로 선이 끊긴다** — 버린 이유가 "앞뒤를 사슬로 이으면 길 위로
     * 지나간다"였는데 그 이음이 상한에 걸려 실패하는 셈이다.
     * ```
     *  평소 15~20m        -> 1 + 2 = 3홉
     *  전력질주 30m        -> 2 + 2 = 4홉
     *  2점 버린 뒤 60m     -> 3 + 2 = 5홉   <- 저절로 넓어진다
     *  터널 300m          -> 상한에 걸려 6홉에서 포기
     * ```
     * **절대 상한을 둔다.** 6홉이면 도로 기준 약 170m인데, 그보다 멀리 떨어진 두 점을 "이렇게
     * 지나갔다"고 주장하는 것 자체가 의심스럽다. 그래프를 더 펴 봐야 비용만 든다.
     */
    private fun hopLimit(from: LatLon, to: LatLon): Int {
        val needed = ceil(GeoMath.distanceMeters(from, to) / MEDIAN_SEGMENT_METERS).toInt() + HOP_SLACK
        return needed.coerceIn(MIN_HOP_LIMIT, MAX_HOP_LIMIT)
    }

    /**
     * [from] 구간에서 [to] 구간까지 **끝점이 일치하는 이웃 조각을 따라** 걸어간 중간 좌표들.
     * 못 닿으면 null.
     *
     * 너비 우선으로 펴되 **밟은 조각을 다시 안 본다** — 그게 이 걷기를 경로 탐색이 아니라 유한한
     * 인접 추적으로 묶어 둔다. 가장 먼저 닿은 길을 쓰고, 더 나은 길을 찾으려 하지 않는다.
     *
     * 양 끝 구간의 **내부 정점은 넣지 않는다**(스냅된 점에서 바로 끝점으로 간다) — 조각당 정점이
     * median 2라 대개 넣을 게 없고, p90(5정점)이어도 28m 안에서 몇 m 어긋날 뿐이다. 중간 조각은
     * 정점을 전부 넣는다 — **커브가 거기서 나온다.**
     */
    private fun walk(from: Hit, to: Hit): List<LatLon>? {
        val goals = endpointsOf(from = to.segmentId)
        if (goals.isEmpty()) return null

        // 출발 구간의 끝점에서 시작한다 — 어느 쪽으로 나갈지 모르니 둘 다 후보다. `trail`은 그
        // 노드까지 이어 온 좌표들이고, 그대로 돌려주면 선이 된다.
        var frontier = endpointsOf(from = from.segmentId).map { node -> node to listOf(node.toLatLon()) }
        if (frontier.isEmpty()) return null

        // 0홉 — 두 구간이 끝점을 공유한다. 구간 median 28m에 점 간격 15~20m라 **이게 제일 흔하다.**
        frontier.firstOrNull { (node, _) -> node in goals }?.let { return it.second }

        val visitedNodes = frontier.mapTo(mutableSetOf()) { it.first }
        val visitedPieces = mutableSetOf<PieceKey>()

        repeat(hopLimit(from.snapped, to.snapped)) {
            val next = mutableListOf<Pair<NodeKey, List<LatLon>>>()
            for ((node, trail) in frontier) {
                for (piece in piecesAt(node)) {
                    if (!visitedPieces.add(piece.key)) continue
                    val exit = piece.otherEnd(node) ?: continue
                    // 첫 정점은 지금 서 있는 노드라 빼고 붙인다 — 안 그러면 좌표가 겹친다.
                    val extended = trail + piece.verticesFrom(node).drop(1)
                    if (exit in goals) return extended
                    if (!visitedNodes.add(exit)) continue
                    next += exit to extended
                }
            }
            if (next.isEmpty()) return null
            frontier = next
        }
        return null
    }

    private fun endpointsOf(from: Long): Set<NodeKey> =
        roads.lines(from)
            .filter { it.size >= 2 }
            .flatMapTo(mutableSetOf()) { listOf(it.first().nodeKey(), it.last().nodeKey()) }

    /** [node] 좌표를 끝점으로 갖는 조각들 — 바운딩 박스로 후보를 추리고 좌표가 같은 것만 남긴다. */
    private fun piecesAt(node: NodeKey): List<Piece> {
        val pieces = mutableListOf<Piece>()
        roads.segmentIdsNear(node.toLatLon()).forEach { segmentId ->
            roads.lines(segmentId).forEachIndexed { index, line ->
                if (line.size < 2) return@forEachIndexed
                if (line.first().nodeKey() == node || line.last().nodeKey() == node) {
                    pieces += Piece(PieceKey(segmentId, index), line)
                }
            }
        }
        return pieces
    }

    /** [Roads]의 실제 구현 — 로컬 `road_segment` 인덱스를 본다. */
    class DatabaseRoads(
        private val database: RunvealDatabase,
        private val locator: RoadSegmentLocator = RoadSegmentLocator(database),
        private val matchDistanceM: Double = RoadSegmentLocator.DEFAULT_MATCH_DISTANCE_M,
    ) : Roads {
        override fun locate(point: LatLon): Hit? {
            val hit = locator.locate(point) ?: return null
            val snapped = locator.samplePoints(hit.segmentId).getOrNull(hit.sampleIndex) ?: return null
            return Hit(hit.segmentId, snapped)
        }

        override fun snapOnto(segmentId: Long, point: LatLon): Hit? {
            val lines = locator.rawLines(segmentId)
            if (lines.isEmpty()) return null
            if (SegmentCoverageMatcher.distanceToPathsMeters(point, lines) > matchDistanceM) return null
            val samples = locator.samplePoints(segmentId)
            val snapped = samples.minByOrNull { GeoMath.distanceMeters(point, it) } ?: return null
            return Hit(segmentId, snapped)
        }

        override fun lines(segmentId: Long): List<List<LatLon>> = locator.rawLines(segmentId)

        override fun segmentIdsNear(point: LatLon): List<Long> =
            database.roadSegmentIndexQueries.selectNear(
                maxLat = point.lat + NODE_MATCH_PADDING_DEGREES,
                minLat = point.lat - NODE_MATCH_PADDING_DEGREES,
                maxLon = point.lon + NODE_MATCH_PADDING_DEGREES,
                minLon = point.lon - NODE_MATCH_PADDING_DEGREES,
            ).executeAsList().map { it.segment_id }
    }

    companion object {
        /**
         * 도로에서 **연속** 이만큼 떨어지면 "진짜 도로 밖"으로 보고 원본 점을 그대로 그린다.
         *
         * 15m 밖으로 벗어나는 원인이 둘인데 처방이 반대라 갈라야 한다.
         * ```
         *  건물 반사(도심)     1~2점만 튄다. 근처에 도로가 있다   -> 버린다. 앞뒤를 사슬로 이으면 길 위로 지난다
         *  공원·산길·신설도로   계속 안 붙는다. 근처에 도로가 없다 -> 원본을 쓴다. 안 그리면 공원 러닝이 사라진다
         * ```
         * 가르는 기준은 **지속성**이다. GPS 5초 간격이니 3점이면 15초 — 반사 이상치는 그만큼
         * 이어지지 않고, 공원을 가로지르면 그보다 훨씬 오래 이어진다.
         *
         * **인덱스가 아예 없는 구에서는 이 규칙이 저절로 "전부 원본"으로 떨어진다** — 따로 분기를
         * 두지 않아도 지금 폴백과 같은 동작이 된다.
         */
        const val UNSNAPPED_RUN_THRESHOLD = 3

        /** 구간 길이 median(m) — 실측값이다(`segments-G1.sample.json` 6,969구간). */
        const val MEDIAN_SEGMENT_METERS = 28.0

        /** 거리로 센 홉 수에 얹는 여유 — 짧은 연결 구간(p25 12m)이 끼어도 닿게 한다. */
        const val HOP_SLACK = 2

        const val MIN_HOP_LIMIT = 3

        /** 약 170m. 그보다 멀면 "이렇게 지나갔다"는 주장 자체가 의심스럽다 — `hopLimit` 주석. */
        const val MAX_HOP_LIMIT = 6

        /** 노드 후보를 추릴 바운딩 박스 여유 — 약 0.1m. 비교 자체는 좌표 완전 일치로 한다. */
        const val NODE_MATCH_PADDING_DEGREES = 1e-6
    }
}

/** 좌표 하나를 그래프 노드로 쓴다 — 끝점이 **좌표까지 정확히** 일치하므로 반올림이 필요 없다. */
private data class NodeKey(val lat: Double, val lon: Double) {
    fun toLatLon() = LatLon(lat = lat, lon = lon)
}

private fun LatLon.nodeKey() = NodeKey(lat, lon)

private data class PieceKey(val segmentId: Long, val lineIndex: Int)

private class Piece(val key: PieceKey, val vertices: List<LatLon>) {
    fun otherEnd(node: NodeKey): NodeKey? = when (node) {
        vertices.first().nodeKey() -> vertices.last().nodeKey()
        vertices.last().nodeKey() -> vertices.first().nodeKey()
        else -> null
    }

    /** [node]에서 출발하는 방향으로 정렬한 정점들. */
    fun verticesFrom(node: NodeKey): List<LatLon> =
        if (vertices.first().nodeKey() == node) vertices else vertices.reversed()
}
