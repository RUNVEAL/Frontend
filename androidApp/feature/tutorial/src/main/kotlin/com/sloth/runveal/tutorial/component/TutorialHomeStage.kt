package com.sloth.runveal.tutorial.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import com.sloth.runveal.core.map.DongOverlayGeoJson
import com.sloth.runveal.core.map.LocalMapOverlayBottomInset
import com.sloth.runveal.core.map.LocalMapState
import com.sloth.runveal.core.map.MapLayerSpec
import com.sloth.runveal.core.map.MapLayers
import com.sloth.runveal.core.map.MapOverlayLevel
import com.sloth.runveal.core.map.buildVisitedRoadGeoJson
import com.sloth.runveal.designsystem.RunvealIcons
import com.sloth.runveal.designsystem.component.map.RunvealMapMarker
import com.sloth.runveal.designsystem.component.map.RunvealMapMarkerType
import com.sloth.runveal.designsystem.component.navigation.RunvealTabBar
import com.sloth.runveal.designsystem.component.navigation.RunvealTabItemSpec
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.dong.DongPolygonPart
import com.sloth.runveal.feature.tutorial.R
import com.sloth.runveal.map.LatLon
import com.sloth.runveal.map.MapConfig
import com.sloth.runveal.tabhome.component.ZoomedInMapOverlay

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

/**
 * 홈 화면 단계(TU_01 · TU_05 · TU_06 · TU_07)가 공통으로 쓰는 무대.
 *
 * **홈 화면을 베끼지 않고 [ZoomedInMapOverlay]를 그대로 가져다 쓴다** — 튜토리얼에서 본 모양이
 * 앱에 그대로 있어야 가르친 게 맞아떨어지고, 복사해 두면 홈이 바뀔 때 조용히 갈린다.
 *
 * 강조·스크림·말풍선은 [TutorialSpotlight]가 맡는다(단계마다 같은 틀이라 거기 모았다).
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
    /** 동 빛 이미지를 만드는 데 쓰는 폴리곤. 동 오버레이를 줄 때 같이 준다 — 없으면 경계선만
     * 그려지고 면이 안 빛난다. */
    dongGlowPolygonParts: Map<String, List<DongPolygonPart>> = emptyMap(),
    /** 가운데 큰 라벨이 붙을 동. 홈에서는 지도 가운데 동이고, 튜토리얼에서는 늘 내 동네다. */
    mainDongCode: String? = null,
    mapZoom: Double = TUTORIAL_ROAD_ZOOM,
    /** 지도에 금색으로 깔 "오늘 달린 길" — TU_05가 러닝을 끝내고 돌아온 자리라 코스 A 전체를 준다.
     * 비어 있으면 아무것도 안 그리고 카메라도 [TUTORIAL_MAP_CENTER] 고정이다. */
    runPath: List<LatLon> = emptyList(),
    scrim: Boolean = false,
    highlightKeys: List<String> = emptyList(),
    ringKey: String? = null,
    bubbleText: AnnotatedString? = null,
    bubbleKey: String? = null,
    bubbleTailEdge: TutorialBubbleTailEdge = TutorialBubbleTailEdge.Bottom,
    bubbleTarget: Rect? = null,
) {
    val mapState = LocalMapState.current
    mapState.mainDongCode = mainDongCode
    // 튜토리얼은 현위치를 안 탄다 — 가짜 데이터의 "내 동네"를 그대로 가리키므로 꼬리표도 그 문구다
    // (실제 홈은 현위치로 뽑혔는지에 따라 "현위치"가 되기도 한다 — [MapState.mainDongTag] 주석).
    mapState.mainDongTag = mainDongCode?.let { stringResource(R.string.tutorial_tag_my_dong) }
    // 공유 지도에 이 단계의 모습을 선언한다. 카메라는 **어두운 동안** 꽂는다 — 애니메이션으로
    // 옮기면 300ms짜리 이동이 밝아진 뒤까지 이어져 지도가 혼자 날아가는 게 보인다.
    TutorialMapSetup(
        dongOverlay = dongOverlay,
        dongGlowPolygonParts = dongGlowPolygonParts,
        mainDongCode = mainDongCode,
        // 달린 길을 깔 때만 **길 단위**라고 알린다. 코스 A를 다 담으면 줌이 13.9까지 내려가는데
        // (실측), 보기 단위를 안 주면 그 선은 "줌 14 이상에서만 보이는 레이어"로 취급돼 통째로
        // 사라진다 — 화면의 토글이 가리키는 대로 길 단위라고 말해 주면 줌아웃에서도 남는다.
        // 선이 없는 단계는 예전대로 null이다(TU_06의 동 경계가 길 단위에 숨지 않게).
        overlayLevel = if (runPath.size >= 2) MapOverlayLevel.Road else null,
    )
    // 달린 길이 있으면 **그게 다 보이게** 맞춘다 — 코스 A는 성수동 중심에서 서쪽으로 1.2km
    // 벗어나 있어서, 고정 카메라로 두면 화면 밖으로 나간다(실측). 없으면 늘 보던 자리 그대로.
    LaunchedEffect(mapZoom, runPath) {
        if (runPath.size >= 2) {
            mapState.focusOnBounds(
                points = runPath,
                horizontalPadding = RunvealTheme.layout.marginScreen,
                topPadding = TutorialStyle.homeRunPathTopPadding,
                bottomPadding = TutorialStyle.homeRunPathBottomPadding,
                // 어두운 동안 꽂는다 — 밝아진 뒤까지 날아가면 지도가 혼자 움직이는 게 보인다.
                animated = false,
            )
        } else {
            mapState.moveTo(TUTORIAL_MAP_CENTER, mapZoom, animated = false)
        }
    }
    val tabItems = tutorialTabItems()

    TutorialSpotlight(
        onTap = onTap,
        modifier = modifier,
        scrim = scrim,
        highlightKeys = highlightKeys,
        ringKey = ringKey,
        bubbleText = bubbleText,
        bubbleKey = bubbleKey,
        bubbleTailEdge = bubbleTailEdge,
        bubbleTarget = bubbleTarget,
    ) { measure ->
        // 안쪽 Box가 BoxScope를 덮어쓰므로 측정 수식어는 명시적 수신자로 부른다.
        val anchors = this
        if (measure) {
            // 달린 길 — TU_04가 쓰던 것과 같은 레이어라 금색 + 글로우가 그대로 나온다. 에셋
            // 좌표를 **그대로** 넘긴다(솎거나 단순화하면 도로에서 벗어난다).
            MapLayers(MapLayerSpec(MapConfig.SOURCE_LIVE_RUN_NEW, buildVisitedRoadGeoJson(listOf(runPath))))
            // 현위치 점은 실제 위치가 아니라 시안 자리에 그린다 — 튜토리얼은 권한·GPS를 타지 않는다.
            // 두 번째 copy에는 안 그린다(강조 영역만 남기고 잘릴 뿐이다).
            RunvealMapMarker(
                type = RunvealMapMarkerType.Current,
                modifier = Modifier.align(Alignment.Center).offset(y = CURRENT_LOCATION_OFFSET_Y),
            )
        }

        Box(modifier = Modifier.fillMaxSize()) {
            // 하단 컨트롤 줄을 들어올리는 건 앱이 이미 가진 장치를 그대로 쓴다 — 홈에서 위치 안내
            // 배너가 탭바 위에 얹힐 때 쓰는 값이다.
            CompositionLocalProvider(LocalMapOverlayBottomInset provides TutorialStyle.homeBottomLift) {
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
                createCourseModifier = anchors.measure(TutorialAnchors.CREATE_COURSE, measure),
                createCourseIconModifier = anchors.measure(TutorialAnchors.CREATE_COURSE_ICON, measure),
                summaryModifier = anchors.measure(TutorialAnchors.SUMMARY, measure),
                toggleSegmentModifier = { index ->
                    if (index == TUTORIAL_TOGGLE_DONG) {
                        anchors.measure(TutorialAnchors.DONG_SEGMENT, measure)
                    } else {
                        Modifier
                    }
                },
            )
            }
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
                    )
                    .padding(bottom = TutorialStyle.homeBottomLift),
            )
        }
    }
}

/** 탭바는 홈과 같은 네 칸이고 홈이 선택돼 있다. */
@Composable
fun tutorialTabItems(): List<RunvealTabItemSpec> = listOf(
    RunvealTabItemSpec(RunvealIcons.Home, stringResource(R.string.tutorial_tab_home)),
    RunvealTabItemSpec(RunvealIcons.Course, stringResource(R.string.tutorial_tab_course)),
    RunvealTabItemSpec(RunvealIcons.Record, stringResource(R.string.tutorial_tab_record)),
    RunvealTabItemSpec(RunvealIcons.My, stringResource(R.string.tutorial_tab_my)),
)
