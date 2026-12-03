package com.sloth.runveal.tabrecord

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sloth.runveal.designsystem.component.list.RunvealEmptyState
import com.sloth.runveal.designsystem.component.navigation.RunvealTopAppBarLarge
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.feature.tabrecord.R
import com.sloth.runveal.tabrecord.component.MonthPicker
import com.sloth.runveal.tabrecord.component.MonthlyRunningSummary
import com.sloth.runveal.tabrecord.component.RecordListItem
import com.sloth.runveal.tabrecord.contract.RecordIntent
import com.sloth.runveal.tabrecord.contract.RecordItem
import com.sloth.runveal.tabrecord.contract.RecordState

@Composable
fun RecordScreen(
    onRecordClick: (String) -> Unit,
    onStartRunningClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RecordViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // 상세에서 기록을 지우고 돌아오면 ViewModel은 그대로 살아 있다 — 화면에 들어올 때마다 다시 읽는다.
    LaunchedEffect(Unit) { viewModel.onIntent(RecordIntent.Load) }

    RecordScreen(
        state = state,
        onIntent = viewModel::onIntent,
        onRecordClick = onRecordClick,
        onStartRunningClick = onStartRunningClick,
        modifier = modifier,
    )
}

/**
 * 상단 히어로 이미지(my_course.png) 크기 — 시안 D0이 적은 480x136 그대로다.
 *
 * 화면 폭에 맞추지 않고 **고정 크기**로 두는 게 핵심이다. 아트보드(360)보다 넓은 480이라 좌우가
 * 화면 밖으로 넘치고, 그게 시안 의도다(러닝 결과 공유 이미지 `ResultShareImage`도 같은 480x136을
 * 쓴다 — 거기엔 "아트보드보다 넓은 480이라 좌우가 잘린다, 시안 그대로다"라고 적혀 있다).
 * 원본이 1920x544이고 xxxhdpi(4배)로 들어가므로 이 크기가 곧 원본 밀도 크기다.
 */
private val HERO_WIDTH = 480.dp
private val HERO_HEIGHT = 136.dp

/**
 * 앱바와 요약 사이 간격.
 *
 * **기준은 앱바 "프레임" 하단이다** — 그 안의 "2026년 11월" 텍스트 상자가 아니다. 시안 D0 가이드의
 * 첫 경계선 y=164와 `Navigation/Top App Bar/Large`의 하단이 정확히 같은 164라서 확정됐다
 * (2026-12-02 QA). 앱바가 자기 하단 패딩 12를 따로 갖고 있으므로, 텍스트 상자에서 재면 12+12=24다.
 */
private val SUMMARY_TOP_GAP = RunvealTheme.spacing.space12

@Composable
private fun RecordScreen(
    state: RecordState,
    onIntent: (RecordIntent) -> Unit,
    onRecordClick: (String) -> Unit,
    onStartRunningClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RunvealTheme.colors

    var isMonthPickerOpen by remember { mutableStateOf(false) }
    val density = LocalDensity.current

    Box(modifier = modifier.fillMaxSize().background(colors.bg.canvas)) {
        // 시안(D0)의 Graphic/My Course — 화면 맨 위 가운데, 상태바·앱바 **뒤에** 깐다(아래 Column이
        // statusBars 인셋을 갖고 이 이미지는 안 갖는다). 폭을 화면에 맞추지 않는 이유는
        // [HERO_WIDTH] 주석 참고 — `requiredSize`여야 부모(화면 폭) 제약을 무시하고 480을 지킨다.
        Image(
            painter = painterResource(R.drawable.my_course),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .requiredSize(width = HERO_WIDTH, height = HERO_HEIGHT),
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .verticalScroll(rememberScrollState())
                // 목록이 탭바 **뒤로 지나가는 건** 그대로 두고(글래스 탭바 아래로 보인다), 끝까지
                // 내렸을 때 마지막 항목이 탭바·OS 내비게이션에 가리지 않게 그만큼 여백을 둔다.
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                .padding(bottom = RunvealTheme.layout.sizeTabBar + RunvealTheme.spacing.space24),
        ) {
            RunvealTopAppBarLarge(
                title = "기록",
                metaLabel = state.monthLabel,
                titleStyle = RunvealTheme.typography.heading1,
                onMetaLabelClick = { isMonthPickerOpen = true },
                modifier = Modifier.fillMaxWidth(),
            )

            // 월 선택 패널을 앱바 **바로 아래**에 띄우기 위한 높이 0짜리 자리 — Popup은 부모 영역을
            // 기준으로 놓이므로 여기 두면 따로 좌표를 계산하지 않아도 된다.
            Box {
                if (isMonthPickerOpen) {
                    val closePicker = { isMonthPickerOpen = false }
                    val pickerOffset = with(density) {
                        IntOffset(
                            RunvealTheme.layout.marginScreen.roundToPx(),
                            RunvealTheme.spacing.space4.roundToPx(),
                        )
                    }
                    Popup(
                        alignment = Alignment.TopStart,
                        offset = pickerOffset,
                        onDismissRequest = closePicker,
                        // focusable이어야 바깥 탭·뒤로가기로 닫힌다.
                        properties = PopupProperties(focusable = true),
                    ) {
                        MonthPicker(
                            selectedYear = state.selectedYear,
                            selectedMonth = state.selectedMonth,
                            onSelect = { year, month ->
                                closePicker()
                                onIntent(RecordIntent.SelectMonth(year, month))
                            },
                        )
                    }
                }
            }

            MonthlyRunningSummary(
                periodLabel = state.periodLabel,
                runCountLabel = state.runCountLabel,
                totalDistanceValue = state.totalDistanceValue,
                totalDistanceUnit = "km",
                newRoadLabel = "새로 탐험한 길",
                newRoadValue = state.newRoadValue,
                newRoadUnit = "km",
                hasNewRoad = state.hasNewRoad,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = SUMMARY_TOP_GAP)
                    .padding(horizontal = RunvealTheme.layout.marginScreen),
            )

            // 화면 가로를 **꽉** 채운다 — 좌우 여백도, 둥근 모서리도 없다(시안). 화면 끝까지 가는
            // 띠에 모서리가 깎여 있으면 어색해서 둘을 같이 뺐다.
            //
            // 비율은 **에셋에서 읽는다** — 숫자를 박아 두면(예전엔 `1816f / 405f`였다) 디자이너가
            // 에셋을 다시 내보낼 때 조용히 틀어진다. 실제로 1362x304로 교체되면서 그 값이 낡았다.
            val curvePainter = painterResource(R.drawable.record)
            Image(
                painter = curvePainter,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    // 위 12 / 아래 24 — **시안 프레임 기준 그대로 준다**(D0: 요약 프레임 하단 258 →
                    // 곡선 프레임 상단 270 = 12, 곡선 프레임 하단 320 → `Record_Timeline` 344 = 24).
                    //
                    // **전에는 위를 0으로 뒀다.** 옛 에셋(1362x304)이 위쪽 61.5%가 투명이라 그것만으로
                    // 56dp가 생겼고, 거기에 12를 더하면 여백이 두 번 들어갔기 때문이다. 2026-12-02에
                    // 에셋이 **1080x150으로 교체되면서 시안 프레임(360x50)과 같아졌다** — 화면 폭을
                    // 채우면 높이가 정확히 50dp이고 위 투명은 10dp 남짓이라, 이제 프레임 기준 12를
                    // 그대로 줘도 겹치지 않는다.
                    .padding(top = RunvealTheme.spacing.space12)
                    .padding(bottom = RunvealTheme.spacing.space24)
                    .aspectRatio(curvePainter.intrinsicSize.width / curvePainter.intrinsicSize.height),
            )

            if (state.records.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = RunvealTheme.layout.marginScreen),
                    verticalArrangement = Arrangement.spacedBy((-12).dp),
                ) {
                    state.records.forEach { record ->
                        RecordListItem(
                            dateLabel = record.dateLabel,
                            courseTitle = record.courseTitle,
                            distanceLabel = record.distanceLabel,
                            durationLabel = record.durationLabel,
                            paceLabel = record.paceLabel,
                            newRoadLabel = record.newRoadLabel,
                            thumbnailRequest = record.thumbnailRequest,
                            // 삭제는 상세 화면의 더보기 메뉴로 옮겼다 — 길게 누르기로는 지울 수 없다.
                            onClick = { onRecordClick(record.trackId) },
                        )
                    }
                }
            } else if (!state.isLoading) {
                // 60dp에 맞는 spacing 토큰이 없어 그대로 하드코딩.
                RunvealEmptyState(
                    title = "아직 달린 기록이 없어요",
                    description = "코스를 만들고 첫 길을 밝혀보세요",
                    actionLabel = "러닝 시작하기",
                    // 홈 탭 줌인 뷰로 보낸다 — 거기서 바로 러닝을 시작할 수 있다. 탭을 넘나드는
                    // 이동이라 HomeScreen이 콜백을 내려준다.
                    onActionClick = onStartRunningClick,
                    graphic = { Image(painter = painterResource(R.drawable.empty_course), contentDescription = null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = RunvealTheme.layout.marginScreen,
                            end = RunvealTheme.layout.marginScreen,
                            top = 60.dp,
                        ),
                )
            }
        }
    }
}

@Preview
@Composable
private fun RecordScreenPreview() {
    RunvealTheme {
        RecordScreen(
            onIntent = {},
            onRecordClick = {},
            onStartRunningClick = {},
            state = RecordState(
                monthLabel = "2026년 11월",
                selectedYear = 2026,
                selectedMonth = 11,
                periodLabel = "이번 달",
                runCountLabel = "8회",
                totalDistanceValue = "32.40",
                newRoadValue = "+6.20",
                records = listOf(
                    RecordItem(
                        trackId = "preview-1",
                        dateLabel = "11월 3일 화요일",
                        courseTitle = "저녁 러닝",
                        distanceLabel = "5.21km",
                        durationLabel = "31:40",
                        paceLabel = "6′05″",
                    ),
                ),
                isLoading = false,
            ),
        )
    }
}
