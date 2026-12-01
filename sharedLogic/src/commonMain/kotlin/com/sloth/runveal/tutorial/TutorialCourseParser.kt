package com.sloth.runveal.tutorial

import com.sloth.runveal.map.GeoMath
import com.sloth.runveal.map.LatLon
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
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
     * 각 점까지의 누적 거리(m). [prefix]·[pointAt]이 **매 프레임** 불릴 수 있어서 한 번만 재 둔다 —
     * 안 그러면 호출마다 139번씩 삼각함수를 돈다.
     */
    private val cumulative: List<Double> by lazy {
        var sum = 0.0
        buildList {
            add(0.0)
            for ((from, to) in points.zipWithNext()) {
                sum += GeoMath.distanceMeters(from, to)
                add(sum)
            }
        }
    }

    /** 코스 전체 길이(m) — 좌표에서 잰 값이라 [distanceMeters](에셋에 적힌 값)와 미세하게 다를 수 있다. */
    val lengthMeters: Double get() = cumulative.lastOrNull() ?: 0.0

    /**
     * 코스를 따라 [meters]만큼 간 자리. 점과 점 **사이도** 비례로 집는다 — TU_04의 마커와 카메라가
     * 이 값으로 움직이는데, 점 단위로만 끊으면 37m씩 순간이동한다.
     */
    fun pointAt(meters: Double): LatLon {
        if (points.isEmpty()) return LatLon(0.0, 0.0)
        if (meters <= 0.0 || points.size < 2) return points.first()
        val index = segmentIndexFor(meters)
        if (index < 0) return points.last()
        return interpolate(index, meters)
    }

    /**
     * 코스 앞쪽 [meters]만큼의 선 — TU_04가 "지금까지 달린 만큼"을 금색으로 칠하는 구간이다.
     *
     * **끝점은 두 점 사이를 비례로 끊어서 정확히 그 거리에 둔다.** 점 간격이 고르지 않아(코스 하나에
     * 10m짜리와 80m짜리가 섞여 있다) 점 개수로 자르면 선 끝이 눈에 띄게 들쭉날쭉해진다.
     */
    fun prefix(meters: Double): List<LatLon> {
        if (meters <= 0.0 || points.size < 2) return points.take(1)
        val index = segmentIndexFor(meters)
        if (index < 0) return points
        return points.subList(0, index + 1) + interpolate(index, meters)
    }

    /**
     * [meters] 지점에서 코스가 향하는 방위각(도, 북쪽 0·시계방향). TU_04의 진행 방향 화살표가
     * 쓴다 — **나침반이 아니라 경로에서** 구하므로 위치와 같은 값에서 나오고, 따로 튀지 않는다.
     *
     * 지구 곡률은 무시하고 평면으로 본다(경도는 `cos(위도)`로 줄인다) — 한 선분이 수십 미터라
     * 대권 방위각과의 차이가 각도로 보이지 않는다.
     */
    fun bearingAt(meters: Double): Float {
        if (points.size < 2) return 0f
        val index = segmentIndexFor(meters).let { if (it < 0) points.size - 2 else it }
        val from = points[index]
        val to = points[index + 1]
        val east = (to.lon - from.lon) * cos(from.lat * PI / 180.0)
        val north = to.lat - from.lat
        if (east == 0.0 && north == 0.0) return 0f
        val degrees = atan2(east, north) * 180.0 / PI
        return ((degrees + 360.0) % 360.0).toFloat()
    }

    /** [meters]가 걸치는 선분의 시작 점 번호. 코스 끝을 넘으면 -1. */
    private fun segmentIndexFor(meters: Double): Int {
        for (i in 1 until cumulative.size) {
            if (cumulative[i] >= meters) return i - 1
        }
        return -1
    }

    private fun interpolate(index: Int, meters: Double): LatLon {
        val from = points[index]
        val to = points[index + 1]
        val segment = cumulative[index + 1] - cumulative[index]
        if (segment <= 0.0) return to
        val ratio = ((meters - cumulative[index]) / segment).coerceIn(0.0, 1.0)
        return LatLon(
            lat = from.lat + (to.lat - from.lat) * ratio,
            lon = from.lon + (to.lon - from.lon) * ratio,
        )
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
