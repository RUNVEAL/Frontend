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

 성장은 `TutorialTiming` 결정을 그대로 쓴다 — 시안 8컷을 8단계로 쓰지 않고 같은 4초를
 40단계 x 100ms로 쪼갠다. 성장이 시작된 뒤 5단계째에 ① → ②로 바뀐다(`runBubbleSwitchStep`).
 달리는 거리는 코스 전부가 아니라 **앞 500m**다(`runPreviewMeters`) — 4초에 5.2km를 지나가면
 한 걸음에 반 화면씩 튄다.

 ⚠ 시안과 갈리는 셋.
 1. **지도가 돌지 않는다** — `RunvealMapState`에 베어링을 넘기는 길이 없다.
 2. **현위치 마커에 방향 삼각형이 없다** — 그건 기기 나침반을 받는 지도 SDK 쪽 표시이고,
    튜토리얼은 위치 권한을 묻기 전이라 넣을 값이 없다.
 3. **말풍선 ①도 마커 위에 선다**(시안은 아래). 시안은 마커가 y=267이라 ①이 좌하단 범례 위에서
    끝나지만, 카메라가 선 머리를 **화면 정가운데**로 가져오는 우리 구도에서는 마커가 그만큼
    내려와 ①이 범례 칩을 덮는다. 겹침의 원인은 말풍선이 아니라 **구도 차이**고, 시안의 꼬리
    방향은 그 구도에서 나온 결과지 규칙이 아니다. 덤으로 ①·②가 같은 자리에 서서 전환이 글자만
    바뀌는 모양이 된다. 카메라 타깃에 bottom inset을 넣어 시안 구도를 그대로 만드는 길은
    `core:map`을 건드려 다른 화면이 같이 흔들리므로 가지 않는다(2026-12-01 확정).

 카메라가 머리를 따라가 지도가 흐르는 것까지는 시안과 같다.
 */
struct TutorialRunningStage: View {
    /// 화면이 들고 있는 **하나뿐인** 지도 — 무대는 카메라와 레이어만 선언한다.
    @ObservedObject var mapState: RunvealMapState
    /// 재생 상태 — `TutorialScreen`이 쥔다. `.awaitingTap`이면 ①만 띄우고 멈춰 있고, 재생 중
    /// 탭하면 `.finished`가 되어 **끝 그림으로 점프**한다(한 번 더 탭하면 다음 단계).
    let playback: TutorialPlayback
    let onTap: () -> Void
    let onPlaybackFinished: () -> Void

    /// 에셋은 뷰 인스턴스당 한 번 읽는다(`@State` 기본값).
    @State private var course = TutorialCourseAsset.firstCourse()
    /// **달릴 구간 — 코스 앞 500m만이다**(`TutorialTiming.runPreviewMeters`). 흰 점선 안내선은
    /// 코스 전체를 깔지만 금색 선은 이 구간 안에서만 자란다.
    @State private var previewPoints: [LatLon] = TutorialRunningStage.previewPoints()
    /// 금색 경로가 자란 단계 — 0이면 아직 없고(시안 컷1), `runSteps`면 코스 한 바퀴다.
    @State private var grownStep = 0
    @State private var markersOwner = UUID()

    /// 말풍선이 올라온 정도 — 다른 단계의 딤·링과 같은 타이밍이다(이 단계는 딤이 없다).
    @Environment(\.tutorialFocusOpacity) private var focusOpacity

    /// 현위치 점(`RunvealMapMarker`의 `.current`)의 반지름 — 말풍선을 그만큼 비켜 세운다.
    private static let markerRadius: CGFloat = 9

    var body: some View {
        stageContent
            // 안내선과 금색 선을 **따로** 등록한다 — 한 묶음으로 두면 선이 자랄 때마다(0.1초마다)
            // 바뀌지 않은 안내선까지 139점을 다시 만들어 지도에 올린다.
            .runvealMapLayers(mapState, courseGuideLayer)
            .runvealMapLayers(mapState, grownRoadLayer)
            .runvealMapDotMarkers(mapState, markers, owner: markersOwner)
            .task(id: playback) { await play() }
            .onChange(of: grownStep) { _, _ in followHead() }
            // 카메라는 **코스 출발점**에서 시작한다 — `TutorialCamera`의 고정 중심이 아니다.
            // 마커가 코스 위에 있어야 하는 단계라서다(에셋을 못 읽으면 그 고정 중심으로 떨어진다).
            // 옮기는 시점은 전환의 가장 어두운 지점이다(무대가 뜨는 순간).
            .onAppear {
                mapState.moveTo(
                    center: previewPoints.first
                        ?? LatLon(lat: TutorialCamera.latitude, lon: TutorialCamera.longitude),
                    // **앱의 러닝 줌**이다 — `TutorialCamera.roadZoom`(15)이 아니라 공용
                    // `MapConfig.RECORDING_ZOOM`(16.5)이다. 이 무대는 러닝 화면을 재사용하고,
                    // 그 화면이 실제로 쓰는 줌이 이것이다(`RecordingScreen`의
                    // `startFollowingCurrentLocation(zoom:)`). `TutorialTiming.runPreviewMeters`
                    // 500m도 이 줌을 전제로 고른 값이다.
                    zoom: RunvealMapConfig.recordingZoom,
                    // 첫 자리는 **꽂는다** — 단계 전환이라서다(`TutorialHomeStage`에 근거 있다).
                    // 그 뒤 선 머리를 따라가는 이동은 [followHead]에서 애니메이션으로 둔다.
                    animated: false
                )
            }
    }

    // MARK: - 재생

    private func play() async {
        switch playback {
        case .awaitingTap, .none:
            // 아직 안 눌렀다 — ①만 띄우고 금색 경로는 없다(시안 컷 1A·1B).
            grownStep = 0
            return
        case .finished:
            // 탭으로 건너뛰었거나 다 돌았다 — 이 단계의 **끝 그림**을 바로 보여 준다.
            grownStep = TutorialTiming.runSteps
            return
        case .playing:
            break
        }
        grownStep = 0
        while !Task.isCancelled, grownStep < TutorialTiming.runSteps {
            try? await Task.sleep(for: TutorialTiming.runStepInterval)
            let next = grownStep + 1
            if next == TutorialTiming.runBubbleSwitchStep {
                // ① → ②로 갈리는 바로 그 단계 — 여기만 애니메이션을 걸어 말풍선이 겹쳐 흐려진다.
                // 다른 단계는 선만 길어지므로 애니메이션을 걸 게 없다.
                withAnimation(.easeInOut(duration: TutorialTransition.bubbleSwapFade)) {
                    grownStep = next
                }
            } else {
                grownStep = next
            }
        }
        guard !Task.isCancelled else { return }
        onPlaybackFinished()
    }

    // MARK: - 무대

    private var stageContent: some View {
        ZStack {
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
     말풍선 — **화면 가운데(마커 자리)** 를 기준으로 선다.

     카메라가 머리를 따라가므로 마커는 늘 화면 가운데에 있다. 화면을 위아래 절반으로 나누고(둘 다
     유연한 높이라 정확히 반반) 그 경계에 말풍선을 붙여 마커 반지름 + 꼬리 틈만큼 띄운다 —
     시안이 ①은 마커 **아래**, ②는 마커 **위**에 둔 자리와 같다.

     `TutorialSpotlight`를 쓰지 않는다: 이 단계는 스크림도 강조도 없고, 가리키는 대상이 UI 요소가
     아니라 지도 위 한 점이라 **잴 사각형이 없다**(Android는 그 자리에 `bubbleTarget` 인자를 뒀다).
     */
    private var bubbleLayer: some View {
        VStack(spacing: 0) {
            // 위 절반 — 그 아래끝(= 화면 가운데)에서 마커만큼 띄워 말풍선을 붙인다.
            bubble
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottom)
                .padding(.bottom, Self.markerRadius + TutorialStyle.bubbleTailGap)
            // 아래 절반 — 둘 다 유연한 높이라 정확히 반반으로 나뉜다.
            Color.clear
        }
        // 안내일 뿐이라 탭을 먹지 않는다 — 화면 어디를 눌러도 진행해야 한다.
        .allowsHitTesting(false)
        // 기본 화면을 먼저 보여 준 뒤 올라온다 — `TutorialSpotlight`를 쓰는 단계들과 같은 리듬이다.
        .opacity(focusOpacity)
    }

    /// 꼬리는 가운데 아래다 — 가리키는 마커가 화면 가운데에 있다(`TutorialBubble`의 기본값).
    ///
    /// ① → ② 교체는 **크로스페이드**다. `.id`로 정체성을 갈라 두면 바뀔 때 옛 말풍선이 사라지고
    /// 새 말풍선이 들어오는 전환이 같이 돌아 겹쳐 흐려진다 — 글자만 툭 바뀌면 튄다. 전환을 실제로
    /// 돌리는 건 [play]가 그 단계만 `withAnimation`으로 감싸기 때문이다.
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

    /// 시안 컷1~2에 해당하는 구간에서는 ①("화면을 터치해...")이다.
    private var showsStartBubble: Bool { grownStep < TutorialTiming.runBubbleSwitchStep }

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
    private var grownRoadLayer: [String: String] {
        let grown = grownPoints()
        return [
            RunvealMapConfig.sourceLiveRunNew: grown.count >= 2
                ? IosRouteGeoJson.shared.lines(routes: [grown])
                : IosRouteGeoJson.shared.empty
        ]
    }

    /// [grownStep]만큼 자란 앞부분 — **달릴 구간([previewPoints]) 안에서** 센다.
    private func grownPoints() -> [LatLon] {
        guard grownStep > 0, previewPoints.count >= 2 else { return [] }
        let ratio = Double(grownStep) / Double(TutorialTiming.runSteps)
        let count = Int((Double(previewPoints.count) * ratio).rounded())
        return Array(previewPoints.prefix(max(2, min(count, previewPoints.count))))
    }

    /// 코스 앞 `TutorialTiming.runPreviewMeters`만큼을 잘라 둔다.
    ///
    /// 공용(`commonMain`)에 Android가 올린 `TutorialCourse.prefix(meters)`가 있지만, 그 Kotlin이
    /// `dev`를 거쳐 iOS로 넘어오면 **이 파일의 Swift `TutorialCourse`와 이름이 겹친다** — 그때
    /// `TutorialCourse.swift`의 파싱을 걷어내고 공용 타입을 쓰면서 이 함수도 같이 지운다.
    private static func previewPoints() -> [LatLon] {
        guard let points = TutorialCourseAsset.firstCourse()?.points, points.count >= 2 else { return [] }
        var result: [LatLon] = []
        var total: Double = 0
        for point in points {
            if let last = result.last {
                total += IosGeo.shared.distanceMeters(from: last, to: point)
            }
            result.append(point)
            if total >= TutorialTiming.runPreviewMeters { break }
        }
        return result
    }

    /**
     현위치 점 — **지도에 올려서** 그린다(화면 가운데에 직접 그리지 않는다).

     카메라가 머리를 따라가지만 `setCenter`가 애니메이션이라 반 박자 늦는다. 지도에 올리면 그
     사이에도 점이 금색 선의 끝에 정확히 붙어 있다 — 화면 가운데에 고정해 그리면 선 끝이 점을
     지나쳐 보인다.
     */
    private var markers: [MapPin] {
        guard let head = headPoint else { return [] }
        return [MapPin(location: head, type: .current)]
    }

    private var headPoint: LatLon? {
        grownPoints().last ?? previewPoints.first ?? course?.points.first
    }

    /// 카메라는 머리를 따라간다 — 시안도 마커를 화면 같은 자리에 두고 지도를 흘린다.
    ///
    /// **여기만 애니메이션을 둔다.** 단계 전환의 카메라는 어두운 사이에 꽂지만(그쪽 근거는
    /// `TutorialHomeStage`), 이건 전환이 아니라 **재생 연출**이다 — 0.1초마다 꽂으면 지도가
    /// 뚝뚝 끊겨 흐른다.
    private func followHead() {
        guard let head = headPoint else { return }
        // 줌은 주지 않는다 — 지금 배율을 그대로 두고 자리만 옮긴다.
        mapState.moveTo(center: head)
    }
}
