package com.sloth.runveal.courserecommend.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import com.sloth.runveal.designsystem.component.button.RunvealButtonGroup
import com.sloth.runveal.designsystem.component.button.RunvealButtonGroupSingle
import com.sloth.runveal.designsystem.component.input.RunvealChipOption
import com.sloth.runveal.designsystem.component.input.RunvealToggleSwitch
import com.sloth.runveal.designsystem.component.input.RunvealWheelPicker
import com.sloth.runveal.designsystem.component.overlay.RunvealBottomSheet
import com.sloth.runveal.designsystem.component.overlay.RunvealBottomSheetHeader
import com.sloth.runveal.designsystem.component.overlay.RunvealBottomSheetHeaderType
import com.sloth.runveal.designsystem.theme.RunvealTheme

/** 코스 조건 설정 바텀시트 — 거리(프리셋 + 직접입력 휠), 안 가본 길 우선, 러닝 필터. */
@Composable
fun FilterBottomSheet(
    distanceOptions: List<String>,
    selectedDistance: String,
    onDistanceSelect: (String) -> Unit,
    isCustomDistanceSelected: Boolean,
    customDistanceValues: List<String>,
    customDistanceIndex: Int,
    onCustomDistanceChipClick: () -> Unit,
    onCustomDistanceIndexChange: (Int) -> Unit,
    avoidVisitedPreferred: Boolean,
    onAvoidVisitedPreferredChange: (Boolean) -> Unit,
    filterOptions: List<String>,
    selectedFilters: Set<String>,
    onFilterToggle: (String) -> Unit,
    onBack: () -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RunvealTheme.colors

    RunvealBottomSheet(
        modifier = modifier,
        header = {
            RunvealBottomSheetHeader(
                type = RunvealBottomSheetHeaderType.Toolbar,
                title = "코스 조건 설정하기",
                showBack = true,
                onBackClick = onBack,
                actionLabel = "초기화",
                onActionClick = onReset,
            )
        },
        footer = {
            RunvealButtonGroup(
                // 버튼만 OS BottomNav inset만큼 띄운다 — 시트 배경은 그 뒤까지 채운다(호출부에서
                // contentWindowInsets를 끈다).
                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)),
            ) {
                RunvealButtonGroupSingle(label = "코스 조건 적용하기", onClick = onApply)
            }
        },
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space24),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(chipLabelGap),
                ) {
                    Text("원하는 거리", style = sectionLabelStyle, color = colors.text.primary)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space8),
                        verticalArrangement = Arrangement.spacedBy(chipRowGap),
                    ) {
                        distanceOptions.forEach { option ->
                            RunvealChipOption(
                                label = option,
                                selected = !isCustomDistanceSelected && option == selectedDistance,
                                onClick = { onDistanceSelect(option) },
                            )
                        }
                        RunvealChipOption(
                            label = if (isCustomDistanceSelected) "${customDistanceValues[customDistanceIndex]}km" else "직접입력",
                            selected = isCustomDistanceSelected,
                            onClick = onCustomDistanceChipClick,
                        )
                    }
                    if (isCustomDistanceSelected) {
                        RunvealWheelPicker(
                            values = customDistanceValues,
                            selectedIndex = customDistanceIndex,
                            onSelectedIndexChange = onCustomDistanceIndexChange,
                            unit = "km",
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space20),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space4),
                    ) {
                        Text("안 가본 길 우선 추천", style = RunvealTheme.typography.bodyLSemibold, color = colors.text.primary)
                        Text("안 가본 길을 우선으로 추천해요", style = RunvealTheme.typography.captionMRegular, color = colors.text.secondary)
                    }
                    RunvealToggleSwitch(checked = avoidVisitedPreferred, onCheckedChange = onAvoidVisitedPreferredChange)
                }

                FilterSection(title = "러닝 필터") {
                    filterOptions.forEach { option ->
                        RunvealChipOption(
                            label = option,
                            selected = option in selectedFilters,
                            onClick = { onFilterToggle(option) },
                        )
                    }
                }
            }
        },
    )
}

/**
 * [RunvealChipOption]이 알약 위아래로 두르는 **투명 여백** 한 쪽 두께.
 *
 * 칩은 보이는 알약이 32(`sizeChipHeight`)인데 터치 영역을 48(`sizeTouchTargetMin`)로 보장하려고
 * 그 알약을 더 큰 Box로 감싼다. 그래서 위아래로 각각 이만큼이 눈에 안 보이는 여백이고, 그 위에
 * 간격을 주면 **보이는 간격이 그만큼 더 벌어진다.**
 *
 * **토큰을 읽어 계산한다** — 8을 박아 두면 터치 영역이나 칩 높이 토큰이 바뀔 때 조용히 틀어진다.
 */
private val chipTouchInset: Dp
    @Composable
    get() = (RunvealTheme.layout.sizeTouchTargetMin - RunvealTheme.layout.sizeChipHeight) / 2

/**
 * 칩이 여러 줄로 놓일 때 줄 사이 **보이는** 간격을 8로 맞추는 세로 간격 — **값이 음수다.**
 *
 * 위아래 두 칩의 투명 여백([chipTouchInset])이 마주 보므로 `spacedBy(8)`이면 보이는 간격이
 * 8 + 8 + 8 = **24**가 된다. 그 두 겹만큼 당겨서 8로 되돌린다(= 8 - 8 * 2 = -8).
 *
 * **칩 컴포넌트를 고치지 않는 이유**: 공용이라 칩을 쓰는 다른 자리까지 번진다. 알약 높이를 그대로
 * 넘겨 터치 영역을 없애는 길도 쓰지 않았다 — 보이는 간격은 맞지만 터치 영역이 48에서 32로 줄어
 * 누르기 어려워진다.
 *
 * 줄 간격이 48보다 좁아지므로 이웃한 줄의 **터치 영역이 8만큼 겹친다.** 겹친 띠는 아래 줄 칩이
 * 받는다(히트 테스트가 나중에 놓인 것부터 본다). 칩마다 안 겹치는 세로 터치 영역이 40 남아
 * 알약(32)보다 여전히 크다.
 */
private val chipRowGap: Dp
    @Composable
    get() = RunvealTheme.spacing.space8 - chipTouchInset * 2

/**
 * 섹션 라벨과 그 아래 **첫 칩 줄** 사이 간격 — 보이는 간격을 8로 맞춘다.
 *
 * 여기는 겹치는 원인이 둘이다. 칩 쪽 투명 여백([chipTouchInset])은 **한 겹**만 걸리고
 * ([chipRowGap]은 두 겹), 라벨 쪽은 글자 선상자 아래 여분 leading이 걸린다. 그래서 칩 쪽은 이
 * 값으로 상쇄하고 라벨 쪽은 [sectionLabelStyle]이 선상자를 잘라 없앤다 — **둘을 같이 써야** 8이 된다.
 *
 * 이 간격은 거리 섹션에서 칩 줄과 **직접입력 휠** 사이에도 쓰인다. 거기도 칩 쪽 여백이 한 겹
 * 걸리는 같은 모양이라 같은 값이 맞다.
 */
private val chipLabelGap: Dp
    @Composable
    get() = RunvealTheme.spacing.space8 - chipTouchInset

/**
 * 섹션 라벨("원하는 거리"·"러닝 필터") 글자 스타일 — 토큰 스타일에서 **마지막 줄 아래 여분
 * leading만 잘라낸다.**
 *
 * 토큰 타이포는 전부 `trim = Trim.None`이라 16sp 글자가 24sp 선상자 가운데 놓이고, 글자 아래로
 * 보이지 않는 여백이 남는다. 그만큼 아래 칩이 멀어 보여서 간격을 숫자로 맞출 수 없다 — 폰트
 * 메트릭에서 나온 값을 박으면 폰트나 타이포 토큰이 바뀔 때 조용히 틀어진다. **선상자를 글자에
 * 맞추는** 쪽이라야 따라간다.
 *
 * **위쪽은 건드리지 않는다**([LineHeightStyle.Trim.LastLineBottom]) — 머리 줄과 라벨 사이 간격은
 * 아직 확정된 사양이 없어서, 여기서 같이 움직이면 그 자리까지 바꾸게 된다.
 *
 * **토큰(`RunvealLineHeightStyle`)을 고치지 않는 이유**: 자동 생성 파일이라 앱 전체 텍스트에 걸린다.
 * 지금 맞는 화면까지 조여지므로 이 시트의 두 라벨만 덮는다.
 */
private val sectionLabelStyle: TextStyle
    @Composable
    get() = RunvealTheme.typography.bodyLSemibold.copy(
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.LastLineBottom,
        ),
    )

@Composable
private fun FilterSection(title: String, options: @Composable () -> Unit) {
    val colors = RunvealTheme.colors

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(chipLabelGap),
    ) {
        Text(title, style = sectionLabelStyle, color = colors.text.primary)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space8),
            verticalArrangement = Arrangement.spacedBy(chipRowGap),
        ) {
            options()
        }
    }
}
