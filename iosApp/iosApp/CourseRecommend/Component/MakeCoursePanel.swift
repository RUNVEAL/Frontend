import SwiftUI

/// 홈 하단에 뜨는 코스 만들기 패널 — 출발/도착 설정, 거리·조건 칩, 경로 추천 받기 버튼.
struct MakeCoursePanel: View {
    let startLocation: String
    let endLocation: String
    let distanceLabel: String
    let avoidVisitedPreferred: Bool
    var endLocationIsDefault = true
    var selectedFilterCount = 0
    var recommendEnabled = true
    let onStartLocationClick: () -> Void
    let onEndLocationClick: () -> Void
    let onDistanceClick: () -> Void
    let onAvoidVisitedPreferredChange: (Bool) -> Void
    let onFilterClick: () -> Void
    let onRecommendClick: () -> Void
    /// 주면 패널 우측 상단 바로 위에 "내 위치" 아이콘 버튼이 떠 있는 형태로 추가된다(Android와 같다).
    /// 기본값이 있는 프로퍼티는 **맨 뒤**에 둔다 — memberwise init 인자 순서가 선언 순서라서다.
    var onMyLocationClick: (() -> Void)?
    /// "경로 추천 받기" 버튼 **뒤에** 깔 뷰 — 튜토리얼이 그 버튼의 화면 위 위치를 재는 데만 쓴다
    /// (Android `MakeCoursePanel`의 `recommendModifier`에 해당한다).
    ///
    /// `.background`라 버튼의 눌림·히트 테스트에 끼어들지 않고, 기본이 nil이라 코스 만들기 화면
    /// 동작은 그대로다. 재는 쪽이 버튼의 사각형을 알려면 **패널 안에서** 재야 한다 — 바깥에서는
    /// 버튼이 패널 안 어디에 서는지 알 수 없다.
    var recommendBackground: AnyView?

    var body: some View {
        let colors = RunvealTheme.colors
        // **간격을 묶음마다 따로 준다**(`spacing: 0` + 각자 `padding(.top:)`). 공통 spacing으로 두면
        // 도착 Row와 칩 사이가 **32**가 된다 — `RouteSettingRow`가 자기 아래위로 이미 16을 쓰는데
        // 거기에 스택 간격 16이 더해져서다. 보이는 간격을 16으로 맞추려면 그 한 자리만 0이어야 한다.
        VStack(spacing: 0) {
            VStack(spacing: 0) {
                RouteSettingRow(
                    // **금색으로 채운 원.** tint를 주지 않아 SVG의 색(`#F2E096`)이 그대로 쓰인다 —
                    // 그 값(`gold200`)을 가진 **의미가 맞는 시맨틱 토큰이 없다.** 쓸 수 있는 건
                    // `accent.glow`("빛 번짐 색")와 지도용 둘뿐이고, `accent.default`는 `gold100`으로
                    // 값이 다르다. 의미가 다른 토큰에 매달면 그쪽을 조정할 때 이 점이 따라 움직인다.
                    icon: RunvealIcons.dot,
                    iconTint: nil,
                    label: CourseRecommendStrings.startLabel,
                    location: startLocation,
                    locationColor: colors.text.primary,
                    onClick: onStartLocationClick
                )
                Rectangle()
                    .fill(colors.border.default)
                    .frame(height: 1)
                    // **점 아래로는 깔지 않는다**(사양) — 왼쪽 끝을 "출발"/"도착" 글자 시작점에
                    // 맞춘다. 오른쪽은 그대로 끝까지다.
                    .padding(.leading, routeRowDividerInset)
                RouteSettingRow(
                    // **테두리만 있는 원.** 값이 `icon.primary`와 정확히 같으니(둘 다 `neutral50`)
                    // 토큰을 건다 — 디자인이 아이콘 색을 조정하면 이쪽도 같이 따라간다.
                    icon: RunvealIcons.emptyDot,
                    iconTint: colors.icon.primary,
                    label: CourseRecommendStrings.endLabel,
                    location: endLocation,
                    locationColor: endLocationIsDefault ? colors.text.secondary : colors.text.primary,
                    onClick: onEndLocationClick
                )
            }
            // 10에 맞는 spacing 토큰이 없어 그대로 하드코딩(Android와 같다).
            .padding(.horizontal, 10)
            .frame(maxWidth: .infinity)

            HStack(spacing: RunvealSpacing.space8) {
                RunvealChipDropdown(label: distanceLabel, onClick: onDistanceClick)
                RunvealChipCondition(
                    checked: avoidVisitedPreferred,
                    label: CourseRecommendStrings.avoidVisitedPreferred,
                    onCheckedChange: onAvoidVisitedPreferredChange
                )
                RunvealChipCondition(
                    checked: selectedFilterCount > 0,
                    label: selectedFilterCount > 0 ? "\(selectedFilterCount)" : nil,
                    icon: .filter
                ) { _ in
                    onFilterClick()
                }
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 10)
            // 도착 Row가 자기 아래로 16을 쓰므로 여기엔 더하지 않는다 — 합쳐서 16이다.
            .frame(maxWidth: .infinity)

            RunvealButton(
                label: CourseRecommendStrings.recommendAction,
                style: .gold,
                size: .l,
                enabled: recommendEnabled,
                fillWidth: true,
                onClick: onRecommendClick
            )
            // **패딩보다 먼저** 건다 — 재는 쪽이 원하는 건 버튼의 사각형이지 그 위 여백까지가 아니다.
            .background { if let recommendBackground { recommendBackground } }
            // 칩 줄과 버튼 사이는 예전처럼 16 — 칩에는 Row 같은 내부 여백이 없다.
            .padding(.top, RunvealSpacing.space16)
        }
        .padding(.leading, 6)
        .padding(.top, RunvealSpacing.space16)
        .padding(.trailing, 6)
        .padding(.bottom, 6)
        .frame(maxWidth: .infinity)
        // 시안 `effect/glass` — 배경 블러 + `surface/default` + `border/default` 1pt.
        // **이 자리가 그 조합을 손으로 조립하고 있었다**(여기서만 `.ultraThinMaterial`을 직접 썼다).
        // `runvealGlass`가 같은 일을 하게 됐으니 거기로 모았다 — 자리마다 재질 단계가 흩어지면
        // 나중에 못 맞춘다.
        .runvealGlass(RunvealShapes.radius32)
        .clipShape(RunvealShapes.radius32)
        .overlay(alignment: .topTrailing) {
            if let onMyLocationClick {
                RunvealIconButton(
                    icon: RunvealIcons.locate,
                    accessibilityLabel: CourseRecommendStrings.myLocation,
                    onClick: onMyLocationClick
                )
                .offset(y: -(RunvealLayout.sizeIconButtonL + RunvealSpacing.space12))
            }
        }
    }
}

private struct RouteSettingRow: View {
    /// 라벨 앞에 붙는 점 — 출발은 채운 원, 도착은 테두리 원이다.
    let icon: RunvealIconSpec
    /// `nil`이면 아이콘 **원본 색**을 쓴다(`RunvealIcon`의 기본 동작).
    let iconTint: Color?
    let label: String
    let location: String
    let locationColor: Color
    let onClick: () -> Void

    var body: some View {
        let colors = RunvealTheme.colors
        return Button(action: onClick) {
            // 간격은 이 `HStack`의 `spacing: space8`이 그대로 맡는다 — 점과 라벨 사이 8을 따로
            // 줄 필요가 없다.
            HStack(spacing: RunvealSpacing.space8) {
                RunvealIcon(icon, tint: iconTint, size: routeRowDotSize)
                Text(label)
                    .runvealTextStyle(RunvealTheme.typography.bodyMRegular)
                    .foregroundStyle(colors.text.tertiary)
                    .lineLimit(1)
                Text(location)
                    .runvealTextStyle(RunvealTheme.typography.labelButton)
                    .foregroundStyle(locationColor)
                    .lineLimit(1)
                    .truncationMode(.tail)
                    .frame(maxWidth: .infinity, alignment: .leading)
                // 흰색 — 이 팔레트에 순백(#FFFFFF)은 없고 `icon.primary`(#F4EEEA)가 "기본 아이콘"
                // 자리의 흰색이다. 보조색(`tertiary`)이던 걸 올려 출발·도착을 누를 수 있다는 걸
                // 더 또렷하게 한다.
                RunvealIcon(RunvealIcons.chevron, tint: colors.icon.primary, size: 16)
            }
            .padding(.horizontal, RunvealSpacing.space4)
            .padding(.vertical, RunvealSpacing.space16)
            .frame(maxWidth: .infinity)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

/// 출발·도착 줄 앞에 붙는 점의 크기 — **8pt**.
///
/// 원본 SVG는 8x8이었는데 iOS 생성기가 viewBox를 읽지 않고 24를 가정해서(`RunvealIconSpec.viewBox`)
/// 24x24로 정규화해 뒀다 — 그래서 크기를 쓰는 쪽에서 준다. 정규화 수치가 정확히 8로 떨어진다:
/// 채운 원은 r12 → r4(지름 8), 테두리 원은 r10.5 → r3.5에 선 1pt가 붙어 외경 8이다.
///
/// **타입 안이 아니라 파일 수준에 둔다** — 구분선 들여쓰기([routeRowDividerInset])가 이 값을 써야
/// 하는데, `private static`은 같은 파일의 **다른 타입**에서 볼 수 없다.
private let routeRowDotSize: CGFloat = 8

/// 출발·도착 사이 구분선의 왼쪽 들여쓰기 — **"출발"/"도착" 글자 시작점**에 맞춘다.
///
/// 구분선은 두 줄의 **형제**라 왼쪽 변이 줄의 왼쪽 변과 같다. 줄 안에서 라벨 글자까지는
/// `줄 안쪽 가로 패딩(4) + 점(8) + 점↔라벨 간격(8)` = **20**이다.
///
/// **숫자를 박지 않고 그 셋에서 계산한다** — 점 크기나 간격 토큰이 바뀌면 선도 따라가야 하는데,
/// 20을 박아 두면 그때 조용히 어긋난다.
private let routeRowDividerInset = RunvealSpacing.space4 + routeRowDotSize + RunvealSpacing.space8

/// 출발/도착 위치 선택 모드일 때 지도 위에 뜨는 하단 시트 — 선택한 지점 정보 + 확정 버튼.
///
/// [onMyLocationClick]을 주면 시트 우측 상단 바로 위에 "내 위치" 아이콘 버튼이 떠 있는 형태로
/// 추가된다(Android와 같은 자리 — 시트는 좌우 여백 없이 가장자리에 붙으므로 화면 여백만큼 띄운다).
struct LocationConfirmPanel: View {
    let placeName: String
    /// 현재 위치에서 고른 자리까지의 거리("0.3km"). 아직 못 재면 "-km"가 온다.
    let distanceLabel: String
    let confirmLabel: String
    let onConfirmClick: () -> Void
    var onMyLocationClick: (() -> Void)?

    var body: some View {
        sheet.overlay(alignment: .topTrailing) {
            if let onMyLocationClick {
                RunvealIconButton(
                    icon: RunvealIcons.locate,
                    accessibilityLabel: CourseRecommendStrings.myLocation,
                    onClick: onMyLocationClick
                )
                .padding(.trailing, RunvealLayout.marginScreen)
                .offset(y: -(RunvealLayout.sizeIconButtonL + RunvealSpacing.space12))
            }
        }
    }

    private var sheet: some View {
        RunvealBottomSheet(
            header: {
                RunvealBottomSheetHeader(type: .title, title: placeName, subtitle: distanceLabel)
            },
            content: {
                EmptyView()
            },
            footer: {
                RunvealButtonGroup {
                    RunvealButtonGroupSingle(label: confirmLabel, onClick: onConfirmClick)
                }
            }
        )
    }
}

/// 지도 위에 뜨는 짧은 안내 배너 (출발/도착 선택 중 "지도를 탭해 … 선택하세요" 등).
struct MapHintBanner: View {
    let message: String

    var body: some View {
        let colors = RunvealTheme.colors
        Text(message)
            .runvealTextStyle(RunvealTheme.typography.bodyMRegular)
            .foregroundStyle(colors.text.primary)
            .multilineTextAlignment(.center)
            .padding(.horizontal, RunvealSpacing.space16)
            .padding(.vertical, RunvealSpacing.space12)
            .background(colors.bg.scrim, in: RunvealShapes.radius16)
            .overlay { RunvealShapes.radius16.stroke(colors.border.subtle, lineWidth: 1) }
    }
}
