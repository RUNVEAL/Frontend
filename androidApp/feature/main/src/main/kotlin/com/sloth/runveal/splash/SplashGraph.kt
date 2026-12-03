package com.sloth.runveal.splash

import android.util.Log
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.navOptions
// TODO(로그인 도입): resolveStartDestination의 주석을 되살릴 때 같이 푼다.
// import com.sloth.runveal.auth.AuthProvider
// import com.sloth.runveal.auth.state.AuthState
import com.sloth.runveal.core.map.DongOverlayHolder
import com.sloth.runveal.core.map.loadDongOverlayBundle
import com.sloth.runveal.data.local.RunvealDatabaseProvider
import com.sloth.runveal.navigation.RunVealNavigator
import com.sloth.runveal.navigation.RunVealRoute
import com.sloth.runveal.network.meta.MetaApi
import com.sloth.runveal.network.meta.MetaHolder
import com.sloth.runveal.tutorial.TutorialStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 스플래시를 최소한 이만큼은 보여 준다. **여기서 기다리는 건 이제 이 값 하나뿐이다** — 예전에는
 * `/meta`가 끝나기를 기다렸는데, 서버가 꺼진 게 아니라 **붙었는데 응답이 없으면** 읽기 상한
 * 10초를 꽉 쓴다(실측 10.5초, 응답이 찔끔씩 오면 `requestTimeoutMillis` 30초까지). 그 뒤에
 * 최소 노출 2초가 더 붙어 스플래시만 12.5초였다.
 *
 * 800ms인 건 기다릴 게 없어지니 그냥 두면 로고가 번쩍 스치기 때문이다.
 */
private const val SPLASH_MINIMUM_MILLIS = 800L

/** 동 오버레이 사전 생성을 기다려 주는 상한. 넘기면 그냥 홈으로 보내고, 다 만들어지는 대로
 * [DongOverlayHolder]를 통해 지도에 얹힌다 — 동이 늦게 뜨는 건 참을 만하지만 스플래시에 오래
 * 잡아 두는 건 아니다. */
private const val OVERLAY_WARM_UP_TIMEOUT_MILLIS = 8000L
private const val TAG = "SplashGraph"

/** 스플래시를 떠나도 끝까지 가야 하는 작업용. 화면 스코프에서 띄우면 넘어가는 순간 취소된다. */
private val metaScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

internal fun NavGraphBuilder.splashGraph(navigator: RunVealNavigator) {
    composable<RunVealRoute.Main.Splash> {
        val context = LocalContext.current

        LaunchedEffect(Unit) {
            // 앱 실행 시 1번 — docs/api/API.md §3.1/§9. **쏘고 기다리지 않는다**: 받아서
            // [MetaHolder]에 두기만 하면 되고, 쓰는 쪽(코스 추천·러닝·지도 동기화)은 전부 "아직
            // 안 채워졌으면" 경로를 자기 안에 갖고 있다. 기다리던 시절에는 응답 없는 서버 하나가
            // 스플래시를 10초 넘게 붙잡았다([SPLASH_MINIMUM_MILLIS] 주석).
            //
            // **화면 스코프가 아니라 앱 스코프에서 띄운다** — 여기서 `launch`하면 800ms 뒤 화면을
            // 떠나는 순간 취소돼 홀더가 영영 비고, 그러면 홈 지도가 늘 번들 에셋으로 떨어진다
            // (DongAssetRepository.syncFromServer가 홀더를 5초 기다리다 포기한다).
            metaScope.launch {
                try {
                    val meta = MetaApi().fetchMeta()
                    MetaHolder.publish(meta)
                    Log.i(TAG, "GET /api/v1/meta ok — mapVersion=${meta.mapVersions.current}")
                } catch (e: Exception) {
                    Log.w(TAG, "GET /api/v1/meta failed", e)
                }
            }

            // 홈 지도의 동/시군구/시도 오버레이를 여기서 미리 만든다 — 전국 경계 geoJSON 파싱과 동별
            // 탐험률 집계에 몇 초가 걸려서, 홈에 들어간 뒤에 시작하면 빈 지도를 보다가 뒤늦게 동이
            // 떠오른다. 서버 지도 파일을 쓸지 번들 에셋으로 갈지는 loadDongOverlayBundle 안에서
            // MetaHolder를 잠깐 기다려 보고 정한다 — /meta와 경주가 되지만 그건 예전부터 그랬다.
            val overlayWarmUp = launch {
                try {
                    DongOverlayHolder.publish(loadDongOverlayBundle(context, builtForTrackId = null))
                } catch (e: Exception) {
                    Log.w(TAG, "동 오버레이 사전 생성 실패 — 홈에서 다시 시도한다", e)
                }
            }

            val startDestination = resolveStartDestination()
            // 바로 홈으로 갈 때만 지도 오버레이를 기다린다 — 온보딩·로그인을 거쳐 갈 거면 그 사이에
            // 만들어진다.
            val goingHome = startDestination == RunVealRoute.Home.Main

            // 로고가 번쩍 스치지 않을 만큼만 보여 준다 — 무엇이 끝나기를 기다리는 시간이 아니다.
            delay(SPLASH_MINIMUM_MILLIS)

            if (goingHome) {
                // 오버레이가 준비될 때까지(상한까지) 기다렸다 홈으로 넘어간다 — 빈 지도로 들어갔다가
                // 동이 뒤늦게 떠오르는 걸 막는 값이라 그대로 둔다.
                withTimeoutOrNull(OVERLAY_WARM_UP_TIMEOUT_MILLIS) { overlayWarmUp.join() }
            }
            // 튜토리얼로 갈 때는 홈 지도 오버레이를 기다리지 않는다 — 지도를 바로 보여줄 것도 아닌데
            // 스플래시에 몇 초를 더 붙잡아 둘 이유가 없다. 사전 생성은 이 화면을 떠날 때 취소되고,
            // 튜토리얼을 지나 홈에 들어가면 HomeScreen이 (홀더가 비어 있으니) 다시 만든다.

            navigator.navigate(
                route = startDestination,
                navOptions = navOptions {
                    popUpTo<RunVealRoute.Main.Splash> { inclusive = true }
                },
            )
        }

        SplashScreen()
    }
}

/**
 * 스플래시가 넘어갈 첫 화면.
 *
 * TODO(로그인 도입): **1차 출시는 로그인 없이 나간다** — 지금은 토큰을 보지 않고 무조건 홈으로
 *  보낸다. 로그인을 켤 때는 아래 주석을 되살리고 `AuthProvider`/`AuthState` import도 함께 푼다.
 *  로그인 화면(`RunVealRoute.Sign`)과 인증 레이어는 지운 게 아니라 그대로 있다 — 마이페이지에서
 *  로그아웃하면 여전히 로그인 화면으로 간다.
 *
 *  원래 동작: 로컬에 저장된 토큰만 보고 정한다 — 네트워크도 소셜 SDK도 건드리지 않아서
 *  (AuthViewModel.resolveLocalSession) 빠르고, 스플래시에 구글 계정 선택 시트 같은 로그인 UI가
 *  끼어들지 않는다.
 */
private suspend fun resolveStartDestination(): RunVealRoute {
    // 튜토리얼 → 홈. 튜토리얼은 "끝내거나 건너뛰면 봤다로 적힌다"라서, 적히기 전에 앱이 꺼지면
    // 다음 실행에 다시 거기로 되돌아온다.
    //
    // **소개 캐러셀(온보딩)은 걷어냈다** — 튜토리얼이 같은 내용을 실제 화면 위에서 보여 주는데
    // 둘을 잇달아 보여 주면 같은 말을 두 번 듣는다. 이미 온보딩을 본 사용자는 이제 튜토리얼만 본다.
    val database = RunvealDatabaseProvider.database
    val tutorialCompleted = withContext(Dispatchers.IO) { TutorialStore(database).isCompleted() }
    if (!tutorialCompleted) return RunVealRoute.Main.Tutorial

    return RunVealRoute.Home.Main

    // if (AuthProvider.session.resolveLocalSession() != AuthState.LoggedIn) return RunVealRoute.Sign.SignIn
    // if (AuthProvider.repository.isSignUpCompleted()) return RunVealRoute.Home.Main
    //
    // // TODO(서버 인증) 이 "반쪽 세션" 처리는 가입 완료 여부를 로컬 플래그로만 알 수 있어서 생긴 것이다.
    // //  서버가 신규/기존과 가입 완료 상태를 알려주면 이 분기 자체가 필요 없어진다.
    // // 토큰은 있는데 가입 절차(약관 동의·닉네임)를 안 끝낸 반쪽 세션 — 약관 동의 화면에서 앱을 껐을
    // // 때다. 그대로 홈에 들여보내면 동의 없이 쓰게 되니 로그인부터 다시 받는다. 소셜 SDK가 계정을
    // // 기억하고 있어서 보통 탭 한 번이면 끝나고, 그 로그인이 남은 토큰을 덮어쓴다.
    // // 소셜 로그아웃까지 하지는 않는다 — 카카오 로그아웃은 네트워크를 타서 스플래시를 붙잡는다.
    // AuthProvider.session.markLoggedOut()
    // return RunVealRoute.Sign.SignIn
}
