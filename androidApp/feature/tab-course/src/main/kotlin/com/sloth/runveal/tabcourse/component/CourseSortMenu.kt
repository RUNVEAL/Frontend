package com.sloth.runveal.tabcourse.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.sloth.runveal.designsystem.RunvealIcons
import com.sloth.runveal.designsystem.component.overlay.RunvealMenu
import com.sloth.runveal.designsystem.component.overlay.RunvealMenuItem
import com.sloth.runveal.tabcourse.contract.CourseSortOrder

/** 헤더와 메뉴 사이 간격 — 더보기 메뉴와 같은 값이다. */
private val MENU_ANCHOR_GAP = 4.dp

/**
 * 고르지 **않은** 줄에 쓰는 빈 아이콘.
 *
 * [RunvealMenuItem]은 아이콘이 필수라 비울 수 없는데, 디자인시스템은 고치지 않는다는 전제라
 * (선택 상태 개념 자체가 없다) 같은 크기의 빈 벡터를 넣어 자리만 맞춘다 — 고른 줄에만 체크가
 * 보이고 라벨 왼쪽 선은 세 줄이 같다.
 */
private val BlankIcon = ImageVector.Builder(
    defaultWidth = 20.dp,
    defaultHeight = 20.dp,
    viewportWidth = 20f,
    viewportHeight = 20f,
).build()

/**
 * "저장한 코스" 섹션 머리 + 정렬 선택 메뉴.
 *
 * 헤더([SavedCourseSectionHeader])는 라벨과 화살표만 그리고, 눌렀을 때 뜨는 메뉴는 여기서 맡는다 —
 * 같은 화면의 더보기 메뉴([CourseMoreMenuIcon])와 같은 구조다(Popup + [RunvealMenu]).
 *
 * 메뉴는 헤더 **전체**를 기준으로 자리를 잡는다. 위치 제공자가 오른쪽 끝을 기준에 맞추는데
 * ([MenuBelowAnchorPositionProvider]) 정렬 라벨이 헤더 오른쪽 끝에 있어서, 결과적으로 라벨 바로
 * 아래에 뜬다.
 */
@Composable
internal fun SavedCourseSortHeader(
    title: String,
    sortOrder: CourseSortOrder,
    onSortOrderChange: (CourseSortOrder) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    val gapPx = with(LocalDensity.current) { MENU_ANCHOR_GAP.roundToPx() }
    val positionProvider = remember(gapPx) { MenuBelowAnchorPositionProvider(gapPx) }

    Box(modifier = modifier.fillMaxWidth()) {
        SavedCourseSectionHeader(
            title = title,
            sortLabel = stringResource(sortOrder.labelRes),
            onSortClick = { isMenuOpen = true },
        )

        if (isMenuOpen) {
            val closeMenu = { isMenuOpen = false }
            Popup(
                popupPositionProvider = positionProvider,
                onDismissRequest = closeMenu,
                // focusable이어야 바깥 탭·뒤로가기로 닫힌다.
                properties = PopupProperties(focusable = true),
            ) {
                RunvealMenu {
                    CourseSortOrder.entries.forEach { order ->
                        RunvealMenuItem(
                            label = stringResource(order.labelRes),
                            icon = if (order == sortOrder) RunvealIcons.Check else BlankIcon,
                            onClick = {
                                closeMenu()
                                onSortOrderChange(order)
                            },
                        )
                    }
                }
            }
        }
    }
}
