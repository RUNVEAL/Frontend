package com.sloth.runveal.tabcourse

import com.sloth.runveal.auth.AndroidAppContextHolder
import com.sloth.runveal.core.map.CourseSnapshotRenderer
import com.sloth.runveal.core.map.LiveRoadClassifier
import com.sloth.runveal.data.local.ExploredCoverageIndex
import com.sloth.runveal.data.local.RunvealDatabaseProvider
import com.sloth.runveal.db.SelectAllCourses
import com.sloth.runveal.map.LatLon
import com.sloth.runveal.map.snapshot.SnapshotVariant
import com.sloth.runveal.map.snapshot.toSnapshotRequest
import com.sloth.runveal.tabcourse.contract.CourseListIntent
import com.sloth.runveal.tabcourse.contract.CourseListState
import com.sloth.runveal.tabcourse.contract.CourseSortOrder
import com.sloth.runveal.tabcourse.contract.SavedCourseUiModel
import com.sloth.runveal.ui.mvi.MviViewModel
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** 탭 전환은 `restoreState`로 화면만 다시 구성하고 이 ViewModel 자체는 살아있으므로, `init`에서 한 번만
 * 불러오면 탭을 나갔다 온 사이 새로 저장한 코스가 안 보인다 — 화면이 들어올 때마다 [CourseListIntent.Load]를
 * 보내 매번 다시 불러오게 한다. Effect 타입 인자는 [Nothing]. */
class CourseListViewModel : MviViewModel<CourseListIntent, CourseListState, Nothing>(initialState = CourseListState.Loading) {
    private val database = RunvealDatabaseProvider.database
    private val json = Json

    /** 코스를 지울 때 그 썸네일 캐시도 같이 지운다([CourseSnapshotRenderer.delete]). */
    // 여기서는 캐시를 **지우는** 데만 써서 색이 실제로 쓰이지는 않지만, 렌더러를 만들려면 넘겨야 한다.
    private val snapshotRenderer = CourseSnapshotRenderer(context = AndroidAppContextHolder.context)

    /**
     * 코스 경로를 "이미 가본 길 / 아직 안 가본 길"로 가르는 분류기 — 러닝 중 지도가 쓰는 그것과
     * 같은 규칙이다([LiveRoadClassifier]).
     *
     * **인스턴스를 하나만 두는 게 중요하다.** 안에서 `explored_segment`를 **전건 메모리에** 올리므로
     * (ExploredCoverageIndex) 코스마다 새로 만들면 그 로드가 코스 수만큼 반복된다. 적립 내역을 다시
     * 읽는 것도 목록을 다시 읽을 때 한 번뿐이다.
     *
     * ### 안 달려 본 동네의 코스는 통째로 "새 길"로 보인다 — **알고 감수한 동작이다**
     *
     * 판정의 바탕인 `road_segment` 인덱스는 **전국이 아니라 시군구 단위로, 그 구를 실제로 달렸을 때**
     * 들어온다(`RoadSegmentIndexImporter.importIfNeeded(sigunguCodes)`의 `countBySigungu` 가드).
     * 들여온 구간이 없으면 경로의 모든 점이 매칭에 실패해 전부 "안 가본 길"(금색)이 된다. 한 번도
     * 달린 적 없는 사용자는 적립 자체가 비어 있어 역시 전부 금색이다.
     *
     * 틀린 표시는 아니다 — 가본 적이 없으니 실제로 새 길이다. 다만 **"데이터가 없어서 금색"과
     * "진짜 새 길이라 금색"이 구분되지 않는다.** 버그로 보여 파 들어가기 쉬운 자리라 적어 둔다.
     *
     * 고치려면 인덱스를 미리 받아 와야 하는데, 지금 임포터를 부르는 곳은 **둘뿐**이다 —
     * `TrackingService`(러닝 종료)와 `HealthConnectImporter`(기록 가져오기). "코스를 저장할 때도
     * 그 구를 받아 올까"를 검토한다면 거기서 시작하면 된다.
     */
    private val roadClassifier = LiveRoadClassifier(database)

    override suspend fun handleIntent(intent: CourseListIntent) {
        when (intent) {
            CourseListIntent.Load -> reload()
            is CourseListIntent.DeleteCourseClicked ->
                setState {
                    (this as? CourseListState.Ready)?.copy(pendingDeleteCourseId = intent.courseId) ?: this
                }

            CourseListIntent.DeleteDismissed ->
                setState { (this as? CourseListState.Ready)?.copy(pendingDeleteCourseId = null) ?: this }

            CourseListIntent.DeleteConfirmed -> deleteCourse()

            is CourseListIntent.RenameCourseClicked ->
                setState {
                    (this as? CourseListState.Ready)?.copy(pendingRenameCourseId = intent.courseId) ?: this
                }

            CourseListIntent.RenameDismissed ->
                setState { (this as? CourseListState.Ready)?.copy(pendingRenameCourseId = null) ?: this }

            is CourseListIntent.RenameConfirmed -> renameCourse(intent.name)

            // 정렬은 DB를 다시 읽지 않고 상태만 바꾼다 — 목록은 이미 메모리에 있다.
            is CourseListIntent.SortSelected ->
                setState { (this as? CourseListState.Ready)?.copy(sortOrder = intent.sortOrder) ?: this }
        }
    }

    /** 입력 시트에서 "저장"을 누른 뒤 — 이름만 바꾸고 목록을 다시 읽는다(썸네일은 경로로 캐시되니
     * 이름이 바뀌어도 그대로 쓴다). 다시 읽으면서 [CourseListState.Ready]가 새로 만들어지므로 시트도
     * 같이 닫힌다. 공백만 들어오면 아무것도 하지 않는다 — 시트의 "저장" 버튼도 같은 조건으로 꺼진다. */
    private suspend fun renameCourse(name: String) {
        val courseId = (currentState as? CourseListState.Ready)?.pendingRenameCourseId ?: return
        val newName = name.trim()
        if (newName.isEmpty()) return
        withContext(Dispatchers.IO) { database.courseQueries.renameCourse(name = newName, id = courseId) }
        reload()
    }

    /** 확인 다이얼로그에서 "삭제"를 누른 뒤 — 코스 행과 그 썸네일 캐시를 지우고 목록을 다시 읽는다.
     * 다시 읽으면서 [CourseListState.Ready]가 새로 만들어지므로 다이얼로그도 같이 닫힌다. */
    private suspend fun deleteCourse() {
        val courseId = (currentState as? CourseListState.Ready)?.pendingDeleteCourseId ?: return
        withContext(Dispatchers.IO) {
            database.courseQueries.deleteCourse(courseId)
            snapshotRenderer.delete(courseId)
        }
        reload()
    }

    private suspend fun reload() {
        val courses = withContext(Dispatchers.IO) {
            // 직전 러닝까지 적립된 "가본 길"을 반영한다 — 목록을 읽을 때 **한 번만** 부른다.
            roadClassifier.refreshExploredSegments()
            val rows = database.courseQueries.selectAllCourses().executeAsList()
            invalidateThumbnailsIfCoverageChanged(rows.map { it.id })
            rows.map { row ->
                val path = decodeCoordinates(row.coordinates)
                row.toUiModel(path = path, visited = roadClassifier.classify(path))
            }
        }
        // 고른 정렬은 다시 읽어도 유지한다 — 이름을 바꾸거나 코스를 지웠다고 순서가 기본값으로
        // 돌아가면 사용자가 고른 걸 앱이 잊은 것처럼 보인다.
        val sortOrder = (currentState as? CourseListState.Ready)?.sortOrder ?: CourseSortOrder.Recent
        setState { CourseListState.Ready(courses = courses, sortOrder = sortOrder) }
    }

    /**
     * 적립이 바뀌었으면 코스 썸네일 캐시를 비운다 — 썸네일이 "가본 길/안 가본 길"로 갈려 그려지므로
     * 적립이 바뀌면 그림도 바뀌어야 하는데, 캐시 키에는 코스 ID만 들어가 저절로 갈리지 않는다.
     *
     * **러닝 종료 훅에 걸지 않는 이유**는 [ExploredCoverageIndex.revision] 주석에 있다 — 적립이
     * 바뀌는 경로가 여럿이라 훅을 하나 빠뜨리면 조용히 틀린 그림이 남는다. 여기서 값을 비교하면
     * 어느 경로로 바뀌어도 잡히고, 안 바뀌면 다시 그리지 않는다.
     *
     * **코스 ID만 지운다.** 기록 목록 썸네일도 같은 캐시(`thumbnail_` + trackId)를 쓰는데, 그쪽은
     * 러닝마다 저장된 분할을 쓰므로 적립이 바뀌어도 그림이 같다 — 싸잡아 지우면 같은 그림을 다시
     * 굽기만 한다.
     *
     * 리비전은 `app_setting`에 둔다 — 플랫폼 저장소가 아니라 DB라 기기를 옮겨도 함께 간다.
     */
    private fun invalidateThumbnailsIfCoverageChanged(courseIds: List<String>) {
        val revision = roadClassifier.coverageRevision().toString()
        val stored = database.appSettingQueries.selectSetting(COVERAGE_REVISION_KEY).executeAsOneOrNull()
        if (stored == revision) return
        courseIds.forEach { snapshotRenderer.delete(it) }
        database.appSettingQueries.upsertSetting(key = COVERAGE_REVISION_KEY, value_ = revision)
    }

    /**
     * @param visited 이 코스 경로를 가본/안 가본 구간으로 가른 결과 — 썸네일을 2색으로 그리는 데 쓴다.
     */
    private fun SelectAllCourses.toUiModel(
        path: List<LatLon>,
        visited: LiveRoadClassifier.Result,
    ): SavedCourseUiModel {
        return SavedCourseUiModel(
            id = id,
            // 카드·목록 모두 한 줄짜리 자리라 길면 뒤를 줄인다(시안: 최대 10글자).
            title = name.take(MAX_TITLE_LENGTH),
            distanceLabel = "%.1fkm".format(distance_meters / 1000.0),
            // 서버가 준 duration_sec을 쓰지 않는다 — 추천 코스에만 있고 기록을 승격한 코스엔 없어서
            // 어떤 코스는 시간이 비어 보였다. 거리에 기본 페이스를 곱해 **모든 코스에 같은 기준**으로
            // 낸다(시안: 6분 30초/km, 분 단위 반올림).
            durationLabel = "${(distance_meters / 1000.0 * DEFAULT_PACE_SEC_PER_KM / 60).roundToInt()}분",
            tagLabel = when (route_type) {
                "LOOP" -> "순환"
                "ONE_WAY" -> "편도"
                else -> ""
            },
            // 그림과 **같은 근거**로 낸다 — `new_road_m`은 추천 시점에 서버가 준 값이라 그 코스를
            // 달려도 줄지 않아서, 썸네일은 흰색인데 라벨엔 새 길이 남아 있었다. 추천 코스에만 있던
            // 값이라 승격 코스는 라벨이 비어 있기도 했다(이제 모든 코스에 나온다).
            // 전부 가본 코스는 줄 자체를 뺀다 — "새 길 0.0km"는 알려주는 게 없다.
            newRoadLabel = "새 길 %.1fkm".format(visited.newRoadMeters / 1000.0)
                .takeIf { visited.newRoadMeters > 0.0 }
                ?: "",
            // 정렬 키는 라벨과 **같은 값**이다(위 주석의 이유 그대로) — DB의 `new_road_m`을 쓰면
            // 추천 코스에만 값이 있어서, 라벨엔 새 길이 적혀 있는데 순서는 뒤로 가는 코스가 생긴다.
            newRoadMeters = visited.newRoadMeters,
            notRunLabel = if (last_run_at_epoch_ms == null) "아직 안 달림" else "",
            hasRun = last_run_at_epoch_ms != null,
            runCount = run_count.toInt(),
            lastRunAtEpochMs = last_run_at_epoch_ms,
            path = path,
            isLoop = route_type == "LOOP",
            // 코스 썸네일엔 출발·도착 점을 같이 찍는다 — 카드가 그림 한가운데에 점을 얹던 걸 대신한다.
            // 순환 코스는 도착이 곧 출발이라 출발 점만 남는다.
            //
            // `newRoadPaths`를 주면 경로가 2색이 된다 — 이미 가본 길은 흰색, 아직 안 가본 길은 금색
            // ([SnapshotRequest.isTwoToneRoute]). 기록 상세·러닝 결과 카드와 **같은 그림**이다.
            // 전부 가봤으면 목록이 비어 흰색 한 가지만 남고, 하나도 안 가봤으면 전체가 금색이 된다.
            snapshotRequest = path.toSnapshotRequest(
                ownerId = id,
                variant = SnapshotVariant.THUMBNAIL,
                newRoadPaths = visited.newRuns,
                withStartMarker = true,
                withEndMarker = route_type != "LOOP",
            ),
        )
    }

    /** `course.coordinates` 컬럼("[[lon,lat],…]", 코스 저장 시 인코딩한 형식)을 되돌린다 — GeoJSON
     * 좌표 순서라 [lng, lat]라서 LatLon은 반대 순서로 매핑한다. */
    private fun decodeCoordinates(raw: String): List<LatLon> =
        json.decodeFromString(ListSerializer(ListSerializer(Double.serializer())), raw)
            .map { LatLon(lat = it[1], lon = it[0]) }
}

/** 코스 썸네일을 그릴 때 쓴 적립 리비전을 적어 두는 `app_setting` 키. */
private const val COVERAGE_REVISION_KEY = "course_thumbnail_coverage_revision"

/** 코스명 표시 길이 상한(시안) — 넘으면 뒤를 자른다. */
private const val MAX_TITLE_LENGTH = 10

/** 예상 시간을 낼 때 쓰는 기본 페이스(초/km, 시안 6분 30초). 코스마다 실제 페이스를 알 수 없어
 * 모두 같은 기준으로 환산한다. */
private const val DEFAULT_PACE_SEC_PER_KM = 390.0
