import SharedLogic
import SwiftUI

/**
 sharedLogic `SplashMotionSpec`(두 플랫폼 공용 스플래시 모션 값)을 SwiftUI가 바로 쓰는 타입으로
 바꿔 주는 자리 — `RunvealMapConfig.swift`가 `MapConfig`를 감싸는 것과 같은 모양이다.

 **여기에 숫자를 적지 않는다.** 값은 전부 Kotlin 한 곳에서 오고, 이 파일은 단위만 바꾼다:
 ms `Int` → `TimeInterval`, dp `Float` → `CGFloat`, ARGB `Long` → `Color`, 베지어 넷 → `Animation`.
 Kotlin/Native가 `const val`을 **대문자 스네이크 그대로** 내보내므로, 그 이름에 기대는 코드가
 이 파일에만 모이게 하는 목적도 같다.

 **이 파일의 다리는 전부 실제로 건너 봤다 — 2026-12-21 `build-ios` 통과로 확인됨.** 상수 이름이
 대문자 스네이크로 읽히는 것, `minimumVisibleMs`가 **`getMinimumVisibleMs()`가 아니라 프로퍼티**로
 나오는 것, 정수 변환 경로, ARGB → `Color`(이 저장소에 선례가 없던 것), `Animation.timingCurve`의
 인자 5개 시그니처까지 전부. **다시 의심하지 않아도 된다.**
 */
enum SplashMotion {
    private static var spec: SplashMotionSpec { SplashMotionSpec.shared }

    // MARK: - 시간

    static var glowDelay: TimeInterval { seconds(spec.GLOW_DELAY_MS) }
    static var glowDuration: TimeInterval { seconds(spec.GLOW_DURATION_MS) }
    static var textDelay: TimeInterval { seconds(spec.TEXT_DELAY_MS) }
    static var textDuration: TimeInterval { seconds(spec.TEXT_DURATION_MS) }
    static var exitDuration: TimeInterval { seconds(spec.EXIT_DURATION_MS) }

    /// 숨쉬기 **편도** — Spec이 주는 건 왕복(1 → 0.8 → 1)이고, SwiftUI `autoreverses`가 돌아오는
    /// 쪽을 알아서 하므로 절반만 넘긴다.
    static var breathHalfCycle: TimeInterval { seconds(spec.BREATH_ROUND_TRIP_MS) / 2 }

    /// 들어오는 모션이 전부 끝나는 시각 — 스플래시 최소 노출. **Spec의 계산 프로퍼티**라 숫자가
    /// 아니라 식에서 나온다(1200 + 600 + 400).
    static var minimumVisible: Duration { .milliseconds(Int(spec.minimumVisibleMs)) }

    /// 모션 줄이기일 때 투명도에만 걸리는 시간.
    static var reducedMotionDuration: TimeInterval { seconds(spec.REDUCED_MOTION_DURATION_MS) }

    // MARK: - 그라디언트(번짐)

    static var glowAlphaFrom: Double { Double(spec.GLOW_ALPHA_FROM) }
    static var glowAlphaTo: Double { Double(spec.GLOW_ALPHA_TO) }
    static var glowScaleFrom: CGFloat { CGFloat(spec.GLOW_SCALE_FROM) }
    static var glowScaleTo: CGFloat { CGFloat(spec.GLOW_SCALE_TO) }

    /// 번짐이 시작하는 자리 — dp를 pt로 1:1로 본다(둘 다 논리 단위다).
    static var glowOffsetFrom: CGSize {
        CGSize(width: CGFloat(spec.GLOW_OFFSET_X_FROM_DP), height: CGFloat(spec.GLOW_OFFSET_Y_FROM_DP))
    }

    /// 크기 변환 기준점 (1, 0) = 우상단 — 빛이 들어오는 쪽을 고정한다.
    static var scaleAnchor: UnitPoint {
        UnitPoint(x: CGFloat(spec.SCALE_ORIGIN_X), y: CGFloat(spec.SCALE_ORIGIN_Y))
    }

    // MARK: - 그라디언트(숨쉬기)

    static var breathAlphaFrom: Double { Double(spec.BREATH_ALPHA_FROM) }
    static var breathAlphaTo: Double { Double(spec.BREATH_ALPHA_TO) }

    // MARK: - 문구

    static var textAlphaFrom: Double { Double(spec.TEXT_ALPHA_FROM) }
    static var textAlphaTo: Double { Double(spec.TEXT_ALPHA_TO) }
    static var textOffsetYFrom: CGFloat { CGFloat(spec.TEXT_OFFSET_Y_FROM_DP) }

    // MARK: - 색

    /**
     스플래시 배경 — **`bg.canvas`(#0E0E0E)가 아니라 #0B0B0B**다(Spec 주석에 근거가 있다).

     ⚠ **런치 스크린 colorset(`SplashBackground`)과 같은 값이어야 한다.** 그쪽은 `Info.plist`가
     가리키는 에셋이라 Spec을 읽을 수 없어서 **같은 색을 두 군데 적는 수밖에 없다**(Android도
     창 배경 때문에 `colors.xml`에 또 적는다). 한쪽만 고치면 런처 → 첫 프레임에서 색이 튄다.

     ⚠⚠ **이 색만은 아직 미확인이다 — 빌드로는 안 잡힌다.** 2026-12-21 `build-ios`가 통과했지만
     그건 plist 키와 colorset이 **문법적으로** 맞다는 뜻일 뿐, 런처가 실제로 그 색을 칠하는지는
     **실기에서 눈으로** 봐야 안다(런처 → 스플래시 경계에 단차가 없는지). 틀려도 컴파일은 통과한다.
     */
    static var backgroundColor: Color { color(spec.BACKGROUND_ARGB) }

    static var gradientStartColor: Color { color(spec.GRADIENT_START_ARGB) }

    /// ⚠ **`.clear`로 줄이지 마라.** `.clear`는 투명한 **검정**이라 중간색이 탁해진다 — 알파가 0이어도
    /// RGB가 보간에 섞인다(Spec `GRADIENT_END_ARGB` 주석 참고).
    static var gradientEndColor: Color { color(spec.GRADIENT_END_ARGB) }

    static var gradientStartPoint: UnitPoint {
        UnitPoint(x: CGFloat(spec.GRADIENT_START_X), y: CGFloat(spec.GRADIENT_START_Y))
    }

    static var gradientEndPoint: UnitPoint {
        UnitPoint(x: CGFloat(spec.GRADIENT_END_X), y: CGFloat(spec.GRADIENT_END_Y))
    }

    // MARK: - 이징

    /// 들어오는 모션 전부 — `cubic-bezier(0.33, 1, 0.68, 1)`.
    static func easeOutCubic(duration: TimeInterval) -> Animation {
        .timingCurve(
            Double(spec.EASE_OUT_CUBIC_X1),
            Double(spec.EASE_OUT_CUBIC_Y1),
            Double(spec.EASE_OUT_CUBIC_X2),
            Double(spec.EASE_OUT_CUBIC_Y2),
            duration: duration
        )
    }

    /// 나가는 모션과 숨쉬기 — `cubic-bezier(0.65, 0, 0.35, 1)`.
    static func easeInOut(duration: TimeInterval) -> Animation {
        .timingCurve(
            Double(spec.EASE_IN_OUT_X1),
            Double(spec.EASE_IN_OUT_Y1),
            Double(spec.EASE_IN_OUT_X2),
            Double(spec.EASE_IN_OUT_Y2),
            duration: duration
        )
    }

    // MARK: - 변환

    /// 정수를 일반으로 받는다 — Kotlin `Int`가 Swift에 `Int32`로 오는데, 쓰는 쪽이 그 폭에 묶이지
    /// 않게 `BinaryInteger`로 뒀다(2026-12-21 `build-ios` 통과로 이 경로가 확인됐다).
    private static func seconds<T: BinaryInteger>(_ milliseconds: T) -> TimeInterval {
        TimeInterval(milliseconds) / 1000
    }

    /// ARGB `Long` → `Color`. **알파가 먼저다**(`0xAARRGGBB`). sRGB로 읽는다 — Spec의 값이 시안에서
    /// 온 sRGB 16진수다.
    ///
    /// 이 변환은 **이 저장소에 선례가 없어서 여기서 처음 만들었다**(디자인시스템은 생성기가
    /// `Color(red:green:blue:opacity:)` 리터럴을 박아 준다). 2026-12-21 `build-ios` 통과로
    /// 확인됐으니 다음에 ARGB를 받을 일이 생기면 이걸 선례로 보면 된다.
    private static func color<T: BinaryInteger>(_ argb: T) -> Color {
        let value = Int64(argb)
        return Color(
            .sRGB,
            red: Double((value >> 16) & 0xFF) / 255,
            green: Double((value >> 8) & 0xFF) / 255,
            blue: Double(value & 0xFF) / 255,
            opacity: Double((value >> 24) & 0xFF) / 255
        )
    }
}
