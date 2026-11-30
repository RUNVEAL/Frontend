package com.sloth.runveal.ios

import com.sloth.runveal.data.local.RunvealDatabaseProvider
import com.sloth.runveal.tutorial.TutorialStore
import kotlinx.coroutines.Dispatchers
// Kotlin/Native에서 `Dispatchers.IO`는 객체의 멤버가 아니라 **확장 프로퍼티**다(멤버 쪽은 internal).
// 이 import가 없으면 "Cannot access 'val IO': it is internal"로 깨진다 — 지우지 않는다.
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/**
 * 튜토리얼을 봤는지 여부를 Swift에서 쓰기 위한 창구 — [IosOnboarding]과 같은 자리, 같은 이유로
 * 감싼다(생성자에 DB를 받고 메서드가 suspend가 아니라 부른 쪽 스레드에서 조회가 돌기 때문).
 *
 * 스플래시 분기가 **셋**으로 늘어난다: 온보딩 X → 온보딩 / 온보딩 O·튜토리얼 X → 튜토리얼 /
 * 둘 다 O → 홈. 중간에 앱을 꺼도 튜토리얼로 되돌아오고, 끝까지 보거나 "튜토리얼 건너뛰기"를 눌러야
 * 벗어난다.
 */
object IosTutorial {

    private val store by lazy { TutorialStore(RunvealDatabaseProvider.database) }

    /** 이미 봤으면 true — 스플래시가 튜토리얼을 건너뛰고 홈으로 보낸다. */
    @Throws(Exception::class)
    suspend fun isCompleted(): Boolean = withContext(Dispatchers.IO) { store.isCompleted() }

    /** 끝까지 봤든 건너뛰었든 "봤다"로 적는다. */
    @Throws(Exception::class)
    suspend fun markCompleted() {
        withContext(Dispatchers.IO) { store.markCompleted() }
    }
}
