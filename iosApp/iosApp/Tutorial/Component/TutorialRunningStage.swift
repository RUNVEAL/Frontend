import SharedLogic
import SwiftUI

/**
 TU_04 — 러닝 중. **지도 위 금색 경로가 자라는 것만 움직인다.**

 바탕은 러닝 중 화면(C0)과 같은 구성이다: 좌상단 "새로 탐험한 길" 배지 + 흰 점선 추천 코스 +
 좌하단 범례 + 내 위치 버튼 + 하단 기록 패널. **그 숫자들은 8컷 내내 고정이다** — 시안이 그렇게
 그려 뒀고, 선이 자라는 동안 숫자가 같이 오르면 "재생"이 아니라 "실제 기록"으로 읽힌다. 그래서
 패널은 `RecordingScreenState()`의 **기본값 그대로**를 먹인다(그 기본값이 마침 시안 수치와 같다).

 **탭을 기다렸다가 재생한다** — 이 단계만 자동 재생이 아니다(2026-12-01 사용자 결정). 말풍선
 ①이 "화면을 터치해"라고 **요구하는** 문구인데 안 눌러도 흘러가면 안내와 어긋난다. 들어오면
 ①만 띄운 채 경로 없이 멈춰 있고(시안 컷 1A·1B), **첫 탭**이 성장을 시작한다.

 **매 프레임 다시 그린다** — 경과 시간으로 진행도를 구해 그 거리까지의 선·마커·카메라를 한꺼번에
 갱신한다(단계로 쪼개지 않는 근거는 `TutorialTiming.runTotal`). 달리는 거리는 코스 전부가 아니라
 **앞 500m**다(`TutorialTiming.runPreviewMeters`) — 4초에 5.1km를 지나가면 한 걸음에 반 화면씩 튄다.

 ## 마커와 카메라 — 카메라를 머리에 **박고** 마커는 화면 가운데에 그린다

 카메라가 선 머리를 따라가므로 마커는 늘 화면 가운데에 있다. 그래서 둘을 **같은 한 값**에서
 뽑는다: 카메라는 머리 좌표로 매 프레임 `animated: false`로 꽂고, 마커는 지도에 올리지 않고
 **화면 가운데에 그린다**. 지도에 올려 애니메이션으로 따라가게 하면 카메라와 마커가 각자
 보간되어 점이 선 끝에서 미끄러진다(2026-12-01 Android 실기 판정 — 양쪽 같은 구조다).

 ⚠ **화면 가운데가 카메라 타깃인 건 `contentInset`이 0일 때만이다.** iOS에서 `setCenter`는
 "뷰 영역에서 `contentInset`을 뺀 나머지"의 가운데에 타깃을 놓는다. 그 inset은 **현재 위치
 추적**(`startFollowingCurrentLocation`)을 켤 때만 걸리고 튜토리얼은 추적을 쓰지 않아 0이다 —
 튜토리얼 지도에 추적이나 `followBottomInset`을 들이면 **마커가 머리에서 밀린다.**
 마커·말풍선이 `ignoresSafeArea()`인 것도 같은 이유다(지도가 안전 영역을 무시하고 깔린다).

 ⚠ 시안과 갈리는 둘.
 1. **지도가 돌지 않는다** — `RunvealMapState`에 베어링을 넘기는 길이 없다. 대신 **화살표가**
    진행 방향을 가리킨다(아래 [bearingDegrees]).
 2. **말풍선 ①도 마커 위에 선다**(시안은 아래). 시안은 마커가 y=267이라 ①이 좌하단 범례 위에서
    끝나지만, 카메라가 선 머리를 **화면 정가운데**로 가져오는 우리 구도에서는 마커가 그만큼
    내려와 ①이 범례 칩을 덮는다. 겹침의 원인은 말풍선이 아니라 **구도 차이**고, 시안의 꼬리
    방향은 그 구도에서 나온 결과지 규칙이 아니다. 덤으로 ①·②가 같은 자리에 서서 전환이 글자만
    바뀌는 모양이 된다. 카메라 타깃에 bottom inset을 넣어 시안 구도를 그대로 만드는 길은
    `core:map`을 건드려 다른 화면이 같이 흔들리므로 가지 않는다(2026-12-01 확정).
 */
struct TutorialRunningStage: View {
    /// 화면이 들고 있는 **하나뿐인** 지도 — 무대는 카메라와 레이어만 선언한다.
    @ObservedObject var mapState: RunvealMapState
    /// 재생 상태 — `TutorialScreen`이 쥔다. `.awaitingTap`이면 ①만 띄우고 멈춰 있고, 재생 중
    /// 탭은 아무 일도 하지 않는다. 다 돌아 `.finished`가 된 뒤의 탭이 다음 단계로 간다.
    let playback: TutorialPlayback
    let onTap: () -> Void
    let onPlaybackFinished: () -> Void

    /// 지금까지 달린 거리(m) — 0이면 아직 출발 전이고(시안 컷1), `runPreviewMeters`면 끝 그림이다.
    /// 선·마커·화살표·카메라가 **전부 이 한 값**에서 나온다.
    @State private var runMeters: Double = 0
    /// 말풍선 ①(터치 요구)인지 — 진행도가 `runBubbleSwitchProgress`를 넘으면 ②로 바뀐다.
    /// 교체를 크로스페이드로 돌리려고 진행도에서 매번 계산하지 않고 상태로 들고 있다.
    @State private var showsStartBubble = true

    /// 말풍선이 올라온 정도 — 다른 단계의 딤·링과 같은 타이밍이다(이 단계는 딤이 없다).
    @Environment(\.tutorialFocusOpacity) private var focusOpacity

    /**
     말풍선 아래끝을 **마커 중심에서** 띄우는 양 — 마커 캔버스의 절반 + 꼬리 틈이다.

     점 반지름(9)이 아니라 **캔버스 절반(28)** 을 쓴다: 화살표가 점 둘레를 돌면서 그만큼 위로
     올라오기 때문에, 점 기준으로 띄우면 화살표가 꼬리를 뚫는다. 합이 37이고 Android가 실기에서
     재서 올린 값과 같다(2026-12-01).
     */
    private static let bubbleLift: CGFloat =
        RunvealCurrentLocationMarker.canvas / 2 + TutorialStyle.bubbleTailGap

    /**
     이 무대가 달리는 코스 — **에셋 좌표를 뒤집은 것**이다.

     에셋 순서대로 달리면 앞 500m가 방위 153°(남동)로 **남쪽 358m**를 내려가서, 화면에서 지도가
     아래로 흐른다. 거꾸로 돌면 306°(북서)로 **북쪽 252m**를 올라간다 — 올라가는 쪽이 맞는다는
     사용자 결정(2026-12-01)이라 재생 자리에서 뒤집는다.

     **에셋과 공용 코드는 그대로다.** 코스가 폐곡선이라 어느 쪽으로 돌든 같은 길·같은 길이이고,
     뒤집는 건 "어디서부터 보여 줄까"라는 **연출 결정**이다 — 디자이너가 준 좌표 순서를 바꾸면
     TU_03·TU_05까지 따라 흔들린다. ⚠ "에셋 순서와 다르다"고 되돌리지 말 것.

     **출발 자리는 그대로다** — 폐곡선이라 첫 점과 끝 점이 같은 좌표다(에셋 테스트가 지키는 조건).
     카메라가 꽂히는 자리도, 마커가 서는 자리도 안 바뀌고 **흐르는 방향만** 바뀐다.

     **TU_05는 뒤집지 않는다** — 코스 전체를 한 번에 깔아서 방향이 보이지 않는다.

     화살표도 따로 손댈 게 없다 — 방위를 경로의 접선에서 받으므로(`bearingAt`) 뒤집힌 좌표에서
     저절로 반대 방향이 나온다.

     `static let`이라 **앱 실행 중 한 번만** 만든다. 매번 만들면 `TutorialCourse`의 누적 거리
     캐시(`by lazy`)가 새 인스턴스마다 다시 계산되는데, 이 무대는 매 프레임 `pointAt`·`prefix`·
     `bearingAt`를 부른다.
     */
    private static let reversedCourse: TutorialCourse? = {
        guard let source = TutorialCourseAsset.firstCourse else { return nil }
        return TutorialCourse(
            id: source.id,
            distanceMeters: source.distanceMeters,
            points: Array(source.points.reversed())
        )
    }()

    private var course: TutorialCourse? { Self.reversedCourse }

    var body: some View {
        stageContent
            // 안내선과 금색 선을 **따로** 등록한다 — 한 묶음으로 두면 선이 자랄 때마다(매 프레임)
            // 바뀌지 않은 안내선까지 324점을 다시 만들어 지도에 올린다.
            .runvealMapLayers(mapState, courseGuideLayer)
            .runvealMapLayers(mapState, grownRoadLayer)
            .task(id: playback) { await play() }
            // 카메라는 **코스 출발점**에서 시작한다 — `TutorialCamera`의 고정 중심이 아니다.
            // 마커가 코스 위에 있어야 하는 단계라서다(에셋을 못 읽으면 그 고정 중심으로 떨어진다).
            // 옮기는 시점은 전환의 가장 어두운 지점이다(무대가 뜨는 순간).
            .onAppear {
                mapState.moveTo(
                    center: course?.pointAt(meters: 0)
                        ?? LatLon(lat: TutorialCamera.latitude, lon: TutorialCamera.longitude),
                    // **앱의 러닝 줌**이다 — `TutorialCamera.roadZoom`(15)이 아니라 공용
                    // `MapConfig.RECORDING_ZOOM`(16.5)이다. 이 무대는 러닝 화면을 재사용하고,
                    // 그 화면이 실제로 쓰는 줌이 이것이다(`RecordingScreen`의
                    // `startFollowingCurrentLocation(zoom:)`). `TutorialTiming.runPreviewMeters`
                    // 500m도 이 줌을 전제로 고른 값이다.
                    zoom: RunvealMapConfig.recordingZoom,
                    // 첫 자리는 **꽂는다** — 단계 전환이라서다(`TutorialHomeStage`에 근거 있다).
                    animated: false
                )
            }
    }

    // MARK: - 재생

    private func play() async {
        switch playback {
        case .awaitingTap, .none:
            // 아직 안 눌렀다 — ①만 띄우고 금색 경로는 없다(시안 컷 1A·1B).
            apply(progress: 0)
            return
        case .finished:
            // 다 돌았다 — 이 단계의 **끝 그림**을 유지한다.
            apply(progress: 1)
            return
        case .playing:
            break
        }
        // **프레임을 세지 않고 시계를 읽는다** — 한 프레임이 늦어도 연출 길이는 4초를 지킨다.
        let startedAt = ContinuousClock.now
        while !Task.isCancelled {
            let progress = min((ContinuousClock.now - startedAt) / TutorialTiming.runTotal, 1)
            apply(progress: progress)
            if progress >= 1 { break }
            try? await Task.sleep(for: TutorialTiming.runFrameInterval)
        }
        guard !Task.isCancelled else { return }
        onPlaybackFinished()
    }

    /// 진행도 하나로 **선·마커·화살표·카메라**를 같이 옮긴다.
    ///
    /// 카메라를 `animated: false`로 꽂는 게 핵심이다 — 애니메이션을 걸면 카메라가 자기 속도로
    /// 보간되어 화면 가운데에 그린 마커가 선 끝에서 미끄러진다(파일 머리 ⚠ 참고).
    private func apply(progress: Double) {
        let meters = TutorialTiming.runPreviewMeters * progress
        runMeters = meters
        if let course {
            mapState.moveTo(center: course.pointAt(meters: meters), animated: false)
        }

        let showsStart = progress < TutorialTiming.runBubbleSwitchProgress
        guard showsStart != showsStartBubble else { return }
        // 말풍선 교체만 애니메이션을 받는다 — 선은 매 프레임 조금씩 길어지므로 걸 게 없다.
        withAnimation(.easeInOut(duration: TutorialTransition.bubbleSwapFade)) {
            showsStartBubble = showsStart
        }
    }

    // MARK: - 무대

    private var stageContent: some View {
        ZStack {
            markerLayer
            bubbleLayer

            VStack(spacing: 0) {
                NewRoadBadge(distanceLabel: TutorialStrings.runningNewRoadDistance)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, RunvealLayout.marginScreen)
                    .padding(.top, RunvealSpacing.space16)

                Spacer(minLength: 0)

                // 범례 줄 + 패널 — 러닝 화면과 같은 16 간격이다(`RecordingOverlay`).
                VStack(spacing: RunvealSpacing.space16) {
                    MapLegendRow(showCourseGuide: true, onLocateClick: onTap)
                        .padding(.horizontal, RunvealLayout.marginScreen)
                    RecordingPanel(
                        state: RecordingScreenState(),
                        courseProgress: RecordingCourseProgress(
                            remainingDistanceLabel: TutorialStrings.runningRemainingDistance,
                            progressPercent: 0
                        )
                    ) {
                        RunvealRunPauseButton { onTap() }
                    }
                }
                // "튜토리얼 건너뛰기" 자리를 비운다 — 앱 화면엔 없는 버튼이다.
                .padding(.bottom, TutorialBottomLift.bottomPanel)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        // **이 단계는 화면 전체가 탭을 받는다** — 가리키는 버튼이 없다(`TutorialSpotlight.tapKey`가
        // nil인 단계들과 같다). 지도는 `allowsHitTesting(false)`라 여기까지 내려온다.
        //
        // 이 무대는 `TutorialSpotlight`를 쓰지 않으므로 **패널의 일시정지·내 위치 버튼이 살아
        // 있고**, 그것들도 `onTap`에 걸려 있어 같은 일을 한다 — 화면 전체가 받는 단계라 결과가
        // 같다. 나중에 이 단계의 탭 영역을 좁힐 일이 생기면 **그 배선부터** 끊어야 한다
        // (안 그러면 규칙이 두 군데로 갈라진다 — Spotlight 쪽 ⚠와 같은 함정이다).
        .contentShape(Rectangle())
        .onTapGesture { onTap() }
    }

    /**
     현위치 마커 — **앱의 실제 지도 마커와 같은 그림**이다(`RunvealCurrentLocationMarkerView`).

     지도에 올리지 않고 화면 가운데에 그린다(근거는 파일 머리). `ignoresSafeArea()`는 그 "가운데"를
     **지도와 같은 영역**으로 맞추기 위한 것이다 — 지도가 안전 영역을 무시하고 깔려 있어서,
     안전 영역 기준으로 가운데를 잡으면 상·하 인셋 차이의 절반만큼 마커가 머리에서 밀린다.
     */
    private var markerLayer: some View {
        RunvealCurrentLocationMarkerView(bearingDegrees: bearingDegrees)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .ignoresSafeArea()
            // 마커는 안내 그림일 뿐이다 — 화면 어디를 눌러도 진행해야 한다.
            .allowsHitTesting(false)
    }

    /// 진행 방향 — **나침반이 아니라 코스에서** 구한다(`TutorialCourse.bearingAt`). 위치와 같은
    /// 값에서 나오므로 선 머리와 화살표가 따로 튀지 않고, 위치 권한도 타지 않는다.
    private var bearingDegrees: Double? {
        guard let course else { return nil }
        return Double(course.bearingAt(meters: runMeters))
    }

    /**
     말풍선 — **마커 자리(화면 가운데)** 를 기준으로 선다.

     화면을 위아래 절반으로 나누고(둘 다 유연한 높이라 정확히 반반) 그 경계에 말풍선을 붙여
     [bubbleLift]만큼 띄운다. 가운데를 지도와 같은 영역에서 잡아야 해서 [markerLayer]와 같이
     `ignoresSafeArea()`다.

     `TutorialSpotlight`를 쓰지 않는다: 이 단계는 스크림도 강조도 없고, 가리키는 대상이 UI 요소가
     아니라 지도 위 한 점이라 **잴 사각형이 없다**(Android는 그 자리에 `bubbleTarget` 인자를 뒀다).
     */
    private var bubbleLayer: some View {
        VStack(spacing: 0) {
            // 위 절반 — 그 아래끝(= 화면 가운데)에서 마커만큼 띄워 말풍선을 붙인다.
            bubble
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottom)
                .padding(.bottom, Self.bubbleLift)
            // 아래 절반 — 둘 다 유연한 높이라 정확히 반반으로 나뉜다.
            Color.clear
        }
        .ignoresSafeArea()
        // 안내일 뿐이라 탭을 먹지 않는다 — 화면 어디를 눌러도 진행해야 한다.
        .allowsHitTesting(false)
        // 기본 화면을 먼저 보여 준 뒤 올라온다 — `TutorialSpotlight`를 쓰는 단계들과 같은 리듬이다.
        .opacity(focusOpacity)
    }

    /// 꼬리는 가운데 아래다 — 가리키는 마커가 화면 가운데에 있다(`TutorialBubble`의 기본값).
    ///
    /// ① → ② 교체는 **크로스페이드**다. `.id`로 정체성을 갈라 두면 바뀔 때 옛 말풍선이 사라지고
    /// 새 말풍선이 들어오는 전환이 같이 돌아 겹쳐 흐려진다 — 글자만 툭 바뀌면 튄다. 전환을 실제로
    /// 돌리는 건 [apply]가 그 순간만 `withAnimation`으로 감싸기 때문이다.
    private var bubble: some View {
        TutorialBubble(text: bubbleText)
            .padding(.horizontal, RunvealLayout.marginScreen)
            .id(showsStartBubble)
            .transition(.opacity)
    }

    /// ①은 평문, ②는 `새로운 길`만 굵다 — 한 타입으로 모아 넘긴다.
    private var bubbleText: AttributedString {
        showsStartBubble
            ? AttributedString(TutorialStrings.bubbleRunningStart)
            : TutorialStrings.bubbleRunningGrow
    }

    // MARK: - 지도

    /// 추천 코스 안내선(흰 점선) — 8컷 내내 코스 전체가 그대로 깔린다.
    private var courseGuideLayer: [String: String] {
        guard let course else { return [:] }
        return [
            RunvealMapConfig.sourceRecordingCourseGuide:
                IosRouteGeoJson.shared.courseGuide(path: course.points)
        ]
    }

    /// 지나온 "새로 탐험한 길"(금색) — **이것만 자란다.**
    ///
    /// 끝점은 `TutorialCourse.prefix`가 두 점 사이를 비례로 끊어 정확히 [runMeters] 지점에 둔다 —
    /// 점 개수로 자르면 간격이 고르지 않아(10m짜리와 80m짜리가 섞여 있다) 선 끝이 들쭉날쭉해진다.
    private var grownRoadLayer: [String: String] {
        let grown = grownPoints
        return [
            RunvealMapConfig.sourceLiveRunNew: grown.count >= 2
                ? IosRouteGeoJson.shared.lines(routes: [grown])
                : IosRouteGeoJson.shared.empty
        ]
    }

    private var grownPoints: [LatLon] {
        guard let course, runMeters > 0 else { return [] }
        return course.prefix(meters: runMeters)
    }
}
