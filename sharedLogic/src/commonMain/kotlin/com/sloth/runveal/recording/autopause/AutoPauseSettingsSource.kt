package com.sloth.runveal.recording.autopause

/**
 * "자동 일시정지를 켰나"를 [AutoPauseController]에 알려 주는 자리 — **저장은 플랫폼이 한다.**
 *
 * ## 왜 `expect/actual`이 아닌가
 * 저장을 Kotlin이 들면 iOS에서 **Swift가 Kotlin을 거쳐 `UserDefaults`를 쓰는 한 겹**이 더 생긴다.
 * 설정 UI는 각 플랫폼이 자기 방식으로 그리고(Android는 Compose + `SharedPreferences`, iOS는 SwiftUI
 * + `UserDefaults`) **판정기는 켜졌는지만 알면 된다** — 그 경계를 메서드 하나로 끊는다.
 *
 * 그래서 여기에는 읽기만 있다. 쓰기와 UI가 구독할 흐름(`StateFlow` 등)은 **플랫폼 구현의 몫**이고
 * 공용 코드가 알 필요가 없다.
 *
 * ## 안 넣어도 돈다
 * [AutoPauseController.settings]의 기본값이 [PlatformDefault]다. 플랫폼이 설치를 잊어도 판정기는
 * 터지지 않고 **[DEFAULT_ENABLED] 그대로** 동작한다 — 지금은 그 값이 `false`라 "아무도 안 꽂으면
 * 자동 일시정지가 안 돈다"가 된다. 조용히 켜지는 것보다 조용히 꺼져 있는 쪽이 낫다.
 */
fun interface AutoPauseSettingsSource {
    /** **매 점마다 불린다** — 디스크를 그때그때 읽지 말고 메모리에 들고 있는 값을 돌려줘라. */
    fun isEnabled(): Boolean

    companion object {
        /**
         * **꺼진 상태로 시작한다**(2026-12-28 사용자 결정).
         *
         * 프로토타입 때는 켜 두고 시작했다 — 켜 봐야 기준값을 잡을 수 있어서였다. 기준값이
         * 정해진 지금은 **원하는 사람만 켜는 기능**이고, 오탐으로 멈추면 달리는 중 시간이 멈추는
         * 쪽이 더 비싸다.
         */
        const val DEFAULT_ENABLED = false

        /**
         * 플랫폼이 아무것도 안 꽂았을 때 쓰는 구현 — [DEFAULT_ENABLED]를 그대로 돌려준다.
         * 기본값을 바꾸면 여기 동작도 같이 바뀐다(한자리에서 정한다).
         */
        val PlatformDefault = AutoPauseSettingsSource { DEFAULT_ENABLED }
    }
}
