package com.sloth.runveal.onboarding.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.sloth.runveal.navigation.RunVealNavigator
import com.sloth.runveal.navigation.RunVealRoute
import com.sloth.runveal.onboarding.OnboardingScreen

fun NavGraphBuilder.onboardingGraph(navigator: RunVealNavigator) {
    composable<RunVealRoute.Main.Onboarding> {
        OnboardingScreen(
            // 온보딩 다음은 튜토리얼이다(스플래시 분기와 같은 순서 — `resolveStartDestination`).
            // 한 번만 보는 화면이라 백스택에서 치운다 — 뒤로 눌러 돌아오면 안 된다.
            onFinished = { navigator.navigateClearingBackStack(RunVealRoute.Main.Tutorial) },
        )
    }
}
