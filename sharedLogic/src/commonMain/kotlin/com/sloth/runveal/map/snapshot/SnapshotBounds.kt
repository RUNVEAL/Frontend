package com.sloth.runveal.map.snapshot

import com.sloth.runveal.geojson.toMultiLineGeoJson
import com.sloth.runveal.geojson.toRouteGeoJson
import com.sloth.runveal.map.LatLon
import kotlin.math.PI
import kotlin.math.cos

private const val METERS_PER_DEGREE_LAT = 111_320.0

private fun metersPerDegreeLon(latDegrees: Double): Double = METERS_PER_DEGREE_LAT * cos(latDegrees / 180.0 * PI)

/** 경로 bbox → 여백([SnapshotConfig.PADDING_RATIO]) → 최소 범위([SnapshotConfig.MIN_SPAN_METERS])
 * 순서로 적용한다(`docs/running/COURSE_MAP_SNAPSHOT.md` §2). 최소 범위는 **두 축에 각각**, 위도에
 * 따른 경도 보정을 거쳐 적용된다 — 그래서 짧은 코스나 제자리 러닝도 일정한 "실제 거리" 만큼은
 * 화면에 보인다.
 *
 * **여기가 과확대를 막는 유일한 자리다** — 렌더러의 줌 상한 가지는 없앴다(그쪽 주석 참고). */
fun List<LatLon>.snapshotBounds(): GeoBounds {
    require(isNotEmpty()) { "snapshotBounds() requires at least one point" }

    var south = this[0].lat
    var north = this[0].lat
    var west = this[0].lon
    var east = this[0].lon
    for (point in this) {
        if (point.lat < south) south = point.lat
        if (point.lat > north) north = point.lat
        if (point.lon < west) west = point.lon
        if (point.lon > east) east = point.lon
    }

    val latPadding = (north - south) * SnapshotConfig.PADDING_RATIO
    val lonPadding = (east - west) * SnapshotConfig.PADDING_RATIO
    south -= latPadding
    north += latPadding
    west -= lonPadding
    east += lonPadding

    val centerLat = (south + north) / 2
    val minSpanDegreesLat = SnapshotConfig.MIN_SPAN_METERS / METERS_PER_DEGREE_LAT
    val minSpanDegreesLon = SnapshotConfig.MIN_SPAN_METERS / metersPerDegreeLon(centerLat)

    if (north - south < minSpanDegreesLat) {
        val extra = (minSpanDegreesLat - (north - south)) / 2
        south -= extra
        north += extra
    }
    if (east - west < minSpanDegreesLon) {
        val extra = (minSpanDegreesLon - (east - west)) / 2
        west -= extra
        east += extra
    }

    return GeoBounds(south = south, west = west, north = north, east = east)
}

/**
 * 점이 1개 이하인 경로는 스냅샷 요청을 만들지 않는다.
 *
 * [newRoadPaths]로 **한 색인지 2색인지**가 갈린다:
 * - `null` — 경로를 한 색으로만 그린다.
 * - 목록(비어 있어도 됨) — 2색. 경로 전체를 흰색으로 깔고 그중 처음 가는 구간을 금색으로 덧그린다
 *   ([SnapshotRequest.isTwoToneRoute]). 러닝 기록이면 "오늘 달린 길 / 그중 처음 간 길", 저장한
 *   코스면 "이미 가본 길 / 아직 안 가본 길"이고 **그림은 같다.** 목록이 비면 흰색만 남는다.
 *
 * [withStartMarker]/[withEndMarker]를 켜면 썸네일에도 **출발·도착 점**을 찍는다(코스 썸네일). 결과
 * 카드는 원래 두 점을 다 찍으므로 이 값과 무관하다. 출발과 도착이 같은 자리면(순환 코스) 도착 점은
 * 빼서 **출발 점만** 남긴다 — 같은 자리에 점 두 개를 겹쳐 그려야 할 이유가 없다.
 */
fun List<LatLon>.toSnapshotRequest(
    ownerId: String,
    variant: SnapshotVariant,
    newRoadPaths: List<List<LatLon>>? = null,
    withStartMarker: Boolean = false,
    withEndMarker: Boolean = false,
): SnapshotRequest? {
    if (size <= 1) return null
    val highlight = newRoadPaths?.filter { it.size >= 2 }
    val isResultCard = variant == SnapshotVariant.RESULT_CARD
    return SnapshotRequest(
        ownerId = ownerId,
        variant = variant,
        start = if (isResultCard || withStartMarker) first() else null,
        end = if (isResultCard || withEndMarker) last().takeIf { it != first() } else null,
        routeGeoJson = toRouteGeoJson(),
        bounds = snapshotBounds(),
        highlightGeoJson = highlight?.takeIf { it.isNotEmpty() }?.toMultiLineGeoJson(),
        isTwoToneRoute = newRoadPaths != null,
    )
}

/**
 * 경로가 여러 줄인 스냅샷. 두 가지 쓰임이 있다.
 *  - 러닝 한 건의 **조각난 경로** — 매칭 경로에서 실제로 달린 자리와 동떨어진 부분을 잘라내면
 *    ([com.sloth.runveal.match.MatchedPathFilter]) 선이 조각난다. 조각을 이어 붙이면 잘라낸 구간이
 *    직선으로 되살아나므로 MultiLineString 한 장으로 그린다.
 *  - Health Connect에서 가져온 **여러 기록** — 기록마다 선 하나씩 한 장에 담는다. 이때는
 *    [withEndpoints]를 false로 둔다. 어느 기록의 시작인지 가릴 수 없어서다.
 *
 * 점이 2개 미만인 줄은 선이 되지 않아 빼고, 남은 게 없으면 요청을 만들지 않는다.
 * [newRoadPaths]의 의미는 [toSnapshotRequest]와 같다. 이름이 다른 건 제네릭이 지워진 JVM 시그니처가
 * 겹쳐서다.
 */
fun List<List<LatLon>>.toMultiPathSnapshotRequest(
    ownerId: String,
    variant: SnapshotVariant,
    newRoadPaths: List<List<LatLon>>? = null,
    withEndpoints: Boolean = true,
): SnapshotRequest? {
    val paths = filter { it.size >= 2 }
    if (paths.isEmpty()) return null
    val showEndpoints = withEndpoints && variant == SnapshotVariant.RESULT_CARD
    val highlight = newRoadPaths?.filter { it.size >= 2 }
    return SnapshotRequest(
        ownerId = ownerId,
        variant = variant,
        routeGeoJson = paths.toMultiLineGeoJson(),
        bounds = paths.flatten().snapshotBounds(),
        start = if (showEndpoints) paths.first().first() else null,
        end = if (showEndpoints) paths.last().last() else null,
        highlightGeoJson = highlight?.takeIf { it.isNotEmpty() }?.toMultiLineGeoJson(),
        isTwoToneRoute = newRoadPaths != null,
    )
}
