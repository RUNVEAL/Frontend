package com.sloth.runveal.map

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** 플랫폼 의존 없는 순수 Kotlin 거리 계산 (haversine). */
object GeoMath {

    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = toRadians(lat2 - lat1)
        val dLon = toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(toRadians(lat1)) * cos(toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_METERS * c
    }

    fun distanceMeters(a: LatLon, b: LatLon): Double = distanceMeters(a.lat, a.lon, b.lat, b.lon)

    fun totalDistanceMeters(points: List<LatLon>): Double {
        if (points.size < 2) return 0.0
        var total = 0.0
        for (i in 1 until points.size) {
            total += distanceMeters(points[i - 1], points[i])
        }
        return total
    }

    /**
     * [from]에서 [to]로 향하는 **초기 방위각**(도, 북쪽 0에서 시계방향 0..360).
     *
     * 길안내가 회전을 찾을 때 쓴다 — 두 방위각의 차이가 그 지점의 꺾임이다
     * (`com.sloth.runveal.guide.CourseTurnDetector`).
     */
    fun bearingDegrees(from: LatLon, to: LatLon): Double {
        val lat1 = toRadians(from.lat)
        val lat2 = toRadians(to.lat)
        val dLon = toRadians(to.lon - from.lon)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val degrees = atan2(y, x) / kotlin.math.PI * 180.0
        return (degrees + 360.0) % 360.0
    }

    /**
     * 방위각 [fromDegrees]로 들어와 [toDegrees]로 나갈 때의 **부호 있는 꺾임각**(−180..180).
     * 양수가 오른쪽(시계방향), 음수가 왼쪽이다.
     */
    fun turnAngleDegrees(fromDegrees: Double, toDegrees: Double): Double {
        val diff = (toDegrees - fromDegrees + 540.0) % 360.0 - 180.0
        return diff
    }

    private fun toRadians(degrees: Double): Double = degrees / 180.0 * kotlin.math.PI
}
