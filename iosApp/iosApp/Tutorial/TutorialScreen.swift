import SharedLogic
import SwiftUI

/**
 Swift 쪽에서 단계를 가르는 값 — 공용 `TutorialStep`을 **태그 문자열로** 받아 옮긴다.

 왜 이름으로 비교하지 않는지는 `IosTutorialStep`에 적혀 있다. 요약하면 **Kotlin enum 엔트리가
 ObjC로 내보내질 때의 이름을 믿을 수 없고, Mac이 없어 생성된 헤더를 볼 수 없다** — CI가 두 라운드
 동안 알려 준 것은 `home`처럼 **한 단어 엔트리는 되고** `MakeCourse`·`ExploreRate`처럼 **여러 단어는
 안 된다**는 것까지였다(`type 'TutorialStep' has no member 'makeCourse'`). 그래서 세 번째 추측을
 하지 않고 판정을 Kotlin으로 넘겼다.

 `rawValue`는 Swift 기본값(= case 이름)이고 Kotlin `IosTutorialStep.tagOf`가 같은 문자열을 준다.
 그쪽 `when`이 `else` 없이 전부 다루므로 **공용에 단계가 늘면 Kotlin 컴파일이 먼저 깨진다.**
 */
enum TutorialStepKind: String {
    case home
    case makeCourse
    case courseRecommend
    case running
    case homeDong
    case exploreRate
    case finish

    init?(_ step: TutorialStep) {
        self.init(rawValue: IosTutorialStep.shared.tagOf(step: step))
    }
}

/**
 한 단계의 **재생 상태** — 화면이 쥐고 무대가 읽는다.

 Bool로는 모자라다. TU_04는 "아직 안 눌렀다"(①만 띄우고 경로 없음)와 "다 끝났다"(경로가 끝까지
 자람)가 **둘 다 재생 중이 아닌데 그림이 다르다.**
 */
enum TutorialPlayback {
    /// 재생이 없는 단계.
    case none
    /// **탭을 기다린다** — TU_04가 여기서 시작한다(말풍선 ①이 터치를 요구한다).
    case awaitingTap
    /// 재생 중. **이때 탭은 아무 일도 하지 않는다** — 2026-12-01에 "끝 그림으로 건너뛰기"를
    /// 없앴다(재생 중 탭이 단계를 넘겨 버리는 원인이었다).
    case playing
    /// 재생이 끝났다 — **끝 그림을 잠깐 보여 준 뒤 스스로 다음 단계로 간다**
    /// (`TutorialScreen.finishPlayback`). 그 사이의 탭은 기다리지 않고 바로 넘긴다.
    case finished
}

/**
 첫 실행에 한 번 보여주는 7단계 튜토리얼(디자인 섹션 `3072:33630`) — Android `TutorialScreen`.

 **앱의 첫 관문이다.** 앞에 있던 온보딩(소개 캐러셀 3장)은 2026-12-01에 빠졌다 — 소개가 글·그림
 으로 설명하던 것을 이 화면이 실제 화면으로 보여 주므로 둘을 겹쳐 둘 이유가 없었다.

 **실제 화면을 재사용하지 않는 독립 화면이다.** 홈·러닝 화면에 "튜토리얼 모드" 분기를 넣지 않는다
 (2026-11-30 사용자 확정). 지도만 진짜 MapLibre를 쓰고 카메라·데이터는 고정값을 주입한다 —
 시안의 동 빛·라벨이 실제 컴포넌트가 `percents` 맵으로 그리는 그림이라, 그림 20장을 굽는 것보다
 데이터를 먹이는 쪽이 작고 선명하다. 경계는 번들 파일 하나를 쓴다
 (`RunvealBundleAsset.tutorialDongGeoJson`) — 서버를 타지 않으므로 네트워크와 무관하다.

 **단계당 탭 1회다.** `ExploreRate`는 한 단계 안에서 여러 컷이 **자동 재생**되고, `Running`(TU_04)은
 **첫 탭을 기다렸다가** 재생한다 — 그 단계의 말풍선이 "화면을 터치해"라고 **요구하는** 문구라서다.
 **재생 중 탭은 아무 일도 하지 않는다**(2026-12-01 결정 — 끝 그림으로 건너뛰던 걸 없앴다. 그게
 재생 중에 단계가 넘어가 버리는 원인이었다). 재생이 끝난 뒤의 탭이 다음 단계로 간다.

 **어디를 눌러야 하나.** 금색 글로우가 걸린 **그 대상**이다 — TU_01 코스 만들기, TU_02 경로 추천
 받기, TU_03 코스 A 카드, TU_05 동네 단위 세그먼트. 가리키는 대상이 없는 단계(TU_04·TU_06·TU_07)만
 화면 전체가 탭을 받는다(`TutorialSpotlight.tapKey`).

 **단계마다 기본 화면을 먼저 보여 준다** — 딤·말풍선·링 없이 800ms, 그다음 셋이 함께 300ms
 디졸브로 올라온다. **그 디졸브가 끝나기 전에는 탭이 안 먹는다**(하단 "건너뛰기"만 예외).

 끝까지 보든 "튜토리얼 건너뛰기"를 누르든 **"봤다"로 적고**(`IosTutorial.markCompleted`) 홈으로 간다.
 적기 전에 앱을 끄면 다음 실행에 **다시 이 화면으로 돌아온다**(`SplashScreen.resolveStartDestination`).
 */
struct TutorialScreen: View {
    let onFinished: () -> Void

    /// 지금 단계. 공용 `TutorialStep`(commonMain)을 그대로 쓴다 — Android와 순서·개수가 한 벌이다.
    /// 첫 단계도 **Kotlin 쪽에서 받는다**(엔트리 이름을 Swift에 적지 않으려고 — `TutorialStepKind` 참고).
    @State private var step: TutorialStep = IosTutorialStep.shared.first

    /// 지금 단계를 Swift 쪽 값으로 — 매칭이 안 되면 nil이다([stageContent]가 그 경우를 받는다).
    private var kind: TutorialStepKind? { TutorialStepKind(step) }

    /// 지금 단계의 재생 상태 — 탭이 무엇을 할지가 이 값으로 갈린다([advance]).
    @State private var playback: TutorialPlayback = .none

    /// 단계가 갈릴 때마다 올라가는 번호 — **자동 전환이 제 단계에서만 돌게** 가린다
    /// ([finishPlayback] 참고). 단계를 `==`로 비교하지 않는 이유는 `TutorialStep`이 Kotlin 열거형이라
    /// Swift에서 비교 의미가 헷갈리기 때문이다(`TutorialStepKind`를 둔 것과 같은 이유).
    @State private var playbackToken = 0

    /**
     **지도는 이 화면이 하나만 들고 있다.** 무대는 자기 지도를 만들지 않고 카메라와 레이어만
     선언한다 — 단계마다 `MLNMapView`를 새로 만드는 게 전환을 끊는 원인이었다(Android 실측:
     첫 전체 렌더까지 480~940ms, 전환 구간 프레임 102·164·87·51·62ms 대 평소 18~20ms, GPU는
     전부 12ms 이하 = 전부 CPU/메인 스레드). 기다렸다 밝히거나 미리 띄우는 대안은 필요한 시간의
     1/4도 못 벌어 숫자로 탈락했다.

     **한 번만 만들어지는 근거**: 이 지도는 [body]의 `ZStack`에서 **고정된 자리의 형제**이고
     `.id()`를 걸지 않는다. 단계가 갈리는 건 옆에 있는 `stageContent`(if/else = `_ConditionalContent`)
     쪽이라, SwiftUI가 뷰를 맞춰 볼 때 **이 자리의 `RunvealMap`은 늘 같은 뷰**로 보인다 — 그래서
     `makeUIView`가 한 번만 돈다. ⚠ 이 뷰를 `stageContent` 안으로 옮기거나 `.id(step)`을 걸면
     그 보장이 깨진다(지금 고친 게 바로 그 상태였다).
     */
    @StateObject private var mapState = RunvealMapState(
        initialCenter: LatLon(lat: TutorialCamera.latitude, lon: TutorialCamera.longitude),
        initialZoom: TutorialCamera.roadZoom
    )

    /// 지금 지도에 깔 동 경계·빛 — TU_06·TU_07만 올린다. 단계가 갈릴 때(가장 어두운 지점) 비운다.
    @State private var dongOverlay: RunvealDongOverlayBundle?

    /// 딤·말풍선·링이 올라온 정도 — 단계가 뜨면 0에서 시작해 `plainStageHold` 뒤에 1로 올린다.
    /// 무대들은 환경값(`tutorialFocusOpacity`)으로 읽는다.
    @State private var focusOpacity: Double = 0

    /// 단계 전환 중 무대 불투명도 — 1 → 바닥 → 1(`TutorialTransition` 참고).
    @State private var stageOpacity: Double = 1

    /**
     전환이 도는 동안 탭을 먹지 않게 하는 잠금 — **`@State`가 아니라 참조 상자**다.

     300ms 사이에 두 번 누르면 단계가 **둘** 넘어간다. Android가 실기에서 그걸 겪었다 —
     플래그를 화면 쪽에 두니 TU_01에서 연타하면 TU_03까지 갔고, "상태를 켠 순간"과 "뷰가 그 변화를
     본 순간" 사이로 두 번째 탭이 샜다.

     iOS에서도 같은 틈이 생길 수 있는지는 `@State` 읽기가 **쓰기 직후에 바로 보이는지**에 달려 있다.
     `State`는 저장소 상자를 참조로 들고 있어 보통은 최신 값이 보이지만, SwiftUI는 `body` 밖에서의
     읽기를 보장하지 않고 갱신 트랜잭션 중에는 스냅숏을 돌려줄 수 있다 — **기기에서 확인할 수 없는
     상태에서 그 보장에 기대지 않는다.**

     그래서 플래그를 클래스에 담아 **읽기·쓰기가 같은 저장소를 즉시 거치게** 했다. 이 값으로 화면을
     다시 그릴 일이 없어(그림은 [stageOpacity]가 맡는다) `@State`일 이유도 없다.
     */
    @State private var tapLock = TutorialTapLock()

    var body: some View {
        ZStack {
            RunvealTheme.colors.bg.canvas.ignoresSafeArea()

            // 지도와 무대가 **함께** 어두워진다 — 전환은 둘을 한 장으로 본다. 불투명도는 수식어라
            // 뷰를 다시 만들지 않으므로 지도 정체성에 영향이 없다([mapState] 참고).
            ZStack {
                RunvealMap(state: mapState, overlay: dongOverlay)
                    .ignoresSafeArea()
                    // 카메라를 무대가 쥐고 있다 — 끌어서 옮기면 현위치 점과 어긋나고, 지도 자리의
                    // 탭도 화면 탭 제스처로 내려가야 한다.
                    .allowsHitTesting(false)

                stageContent
                    .environment(\.tutorialFocusOpacity, focusOpacity)
            }
            .opacity(stageOpacity)

            VStack {
                Spacer()
                // 띠와 버튼을 **아래 정렬로 겹친다** — 시안도 띠(76)와 버튼 묶음(60)이 아래끝을
                // 맞추고 있어서 띠가 버튼 위로 16만큼 더 올라온다.
                ZStack(alignment: .bottom) {
                    bottomBand
                    bottomButton
                }
            }
            // 띠의 단색만 `ignoresSafeArea`라 이 `VStack`은 safe area 안에 남는다 — 홈 인디케이터를
            // 따로 피할 필요가 없다(Android가 `navigationBars` 인셋을 직접 더하는 자리와 다르다).
            // 이 줄은 **무대 밖**이라 전환 페이드에 함께 흐려지지 않는다.
        }
        // **화면 전체에 탭을 걸지 않는다** — 받는 자리는 무대가 정한다(`TutorialSpotlight.tapKey`).
        // 첫 단계도 다른 단계와 같은 리듬으로 연다.
        .task { await settleStep() }
    }

    /// 지금 단계의 무대 — **일곱 단계가 전부 들어왔다.**
    ///
    /// 공용 `TutorialStep`을 직접 비교하지 않고 `TutorialStepKind`로 옮겨 가른다 — 그 이유는
    /// 그 타입과 `IosTutorialStep`에 적어 뒀다(Kotlin enum 엔트리의 내보내기 이름을 믿을 수 없다).
    @ViewBuilder
    private var stageContent: some View {
        if let kind {
            switch kind {
            case .home:
                // TU_01 — 홈(길 단위, 0%)에서 "코스 만들기"를 가리킨다.
                TutorialHomeIntroStage(mapState: mapState, onTap: advance)
            case .makeCourse:
                // TU_02 — 코스 만들기 패널에서 "경로 추천 받기"를 가리킨다.
                TutorialMakeCourseStage(mapState: mapState, onTap: advance)
            case .courseRecommend:
                // TU_03 — 추천 결과에서 코스 A 카드를 가리킨다.
                TutorialCourseRecommendStage(mapState: mapState, onTap: advance)
            case .running:
                // TU_04 — 러닝 중. 한 단계 안에서 금색 경로가 자라는 컷이 재생된다.
                TutorialRunningStage(
                    mapState: mapState,
                    playback: playback,
                    onTap: advance,
                    onPlaybackFinished: finishPlayback
                )
            case .homeDong:
                // TU_05 — 러닝을 마치고 돌아온 홈에서 "동네 단위" 토글을 가리킨다.
                TutorialHomeDongStage(mapState: mapState, onTap: advance)
            case .exploreRate:
                // TU_06 — 동네 단위로 넘어와 탐험률이 네 단계에 걸쳐 오른다.
                TutorialExploreRateStage(
                    mapState: mapState,
                    playback: playback,
                    onDongOverlay: { dongOverlay = $0 },
                    onTap: advance,
                    onPlaybackFinished: finishPlayback
                )
            case .finish:
                // TU_07 — 마무리. 지도는 0%로 돌아가고 가운데 카드가 선다.
                TutorialFinishStage(
                    mapState: mapState,
                    onDongOverlay: { dongOverlay = $0 },
                    onTap: advance
                )
            }
        } else {
            // 공용에 단계가 늘었는데 `TutorialStepKind`에 case를 안 더한 상태 — 그 전에
            // `IosTutorialStep.tagOf`의 `when`이 Kotlin 컴파일에서 먼저 막아 준다.
            EmptyView()
        }
    }

    /**
     하단 버튼 줄을 받치는 띠 — 위가 투명으로 빠진다(`TutorialBottomBand` 참고).

     색은 `bg/canvas`를 쓴다. 시안이 `color/neutral/900`을 가리키는데 그 값(#0E0E0E)이 곧 화면
     배경색이고, 이 띠가 하는 일이 **화면 배경이 아래에서 올라와 버튼을 받치는 것**이라 의미도
     맞는다 — 원시 색을 따로 박지 않는다.
     */
    private var bottomBand: some View {
        let band = RunvealTheme.colors.bg.canvas
        return VStack(spacing: 0) {
            LinearGradient(
                colors: [band.opacity(0), band],
                startPoint: .top,
                endPoint: .bottom
            )
            .frame(height: TutorialBottomBand.fadeHeight)

            band
                .frame(height: TutorialBottomBand.solidHeight)
                // 홈 인디케이터 영역까지 **같은 단색으로** 이어 붙인다. 배경을 단색 조각에만
                // 걸어야 한다 — 띠 전체에 걸면 위쪽 페이드 구간 뒤로 단색이 비쳐 투명이 사라진다.
                .background { band.ignoresSafeArea(edges: .bottom) }
        }
        // 띠는 안내일 뿐이라 탭을 먹지 않는다 — 버튼만 받는다.
        .allowsHitTesting(false)
    }

    /// 하단 버튼 — 시안의 `Tutorial btn` 자리다. **마지막 단계에서만 모양이 바뀐다.**
    ///
    /// TU_01~06은 "튜토리얼 건너뛰기" **텍스트 버튼**이고, TU_07(`Finish`)은 **금색 `시작하기`**다
    /// (시안 `3072:34574`). 누르면 둘 다 같은 일을 한다 — "봤다"로 적고 홈으로.
    @ViewBuilder
    private var bottomButton: some View {
        if step.isLast {
            RunvealButtonGroupSingle(label: TutorialStrings.start, onClick: finish)
        } else {
            RunvealButtonGroup {
                RunvealButton(label: TutorialStrings.skip, style: .text, fillWidth: true, onClick: finish)
            }
        }
    }

    /**
     무대가 지도에 깔아 둔 **선 소스를 전부 비운다** — 단계 전환의 **가장 어두운 지점**에서 부른다.

     **왜 여기서 비워야 하나 — 지도가 무대보다 한 프레임 늦기 때문이다.**
     무대가 거는 레이어는 `.runvealMapLayers`의 `onAppear`/`onDisappear`에서 `RunvealMapState`로
     들어간다. 그 콜백은 SwiftUI가 **화면을 갱신하는 중에** 부르므로, 거기서 바뀐 `@Published`는
     **다음 갱신**에 가서야 지도에 반영된다 — 즉 `step`이 바뀐 첫 프레임은 **새 무대 + 옛 지도 선**
     이다. 바탕이 바닥 밝기(`stageFadeFloor` 0.6)로만 어두워져 있어서 그 한 프레임이 보인다
     (2026-12-02 사용자: "TU_04 → TU_05에서 흰 점선이 아주 잠깐 홈 위에 보인다").
     여기서 비우면 그 변경이 **`step` 변경과 같은 묶음**으로 지도에 적용돼 옛 선이 그 프레임부터
     없다. 새 무대의 선은 한 프레임 뒤에 올라오지만, **없는 선은 안 보이고 틀린 선은 보인다.**

     ⚠ **비우기만으로는 반쪽이다.** 지연은 방향이 둘이어서, 비우기는 "옛 것이 남는 쪽"만 덮고
     "새 것이 늦는 쪽"(TU_06 → TU_07에서 오버레이가 빈 프레임)은 **더 비게** 만든다. 그래서
     전환이 밝히기 전에 `TutorialTransition.stageSwapSettle`만큼 **기다린다** — 둘을 같이 써서
     "옛 선도 없고 빈 프레임도 없다"가 된다. `dongOverlay = nil`도 같은 자리에서 같은 성질이다
     (그것만으로는 TU_06 → TU_07이 비어 보였다 — Android 실측).

     **세 소스를 한꺼번에 비운다** — 어느 단계에서 어느 단계로 가든 안전하다: TU_03의 코스
     (`sourceTutorialRoute`), TU_04의 안내선(`sourceRecordingCourseGuide`)과 금색 선
     (`sourceLiveRunNew`), TU_05의 달린 길(같은 `sourceLiveRunNew`).

     ---
     **금색 선이 왜 TU_05에서 살아남는가**(2026-12-02에 따진 것 — 안 적어 두면 다시 찾는다).

     `runvealMapLayers`의 `onDisappear`는 **소유자를 가리지 않고** 자기 id를 지운다. TU_04와 TU_05는
     `sourceLiveRunNew`를 **공유**하므로, 떠나는 TU_04의 정리가 새 TU_05의 등록보다 **뒤에** 돌면
     TU_05의 금색이 지워져야 한다. 기기에서는 **끝까지 남아 있다**(사용자 확인) — 그리고 TU_05의
     `onChange(of: layers)`는 값이 그대로라 다시 올려 주지 않는다. 따라서 이 즉시 교체에서는
     **TU_04의 `onDisappear`가 TU_05의 `onAppear`보다 먼저** 돈다는 뜻이다.
     ⚠ `runvealMapDotMarkers` 주석의 "다음 화면이 먼저 뜨고 전환이 끝나면 이전 화면이 사라진다"는
     **애니메이션이 걸린 화면 전환**(내비게이션 push) 이야기다. 튜토리얼 무대 교체는 `switch`로
     즉시 갈리므로 순서가 반대다 — 두 관찰이 모순이 아니다.
     */
    private func clearStageLineLayers() {
        for id in [
            RunvealMapConfig.sourceTutorialRoute,
            RunvealMapConfig.sourceRecordingCourseGuide,
            RunvealMapConfig.sourceLiveRunNew,
        ] {
            mapState.setLayer(id: id, geoJson: IosRouteGeoJson.shared.empty)
        }
    }

    /**
     재생이 끝났다 — **끝 그림을 잠깐 보여 주고 스스로 다음 단계로 간다**(2026-12-02 사용자 요청:
     TU_04 → TU_05, TU_06 → TU_07은 터치 없이 넘어간다).

     바로 넘기지 않는 이유: TU_04의 **다 자란 경로**와 TU_06의 **최종 탐험률**이 그 순간에 완성되는데,
     그대로 전환하면 완성된 그림을 못 보고 지나간다([TutorialTiming.playbackFinishHold]).

     **제 단계에서만 돈다** — 기다리는 사이에 사용자가 탭해서(또는 "건너뛰기") 단계가 갈리면
     [playbackToken]이 올라가 이 태스크는 아무 일도 하지 않는다. 그 가림이 없으면 자동 전환이
     한 단계 더 넘겨 버린다.

     **Android는 같은 함정을 다른 수로 막는다** — 단계 진행 규칙을 ViewModel 한 곳에 두려고 탭과
     같은 길로 쏘고, `step`이 바뀌면 그 효과가 취소된다. 여기서 토큰을 쓰는 이유는 구조가 달라서다:
     iOS는 **단계를 화면이 쥐고**(ViewModel이 없다) **전환이 `Task` 안에서** 도므로, 취소될 효과
     대신 "내가 걸어 둔 단계가 아직 그대로인가"를 직접 가리는 쪽이 짧다. ⚠ 한쪽을 고칠 때 다른
     쪽을 그대로 베끼면 어긋난다.

     바뀌는 건 **끝난 뒤**뿐이다 — TU_04의 첫 탭(`awaitingTap → playing`)과 재생 중 탭 무시는 그대로다.
     */
    private func finishPlayback() {
        playback = .finished
        let token = playbackToken
        Task {
            try? await Task.sleep(for: TutorialTiming.playbackFinishHold)
            guard token == playbackToken else { return }
            advance()
        }
    }

    private func advance() {
        // 전환이 도는 동안은 아무 일도 하지 않는다([tapLock] 참고 — 연타로 단계가 둘 넘어간다).
        guard !tapLock.isTransitioning else { return }

        switch playback {
        case .awaitingTap:
            // 첫 탭이 재생을 시작한다 — 아직 다음 단계로 가지 않는다(TU_04).
            playback = .playing
            return
        case .playing:
            // **재생 중 탭은 아무 일도 하지 않는다.** 전에는 끝 그림으로 점프시켰는데, 그게 재생
            // 중에 단계가 넘어가 버리는 원인이었다(2026-12-01 결정). 재생이 스스로 끝나
            // `.finished`가 된 뒤의 탭이 다음 단계로 간다.
            return
        case .none, .finished:
            break
        }
        // `next()`는 마지막 단계에서 nil — 그때가 끝이다(`isLast`와 같은 판단을 한 번만 한다).
        if let next = step.next() {
            transition(to: next)
        } else {
            finish()
        }
    }

    /**
     단계 전환 — **어둡게 → 교체 → 밝게**다. 크로스페이드가 아닌 이유와 바닥 밝기의 근거는
     `TutorialTransition`에 적어 뒀다(요약: 무대를 겹치면 MapLibre 뷰가 둘 살아 있게 된다).

     교체는 **가장 어두운 지점**에서 일어난다 — 그때 화면은 스크림을 덮은 것과 같은 밝기여서
     바뀌는 게 눈에 덜 띈다.
     */
    private func transition(to next: TutorialStep) {
        // 어떤 await보다 **먼저** 잠근다 — 다음 탭이 이 자리에 닿기 전에 켜져 있어야 한다.
        tapLock.isTransitioning = true
        withAnimation(.easeOut(duration: TutorialTransition.stageFade)) {
            stageOpacity = TutorialTransition.stageFadeFloor
        }
        Task {
            try? await Task.sleep(for: .seconds(TutorialTransition.stageFade))
            // 가장 어두운 지점 — 여기서 단계와 지도가 같이 갈린다. 동 오버레이와 선 레이어를
            // **비우고**, 쓰는 단계가 뜨면서 자기 것을 다시 올린다(카메라도 무대가 뜨면서 옮긴다).
            dongOverlay = nil
            clearStageLineLayers()
            step = next
            // 새 단계는 **기본 화면**으로 시작한다 — 딤·말풍선·링 없이, 재생도 아직 없이.
            focusOpacity = 0
            playback = .none
            // 앞 단계가 걸어 둔 자동 전환이 여기서 무효가 된다([finishPlayback]).
            playbackToken += 1
            // **지도가 따라잡을 틈을 준 뒤에 밝힌다** — 근거는 `TutorialTransition.stageSwapSettle`.
            // 이 대기가 없으면 "UI는 바뀌었는데 지도만 한 박자 늦은" 프레임이 밝은 채로 보인다
            // (옛 선이 남거나, 새 오버레이가 아직 비어 있다).
            try? await Task.sleep(for: TutorialTransition.stageSwapSettle)
            withAnimation(.easeIn(duration: TutorialTransition.stageFade)) {
                stageOpacity = 1
            }
            try? await Task.sleep(for: .seconds(TutorialTransition.stageFade))
            await settleStep()
        }
    }

    /**
     단계가 뜬 뒤의 리듬 — **기본 화면 800ms → 딤·말풍선·링 300ms 디졸브 → 탭·재생 열기.**

     탭 잠금을 디졸브가 끝날 때까지 쥐고 있어서, 안내가 올라오기 전에 눌러 단계를 넘기는 일이
     없다(하단 "건너뛰기"는 [finish]를 직접 불러 잠금과 무관하다). 재생 단계는 **그 뒤에** 시작한다 —
     TU_06의 시작 대기 0.6초도 거기서부터다.
     */
    private func settleStep() async {
        try? await Task.sleep(for: .seconds(TutorialTransition.plainStageHold))
        withAnimation(.easeInOut(duration: TutorialTransition.focusDissolve)) {
            focusOpacity = 1
        }
        try? await Task.sleep(for: .seconds(TutorialTransition.focusDissolve))
        tapLock.isTransitioning = false
        playback = Self.initialPlayback(step)
    }

    /// 그 단계에 들어갔을 때의 재생 상태.
    ///
    /// TU_04는 **탭을 기다리고**(말풍선이 터치를 요구한다), TU_06은 **바로 재생**한다(시안이
    /// `시작 대기 0.6초`까지 적어 둔 자동 연출이고 말풍선이 터치를 요구하지 않는다).
    private static func initialPlayback(_ step: TutorialStep) -> TutorialPlayback {
        guard let kind = TutorialStepKind(step) else { return .none }
        switch kind {
        case .running: return .awaitingTap
        case .exploreRate: return .playing
        default: return .none
        }
    }

    /// 끝까지 봤든 건너뛰었든 같은 처리 — "봤다"로 적고 홈으로.
    private func finish() {
        Task {
            // **적기를 기다렸다가 넘어간다.** 먼저 넘어가면 그 사이에 앱이 죽었을 때 다음 실행에
            // 튜토리얼이 또 뜬다. 적기에 실패해도 홈으로는 보낸다 — 여기서 막히는 게 더 나쁘고,
            // 다음 실행에 한 번 더 보는 건 감수할 수 있다.
            do {
                try await IosTutorial.shared.markCompleted()
            } catch {
                print("[Tutorial] 완료를 못 적었다: \(error)")
            }
            onFinished()
        }
    }
}

/// 전환 중 탭 잠금을 담는 상자 — `TutorialScreen.tapLock`의 설명 참고.
///
/// 화면을 다시 그리는 값이 아니라 **직전 쓰기를 즉시 읽어야 하는** 값이라 참조 타입이다.
final class TutorialTapLock {
    /// **닫힌 채로 시작한다** — 첫 단계도 기본 화면 → 디졸브를 거친 뒤에야 탭을 받는다
    /// (`TutorialScreen.settleStep`이 연다).
    var isTransitioning = true
}

enum TutorialStrings {
    static let skip = "튜토리얼 건너뛰기"
    /// 마지막 단계의 금색 버튼.
    static let start = "시작하기"

    /// TU_02 말풍선.
    static let bubbleMakeCourse = "안 가본 길 위주로\n5km 코스를 추천받아 보세요"
    /// 지도는 늘 성수동을 본다. 사용자의 실제 위치와 무관한 고정 값이다.
    static let dongName = "성수동"
    /// TU_01~TU_04의 꼬리표. 아직 "내 동네"로 정해지기 전이다.
    static let tagCurrentLocation = "현위치"
    /// TU_05 이후의 꼬리표.
    static let tagMyDong = "내 동네"

    /// TU_01 말풍선.
    static let bubbleHome = "달린 길만큼 동네가 밝혀져요\n먼저 코스를 만들어볼까요?"
    /// TU_05 말풍선 — 퍼센트는 `TutorialExploreRates`의 첫 단계 값(시안 4%)이다. 지도에 뜨는 숫자와
    /// 같은 데서 가져와야 글과 화면이 어긋나지 않는다.
    static func bubbleDongToggle(_ percent: Int) -> String {
        "달린만큼 탐험률이 \(percent)% 올랐어요\n동네 단위도 확인해볼까요?"
    }
    /// TU_06 말풍선.
    static let bubbleExploreRate = "달린 길이 늘어날수록\n동네가 점점 더 밝아져요"

    /// TU_07 마무리 카드 — 말풍선이 아니라 가운데에 서는 카드다.
    static let finishTitle = "이제 0%에서 시작해요"
    static let finishDescription = "첫 러닝으로 우리 동네를 밝혀보세요"

    /// TU_03 말풍선.
    static let bubbleCourseRecommend = "새 길로만 된 5.1km 코스예요\n코스 A로 바로 달려볼까요?"
    /// TU_03 조건 칩의 필터 개수 — 시안 고정값.
    static let courseRecommendFilterCount = "2"

    /// TU_04 말풍선 ① — 재생 앞부분(시안 컷1B).
    static let bubbleRunningStart = "화면을 터치해\n직접 만든 코스를 보며 달려보세요"
    /**
     TU_04 말풍선 ② — 재생 뒷부분(시안 컷3~8). **시안은 `새로운 길`만 볼드다.**

     굵은 쪽은 `bodyMSemibold`로 준다 — 디자인시스템에 "볼드"가 따로 없고 **같은 14pt의
     SemiBold**가 그 자리다. 크기가 같아서 줄 높이(폴더 규칙의 `tutorialLineHeight`)도 흔들리지
     않는다. Android는 `AnnotatedString`으로 같은 구간을 굵게 한다.
     */
    static var bubbleRunningGrow: AttributedString {
        var text = AttributedString(bubbleRunningGrowPlain)
        if let strong = text.range(of: bubbleRunningGrowStrong) {
            text[strong].font = RunvealTheme.typography.bodyMSemibold.font
        }
        return text
    }

    private static let bubbleRunningGrowPlain = "오늘 달린 새로운 길은\n노란색으로 표시돼요"
    /// 굵게 할 구간 — 본문에 한 번만 나온다.
    private static let bubbleRunningGrowStrong = "새로운 길"

    /// TU_04 좌상단 배지 — 시안이 `+0.0km`로 그려 뒀다(앱의 실시간 값은 소수점 두 자리다).
    static let runningNewRoadDistance = "0.0"
    /// TU_04 하단 패널 "남은 거리" — 시안 고정값. 단위는 패널이 붙인다.
    static let runningRemainingDistance = "5.1"

    /// 코스 카드 단위 — 앱 결과 화면이 쓰는 것과 같은 문자열이다.
    static let unitKilometer = "km"
    static let unitMinute = "분"
    static let unitMeter = "m"

    /// 거리 칩 — 시안이 박아 둔 값이다(앱에서는 사용자가 고른 거리가 온다). TU_02 패널과 TU_03
    /// 조건 칩이 같은 값을 쓴다.
    ///
    /// 패널에 들어가는 나머지 글자는 **앱의 기본값을 그대로 가져다 쓴다**
    /// (`CourseRecommendStrings`) — 앱이 "현위치"를 다르게 쓰기 시작하면 튜토리얼도 따라가야
    /// 한다. Android는 모듈이 갈려 문자열을 복제했지만 iOS는 한 타깃이라 그럴 이유가 없다.
    static let makeCourseDistance = "5km"
}
