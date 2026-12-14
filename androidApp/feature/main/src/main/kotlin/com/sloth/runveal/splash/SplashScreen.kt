package com.sloth.runveal.splash

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
 * 로고 모션 캔버스 비율 — 360x220. 시안이 **화면 폭을 꽉 채우고 배율 100%** 로 쓰라고 해서
 * (`node-id=3111-76573`: "lottie area 360 × 220 · X 0 / Y 244 · 100%") 폭을 채우고 이 비율로 높이를 잡는다.
 *
 * **좌우 여백을 주지 않는다** — 다른 화면의 `marginScreen`(16dp)이 여기 로고에는 안 걸린다.
 * 태그라인에만 건다.
 */
private const val SPLASH_LOGO_ASPECT_RATIO = 360f / 220f

/**
 * 모션 캔버스 아래쪽의 **빈 여백 비율** — 캔버스 높이의 21.8%다.
 *
 * ## 모션 그림은 캔버스를 안 채운다 (JSON 실측)
 * 360x220 캔버스에서 **실제로 그려지는 범위는 175.1 x 112.5**(48.6% x 51.1%)이고, 세로로는
 * `y = 59.6 .. 172.1`만 쓴다. 둘레 절반이 **에셋에 구워진 빈 여백**이다. 모든 프레임에서 같다
 * (0·30·60·90·122 전부 확인). 아래쪽 여백은 `220 - 172.1 = 47.9`로 캔버스 높이의 21.8%다.
 *
 * 그래서 **프레임 아랫변과 로고 글자 아랫변이 다르다** — 태그라인 간격을 프레임 기준으로 주면
 * 그만큼 벌어진다. [splashTaglineGap]이 이 비율로 상쇄한다.
 *
 * ## 다시 재야 할 때
 * JSON에서 실제 그려지는 범위를 구할 땐 두 가지를 빼먹으면 안 된다.
 *  - `td = 1`인 레이어는 **matte 원본이라 안 그려진다** — 캔버스 밖까지 뻗는 거대한 도형이라
 *    그대로 세면 bbox가 1080x940으로 나온다.
 *  - `tt`가 붙은 레이어는 **그 matte에 잘린 범위만** 보인다.
 *
 * ## 한때 1.722배로 확대했었다
 * 시안이 오기 전에는 프레임이 210x140이었고, 그 안에서 보이는 로고 폭이 99.3dp라 옛
 * `design/images/splash.png`(보이는 폭 171dp)보다 **42% 작았다.** 그래서 `1.722 = 171 / 99.3`로
 * 확대했었다. **시안이 "폭 꽉 채움 · 100%"로 확정하면서 확대가 필요 없어졌다** — 360dp 폭 기준으로
 * 보이는 로고 폭이 170.2dp라 옛 크기와 사실상 같다.
 */
private const val SPLASH_LOGO_INK_BOTTOM_RATIO = (220f - 172.1f) / 220f

/**
 * 태그라인 **첫 줄 글자 윗변**이 로티 높이의 어디쯤인지 — 94.29%다.
 *
 * ```
 * 시안 360x800:  로티 top 244, 높이 220
 *                태그라인 글자 윗변 451.43  →  (451.43 - 244) / 220 = 0.9429
 * ```
 * **고정 dp가 아니라 비율이다.** 로티가 화면 폭을 꽉 채우므로 넓은 기기에서는 로고도 같이 커지는데,
 * 태그라인 위치만 고정하면 커진 로고가 그 자리를 잡아먹는다(폭 440에서는 글자를 덮는다).
 *
 * **기준이 박스가 아니라 글자다.** 글자 윗변을 기준으로 두면 **각자 자기 글꼴 보정만 빼고 같은
 * 자리에 보인다**([SPLASH_TAGLINE_BOX_TOP_INSET]). **이 비율이 양쪽이 공유하는 숫자다.**
 *
 * 이 기준을 고른 원래 이유는 iOS가 `lineHeight`를 적용하지 않아 태그라인 두 줄 높이가 64 vs 57.3으로
 * 갈렸던 것인데, **그 전제는 2026-12-06에 없어졌다** — iOS가 줄 상자를 적용하게 돼서 양쪽 모두 64다.
 * 그래도 기준은 그대로 둔다: 글자 윗변 기준은 박스 기준이 맞는 상황에서도 같은 자리를 낸다.
 *
 * 참고로 360dp 폭에서 이 값이 내는 "로고 글자 아랫변 → 태그라인 글자 윗변"은 35.33dp다
 * (시안 416.1 → 451.43). 기기가 넓어지면 그 간격도 비례해 커진다.
 */
private const val SPLASH_TAGLINE_TOP_RATIO = (451.43f - 244f) / 220f

/**
 * 태그라인 **박스 top에서 첫 줄 글자 윗변까지** — Pretendard SemiBold 24sp / 행간 32 기준 5.43dp.
 *
 * 글꼴 지표로 뽑은 값이다(`pretendard_semibold.otf`, upem 2048).
 * ```
 * ascent 1950 + descent 494 = 폰트 높이 28.64dp (24sp 기준)
 * 줄 상자 32 - 28.64 = 3.36, lineHeightStyle이 Center라 위 여백 1.68dp   ← 박스top → ascent top
 * ascent top → 잉크 top: (1950 - 1630) / 2048 x 24 = 3.75dp              ← 1630은 '달'의 ymax
 * 합쳐서 5.43dp
 * ```
 * **글꼴이나 heading2 값이 바뀌면 다시 재야 한다.** iOS도 같은 5.43이다 — 한때 3.75였지만(행간을
 * 안 쓰던 시절, 위 여백 1.68이 없었다) iOS가 줄 상자를 적용하면서 양쪽이 같아졌다.
 */
private val SPLASH_TAGLINE_BOX_TOP_INSET = 5.43.dp

/**
 * 로티 top ~ 태그라인 끝 덩어리를 **세로 중앙에서 이만큼 위**에 놓는다.
 *
 * 시안 360x800에서 덩어리가 244~510(태그라인 두 줄 64 기준)이라 중심이 377 — 화면 중앙 400보다
 * 23dp 위다. **시안 좌표(244 / 446)를 고정 dp로 박지 않는** 이유는 기기 높이가 제각각이라
 * 어긋나기 때문이고, 비율로 둬도 높은 기기에서 너무 내려간다. **"덩어리를 중앙에서 23dp 위"가
 * 높이가 달라져도 시안의 '약간 위' 느낌이 유지되는 규칙**이라 양쪽이 이걸 공유한다.
 */
private val SPLASH_BLOCK_OFFSET_FROM_CENTER = 23.dp

/**
 * 스플래시 화면 — 로고 모션과 태그라인.
 *
 * ## 시안 좌표를 그대로 박지 않는다
 * 시안은 360x800에서 로티 `y = 244`, 태그라인 `top = 446`인 **위에서 고정 좌표**다. 그대로 박으면
 * 화면 높이가 다른 기기에서 어긋나고(`splashGlow`가 이미 같은 이유로 시안 좌표 대신 실제 크기에서
 * 계산한다), 비율로 둬도 높은 기기에서 너무 내려간다. 대신 **세 규칙으로 옮긴다** — iOS와 공유한다.
 * ```
 * 1. 로티 폭 = 화면 폭, 높이 = 폭 / (360/220)      넓은 기기에서는 로고도 같이 커진다
 * 2. 로티 top ~ 태그라인 끝을 한 덩어리로 묶어      SPLASH_BLOCK_OFFSET_FROM_CENTER
 *    세로 중앙에서 23dp 위
 * 3. 둘 사이는 글자 기준 간격                      SPLASH_TAGLINE_INK_GAP
 * ```
 *
 * ## 모션이 끝나야 넘어간다
 * 화면을 넘길 시점은 [SplashGraph]가 정하는데, **앱 준비와 모션 1회 재생이 둘 다 끝나야** 한다
 * (2026-12-03 사용자: "앱 준비가 스플래시 모션보다 빨리 끝나면 모션 끝나면 넘어가게"). 그래서
 * [onMotionFinished]로 끝난 시점을 알린다.
 *
 * **이 지시는 같은 날 앞선 지시("모션은 앱 준비 끝나면 바로 넘어가게")를 뒤집은 것**이다. 앞의
 * 것은 "모션 때문에 더 기다리게 하지 마라"였는데, 준비가 빠를 때 모션이 중간에 잘리는 게 보여서
 * 바뀌었다. **"왜 기다리지"로 빼지 말 것.**
 */
@Composable
internal fun SplashScreen(
    modifier: Modifier = Modifier,
    onMotionFinished: () -> Unit = {},
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(RunvealTheme.colors.bg.canvas)
            .splashGlow(),
        contentAlignment = Alignment.Center,
    ) {
        val lottieHeight = maxWidth.value / SPLASH_LOGO_ASPECT_RATIO
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(splashTaglineGap(lottieHeight)),
            modifier = Modifier.offset(y = -SPLASH_BLOCK_OFFSET_FROM_CENTER),
        ) {
            SplashLogoMotion(onFinished = onMotionFinished)
            Text(
                text = stringResource(R.string.splash_tagline),
                style = RunvealTheme.typography.heading2,
                color = RunvealTheme.colors.text.secondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = RunvealTheme.layout.marginScreen),
            )
        }
    }
}

/**
 * Column에 줄 간격 — **음수가 나온다.** 태그라인이 로티 프레임 안으로 파고든다는 뜻이다(프레임
 * 아래쪽은 [SPLASH_LOGO_INK_BOTTOM_RATIO]만큼 비어 있어서 글자는 안 겹친다).
 * ```
 * Column 간격 = 태그라인 박스 top - 로티 프레임 아랫변
 *             = 로티 높이 x 0.9429 - 5.43 - 로티 높이
 *             = 로티 높이 x (0.9429 - 1) - 5.43
 * 360dp 폭에서: 220 x -0.0571 - 5.43 = -18.00dp   ← 시안의 446 - 464와 일치
 * ```
 */
private fun splashTaglineGap(lottieHeightDp: Float) =
    (lottieHeightDp * (SPLASH_TAGLINE_TOP_RATIO - 1f)).dp - SPLASH_TAGLINE_BOX_TOP_INSET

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
private fun SplashLogoMotion(onFinished: () -> Unit) {
    val composition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(DesignSystemR.raw.runveal_splash),
    )
    // **반복이 아니라 1회**다 — 끝나면 progress가 1에 멈춰 **완성된 로고가 그대로 떠 있는다**.
    // 반복으로 두면 준비가 더 걸릴 때 두 바퀴째가 중간에 잘린다(그게 이 변경이 없애려는 것이다).
    val progress by animateLottieCompositionAsState(
        composition = composition,
        iterations = 1,
    )
    // progress가 아니라 끝났는지(Boolean)를 key로 둔다 — progress를 key로 쓰면 매 프레임 재실행된다.
    val finished = progress >= 1f
    LaunchedEffect(finished) {
        if (finished) onFinished()
    }
    LottieAnimation(
        composition = composition,
        progress = { progress },
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(SPLASH_LOGO_ASPECT_RATIO),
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
