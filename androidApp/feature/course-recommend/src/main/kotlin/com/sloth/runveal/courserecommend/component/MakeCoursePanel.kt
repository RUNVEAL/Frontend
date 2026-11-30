package com.sloth.runveal.courserecommend.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sloth.runveal.designsystem.RunvealIcons
import com.sloth.runveal.designsystem.component.button.RunvealButton
import com.sloth.runveal.designsystem.component.button.RunvealButtonSize
import com.sloth.runveal.designsystem.component.button.RunvealButtonStyle
import com.sloth.runveal.designsystem.component.button.RunvealIconButton
import com.sloth.runveal.designsystem.component.button.RunvealIconButtonSize
import com.sloth.runveal.designsystem.component.input.RunvealChipCondition
import com.sloth.runveal.designsystem.component.input.RunvealChipConditionIcon
import com.sloth.runveal.designsystem.component.input.RunvealChipDropdown
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.feature.courserecommend.R

/**
 * 홈 하단에 뜨는 코스 만들기 패널 — 출발/도착 설정, 거리·조건 칩, 경로 추천 받기 버튼.
 * [onMyLocationClick]을 주면 패널 우측 상단 바로 위에 "내 위치" 아이콘 버튼이 떠 있는 형태로 추가된다
 * (`RunvealHomeBottomPanel`과 같은 자리·같은 방식 — 패널 바깥, 위로 띄운다).
 */
/**
 * 패널 배경 불투명도 — 토큰(`surface.default`)의 50%보다 진하다.
 *
 * **지도 위에 뜨는 패널인데 Android에서는 뒤를 흐리게 할 수 없다.** `Modifier.blur`와
 * `View.setRenderEffect`는 자기 내용만 흐리고, 창 뒤 블러는 같은 창 안의 지도를 대상으로 하지
 * 않는다. 지도가 `SurfaceView`라 Compose 레이어로 캡처되지도 않는다. 그래서 **흐림 대신 불투명도로**
 * 지도가 덜 비치게 한다.
 *
 * **토큰을 고치지 않는 이유**: `surface.default`는 입력창·카드·목록·탭바·다이얼로그 등 열 곳 넘게
 * 쓰고(자동 생성 토큰이라 iOS까지 같이 바뀐다), 그쪽은 지도 위가 아니라 지금 값이 맞다. 여기만
 * 덮는 게 맞는 범위다.
 */
private const val PANEL_BACKGROUND_ALPHA = 0.75f

/** "내 위치" 버튼이 차지하는 칸(터치 영역)과, 보이는 원(44)과의 차이. */
private val MY_LOCATION_TOUCH_SIZE = 48.dp
private val MY_LOCATION_TOUCH_INSET = 2.dp

/**
 * 출발·도착 앞에 붙는 점. 원본 SVG가 8x8이었는데 **24x24로 정규화해 두고 여기서 8dp로 그린다** —
 * iOS 아이콘 렌더러가 viewBox를 안 읽고 24를 가정해서(RunvealIconSpec.viewBox) 8x8 SVG는 캔버스
 * 좌상단에 1/3 크기로 찍힌다. 보이는 크기는 원본과 같다.
 */
private val ROUTE_DOT_SIZE = 8.dp

/**
 * [RouteSettingRow] 안에서 **라벨 글자가 시작하는 위치** — Row 바깥 변 기준이다.
 *
 * Row가 `padding(horizontal = space4)`를 두고, 그 안에 점([ROUTE_DOT_SIZE])이 먼저 오고,
 * `spacedBy(space8)`로 라벨과 떨어진다. 그래서 `space4 + 8 + space8 = 20`이다.
 *
 * 구분선은 그 Row의 **형제**라 Row의 좌우 패딩을 물려받지 않는다 — 같은 자리에 맞추려면 이 값을
 * 직접 들여써야 한다. **토큰에서 계산한다** — 20을 박아 두면 Row의 패딩이나 점 크기가 바뀔 때
 * 선만 어긋난다.
 */
private val routeRowLabelStart: Dp
    @Composable
    get() = RunvealTheme.spacing.space4 + ROUTE_DOT_SIZE + RunvealTheme.spacing.space8

@Composable
fun MakeCoursePanel(
    startLocation: String,
    endLocation: String,
    distanceLabel: String,
    avoidVisitedPreferred: Boolean,
    onStartLocationClick: () -> Unit,
    onEndLocationClick: () -> Unit,
    onDistanceClick: () -> Unit,
    onAvoidVisitedPreferredChange: (Boolean) -> Unit,
    onFilterClick: () -> Unit,
    onRecommendClick: () -> Unit,
    modifier: Modifier = Modifier,
    endLocationIsDefault: Boolean = true,
    selectedFilterCount: Int = 0,
    recommendEnabled: Boolean = true,
    onMyLocationClick: (() -> Unit)? = null,
) {
    val colors = RunvealTheme.colors
    val shape = RunvealTheme.shapes.radius32

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.surface.default.copy(alpha = PANEL_BACKGROUND_ALPHA), shape)
                .border(1.dp, colors.border.default, shape)
                .padding(start = 6.dp, top = RunvealTheme.spacing.space16, end = 6.dp, bottom = 6.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
            ) {
                RouteSettingRow(
                    label = "출발",
                    icon = RunvealIcons.Dot,
                    // 출발점은 **금색으로 채운** 원이라 SVG 색(#F2E096 = gold200)을 그대로 쓴다.
                    // 틴트로 덮지 않는 이유: 이 값에 맞는 의미 토큰이 없다. 아이콘 영역에는
                    // primary/on-accent/tertiary뿐이고 금색이 없으며, 같은 값인 semantic은
                    // accent.glow("글로우")와 map.road-explored·map.boundary(지도용)뿐이다.
                    // text.accent는 gold100(#FBEFBC)으로 아예 다른 금색이다.
                    iconTint = Color.Unspecified,
                    location = startLocation,
                    locationColor = colors.text.primary,
                    onClick = onStartLocationClick,
                )
                // 선은 **라벨 글자부터** 시작한다(점 아래로는 안 깔린다) — 왼쪽 끝을 "출발"/"도착"
                // 글자 시작점에 맞춘다. 오른쪽은 그대로 끝까지다(chevron 끝).
                Box(
                    modifier = Modifier
                        .padding(start = routeRowLabelStart)
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colors.border.default),
                )
                RouteSettingRow(
                    label = "도착",
                    icon = RunvealIcons.EmptyDot,
                    // 도착점은 **테두리만 있는** 원이다 — SVG의 #F4EEEA가 곧 icon.primary(neutral50)라
                    // 값이 같고, 아이콘 색은 토큰으로 두는 게 이 저장소 방식이다.
                    iconTint = colors.icon.primary,
                    location = endLocation,
                    locationColor = if (endLocationIsDefault) colors.text.secondary else colors.text.primary,
                    onClick = onEndLocationClick,
                )
            }

            // 도착 줄과 칩 사이를 따로 띄우지 않는다 — [RouteSettingRow]가 아래로 16을 이미 갖고
            // 있어서, 여기서 또 띄우면 보이는 간격이 32가 된다(시안은 16).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space8),
            ) {
                RunvealChipDropdown(label = distanceLabel, onClick = onDistanceClick)
                RunvealChipCondition(
                    checked = avoidVisitedPreferred,
                    onCheckedChange = onAvoidVisitedPreferredChange,
                    label = "안 가본 길 우선",
                )
                RunvealChipCondition(
                    checked = selectedFilterCount > 0,
                    onCheckedChange = { onFilterClick() },
                    icon = RunvealChipConditionIcon.Filter,
                    label = if (selectedFilterCount > 0) selectedFilterCount.toString() else null,
                )
            }

            Spacer(Modifier.height(RunvealTheme.spacing.space16))

            RunvealButton(
                label = "경로 추천 받기",
                onClick = onRecommendClick,
                style = RunvealButtonStyle.Gold,
                size = RunvealButtonSize.L,
                fillWidth = true,
                enabled = recommendEnabled,
            )
        }

        if (onMyLocationClick != null) {
            // 시안(B0)은 패널 위 16, 화면 오른쪽에서 16 떨어진 M(44) 버튼이다. 버튼이 차지하는 칸은
            // 터치 영역(48)이라 보이는 원보다 사방 2 크다 — 그만큼 빼서 보이는 간격을 맞춘다.
            RunvealIconButton(
                icon = RunvealIcons.Locate,
                contentDescription = stringResource(R.string.course_create_my_location_content_description),
                onClick = onMyLocationClick,
                size = RunvealIconButtonSize.M,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(y = -(MY_LOCATION_TOUCH_SIZE + RunvealTheme.spacing.space16 - MY_LOCATION_TOUCH_INSET))
                    .padding(end = RunvealTheme.spacing.space4),
            )
        }
    }
}

@Preview
@Composable
private fun MakeCoursePanelPreview() {
    RunvealTheme {
        MakeCoursePanel(
            startLocation = "현위치",
            endLocation = "출발지로 돌아오기",
            distanceLabel = "5km",
            avoidVisitedPreferred = true,
            onStartLocationClick = {},
            onEndLocationClick = {},
            onDistanceClick = {},
            onAvoidVisitedPreferredChange = {},
            onFilterClick = {},
            onRecommendClick = {},
            onMyLocationClick = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun RouteSettingRow(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    location: String,
    locationColor: Color,
    onClick: () -> Unit,
) {
    val colors = RunvealTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = RunvealTheme.spacing.space4, vertical = RunvealTheme.spacing.space16),
        horizontalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            // SVG에도 색이 박혀 있지만 쓰는 자리에서 토큰으로 덮는다 — 이 저장소 방식이고 iOS도 같다.
            tint = iconTint,
            modifier = Modifier.size(ROUTE_DOT_SIZE),
        )
        Text(
            label,
            style = RunvealTheme.typography.bodyMRegular,
            color = colors.text.tertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            location,
            style = RunvealTheme.typography.labelButton,
            color = locationColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = RunvealIcons.Chevron,
            contentDescription = null,
            tint = colors.icon.primary,
            modifier = Modifier.size(16.dp),
        )
    }
}
