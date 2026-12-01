package com.sloth.runveal.running.navigation

import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.sloth.runveal.navigation.RunVealRoute
import com.sloth.runveal.running.ResultScreen

/**
 * [onRecordDetailClick]은 "기록 상세보기" — 기록 탭의 상세 화면([RunVealRoute.HomeTab.RecordDetail])을
 * 그대로 재사용한다. 이 모듈이 그 화면을 모르게 **탭을 쥐고 있는 쪽(HomeScreen)이 내려준다** —
 * 두 화면이 같은 NavHost에 있어서 `feature:running`이 `feature:tab-record`를 의존할 필요가 없다.
 */
fun NavGraphBuilder.resultOverlay(onClose: () -> Unit, onRecordDetailClick: (String) -> Unit) {
    composable<RunVealRoute.HomeTab.Result>(
        // 뒤로가기/닫기로 이 화면이 사라질 때는 기본 슬라이드 대신 페이드아웃만 — 슬라이드가 어색해서.
        popExitTransition = { fadeOut() },
    ) {
        ResultScreen(
            onClose = onClose,
            onRecordDetailClick = onRecordDetailClick,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
