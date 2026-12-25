package com.sloth.runveal.tabcourse.contract

import com.sloth.runveal.feature.tabcourse.R

/**
 * "저장한 코스" 목록 정렬 기준. 헤더 라벨과 선택 메뉴가 같은 [labelRes]를 쓴다 — 고른 기준이 곧
 * 헤더에 적히는 문구다.
 *
 * **정렬은 DB가 아니라 메모리에서 한다**([com.sloth.runveal.tabcourse.CourseListViewModel]). 저장
 * 코스가 많지 않고, 쿼리를 기준마다 늘리면 iOS와 맞출 면이 그만큼 늘어난다.
 *
 * 고른 기준은 **세션 안에서만** 산다(ViewModel 상태). 앱을 다시 켜면 [Recent]로 돌아온다 —
 * 영속화는 디자인·사양이 나온 뒤에 한다(지금 prefs 키를 박으면 나중에 마이그레이션거리가 된다).
 * 탭을 나갔다 들어오는 동안은 ViewModel이 살아 있어 유지된다.
 */
enum class CourseSortOrder(val labelRes: Int) {
    /** 기본 — DB가 읽어 오는 순서 그대로(`created_at_epoch_ms DESC`)다. */
    Recent(R.string.tab_course_sort_recent),

    /** 새 길이 많은 순. 목록에 적히는 "새 길 N km"와 **같은 값**으로 센다 — 화면이 보여 주는
     * 숫자와 순서가 어긋나면 안 된다. */
    NewRoad(R.string.tab_course_sort_new_road),

    /** 자주 달린 순 — `course.run_count`. 동률이면 최근에 달린 순. */
    MostRun(R.string.tab_course_sort_most_run),
    ;

    /**
     * [courses]는 **저장 최신순**으로 들어온다(DB 순서). 정렬이 안정 정렬이라, 동률일 때 그 순서가
     * 그대로 남는 게 곧 "동률이면 최근 저장순"이다 — 비교자에 `created_at`을 또 넣지 않아도 된다.
     */
    fun sort(courses: List<SavedCourseUiModel>): List<SavedCourseUiModel> = when (this) {
        Recent -> courses
        NewRoad -> courses.sortedByDescending { it.newRoadMeters }
        MostRun -> courses.sortedWith(
            compareByDescending<SavedCourseUiModel> { it.runCount }
                .thenByDescending { it.lastRunAtEpochMs ?: 0L },
        )
    }
}
