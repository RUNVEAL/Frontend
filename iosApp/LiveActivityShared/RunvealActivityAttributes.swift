import ActivityKit
import Foundation

/**
 러닝 실시간 현황(Live Activity)이 주고받는 값 — **앱 타깃과 위젯 extension 타깃이 같이 쓴다.**

 그래서 이 파일만 `iosApp/LiveActivityShared/`에 따로 있다. ActivityKit은 잠금화면 위젯과 앱을
 **`ActivityAttributes` 타입 이름**으로 짝지으므로, 두 타깃이 **같은 타입 하나**를 봐야 한다
 (각자 같은 이름으로 따로 선언하면 모듈이 달라 짝이 안 맞는다). 그 폴더가 왜 따로 있는지는
 `iosApp/LiveActivity/README.md`에 적어 뒀다.

 ⚠ **위젯은 앱과 다른 프로세스다.** Kotlin `object`(`RunvealRecorder`·`MetaHolder` 등)를 같이 볼 수
 없고, 디자인시스템(`RunvealTheme`)·생성 에셋·Pretendard 등록도 앱 타깃 것이라 넘어가지 않는다.
 **화면에 필요한 건 전부 [ContentState]에 담아 보낸다** — 그래서 extension은 sharedLogic을 링크하지
 않고 App Group도 쓰지 않는다.
 */
struct RunvealActivityAttributes: ActivityAttributes {

    /**
     한 번 정해지면 안 바뀌는 값.

     `courseRun`은 1차에서 **쓰지 않는다** — 2차에 회전 안내를 붙일 때 "코스 러닝일 때만 안내"를
     가르는 자리라 미리 넣어 둔다(설계서 FR-4). 자유 러닝이면 false다.
     */
    let courseRun: Bool

    /// 매 갱신마다 바뀌는 값.
    struct ContentState: Codable, Hashable {
        /// 이미 포맷된 거리 — 예 `"3.4"`(km 단위는 뷰가 붙인다).
        ///
        /// **숫자가 아니라 문자열로 보낸다.** 포맷 공식(`RunFormat`)이 앱 타깃에 있어 위젯이 쓸 수 없고,
        /// 같은 값을 두 군데서 포맷하면 **앱과 잠금화면의 숫자가 달라질 수 있다** — 이 저장소가 전에
        /// 페이스에서 겪은 문제다("결과에서 6'05″로 보이는 페이스가 목록에서 다르면 안 된다").
        let distanceText: String

        /// 이미 포맷된 평균 페이스 — 예 `"6'05\""`.
        let paceText: String

        /// 경과 시간을 위젯이 어떻게 그릴지. [RunvealActivityTimer] 참고.
        let timer: RunvealActivityTimer

        /**
         잠금화면 **우측 상단** 한 자리에 들어가는 값. 없으면 그 자리는 비운다.

         ⚠ **시안에서 상태 문구와 회전 안내가 같은 자리를 쓴다.** 1차는 `.paused` 하나뿐이지만,
         2차에 `.turn(...)`을 더하면 **이 enum에 case만 추가**하면 되고 레이아웃은 안 건드린다 —
         "일시정지 중"을 레이아웃에 박아 두면 2차에 갈아엎게 되어 이렇게 뺐다.
         */
        let accessory: RunvealActivityAccessory?
    }
}

/**
 경과 시간을 그리는 방식 — **이게 갱신 횟수를 줄이는 핵심이다.**

 달리는 중에는 `Text(timerInterval:)`에 맡긴다. 위젯이 **업데이트 없이 스스로** 시간을 흘려서
 `Activity.update`를 초마다 보낼 필요가 없다. 그래서 실제 갱신은 **거리·페이스가 의미 있게 바뀔 때만**
 하면 된다.

 일시정지하면 시간이 멈춰야 하므로 `timerInterval`을 쓸 수 없다 — 그때만 **고정 문자열**로 바꾼다
 (멈출 때 1회, 재개할 때 1회 갱신).
 */
enum RunvealActivityTimer: Codable, Hashable {
    /**
     이 시각부터 흐른 시간을 위젯이 센다.

     ⚠ **러닝을 시작한 시각이 아니라 "지금 − 경과 시간"이다.** 일시정지로 멈춰 있던 만큼을 빼야
     화면의 숫자와 맞는다 — 시작 시각을 그대로 주면 멈춰 있던 시간까지 세어 버린다.
     */
    case running(since: Date)

    /// 멈춘 동안 보여 줄 고정 문구 — 예 `"00:12:34"`.
    case paused(elapsedText: String)
}

/// 잠금화면 우측 상단 한 자리. 1차는 일시정지뿐이고, 2차에 회전 안내가 같은 자리에 온다.
enum RunvealActivityAccessory: Codable, Hashable {
    case paused
}
