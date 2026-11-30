package com.sloth.runveal.courserecommend

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sloth.runveal.analytics.RunvealAnalyticsLogger
import com.sloth.runveal.core.map.BOUNDS_FOCUS_PADDING
import com.sloth.runveal.core.map.LocalMapState
import com.sloth.runveal.core.map.MapDotMarkers
import com.sloth.runveal.core.map.MapLayerSpec
import com.sloth.runveal.core.map.MapLayers
import com.sloth.runveal.core.map.MapPin
import com.sloth.runveal.core.map.RecommendedRoute
import com.sloth.runveal.core.map.buildRecommendedRouteGeoJson
import com.sloth.runveal.courserecommend.component.ElevationChart
import com.sloth.runveal.courserecommend.contract.CourseDetailIntent
import com.sloth.runveal.courserecommend.contract.CourseDetailSource
import com.sloth.runveal.courserecommend.contract.CourseDetailState
import com.sloth.runveal.courserecommend.contract.RouteStepUiModel
import com.sloth.runveal.designsystem.component.button.RunvealButtonGroup
import com.sloth.runveal.designsystem.component.button.RunvealButtonGroupSecondaryPrimary
import com.sloth.runveal.designsystem.component.list.RunvealRouteStep
import com.sloth.runveal.designsystem.component.map.RunvealMapMarkerType
import com.sloth.runveal.designsystem.component.navigation.RunvealTopAppBar
import com.sloth.runveal.designsystem.component.navigation.RunvealTopAppBarLeading
import com.sloth.runveal.designsystem.component.navigation.RunvealTopAppBarStyle
import com.sloth.runveal.designsystem.component.overlay.RunvealLoading
import com.sloth.runveal.designsystem.component.stat.RunvealStat
import com.sloth.runveal.designsystem.component.stat.RunvealStatType
import com.sloth.runveal.designsystem.component.overlay.RunvealBottomSheet
import com.sloth.runveal.designsystem.R as DesignSystemR
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.feature.courserecommend.R
import com.sloth.runveal.map.MapConfig
import com.sloth.runveal.result.SelectedCourseHolder
import kotlin.math.roundToInt

/** 공용 로딩 모션 크기(시안 Z0의 80). */
private val LOADING_SIZE = 80.dp

/**
 * 손잡이를 끌 수 있는 줄의 높이 — 시트 위쪽 끝에서 이만큼이다(가로는 시트 전체).
 *
 * 36은 "머리글 글자 바로 앞까지"다 — 시트 안쪽 여백 12 + 막대 4 + 머리글 위 여백 20. 그 구간엔
 * 누를 게 없어서 통째로 드래그에 줘도 부딪히지 않는다. iOS와 같은 값이다.
 */
private val SHEET_HANDLE_ROW_HEIGHT = 36.dp

/** B2 — 코스 상세. 지도(Map Shell)는 그대로 보이고 이 위에 뒤로가기와 바텀시트만 얹는다 — 배경을
 * 깔지 않는다. 추천 결과에서 들어온 코스와 "내 코스"에서 들어온 코스가 같은 화면을 쓰고, 어느 쪽을
 * 어디서 읽을지는 [source]가 가른다([CourseDetailSource]). */
@Composable
fun CourseDetailScreen(
    source: CourseDetailSource,
    onBack: () -> Unit,
    onStartRunning: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CourseDetailViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val mapState = LocalMapState.current
    val density = LocalDensity.current
    // 바텀시트가 화면 아래쪽을 덮는 만큼, 그 실제 높이를 측정해서 카메라 포커싱 때 아래 여백으로 더
    // 줘야 코스가 안 덮이는 위쪽(보이는 영역)에 맞춰진다. 처음엔 아직 못 재서 0 — 측정되면 한 번 더
    // 포커싱을 다시 맞춘다.
    //
    // **기본 높이만** 기억한다(최초 측정 한 번). 손잡이로 늘린 높이가 여기로 흘러들면 끌 때마다
    // 카메라가 다시 맞춰져 지도가 출렁이고, 최대 높이에서는 보이는 지도가 24dp 띠뿐이라 맞출 의미도
    // 없다. 늘렸다 줄이면 처음 맞춘 그대로 남는다.
    var baseSheetHeightPx by remember { mutableIntStateOf(0) }

    LaunchedEffect(source) { viewModel.onIntent(CourseDetailIntent.Load(source)) }

    val readyState = state as? CourseDetailState.Ready
    if (readyState != null) {
        MapLayers(
            MapLayerSpec(
                MapConfig.SOURCE_COURSE_DETAIL_ROUTE,
                buildRecommendedRouteGeoJson(listOf(RecommendedRoute(id = source.id, points = readyState.path, selected = true))),
            ),
        )
    }
    val courseMarkers = remember(readyState?.path, readyState?.isLoop) {
        val detail = readyState ?: return@remember emptyList()
        listOfNotNull(
            detail.path.firstOrNull()?.let { MapPin(it, RunvealMapMarkerType.Start) },
            detail.path.lastOrNull()?.takeIf { !detail.isLoop }?.let { MapPin(it, RunvealMapMarkerType.End) },
        )
    }
    MapDotMarkers(courseMarkers)
    LaunchedEffect(readyState?.path, baseSheetHeightPx) {
        val detail = readyState ?: return@LaunchedEffect
        // 바텀시트가 덮는 만큼 아래를 더 비운다 — 기본 여백은 그대로 두고 **기본** 시트 높이만 더한다.
        val sheetHeight = with(density) { baseSheetHeightPx.toDp() }
        mapState.focusOnBounds(detail.path, bottomPadding = BOUNDS_FOCUS_PADDING + sheetHeight)
    }

    Box(modifier = modifier.fillMaxSize()) {
        RunvealTopAppBar(
            leading = RunvealTopAppBarLeading.Back,
            onLeadingClick = onBack,
            style = RunvealTopAppBarStyle.Map,
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars),
        )

        when (val current = state) {
            // 공용 로딩 모션(시안 Z0) — Material 기본 스피너는 이 앱 어디에도 안 쓴다.
            is CourseDetailState.Loading -> RunvealLoading(modifier = Modifier.align(Alignment.Center).size(LOADING_SIZE))
            is CourseDetailState.NotFound -> Text(
                stringResource(R.string.course_detail_not_found),
                style = RunvealTheme.typography.bodyLRegular,
                color = RunvealTheme.colors.text.secondary,
                modifier = Modifier.align(Alignment.Center),
            )
            is CourseDetailState.Ready -> {
                BoxWithConstraints(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                    val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val statusBarInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                    // 손잡이로 늘릴 수 있는 한계 — **앱바 아래**에서 멈춘다. 그래야 뒤로가기가 안
                    // 가리고, 지도도 그만큼 보여 시트라는 게 읽힌다.
                    //
                    // `상태바 인셋 + 앱바 높이`로 잡는 이유: 이 화면의 앱바는 상태바 인셋만큼 내려와
                    // `height(sizeTopAppBar)`로 놓이므로([RunvealTopAppBar], 위 TopAppBar 호출의
                    // `windowInsetsPadding(statusBars)`) 그 합이 곧 **앱바 아래변**이다. 뒤로가기는
                    // 지도 스타일이라 아이콘 버튼 M(44)이고 56 안에 세로 가운데로 놓여, 아이콘
                    // 아래변보다 (56 - 44) / 2 = 6만큼 더 아래에서 시트가 시작한다 — 앱바가 자기
                    // 버튼 아래에 두는 그 여백이라 따로 값을 둘 필요가 없다.
                    val maxSheetHeight = maxHeight - statusBarInset - RunvealTheme.layout.sizeTopAppBar
                    val maxSheetHeightPx = with(density) { maxSheetHeight.roundToPx() }
                    // 기본 높이에서 "경로 정보" 목록에 줄 최대 높이 — 이 상한이 **기본 높이를 지금과
                    // 같게** 유지한다(손잡이를 끌기 전에는 화면이 달라지지 않아야 한다).
                    //
                    // 늘린 뒤에는 쓰이지 않는다 — 그때는 목록이 늘어난 높이를 전부 흡수하므로
                    // ([RouteStepsSection]의 fillAvailableHeight) 시트를 키운 만큼 경유지가 더 보인다.
                    // 버튼이 찌그러지지 않는 건 content가 남는 높이만 받기 때문이다(contentFillsHeight).
                    val defaultRouteStepsMaxHeight =
                        (maxHeight * 0.85f - (360.dp + navBarInset)).coerceIn(80.dp, 280.dp)

                    // 손잡이로 정한 높이(px). null이면 기본 높이(= 내용 크기)다.
                    var resizedHeightPx by remember { mutableStateOf<Int?>(null) }
                    val isResized = resizedHeightPx != null

                    /** 지금 시트 높이(px) — 손잡이를 안 끌었으면 기본 높이다. */
                    fun currentSheetHeightPx() = resizedHeightPx ?: baseSheetHeightPx

                    /**
                     * 높이를 [targetPx]로 바꾼다. 기본 높이로 돌아가면 null로 되돌려 다시 **내용 크기**를
                     * 따르게 한다 — 그래야 기본 높이에서 목록 상한이 다시 유효해진다.
                     */
                    fun setSheetHeightPx(targetPx: Int) {
                        resizedHeightPx = targetPx.takeIf { it > baseSheetHeightPx }
                    }

                    /** 가까운 쪽(기본/최대)으로 미끄러진다 — 즉시 바꾸면 툭 끊긴다. */
                    suspend fun snapSheetTo(targetPx: Int) {
                        val start = currentSheetHeightPx()
                        // 이 애니메이션 중에도 높이가 매 프레임 바뀌어 측정 콜백이 들어오는데, 아래
                        // onSizeChanged가 `baseSheetHeightPx == 0`일 때만 기록하므로 중간 높이가 기본
                        // 높이로 새어 들어가지 않는다 — 그게 새면 카메라가 따라 출렁인다.
                        animate(initialValue = start.toFloat(), targetValue = targetPx.toFloat()) { value, _ ->
                            setSheetHeightPx(value.roundToInt())
                        }
                        setSheetHeightPx(targetPx)
                    }

                    /** 손을 뗐을 때 붙을 자리 — 던진 방향이 있으면 그쪽, 없으면 가까운 쪽. */
                    fun snapTargetPx(velocityY: Float): Int {
                        val middle = (baseSheetHeightPx + maxSheetHeightPx) / 2
                        return when {
                            velocityY < 0f -> maxSheetHeightPx
                            velocityY > 0f -> baseSheetHeightPx
                            currentSheetHeightPx() >= middle -> maxSheetHeightPx
                            else -> baseSheetHeightPx
                        }
                    }

                    // 목록을 위로 밀어 올린 양(px) — 0이면 맨 위다. 목록에 스크롤을 달지 않고 이
                    // 오프셋을 드래그가 직접 움직인다. 스크롤 컨테이너에 기대면 "어디를 끌었는지"에
                    // 따라 제스처가 갈려서(통계·그래프·제목은 스크롤이 아니다) 시트가 안 움직인다.
                    var listOffsetPx by remember { mutableFloatStateOf(0f) }
                    var listViewportPx by remember { mutableIntStateOf(0) }
                    var listContentPx by remember { mutableIntStateOf(0) }
                    // 밀어 올릴 수 있는 한계 — 목록 자연 높이에서 보이는 높이를 뺀 만큼이다(추정 없이 잰다).
                    val maxListOffsetPx = (listContentPx - listViewportPx).coerceAtLeast(0).toFloat()
                    // 시트가 커지면 보이는 높이가 늘어 한계가 줄어든다 — 그때 오프셋을 다시 자른다.
                    // 안 자르면 목록 끝 아래에 빈칸이 남는다.
                    LaunchedEffect(maxListOffsetPx) {
                        if (listOffsetPx > maxListOffsetPx) listOffsetPx = maxListOffsetPx
                    }

                    /**
                     * 끌린 양을 **순서대로** 쓴다 — 제목·통계·그래프·목록 어디서 끌어도 같은 규칙이다.
                     *
                     *  - 위로: 시트를 최대까지 키우고, **넘치는 만큼** 목록을 밀어 올린다.
                     *  - 아래로: 목록을 맨 위까지 되돌리고, **그 뒤** 시트를 기본 높이까지 줄인다.
                     *
                     * 한 손가락 이동이 두 곳에 두 번 먹히지 않게 쓴 만큼을 `remaining`에서 뺀다. 기본
                     * 높이 아래로는 줄지 않으므로 끌어서 닫히지 않는다.
                     */
                    fun consumeSheetDrag(delta: Float) {
                        if (baseSheetHeightPx == 0) return
                        var remaining = delta
                        if (remaining < 0f) {
                            val current = currentSheetHeightPx()
                            val grown = (current - remaining.roundToInt()).coerceAtMost(maxSheetHeightPx)
                            if (grown > current) {
                                setSheetHeightPx(grown)
                                remaining += (grown - current).toFloat()
                            }
                            if (remaining < 0f) {
                                listOffsetPx = (listOffsetPx - remaining).coerceIn(0f, maxListOffsetPx)
                            }
                        } else if (remaining > 0f) {
                            if (listOffsetPx > 0f) {
                                val next = (listOffsetPx - remaining).coerceAtLeast(0f)
                                remaining -= listOffsetPx - next
                                listOffsetPx = next
                            }
                            if (remaining > 0f) {
                                val current = currentSheetHeightPx()
                                setSheetHeightPx(
                                    (current - remaining.roundToInt()).coerceAtLeast(baseSheetHeightPx),
                                )
                            }
                        }
                    }

                    /**
                     * 제목·통계·그래프·목록이 쓰는 드래그 — 시트가 다 커진 뒤에 목록이 밀린다
                     * ([consumeSheetDrag]).
                     *
                     * **슬롯마다 따로 거는 이유**: 시트 루트에 걸면 footer 버튼 위에서 시작한 드래그가
                     * 버튼의 누름 추적과 다툰다. 같은 객체를 나눠 쓰므로 중복 코드는 없다.
                     *
                     * 플링은 없다 — 끌면 따라오고 떼면 가까운 쪽으로 붙는다.
                     */
                    val sheetBodyDrag = Modifier.draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { delta -> consumeSheetDrag(delta) },
                        onDragStopped = { velocity ->
                            if (baseSheetHeightPx == 0) return@draggable
                            snapSheetTo(snapTargetPx(velocity))
                        },
                    )

                    /**
                     * 손잡이 띠 전용 — **목록 위치와 무관하게 바로 시트를 움직인다.** 손잡이는 "크기
                     * 조절 손잡이"라 목록을 되돌리는 단계를 거치지 않는다.
                     */
                    val sheetHandleDrag = Modifier.draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { delta ->
                            if (baseSheetHeightPx == 0) return@rememberDraggableState
                            setSheetHeightPx(
                                (currentSheetHeightPx() - delta.roundToInt())
                                    .coerceIn(baseSheetHeightPx, maxSheetHeightPx),
                            )
                        },
                        onDragStopped = { velocity ->
                            if (baseSheetHeightPx == 0) return@draggable
                            snapSheetTo(snapTargetPx(velocity))
                        },
                    )
                    RunvealBottomSheet(
                        // 배경은 OS NavigationBar 뒤까지 그대로 채운다(MakeCoursePanel/LocationConfirmPanel과
                        // 같은 컨벤션) — 그래야 제스처 바 영역도 시트와 같은 색으로 보인다. inset은 버튼에만 준다.
                        modifier = Modifier
                            .then(
                                resizedHeightPx
                                    ?.let { Modifier.height(with(density) { it.toDp() }) }
                                    ?: Modifier.heightIn(max = maxSheetHeight),
                            )
                            .onSizeChanged {
                                // 기본 높이는 **한 번만** 기억한다 — 늘린 높이로 덮어쓰면 하한과 카메라가
                                // 같이 끌려간다.
                                if (baseSheetHeightPx == 0) baseSheetHeightPx = it.height
                            }
,
                        // 늘린 상태에서는 content가 남는 높이를 받아야 버튼이 안 밀린다.
                        contentFillsHeight = isResized,
                        header = {
                            Text(
                                // 저장된 코스는 저장해 둔 이름을 그대로 쓴다 — "코스 {이름}"으로
                                // 조합하면 "코스 코스 A"가 된다.
                                current.savedCourseName
                                    ?: stringResource(R.string.course_recommend_result_course_name, current.courseLabel),
                                style = RunvealTheme.typography.heading2,
                                color = RunvealTheme.colors.text.primary,
                                // 제목은 header 슬롯이라 content와 **별개**다 — 여기에 안 걸면 제목 줄만
                                // 드래그가 안 먹는다. fillMaxWidth를 **먼저** 둬서 짧은 제목의 오른쪽 빈
                                // 곳도 잡히게 한다(글자 폭만 잡으면 그 바깥이 죽는다).
                                modifier = Modifier.fillMaxWidth().then(sheetBodyDrag),
                            )
                        },
                        content = {
                            Column(
                                modifier = Modifier
                                    // 통계·그래프·목록 어디서 끌어도 시트가 움직인다. **체인 맨 앞에**
                                    // 둔다 — 뒤에 두면 앞의 조건부 모디파이어가 붙고 떨어질 때 체인
                                    // 모양이 바뀌어 제스처 노드가 다시 만들어질 수 있다.
                                    .then(sheetBodyDrag)
                                    // 늘린 상태에서는 받은 높이를 꽉 채워야 아래 목록의 weight가 먹는다.
                                    .then(if (isResized) Modifier.fillMaxHeight() else Modifier),
                                verticalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space16),
                            ) {
                                StatsRow(current)
                                ElevationChart(points = current.elevationProfile, modifier = Modifier.fillMaxWidth())
                                // 경로 정보만 스크롤한다 — 통계·그래프는 어느 높이에서든 고정으로 보인다.
                                RouteStepsSection(
                                    steps = current.routeSteps,
                                    fillAvailableHeight = isResized,
                                    maxListHeight = defaultRouteStepsMaxHeight,
                                    offsetPx = listOffsetPx,
                                    onViewportHeight = { listViewportPx = it },
                                    onContentHeight = { listContentPx = it },
                                    modifier = if (isResized) Modifier.weight(1f) else Modifier,
                                )
                            }
                        },
                        footer = {
                            RunvealButtonGroup(
                                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)),
                            ) {
                                RunvealButtonGroupSecondaryPrimary(
                                    secondaryLabel = if (current.isSaved) {
                                        stringResource(R.string.course_detail_saved_label)
                                    } else {
                                        stringResource(R.string.course_detail_save_action)
                                    },
                                    onSecondaryClick = { viewModel.onIntent(CourseDetailIntent.SaveCourse) },
                                    primaryLabel = stringResource(R.string.course_detail_start_running_action),
                                    // 코스 경로를 기록 화면에 넘기기만 한다 — 가이드/오버레이 적용은 보류.
                                    onPrimaryClick = {
                                        RunvealAnalyticsLogger.logCourseStart(fromRecommend = true)
                                        // 저장된 코스면 id를 같이 넘긴다 — 이 화면에서 방금 저장한 코스도
                                        // 포함한다(상태가 그때 만든 id를 들고 있다). 저장 전 추천 코스는
                                        // course 행이 없어서 "달림"을 적을 데가 없다.
                                        SelectedCourseHolder.publish(
                                            path = current.path,
                                            isLoop = current.isLoop,
                                            courseId = current.savedCourseId,
                                        )
                                        onStartRunning()
                                    },
                                )
                            }
                        },
                    )
                    // 손잡이 줄 — 시트 위쪽 끝에서 [SHEET_HANDLE_ROW_HEIGHT]까지를 덮는 **투명한 띠**다.
                    // 끌면 시트 높이가 따라오고, 놓으면 기본/최대 중 가까운 쪽으로 붙는다. 아래로는 기본
                    // 높이까지만 줄어든다 — 손잡이로는 닫히지 않는다(닫기는 기존 수단 그대로).
                    //
                    // 시트의 **형제**로 얹는 이유: 시트 안에 넣으면 그만큼 시트가 높아지고 막대가 밀린다.
                    // 이 Box는 BoxWithConstraints의 크기를 늘리지 않으므로(시트가 더 크다) 레이아웃이
                    // 그대로다 — 디자인시스템도 제스처를 모른 채 막대만 그린다.
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(SHEET_HANDLE_ROW_HEIGHT)
                            // 손잡이는 목록 스크롤 위치와 무관하게 바로 시트를 움직인다.
                            .then(sheetHandleDrag),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatsRow(state: CourseDetailState.Ready, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space16)) {
        RunvealStat(
            label = stringResource(DesignSystemR.string.course_card_stat_distance),
            value = state.distanceValue,
            unit = state.distanceUnit,
            type = RunvealStatType.Large,
            modifier = Modifier.weight(1f),
        )
        RunvealStat(
            label = stringResource(DesignSystemR.string.course_card_stat_time),
            value = state.timeValue,
            unit = state.timeUnit,
            type = RunvealStatType.Large,
            modifier = Modifier.weight(1f),
        )
        RunvealStat(
            label = stringResource(DesignSystemR.string.course_card_stat_elevation),
            value = state.elevationValue,
            unit = state.elevationUnit,
            type = RunvealStatType.Large,
            modifier = Modifier.weight(1f),
        )
        RunvealStat(
            label = stringResource(DesignSystemR.string.course_card_stat_new_road),
            value = state.newRoadValue,
            unit = state.newRoadUnit,
            type = RunvealStatType.Large,
            accent = true,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun RouteStepsSection(
    steps: List<RouteStepUiModel>,
    /**
     * true면 목록이 **남는 높이를 전부 흡수**한다(시트를 늘린 상태) — 늘린 만큼 경유지가 더 보인다.
     * false면 [maxListHeight]까지만 차지한다(기본 높이).
     */
    fillAvailableHeight: Boolean,
    maxListHeight: Dp,
    /**
     * 목록을 위로 밀어 올린 양(px) — 0이면 맨 위다.
     *
     * 스크롤 컨테이너를 쓰지 않는 이유: 시트 어디를 끌어도 같은 핸들러가 받아야 하는데, 스크롤에
     * 기대면 목록 위에서만 다른 경로를 탄다. 그래서 드래그가 이 값을 직접 움직인다.
     */
    offsetPx: Float,
    /** 보이는 높이(px) — 부르는 쪽이 오프셋 한계를 이것과 [onContentHeight]로 정한다. */
    onViewportHeight: (Int) -> Unit,
    /** 목록 전체(잘리기 전) 높이(px). */
    onContentHeight: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space8)) {
        Text(
            stringResource(R.string.course_detail_route_info_title),
            style = RunvealTheme.typography.bodyLSemibold,
            color = RunvealTheme.colors.text.secondary,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (fillAvailableHeight) Modifier.weight(1f) else Modifier.heightIn(max = maxListHeight))
                // 넘치는 부분은 잘라 둔다 — 밀어 올린 목록이 통계·그래프 위로 비어져 나오지 않게.
                .clipToBounds()
                .onSizeChanged { onViewportHeight(it.height) },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // 부모가 높이를 조여도 **자기 자연 높이**를 갖게 한다 — 그 값이 있어야 얼마나 밀어
                    // 올릴 수 있는지 계산된다(추정 상수가 필요 없다).
                    .wrapContentHeight(align = Alignment.Top, unbounded = true)
                    .offset { IntOffset(x = 0, y = -offsetPx.roundToInt()) }
                    .onSizeChanged { onContentHeight(it.height) },
            ) {
                steps.forEachIndexed { index, step ->
                    RunvealRouteStep(
                        place = step.place,
                        distance = step.distanceLabel,
                        type = step.type,
                        note = step.note,
                        showConnector = index != steps.lastIndex,
                    )
                }
            }
        }
    }
}
