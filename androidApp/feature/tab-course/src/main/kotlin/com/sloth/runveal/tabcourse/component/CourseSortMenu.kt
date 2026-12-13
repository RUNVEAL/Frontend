package com.sloth.runveal.tabcourse.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.sloth.runveal.designsystem.component.overlay.RunvealMenu
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.tabcourse.contract.CourseSortOrder

/**
 * 정렬 Row 아래 → 메뉴 top 간격. **보이는 값 그대로 8이다.**
 *
 * [MenuBelowAnchorPositionProvider]가 앵커(= 정렬 Row를 감싼 Box, 곧 헤더 Row) 바닥에 이 값을
 * 더하는데, 정렬 라벨+chevron Row가 헤더 Row(`height(24.dp)`) 안에서 `Alignment.Bottom`이라
 * **바닥이 헤더 바닥과 같다** — 사이에 남는 몫이 없어서 코드값이 곧 보이는 간격이다.
 * (정렬 Row 자체는 20dp다: `bodyMSemibold`의 lineHeight 20sp가 chevron 16dp보다 커서 높이를
 * 정한다. chevron 아이콘 **상자** 기준으로 재면 `CenterVertically` 몫 2dp가 더 붙어 10dp다.)
 *
 * **더보기 메뉴와는 이제 값이 다르다** — 그쪽([CourseMoreMenuIcon])은 4 그대로고, 정렬만 8로
 * 올렸다(2026-12-14 사용자 지시). 같은 값으로 맞추려고 되돌리지 마라.
 */
private val MENU_ANCHOR_GAP = 8.dp

/**
 * 정렬 메뉴 패널 크기. [RunvealMenu]의 기본 184dp는 더보기 메뉴(이름 수정/GPX 내보내기/삭제)에
 * 맞춘 값이라 정렬 라벨 세 개에는 너무 넓었다 — 여기서만 좁힌다(디자인시스템 기본값은 그대로 둔다).
 *
 * 108 × 148과 패딩(좌우 16 / 상하 8)은 시안 확정값이고, 안쪽 수치는 전부 여기서 떨어진다:
 * ```
 *  세로 148 − 패딩 8+8  = 132  ->  줄 3개 ÷ 3 = 줄 높이 44 ([MENU_ROW_HEIGHT])
 *  가로 108 − 패딩 16+16 = 76  ->  라벨 자리 76
 * ```
 * **폭만 준다.** 세로 148은 코드에 박지 않는다 — [RunvealMenu]는 Column이라 44 × 3 + 패딩 8+8로
 * 저절로 148이 된다. 박아 두면 같은 숫자를 두 군데서 관리하게 되고, 줄 높이를 고쳤을 때 둘이
 * 어긋난다.
 *
 * **좌우 16은 패널 8 + 줄 8로 나눠 만든다.** [RunvealMenu]가 패딩을 `space8` 하나로 상하좌우에
 * 주고 있어 좌우만 16으로 못 키운다 — 디자인시스템을 고치는 대신 [SortMenuRow]에 좌우 8을 더해
 * 합을 16으로 맞춘다. 그래서 누름 하이라이트는 패널 패딩 안쪽 전체(92)를 덮고 글자만 8 더 들어간다.
 *
 * 라벨은 76 안에 들어간다(Pretendard otf를 cmap→hmtx로 읽어 14sp·자간 0으로 환산):
 * ```
 *               Regular   SemiBold
 *  최근 저장순     64.01      63.82
 *  자주 달린 순     67.53      67.14
 *  새 길 많은 순    71.04      70.46   <- 가장 긴 것
 * ```
 * 한글은 글리프 어드밴스가 거의 고정이라 **SemiBold가 Regular보다 오히려 좁다** — 선택된 줄이
 * semibold로 굵어져도 폭은 안 늘어난다. 기준은 더 넓은 Regular 71.04이고 여유는 4.96dp다.
 * (iOS가 같은 폰트를 독립적으로 재서 71.04pt를 얻었다 — 소수점까지 일치한다. 기기에서
 * `TextMeasurer`로 잰 값은 69.33dp로 1.71 더 작다. 셰이핑·커닝이 반영된 차이라 실제로는 더 여유롭다.)
 *
 * 글꼴 배율과의 관계(이미 재 둔 값이니 다시 재지 말 것). `fontSize`가 `sp`라 시스템 글꼴 크기를
 * 키우면 라벨만 커지고 패널 108dp는 안 커진다. `maxLines = 1` + Ellipsis라 넘치면 줄바꿈이 아니라
 * 뒤가 잘린다:
 * ```
 *  라벨 자리 76  ->  약 1.10배부터 잘린다 (76 ÷ 69.33)
 *  라벨 자리 92  ->  약 1.33배까지 버텼다 (이전 패딩 8+8일 때)
 * ```
 * 1.15배("크게")에서는 3.73dp 넘친다. **이 사양은 그걸 알고 고른 것이다**(2026-12-14) — 기본
 * 배율에서 들어가는 쪽을 택했다. iOS는 같은 76이어도 사정이 다르다: `RunvealTextStyle.font`가
 * `.custom(name, fixedSize:)`라 기기 텍스트 크기 설정을 아예 안 따라서 14pt가 고정이다. 양쪽
 * 숫자가 같다고 같은 안전 범위로 읽으면 안 된다.
 */
private val MENU_WIDTH = 108.dp

/** 줄 좌우 패딩. 패널 패딩 8과 합쳐 확정값 16을 만든다([MENU_WIDTH] 주석 참고). */
private val MENU_ROW_HORIZONTAL_PADDING = 8.dp

/**
 * 정렬 줄 높이. 디자인시스템 `RunvealMenuItem`의 48이 아니라 **44**인 건 임의로 줄인 게 아니라
 * 확정 치수인 패널 세로 148에서 역산한 값이다 — 148 − 패딩 16 = 132, ÷ 3줄 = 44.
 *
 * 그래서 **이 값을 바꾸면 패널 세로가 같이 틀어진다**(세로는 따로 안 박고 내용이 정한다 —
 * [MENU_WIDTH] 주석 참고). 48로 되돌리면 패널이 160이 된다.
 */
private val MENU_ROW_HEIGHT = 44.dp

/**
 * "저장한 코스" 섹션 머리 + 정렬 선택 메뉴.
 *
 * 헤더([SavedCourseSectionHeader])는 라벨과 화살표만 그리고, 눌렀을 때 뜨는 메뉴는 여기서 맡는다 —
 * 같은 화면의 더보기 메뉴([CourseMoreMenuIcon])와 같은 구조다(Popup + [RunvealMenu]).
 *
 * 메뉴는 헤더 **전체**를 기준으로 자리를 잡는다. 위치 제공자가 오른쪽 끝을 기준에 맞추는데
 * ([MenuBelowAnchorPositionProvider]) 정렬 라벨이 헤더 오른쪽 끝에 있어서, 결과적으로 라벨 바로
 * 아래에 뜬다.
 *
 * 줄은 디자인시스템의 `RunvealMenuItem`이 아니라 [SortMenuRow]로 직접 그린다 — 그 컴포넌트는
 * 높이 48 고정에 좌우 패딩 8이 붙어 있어 확정 치수(줄 높이 44, 라벨 인셋 8)가 안 나온다. 한 화면
 * 때문에 디자인시스템에 높이·패딩·아이콘을 파라미터로 뚫지 않는다. 패널([RunvealMenu])은
 * radius 16·배경·테두리·패딩 8을 그대로 주므로 손대지 않고 쓴다.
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
                        SortMenuRow(
                            label = stringResource(order.labelRes),
                            selected = order == sortOrder,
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

/**
 * 정렬 메뉴 한 줄 — 라벨 하나뿐이다(아이콘 없음, 좌우 패딩 [MENU_ROW_HORIZONTAL_PADDING],
 * 높이 [MENU_ROW_HEIGHT]).
 *
 * **선택 표시는 글자 색과 굵기다.** 예전엔 고른 줄에 체크 아이콘을 그렸는데, 그 아이콘과 고르지
 * 않은 줄의 빈 자리가 메뉴를 넓히기만 해서 아이콘 슬롯째 뺐다 — 체크가 하던 선택 표시를 색
 * (`text.primary` / `text.tertiary`)과 굵기(`bodyMSemibold` / `bodyMRegular`)가 이어받는다.
 *
 * `semantics`의 `selected`를 지우지 마라. 색과 굵기는 **둘 다 시각 채널**이라 색각 이상이나 고대비
 * 모드에서는 전달이 약해지고, TalkBack에는 애초에 어느 쪽도 전달되지 않는다 — 이 한 줄이 없으면
 * 지금 어느 정렬이 걸려 있는지 알 방법이 없어진다(체크가 있던 시절에도 시맨틱은 비어 있었다).
 *
 * 누름 반응은 `RunvealMenuItem`과 같은 모양·같은 토큰이다. 디자인시스템의 `runvealPressOverlay`가
 * `internal`이라 가져다 쓸 수 없어 같은 한 줄(`pressed`일 때만 배경)을 여기 둔다. 하이라이트는
 * 패널 패딩 안쪽 전체(92)를 덮는다 — 좌우 패딩은 하이라이트 **안쪽**에 들어가므로 글자만 8 더
 * 들어가고 눌린 영역은 줄 전체가 된다.
 */
@Composable
private fun SortMenuRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RunvealTheme.colors
    val shape = RunvealTheme.shapes.radius8
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MENU_ROW_HEIGHT)
            .clip(shape)
            .then(if (pressed) Modifier.background(colors.state.pressedOnSurface, shape) else Modifier)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = MENU_ROW_HORIZONTAL_PADDING),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            label,
            style = with(RunvealTheme.typography) { if (selected) bodyMSemibold else bodyMRegular },
            color = if (selected) colors.text.primary else colors.text.tertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
