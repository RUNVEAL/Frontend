package com.sloth.runveal.tabrecord

import android.util.Log
import com.sloth.runveal.auth.AndroidAppContextHolder
import com.sloth.runveal.chart.splitBars
import com.sloth.runveal.core.map.DongAssetRepository
import com.sloth.runveal.data.local.FileStore
import com.sloth.runveal.data.local.RunvealDatabaseProvider
import com.sloth.runveal.data.local.TrackLocalStore
import com.sloth.runveal.map.snapshot.SnapshotVariant
import com.sloth.runveal.map.snapshot.toSnapshotRequest
import com.sloth.runveal.recording.RunSplits
import com.sloth.runveal.result.DongRateChanges
import com.sloth.runveal.tabrecord.contract.RecordDetailDongStat
import com.sloth.runveal.tabrecord.contract.RecordDetailEffect
import com.sloth.runveal.tabrecord.contract.RecordDetailIntent
import com.sloth.runveal.tabrecord.contract.RecordDetailSplit
import com.sloth.runveal.tabrecord.contract.RecordDetailState
import com.sloth.runveal.ui.mvi.MviViewModel
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "RecordDetail"

/** 칼로리는 아직 어디에도 저장하지 않는다 — 값이 생기기 전까지 자리만 지킨다. */
private const val CALORIES_PLACEHOLDER = "-"

/**
 * 페이스를 낼 수 없는 구간의 라벨. 구분자는 다른 페이스 라벨과 **같은 문자**다(`'` U+0027,
 * `″` U+2033) — 분·초 자리만 `--`로 바꿨다. iOS도 같은 문자열을 쓴다.
 *
 * 그 입력을 [formatPaceSeconds]에 그냥 넘기면 보여줄 수 없는 값이 나오고, 하필 **양 플랫폼이
 * 서로 다르게** 갈린다:
 *
 * | 입력 | iOS | Android |
 * |---|---|---|
 * | `0.0` | `0'00″` | `0'00″` |
 * | `NaN` | `0'00″` | `0'00″` |
 * | 음수(−90) | `-1'0-30″` | `-1'-30″` |
 * | `+Infinity` | `2147483647'00″` | `2147483647'00″` |
 *
 * 포맷터를 고치지 않고 **여기서 거르는** 이유는 그 포맷터를 러닝 중 페이스 등 다른 화면도
 * 쓰기 때문이다 — 무효 구간만 덮으면 그 입력이 포맷터에 닿지 않는다.
 */
private const val PACE_UNKNOWN_LABEL = "--'--″"

class RecordDetailViewModel(
    private val store: TrackLocalStore = TrackLocalStore(RunvealDatabaseProvider.database, FileStore()),
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) : MviViewModel<RecordDetailIntent, RecordDetailState, RecordDetailEffect>(initialState = RecordDetailState.Loading) {

    /** 지금 보고 있는 기록 — 삭제할 때 다시 쓴다(상태는 화면에 찍을 라벨만 들고 있다). */
    private var trackId: String? = null

    /** 내보낼 파일 이름을 짓는 데 쓴다 — 상태에는 포맷된 [RecordDetailState.Ready.dateTimeLabel]만
     * 있어서 거기서 되돌릴 수 없다(그리고 되돌려선 안 된다, [GpxExport.fileName] 주석 참고). */
    private var startedAtEpochMs: Long? = null

    override suspend fun handleIntent(intent: RecordDetailIntent) {
        when (intent) {
            is RecordDetailIntent.Load -> load(intent.trackId)
            RecordDetailIntent.RenameClicked ->
                setState { (this as? RecordDetailState.Ready)?.copy(isRenameSheetVisible = true) ?: this }
            RecordDetailIntent.RenameDismissed ->
                setState { (this as? RecordDetailState.Ready)?.copy(isRenameSheetVisible = false) ?: this }
            is RecordDetailIntent.RenameConfirmed -> rename(intent.name)
            RecordDetailIntent.DeleteClicked ->
                setState { (this as? RecordDetailState.Ready)?.copy(isDeleteDialogVisible = true) ?: this }
            RecordDetailIntent.DeleteDismissed ->
                setState { (this as? RecordDetailState.Ready)?.copy(isDeleteDialogVisible = false) ?: this }
            RecordDetailIntent.DeleteConfirmed -> deleteTrack()
            RecordDetailIntent.ExportGpxClicked -> exportGpx()
        }
    }

    /** 이름을 바꾸고 화면을 다시 읽는다 — 상단 제목이 바로 갈린다. 공백만 들어오면 아무것도 하지
     * 않는다(시트의 "저장" 버튼도 같은 조건으로 꺼진다). */
    private suspend fun rename(name: String) {
        val id = trackId ?: return
        val newName = name.trim()
        if (newName.isEmpty()) return
        setState { (this as? RecordDetailState.Ready)?.copy(isRenameSheetVisible = false) ?: this }
        withContext(Dispatchers.IO) { store.renameTrack(id, newName, System.currentTimeMillis()) }
        load(id)
    }

    /**
     * 기록 한 건을 지운다. [TrackLocalStore.deleteTrack]이 GPX 파일까지 같이 지우고
     * `explored_segment` 커버리지를 남은 기록만으로 다시 만든다 — 그래서 **지운 러닝이 밝혀 둔 길과
     * 탐험률도 같이 줄어든다**. 그 캐시를 다시 만드는 비용이 있어 IO로 넘긴다(기록 탭에 있던 처리를
     * 그대로 옮겨 왔다).
     */
    private suspend fun deleteTrack() {
        val id = trackId ?: return
        setState { (this as? RecordDetailState.Ready)?.copy(isDeleteDialogVisible = false) ?: this }
        withContext(Dispatchers.IO) { store.deleteTrack(id, System.currentTimeMillis()) }
        sendEffect(RecordDetailEffect.NavigateBack)
    }

    /**
     * 저장해 둔 GPX를 공유 시트로 넘긴다 — **다시 만들지 않는다.** 러닝을 끝낼 때 이미
     * `tracks/<trackId>.gpx`로 써 뒀고, 그걸 사람이 읽을 이름으로 캐시에 복사할 뿐이다.
     *
     * 파일이 없을 수 있다(저장에 실패한 러닝, GPX를 안 남기던 시절의 옛 기록). 그때는
     * [RecordDetailEffect.ExportGpxFailed]로 안내한다 — 조용히 넘어가지 않는다.
     */
    private suspend fun exportGpx() {
        val id = trackId
        val startedAt = startedAtEpochMs
        if (id == null || startedAt == null) {
            sendEffect(RecordDetailEffect.ExportGpxFailed)
            return
        }
        val fileNames = withContext(Dispatchers.IO) { copyGpxToCache(id, startedAt) }
        if (fileNames.isEmpty()) {
            sendEffect(RecordDetailEffect.ExportGpxFailed)
            return
        }
        sendEffect(RecordDetailEffect.ShareGpx(fileNames))
    }

    /**
     * 복사한 파일 이름들 — 하나도 못 만들었으면 빈 목록이다.
     *
     * **debug 빌드에서는 보정 전 GPX(`_raw`)도 같이 보낸다.** 2026-12-29에 로컬 맵 매칭의 선 끊김을
     * 확인하려는데, 그 러닝을 돌린 사람이 팀원이라 기기에서 원본 좌표를 꺼낼 길이 없어 막혔다 —
     * 필터된 GPX만으로는 "필터가 버린 건지 매칭이 끊은 건지"를 가를 수 없다. 켜고 끄는 UI는 두지
     * 않는다(release에는 아예 안 들어가고, 디버그 빌드를 받은 사람은 테스터뿐이다).
     *
     * raw가 없어도 filtered만 보낸다 — 진단용 덤이 없다고 내보내기를 막을 이유가 없다.
     */
    private fun copyGpxToCache(id: String, startedAtEpochMs: Long): List<String> {
        val gpx = store.filteredGpx(id)
        if (gpx == null) {
            Log.w(TAG, "GPX 내보내기: 필터된 GPX가 없다 trackId=$id")
            return emptyList()
        }
        val fileName = GpxExport.fileName(startedAtEpochMs, zoneId)
        if (!writeToCache(fileName, gpx)) return emptyList()

        val context = AndroidAppContextHolder.context
        if (!GpxExport.isDebugBuild(context)) return listOf(fileName)
        val rawGpx = store.rawGpx(id) ?: return listOf(fileName).also {
            Log.w(TAG, "GPX 내보내기: 보정 전 GPX가 없다 trackId=$id")
        }
        val rawFileName = GpxExport.rawFileName(startedAtEpochMs, zoneId)
        return if (writeToCache(rawFileName, rawGpx)) listOf(fileName, rawFileName) else listOf(fileName)
    }

    /** 캐시에 덮어쓴다 — 같은 기록을 두 번 내보내도 파일이 쌓이지 않는다. 실패하면 false. */
    private fun writeToCache(fileName: String, content: String): Boolean = runCatching {
        val dir = GpxExport.cacheDir(AndroidAppContextHolder.context)
        dir.mkdirs()
        File(dir, fileName).writeText(content)
        true
    }.getOrElse { error ->
        Log.w(TAG, "GPX 내보내기: 캐시 복사 실패 $fileName", error)
        false
    }

    private suspend fun load(trackId: String) {
        this.trackId = trackId
        val track = withContext(Dispatchers.IO) { store.trackSummary(trackId) }
        if (track == null) {
            setState { RecordDetailState.NotFound }
            return
        }

        // 목록 썸네일과 같은 재료를 쓰되 크기만 결과 카드(RESULT_CARD)로 — 같은 경로라도 자리마다
        // 따로 캐시된다(CourseSnapshotRenderer 주석).
        val route = withContext(Dispatchers.IO) { store.routesForTracks(listOf(trackId))[trackId].orEmpty() }
        val newRoadPaths = withContext(Dispatchers.IO) { store.newRoadPathsForTracks(listOf(trackId))[trackId].orEmpty() }
        val newRoadMeters = withContext(Dispatchers.IO) { store.newRoadMetersForTrack(trackId) }
        val dongStats = withContext(Dispatchers.IO) { loadDongStats(trackId) }
        val splits = withContext(Dispatchers.IO) { loadSplits(trackId) }

        this.startedAtEpochMs = track.startedAtEpochMs
        val startedAt = Instant.ofEpochMilli(track.startedAtEpochMs).atZone(zoneId)
        setState {
            RecordDetailState.Ready(
                // 역지오코딩으로 장소명을 채우기 전까지는 "저녁 러닝"처럼 시간대로 부른다(기록 탭과 같은 규칙).
                title = track.placeName ?: "${timeOfDayLabel(startedAt)} 러닝",
                dateTimeLabel = startedAt.format(DATE_TIME_FORMATTER),
                distanceValue = "%.2f".format(track.distanceMeters / 1000.0),
                newRoadValue = "+%.1f".format(newRoadMeters / 1000.0),
                elapsedLabel = formatElapsed(track.elapsedMs),
                paceLabel = formatPace(track.elapsedMs, track.distanceMeters),
                caloriesLabel = CALORIES_PLACEHOLDER,
                dongStats = dongStats,
                splits = splits,
                mapSnapshotRequest = route.toSnapshotRequest(
                    ownerId = trackId,
                    variant = SnapshotVariant.RESULT_CARD,
                    newRoadPaths = newRoadPaths,
                ),
            )
        }
    }

    /**
     * 1km 구간별 페이스. 저장해 둔 GPX를 읽어([GpxPoints]) 공용 계산([RunSplits])에 넘긴다 — 거리는
     * `track.distance_meters`가 아니라 점 사이를 다시 재서 쌓으므로 구간 경계가 실제 경로를 따른다.
     *
     * 막대 길이와 "가장 빠른 구간" 강조는 둘 다 공용 계산([splitBars])이 정한다 — 가장 느린 구간
     * 30%, 가장 빠른 구간 100%, 사이는 선형이다. iOS가 같은 함수를 쓰므로 같은
     * 기록에서 막대가 같아 보인다. 여기서 페이스를 다시 걸러 쓰지 않는 게 요점이다.
     */
    private fun loadSplits(trackId: String): List<RecordDetailSplit> {
        val gpx = store.filteredGpx(trackId) ?: return emptyList()
        val splits = RunSplits.of(GpxPoints.parse(gpx))
        if (splits.isEmpty()) return emptyList()
        val bars = splitBars(splits.map { it.paceSecondsPerKm })
        return splits.mapIndexed { index, split ->
            RecordDetailSplit(
                label = "${split.index}km",
                // 비율이 없는 구간은 페이스를 낼 수 없는 구간이다 — 막대 채움을 빼고 라벨도
                // 자리표시자로 덮는다. 줄 자체는 남겨서 그 구간이 있었다는 건 보인다(예전엔 그런
                // 구간이 하나라도 있으면 **구간 기록 섹션을 통째로 비웠다**).
                paceLabel = bars.ratios[index]
                    ?.let { formatPaceSeconds(split.paceSecondsPerKm) }
                    ?: PACE_UNKNOWN_LABEL,
                barRatio = bars.ratios[index]?.toFloat() ?: 0f,
                isFastest = index in bars.emphasizedIndices,
            )
        }
    }

    /**
     * 그 러닝이 지난 동들의 탐험률 전/후. 분자는 기록 재생([TrackLocalStore.dongWalkedAroundTrack]),
     * 분모는 구간 인덱스 — 러닝 결과 화면과 **같은 공식**을 쓰려고 [DongRateChanges]를 거친다.
     */
    private fun loadDongStats(trackId: String): List<RecordDetailDongStat> {
        val walked = store.dongWalkedAroundTrack(trackId)
        if (walked.isEmpty()) return emptyList()
        return DongRateChanges.build(
            touchedAdmCodes = walked.map { it.admCd2 }.toSet(),
            beforeWalked = walked.associate { it.admCd2 to it.beforeMeters },
            afterWalked = walked.associate { it.admCd2 to it.afterMeters },
            totalLengths = store.totalLengthByDong(),
            namesByCode = loadDongNames(),
        ).map { RecordDetailDongStat(name = it.name, beforePercent = it.beforePercent, afterPercent = it.afterPercent) }
    }

    /** 이름을 못 읽으면 탐험률 줄만 비운다 — 나머지 기록은 그대로 보여준다(HealthConnectImporter와 같은 처리). */
    private fun loadDongNames(): Map<String, String> = runCatching {
        DongAssetRepository(AndroidAppContextHolder.context).loadRegionHierarchy().sido
            .flatMap { sido -> sido.sigungu.flatMap { it.dongs } }
            .associate { it.code to it.name }
    }.onFailure { Log.w(TAG, "동 이름 읽기 실패 — 탐험률 줄을 비운다", it) }
        .getOrDefault(emptyMap())

    /** 기록 탭과 같은 구간 기준. */
    private fun timeOfDayLabel(dateTime: ZonedDateTime): String = when (dateTime.hour) {
        in 5..10 -> "아침"
        in 11..13 -> "점심"
        in 14..17 -> "오후"
        in 18..21 -> "저녁"
        else -> "밤"
    }

    /** 한 시간을 넘긴 기록도 들어오므로 1시간 이상이면 `h:mm:ss`로 늘린다(기록 탭과 같은 규칙). */
    private fun formatElapsed(elapsedMs: Long): String {
        val totalSeconds = elapsedMs / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%02d:%02d".format(minutes, seconds)
    }

    /** "6'05″" 형태 — km당 분'초″. 기록 탭·결과 화면과 같은 공식. */
    private fun formatPace(elapsedMs: Long, distanceMeters: Double): String {
        if (distanceMeters <= 0.0) return "0'00″"
        return formatPaceSeconds((elapsedMs / 1000.0) / (distanceMeters / 1000.0))
    }

    private fun formatPaceSeconds(paceSecondsPerKm: Double): String {
        val minutes = (paceSecondsPerKm / 60).toInt()
        val seconds = (paceSecondsPerKm % 60).toInt()
        return "$minutes'${seconds.toString().padStart(2, '0')}″"
    }

    private companion object {
        val DATE_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm")
    }
}
