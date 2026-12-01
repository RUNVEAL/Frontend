package com.sloth.runveal.home.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.sloth.runveal.home.HomeScreen
import com.sloth.runveal.navigation.RunVealNavigator
import com.sloth.runveal.navigation.RunVealRoute

fun NavGraphBuilder.homeGraph(navigator: RunVealNavigator) {
    composable<RunVealRoute.Home.Main> {
        HomeScreen(
            // 로그아웃하면 홈을 포함한 백스택을 전부 비우고 로그인으로 — 뒤로 눌러 돌아올 수 없어야 한다.
            onLoggedOut = { navigator.navigateClearingBackStack(RunVealRoute.Sign.SignIn) },
            // 튜토리얼은 탭 바깥이라 루트 네비게이터로 간다. 끝내면 튜토리얼 쪽이 백스택을 비우고
            // 홈으로 보내므로(tutorialGraph), MY 탭이 아니라 홈 탭에 떨어진다 — 어쩌다 한 번
            // 쓰는 길이라 "어디서 왔는지"를 라우트에 심는 값보다 그대로 두는 쪽이 싸다.
            onReplayTutorialClick = { navigator.navigate(RunVealRoute.Main.Tutorial) },
        )
    }
}
