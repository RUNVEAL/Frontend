package com.sloth.runveal.core.map.tutorial

import com.sloth.runveal.dong.DongBoundaryParser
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
 * 경로(`tutorial_course.geojson`)도 같이 본다 — 닫힌 선이어야 하고(출발점으로 돌아온다) 길이가
 * 시안의 5.2km와 맞아야 한다.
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
    fun 추천_코스는_닫힌_5_2km_선이다() {
        val text = File(assetsDir, "tutorial_course.geojson").readText()
        val coordinates = Regex("""\[\s*(-?\d+\.\d+)\s*,\s*(-?\d+\.\d+)\s*]""")
            .findAll(text)
            .map { it.groupValues[1].toDouble() to it.groupValues[2].toDouble() }
            .toList()

        assertEquals(139, coordinates.size)
        assertEquals(coordinates.first(), coordinates.last())

        val metersPerLon = Math.cos(Math.toRadians(37.5434)) * 111_320.0
        val length = coordinates.zipWithNext { a, b ->
            Math.hypot((b.first - a.first) * metersPerLon, (b.second - a.second) * 110_540.0)
        }.sum()
        assertEquals(5206.0, length, 5.0)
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
