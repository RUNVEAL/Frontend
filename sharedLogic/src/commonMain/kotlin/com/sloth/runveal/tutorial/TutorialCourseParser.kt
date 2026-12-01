package com.sloth.runveal.tutorial

import com.sloth.runveal.map.GeoMath
import com.sloth.runveal.map.LatLon
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 번들 `tutorial_course.geojson`의 추천 코스 하나.
 *
 * [id]는 시안의 "코스 A"·"코스 B"·"코스 C"에서 글자 부분만 딴 `"A"`/`"B"`/`"C"`다 — 카드 이름을
 * 만들 때 그대로 쓴다.
 */
data class TutorialCourse(
    val id: String,
    val distanceMeters: Int,
    /** 닫힌 선이다 — 첫 점과 끝 점이 같다(출발지로 돌아오는 순환 코스). */
    val points: List<LatLon>,
) {
    /**
     * 코스 앞쪽 [meters]만큼의 선 — TU_04가 "지금까지 달린 만큼"을 금색으로 칠하는 구간이다.
     *
     * **끝점은 두 점 사이를 비례로 끊어서 정확히 그 거리에 둔다.** 점 간격이 고르지 않아(코스 하나에
     * 10m짜리와 80m짜리가 섞여 있다) 점 개수로 자르면 재생 속도가 눈에 띄게 들쭉날쭉해진다.
     */
    fun prefix(meters: Double): List<LatLon> {
        if (meters <= 0.0 || points.size < 2) return points.take(1)
        val result = mutableListOf(points.first())
        var remaining = meters
        for ((from, to) in points.zipWithNext()) {
            val segment = GeoMath.distanceMeters(from, to)
            if (segment <= 0.0) continue
            if (segment >= remaining) {
                val ratio = remaining / segment
                result += LatLon(
                    lat = from.lat + (to.lat - from.lat) * ratio,
                    lon = from.lon + (to.lon - from.lon) * ratio,
                )
                return result
            }
            result += to
            remaining -= segment
        }
        return result
    }
}

/**
 * TU_03·TU_04가 쓰는 추천 코스 GeoJSON을 읽는다.
 *
 * **서버를 타지 않는다** — 튜토리얼은 온보딩 직후에 뜨고, 그때 통신이 나쁘면 코스가 없는 결과
 * 화면이 된다([com.sloth.runveal.tutorial.rememberTutorialDongOverlay]의 경계·퍼센트와 같은 이유다).
 *
 * [DongBoundaryParser][com.sloth.runveal.dong.DongBoundaryParser]와 같은 방식으로 지도 SDK가 아니라
 * kotlinx.serialization 트리를 직접 읽는다 — 양 플랫폼이 같은 파일을 같은 코드로 읽고, commonTest로
 * 검증할 수 있다.
 */
object TutorialCourseParser {
    private val json = Json { ignoreUnknownKeys = true }

    /** 파일에 적힌 순서 그대로 돌려준다 — 첫 번째가 시안에서 강조되는 "코스 A"다. */
    fun parse(geoJsonText: String): List<TutorialCourse> {
        val root = json.parseToJsonElement(geoJsonText).jsonObject
        val features = root["features"]?.jsonArray ?: return emptyList()
        return features.mapNotNull { feature ->
            val properties = feature.jsonObject["properties"]?.jsonObject ?: return@mapNotNull null
            val geometry = feature.jsonObject["geometry"]?.jsonObject ?: return@mapNotNull null
            if (geometry["type"]?.jsonPrimitive?.content != "LineString") return@mapNotNull null
            val points = geometry["coordinates"]?.jsonArray.orEmpty().map { point ->
                val pair = point.jsonArray
                // GeoJSON은 [경도, 위도] 순서다.
                LatLon(lat = pair[1].jsonPrimitive.content.toDouble(), lon = pair[0].jsonPrimitive.content.toDouble())
            }
            TutorialCourse(
                id = properties["id"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                distanceMeters = properties["distanceMeters"]?.jsonPrimitive?.int ?: return@mapNotNull null,
                points = points,
            )
        }
    }
}
