package com.sloth.runveal.tutorial

import com.sloth.runveal.db.RunvealDatabase

/**
 * 튜토리얼을 이미 봤는지 기억한다(`app_setting` 키-값, [OnboardingStore][com.sloth.runveal.onboarding.OnboardingStore]와
 * 같은 표·같은 패턴).
 *
 * 온보딩과 같은 규칙으로 **끝까지 봤든 "튜토리얼 건너뛰기"로 빠져나왔든 "봤다"로 적는다** — 한 번
 * 보여 주는 안내라 두 경우를 가릴 이유가 없다.
 *
 * 값이 지워져도(앱 데이터 삭제) 튜토리얼을 한 번 더 보는 것뿐이라 복구 수단은 두지 않는다.
 */
class TutorialStore(private val database: RunvealDatabase) {

    fun isCompleted(): Boolean =
        database.appSettingQueries.selectSetting(KEY_COMPLETED).executeAsOneOrNull() == VALUE_COMPLETED

    fun markCompleted() {
        database.appSettingQueries.upsertSetting(key = KEY_COMPLETED, value_ = VALUE_COMPLETED)
    }

    private companion object {
        const val KEY_COMPLETED = "tutorial.completed"
        const val VALUE_COMPLETED = "true"
    }
}
