package com.sloth.runveal.ios

import com.sloth.runveal.data.local.RunvealDatabaseProvider
import com.sloth.runveal.map.LatLon
import com.sloth.runveal.map.snapshot.SnapshotRequest
import com.sloth.runveal.map.snapshot.SnapshotVariant
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970
import kotlin.math.roundToInt

/** 저장한 코스 목록의 한 항목 — 화면에 그대로 찍히는 라벨까지 여기서 만든다. */
data class SavedCourseItem(
    val id: String,
    val title: String,
    val distanceLabel: String,
    val durationLabel: String,
    val tagLabel: String,
    val newRoadLabel: String,
    val notRunLabel: String,
    /** 이 코스로 달려서 기록이 저장된 적이 있는지 — "다음에 달려볼 코스" 카드가 안 달린 것만 고른다. */
    val hasRun: Boolean,
    /**
     * 새 길 길이(m) — "새 길 많은 순" 정렬에 쓰는 **숫자 원본**. [newRoadLabel]과 같은 수다.
     *
     * `course.new_road_m` 컬럼을 정렬 키로 쓰지 않는다 — 추천 코스를 저장한 경우만 채워지고 러닝
     * 기록을 승격한 코스는 NULL이라, 그걸로 줄을 세우면 승격 코스가 전부 "새 길 0"으로 뒤에
     * 몰린다. 이 값은 분류기가 매번 계산해서 **모든 코스에 있고**, 라벨과 썸네일의 금색 구간과
     * 같은 근거다.
     */
    val newRoadMeters: Double,
    /**
     * 마지막으로 달린 시각 — **"자주 달린 순" 정렬의 임시 키**. 아직 안 달렸으면 0이다.
     *
     * 달린 **횟수**를 세는 칸이 아직 DB에 없다. `track`에 `course_id`가 없고 `course`에는 이
     * 컬럼뿐이라, 지금은 "가장 최근에 달린 코스가 위"로 대신 세운다. `course.run_count`를 더하는
     * 마이그레이션은 공용 코드라 Android가 올리므로, 그 값이 `dev`를 거쳐 들어오면 **여기 대신
     * `runCount`를 담고 정렬도 그 내림차순으로 바꿀 자리**다.
     *
     * 널 대신 0을 쓰는 이유: `Long?`은 Swift에서 `KotlinLong?`으로 건너와 비교마다 풀어 써야 한다.
     * "안 달림"은 [hasRun]이 이미 말해 준다.
     */
    val lastRunAtEpochMs: Long,
    val path: List<LatLon>,
    /** 순환 코스면 출발·도착이 같은 자리 — 기록 화면이 도착 핀을 생략하는 데 쓴다. */
    val isLoop: Boolean,
    val snapshotRequest: SnapshotRequest?,
)

/**
 * [IosCourseList.load]가 한 번에 돌려주는 것 — 목록과 **그때의 적립 리비전**.
 *
 * 리비전을 같이 내보내는 이유: 썸네일 디스크 캐시 키에 "가본 길" 상태가 안 들어가서, 적립이 바뀌면
 * 호출하는 쪽이 캐시를 비워야 한다(`CourseSnapshotRenderer.invalidateCourseThumbnailsIfCoverageChanged`).
 * 목록을 읽을 때 분류기가 이미 적립을 메모리에 올리므로 **여기서 꺼내면 추가 비용이 없다**.
 */
data class SavedCourseList(
    val items: List<SavedCourseItem>,
    val coverageRevision: Long,
)

/**
 * "내 코스" 탭이 보여줄 저장한 코스 목록 — Android `CourseListViewModel`의 DB 조회·포맷 부분에 해당한다.
 *
 * SQLDelight가 만든 쿼리 타입을 Swift가 직접 다루지 않게 Kotlin에서 끝낸다.
 */
object IosCourseList {
    private val json = Json

    /**
     * `created_at_epoch_ms` 최신순 — 비어 있으면 화면이 빈 상태를 보여준다.
     *
     * 코스마다 **이미 가본 길 / 아직 안 가본 길**을 갈라서 썸네일과 "새 길" 라벨에 같이 쓴다. 러닝 중
     * 흰색/금색을 가르는 그 분류기([IosLiveRoadClassifier])를 그대로 쓰므로 **지도와 카드가 같은
     * 기준**이 된다. 세그먼트 ID가 아니라 폴리라인을 받는 함수라 `course.segment_ids`가 비어 있는
     * 승격 코스도 똑같이 갈린다.
     *
     * **분류기는 하나만 만든다.** 생성할 때마다 `explored_segment` 전건을 메모리에 올리고
     * (`refreshExploredSegments`) 구간 선 디코딩 캐시도 인스턴스에 쌓인다 — 카드마다 만들면 둘 다
     * 코스 수만큼 반복된다.
     *
     * 호출하는 쪽(Swift `CourseScreen.reload`)이 **메인 스레드 밖**에서 부른다(`Task.detached`) —
     * 점마다 구간을 찾는 일이라 목록 로드 경로에서 동기로 돌 자리가 아니다.
     *
     * ---
     * **달려 본 적 없는 지역의 코스는 전부 금색(새 길)으로 보인다 — 알고 감수한 동작이다.**
     *
     * 판정 기준인 로컬 도로 구간 인덱스(`road_segment`)가 **전국이 아니라 시·군·구 단위**로 들어오고,
     * 받아 오는 때가 **러닝을 끝냈거나 기록을 가져왔을 때뿐**이다(`RoadSegmentIndexImporter`). 그래서
     * 그 구에서 달린 적이 없으면 후보 구간이 0개이고, [IosLiveRoadClassifier]는 올라탈 구간을 못
     * 찾으면 "안 가본 길"로 본다. 한 번도 달리지 않은 사용자에게는 **모든 코스가 전부 금색**이다.
     *
     * 버그가 아니다 — 가본 적이 없으니 "새 길"이 틀린 표시도 아니고, 신규 사용자에겐 실제로 전부
     * 새 길이다. 여기까지 파 들어온 사람이 다시 확인하지 않도록 적어 둔다.
     */
    fun load(): SavedCourseList {
        val classifier = IosLiveRoadClassifier().also { it.refreshExploredSegments() }
        val items = RunvealDatabaseProvider.database.courseQueries.selectAllCourses().executeAsList().map { row ->
            val path = decodeCoordinates(row.coordinates)
            val runs = classifier.classifyPaths(listOf(path))
            // 길이 합은 구간마다 거리를 다시 더하는 계산이라 한 번만 구해서 라벨·정렬 키에 같이 쓴다.
            val newRoadMeters = runs.newRoadMeters
            SavedCourseItem(
                id = row.id,
                // 카드·목록 모두 한 줄짜리 자리라 길면 뒤를 줄인다(시안: 최대 10글자).
                title = row.name.take(MAX_TITLE_LENGTH),
                distanceLabel = formatKilometers(row.distance_meters, 1) + "km",
                // 서버가 준 duration_sec을 쓰지 않는다 — 추천 코스에만 있고 기록을 승격한 코스엔
                // 없어서 어떤 코스는 시간이 비어 보였다. 거리에 기본 페이스를 곱해 **모든 코스에 같은
                // 기준**으로 낸다(시안: 6분 30초/km, 분 단위 반올림).
                durationLabel = "${(row.distance_meters / 1000.0 * DEFAULT_PACE_SEC_PER_KM / 60).roundToInt()}분",
                tagLabel = when (row.route_type) {
                    "LOOP" -> "순환"
                    "ONE_WAY" -> "편도"
                    else -> ""
                },
                // **그림과 같은 근거로 센다** — 썸네일에 금색으로 그리는 그 구간들의 길이다. 예전에는
                // 서버가 준 `new_road_m`을 썼는데, 추천 코스에만 있어서 **승격 코스는 라벨이 비었고**
                // 달린 뒤에도 값이 그대로여서 그림과 어긋났다. DB는 갱신하지 않고 **보여줄 때 계산**한다.
                //
                // **0으로 보일 값이면 줄을 뺀다** — "새 길 0.0km"는 정보가 아니다(기록 목록·Android도
                // 같다). 기준을 "0m"이 아니라 **"표시했을 때 0"**으로 둬서, 표시 자릿수(소수 1자리)
                // 때문에 0.0으로 보이는 50m 미만도 같이 걸러진다. 자릿수가 바뀌어도 따라간다.
                newRoadLabel = formatKilometers(newRoadMeters, 1)
                    .takeIf { it != formatKilometers(0.0, 1) }
                    ?.let { "새 길 ${it}km" }
                    ?: "",
                notRunLabel = if (row.last_run_at_epoch_ms == null) "아직 안 달림" else "",
                hasRun = row.last_run_at_epoch_ms != null,
                newRoadMeters = newRoadMeters,
                lastRunAtEpochMs = row.last_run_at_epoch_ms ?: 0L,
                path = path,
                isLoop = row.route_type == "LOOP",
                // 코스 썸네일엔 출발·도착 점을 같이 찍는다 — 순환 코스는 도착이 곧 출발이라
                // 출발 점만 남는다(`toSnapshotRequest`가 같은 자리면 도착을 뺀다).
                snapshotRequest = IosSnapshot.request(
                    points = path,
                    ownerId = row.id,
                    variant = SnapshotVariant.THUMBNAIL,
                    // **빈 목록이어도 넘긴다**(null이 아니다) — null은 "한 색으로 그려라"는 뜻이고,
                    // 빈 목록은 "2색으로 그리는데 새 길이 없다"는 뜻이다. 다 가본 코스는 전부
                    // 흰색으로 그려져야 맞다.
                    newRoadPaths = runs.newRuns,
                    withStartMarker = true,
                    withEndMarker = row.route_type != "LOOP",
                ),
            )
        }
        // 목록을 다 만든 **뒤에** 읽는다 — 분류 중에 적립이 바뀌지는 않지만, 이 값이 "이 목록을
        // 그릴 때 쓴 적립 상태"를 가리켜야 호출하는 쪽의 비교가 맞는다.
        return SavedCourseList(items = items, coverageRevision = classifier.coverageRevision())
    }

    /**
     * 코스 이름을 바꾼다. 공백만 들어오면 아무것도 하지 않는다 — 화면의 "저장" 버튼도 같은 조건으로
     * 꺼져 있다(Android `CourseListViewModel.renameCourse`와 같다).
     *
     * 썸네일은 경로로 캐시되니 이름이 바뀌어도 그대로 쓴다.
     */
    fun rename(courseId: String, name: String) {
        val newName = name.trim()
        if (newName.isEmpty()) return
        RunvealDatabaseProvider.database.courseQueries.renameCourse(name = newName, id = courseId)
    }

    /**
     * 이 코스로 달린 기록이 **저장됐을 때** 마지막 달린 시각을 적는다 — "다음에 달려볼 코스" 카드가
     * 아직 안 달린 코스만 고르는 데 쓴다(Android `RecordingViewModel.markSelectedCourseRun`).
     *
     * 100m·1분을 못 채워 버려지는 러닝은 부르지 않는다 — 그런 것까지 세면 "달렸다"는 표시가 실제
     * 기록과 어긋난다.
     */
    fun markRun(courseId: String) {
        RunvealDatabaseProvider.database.courseQueries.markCourseRun(
            last_run_at_epoch_ms = (NSDate().timeIntervalSince1970 * 1000).toLong(),
            id = courseId,
        )
    }

    /** 코스 행을 지운다. 썸네일 캐시 정리는 호출하는 쪽(Swift `CourseSnapshotRenderer`)이 맡는다. */
    fun delete(courseId: String) {
        RunvealDatabaseProvider.database.courseQueries.deleteCourse(courseId)
    }

    /** `course.coordinates` 컬럼("[[lon,lat],…]")을 되돌린다 — GeoJSON 좌표 순서라 반대로 매핑한다. */
    private fun decodeCoordinates(raw: String): List<LatLon> =
        try {
            json.decodeFromString(ListSerializer(ListSerializer(Double.serializer())), raw)
                .mapNotNull { pair -> pair.takeIf { it.size >= 2 }?.let { LatLon(lat = it[1], lon = it[0]) } }
        } catch (_: Exception) {
            emptyList()
        }
}

/** 코스명 표시 길이 상한(시안) — 넘으면 뒤를 자른다. */
private const val MAX_TITLE_LENGTH = 10

/**
 * 예상 시간을 낼 때 쓰는 기본 페이스(초/km, 시안 6분 30초). 코스마다 실제 페이스를 알 수 없어
 * 모두 같은 기준으로 환산한다 — Android `CourseListViewModel`과 같은 값이다.
 */
private const val DEFAULT_PACE_SEC_PER_KM = 390.0
