package com.sloth.runveal.running.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sloth.runveal.core.map.LocalMapState
import com.sloth.runveal.core.map.rememberMapState
import com.sloth.runveal.designsystem.RunvealIcons
import com.sloth.runveal.designsystem.component.button.RunvealButtonGroupEqual
import com.sloth.runveal.designsystem.component.button.RunvealRunPauseButton
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.feature.running.R
import com.sloth.runveal.running.contract.RecordingPhase
import com.sloth.runveal.running.contract.RecordingState

/** "이 코스로 러닝 시작"일 때만 패널에 더 보여주는 코스 진행 정보 — [RecordingScreen]이 매초 계산해서
 * [RecordingPanel]까지 내려준다. */
data class CourseProgress(val remainingDistanceLabel: String, val progressPercent: Int)

/** [RunvealRunPauseButton]의 실제 크기(80dp, 토큰 없이 하드코딩됨)와 맞춘다. */
private val RECORDING_ACTION_HEIGHT = 80.dp

/** 디자인의 locate 버튼 크기(보이는 원 44dp, 터치 영역 48dp) — [RunvealIconButton]의 M/L 어느 쪽도
 * 배경(glass)이 정확히 맞지 않아 토큰을 직접 조합해 하드코딩했다. */
private val LOCATE_BUTTON_VISIBLE_SIZE = 44.dp
private val LOCATE_BUTTON_TOUCH_SIZE = 48.dp

/** 바텀시트 드래그 핸들([RunvealBottomSheet])과 같은 모양의 범례 선 스와치 크기 — 핸들은 36x4지만
 * 12sp 라벨 옆에 쓰기엔 너무 커서 절반 정도로 줄였다. */
private val LEGEND_SWATCH_WIDTH = 16.dp
private val LEGEND_SWATCH_HEIGHT = 3.dp
private val LEGEND_SWATCH_HALO_SIZE = 10.dp
private val LEGEND_SWATCH_HALO_PADDING = 3.dp
private val LEGEND_SWATCH_HALO_BLUR = 4.dp
private val LEGEND_SWATCH_LABEL_GAP = 6.dp

/** 좌상단 "새로 탐험한 길" 배지 — 총 거리가 아니라 이미 가본 구간을 뺀 거리다. 지도가 금색으로 칠하는
 * 구간과 같은 `LiveRoadClassifier` 결과를 쓴다(전부 로컬 판정, `docs/api/API.md` §3.5). 서버 매칭이
 * 아니라서 종료 후 최종 매칭(§6)으로 계산하는 결과 화면 값과는 조금 다를 수 있다. */
@Composable
fun RecordingNewRoadBadge(distanceLabel: String, modifier: Modifier = Modifier) {
    val colors = RunvealTheme.colors
    Row(
        modifier = modifier
            .background(colors.surface.floatingAos, RunvealTheme.shapes.full)
            .padding(horizontal = RunvealTheme.spacing.space12, vertical = RunvealTheme.spacing.space8),
        horizontalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.recording_legend_new_label),
            style = RunvealTheme.typography.bodyMSemibold,
            color = colors.text.secondary,
        )
        Text(
            stringResource(R.string.recording_new_distance_format, distanceLabel),
            style = RunvealTheme.typography.bodyMSemibold,
            color = colors.text.accent,
        )
    }
}

/** 범례+내 위치 줄 + 패널(16dp 간격) — 기록 중/일시정지 공통.
 *
 * 튜토리얼 TU_04도 이 오버레이를 **그대로 가져다 쓴다**(`MakeCoursePanel`과 같은 이유 — 튜토리얼에서
 * 본 모양이 앱에 그대로 있어야 한다). 그래서 "내 위치"가 할 일([onLocateClick])은 호출부가 정한다 —
 * 러닝 화면은 추적 복귀, 튜토리얼은 다음 단계로.
 *
 * [onPanelHeightChange]로 패널(지도를 실제로 가리는 불투명한 부분)의 높이를 알려준다 — 러닝 중
 * 카메라가 현재 위치를 "패널 위 보이는 영역의 가운데"에 두는 데 쓴다. 범례·내 위치 줄은 지도가
 * 그대로 보이는 자리라 높이에서 뺀다. */
@Composable
fun RecordingOverlay(
    state: RecordingState,
    onPanelHeightChange: (Dp) -> Unit,
    onLocateClick: () -> Unit,
    courseProgress: CourseProgress? = null,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space16),
    ) {
        MapLegendRow(
            onLocateClick = onLocateClick,
            showCourseGuide = state.selectedCoursePath != null,
            modifier = Modifier.padding(horizontal = RunvealTheme.layout.marginScreen),
        )
        RecordingPanel(
            state = state,
            courseProgress = courseProgress,
            action = action,
            modifier = Modifier.onSizeChanged { onPanelHeightChange(with(density) { it.height.toDp() }) },
        )
    }
}

/** 지도 범례 칩([showCourseGuide]면 추천 코스 칩이 그 위에 따로 한 줄 더) + 내 위치 버튼. */
@Composable
private fun MapLegendRow(onLocateClick: () -> Unit, showCourseGuide: Boolean, modifier: Modifier = Modifier) {
    val colors = RunvealTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        LegendChip {
            if (showCourseGuide) {
                Row {
                    // 지도 위 안내선([CourseGuideLayer])과 같은 색(text.primary, 흰색) · 같은 점선.
                    LegendItem(
                        swatchColor = colors.text.primary,
                        label = stringResource(R.string.recording_legend_course_label),
                        dashed = true,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space12)) {
                LegendItem(swatchColor = colors.map.roadToday, label = stringResource(R.string.recording_legend_today_label))
                LegendItem(
                    swatchColor = colors.map.roadNew,
                    label = stringResource(R.string.recording_legend_new_label),
                    haloColor = colors.map.roadNewHalo,
                )
            }
        }

        Box(modifier = Modifier.size(LOCATE_BUTTON_TOUCH_SIZE), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(LOCATE_BUTTON_VISIBLE_SIZE)
                    .clip(RunvealTheme.shapes.full)
                    .background(colors.surface.floatingAos, RunvealTheme.shapes.full)
                    .border(1.dp, colors.border.default, RunvealTheme.shapes.full)
                    .clickable(onClick = onLocateClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = RunvealIcons.Locate,
                    contentDescription = stringResource(R.string.recording_locate_content_description),
                    tint = colors.icon.primary,
                    modifier = Modifier.size(RunvealTheme.layout.sizeIcon),
                )
            }
        }
    }
}

/** 범례 칩 하나 — 배경(`bg.scrim`)으로 묶인 [LegendItem] 한 줄. "추천 코스"는 단독 칩으로,
 * "오늘 달린 길"/"새로 탐험한 길"은 같은 칩 안에 묶는다([MapLegendRow]). */
@Composable
private fun LegendChip(content: @Composable ColumnScope.() -> Unit) {
    // 시안(C0)은 추천 코스 줄과 길 색 줄을 **한 상자** 안에 4 간격으로 쌓는다.
    Column(
        modifier = Modifier
            .background(RunvealTheme.colors.bg.scrim, RunvealTheme.shapes.radius8)
            .padding(horizontal = RunvealTheme.spacing.space12, vertical = RunvealTheme.spacing.space8),
        verticalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space4),
        content = content,
    )
}

/** 범례 한 칸 — 지도 선 색(바텀시트 드래그 핸들과 같은 모양의 작은 선 스와치) + 라벨. [haloColor]를 주면
 * 실제 지도에 도로가 칠해질 때와 같은 번짐 효과를 작게 얹는다([VisitedRoadLayer]의 glow와 같은 색
 * 페어 — `map.roadNew`/`map.roadNewHalo`). `오늘 달린 길`(roadToday)은 번짐 토큰이 없어 그대로 둔다.
 * [dashed]면 실선 대신 점선 스와치 — 추천 코스 안내선([CourseGuideLayer])처럼 지도에 점선으로 그리는
 * 레이어의 범례용. */
@Composable
private fun LegendItem(
    swatchColor: Color,
    label: String,
    modifier: Modifier = Modifier,
    haloColor: Color? = null,
    dashed: Boolean = false,
) {
    Row(
        modifier = modifier,
        // 디자인 값 6dp — spacing 스케일에 4/8만 있고 6은 없어 그대로 하드코딩.
        horizontalArrangement = Arrangement.spacedBy(LEGEND_SWATCH_LABEL_GAP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (haloColor != null) {
                Box(
                    modifier = Modifier
                        .size(width = LEGEND_SWATCH_WIDTH + LEGEND_SWATCH_HALO_PADDING * 2, height = LEGEND_SWATCH_HALO_SIZE)
                        .blur(LEGEND_SWATCH_HALO_BLUR)
                        .clip(RunvealTheme.shapes.full)
                        .background(haloColor, RunvealTheme.shapes.full),
                )
            }
            if (dashed) {
                Canvas(modifier = Modifier.size(width = LEGEND_SWATCH_WIDTH, height = LEGEND_SWATCH_HEIGHT)) {
                    // [CourseGuideLayer]의 지도 선과 같은 비율(대시:간격 = 1.4:0.5) — 살짝 긴 대시, 촘촘한 간격.
                    drawLine(
                        color = swatchColor,
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = size.height,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(size.height * 1.4f, size.height * 0.5f), 0f),
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(width = LEGEND_SWATCH_WIDTH, height = LEGEND_SWATCH_HEIGHT)
                        .clip(RunvealTheme.shapes.full)
                        .background(swatchColor, RunvealTheme.shapes.full),
                )
            }
        }
        Text(label, style = RunvealTheme.typography.captionMRegular, color = RunvealTheme.colors.text.secondary)
    }
}

/** 기록 중/일시정지 공통 패널 — 거리, 경과 시간/평균 페이스(+[courseProgress]가 있으면 남은 거리·코스
 * 진행), 하단 액션([action])만 상태별로 다르다. 바텀시트처럼 화면 하단에 깔리지만 드래그 핸들은 없다. */
@Composable
private fun RecordingPanel(
    state: RecordingState,
    courseProgress: CourseProgress?,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit,
) {
    val colors = RunvealTheme.colors
    val shape = RoundedCornerShape(topStart = RunvealTheme.radius.radius24, topEnd = RunvealTheme.radius.radius24)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface.raised, shape)
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
            .padding(
                start = RunvealTheme.layout.marginScreen,
                top = RunvealTheme.spacing.space24,
                end = RunvealTheme.layout.marginScreen,
                bottom = RunvealTheme.spacing.space32,
            ),
        verticalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space20),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space4),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(horizontalArrangement = Arrangement.Center) {
                Text(
                    state.distanceLabel,
                    style = RunvealTheme.typography.numDisplay,
                    color = colors.text.primary,
                    modifier = Modifier.alignByBaseline(),
                )
                Text(
                    stringResource(R.string.recording_distance_unit),
                    style = RunvealTheme.typography.unitDisplay,
                    color = colors.text.secondary,
                    modifier = Modifier.alignByBaseline(),
                )
            }
            if (courseProgress != null) {
                Text(
                    stringResource(R.string.recording_course_remaining_distance_format, courseProgress.remainingDistanceLabel),
                    style = RunvealTheme.typography.bodyMRegular,
                    color = colors.text.secondary,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space8),
        ) {
            RecordingStat(
                label = stringResource(R.string.recording_elapsed_label),
                value = state.elapsedLabel,
                modifier = Modifier.weight(1f),
            )
            RecordingStat(
                label = stringResource(R.string.recording_pace_label),
                value = state.paceLabel,
                modifier = Modifier.weight(1f),
            )
            if (courseProgress != null) {
                RecordingStat(
                    label = stringResource(R.string.recording_course_progress_label),
                    value = courseProgress.progressPercent.toString(),
                    unit = stringResource(R.string.recording_course_progress_unit),
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 일시정지 원형 버튼(80dp)과 종료하기/재개 버튼 행(52dp) 높이가 달라, 고정 높이로 감싸지 않으면
        // 상태가 바뀔 때마다 패널 전체 높이가 바뀌어 위 거리/스탯 위치가 같이 움직인다.
        Box(
            modifier = Modifier.fillMaxWidth().height(RECORDING_ACTION_HEIGHT),
            contentAlignment = Alignment.Center,
        ) {
            action()
        }
    }
}

/** [unit]을 주면(코스 진행의 "%") 값·단위를 한 줄로, 안 주면(경과 시간/평균 페이스) 값만. */
@Composable
private fun RecordingStat(label: String, value: String, modifier: Modifier = Modifier, unit: String? = null) {
    val colors = RunvealTheme.colors
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space4),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, style = RunvealTheme.typography.bodyMRegular, color = colors.text.secondary)
        if (unit != null) {
            Row(
                // 디자인 값 2dp — spacing 스케일에 없어 그대로 하드코딩.
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    value,
                    style = RunvealTheme.typography.numM,
                    color = colors.text.primary,
                    modifier = Modifier.alignByBaseline(),
                )
                Text(
                    unit,
                    style = RunvealTheme.typography.unitM,
                    color = colors.text.secondary,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        } else {
            Text(value, style = RunvealTheme.typography.numM, color = colors.text.primary)
        }
    }
}

@Preview
@Composable
private fun RecordingOverlayRecordingPreview() {
    RunvealTheme {
        // RecordingOverlay 안의 "내 위치" 버튼이 LocalMapState.current를 읽어 더미 값을 제공한다.
        CompositionLocalProvider(LocalMapState provides rememberMapState()) {
            Box(Modifier.fillMaxSize()) {
                RecordingOverlay(
                    state = RecordingState(phase = RecordingPhase.RECORDING, elapsedLabel = "14:08", distanceLabel = "2.34", paceLabel = "6'02″"),
                    onPanelHeightChange = {},
            onLocateClick = {},
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    RunvealRunPauseButton(onClick = {})
                }
            }
        }
    }
}

@Preview
@Composable
private fun RecordingOverlayPausedPreview() {
    RunvealTheme {
        CompositionLocalProvider(LocalMapState provides rememberMapState()) {
            Box(Modifier.fillMaxSize()) {
                RecordingOverlay(
                    state = RecordingState(phase = RecordingPhase.PAUSED, elapsedLabel = "14:08", distanceLabel = "2.34", paceLabel = "6'02″"),
                    onPanelHeightChange = {},
            onLocateClick = {},
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    RunvealButtonGroupEqual(
                        firstLabel = "종료하기",
                        onFirstClick = {},
                        secondLabel = "재개",
                        onSecondClick = {},
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
