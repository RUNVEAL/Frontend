package com.sloth.runveal.splash

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.feature.main.R
import com.sloth.runveal.designsystem.R as DesignSystemR
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 시안(L0-1 스플래시)의 금빛 번짐 — 오른쪽 위에서 왼쪽 아래로 흐르는 대각선 그라데이션이다.
 * CSS `linear-gradient(212.83deg, …)` 값을 그대로 옮겼다: 각도는 "위쪽"을 0도로 시계방향이라,
 * 방향 벡터는 (sin θ, -cos θ)다(화면 y축이 아래로 향해서 부호가 이렇게 된다).
 */
private const val SPLASH_GLOW_ANGLE_DEGREES = 212.82791553699082
private val SPLASH_GLOW_START_COLOR = Color(0xFFFBEFBC).copy(alpha = 0.3f)
private val SPLASH_GLOW_END_COLOR = Color(0xFF958E70).copy(alpha = 0f)
private const val SPLASH_GLOW_START_STOP = 0.034881f
private const val SPLASH_GLOW_END_STOP = 0.62583f

/**
 * 로고 모션 프레임 — 정지 이미지였을 때와 **같은 210x140**이다(시안 기준). 태그라인과의 간격
 * 16dp도 그대로다.
 *
 * **로고가 전보다 커 보이는 건 프레임이 아니라 에셋 탓이다.** 모션 캔버스는 360x220(비율 1.636)
 * 이라 이 프레임에 넣으면 210x128.3으로 그려지고 위아래가 5.8dp 빈다. 반면 전에 쓰던
 * `design/images/splash.png`는 630x420(비율 1.5)에 **글자 둘레 여백이 구워져 있어** 보이는 로고
 * 폭이 171dp였다 — 그래서 같은 프레임인데 모션이 23% 커 보인다.
 *
 * **프레임을 줄여서 맞추지 말 것** — iOS와 갈린다. 작게 해야 하면 양쪽을 같이 줄인다.
 */
private val SPLASH_LOGO_WIDTH = 210.dp
private val SPLASH_LOGO_HEIGHT = 140.dp

/**
 * 스플래시 화면 — 로고 모션과 태그라인.
 *
 * **모션이 끝나기를 기다리지 않는다.** 화면을 넘길 시점은 [SplashGraph]가 앱 준비 상태로 정하고,
 * 여기서는 준비가 끝나면 **재생 중이어도 그대로 사라진다**(2026-12-03 사용자: "모션은 앱 준비
 * 끝나면 바로 넘어가게"). 그래서 반복 재생으로 둔다 — 준비가 모션 한 바퀴보다 오래 걸려도 멈춘
 * 마지막 프레임이 남지 않는다. `RunvealLoading`과 같은 방식이다.
 */
@Composable
internal fun SplashScreen(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(RunvealTheme.colors.bg.canvas)
            .splashGlow()
            .padding(horizontal = RunvealTheme.layout.marginScreen),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space16),
        ) {
            SplashLogoMotion()
            Text(
                text = stringResource(R.string.splash_tagline),
                style = RunvealTheme.typography.heading2,
                color = RunvealTheme.colors.text.secondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * 디자이너가 준 스플래시 로고 모션(`res/raw/runveal_splash.json`, 60fps · 2.05초 한 바퀴 · 벡터 8레이어).
 *
 * JSON은 **`core:designsystem`의 `res/raw`에 둔다** — 거기가 공용 에셋 자리이고,
 * `gradle/runveal-bundle-assets-ios.gradle.kts`가 그 폴더를 iOS 번들로 복사하기 때문이다. 쓰는
 * 쪽은 이 화면 하나뿐이라 디자인시스템에 컴포저블까지 두지는 않았다(`RunvealLoading`은 여러
 * 화면이 쓴다).
 *
 * 전에 쓰던 `design/images/splash.png`는 **안드로이드에서는 더 안 쓰인다** — iOS가 아직 쓸 수
 * 있어 원본은 그대로 뒀다.
 */
@Composable
private fun SplashLogoMotion() {
    val composition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(DesignSystemR.raw.runveal_splash),
    )
    val progress by animateLottieCompositionAsState(
        composition = composition,
        iterations = LottieConstants.IterateForever,
    )
    LottieAnimation(
        composition = composition,
        progress = { progress },
        modifier = Modifier.size(width = SPLASH_LOGO_WIDTH, height = SPLASH_LOGO_HEIGHT),
    )
}

/**
 * 화면 전체에 까는 금빛 대각선 그라데이션. CSS와 같은 방식으로 **실제 크기에서** 그라데이션 선을
 * 계산한다 — 360x800 시안 좌표를 그대로 박으면 화면 비율이 다른 기기에서 빛이 엉뚱한 데로 간다.
 */
private fun Modifier.splashGlow(): Modifier = drawBehind {
    val radians = Math.toRadians(SPLASH_GLOW_ANGLE_DEGREES)
    val direction = Offset(sin(radians).toFloat(), -cos(radians).toFloat())
    // CSS 그라데이션 선의 길이 — 그 각도로 사각형을 완전히 덮는 길이다.
    val lineLength = abs(size.width * direction.x) + abs(size.height * direction.y)
    val center = Offset(size.width / 2f, size.height / 2f)
    val half = direction * (lineLength / 2f)
    drawRect(
        brush = Brush.linearGradient(
            colorStops = arrayOf(
                SPLASH_GLOW_START_STOP to SPLASH_GLOW_START_COLOR,
                SPLASH_GLOW_END_STOP to SPLASH_GLOW_END_COLOR,
            ),
            start = center - half,
            end = center + half,
        ),
    )
}
