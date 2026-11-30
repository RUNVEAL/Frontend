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
import androidx.compose.ui.unit.Dp
import com.sloth.runveal.designsystem.component.button.RunvealButtonGroup
import com.sloth.runveal.designsystem.component.button.RunvealButtonGroupSingle
import com.sloth.runveal.designsystem.component.input.RunvealChipOption
import com.sloth.runveal.designsystem.component.input.RunvealToggleSwitch
import com.sloth.runveal.designsystem.component.input.RunvealWheelPicker
import com.sloth.runveal.designsystem.component.overlay.RunvealBackBottomSheet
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

    // 뒤로가기가 있는 시트라 전용 컴포넌트를 쓴다 — 핸들과 머리 줄 사이 간격을 그 컴포넌트가
    // 맞춘다(이유는 RunvealBackBottomSheet 주석 참고).
    RunvealBackBottomSheet(
        modifier = modifier,
        title = "코스 조건 설정하기",
        onBackClick = onBack,
        actionLabel = "초기화",
        onActionClick = onReset,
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
                    Text("원하는 거리", style = RunvealTheme.typography.bodyLSemibold, color = colors.text.primary)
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
 * 칩 쪽 투명 여백([chipTouchInset])이 **한 겹**만 걸리는 자리다([chipRowGap]은 두 겹) — 라벨은
 * 투명 터치 영역을 두르지 않으니 그 한 겹만 상쇄하면 된다.
 *
 * 글자 선상자 아래 여분 leading은 **빼지 않는다.** 시안이 **상자(프레임) 경계 기준**이라 라벨
 * 글자 상자의 아래변이 곧 측정 경계이기 때문이다 — 한때 `lineHeightStyle`에 trim을 걸어 그걸
 * 잘라냈는데, 그러면 상자 기준보다 오히려 더 당겨진다.
 *
 * 이 간격은 거리 섹션에서 칩 줄과 **직접입력 휠** 사이에도 쓰인다. 거기도 칩 쪽 여백이 한 겹
 * 걸리는 같은 모양이라 같은 값이 맞다.
 */
private val chipLabelGap: Dp
    @Composable
    get() = RunvealTheme.spacing.space8 - chipTouchInset

@Composable
private fun FilterSection(title: String, options: @Composable () -> Unit) {
    val colors = RunvealTheme.colors

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(chipLabelGap),
    ) {
        Text(title, style = RunvealTheme.typography.bodyLSemibold, color = colors.text.primary)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space8),
            verticalArrangement = Arrangement.spacedBy(chipRowGap),
        ) {
            options()
        }
    }
}
