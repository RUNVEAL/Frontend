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
struct ShareSheet: UIViewControllerRepresentable {
    let items: [Any]

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }

    /// 바꿀 게 없다 — 띄울 때 정해진 항목이 전부고, 떠 있는 동안 갈리지 않는다.
    func updateUIViewController(_ controller: UIActivityViewController, context: Context) {}
}
