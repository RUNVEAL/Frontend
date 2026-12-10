import SharedLogic

/// "저장한 코스" 목록 정렬 기준. Android 쪽 정렬 옵션과 같은 세 가지다.
///
/// 고른 값은 **세션 안에서만** 산다 — 앱을 다시 켜면 [recentlySaved]로 돌아온다. 디자인·사양이 아직
/// 없어서 영속 키를 지금 박으면 나중에 마이그레이션거리가 되므로 일부러 저장하지 않는다.
enum CourseSortOption: CaseIterable {
    /// 저장 최신순 — 기본값. DB(`selectAllCourses`)가 이미 이 순서로 읽어 온다.
    case recentlySaved
    /// 새 길이 많은 순.
    case mostNewRoad
    /// 자주 달린 순. **달린 횟수가 아직 DB에 없어** 마지막에 달린 순으로 대신 세운다
    /// (`SavedCourseItem.lastRunAtEpochMs` 주석 참고).
    case mostRun

    /// 메뉴 항목과 섹션 헤더에 같이 쓰는 이름 — 고르면 헤더 레이블이 이 값으로 바뀐다.
    var label: String {
        switch self {
        case .recentlySaved: return TabCourseStrings.sortRecent
        case .mostNewRoad: return TabCourseStrings.sortNewRoad
        case .mostRun: return TabCourseStrings.sortMostRun
        }
    }

    /**
     [courses]를 이 기준으로 줄 세운다. DB에서 읽은 그대로(**저장 최신순**)를 넘겨야 한다.

     정렬은 **화면에서** 한다 — 저장한 코스가 많지 않고, 키 중 하나(새 길 길이)는 DB 컬럼이 아니라
     볼 때 계산하는 값이라 SQL `ORDER BY`로는 세울 수 없다.

     동률은 **저장 최신순**으로 남긴다. Swift `sorted(by:)`는 안정 정렬을 보장하지 않아서 원래 자리
     ([offset])를 타이브레이커로 같이 넘긴다 — 들어온 목록이 저장 최신순이므로 그게 곧 그 규칙이다.
     */
    func sorted(_ courses: [SavedCourseItem]) -> [SavedCourseItem] {
        switch self {
        case .recentlySaved:
            // 읽어 온 순서가 이미 저장 최신순이다 — 다시 세울 것이 없다.
            return courses
        case .mostNewRoad:
            return Self.sortedDescending(courses) { $0.newRoadMeters }
        case .mostRun:
            return Self.sortedDescending(courses) { $0.lastRunAtEpochMs }
        }
    }

    private static func sortedDescending<Key: Comparable>(
        _ courses: [SavedCourseItem],
        by key: (SavedCourseItem) -> Key
    ) -> [SavedCourseItem] {
        courses.enumerated()
            .sorted { lhs, rhs in
                let lhsKey = key(lhs.element)
                let rhsKey = key(rhs.element)
                if lhsKey == rhsKey { return lhs.offset < rhs.offset }
                return lhsKey > rhsKey
            }
            // 튜플 원소는 키패스(`\.element`)로 못 꺼낸다 — Swift가 튜플 키패스를 지원하지 않는다.
            .map { $0.element }
    }
}
