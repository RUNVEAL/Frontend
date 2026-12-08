package com.sloth.runveal.ios

import com.sloth.runveal.data.local.FileStore
import com.sloth.runveal.data.local.RunvealDatabaseProvider
import com.sloth.runveal.data.local.TrackLocalStore
import com.sloth.runveal.dong.region.RegionHierarchyParser
import com.sloth.runveal.map.GeoMath
import com.sloth.runveal.map.LatLon
import com.sloth.runveal.match.ChunkedMatcher
import com.sloth.runveal.match.MatchedPathFilter
import com.sloth.runveal.match.ServerRoadMatcher
import com.sloth.runveal.network.match.MatchPurpose
import com.sloth.runveal.network.meta.MetaApi
import com.sloth.runveal.network.meta.MetaHolder
import com.sloth.runveal.recording.RecordingJournal
import com.sloth.runveal.recording.RecordingRecoveryHolder
import com.sloth.runveal.recording.RecordingSavePolicy
import com.sloth.runveal.recording.RecoveredRunNotice
import com.sloth.runveal.recording.TrackPoint
import com.sloth.runveal.recording.TrackRecorder
import com.sloth.runveal.result.DongRateChange
import com.sloth.runveal.result.DongRateChanges
import com.sloth.runveal.result.LiveMatchHolder
import com.sloth.runveal.result.LiveNewRoadHolder
import com.sloth.runveal.result.TrackResult
import com.sloth.runveal.result.TrackResultHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSDate
import platform.Foundation.NSISO8601DateFormatter
import platform.Foundation.NSUUID
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeIntervalSince1970

/** 러닝 중 도로 매칭 재요청 간격 — `/meta`의 분당 30회 제한(§5.6)에 여유 있게 걸리고,
 * §3.6.1의 "10초 간격으로 줄인 것" 전처리 단위와도 맞춘다. */
private const val LIVE_MATCH_INTERVAL_MS = 10_000L

private const val MATCH_STATE_FAILED = "FAILED"

/**
 * 러닝 한 번의 수명을 관리한다 — Android `TrackingService`의 **로직 부분**과 같다
 * (`docs/running/recording-lifecycle.md` §3/§4.1/§5/§6).
 *
 * 위치 수신(CoreLocation)과 백그라운드 유지는 플랫폼 몫이라 Swift가 하고
 * ([RunvealRunTracker]), 여기로는 [addLocation]으로 점만 넣어 준다. 그 외 — 실시간 매칭 루프,
 * 종료 시 GPX·DB 저장, 최종 매칭, 구간 인덱스 들여오기, 결과 publish — 는 모두 여기서 끝낸다.
 *
 * Android는 Foreground Service 알림을 띄우지만 iOS는 알림 대신 백그라운드 위치 모드를 쓴다 —
 * 알림 관련 코드가 없는 게 그 차이다.
 */
class IosRunSession(
    /**
     * 번들 계층 원본(150KB) — 달린 구의 구간 인덱스를 들여올 때, 그리고 결과 화면의 동별 탐험률
     * 변화에 쓸 **동 이름**을 찾을 때 쓴다.
     *
     * 예전엔 이름 하나 때문에 4.3MB 동 경계 geoJSON을 통째로 파싱했다. 계층 파일도 서버
     * `index.geojson`에서 생성해서 `adm_cd2`가 그대로 맞는다.
     */
    private val regionHierarchyJson: String,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val fileStore = FileStore()
    private val trackLocalStore = TrackLocalStore(RunvealDatabaseProvider.database, fileStore)
    private var liveMatchJob: Job? = null

    /** 이미 기록 중이면 무시한다. */
    fun start(nowEpochMs: Long) {
        if (RunvealRecorder.snapshot().phase == RecordingPhase.RECORDING) return

        // 이전 결과가 남아 있으면 새 결과 화면이 잠깐 옛 값을 보여준다.
        TrackResultHolder.clear()
        // 지난 러닝의 매칭 선이 새 러닝 시작 직후 잠깐 겹쳐 보이지 않게.
        LiveMatchHolder.clear()
        // 같은 이유 — 새 러닝은 "새로 탐험한 길 0.00km"부터 시작해야 한다.
        LiveNewRoadHolder.clear()

        val id = NSUUID().UUIDString
        TrackRecorder.start(id = id, startedAtEpochMs = nowEpochMs)
        // 프로세스가 죽어도 여기까지는 남게 점을 파일에 같이 적는다([RecordingJournal]). **같은
        // id·같은 시작 시각**으로 열어야 복구한 기록이 원래 기록과 같은 것이 된다.
        RecordingJournal.begin(id = id, startedAtEpochMs = nowEpochMs)
        startLiveMatchLoop()
    }

    /**
     * 위치 수신을 멈추는 건 Swift 쪽 — 여기서는 기록 상태만 바꾼다.
     *
     * 일시정지/재개도 일지에 적어 둬야 복구한 기록의 경과 시간이 화면에 찍혔던 숫자와 같아진다.
     * `TrackRecorder`가 무시하는 상태에서는 일지에도 적지 않는다 — 한쪽만 들어가면 복구할 때
     * 멈춤 구간이 어긋난다.
     */
    fun pause(nowEpochMs: Long) {
        if (RunvealRecorder.snapshot().phase != RecordingPhase.RECORDING) return
        RecordingJournal.markPaused(nowEpochMs)
        TrackRecorder.pause(nowEpochMs)
    }

    fun resume(nowEpochMs: Long) {
        if (RunvealRecorder.snapshot().phase != RecordingPhase.PAUSED) return
        RecordingJournal.markResumed(nowEpochMs)
        TrackRecorder.resume(nowEpochMs)
    }

    /**
     * [saveRecord]가 false면 100m/1분을 못 채운 러닝이라 GPX·track row를 아예 만들지 않고 버린다
     * (판단은 호출부 — `RecordingSavePolicy`). 그때는 [TrackResultHolder]도 publish하지 않는다 —
     * 결과 화면으로 넘어가지 않으니 기다리는 쪽이 없다.
     *
     * [onSaveFinished]는 저장이 **끝났다는 신호**다 — 성공이든 실패든, 저장할 게 없어 바로 끝나는
     * 경우에도 꼭 한 번 불린다. Swift가 이걸로 백그라운드 실행 시간을 놓는다
     * ([RunvealRunTracker]의 저장 보증). 메인 디스패처에서 부른다 — 이 파일 밖 콜백 규약과 같다
     * (`RunvealFlowWatchers`).
     */
    fun stop(nowEpochMs: Long, saveRecord: Boolean, onSaveFinished: () -> Unit) {
        liveMatchJob?.cancel()
        liveMatchJob = null
        LiveMatchHolder.clear()
        LiveNewRoadHolder.clear()

        // `finish()`가 점 목록을 복사해서 돌려주므로(TrackRecorder.finish) 저장을 띄우기 전에
        // 리셋해도 안전하다.
        val finished = RunvealRecorder.finish(finishedAtEpochMs = nowEpochMs)
        TrackRecorder.reset()

        if (finished == null) {
            // 끝낼 기록이 없다 — 일지는 **건드리지 않는다.** 남아 있다면 다른(끊긴) 러닝의 것이고,
            // 그걸 지우면 복구할 게 없어진다.
            onSaveFinished()
            return
        }
        if (!saveRecord) {
            RecordingJournal.clear() // 사용자가 버린 러닝 — 복구할 이유가 없다.
            onSaveFinished()
            return
        }
        scope.launch {
            // 저장이 성공한 **뒤에** 일지를 버린다 — 저장 중에 죽으면 다음 실행이 복구해야 한다.
            if (runCatchingSave(finished)) RecordingJournal.clear()
            withContext(Dispatchers.Main) { onSaveFinished() }
        }
    }

    /**
     * CoreLocation이 받은 점 하나 — 녹화 중이 아니면 조용히 무시된다.
     *
     * 녹화 중일 때만 메모리와 일지에 **둘 다** 넣는다. 한쪽에만 들어가면 복구한 기록이 원래
     * 기록과 달라진다 — 그래서 `TrackRecorder.addRawPoint`가 자기 안에서 거르는 조건
     * (`Recording`이 아니면 무시)을 여기서 먼저 똑같이 본다.
     */
    fun addLocation(
        lat: Double,
        lon: Double,
        accuracyMeters: Float,
        speedMps: Float,
        timeEpochMs: Long,
    ) {
        if (RunvealRecorder.snapshot().phase != RecordingPhase.RECORDING) return
        val point = TrackPoint(
            lat = lat,
            lon = lon,
            accuracyMeters = accuracyMeters,
            speedMps = speedMps,
            timeEpochMs = timeEpochMs,
        )
        TrackRecorder.addRawPoint(point)
        RecordingJournal.appendPoints(listOf(point))
    }

    fun dispose() {
        liveMatchJob?.cancel()
        liveMatchJob = null
    }

    /**
     * 지난 실행에서 끊긴 러닝을 **정상 종료와 같은 경로로** 저장한다 — 사용자에게 묻지 않는다.
     * 끊긴 지점까지 남기는 게 버리는 것보다 언제나 낫고, "이어서 뛰기"는 몇 시간 뒤에 앱을 열었을
     * 때 의미가 없다. 저장했다는 사실만 [RecordingRecoveryHolder]로 알린다(Android와 같은 결정).
     *
     * 앱이 켜질 때 한 번 부른다(`RunvealRootView`). iOS에서 이 상황은 OS가 절전 정책으로 앱을
     * 재우는 게 아니라 **메모리 압박으로 백그라운드 앱을 종료**하는 경우다 — 그래서 알림 문구에
     * Android처럼 "배터리 절전 설정"을 짚는 자리가 없다.
     *
     * 중간에 끊겨도 **다음 실행이 다시 집는다** — 일지는 저장이 성공한 뒤에만 지우고, row가 이미
     * 들어가 있으면 다시 넣지 않는다. 그래서 따로 완료 신호를 Swift에 주지 않는다.
     */
    fun recoverInterruptedRun() {
        // 녹화 중에 들어오면 지금 쓰고 있는 일지를 읽어 같은 러닝을 두 번 저장한다.
        if (RunvealRecorder.snapshot().phase != RecordingPhase.IDLE) return
        if (!RecordingJournal.exists()) return

        scope.launch {
            val recovered = RecordingJournal.loadOrNull()
            if (recovered == null) {
                // 헤더가 깨졌거나 점이 하나도 없는 파일 — 시작 직후 죽은 경우다. 버린다.
                RecordingJournal.clear()
                return@launch
            }
            val finished = recovered.toFinished().toSnapshot()
            val distanceMeters = GeoMath.totalDistanceMeters(
                finished.filteredPoints.map { LatLon(lat = it.lat, lon = it.lon) },
            )
            // 100m·1분은 정상 종료에서도 버리는 기준이다([RecordingSavePolicy]) — 복구라고 다르게
            // 두면 신호만 받아보려 몇 초 켠 러닝이 끊길 때마다 기록에 쌓인다.
            if (!RecordingSavePolicy.isSavable(distanceMeters, recovered.elapsedMs)) {
                RecordingJournal.clear()
                return@launch
            }
            // 이미 들어가 있으면 다시 넣지 않는다 — `track` row를 넣은 **뒤** 일지를 지우기 전에
            // 죽으면 같은 파일이 그대로 남는다. 그때 또 insert하면 id가 PRIMARY KEY라 터지고,
            // 터지면 일지를 못 지워서 앱을 켤 때마다 같은 실패를 되풀이한다.
            val alreadySaved = trackLocalStore.database.trackQueries
                .selectById(recovered.id)
                .executeAsOneOrNull() != null

            if (alreadySaved || runCatchingSave(finished)) {
                RecordingJournal.clear()
                RecordingRecoveryHolder.publish(
                    RecoveredRunNotice(
                        trackId = recovered.id,
                        distanceMeters = distanceMeters,
                        elapsedMs = recovered.elapsedMs,
                    ),
                )
            }
        }
    }

    /**
     * 녹화 중 주기적으로 지금까지의 필터링된 점을 그대로 `/match`(LIVE)에 보내 도로에 맞춘 선을
     * [LiveMatchHolder]에 publish한다. 일시정지 중엔 새 점이 없어 건너뛴다. 실패해도 큐/재시도 없이
     * 다음 주기에 다시 시도 — 화면은 마지막 성공 결과를 그대로 보여준다.
     */
    private fun startLiveMatchLoop() {
        liveMatchJob?.cancel()
        liveMatchJob = scope.launch {
            while (true) {
                delay(LIVE_MATCH_INTERVAL_MS)
                if (RunvealRecorder.snapshot().phase != RecordingPhase.RECORDING) continue
                val points = RunvealRecorder.currentFilteredPath()
                if (points.size < 2) continue
                try {
                    val matcher = ServerRoadMatcher(resolveMapVersion(), MatchPurpose.LIVE)
                    val result = ChunkedMatcher.matchInChunks(matcher, points)
                    // 서버가 도로 데이터 없는 구간을 도로망으로 메워서 주기 때문에, 원본 GPS와
                    // 동떨어진 부분은 잘라내고 조각으로 나눈다 — 안 거르면 안 지난 길이 지도에
                    // 그려진다.
                    LiveMatchHolder.publish(MatchedPathFilter.keepNearRecordedPoints(result.path, points))
                } catch (_: Exception) {
                    // 다음 주기에 다시 시도한다.
                }
            }
        }
    }

    /**
     * 저장이 터져도 일지를 **남긴다** — 다음 실행의 [recoverInterruptedRun]이 다시 시도한다.
     * 터진 자리에서 일지를 지우면 다 뛴 러닝이 통째로 사라진다.
     */
    private suspend fun runCatchingSave(finished: RecordingSnapshot): Boolean {
        // id가 없으면 저장할 게 없다 — 일지를 지우지 않도록 실패로 센다.
        if (finished.id == null) return false
        return try {
            saveFinishedTrack(finished)
            true
        } catch (e: Exception) {
            println("[Runveal] 기록 저장 실패 — 일지를 남겨 다음 실행에서 다시 시도한다: $e")
            false
        }
    }

    /** §5 "기록 종료 시": GPX 먼저 쓰고 성공해야 `track` insert. 저장 후 §6 최종본 매칭을 이어서 돌린다. */
    private suspend fun saveFinishedTrack(finished: RecordingSnapshot) {
        val filteredPoints = finished.filteredPoints
        val distanceMeters = GeoMath.totalDistanceMeters(
            filteredPoints.map { LatLon(lat = it.lat, lon = it.lon) },
        )
        val id = finished.id ?: return
        trackLocalStore.saveTrack(
            id = id,
            startedAtEpochMs = finished.startedAtEpochMs,
            finishedAtEpochMs = finished.finishedAtEpochMs,
            distanceMeters = distanceMeters,
            pointCountFiltered = filteredPoints.size,
            // Android는 raw 점도 따로 저장하는데, iOS는 `RecordingSnapshot`에 filtered만 담아
            // 넘기므로 같은 목록을 쓴다 — raw GPX는 필터 디버깅용이라 기능에 영향이 없다.
            pointCountRaw = filteredPoints.size,
            filteredGpx = buildGpx(filteredPoints),
            rawGpx = buildGpx(filteredPoints),
            nowEpochMs = finished.finishedAtEpochMs,
            pausedDurationMs = finished.pausedDurationMs,
        )
        matchAndRecord(finished, id, distanceMeters)
    }

    /**
     * §6 "최종본 — 전체 매칭과 저장". 점이 2000개를 넘으면 `ChunkedMatcher`가 알아서 쪼갠다. 실패해도
     * GPX는 이미 저장돼 있으니 `match_state = FAILED`로만 남긴다. 성공/실패/점 부족 어느 경우든 결과
     * 화면이 무한 로딩에 빠지지 않게 [TrackResultHolder]는 항상 publish한다.
     */
    private suspend fun matchAndRecord(finished: RecordingSnapshot, trackId: String, distanceMeters: Double) {
        val points = finished.filteredPoints.map { LatLon(lat = it.lat, lon = it.lon) }
        // 일시정지를 뺀다 — 러닝 화면에 찍히던 숫자와 결과 화면이 같아야 한다
        // (Track.sq `paused_duration_ms` 주석).
        val elapsedMs = (finished.finishedAtEpochMs - finished.startedAtEpochMs - finished.pausedDurationMs)
            .coerceAtLeast(0)

        if (points.size < 2) {
            publishResult(trackId, finished, distanceMeters, elapsedMs, 0.0, emptyList(), listOf(points), emptyList())
            return
        }

        try {
            val matcher = ServerRoadMatcher(resolveMapVersion(), MatchPurpose.LIVE)
            val result = ChunkedMatcher.matchInChunks(matcher, points)

            // 이번에 달린 구의 road_segment 인덱스가 없으면 여기서 들여온다 — 없으면 segmentId를
            // 길이/동으로 못 바꿔서 이번 결과가 전부 집계에서 빠진다. 전국을 들여오면 896MB·400만
            // 구간이라 끝나지 않으므로 달린 구만 받는다(§3.6.2 sigunguCodes).
            IosRoadSegmentIndexImporter().importIfNeeded(
                sigunguCodes = result.sigunguCodes,
                regionHierarchyJson = regionHierarchyJson,
            )

            val beforeWalked = trackLocalStore.walkedLengthByDong()

            // 서버 매칭 결과를 두 군데서 거른다 — 안 거르면 안 지난 길이 "가본 길"로 그려지고
            // 동 탐험률도 부풀려진다(서버가 도로 데이터 없는 구간을 도로망으로 메워서 주기 때문).
            //  - 경로: 실제 GPS와 동떨어진 부분을 잘라내고 조각으로 나눈다.
            //  - 구간: 로컬 구간 인덱스의 도로선과 대조해 GPS가 진짜 지나간 것만 적립한다.
            val matchedPaths = MatchedPathFilter.keepNearRecordedPoints(result.path, points)
            val runPaths = matchedPaths.ifEmpty { listOf(points) }
            // 구간 전체가 아니라 그 구간에서 **지나간 부분만** 적립한다.
            val coverages = trackLocalStore.coverageOnPaths(runPaths)

            // "새로 탐험한 길"은 러닝 중 배지·금색 선과 **같은 기준**으로 센다 — 달린 선에서 아직 안
            // 가본 도로 위를 지난 부분의 길이다. 적립(구간 단위)으로 세면 러닝 중엔 0.38km였는데 결과는
            // 0km로 나오는 일이 생긴다: 그 구간이 로컬 인덱스에 없거나 이미 적립돼 있으면 0이 되기 때문.
            // 적립보다 **먼저** 분류해야 이번 러닝으로 막 적립될 구간이 "가본 길"로 바뀌기 전 상태를 본다.
            val classifier = IosLiveRoadClassifier().also { it.refreshExploredSegments() }
            val classified = classifier.classifyPaths(runPaths)

            val summary = trackLocalStore.recordMatchResult(
                trackId = trackId,
                matchedPaths = matchedPaths,
                coverages = coverages,
                nowEpochMs = nowEpochMillis(),
            )
            val afterWalked = trackLocalStore.walkedLengthByDong()

            publishResult(
                trackId = trackId,
                finished = finished,
                distanceMeters = distanceMeters,
                elapsedMs = elapsedMs,
                newRoadMeters = classified.newRoadMeters,
                dongStats = buildDongStats(summary.touchedDongAdmCodes, beforeWalked, afterWalked),
                // 결과 카드도 지도의 가본 길·러닝 중 선과 **같은** 경로를 쓴다 — 서버가 메워 준 부분을
                // 결과 카드만 그대로 그리면 러닝 중 보던 선과 전혀 다른 길이 나온다. 조각 그대로
                // 넘긴다(이어 붙이면 잘라낸 구간이 직선으로 되살아난다).
                routePaths = runPaths,
                // 금색 덧그림도 구간 전체가 아니라 **실제로 지난 부분**이다 — 러닝 중 금색 선과 같다.
                newRoadPaths = classified.newRuns,
            )
        } catch (_: Exception) {
            trackLocalStore.database.trackQueries.updateMatchState(
                match_state = MATCH_STATE_FAILED,
                confidence_score = null,
                unmatched_point_count = null,
                updated_at_epoch_ms = nowEpochMillis(),
                id = trackId,
            )
            publishResult(trackId, finished, distanceMeters, elapsedMs, 0.0, emptyList(), listOf(points), emptyList())
        }
    }

    private fun publishResult(
        trackId: String,
        finished: RecordingSnapshot,
        distanceMeters: Double,
        elapsedMs: Long,
        newRoadMeters: Double,
        dongStats: List<DongRateChange>,
        routePaths: List<List<LatLon>>,
        newRoadPaths: List<List<LatLon>>,
    ) {
        TrackResultHolder.publish(
            TrackResult(
                trackId = trackId,
                startedAtEpochMs = finished.startedAtEpochMs,
                distanceMeters = distanceMeters,
                elapsedMs = elapsedMs,
                newRoadMeters = newRoadMeters,
                dongStats = dongStats,
                routePaths = routePaths,
                newRoadPaths = newRoadPaths,
            ),
        )
    }

    /** 이번 트랙이 닿은 동만 — 거르는 규칙과 계산은 [DongRateChanges]에 있다(기록 불러오기 결과와
     * 같은 숫자를 보여 줘야 해서 공용). */
    private fun buildDongStats(
        touchedAdmCodes: Set<String>,
        beforeWalked: Map<String, Double>,
        afterWalked: Map<String, Double>,
    ): List<DongRateChange> {
        if (touchedAdmCodes.isEmpty()) return emptyList()
        // 동 이름은 계층 파일(150KB)에서 꺼낸다 — 예전엔 이름 하나 때문에 4.3MB 경계 geoJSON을
        // 통째로 파싱했다. 계층 파일도 서버 코드 체계로 만들어서 `adm_cd2`가 그대로 맞는다.
        val hierarchy = RegionHierarchyParser.parse(regionHierarchyJson)
        return DongRateChanges.build(
            touchedAdmCodes = touchedAdmCodes,
            beforeWalked = beforeWalked,
            afterWalked = afterWalked,
            totalLengths = trackLocalStore.totalLengthByDong(),
            namesByCode = hierarchy.sido
                .flatMap { sido -> sido.sigungu.flatMap { it.dongs } }
                .associate { it.code to it.name },
        )
    }

    /** 앱 실행 시 스플래시가 받아 둔 버전([MetaHolder])이 있으면 그대로 쓰고, 없으면 여기서 한 번 더
     * 받는다 — `/match` 요청엔 `mapVersion`이 꼭 있어야 한다. */
    private suspend fun resolveMapVersion(): String =
        MetaHolder.state.value?.mapVersions?.current
            ?: MetaApi().fetchMeta().also { MetaHolder.publish(it) }.mapVersions.current

    private fun buildGpx(points: List<TrackPoint>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<gpx version=\"1.1\" creator=\"RUNVEAL\">\n  <trk>\n    <trkseg>\n")
        val formatter = NSISO8601DateFormatter()
        points.forEach { point ->
            val date = NSDate.dateWithTimeIntervalSince1970(point.timeEpochMs / 1000.0)
            append("      <trkpt lat=\"${point.lat}\" lon=\"${point.lon}\">")
            append("<time>${formatter.stringFromDate(date)}</time>")
            append("<speed>${point.speedMps}</speed>")
            append("</trkpt>\n")
        }
        append("    </trkseg>\n  </trk>\n</gpx>\n")
    }

    private fun nowEpochMillis(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong()
}
