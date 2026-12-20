package com.sloth.runveal.core.map

import com.sloth.runveal.guide.RouteArrowPoints
import com.sloth.runveal.map.LatLon
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/**
 * 지도에 그릴 추천 코스 하나. [points]가 2개 미만이면 선으로 그려지지 않는다.
 *
 * [exploredPaths]/[newPaths]는 **선택된 코스를 2색으로** 그리기 위한 분할이다 —
 * [LiveRoadClassifier]가 가른 "이미 가본 구간"과 "아직 안 가본 구간"이고, 둘 다 비어 있으면
 * [points]를 통째로 "새 길"로 그린다(= 예전과 같은 금색 한 가지).
 */
data class RecommendedRoute(
    val id: String,
    val points: List<LatLon>,
    val selected: Boolean,
    val exploredPaths: List<List<LatLon>> = emptyList(),
    val newPaths: List<List<LatLon>> = emptyList(),
)

/**
 * [routes]를 [RunvealMap]의 추천 코스 레이어에 넘길 GeoJSON 문자열로 바꾼다.
 *
 * 피처 속성 둘로 레이어가 갈린다.
 *  - `selected` — 선택된 코스만 강조한다(비선택은 회색 한 줄).
 *  - `explored` — 선택된 코스 안에서 **이미 가본 구간(흰색)과 새 길(금색)**을 가른다.
 *
 * 분할([RecommendedRoute.exploredPaths]·[RecommendedRoute.newPaths])이 주어지면 구간마다 피처를
 * 하나씩 만든다. 안 주어지면 코스 전체가 `explored = false` 피처 하나다 — 적립이 없는 사용자는
 * 자연히 이쪽이고, **전부 금색으로 보이는 게 맞는 표시다**("한 번도 안 달렸으니 전부 새 길").
 * 더 큰 뿌리인 "안 달려 본 구는 인덱스 자체가 없어 전부 새 길"은 감수 사항으로 기록돼 있다
 * (`docs/2026-11-30/다음에-할-수-있는-것.md` 부록).
 */
fun buildRecommendedRouteGeoJson(routes: List<RecommendedRoute>): String {
    val features = routes.flatMap { route ->
        val split = route.exploredPaths.map { it to true } + route.newPaths.map { it to false }
        val parts = split.ifEmpty { listOf(route.points to false) }
        val usable = parts.filter { (points, _) -> points.size >= 2 }
        val lines = usable.map { (points, explored) -> lineFeature(points, route.selected, explored) }
        // 선택된 코스에만 화살표 점을 깐다 — 비선택은 회색 한 줄이라 방향을 안 보여준다.
        // `symbolPlacement = line` 대신 자리와 방위각을 코드에서 정하는 이유는 [RouteArrowPoints] 주석.
        //
        // **코스 전체를 한 번에 깐다 — 조각마다 부르지 마라.** 예전엔 `usable`(= explored/new로
        // 갈린 조각)마다 불렀는데, 조각이 바뀔 때마다 간격 위상이 처음부터 다시 시작해서 경계마다
        // 빈 구간이 생기고 50m 못 되는 조각은 화살표가 아예 없었다(합성 코스 측정에서 100m여야 할
        // 간격이 170m까지 벌어졌다). 색은 깔고 나서 어느 조각 위인지로 정한다.
        val arrows = if (!route.selected) {
            emptyList()
        } else {
            RouteArrowPoints.build(route.points).map { arrow ->
                arrowFeature(arrow, explored = RouteArrowPoints.isOnPaths(arrow, route.exploredPaths))
            }
        }
        lines + arrows
    }
    return FeatureCollection.fromFeatures(features).toJson()
}

/**
 * 화살표 한 개를 **Point 피처**로 낸다. 선 피처와 같은 소스에 섞여 들어가므로 `arrow = true`로
 * 표시해 둔다 — 심볼 레이어가 이 속성으로 거른다(안 거르면 LineString의 중심점에도 심볼이 하나씩
 * 찍힌다).
 */
private fun arrowFeature(arrow: RouteArrowPoints.Arrow, explored: Boolean): Feature =
    Feature.fromGeometry(Point.fromLngLat(arrow.point.lon, arrow.point.lat)).apply {
        addBooleanProperty("arrow", true)
        addBooleanProperty("selected", true)
        addBooleanProperty("explored", explored)
        addNumberProperty("bearing", arrow.bearingDegrees)
        // 코스 시작에서 이 화살표까지의 거리(m) — 러닝 중 "아직 안 지난 구간에만" 그리려고
        // `CourseGuideLayer`가 레이어 필터에서 쓴다. 추천 결과 화면은 안 보지만 같은 빌더라
        // 거기에도 실려 간다(해롭지 않다).
        addNumberProperty("distanceM", arrow.courseMeters)
    }

private fun lineFeature(points: List<LatLon>, selected: Boolean, explored: Boolean): Feature =
    Feature.fromGeometry(LineString.fromLngLats(points.map { Point.fromLngLat(it.lon, it.lat) })).apply {
        addBooleanProperty("selected", selected)
        addBooleanProperty("explored", explored)
    }
