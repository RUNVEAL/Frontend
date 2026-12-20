package com.sloth.runveal.splash

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.feature.main.R
import com.sloth.runveal.splash.SplashMotionSpec as Spec
import com.sloth.runveal.designsystem.R as DesignSystemR

/**
 * 시안(L0-1 스플래시)의 금빛 번짐 — 오른쪽 위 **화면 밖에서** 왼쪽 아래로 흐른다.
 *
 * **각도 + stop에서 비율 좌표로 바꿨다**(2026-12-17 모션 지시서 §2). 예전에는 CSS
 * `linear-gradient(212.83deg, …)`를 각도(212.828°)와 stop(0.0349, 0.6258)으로 옮겼는데, 시안이
 * 모션과 함께 **시작·끝 좌표를 화면 크기 대비 비율로** 다시 줬다. 두 방식은 같지 않다 — 고정
 * 각도는 화면비와 무관하게 일정하지만 비율 좌표는 **화면비를 따라 각도가 조금씩 달라진다**
 * (9:20에서 약 214.0°, 1080x2340에서 약 214.7°). 시안 기준이 비율이라 그쪽을 따른다.
 *
 * 색·좌표는 전부 [Spec]에서 온다 — iOS와 같은 숫자를 써야 해서 여기 다시 적지 않는다.
 */
private val SPLASH_GLOW_START_COLOR = Color(Spec.GRADIENT_START_ARGB)
private val SPLASH_GLOW_END_COLOR = Color(Spec.GRADIENT_END_ARGB)

/** 스플래시 배경 — 앱 캔버스(`bg.canvas` #0E0E0E)가 아니라 스플래시 전용 검정이다. OS 스플래시
 * (`runveal_splash_background`)와 같은 값이라야 런처에서 넘어오는 경계가 안 보인다. */
private val SPLASH_BACKGROUND_COLOR = Color(Spec.BACKGROUND_ARGB)

/** 들어오는 모션 전부. */
private val EaseOutCubic: Easing =
    CubicBezierEasing(Spec.EASE_OUT_CUBIC_X1, Spec.EASE_OUT_CUBIC_Y1, Spec.EASE_OUT_CUBIC_X2, Spec.EASE_OUT_CUBIC_Y2)

/** 나가는 모션과 숨쉬기. */
private val EaseInOut: Easing =
    CubicBezierEasing(Spec.EASE_IN_OUT_X1, Spec.EASE_IN_OUT_Y1, Spec.EASE_IN_OUT_X2, Spec.EASE_IN_OUT_Y2)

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
    isExiting: Boolean = false,
    onMotionFinished: () -> Unit = {},
    onExitFinished: () -> Unit = {},
) {
    val motion = rememberSplashMotion()
    // 번짐 진행도 0..1 — 투명도·위치·크기를 **하나의 progress로 묶는다**(셋이 같은 tween이라
    // 따로 돌리면 프레임이 어긋날 수 있다).
    val glow = remember { Animatable(0f) }
    // 숨쉬기 배율 — 그라디언트 레이어의 최종 투명도는 "번짐 x 숨쉬기"다.
    val breath = remember { Animatable(Spec.BREATH_ALPHA_FROM) }
    // 문구 진행도 0..1 — 투명도와 위로 이동을 같이 쓴다.
    val copy = remember { Animatable(0f) }
    // 화면 전체 투명도 — 홈으로 넘어갈 때만 내려간다.
    val screen = remember { Animatable(1f) }

    LaunchedEffect(motion) {
        glow.animateTo(1f, motion.incoming(Spec.GLOW_DURATION_MS, Spec.GLOW_DELAY_MS))
        // **번짐이 끝난 뒤에** 숨쉬기를 시작한다 — 겹치면 들어오는 동안 깜빡인다.
        // 모션 줄이기면 아예 시작하지 않는다.
        if (!motion.reduceMotion) {
            breath.animateTo(
                targetValue = Spec.BREATH_ALPHA_TO,
                animationSpec = infiniteRepeatable(
                    // Spec은 **왕복** 길이다 — Reverse 한 번(편도)은 그 절반이다.
                    animation = tween(durationMillis = Spec.BREATH_ROUND_TRIP_MS / 2, easing = EaseInOut),
                    repeatMode = RepeatMode.Reverse,
                ),
            )
        }
    }

    LaunchedEffect(motion) {
        copy.animateTo(1f, motion.incoming(Spec.TEXT_DURATION_MS, Spec.TEXT_DELAY_MS))
    }

    LaunchedEffect(isExiting) {
        if (!isExiting) return@LaunchedEffect
        // **숨쉬기는 멈추지 않는다** — 1로 되돌리면 나가는 순간 그라디언트가 번쩍인다.
        screen.animateTo(0f, motion.outgoing(Spec.EXIT_DURATION_MS))
        onExitFinished()
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = screen.value }
            .background(SPLASH_BACKGROUND_COLOR),
        contentAlignment = Alignment.Center,
    ) {
        // 그라디언트는 배경 위·로고 아래의 제 레이어다. 투명도·위치·크기가 전부 여기 걸린다 —
        // 로고와 문구는 같이 움직이면 안 되므로 루트가 아니라 이 Box에만 건다.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = glow.value * breath.value
                    translationX = motion.glowOffsetX(glow.value).toPx()
                    translationY = motion.glowOffsetY(glow.value).toPx()
                    val glowScale = motion.glowScale(glow.value)
                    scaleX = glowScale
                    scaleY = glowScale
                    // 빛이 들어오는 쪽(우상단)을 고정해야 번지는 방향이 유지된다.
                    transformOrigin = TransformOrigin(Spec.SCALE_ORIGIN_X, Spec.SCALE_ORIGIN_Y)
                }
                .splashGlow(),
        )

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
                modifier = Modifier
                    .offset(y = motion.textOffsetY(copy.value))
                    .graphicsLayer { alpha = copy.value }
                    .padding(horizontal = RunvealTheme.layout.marginScreen),
            )
        }
    }
}

/**
 * 모션 줄이기 판정과 그에 따른 값 선택을 **한 곳에** 모은다 — 호출부마다 `if (reduceMotion)`을
 * 뿌리면 한 군데를 빠뜨렸을 때 조용히 어긋난다.
 *
 * 줄이기가 켜지면 **애니메이션을 끄는 게 아니라 변위를 0으로** 만든다(이동·확대 없음, 투명도만
 * [SplashMotionSpec.REDUCED_MOTION_DURATION_MS]). 끄면 "투명도만 200ms"가 안 나온다.
 *
 * 시작 지연([SplashMotionSpec.TEXT_DELAY_MS])은 줄이기에서도 그대로 둔다 — 순서(번짐 → 문구)는
 * 모션이 아니라 구성이고, 최소 노출 2200 안에 충분히 들어온다.
 */
@Composable
private fun rememberSplashMotion(): SplashMotion {
    val context = LocalContext.current
    return remember(context) {
        // OS 애니메이션 배율이 0이면 tween이 **즉시** 끝나 버려 "투명도만 200ms"가 되지 않는다.
        // 그래서 배율에 맡기지 않고 직접 읽어 분기한다.
        val animatorScale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
        SplashMotion(reduceMotion = animatorScale == 0f)
    }
}

private class SplashMotion(val reduceMotion: Boolean) {
    /** 들어오는 모션 — 줄이기면 길이만 짧아지고 이징은 그대로다. */
    fun incoming(durationMs: Int, delayMs: Int = 0) = tween<Float>(
        durationMillis = if (reduceMotion) Spec.REDUCED_MOTION_DURATION_MS else durationMs,
        delayMillis = delayMs,
        easing = EaseOutCubic,
    )

    /** 나가는 모션. */
    fun outgoing(durationMs: Int) = tween<Float>(
        durationMillis = if (reduceMotion) Spec.REDUCED_MOTION_DURATION_MS else durationMs,
        easing = EaseInOut,
    )

    /** [progress] 0 → 1 동안 시작 변위에서 0으로. 줄이기면 처음부터 0이다. */
    fun glowOffsetX(progress: Float) = lerpToZeroDp(Spec.GLOW_OFFSET_X_FROM_DP, progress)
    fun glowOffsetY(progress: Float) = lerpToZeroDp(Spec.GLOW_OFFSET_Y_FROM_DP, progress)
    fun textOffsetY(progress: Float) = lerpToZeroDp(Spec.TEXT_OFFSET_Y_FROM_DP, progress)

    /** 줄이기면 확대 없이 1 고정. */
    fun glowScale(progress: Float): Float = if (reduceMotion) {
        Spec.GLOW_SCALE_TO
    } else {
        Spec.GLOW_SCALE_FROM + (Spec.GLOW_SCALE_TO - Spec.GLOW_SCALE_FROM) * progress
    }

    private fun lerpToZeroDp(fromDp: Float, progress: Float) =
        if (reduceMotion) 0.dp else (fromDp * (1f - progress)).dp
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
 * 화면 전체에 까는 금빛 대각선 그라데이션. 시작·끝은 **실제 크기 대비 비율**이라 화면 비율이
 * 달라도 빛이 같은 자리에서 흐른다 — 360x800 시안 좌표를 그대로 박으면 엉뚱한 데로 간다.
 *
 * 시작 x가 1을 넘는 건(1.10) 오타가 아니라 **화면 밖에서 시작**한다는 뜻이다.
 */
private fun Modifier.splashGlow(): Modifier = drawBehind {
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(SPLASH_GLOW_START_COLOR, SPLASH_GLOW_END_COLOR),
            start = Offset(size.width * Spec.GRADIENT_START_X, size.height * Spec.GRADIENT_START_Y),
            end = Offset(size.width * Spec.GRADIENT_END_X, size.height * Spec.GRADIENT_END_Y),
        ),
    )
}

@Preview
@Composable
private fun SplashScreenPreview() {
    RunvealTheme {
        SplashScreen(isExiting = false)
    }
}
