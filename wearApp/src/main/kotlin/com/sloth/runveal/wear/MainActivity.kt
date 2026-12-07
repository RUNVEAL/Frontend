package com.sloth.runveal.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

/**
 * Wear OS 앱의 유일한 진입점 — 폰의 `MainActivity`와 **아무것도 공유하지 않는다**(화면·테마·
 * 네비게이션이 전부 다르다). 공유하는 건 `sharedLogic`의 기록 로직뿐이다.
 *
 * 지금은 골격만이다. 디자인이 나오면 이 아래가 전부 갈린다.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WearApp() }
    }
}
