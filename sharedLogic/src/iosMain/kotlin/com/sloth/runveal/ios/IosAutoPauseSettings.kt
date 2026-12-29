package com.sloth.runveal.ios

import com.sloth.runveal.recording.autopause.AutoPauseSettingsSource
import platform.Foundation.NSUserDefaults

/**
 * 자동 일시정지 on/off 저장 — 공용 [AutoPauseSettingsSource]의 iOS 구현.
 *
 * **Swift가 아니라 여기(iosMain)에 둔다.** Swift가 Kotlin `fun interface`를 직접 구현하게 하면
 * 그 브리징이 CI에서만 검증되는데, 여기 두면 `compileIosMainKotlinMetadata`로 로컬에서 확인된다
 * (Swift는 CI가 유일한 컴파일러다). 설정 화면은 나중에 [setEnabled]만 부르면 된다.
 *
 * **기본값을 여기서 만들지 않는다** — [AutoPauseSettingsSource.DEFAULT_ENABLED]를 쓴다. iOS가 자기
 * 기본값을 따로 들면 "iOS에서만 안 멈춘다"가 된다.
 */
object IosAutoPauseSettings : AutoPauseSettingsSource {

    /** 설정 UI(SwiftUI)도 같은 키를 읽고 쓴다. */
    const val KEY = "runveal.autoPause.enabled"

    private var cached: Boolean = AutoPauseSettingsSource.DEFAULT_ENABLED

    /**
     * **매 점마다 불린다** — 그래서 디스크를 보지 않고 [cached]를 돌려준다
     * ([AutoPauseSettingsSource.isEnabled] KDoc의 요구).
     */
    override fun isEnabled(): Boolean = cached

    /** 러닝을 시작할 때 한 번 읽어 둔다 — 첫 점보다 **앞**이어야 한다(`IosRunSession.start`). */
    fun refresh() {
        val defaults = NSUserDefaults.standardUserDefaults
        cached = if (defaults.objectForKey(KEY) == null) {
            AutoPauseSettingsSource.DEFAULT_ENABLED
        } else {
            defaults.boolForKey(KEY)
        }
    }

    /** 설정 화면이 끄고 켤 때. 저장과 메모리 값을 같이 바꾼다 — 러닝 중에 바꿔도 바로 먹는다. */
    fun setEnabled(enabled: Boolean) {
        NSUserDefaults.standardUserDefaults.setBool(enabled, KEY)
        cached = enabled
    }
}
