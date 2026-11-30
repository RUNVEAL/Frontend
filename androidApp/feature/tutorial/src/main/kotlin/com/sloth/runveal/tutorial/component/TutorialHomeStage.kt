package com.sloth.runveal.tutorial.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.sloth.runveal.core.map.DongOverlayGeoJson
import com.sloth.runveal.core.map.DongOverlayResult
import com.sloth.runveal.dong.DongPolygonPart
import com.sloth.runveal.core.map.RunvealMap
import com.sloth.runveal.core.map.rememberMapState
import com.sloth.runveal.designsystem.RunvealIcons
import com.sloth.runveal.designsystem.component.map.RunvealMapMarker
import com.sloth.runveal.designsystem.component.map.RunvealMapMarkerType
import com.sloth.runveal.designsystem.component.navigation.RunvealTabBar
import com.sloth.runveal.designsystem.component.navigation.RunvealTabItemSpec
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.feature.tutorial.R
import com.sloth.runveal.map.LatLon
import com.sloth.runveal.tabhome.component.ZoomedInMapOverlay
import kotlin.math.roundToInt

/** 튜토리얼 지도는 **항상 같은 자리**를 본다 — 성수동. 사용자의 실제 위치·권한과 무관하다. */
val TUTORIAL_MAP_CENTER: LatLon = LatLon(lat = 37.5434, lon = 127.0499)

/** 길 단위(도로가 보이는 줌). */
const val TUTORIAL_ROAD_ZOOM: Double = 15.0

/**
 * 동네 단위 줌 — `tutorial_dong.geojson`의 25개 동이 화면에 전부 들어가는 값.
 *
 * 그 경계의 bbox는 경도 127.01445~127.09225 / 위도 37.51730~37.58225, 곧 **가로 6,866m · 세로
 * 7,230m**다. 360x800dp 기준으로 가로가 z12.67, 세로가 z13.75에 꽉 차므로 **가로가 먼저 걸려**
 * z12.67이 한계다. 그런데 bbox 중심(37.5498, 127.0534)이 [TUTORIAL_MAP_CENTER]보다 **북동쪽으로
 * 700m** 치우쳐 있어, 성수동 중심에서 z12.67을 쓰면 동쪽이 17dp쯤 잘린다. 그래서 한 단계 더 내려
 * 12.5로 둔다(이 값에서 동쪽 여유가 119m ≈ 5.5dp로 가장 빠듯하고, 나머지 세 변은 넉넉하다).
 *
 * **중심을 bbox 쪽으로 옮기지 않는다** — TU_06의 가운데 큰 라벨이 성수1가1동에 붙는데, 그게 화면
 * 가운데 있어야 "**내** 동네가 밝아진다"가 선다. 중심을 옮기면 주인공이 치우친다. 나중에 "bbox
 * 중심이 더 꽉 차는데 왜 안 썼지"가 반드시 나올 자리라 적어 둔다.
 *
 * **동 목록이 바뀌면 다시 재야 하는 값이다.**
 */
const val TUTORIAL_DONG_ZOOM: Double = 12.5

/** 시안에서 현위치 점이 화면 한가운데보다 조금 아래에 있다(헤더가 위를 가려서). */
private val CURRENT_LOCATION_OFFSET_Y = 19.dp

/** 홈 단계에서 스크림 위로 다시 그릴 대상. */
enum class TutorialHomeHighlight {
    /** 없음 — 스크림도 안 깔린다. */
    None,

    /** 스크림만. 다시 그릴 대상도 링도 없다(TU_07 — 화면 전체가 어두워지고 그 위에 카드가 선다). */
    ScrimOnly,

    /** TU_01 — "코스 만들기" 버튼과 그 아래 라벨(둘 다 밝아진다. 시안이 `MapAction` 통째로 다시 그린다). */
    CreateCourse,

    /** TU_05 — 요약 줄("4% 탐험했어요")과 "동네 단위" 세그먼트 **둘 다**. 링은 세그먼트에만 붙는다. */
    DongToggle,
}

/**
 * 홈 화면 단계(TU_01 · TU_05 · TU_06 · TU_07)가 공통으로 쓰는 무대.
 *
 * **홈 화면을 베끼지 않고 [ZoomedInMapOverlay]를 그대로 가져다 쓴다** — 튜토리얼에서 본 모양이
 * 앱에 그대로 있어야 가르친 게 맞아떨어지고, 복사해 두면 홈이 바뀔 때 조용히 갈린다.
 *
 * 강조는 **스크림 위에 같은 화면을 한 번 더 그리고** 대상만 남기고 잘라 내는 방식이다
 * ([clipToHighlights]). 구멍을 뚫는 게 아니라 다시 그리는 것이라, 밝아진 대상이 탭도 받는다.
 * 자를 사각형은 아래 copy에서 **실제로 잰 값**이다 — 좌표를 손으로 계산하면 기기·인셋에 따라
 * 어긋난다.
 */
@Composable
fun TutorialHomeStage(
    tagLabel: String,
    dongName: String,
    ratePercent: Int,
    exploredKm: Double,
    totalKm: Double,
    toggleIndex: Int,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    dongOverlay: DongOverlayGeoJson? = null,
    /** 동 빛 이미지를 만드는 데 쓰는 폴리곤([DongOverlayResult.polygonPartsByAdmCd2]). 동 오버레이를
     * 줄 때 같이 준다 — 없으면 경계선만 그려지고 면이 안 빛난다. */
    dongGlowPolygonParts: Map<String, List<DongPolygonPart>> = emptyMap(),
    /** 가운데 큰 라벨이 붙을 동. 홈에서는 지도 가운데 동이고, 튜토리얼에서는 늘 내 동네다. */
    mainDongCode: String? = null,
    mapZoom: Double = TUTORIAL_ROAD_ZOOM,
    highlight: TutorialHomeHighlight = TutorialHomeHighlight.None,
    bubbleText: String? = null,
    bubbleTailEdge: TutorialBubbleTailEdge = TutorialBubbleTailEdge.Bottom,
) {
    val mapState = rememberMapState(TUTORIAL_MAP_CENTER, mapZoom)
    var createCourseBounds by remember { mutableStateOf<Rect?>(null) }
    var summaryBounds by remember { mutableStateOf<Rect?>(null) }
    var dongSegmentBounds by remember { mutableStateOf<Rect?>(null) }
    var containerWidthPx by remember { mutableIntStateOf(0) }

    val tabItems = tutorialTabItems()

    val chrome: @Composable (measure: Boolean) -> Unit = { measure ->
        Box(modifier = Modifier.fillMaxSize()) {
            ZoomedInMapOverlay(
                dongName = dongName,
                tagLabel = tagLabel,
                ratePercent = ratePercent,
                exploredKm = exploredKm,
                totalKm = totalKm,
                selectedToggleIndex = toggleIndex,
                // 튜토리얼은 어디를 눌러도 다음으로 넘어간다 — 홈처럼 동작하지는 않는다.
                onToggleSelect = { onTap() },
                onDongClick = onTap,
                onCreateCourseClick = onTap,
                onRunStartClick = onTap,
                onMyLocationClick = onTap,
                modifier = Modifier.fillMaxSize(),
                createCourseModifier = measureBounds(measure) { createCourseBounds = it },
                summaryModifier = measureBounds(measure) { summaryBounds = it },
                toggleSegmentModifier = { index ->
                    if (index == TUTORIAL_TOGGLE_DONG) {
                        measureBounds(measure) { dongSegmentBounds = it }
                    } else {
                        Modifier
                    }
                },
            )
            RunvealTabBar(
                items = tabItems,
                selectedIndex = 0,
                onSelect = { onTap() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                    .padding(
                        horizontal = RunvealTheme.layout.marginScreen,
                        vertical = RunvealTheme.spacing.space8,
                    ),
            )
        }
    }

    val highlighted = when (highlight) {
        TutorialHomeHighlight.None, TutorialHomeHighlight.ScrimOnly -> emptyList()
        TutorialHomeHighlight.CreateCourse -> listOfNotNull(createCourseBounds)
        TutorialHomeHighlight.DongToggle -> listOfNotNull(summaryBounds, dongSegmentBounds)
    }
    // 여럿을 밝히는 단계에서도 **링과 말풍선은 하나**를 가리킨다(시안).
    val ringTarget = when (highlight) {
        TutorialHomeHighlight.None, TutorialHomeHighlight.ScrimOnly -> null
        TutorialHomeHighlight.CreateCourse -> createCourseBounds
        TutorialHomeHighlight.DongToggle -> dongSegmentBounds
    }

    mapState.mainDongCode = mainDongCode

    Box(modifier = modifier.fillMaxSize().onSizeChanged { containerWidthPx = it.width }) {
        RunvealMap(
            modifier = Modifier.fillMaxSize(),
            state = mapState,
            dongOverlay = dongOverlay,
            dongGlowPolygonParts = dongGlowPolygonParts,
            dongBoundarySourceKey = TUTORIAL_BOUNDARY_SOURCE_KEY,
        )

        // 현위치 점은 실제 위치가 아니라 시안 자리에 그린다 — 튜토리얼은 권한·GPS를 타지 않는다.
        RunvealMapMarker(
            type = RunvealMapMarkerType.Current,
            modifier = Modifier.align(Alignment.Center).offset(y = CURRENT_LOCATION_OFFSET_Y),
        )

        chrome(true)

        if (highlight != TutorialHomeHighlight.None) {
            TutorialScrim()
            // 다시 그릴 대상이 있을 때만 두 번째 copy를 올린다 — 자를 사각형이 없는데 그리면
            // 화면 전체가 스크림 위로 올라와 어두워진 효과가 사라진다.
            if (highlighted.isNotEmpty()) {
                Box(modifier = Modifier.fillMaxSize().clipToHighlights(highlighted)) { chrome(false) }
            }

            ringTarget?.let { target ->
                val density = LocalDensity.current
                // 링은 대상 크기 그대로다 — 코스 만들기는 원(52), 동네 단위 세그먼트는 알약(84x40).
                val ringSize = with(density) { target.size.toDpSize() }
                TutorialHighlightRing(
                    modifier = Modifier
                        .offset { IntOffset(target.left.roundToInt(), target.top.roundToInt()) }
                        .size(ringSize.width, ringSize.height),
                )
                if (bubbleText != null) {
                    TutorialAnchoredBubble(
                        text = bubbleText,
                        target = target,
                        containerWidthPx = containerWidthPx,
                        tailEdge = bubbleTailEdge,
                    )
                }
            }
        }
    }
}

/** [measure]일 때만 위치를 알려주는 수식어 — 두 번 그리는 copy 중 아래 것만 잰다. */
private fun measureBounds(measure: Boolean, onBounds: (Rect) -> Unit): Modifier =
    if (measure) Modifier.onGloballyPositioned { onBounds(it.boundsInParent()) } else Modifier

/** 탭바는 홈과 같은 네 칸이고 홈이 선택돼 있다. */
@Composable
fun tutorialTabItems(): List<RunvealTabItemSpec> = listOf(
    RunvealTabItemSpec(RunvealIcons.Home, stringResource(R.string.tutorial_tab_home)),
    RunvealTabItemSpec(RunvealIcons.Course, stringResource(R.string.tutorial_tab_course)),
    RunvealTabItemSpec(RunvealIcons.Record, stringResource(R.string.tutorial_tab_record)),
    RunvealTabItemSpec(RunvealIcons.My, stringResource(R.string.tutorial_tab_my)),
)
