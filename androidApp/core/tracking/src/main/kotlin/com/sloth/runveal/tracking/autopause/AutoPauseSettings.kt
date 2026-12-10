package com.sloth.runveal.tracking.autopause

import android.content.Context
import com.sloth.runveal.auth.AndroidAppContextHolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 자동 일시정지를 켤지 — 설정 화면의 토글과 [AutoPauseController]가 같이 본다.
 *
 * 저장은 `SharedPreferences`다. 프로젝트에 DataStore는 아직 없고 토큰 저장소가
 * `EncryptedSharedPreferences`를 쓰고 있어([com.sloth.runveal.auth.storage.SecureTokenStore]),
 * 그쪽과 같은 계열로 맞췄다 — 프로토타입에 새 저장 방식을 들이지 않는다. 비밀이 아닌 값이라
 * 암호화는 하지 않는다.
 *
 * 컨텍스트는 [AndroidAppContextHolder]에서 가져온다 — `RecordingJournal`이 쓰는 `FileStore`도 같은
 * 자리에서 받으므로 녹화 경로에 새 전제가 생기지 않는다.
 */
object AutoPauseSettings {
    /** 프로토타입이라 켜 둔 상태로 시작한다 — 켜 봐야 기준값을 잡을 수 있다. */
    const val DEFAULT_ENABLED = true

    private const val PREFS_NAME = "runveal_auto_pause"
    private const val KEY_ENABLED = "enabled"

    private val prefs: android.content.SharedPreferences
        get() = AndroidAppContextHolder.context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // 처음 읽을 때 한 번만 디스크를 본다(이후는 메모리). 설정 화면이 메인 스레드에서 구독하므로
    // 매번 읽지 않게 StateFlow로 들고 있는다.
    private val _isEnabled by lazy { MutableStateFlow(prefs.getBoolean(KEY_ENABLED, DEFAULT_ENABLED)) }

    val isEnabled: StateFlow<Boolean> get() = _isEnabled.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        _isEnabled.value = enabled
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }
}
