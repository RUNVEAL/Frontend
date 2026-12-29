package com.sloth.runveal.ios

import com.sloth.runveal.data.local.FileStore
import com.sloth.runveal.data.local.RunvealDatabaseProvider
import com.sloth.runveal.data.local.TrackLocalStore
import com.sloth.runveal.dong.region.RegionHierarchyParser
import com.sloth.runveal.map.snapshot.SnapshotRequest
import com.sloth.runveal.map.snapshot.SnapshotVariant
import com.sloth.runveal.chart.splitBars
import com.sloth.runveal.recording.RunSplits
import com.sloth.runveal.result.DongRateChanges
import kotlinx.coroutines.Dispatchers
// Kotlin/Native에서 `Dispatchers.IO`는 객체의 멤버가 아니라 **확장 프로퍼티**다(멤버 쪽은 internal).
// 이 import가 없으면 "Cannot access 'val IO': it is internal"로 깨진다 — 지우지 않는다.
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/**
 * "구간 기록" 한 줄 — 1km마다 끊은 페이스. [barRatio]는 막대 길이(0~1)로, **빠른 구간일수록 길다**
 * (가장 빠른 구간이 꽉 찬다). [isFastest]면 막대를 강조해 그린다.
 *
 * **[barRatio]가 0이면 "막대를 그리지 않음"이다** — 페이스를 낼 수 없는 구간이고 [paceLabel]도
 * 자리표시자([IosDateFormat.PACE_UNKNOWN_LABEL])가 들어온다. 정상 비율은 늘
 * `SPLIT_BAR_MIN_RATIO`(0.3) 이상이라 0과 섞이지 않는다. 공용 계산은 그 경우를 `null`로 말하는데
 * (`SplitBars.ratios`), 옵셔널을 Swift까지 끌고 가지 않으려고 이 층에서 0으로 접는다.
 */
data class RecordDetailSplitRow(
    val label: String,
    val paceLabel: String,
    val barRatio: Double,
    val isFastest: Boolean,
)

/**
 * 내보낼 GPX 한 벌 — 파일 이름과 내용. 이름을 Kotlin이 정해서 내려보내는 건 러닝 시각을
 * ([TrackSummary.startedAtEpochMs]) 여기서만 알기 때문이다.
 */
data class RecordGpxFile(
    /** 확장자까지 포함한 이름 — 받는 쪽에 **그대로 보인다**. `runveal_20261229_1026.gpx` */
    val fileName: String,
    val gpx: String,
)

/** "탐험률 변화" 한 줄 — 이 러닝 직전과 직후의 동네 탐험률(%). */
data class RecordDetailDongRow(
    val name: String,
    val beforePercent: Int,
    val afterPercent: Int,
)

/** 기록 상세에 그대로 찍히는 값들 — 포맷은 전부 여기서 끝낸다(Android `RecordDetailViewModel`). */
data class RecordDetailData(
    val title: String,
    val dateTimeLabel: String,
    val distanceValue: String,
    val newRoadValue: String,
    val elapsedLabel: String,
    val paceLabel: String,
    /** 칼로리는 아직 저장하는 값이 없어 "-"로 둔다 — 자리는 시안대로 지킨다. */
    val caloriesLabel: String,
    val dongStats: List<RecordDetailDongRow>,
    val splits: List<RecordDetailSplitRow>,
    /** 매칭 경로가 없으면(매칭 실패·점 부족) null이라 지도 자리에 플레이스홀더만 보인다. */
    val mapSnapshotRequest: SnapshotRequest?,
)

/**
 * 기록 상세 데이터 — Android `RecordDetailViewModel`의 DB 조회·포맷 부분에 해당한다.
 * 화면 상태(시트·다이얼로그 노출)는 Swift `RecordDetailViewModel`이 들고 있다.
 */
object IosRecordDetail {

    /** 칼로리는 아직 어디에도 저장하지 않는다 — 값이 생기기 전까지 자리만 지킨다. */
    private const val CALORIES_PLACEHOLDER = "-"

    private val store by lazy { TrackLocalStore(RunvealDatabaseProvider.database, FileStore()) }

    /**
     * 기록 한 건을 읽어 화면에 찍을 값으로 바꾼다. 없는 기록이면 null — 목록에서 지운 기록을
     * 뒤로가기로 되돌아와 다시 열었을 때가 그렇다.
     *
     * [regionHierarchyJson]은 동 이름을 붙이는 데 쓴다(번들 `korea_region_hierarchy.json`). iOS
     * 번들에서 읽는 건 Swift 몫이라 여기서는 넘겨받은 텍스트만 쓴다([DongBundleAssets]와 같은 규칙).
     */
    @Throws(Exception::class)
    suspend fun load(trackId: String, regionHierarchyJson: String): RecordDetailData? =
        withContext(Dispatchers.IO) {
            val track = store.trackSummary(trackId) ?: return@withContext null

            // 목록 썸네일과 같은 재료를 쓰되 크기만 결과 카드(RESULT_CARD)로 — 같은 경로라도
            // 자리마다 따로 캐시된다.
            val route = store.routesForTracks(listOf(trackId))[trackId].orEmpty()
            val newRoadPaths = store.newRoadPathsForTracks(listOf(trackId))[trackId].orEmpty()
            val newRoadMeters = store.newRoadMetersForTrack(trackId)

            RecordDetailData(
                // 역지오코딩으로 장소명을 채우기 전까지는 "저녁 러닝"처럼 시간대로 부른다(기록 탭과 같은 규칙).
                title = track.placeName
                    ?: "${IosDateFormat.timeOfDayLabel(track.startedAtEpochMs)} 러닝",
                dateTimeLabel = IosDateFormat.dateTimeLabel(track.startedAtEpochMs),
                distanceValue = formatKilometers(track.distanceMeters, 2),
                newRoadValue = "+" + formatKilometers(newRoadMeters, 1),
                elapsedLabel = IosDateFormat.elapsedLabel(track.elapsedMs),
                paceLabel = IosDateFormat.paceLabel(track.elapsedMs, track.distanceMeters),
                caloriesLabel = CALORIES_PLACEHOLDER,
                dongStats = loadDongStats(trackId, regionHierarchyJson),
                splits = loadSplits(trackId),
                mapSnapshotRequest = IosSnapshot.requestForPaths(
                    paths = listOf(route),
                    ownerId = trackId,
                    variant = SnapshotVariant.RESULT_CARD,
                    newRoadPaths = newRoadPaths,
                ),
            )
        }

    /** 앞뒤 공백을 다듬은 이름으로 바꾼다. 빈 이름이면 아무것도 하지 않는다. */
    @Throws(Exception::class)
    suspend fun rename(trackId: String, name: String): Boolean = withContext(Dispatchers.IO) {
        val newName = name.trim()
        if (newName.isEmpty()) return@withContext false
        store.renameTrack(trackId, newName, IosDateFormat.nowEpochMs())
        true
    }

    /**
     * 기록 한 건을 지운다. [TrackLocalStore.deleteTrack]이 GPX 파일까지 같이 지우고
     * `explored_segment` 커버리지를 남은 기록만으로 다시 만든다 — 그래서 **지운 러닝이 밝혀 둔 길과
     * 탐험률도 같이 줄어든다**. 그 캐시를 다시 만드는 비용이 있어 IO로 넘긴다.
     */
    @Throws(Exception::class)
    suspend fun delete(trackId: String) {
        withContext(Dispatchers.IO) { store.deleteTrack(trackId, IosDateFormat.nowEpochMs()) }
    }

    /**
     * 기록의 필터된 GPX 원문 — 없으면 null.
     *
     * **GPX 내보내기는 이걸 쓰지 않는다**([gpxFiles]가 파일 이름까지 붙여서 내려보낸다). 한때
     * 내보내기용으로 뚫어 둔 자리였는데 쓰이기 전에 용도가 갈렸다. Swift 호출부를 못 찾았지만
     * (grep 기준) **grep 0건은 지울 근거가 못 된다** — 이 저장소에서 Swift는 Kotlin 타입 이름을
     * 그대로 안 적는 경우가 있고, Mac이 없어 로컬 컴파일로 확인할 수도 없다.
     */
    @Throws(Exception::class)
    suspend fun gpx(trackId: String): String? = withContext(Dispatchers.IO) { store.filteredGpx(trackId) }

    /**
     * 내보낼 GPX 파일들 — 없으면 빈 목록(호출부가 안내를 띄운다. **조용히 넘어가지 않는다**).
     *
     * 파일은 러닝을 저장할 때 이미 디스크에 쓰여 있다([TrackLocalStore.saveTrack]) — 여기서 GPX를
     * 다시 만들지 않는다. 읽어서 사람이 읽는 이름을 붙이는 게 전부다(`id`가 UUID라 그대로 내보내면
     * 받는 쪽에 암호 같은 이름이 보인다).
     *
     * [includeRaw]면 원본 좌표 GPX도 한 벌 더 넣는다 — **디버그 빌드에서만 켠다**(그 판단은 Swift
     * `#if DEBUG`가 한다. 여기서 빌드 종류를 보지 않는 건, Kotlin 쪽엔 그걸 가를 깃발이 없고
     * 설정 토글도 만들지 않기로 했기 때문이다). 2026-12-29 로컬 매칭이 끊긴 걸 쫓을 때 팀원 기기에서
     * raw를 꺼낼 길이 없어 원인을 확정하지 못했다 — 필터된 GPX만으로는 "필터가 버린 건지 매칭이
     * 끊은 건지"를 가를 수 없다. 그 통로를 여는 게 이 기능의 목적 절반이다.
     *
     * 파일 이름은 **Android와 한 글자까지 같아야 한다** — 받는 사람이 두 앱에서 다른 걸 보면 안 된다.
     * 같은 분에 시작한 러닝 둘은 이름이 겹치지만(`HHmm`까지만 쓴다) 실제로 생기지 않고, 한 번에 두
     * 벌을 내보내는 디버그 빌드에서도 `_raw`가 붙어 서로 섞이지 않는다.
     */
    @Throws(Exception::class)
    suspend fun gpxFiles(trackId: String, includeRaw: Boolean): List<RecordGpxFile> = withContext(Dispatchers.IO) {
        val track = store.trackSummary(trackId) ?: return@withContext emptyList()
        val filtered = store.filteredGpx(trackId) ?: return@withContext emptyList()
        val stamp = IosDateFormat.fileStamp(track.startedAtEpochMs)

        val files = mutableListOf(RecordGpxFile(fileName = "runveal_$stamp.gpx", gpx = filtered))
        // raw는 없어도 내보내기를 멈추지 않는다 — filtered만 나간다. 원본은 디버깅용 덤이라
        // 그것 때문에 사용자가 쓰는 기능이 막히면 거꾸로다.
        if (includeRaw) {
            store.rawGpx(trackId)?.let { raw ->
                files += RecordGpxFile(fileName = "runveal_${stamp}_raw.gpx", gpx = raw)
            }
        }
        files
    }

    /**
     * 1km 구간별 페이스. 저장해 둔 GPX를 읽어([IosGpxPoints]) 공용 계산([RunSplits])에 넘긴다 —
     * 거리는 `track.distance_meters`가 아니라 점 사이를 다시 재서 쌓으므로 구간 경계가 실제 경로를 따른다.
     *
     * 막대 길이·강조·무효 구간 판정은 **공용 계산 한 곳**([splitBars])에서 받는다 — 길이가 걸린
     * 눈금(가장 느린 30%, 가장 빠른 100%)과 예외, 톨러런스가 모두 거기 있다. 호출부가 페이스를 다시
     * 거르지 않는 게 중요하다: 양쪽 플랫폼이 각자 필터를 걸면 한쪽이 빼먹었을 때 **조용히** 갈린다
     * (막대 길이는 맞는데 강조만 엉뚱한 줄에 붙는 화면이 나온다).
     *
     * **페이스를 낼 수 없는 구간이 있어도 섹션을 비우지 않는다.** 예전에는 가장 빠른 페이스가 0 이하면
     * 통째로 버렸는데, 그러면 멀쩡한 구간들까지 안 보인다. 그 한 줄만 막대 없이(0) 자리표시자 라벨로
     * 둔다.
     */
    private fun loadSplits(trackId: String): List<RecordDetailSplitRow> {
        val gpx = store.filteredGpx(trackId) ?: return emptyList()
        val splits = RunSplits.of(IosGpxPoints.parse(gpx))
        if (splits.isEmpty()) return emptyList()
        val bars = splitBars(splits.map { it.paceSecondsPerKm })
        return splits.mapIndexed { index, split ->
            val ratio = bars.ratios[index]
            RecordDetailSplitRow(
                label = "${split.index}km",
                paceLabel = if (ratio == null) {
                    IosDateFormat.PACE_UNKNOWN_LABEL
                } else {
                    IosDateFormat.paceSecondsLabel(split.paceSecondsPerKm)
                },
                barRatio = ratio ?: 0.0,
                isFastest = index in bars.emphasizedIndices,
            )
        }
    }

    /**
     * 그 러닝이 지난 동들의 탐험률 전/후. 분자는 기록 재생([TrackLocalStore.dongWalkedAroundTrack]),
     * 분모는 구간 인덱스 — 러닝 결과 화면과 **같은 공식**을 쓰려고 [DongRateChanges]를 거친다.
     */
    private fun loadDongStats(trackId: String, regionHierarchyJson: String): List<RecordDetailDongRow> {
        val walked = store.dongWalkedAroundTrack(trackId)
        if (walked.isEmpty()) return emptyList()
        return DongRateChanges.build(
            touchedAdmCodes = walked.map { it.admCd2 }.toSet(),
            beforeWalked = walked.associate { it.admCd2 to it.beforeMeters },
            afterWalked = walked.associate { it.admCd2 to it.afterMeters },
            totalLengths = store.totalLengthByDong(),
            namesByCode = dongNames(regionHierarchyJson),
        ).map {
            RecordDetailDongRow(
                name = it.name,
                beforePercent = it.beforePercent,
                afterPercent = it.afterPercent,
            )
        }
    }

    /** 이름을 못 읽으면 탐험률 줄만 비운다 — 나머지 기록은 그대로 보여준다. */
    private fun dongNames(regionHierarchyJson: String): Map<String, String> =
        try {
            RegionHierarchyParser.parse(regionHierarchyJson).sido
                .flatMap { sido -> sido.sigungu.flatMap { it.dongs } }
                .associate { it.code to it.name }
        } catch (_: Exception) {
            emptyMap()
        }
}
