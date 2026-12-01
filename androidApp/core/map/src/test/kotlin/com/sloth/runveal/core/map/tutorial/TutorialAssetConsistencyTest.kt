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
 * 돌아온다) 적어 둔 길이와 좌표가 맞아야 한다. 시안은 셋 다 5.2km로 적는다.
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
    fun 추천_코스_세_개가_닫힌_5_2km_선이다() {
        val courses = TutorialCourseParser.parse(File(assetsDir, "tutorial_course.geojson").readText())

        assertEquals(listOf("A", "B", "C"), courses.map { it.id })
        courses.forEach { course ->
            assertEquals(course.points.first(), course.points.last())
            // 적어 둔 길이와 실제 좌표 길이가 같은지 — 한쪽만 고치면 카드 숫자와 그려지는 선이 어긋난다.
            assertEquals(course.distanceMeters.toDouble(), course.lengthMeters(), 5.0)
            // 시안이 셋 다 "5.2km"로 적는다 — 반올림이 그 자리를 벗어나면 카드 문구가 달라진다.
            assertEquals(5.2, course.distanceMeters / 1000.0, 0.05)
        }
    }

    /** 위도 37.54 근처의 평면 근사 — 5km 선 하나를 재는 데는 충분하다. */
    private fun TutorialCourse.lengthMeters(): Double {
        val metersPerLon = Math.cos(Math.toRadians(37.5434)) * 111_320.0
        return points.zipWithNext { a, b ->
            Math.hypot((b.lon - a.lon) * metersPerLon, (b.lat - a.lat) * 110_540.0)
        }.sum()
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
