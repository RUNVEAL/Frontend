package com.sloth.runveal.tabcourse.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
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
 * 정렬 메뉴 패널 폭. [RunvealMenu]의 기본 184dp는 더보기 메뉴(이름 수정/GPX 내보내기/삭제)에 맞춘
 * 값이라, 정렬 라벨 세 개에는 너무 넓었다 — 여기서만 좁힌다(디자인시스템 기본값은 그대로 둔다).
 *
 * 내역(전부 실측·코드값):
 * ```
 *   8 + 8  패널 좌우 패딩(RunvealMenu)
 *   8 + 8  줄 좌우 패딩(RunvealMenuItem)
 *      20  체크 아이콘(선택 안 된 줄은 같은 크기의 빈 자리)
 *      16  아이콘–라벨 간격
 *      80  라벨 자리 = 69.33(실측) + 10.67(여유)
 *  ------
 *     148  확정 폭
 * ```
 * 라벨 69.33dp는 가장 긴 "새 길 많은 순"을 `bodyMRegular`(Pretendard 400, 14sp, 자간 0)로 실제
 * 측정한 값이다(에뮬레이터 420dpi, TextMeasurer: 182px / 2.625). 나머지는 "자주 달린 순" 65.90,
 * "최근 저장순" 62.48이라 셋 다 한 줄에 들어간다.
 *
 * 여유 10.67dp는 글꼴 배율을 조금 키운 기기(약 1.15배)까지 버티는 몫이다 — `RunvealMenuItem`의
 * 라벨은 `maxLines = 1` + Ellipsis라 폭이 모자라면 줄바꿈이 아니라 뒤가 잘린다.
 */
private val MENU_WIDTH = 148.dp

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
                // 바깥에서 준 width가 [RunvealMenu] 안의 `width(184.dp)`보다 먼저(바깥에) 와서
                // 이긴다 — 안쪽 width는 바깥이 준 고정 제약에 맞춰 잘린다. 디자인시스템은 안 고쳤다.
                RunvealMenu(modifier = Modifier.width(MENU_WIDTH)) {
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
