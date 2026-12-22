package com.sloth.runveal.splash

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 스플래시 모션 값이 양쪽 화면에서 같게 읽히는지 지킨다. 여기서 보려는 건 애니메이션이 아니라
 * **숫자 사이의 관계**다 — 특히 최소 노출이 상수가 아니라 타임라인에서 계산된다는 것.
 */
class SplashMotionSpecTest {

    @Test
    fun minimumVisibleIsSumOfIncomingMotion() {
        // 2200은 박아 둔 하한이 아니라 "들어오는 모션이 전부 끝나는 시각"이다.
        assertEquals(2200, SplashMotionSpec.minimumVisibleMs)
        assertEquals(
            SplashMotionSpec.TEXT_DELAY_MS + SplashMotionSpec.TEXT_DURATION_MS + SplashMotionSpec.TEXT_SETTLE_MS,
            SplashMotionSpec.minimumVisibleMs,
        )
    }

    @Test
    fun textStartsWhenGlowEnds() {
        // 문구는 번짐이 끝나는 순간 들어온다 — 둘이 겹치면 화면이 산만해진다.
        assertEquals(
            SplashMotionSpec.GLOW_DELAY_MS + SplashMotionSpec.GLOW_DURATION_MS,
            SplashMotionSpec.TEXT_DELAY_MS,
        )
    }

    @Test
    fun minimumVisibleCoversLottieOnce() {
        // 지금 에셋(2050)은 최소 노출 안에 들어온다. 이 관계가 깨지면 로띠 완료 콜백 대기가
        // 실제로 전환 시점을 정하게 되므로, 그 대기를 지우면 안 된다는 근거가 된다.
        assertTrue(SplashMotionSpec.LOTTIE_DURATION_MS <= SplashMotionSpec.minimumVisibleMs)
    }

    @Test
    fun breathingStartsAfterGlowAndIsSlower() {
        // 숨쉬기는 번짐이 끝난 뒤 시작하고, 번짐보다 느려야 대기 중 호흡처럼 보인다.
        assertTrue(SplashMotionSpec.BREATH_ROUND_TRIP_MS > SplashMotionSpec.GLOW_DURATION_MS)
        assertTrue(SplashMotionSpec.BREATH_ALPHA_TO < SplashMotionSpec.BREATH_ALPHA_FROM)
    }

    @Test
    fun reducedMotionIsShorterThanEveryNormalMotion() {
        val reduced = SplashMotionSpec.REDUCED_MOTION_DURATION_MS
        assertTrue(reduced < SplashMotionSpec.GLOW_DURATION_MS)
        assertTrue(reduced < SplashMotionSpec.TEXT_DURATION_MS)
        assertTrue(reduced < SplashMotionSpec.EXIT_DURATION_MS)
    }

    @Test
    fun gradientStartsOffScreenAtTopRight() {
        // x 1.10이 1을 넘는 건 화면 밖에서 시작한다는 뜻이다 — 오타로 보고 1로 고치지 말 것.
        assertTrue(SplashMotionSpec.GRADIENT_START_X > 1f)
        assertTrue(SplashMotionSpec.GRADIENT_START_X > SplashMotionSpec.GRADIENT_END_X)
        assertTrue(SplashMotionSpec.GRADIENT_START_Y < SplashMotionSpec.GRADIENT_END_Y)
    }

    @Test
    fun gradientFadesOutToTransparent() {
        // 끝색은 완전 투명이어야 한다 — 알파가 남으면 화면 아래쪽에 띠가 생긴다.
        assertEquals(0x00, (SplashMotionSpec.GRADIENT_END_ARGB ushr 24).toInt())
        assertTrue((SplashMotionSpec.GRADIENT_START_ARGB ushr 24).toInt() > 0)
        // 배경은 불투명해야 첫 프레임에 OS 스플래시와 이어진다.
        assertEquals(0xFF, (SplashMotionSpec.BACKGROUND_ARGB ushr 24).toInt())
    }

    @Test
    fun glowScalesDownToNormalFromTopRightOrigin() {
        assertTrue(SplashMotionSpec.GLOW_SCALE_FROM > SplashMotionSpec.GLOW_SCALE_TO)
        assertEquals(1f, SplashMotionSpec.GLOW_SCALE_TO)
        // 기준점 (1, 0) = 우상단. 빛이 들어오는 쪽이 고정돼야 번지는 방향이 유지된다.
        assertEquals(1f, SplashMotionSpec.SCALE_ORIGIN_X)
        assertEquals(0f, SplashMotionSpec.SCALE_ORIGIN_Y)
    }
}
