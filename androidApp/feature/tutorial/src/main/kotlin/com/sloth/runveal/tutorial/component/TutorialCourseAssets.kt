package com.sloth.runveal.tutorial.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.sloth.runveal.tutorial.TutorialCourse
import com.sloth.runveal.tutorial.TutorialCourseParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 번들 코스. `generateRunvealBundleAssetsIos`가 같은 파일을 iOS 번들에도 복사한다. */
private const val TUTORIAL_COURSE_ASSET = "dong/tutorial_course.geojson"

/**
 * TU_03·TU_04가 보여 주는 추천 코스 세 개(A·B·C)를 번들에서 읽는다.
 *
 * [rememberTutorialDongOverlay]와 같은 자리·같은 이유다 — 튜토리얼은 서버를 타지 않는다.
 * 아직 못 읽었으면 빈 목록이라, 부르는 쪽은 "코스가 없는 한 프레임"을 견뎌야 한다.
 */
@Composable
fun rememberTutorialCourses(): State<List<TutorialCourse>> {
    val context = LocalContext.current
    return produceState(initialValue = emptyList()) {
        value = withContext(Dispatchers.IO) {
            TutorialCourseParser.parse(context.assets.open(TUTORIAL_COURSE_ASSET).bufferedReader().use { it.readText() })
        }
    }
}
