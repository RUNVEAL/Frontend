package com.sloth.runveal.core.map.tutorial

import com.sloth.runveal.dong.DongBoundaryParser
import com.sloth.runveal.tutorial.TutorialCourse
import com.sloth.runveal.tutorial.TutorialCourseParser
import com.sloth.runveal.tutorial.TutorialExploreRates
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 번들 `tutorial_dong.geojson`의 동 코드 집합과 [TutorialExploreRates]의 코드 집합이 정확히 같은지
 * 본다. **한쪽만 고치면 조용히 어긋난다** — 경계에만 있는 동은 퍼센트가 없어 캄캄하게 남고,
 * 퍼센트에만 있는 동은 그릴 면이 없어 사라진다. 둘 다 화면에서 바로 안 보이는 종류의 고장이다.
 *
 * 경로(`tutorial_course.geojson`)도 같이 본다 — 코스 세 개가 각각 닫힌 선이어야 하고(출발점으로
 * 돌아온다) 적어 둔 길이와 좌표가 맞아야 한다. 코스 A는 화면 여러 곳이 글자로 박아 둔 5.1km와
 * 맞는지도 따로 본다.
 */
class TutorialAssetConsistencyTest {

    private val assetsDir = File(findRepoRoot(File(".").absoluteFile), "androidApp/core/map/src/main/assets/dong")

    @Test
    fun 경계와_퍼센트가_같은_동_집합을_쓴다() {
        val boundaryCodes = DongBoundaryParser.parse(File(assetsDir, "tutorial_dong.geojson").readText())
            .map { it.admCd2 }
            .toSet()
        val rateCodes = TutorialExploreRates.stages.first().percents.keys

        assertEquals(25, boundaryCodes.size)
        assertEquals(rateCodes, boundaryCodes)
    }

    @Test
    fun 내_동네가_경계에_들어_있다() {
        val boundaryCodes = DongBoundaryParser.parse(File(assetsDir, "tutorial_dong.geojson").readText())
            .map { it.admCd2 }
            .toSet()
        assertTrue(TutorialExploreRates.MY_DONG_CODE in boundaryCodes)
    }

    @Test
    fun 추천_코스_세_개가_닫힌_5km_선이다() {
        val courses = TutorialCourseParser.parse(File(assetsDir, "tutorial_course.geojson").readText())

        assertEquals(listOf("A", "B", "C"), courses.map { it.id })
        courses.forEach { course ->
            assertEquals(course.points.first(), course.points.last())
            // 적어 둔 길이와 실제 좌표 길이가 같은지 — 한쪽만 고치면 카드 숫자와 그려지는 선이 어긋난다.
            // 앱이 쓰는 식으로 잰다([TutorialCourse.lengthMeters], haversine).
            //
            // 허용 오차가 20m인 건 **B·C가 평면 근사로 적힌 옛 에셋**이어서다(각각 +8.3m·+15.4m).
            // A는 도로에 맞춘 GPX를 haversine으로 재 넣어서 0.1m 안에 든다 — B·C를 다시 뽑으면
            // 이 값을 5m로 조여도 된다.
            assertEquals(course.distanceMeters.toDouble(), course.lengthMeters, 20.0)
            // TU_02에서 "5km"로 받은 결과라 셋 다 5km 언저리여야 한다(카드가 소수 첫째 자리까지 적는다).
            assertTrue("코스 ${course.id}: ${course.distanceMeters}m", course.distanceMeters in 4_950..5_450)
        }
    }

    @Test
    fun 코스_A는_말풍선이_말하는_5_1km다() {
        val courseA = TutorialCourseParser.parse(File(assetsDir, "tutorial_course.geojson").readText()).first()

        // TU_03 말풍선("새 길로만 된 5.1km 코스예요")·TU_04 패널("남은 거리 5.1km")·공용 누적 거리
        // (TutorialExploreRates S1)가 전부 이 값을 글자로 박아 두고 있다 — 에셋만 바뀌면 조용히 어긋난다.
        assertEquals("5.1", "%.1f".format(courseA.distanceMeters / 1000.0))
    }

    private fun findRepoRoot(start: File): File {
        var dir: File? = start
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").exists()) return dir
            dir = dir.parentFile
        }
        error("settings.gradle.kts를 찾을 수 없음 (시작: $start)")
    }
}
