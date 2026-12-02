import SwiftUI

/**
 **`Tutorial/` 폴더 공통 규칙과 상수** — 글자 높이 보정, 앱 토큰과 다른 값, 재생 타이밍이
 여기 모여 있다. 컴포넌트마다 흩뿌리지 않는다.

 **`Tutorial/` 폴더 규칙 — 이 폴더의 텍스트는 시안 lineHeight를 국소 보정한다.**

 iOS `runvealTextStyle()`은 글꼴과 자간만 적용하고 **토큰의 `lineHeight`를 버린다.** Android는
 `lineHeight` + `lineHeightStyle`까지 주므로, 같은 코드 값이 **양쪽에서 다른 높이**로 보인다.
 보통은 화면마다 눈대중으로 맞춰 왔지만 튜토리얼은 **첫 실행 화면**이라 그 차이가 가장 먼저
 눈에 띄고, 전부 새로 만드는 코드라 보정 범위가 이 폴더 안에 머문다. 그래서 여기서는
 **시안 수치 그대로** 나오게 메운다(2026-11-30 결정). Android는 보정하지 않는다 — 원래 맞는다.

 ⚠ **디자인시스템이 `runvealTextStyle`에서 lineHeight를 적용하게 되면 이 폴더의 보정을 전부
 빼야 한다.** 안 빼면 양쪽에서 더해져 튜토리얼 글상자만 커진다. 보정은 `tutorialLineHeight(_:)`
 한 곳을 지나가므로, 그때 **이 파일을 지우고 호출부를 걷어내면** 끝난다.

 ---
 **왜 `lineSpacing`만으로는 모자란가.** Figma의 줄 상자는 남는 높이(= lineHeight − 글꼴 자연
 줄높이)를 글자 **위아래로 절반씩** 나눠 갖는다. SwiftUI `.lineSpacing`은 줄과 줄 **사이**에만
 넣어서, 첫 줄 위와 마지막 줄 아래가 비어 있다. 그 절반씩을 여백으로 되돌려야 시안 높이가 된다.
 */
enum TutorialTextMetrics {

    /// 한 타이포 토큰의 "시안 lineHeight"와 "글꼴 자연 줄높이" 한 쌍.
    struct LineHeight {
        /// 토큰에 적힌 값(`RunvealTypography`).
        let design: CGFloat
        /**
         글꼴 파일에서 잰 값 — `(hhea.ascent + |hhea.descent| + lineGap) / unitsPerEm × 글자 크기`.

         **추정이 아니라 실측이다.** 토큰이 SwiftUI `Font`만 들고 있어 코드에서 메트릭을 꺼낼 수
         없으므로(글꼴 이름·크기가 없다) 여기에 적어 둔다. 토큰의 글꼴이나 크기가 바뀌면 이 값도
         다시 재야 한다.
         */
        let natural: CGFloat

        /// 줄과 줄 사이에 넣을 양.
        var gap: CGFloat { design - natural }
        /// 첫 줄 위·마지막 줄 아래에 되돌릴 양.
        var halfLeading: CGFloat { gap / 2 }
    }

    /// `heading3` — Pretendard SemiBold 18pt, 자연 21.48 / 시안 24.
    static let heading3 = LineHeight(design: 24, natural: 21.48)
    /// `bodyMRegular` — Pretendard Regular 14pt, 자연 16.71 / 시안 20.
    static let bodyMRegular = LineHeight(design: 20, natural: 16.71)
}

extension View {
    /// 시안 lineHeight만큼 줄 높이를 메운다 — `Tutorial/` 안에서만 쓴다(위 규칙 참고).
    func tutorialLineHeight(_ metrics: TutorialTextMetrics.LineHeight) -> some View {
        lineSpacing(metrics.gap)
            .padding(.vertical, metrics.halfLeading)
    }
}

/**
 하단 "튜토리얼 건너뛰기" 줄을 받치는 띠 — 시안 `Tutorial btn`의 `Rectangle 161123863`
 (`3072:34523`), **360x76**.

 **단색이 아니라 위가 투명으로 빠지는 띠다**(양쪽 구현이 단색으로 들어가 있었다 — 2026-12-01에
 시안을 다시 읽고 고쳤다). 색은 **#0E0E0E 하나**이고 **알파만** 0 → 1로 간다: 위에서 [fadeHeight]
 만큼이 페이드 구간이고 아래 [solidHeight]는 단색이다.

 **띠는 홈 인디케이터 영역 위에 붙는다**(시안에서 띠가 `y 700~776`, 그 아래 `_Basic/Navigation Bar`가
 `776~800`). 그 인디케이터 영역도 **같은 단색**으로 이어 붙인다 — 시안의 그 인스턴스가 투명이
 아니라 `neutral/900` 배경을 쥐고 있다. iOS는 기기마다 높이가 다르니 수치를 박지 않고 **safe area
 아래로 늘려서** 채운다.
 */
enum TutorialBottomBand {
    /// 시안 76 — 그 아래끝이 safe area 아래끝이다.
    static let height: CGFloat = 76
    /// 투명 → 불투명으로 넘어가는 구간. 시안 **32.6%** = 76 x 0.326 ≈ 24.8.
    static let fadeHeight: CGFloat = 24.8
    /// 나머지는 단색이다.
    static var solidHeight: CGFloat { height - fadeHeight }
}

/**
 단계 전환 길이 — **초 단위**다(SwiftUI 애니메이션과 `Task.sleep` 둘 다 이 값을 쓴다).

 사용자가 "화면 전환이 뚝뚝 끊긴다"고 해서 넣었다(2026-12-01). 양쪽이 같은 길이·같은 순서를 쓴다.

 **단계 전환은 크로스페이드가 아니라 `어둡게 → 교체 → 밝게`다.**

 **지도가 하나뿐이어서다**(`TutorialScreen.mapState`). 무대 UI는 두 벌을 겹쳐 그릴 수 있지만
 지도는 한 대뿐이라 **두 단계의 카메라·레이어를 동시에 보여 줄 수 없다** — 크로스페이드로 UI만
 섞으면 그 밑에서 지도가 혼자 튀어 오히려 더 끊겨 보인다. 어두운 구간은 **카메라 이동과
 레이어·오버레이 교체를 묻는 자리**다(무대가 뜨는 순간이 그 지점이다).

 ⚠ 처음에는 "크로스페이드하면 MapLibre 뷰가 둘 살아 있다"가 이유였는데, 그때는 무대마다 지도를
 따로 만들고 있었다. **단계마다 지도를 새로 만드는 게 바로 전환을 끊는 원인이어서**(Android 실측:
 첫 전체 렌더까지 480~940ms, 전환 구간 프레임 102·164·87·51·62ms 대 평소 18~20ms, GPU는 전부
 12ms 이하 = 전부 CPU/메인 스레드) 소유권을 화면으로 올렸고, 이유도 위와 같이 바뀌었다.

 **가운데에서 깜깜해지지 않는다.** 무대를 0까지 내리지 않고 [stageFadeFloor]까지만 내린다.
 화면 배경이 `bg/canvas`(= `neutral900`, **#0E0E0E**)이고 스크림도 같은 #0E0E0E 40%라,
 무대를 60%로 내린 그림은 **40% 스크림을 덮은 것과 수학적으로 같다**. 검은 화면이 한 번 스치면
 전환이 더 끊겨 보인다.
 */
enum TutorialTransition {
    /// 단계 전환 한쪽 — 어둡게 150ms, 교체, 밝게 150ms.
    static let stageFade: TimeInterval = 0.15

    /// 전환 중 무대가 내려가는 바닥 — 스크림(40%)과 같은 밝기다(위 설명 참고).
    static let stageFadeFloor: Double = 0.6

    /**
     어두운 지점에서 단계를 교체한 뒤 **지도가 따라잡기를 기다리는 시간** — 그 뒤에 밝힌다.

     **왜 필요한가 — 지도만 한 박자 늦다.** UI는 `step`이 바뀐 프레임에 바로 갈리는데, 지도 레이어와
     동 오버레이는 무대의 `onAppear`/`onDisappear`에서 `RunvealMapState`로 들어가고 그 `@Published`
     변경은 **다음 갱신**에 가서야 지도에 닿는다. 그래서 밝히기를 바로 시작하면 **방향이 둘인 증상**이
     생긴다(2026-12-02 양쪽에서 확인):
     - **옛 것이 남는 쪽** — TU_04 → TU_05에서 홈 UI 위에 러닝 안내선(흰 점선)이 한 프레임.
     - **새 것이 늦는 쪽** — TU_06 → TU_07에서 상단이 0%로 바뀐 프레임에 **지도 오버레이가 비어** 있다.
     **기다리기 하나로 양쪽을 다 덮는다.** 기다리는 동안 화면은 바닥 밝기(`stageFadeFloor`)로
     어두워져 있어서, 그 사이에 옛 것이 사라지고 새 것이 올라오는 것이 눈에 띄지 않는다.
     한때 "어두운 지점에서 선 소스를 비우기"도 같이 넣었는데 **뺐다**(2026-12-02) — 떠나는 무대의
     `onDisappear`가 이미 같은 갱신에서 치우므로 **한 갱신 더 일찍 비는 것뿐**이고, 그만큼 "지도가
     빈" 구간만 넓어진다(Android도 같은 이유로 넣지 않았다).

     ⚠ **프레임을 세는 게 아니라 시간을 기다린다.** 사슬이 `상태 변경 → SwiftUI 갱신 →
     onAppear/onDisappear → @Published → 다시 갱신 → updateUIView → MapLibre가 소스를 받아 자기
     렌더 루프에서 그리기`인데, **마지막 칸이 SwiftUI 바깥**이라 "한 프레임 양보"(`Task.yield()`나
     메인 루프 한 바퀴)로는 보장되지 않는다. 그래서 짧은 시간으로 덮는다.

     **50ms로 맞췄다**(2026-12-02 Android 실측). 근거: 지연 경로가 **재구성 → 효과 → 렌더**로 세
     박자라 3프레임이고, 전환을 10배로 늘려 본 조건(대기 비중이 1/10로 쪼그라드는, 프레임 대기에
     가장 불리한 조건)에서도 세 전환이 다 깨끗했다. 전환 한쪽(150ms)에 비해 작아 전체 길이 체감은
     거의 그대로다.

     ⚠ **모자라면 이렇게 보인다** — 옛 선이 사라지지 않는 게 아니라 **밝아지는 초반에 잠깐 비친다**
     (Android 주석과 같은 서술). 그때 늘릴 값이 이것이다.

     **왜 프레임을 세지 않고 시간으로 두는가**: `MLNMapView`도 Android MapView처럼 디스플레이
     링크(vsync)로 그리므로 "3프레임 세기"가 원리상 가능하고, 주사율이 낮은 기기에서는 그쪽이 더
     안전하다. 그래도 시간으로 둔 이유 셋 —
     1. iOS에는 **30Hz로 떨어지는 기기가 없다**(ProMotion이 10~120Hz를 오가지만 그건 **멈춰 있을 때**고,
        전환 중에는 애니메이션이 돌아 60Hz 이상이다). 그러면 50ms는 항상 3프레임 이상이다.
     2. 대기가 **어두운 구간 안**이라 과하게 기다려도 보이는 비용이 없다(120Hz에서 6프레임이어도
        사람 눈에는 전환 한 박자다).
     3. 이 저장소에 `CADisplayLink`를 쓴 선례가 없고 Swift는 CI에서만 컴파일된다 — 프레임 세기를
        직접 만들면 검증 못 한 코드가 전환 경로에 들어간다.
     ⚠ 저주사율 기기가 생기거나 이 대기가 모자라는 보고가 오면 **프레임 세기로 바꾸는 게 맞다.**
     */
    static let stageSwapSettle: Duration = .milliseconds(50)

    /**
     단계가 뜨고 **기본 화면만** 보여 주는 시간 — 딤도 말풍선도 링도 없이 무대 100%다.

     "무대를 먼저 눈에 담고, 그다음 안내가 올라온다"는 리듬이다(2026-12-01 사용자 결정). 전에는
     말풍선·링만 100ms 늦게 붙였는데 **딤이 처음부터 깔려 있어** 기본 화면을 볼 틈이 없었다.
     */
    static let plainStageHold: TimeInterval = 0.8

    /// 그 뒤 **딤·말풍선·링이 함께** 올라오는 시간. 셋을 같은 타이밍으로 묶는다 — 딤만 먼저 깔리면
    /// 무엇을 가리키는지 모르는 어두운 화면이 생긴다.
    static let focusDissolve: TimeInterval = 0.3

    /// 한 무대 안에서 말풍선 문구가 갈릴 때(TU_04 ① → ②) — 글자만 툭 바뀌면 튄다.
    static let bubbleSwapFade: TimeInterval = 0.15
}

/// 딤·말풍선·링이 올라온 정도(0 → 1) — `TutorialScreen`이 단계마다 0에서 올린다.
///
/// 환경값으로 흘려보낸다. 읽는 쪽이 셋(스크림·링·말풍선을 쥔 `TutorialSpotlight`,
/// `TutorialRunningStage`의 말풍선, `TutorialFinishStage`의 마무리 카드)인데 **무대 일곱의
/// 초기화 인자를 전부 늘리는 것보다** 환경을 타는 쪽이 짧다. 기본값이 1이라 프리뷰는 그대로 보인다.
private struct TutorialFocusOpacityKey: EnvironmentKey {
    static let defaultValue: Double = 1
}

extension EnvironmentValues {
    var tutorialFocusOpacity: Double {
        get { self[TutorialFocusOpacityKey.self] }
        set { self[TutorialFocusOpacityKey.self] = newValue }
    }
}

/// 튜토리얼이 쓰는 값 중 **앱 토큰과 다른 것**들.
enum TutorialStyle {

    /**
     강조할 때 화면을 덮는 어둠 — **40%**다.

     ⚠ **`colors.bg.scrim`(60%)을 쓰면 안 된다.** 시안의 레이어 **이름이 `bg/scrim`이라 헷갈리는데
     값은 `rgba(14,14,14,0.4)`**다(TU_01 `3072:34470`에서 확인). TU_03의 `map/dim`도 40%라
     튜토리얼은 전부 40%로 본다. 토큰을 그대로 쓰면 지도가 필요 이상으로 어두워져, 강조 대상만
     밝게 떠오르는 대비가 약해진다.

     색은 같은 `#0E0E0E`라 농도만 다르다.
     */
    static let scrim = Color(red: 14.0 / 255, green: 14.0 / 255, blue: 14.0 / 255, opacity: 0.4)

    /**
     말풍선 꼬리 끝과 가리키는 대상 사이의 틈 — **시안 18 = 꼬리 9 + 틈 9**다.

     `TutorialSpotlight`(잰 사각형을 가리키는 단계)와 `TutorialRunningStage`(지도 위 마커를
     가리키는 단계)가 같은 값을 써야 해서 여기 둔다 — 둘이 따로 들고 있으면 조용히 갈린다.
     */
    static let bubbleTailGap: CGFloat = 9
}

/**
 한 단계 안에서 컷이 자동 재생되는 자리(`Running`·`ExploreRate`)의 타이밍 — Android와 같은 값이다.

 **시안에 있는 시간 값은 시작 대기 600ms 하나뿐이다.** 단계 간격 800ms는 Android가 정했다 —
 말풍선을 읽는 동안 끝나면서 숫자가 튀지 않는 선이다. 탐험률 네 단계면 0.6 + 0.8x4 ≈ 3.8초다.
 */
enum TutorialTiming {
    /// 화면이 뜨고 재생을 시작하기까지.
    static let startDelay: Duration = .milliseconds(600)
    /**
     컷 하나가 머무는 시간 — 탐험률(`ExploreRate`, TU_06) 네 단계용. **600ms**다(2026-12-02
     Android 실기 판정, 800에서 줄임 — 사용자가 "조금 빠르게"를 요청했다).

     근거: 네 단계가 **2.4초**에 끝나고, 0.6초 간격 연속 캡처에서 `4% → 17% → 52%`가 **각각 다른
     프레임**에 잡혔다 — 숫자가 한 번씩 또렷이 멈췄다 바뀐다. 더 줄이면 읽히기 전에 지나가고,
     800은 두 번 보는 사람이 기다린다.

     TU_06 전체는 `시작 대기 0.6 + 재생 2.4 + 끝 그림 0.8` = **3.8초**다.
     */
    static let stepInterval: Duration = .milliseconds(600)

    /**
     러닝(`Running`) 경로가 자라는 연출 — **시안 8컷은 키프레임이지 재생 단위가 아니다.**

     선이 자라는 건 연속 동작이라 여덟 번(또는 마흔 번)에 나눠 그리면 뚝뚝 끊겨 보인다. 그래서
     단계로 쪼개지 않고 **매 프레임 다시 그린다** — 경과 시간을 [runTotal]로 나눈 진행도로 거리를
     구하고, 그 거리까지의 선·마커·카메라를 한꺼번에 갱신한다.

     처음엔 40단계 x 100ms로 쪼갰는데 **초당 10번은 눈에 끊겨 보였다**(2026-12-01 Android 실기 측정
     → 양쪽 같이 바꿨다). 139점짜리 한 줄이라 매 프레임 GeoJSON을 다시 먹여도 버틴다 — 간격을
     늘려 아끼는 것보다 끊김이 더 비싸다.

     거리를 **프레임 수로 세지 않고 시계로 재는** 이유: 한 프레임이 늦으면 그만큼 연출이 길어지는
     대신, 시계로 재면 늦은 프레임을 건너뛰고 4초를 지킨다.
     */
    static let runTotal: Duration = .milliseconds(4000)

    /// 선·마커·카메라를 다시 그리는 간격 — 60Hz 한 프레임이다. 화면 주사율이 더 높아도 이보다
    /// 자주 그릴 이유는 없다(지도 카메라가 그만큼 못 따라온다).
    static let runFrameInterval: Duration = .milliseconds(16)

    /**
     말풍선 문구가 ① → ②로 바뀌는 **진행도**(0~1).

     시안 8컷에 문구가 **둘뿐이고**(1컷 / 2~8컷) 2컷에서 한 번 바뀐다 — 시안의 말풍선 인스턴스
     폭이 1컷만 218이고 2~8컷이 전부 154로 같아서 확인했다. 그 2컷이 8분의 1 지점이다.
     */
    static let runBubbleSwitchProgress: Double = 1.0 / 8.0

    /*
     TU_04에는 **시작 대기가 없다** — 대신 **탭을 기다린다**(2026-12-01 사용자 결정).

     처음엔 2초 자동 대기(`runStartHold`)를 뒀는데, 말풍선 ①이 "화면을 터치해"라고 **요구하는**
     문구인데 안 눌러도 흘러가는 게 어긋났다. 지금은 ①을 띄운 채로 멈춰 있고 첫 탭이 성장을
     시작한다(`TutorialPlayback.awaitingTap`). [startDelay]는 TU_06 몫으로 남는다 — 그쪽 시안은
     시작 대기 0.6초를 적어 뒀고 말풍선이 터치를 요구하지 않는다.
     */

    /**
     TU_04가 실제로 달리는 거리 — 코스 5.1km 전부가 아니라 **앞 500m**다.

     4초에 5.1km를 지나가면 한 걸음에 반 화면씩 튄다. 하단 수치가 `0.00km / 0%`로 고정인 것과도
     맞는다 — 이 단계가 가르치는 건 "달리면 금색으로 칠해진다" 하나다.

     ⚠ **앱의 러닝 줌(`MapConfig.RECORDING_ZOOM`, 16.5)을 전제로 고른 값이다** — 그 줌에서 500m가
     화면에 꽉 찬다. 더 넓은 줌으로 보면 같은 500m가 작아져 연출이 약해진다. TU_04가 그 줌으로
     꽂는 이유는 `TutorialRunningStage`에 적어 뒀다.
     */
    static let runPreviewMeters: Double = 500

    /**
     재생이 끝난 뒤 **끝 그림을 보여 주는 시간** — 그 뒤 자동으로 다음 단계로 간다
     (`TutorialScreen.finishPlayback`, 2026-12-02 사용자 요청).

     **800ms로 확정됐다**(2026-12-02 Android 실기 판정 — 임시로 쓰던 값과 같은 값이 나왔다).
     근거도 같다: 단계가 뜬 뒤 **설명이 붙기 전 화면을 먼저 보는 시간**([TutorialTransition.plainStageHold],
     Android `STAGE_BARE_MILLIS`)과 **같은 성격의 시간**이라 같은 값으로 맞췄다.

     뒤에 전환 300ms가 붙으므로 **실제로 머무는 건 1.1초**다. 실기에서 재생 종료 지점을 찍어 보니
     TU_04의 다 자란 경로와 말풍선 ②가 그대로 서 있다.

     TU_06은 이 시간이 **네 단계 재생 뒤**에 붙는다 — 전체 `0.6 + 2.4 + 0.8` = 3.8초다([stepInterval]).
     */
    static let playbackFinishHold: Duration = .milliseconds(800)
}

/*
 탐험률 연출 — **단계 전환(불연속)으로 간다. 크로스페이드가 아니다.**

 시안에 `--stage-N/map-current-opacity` / `map-next-opacity` 변수가 있어 두 장을 겹쳐 흐리게
 넘기는 연출로 읽히지만, **지금은 양쪽 다 단계 전환으로 맞춘다**(2026-12-01 결정).

 근거: **아무도 기기에서 이 장면을 본 적이 없다.** 네 단계를 0.8초 간격으로 넘길 때 끊겨 보일지는
 추측이고, 안 보일 수도 있는 문제에 소스·레이어를 두 세트 드는 건 선행 투자다. 데이터 쪽
 (`TutorialExploreRates.stages`)은 **이미 크로스페이드를 지원한다** — `stages[i]`와 `stages[i+1]`을
 같이 쥘 수 있으므로, 기기에서 튀어 보이면 그때 소스를 하나 더 얹고 `fillOpacity`만 교차시키면
 된다. **지금 안 한다고 길이 막히지 않는다.**
 */

/**
 튜토리얼 무대에서 **하단 UI를 시안만큼 위로 올리는** 양.

 앱에는 "튜토리얼 건너뛰기"가 없어서 탭바·패널이 화면 바닥에 붙는다. 튜토리얼은 그 아래 한 줄이
 더 있어서, 그대로 두면 **건너뛰기 글자가 탭바·패널에 겹친다.** 시안이 각 화면에서 하단 UI를
 올려 둔 만큼 그대로 쓴다(360x800, 내비바 24 기준).

 **두 값이 다른 건 디자이너가 손으로 놓아서**로 보인다. 하나로 통일하면 시안과 어긋나므로
 **화면별 값을 그대로** 둔다(Android도 같다).
 */
enum TutorialBottomLift {
    /// 홈 탭바(TU_01·05·06·07).
    static let home: CGFloat = 40
    /// 코스 만들기 패널(TU_02).
    static let makeCoursePanel: CGFloat = 54

    /**
     TU_03 코스 카드 줄·TU_04 러닝 패널 — **시안이 이 두 화면의 값은 따로 적어 두지 않았다.**

     둘 다 코스 만들기 패널과 같은 "화면 아래에 붙는 패널"이라 그 값을 그대로 쓴다. 지어내지
     않으려고 이미 시안에서 읽은 값을 가리키는 쪽을 택했다 — 홈 40 ↔ 패널 54가 손으로 놓은
     값이었으니, 이 두 화면의 시안 수치가 확인되면 각각으로 갈라 둔다.
     */
    static let bottomPanel: CGFloat = makeCoursePanel
}
