package com.sloth.runveal.courserecommend

import com.sloth.runveal.core.map.LiveRoadClassifier
import com.sloth.runveal.data.local.RunvealDatabaseProvider
import com.sloth.runveal.map.LatLon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 코스 하나를 "이미 달려본 구간"과 "아직 안 가본 구간"으로 가른 결과. */
data class CourseRouteSplit(
    val exploredPaths: List<List<LatLon>> = emptyList(),
    val newPaths: List<List<LatLon>> = emptyList(),
)

/**
 * 추천 코스·코스 상세의 지도 선을 **2색으로** 그리려고 경로를 가른다 — 흰색(달려본 길)과
 * 금색(새 길). "내 코스" 썸네일이 쓰는 것과 **같은 근거**([LiveRoadClassifier])라 같은 코스가
 * 목록과 지도에서 다르게 보이지 않는다.
 *
 * **적립을 먼저 다시 읽는다**([LiveRoadClassifier.refreshExploredSegments]) — 안 그러면 방금 달린
 * 길이 또 금색으로 나온다. 그래서 캐시를 리비전에 묶을 필요도 없다: 화면에 들어올 때마다 그 시점의
 * 적립으로 다시 가르므로, 러닝을 마치고 돌아와도 저절로 맞는다.
 *
 * **DB를 읽으므로 IO에서 돈다.** 코스마다 한 번만 부르고 결과를 상태에 들고 있어야 한다 — 카드
 * 선택을 옮길 때마다 다시 가르면 긴 코스에서 눈에 띈다.
 *
 * 적립이 없는 사용자는 전부 `newPaths`로 떨어져 **코스가 통째로 금색**이 된다. 버그가 아니라
 * 정확한 표시이고("한 번도 안 달렸으니 전부 새 길"), 더 큰 뿌리인 "안 달려 본 구는 인덱스 자체가
 * 없어 전부 새 길"은 감수 사항으로 기록돼 있다(`docs/2026-11-30/다음에-할-수-있는-것.md` 부록).
 */
internal object CourseRouteSplitter {

    suspend fun splitAll(paths: List<List<LatLon>>): List<CourseRouteSplit> = withContext(Dispatchers.IO) {
        val classifier = LiveRoadClassifier(RunvealDatabaseProvider.database).also { it.refreshExploredSegments() }
        paths.map { path ->
            val result = classifier.classify(path)
            CourseRouteSplit(exploredPaths = result.oldRuns, newPaths = result.newRuns)
        }
    }

    suspend fun split(path: List<LatLon>): CourseRouteSplit = splitAll(listOf(path)).first()
}
