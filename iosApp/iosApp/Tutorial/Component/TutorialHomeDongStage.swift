import SharedLogic
import SwiftUI

/**
 TU_05 — 러닝을 마치고 돌아온 홈. **"동네 단위"로 넘어가 보라고 가리킨다.**

 **아직 길 단위다** — 동 지도가 실제로 나오는 건 다음 단계(TU_06)다. **둘이 밝아진다**: 요약 줄의
 `N% 탐험했어요` 블록(`3072:34276`)과 "동네 단위" 세그먼트(`3072:34283`)다 — 요약 **카드 전체가
 아니라 그 블록 하나**이고, 시안도 그 둘만 스크림 위로 올린다. 링은 세그먼트에만 붙는다(84x40
 알약, `3072:34282`). 말풍선은 토글 **아래**에 서고 꼬리가 위를 본다.

 숫자는 공용 `TutorialExploreRates`의 **첫 단계** 값이다 — "방금 코스 A를 다 달렸다" 상태이고,
 말풍선의 퍼센트도 같은 값을 쓴다(지도 숫자와 글이 어긋나지 않게 한 곳에서 가져온다). 누적 거리는
 코스가 5.1km로 바뀌면서 공용 값도 5.1로 바뀌는 중이다 — Android가 고쳐 `dev` 경유로 넘어온다.
 */
struct TutorialHomeDongStage: View {
    /// 화면이 들고 있는 **하나뿐인** 지도. 줌은 TU_01과 같은 길 단위다 — 아직 동네 단위로 넘어가기
    /// 전이고, 그 줌은 `TutorialHomeStage`의 기본값이다.
    @ObservedObject var mapState: RunvealMapState
    let onTap: () -> Void

    /// 지도에 깔 **달린 길** — 코스 A **전체**다(에셋을 자르지 않는다). 에셋 읽기는 앱 실행 중
    /// 한 번이고(`TutorialCourseAsset`) 여기서는 그 좌표를 가리키기만 한다.
    private var courseLine: [LatLon] { TutorialCourseAsset.firstCourse?.points ?? [] }

    /// 첫 단계. 공용 값이 비어 있을 일은 없지만, 강제 해제를 두지 않으려고 기본값으로 떨어뜨린다.
    private var firstStage: TutorialExploreStage? { TutorialExploreRates.shared.stages.first }
    private var ratePercent: Int { Int(firstStage?.myDongPercent ?? 0) }

    var body: some View {
        TutorialHomeStage(
            mapState: mapState,
            tagLabel: TutorialStrings.tagMyDong,
            dongName: TutorialStrings.dongName,
            ratePercent: ratePercent,
            exploredKm: firstStage?.cumulativeKm ?? 0,
            totalKm: TutorialExploreRates.shared.TOTAL_KM,
            toggleIndex: TutorialToggle.road,
            onTap: onTap,
            // 카메라는 **이 무대가 직접** 맞춘다 — 고정 중심으로는 코스가 화면 밖이다([focusCourse]).
            mapZoom: nil,
            scrim: true,
            highlightKeys: [TutorialAnchors.summary, TutorialAnchors.dongSegment],
            ringKey: TutorialAnchors.dongSegment,
            bubbleText: TutorialStrings.bubbleDongToggle(ratePercent),
            bubbleKey: TutorialAnchors.dongSegment,
            // 말풍선이 토글 **아래**에 서므로 꼬리가 위를 본다.
            bubbleEdge: .top,
            // 밝아지는 건 둘이지만 **누르는 건 세그먼트**다 — 링이 걸린 쪽이다.
            tapKey: TutorialAnchors.dongSegment
        )
        .runvealMapLayers(mapState, runRoadLayer)
        .onAppear {
            // **보기 단위가 있는 홈이라고 선언한다** — 안 하면 달린 길이 줌 하한(14)에 숨는다.
            // 새 코스를 담느라 짧은 화면에서 줌이 14 아래로 내려가서다(근거와 실측은
            // `RunvealMapState.liveRunFollowsHomeScale`).
            mapState.liveRunFollowsHomeScale = true
            focusCourse()
        }
        // 켠 쪽이 끈다 — 지도는 무대보다 오래 산다(`runvealMapLayers`가 레이어를 거두는 것과 같다).
        .onDisappear { mapState.liveRunFollowsHomeScale = false }
    }

    /**
     카메라를 **코스 A가 다 보이게** 맞춘다 — 고정 중심·고정 줌으로는 코스가 다 들어오지 않는다.

     **근거가 2026-12-01 새 에셋에서 바뀌었다.** 전 에셋은 중심이 고정 중심에서 서쪽 1.25km라
     "코스가 화면 밖"이었는데, 새 코스 A는 중심 `(37.5439, 127.0486)`으로 **120m**밖에 안
     떨어졌다. 대신 **코스가 커졌다** — bbox가 929 x 1417m에서 **1521 x 1451m**가 됐다. 길 단위
     줌(z15)에서 1pt가 3.79m이므로(`156543.03392 x cos(37.544°) / 2^15`) 390pt 화면이 담는 폭은
     1356m뿐이고, 고정으로 두면 양쪽이 잘린다. 그래서 `focusOnBounds`는 그대로 필요하다.

     **여백은 시안 TU_05(360x800)에서 읽은 자리다**(`focusOnBounds`의 여백은 화면 가장자리 기준이라
     안전 영역을 몰라도 된다):
     - 위 **228 + 16** — 헤더가 `y 52~228`(상태 바 + 요약 카드 + 토글)이고 그 아래 16을 띄운다.
     - 아래 **236 + 16** — `Home_Bottom`이 `y 564`에서 시작하므로 화면 아래끝에서 236이다.

     ⚠ **튜토리얼이 하단 UI를 40 들어올리는 것(`TutorialBottomLift.home`)은 더하지 않았다.** 그
     40은 컨트롤 줄이 떠 있는 **투명한 띠**라서 코스가 그 사이로 보인다 — 더하면 그만큼 줌이
     내려가 TU_01(z15)에서 넘어올 때 축척이 튄다.

     **그래서 들어오는 줌**(위 공식 `156543.03392 x cos(lat) / 2^z`로 1521 x 1451m를 담는 값):

     | 화면 | 가용 가로 x 세로 | 걸리는 쪽 | 줌 |
     |---|---|---|---|
     | iPhone 13·14 (390x844) | 358 x 348 | 가로 | **14.83** |
     | iPhone 15 Pro Max (430x932) | 398 x 436 | 가로 | **14.99** |
     | 시안 프레임 (360x800) | 328 x 304 | 세로 | 14.67 |
     | iPhone SE (375x667) | 343 x 171 | 세로 | **13.84** |

     **새 코스는 거의 정사각이라 흔한 화면에서 가로가 걸린다**(전 에셋은 세로였다). TU_01이
     z15이니 차이가 0.2 안쪽이고 — 전 에셋보다 더 가까워졌다 — 넘어올 때 축척이 거의 그대로다.

     ⚠ **SE처럼 짧은 화면에서는 한 단계 넘게 벌어진다** — 667 중 496이 상·하단 UI라 지도로 남는
     띠가 171밖에 안 돼서다. 그 화면에서는 코스가 작게 들어오고 TU_01에서 넘어올 때 줌아웃이
     보인다. 여백을 줄이면 코스가 UI 뒤로 들어가므로 **여기서 고칠 문제는 아니다** — 짧은 화면을
     따로 맞출지는 기기에서 보고 정할 자리다.

     ⚠ **z14 아래로 내려가면 두 가지가 더 걸린다.** 달린 길 선이 숨는 것은 이 무대가 보기 단위를
     선언해 막았지만(`RunvealMapState.liveRunFollowsHomeScale`), **베이스 지도가 흐려지는 것**은
     그대로다 — `BaseStyleTweaks`가 `zoomInThreshold`(14) 위에서만 전체 밝기를 준다(홈의 "멀리 보면
     흐려진다" 규칙). **그대로 두는 것이 사용자 결정이다**(2026-12-01) — 앱 홈에서 길 단위로
     줌아웃했을 때와 같은 모습이라 그게 일관된다. `keepZoomedInStyle`을 이 무대만 켜는 예외를
     넣지 않는다.

     `animated: false`인 이유는 다른 단계와 같다(어두운 사이에 꽂는다 — `TutorialHomeStage` 참고).
     */
    private func focusCourse() {
        guard courseLine.count >= 2 else { return }
        mapState.focusOnBounds(
            points: courseLine,
            horizontalPadding: RunvealLayout.marginScreen,
            topPadding: 228 + RunvealLayout.marginScreen,
            bottomPadding: 236 + RunvealLayout.marginScreen,
            animated: false
        )
    }

    /**
     러닝을 마치고 돌아온 홈이라 **달린 길이 금색으로 깔려 있다** — 시안 TU_05 컷1의
     `map/road-new (코스 중 새 길) + glow-gold-strong`이 그것이다.

     **코스 A 전체(5.1km)를 쓴다.** TU_04가 `runPreviewMeters`로 앞 500m만 달리는 건 4초 안에
     보여 주려고 줄인 연출이고 "거기까지만 달렸다"는 뜻이 아니다 — 이 단계의 요약 줄이
     `누적 5.2km` · `4% 탐험했어요`(공용 `TutorialExploreRates` 첫 단계)라 **코스를 다 달린 것으로
     친다**. 그 공용 누적값은 코스 길이가 5.1km가 되면서 **5.1로 바뀌는 중이다** — Android가 고쳐
     `dev` 경유로 넘어온다(그때까지 요약 줄만 5.2로 보인다).

     좌표는 **에셋 그대로 324점**을 넣는다. 솎거나 두 점을 직선으로 잇는 근사를 하면 선이 도로에서
     벗어난다 — 그 에셋이 도로에 스냅된 GPX다(평균 간격 16m, 최대 23m).

     소스는 TU_04가 쓰던 `sourceLiveRunNew`다. 그쪽 색이 `map/roadNew`(gold100) + `roadNewHalo`이고
     시안 레이어 이름이 바로 그걸 가리킨다 — 홈의 누적 "가본 길"(`sourceVisitedRoad`,
     `roadExplored` = gold200)과는 **다른 금색**이라 소스를 바꾸면 톤이 달라진다.
     */
    private var runRoadLayer: [String: String] {
        guard courseLine.count >= 2 else { return [:] }
        return [RunvealMapConfig.sourceLiveRunNew: IosRouteGeoJson.shared.lines(routes: [courseLine])]
    }
}
