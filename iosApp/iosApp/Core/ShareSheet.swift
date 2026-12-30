import SwiftUI
import UIKit

/// OS 기본 공유 시트(`UIActivityViewController`)를 SwiftUI에서 띄우는 얇은 래퍼.
///
/// **이 저장소의 첫 공유 시트다.** 기록 GPX 내보내기가 처음 쓰고, 나중에 코스 내보내기·기록 공유가
/// 같은 자리에 붙을 수 있게 화면에 묶이지 않은 모양으로 Core에 뒀다 — `.sheet`에 얹어서 쓴다.
///
/// 다만 **더 일반화하지는 않았다.** 지금 쓰는 데가 하나뿐이라 "어떤 공유에도 맞는" 모양이 무엇인지
/// 알 방법이 없다(제외할 액티비티 목록, 미리보기 썸네일, 완료 콜백 — 두 번째 호출부가 생길 때
/// 무엇이 필요한지 보고 넓혀라).
///
/// 넘기는 건 파일 URL이다. `Data`도 받지만 URL로 줘야 **파일 이름이 받는 쪽에 그대로 보인다** —
/// `Data`로 주면 받는 쪽이 임의의 이름을 붙인다.
///
/// **받는 앱의 범위를 여기서 고를 수 없다 — Android와 다르게 생겼다.** Android는 보내는 쪽이
/// MIME(`application/gpx+xml` 같은)으로 범위를 정하지만, iOS는 그 손잡이가 아예 없다: 시스템이
/// **파일 확장자로 UTI를 풀고**, 그걸 받을지는 **받는 앱이 각자** 판단한다. 그러니 Android 쪽 MIME을
/// 넓히거나 좁혀도 **여기 따라올 자리가 없다** — 대응되는 설정을 찾지 마라(2026-12-30에 그걸
/// 찾느라 시간을 썼다).
///
/// `Info.plist`에 UTI를 선언하는 것도 답이 아니다 — 그건 **우리가 받는 타입**을 말하는 선언이라
/// 공유 시트에 누가 뜨는지와 무관하다. 넣어 두면 "Android와 맞췄다"는 착각만 남는다.
///
/// 참고로 iOS에 `.gpx` 기본 UTI는 없다. 그 확장자를 선언한 앱(Strava 같은)이 깔려 있으면 그 UTI로,
/// 없으면 동적 UTI로 풀려 `public.data`에 속한다. 어느 쪽이든 AirDrop·"파일에 저장"·메일 첨부는
/// 뜨고, 이 기능의 목적(팀원 기기에서 원본 좌표를 꺼내는 것)에는 그걸로 충분하다.
struct ShareSheet: UIViewControllerRepresentable {
    let items: [Any]

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }

    /// 바꿀 게 없다 — 띄울 때 정해진 항목이 전부고, 떠 있는 동안 갈리지 않는다.
    func updateUIViewController(_ controller: UIActivityViewController, context: Context) {}
}
