package com.sloth.runveal.tutorial.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.sloth.runveal.core.map.DongAssetRepository
import com.sloth.runveal.core.map.DongOverlayResult
import com.sloth.runveal.tutorial.TutorialExploreStage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 번들 경계. `generateRunvealBundleAssetsIos`가 같은 파일을 iOS 번들에도 복사한다. */
private const val TUTORIAL_BOUNDARY_ASSET = "dong/tutorial_dong.geojson"

/** 빛 이미지 캐시 키에 들어가는 경계 출처 — 번들 파일이라 버전이 없다. */
const val TUTORIAL_BOUNDARY_SOURCE_KEY = "tutorial"

/**
 * [stage]의 탐험률로 동 오버레이를 만든다.
 *
 * **서버를 타지 않는다** — 튜토리얼은 온보딩 직후에 뜨는데 통신이 나쁘면 말풍선만 뜬 검은 화면이
 * 된다. 경계는 번들 `tutorial_dong.geojson`이고 퍼센트는
 * [com.sloth.runveal.tutorial.TutorialExploreRates]다(둘의 동 코드 집합이 같은지는 테스트가 지킨다).
 *
 * 단계가 바뀌면 다시 만든다 — 경계 파싱까지 다시 하지만 25개뿐이라 가볍다.
 */
@Composable
fun rememberTutorialDongOverlay(stage: TutorialExploreStage): State<DongOverlayResult?> {
    val context = LocalContext.current
    return produceState<DongOverlayResult?>(initialValue = null, stage) {
        value = withContext(Dispatchers.IO) {
            val geoJson = context.assets.open(TUTORIAL_BOUNDARY_ASSET).bufferedReader().use { it.readText() }
            DongAssetRepository(context).buildOverlay(stage.percents, geoJson)
        }
    }
}
