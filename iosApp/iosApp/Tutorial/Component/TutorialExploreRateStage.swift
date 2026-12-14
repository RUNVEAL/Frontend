import SharedLogic
import SwiftUI

/**
 TU_06 — 탐험률이 오르는 연출. 네 단계(`TutorialExploreRates.stages`)를 차례로 보여준다.

 **동네 단위 홈**이고 스크림도 강조 링도 없다 — 말풍선이 가리키는 건 UI 요소가 아니라 **가운데서
 빛나는 내 동네**라서, 잴 사각형 대신 좌표를 직접 준다(`TutorialSpotlight.bubbleTarget`).

 **재생 중 탭은 아무 일도 하지 않는다**(2026-12-01 결정 — 끝 그림으로 건너뛰던 걸 없앴다).
 네 단계가 다 돌아 `.finished`가 된 뒤의 탭이 다음 단계로 간다. 재생은 **기본 화면 800ms +
 딤·말풍선 디졸브 300ms가 끝난 뒤** 시작한다 — 시작 대기 0.6초도 그 뒤부터다.

 시안은 "지금 밝기 ↔ 다음 밝기" 크로스페이드인데 여기서는 **단계마다 오버레이를 다시 만들어
 갈아 끼운다** — 그 결정과 근거는 `TutorialStyle`에 적어 뒀다(소스를 두 세트 드는 건 아무도 기기에서
 보지 않은 문제에 대한 선행 투자다).
 */
struct TutorialExploreRateStage: View {
    /// 화면이 들고 있는 **하나뿐인** 지도 — 무대는 카메라와 오버레이만 선언한다.
    @ObservedObject var mapState: RunvealMapState
    /// 재생 상태 — `TutorialScreen`이 쥔다. 이 단계는 들어오면 바로 `.playing`이다(TU_04와 달리
    /// 탭을 기다리지 않는다 — 시안이 시작 대기 0.6초까지 적어 둔 자동 연출이다).
    let playback: TutorialPlayback
    /// 지도에 깔 동 오버레이를 화면에 올려 준다 — 지도를 화면이 들고 있으므로 거쳐서 준다.
    let onDongOverlay: (RunvealDongOverlayBundle?) -> Void
    let onTap: () -> Void
    let onPlaybackFinished: () -> Void

    @State private var stageIndex = 0

    /**
     시안이 말풍선 아래끝을 화면 가운데에서 **33 위**에 두는데, 꼬리+틈이 18이므로 **가운데에서
     15 위**를 가리키는 점을 대상으로 삼으면 같은 자리가 나온다.
     */
    private static let bubbleAnchorAboveCenter: CGFloat = 15

    private var stages: [TutorialExploreStage] { TutorialExploreRates.shared.stages }
    private var stage: TutorialExploreStage? {
        stages.indices.contains(stageIndex) ? stages[stageIndex] : nil
    }

    var body: some View {
        GeometryReader { geometry in
            TutorialHomeStage(
                mapState: mapState,
                tagLabel: TutorialStrings.tagMyDong,
                dongName: TutorialStrings.dongName,
                ratePercent: Int(stage?.myDongPercent ?? 0),
                exploredKm: stage?.cumulativeKm ?? 0,
                totalKm: TutorialExploreRates.shared.TOTAL_KM,
                toggleIndex: TutorialToggle.dong,
                onTap: onTap,
                // 동네 단위 줌 — 번들 경계 25개 동이 한 화면에 들어오는 값이다.
                mapZoom: TutorialCamera.dongZoom,
                bubbleText: TutorialStrings.bubbleExploreRate,
                bubbleTarget: bubbleAnchor(in: geometry.size)
            )
        }
        .task(id: playback) { await play() }
        // 단계가 바뀌면 그 퍼센트로 오버레이를 다시 만든다.
        .onChange(of: stageIndex, initial: true) { _, _ in rebuildOverlay() }
    }

    /// 말풍선이 가리킬 점 — 크기가 0(점)이라 `TutorialSpotlight`가 그 위에 말풍선을 세운다.
    /// 아직 못 재면 nil이고, 그동안 말풍선은 안 뜬다.
    private func bubbleAnchor(in size: CGSize) -> CGRect? {
        guard size.width > 0 else { return nil }
        return CGRect(
            x: size.width / 2,
            y: size.height / 2 - Self.bubbleAnchorAboveCenter,
            width: 0,
            height: 0
        )
    }

    private func rebuildOverlay() {
        guard let stage else { return }
        onDongOverlay(TutorialDongOverlay.build(stage: stage))
    }

    private func play() async {
        switch playback {
        case .none, .awaitingTap:
            // **아직 시작 전이다** — 기본 화면 800ms + 디졸브가 끝나야 화면이 `.playing`을 준다.
            // 그동안은 첫 단계 그림이어야 한다(끝 그림을 보여 주면 연출이 거꾸로 돈다).
            stageIndex = 0
            return
        case .finished:
            // 다 돌았다 — 끝 그림을 유지한다.
            if !stages.isEmpty { stageIndex = stages.count - 1 }
            return
        case .playing:
            break
        }
        stageIndex = 0
        try? await Task.sleep(for: TutorialTiming.startDelay)
        for index in stages.indices {
            guard !Task.isCancelled else { return }
            stageIndex = index
            try? await Task.sleep(for: TutorialTiming.stepInterval)
        }
        guard !Task.isCancelled else { return }
        onPlaybackFinished()
    }
}
