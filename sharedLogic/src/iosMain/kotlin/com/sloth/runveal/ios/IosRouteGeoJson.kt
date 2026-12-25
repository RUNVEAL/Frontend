package com.sloth.runveal.ios

import com.sloth.runveal.dong.MatchedEdge
import com.sloth.runveal.guide.RouteArrowPoints
import com.sloth.runveal.map.LatLon
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** 지도에 그릴 추천 코스 하나. [points]가 2개 미만이면 선으로 그려지지 않는다. */
data class IosRecommendedRoute(val id: String, val points: List<LatLon>, val selected: Boolean)

/**
 * 추천 결과 지도에 올릴 두 GeoJSON — **분류를 한 번만 돌려 둘 다 만든다.**
 *
 * [recommendedRoutesWithSplitSelection]과 화살표를 따로 부르면 `IosLiveRoadClassifier`가 **두 번**
 * 돈다. 그건 점마다 도로 구간을 DB에서 찾는 일이라(그쪽 주석 참고) 두 배로 느려진다 — 그래서
 * 한 번 분류해 선과 화살표에 같이 쓴다. 호출부는 여전히 **메인 스레드 밖**이어야 한다.
 */
data class SelectedRouteGeoJson(val routes: String, val arrows: String)

/**
 * 지도 선 레이어에 넣을 GeoJSON을 만든다 — Android `core:map`의 `VisitedRoadGeoJson`,
 * `VisitedRoadGeoJsonBuilder`, `RecommendedRouteGeoJson`에 해당한다.
 *
 * Swift가 아니라 Kotlin(iosMain)에 두는 이유: 입력이 전부 sharedLogic 타입(`LatLon`, `MatchedEdge`)이고,
 * 하는 일은 좌표 배열을 GeoJSON 문자열로 엮는 것뿐이다.
 */
object IosRouteGeoJson {

    val empty: String = IosDongOverlayBuilder.emptyFeatureCollection()

    /** [routes](각각 끊어진 경로 하나)를 "가본 길"/"오늘 달린 길" 선 레이어용 GeoJSON으로. */
    fun lines(routes: List<List<LatLon>>): String =
        featureCollection(
            routes.filter { it.size >= 2 }.map { points -> lineFeature(points) },
        )

    /** 매칭된 구간([MatchedEdge]) 목록을 "가본 길" 선 레이어용 GeoJSON으로. */
    fun matchedEdges(edges: List<MatchedEdge>): String =
        lines(edges.map { it.coordinates })

    /**
     * 추천 코스 — 선택 여부가 `selected` 피처 속성으로 들어가고, 레이어가 그 속성으로 필터링한다.
     *
     * `explored`는 **전부 false**다. 레이어가 "달려본 길(흰색)/새 길(금색)"을 그 속성으로 가르는데,
     * 속성이 **없으면** 두 레이어 중 어느 필터에도 안 걸려 선이 사라진다 — 그래서 한 색으로 그리는
     * 쪽도 값을 넣는다. 적립 분류를 타지 않는 화면(튜토리얼)과 분류가 끝나기 전의 첫 그림이
     * 여기로 오고, 둘 다 "전부 새 길(금색)"이 맞는 표시다.
     */
    fun recommendedRoutes(routes: List<IosRecommendedRoute>): String =
        featureCollection(
            routes.filter { it.points.size >= 2 }.map { route ->
                lineFeature(route.points) {
                    put("selected", route.selected)
                    put("explored", false)
                }
            },
        )

    /**
     * 추천 결과·코스 상세 지도용 — **선택된 코스를 적립 기준으로 2색으로 쪼갠다.**
     *
     * 달려본 구간은 `explored = true`(흰색), 처음 가는 구간은 false(금색)로 나가고, 선택되지 않은
     * 코스들은 `selected = false`(회색) 한 색이다. 쪼개는 일은 [IosLiveRoadClassifier]가 하는데
     * **점마다 도로 구간을 찾아 DB를 타므로** 호출하는 쪽이 메인 스레드 밖에서 불러야 한다
     * (`IosCourseList.load`와 같은 조건 — 그쪽 주석에 근거가 있다).
     *
     * [IosLiveRoadClassifier.refreshExploredSegments]를 먼저 부른다 — 안 부르면 방금 달린 길이
     * 아직 "안 가본 길"로 남아 금색으로 보인다.
     *
     * **달려 본 적 없는 지역의 코스가 전부 금색으로 보이는 것은 알고 감수한 동작이다** — 근거는
     * `IosCourseList.load`에 적어 뒀다(구 단위 도로 인덱스를 러닝 뒤에만 받아 온다).
     */
    fun recommendedRoutesWithSplitSelection(
        selectedPath: List<LatLon>,
        otherRoutes: List<IosRecommendedRoute>,
    ): String {
        val classifier = IosLiveRoadClassifier().also { it.refreshExploredSegments() }
        val runs = classifier.classifyPaths(listOf(selectedPath))
        return splitRouteFeatures(runs.oldRuns, runs.newRuns, otherRoutes)
    }

    /**
     * 러닝 중 코스 안내선(흰 점선) — 한 줄짜리이고 `explored`는 **전부 false**다.
     *
     * ⚠ **이 `explored = false`를 지우지 마라 — 화살표가 통째로 사라진다.** 선 자체는 속성을 안
     * 보지만(한 색이다) 그 위에 깔리는 **진행 방향 화살표**는 레이어가 **두 장**이고 각각
     * `explored == true` / `== false`로 필터링한다(`CourseGuideLayer.addArrowLayer`). 속성이 없는
     * 피처는 **어느 쪽에도 안 걸린다.** `selected`에 같은 함정이 있어 [recommendedRoutes]도 같은
     * 처방을 쓴다.
     *
     * Android는 한 레이어에 `iconImage` expression으로 갈라서 속성이 없으면 기본값(금색)으로
     * 떨어진다 — **이 보장이 필요한 건 iOS뿐이다**(그쪽 주석에 구조 차이를 적어 뒀다).
     *
     * 전부 false("처음 가는 길")가 맞는 자리다 — 러닝 안내선과 튜토리얼 TU_04 둘 다 적립 분류를
     * 타지 않는다.
     */
    fun courseGuide(path: List<LatLon>): String =
        featureCollection(
            listOf(path).filter { it.size >= 2 }.map { points ->
                lineFeature(points) { put("explored", false) }
            },
        )

    /** [SelectedRouteGeoJson] 참고. 화살표가 필요 없는 화면은 [recommendedRoutesWithSplitSelection]을 쓴다. */
    fun recommendedRoutesWithArrows(
        selectedPath: List<LatLon>,
        otherRoutes: List<IosRecommendedRoute>,
    ): SelectedRouteGeoJson {
        val classifier = IosLiveRoadClassifier().also { it.refreshExploredSegments() }
        val runs = classifier.classifyPaths(listOf(selectedPath))
        return SelectedRouteGeoJson(
            routes = splitRouteFeatures(runs.oldRuns, runs.newRuns, otherRoutes),
            arrows = arrowFeatures(selectedPath, exploredPaths = runs.oldRuns),
        )
    }

    /**
     * 진행 방향 화살표 **점**들 — `Point` 피처마다 `bearing`(북 기준 도)과 `explored`(2색)를 싣는다.
     *
     * ⚠ **`build`에 코스 `path` 전체를 넘긴다. 2색 조각마다 부르면 간격이 깨진다.**
     * 조각마다 부르면 조각 경계에서 간격 위상이 초기화되고 짧은 조각엔 화살표가 하나도 안 걸린다
     * (Android가 실제로 겪은 버그다). 전체로 깔고 **그다음** [RouteArrowPoints.isOnPaths]로 색만 붙인다.
     *
     * `isOnPaths`는 거리뿐 아니라 **방위각도 본다** — 왕복으로 같은 길을 두 번 지날 때 두 가닥이
     * 좌표상 겹쳐도 색이 뒤집히지 않는 이유다.
     *
     * ⚠ **`explored`를 빼지 마라 — iOS에서만 화살표가 통째로 사라진다.** 레이어가 두 장이고 각각
     * `explored == true` / `== false`로 필터링해서, 속성이 없는 피처는 어느 쪽에도 안 걸린다
     * (`RouteArrowLayer.addArrowLayer` 주석에 같은 경고가 있다).
     */
    private fun arrowFeatures(selectedPath: List<LatLon>, exploredPaths: List<List<LatLon>>): String =
        featureCollection(
            RouteArrowPoints.build(selectedPath).map { arrow ->
                pointFeature(arrow.point) {
                    put("bearing", arrow.bearingDegrees)
                    put("explored", RouteArrowPoints.isOnPaths(arrow, exploredPaths))
                }
            },
        )

    private fun splitRouteFeatures(
        exploredPaths: List<List<LatLon>>,
        newPaths: List<List<LatLon>>,
        otherRoutes: List<IosRecommendedRoute>,
    ): String {
        val features = buildList {
            otherRoutes.filter { it.points.size >= 2 }.forEach { route ->
                add(
                    lineFeature(route.points) {
                        put("selected", false)
                        put("explored", false)
                    },
                )
            }
            exploredPaths.filter { it.size >= 2 }.forEach { path ->
                add(
                    lineFeature(path) {
                        put("selected", true)
                        put("explored", true)
                    },
                )
            }
            newPaths.filter { it.size >= 2 }.forEach { path ->
                add(
                    lineFeature(path) {
                        put("selected", true)
                        put("explored", false)
                    },
                )
            }
        }
        return featureCollection(features)
    }

    private fun pointFeature(
        point: LatLon,
        properties: (kotlinx.serialization.json.JsonObjectBuilder.() -> Unit)? = null,
    ): JsonObject = buildJsonObject {
        put("type", "Feature")
        put(
            "geometry",
            buildJsonObject {
                put("type", "Point")
                put(
                    "coordinates",
                    buildJsonArray {
                        add(JsonPrimitive(point.lon))
                        add(JsonPrimitive(point.lat))
                    },
                )
            },
        )
        put("properties", buildJsonObject { properties?.invoke(this) })
    }

    private fun lineFeature(
        points: List<LatLon>,
        properties: (kotlinx.serialization.json.JsonObjectBuilder.() -> Unit)? = null,
    ): JsonObject = buildJsonObject {
        put("type", "Feature")
        put(
            "geometry",
            buildJsonObject {
                put("type", "LineString")
                put(
                    "coordinates",
                    buildJsonArray {
                        points.forEach { p ->
                            add(
                                buildJsonArray {
                                    add(JsonPrimitive(p.lon))
                                    add(JsonPrimitive(p.lat))
                                },
                            )
                        }
                    },
                )
            },
        )
        put("properties", buildJsonObject { properties?.invoke(this) })
    }

    private fun featureCollection(features: List<JsonObject>): String {
        val collection = buildJsonObject {
            put("type", "FeatureCollection")
            put("features", JsonArray(features))
        }
        return kotlinx.serialization.json.Json.encodeToString(JsonObject.serializer(), collection)
    }
}
