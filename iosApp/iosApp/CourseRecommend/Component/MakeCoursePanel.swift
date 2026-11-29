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

    var body: some View {
        let colors = RunvealTheme.colors
        // **간격을 묶음마다 따로 준다**(`spacing: 0` + 각자 `padding(.top:)`). 공통 spacing으로 두면
        // 도착 Row와 칩 사이가 **32**가 된다 — `RouteSettingRow`가 자기 아래위로 이미 16을 쓰는데
        // 거기에 스택 간격 16이 더해져서다. 보이는 간격을 16으로 맞추려면 그 한 자리만 0이어야 한다.
        VStack(spacing: 0) {
            VStack(spacing: 0) {
                RouteSettingRow(
                    label: CourseRecommendStrings.startLabel,
                    location: startLocation,
                    locationColor: colors.text.primary,
                    onClick: onStartLocationClick
                )
                Rectangle()
                    .fill(colors.border.default)
                    .frame(height: 1)
                RouteSettingRow(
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
            // 칩 줄과 버튼 사이는 예전처럼 16 — 칩에는 Row 같은 내부 여백이 없다.
            .padding(.top, RunvealSpacing.space16)
        }
        .padding(.leading, 6)
        .padding(.top, RunvealSpacing.space16)
        .padding(.trailing, 6)
        .padding(.bottom, 6)
        .frame(maxWidth: .infinity)
        .background(colors.surface.default, in: RunvealShapes.radius32)
        // **뒤 지도를 흐리게 한다**("블러 20").
        //
        // iOS에는 **배경 블러에 수치 반지름을 주는 수단이 없다** — `.blur(radius:)`는 자기 내용만
        // 흐리게 하고(Android `Modifier.blur`와 같은 한계) 뒤를 흐리게 하는 건 `Material` 다섯 단계
        // 뿐이다. 그래서 "20"을 재질 단계로 읽었다.
        //
        // **가장 얇은 단계를 쓴다**: 어둡게 하는 몫은 위의 `surface.default`(이미 50% 반투명)가 이미
        // 하고 있어서, 두꺼운 재질을 겹치면 블러가 아니라 불투명도가 올라가 지도가 안 보인다. 여기서
        // 더해야 하는 건 **흐림뿐**이다. 더 서리 낀 느낌이 필요하면 `.thinMaterial`·`.regularMaterial`
        // 로 한 단계만 올리면 된다.
        .background(.ultraThinMaterial, in: RunvealShapes.radius32)
        .overlay { RunvealShapes.radius32.stroke(colors.border.default, lineWidth: 1) }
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
    let label: String
    let location: String
    let locationColor: Color
    let onClick: () -> Void

    var body: some View {
        let colors = RunvealTheme.colors
        return Button(action: onClick) {
            HStack(spacing: RunvealSpacing.space8) {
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
