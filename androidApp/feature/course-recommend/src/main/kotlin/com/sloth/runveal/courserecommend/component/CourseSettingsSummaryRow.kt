package com.sloth.runveal.courserecommend.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.sloth.runveal.designsystem.component.input.RunvealChipCondition
import com.sloth.runveal.designsystem.component.input.RunvealChipConditionIcon
import com.sloth.runveal.designsystem.component.input.RunvealChipConditionUsage
import com.sloth.runveal.designsystem.component.input.RunvealChipDropdown
import com.sloth.runveal.designsystem.component.input.RunvealChipDropdownUsage
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.feature.courserecommend.R

/**
 * B0에서 고른 거리·안 가본 길 우선·필터를 그대로 보여주는 요약 칩 줄(B1 앱바 아래) — 코스 만들기
 * 바텀 패널과 같은 칩이지만 지도 위에 바로 떠서 글래스(OnMap) 스타일을 쓴다.
 *
 * 셋 중 아무거나 누르면 코스 조건 설정 시트가 열린다 — 어느 칩을 눌렀든 바꿀 수 있는 조건은 같다.
 *
 * 튜토리얼 TU_03도 이 줄을 **그대로 가져다 쓴다**(`MakeCoursePanel`과 같은 이유 — 튜토리얼에서 본
 * 모양이 앱에 그대로 있어야 한다). 그래서 `CourseRecommendSettings`가 아니라 보이는 값만 받는다.
 */
@Composable
fun CourseSettingsSummaryRow(
    distanceLabel: String,
    avoidVisitedPreferred: Boolean,
    selectedFilterCount: Int,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space8)) {
        RunvealChipDropdown(
            label = distanceLabel,
            onClick = onSettingsClick,
            usage = RunvealChipDropdownUsage.OnMap,
        )
        // 코스 만들기 패널과 같은 칩 세 개를 **항상** 보여준다 — 켠 것만 남기면 "안 가본 길 우선을
        // 끄고 추천받은 건지, 애초에 안 보여준 건지"를 결과 화면에서 알 수 없다.
        RunvealChipCondition(
            checked = avoidVisitedPreferred,
            onCheckedChange = { onSettingsClick() },
            label = stringResource(R.string.course_recommend_result_avoid_visited_label),
            usage = RunvealChipConditionUsage.OnMap,
        )
        RunvealChipCondition(
            checked = selectedFilterCount > 0,
            onCheckedChange = { onSettingsClick() },
            icon = RunvealChipConditionIcon.Filter,
            // 고른 필터가 없으면 아이콘만 — 코스 만들기 패널과 같은 규칙이다.
            label = selectedFilterCount.takeIf { it > 0 }?.toString(),
            usage = RunvealChipConditionUsage.OnMap,
        )
    }
}
