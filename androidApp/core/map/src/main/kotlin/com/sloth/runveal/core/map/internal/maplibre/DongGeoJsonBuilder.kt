package com.sloth.runveal.core.map.internal.maplibre

import com.sloth.runveal.designsystem.map.RunvealDong
import com.sloth.runveal.dong.DongBoundary
import com.sloth.runveal.dong.DongPolygonPart
import com.sloth.runveal.dong.Polylabel
import com.sloth.runveal.dong.RingWinding
import com.sloth.runveal.map.LatLon
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.MultiPolygon
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

/**
 * [com.sloth.runveal.dong]의 순수 로직 + 원본 동 경계 GeoJSON(asset)을 받아 core:map이 쓸 fill/line/label
 * GeoJSON 문자열 3개를 만든다. `org.maplibre.geojson`을 쓰는 유일한 지점 — 지도 SDK 타입은 여기서
 * 끝나고 공개 API([com.sloth.runveal.core.map.DongOverlayGeoJson]은 문자열만 들고 있다) 밖으로 안 나간다.
 */
internal object DongGeoJsonBuilder {

    data class Result(
        val fillGeoJson: String,
        val lineGeoJson: String,
        val labelGeoJson: String,
        /** 빛 이미지도 선과 **같은** 정점을 쓰도록 여기서 만든 polygon part를 함께 돌려준다 — 경계
         * GeoJSON을 따로 한 번 더 파싱하면 전국 데이터를 두 번 읽게 되고, 전처리(ring 방향 정규화)가
         * 어긋날 여지도 생긴다. */
        val polygonPartsByAdmCd2: Map<String, List<DongPolygonPart>>,
        /** 동 코드 -> 행정동 이름("부성2동"). 지도 라벨에 쓰는 것과 **같은 이름**을 홈 요약 카드도
         * 쓸 수 있게 밖으로 돌려준다 — 좌표로 `/api/v1/dong`을 또 부르지 않아도 되고, 지도에 적힌
         * 이름과 카드 이름이 어긋날 일도 없다. */
        val nameByAdmCd2: Map<String, String>,
    )

    fun build(boundaries: List<DongBoundary>, rawBoundaryGeoJson: String, percents: Map<String, Int>): Result {
        val raw = FeatureCollection.fromJson(rawBoundaryGeoJson)
        val partsByAdmCd2 = polygonPartsByAdmCd2(raw)
        val nameByAdmCd2 = boundaries.associate { it.admCd2 to it.name }

        return Result(
            fillGeoJson = buildFillGeoJson(raw, percents),
            lineGeoJson = buildLineGeoJson(partsByAdmCd2, percents),
            labelGeoJson = buildLabelGeoJson(partsByAdmCd2, nameByAdmCd2, percents),
            polygonPartsByAdmCd2 = partsByAdmCd2,
            nameByAdmCd2 = nameByAdmCd2,
        )
    }

    private fun buildFillGeoJson(raw: FeatureCollection, percents: Map<String, Int>): String {
        val features = raw.features()?.mapNotNull { feature ->
            val admCd2 = feature.getStringProperty("adm_cd2") ?: return@mapNotNull null
            feature.withLevelProperties(admCd2, percents)
        } ?: emptyList()
        return FeatureCollection.fromFeatures(features).toJson()
    }

    /**
     * 동끼리 경계를 공유하면 두 선이 같은 자리에 겹쳐 그려지는데, MapLibre는 피처 배열 순서대로(뒤에
     * 올수록 위에) 그린다. level 오름차순으로 정렬해서 레벨이 높은 쪽 선이 항상 위에 그려지게 한다 —
     * 안 그러면 어느 쪽이 덮느냐가 `partsByAdmCd2`의 순회 순서(우연)에 달려서, 예를 들어 방축동처럼
     * 낮은 레벨 동이 이웃 동 뒤에 그려지면 공유하지 않는 바깥쪽 경계만 보이는 것처럼 보일 수 있다.
     */
    private fun buildLineGeoJson(partsByAdmCd2: Map<String, List<DongPolygonPart>>, percents: Map<String, Int>): String {
        val features = mutableListOf<Feature>()
        partsByAdmCd2.entries
            .sortedBy { (admCd2, _) -> RunvealDong.levelOf(percents[admCd2] ?: 0) }
            .forEach { (admCd2, parts) ->
                val level = RunvealDong.levelOf(percents[admCd2] ?: 0)
                parts.forEach { part ->
                    (listOf(part.exterior) + part.holes).forEach { ring ->
                        val line = Feature.fromGeometry(LineString.fromLngLats(ring.map { Point.fromLngLat(it.lon, it.lat) }))
                        line.addStringProperty("adm_cd2", admCd2)
                        line.addNumberProperty("level", level)
                        features += line
                    }
                }
            }
        return FeatureCollection.fromFeatures(features).toJson()
    }

    private fun buildLabelGeoJson(
        partsByAdmCd2: Map<String, List<DongPolygonPart>>,
        nameByAdmCd2: Map<String, String>,
        percents: Map<String, Int>,
    ): String {
        // 꼬리표를 붙일 동을 여기서 가리지 않는다 — **메인 라벨에만** 붙으므로 레이어가 필터로
        // 이미 가려 놓는다([DongOverlayLayer]의 `myDongEntries`). 어느 동이 메인인지는 화면이
        // 정하는데(현위치 우선), GeoJSON은 화면보다 먼저 만들어져서 여기서는 알 수 없다.
        val features = partsByAdmCd2.mapNotNull { (admCd2, parts) ->
            val name = nameByAdmCd2[admCd2] ?: return@mapNotNull null
            val largest = parts.maxByOrNull { ringAreaAbs(it.exterior) } ?: return@mapNotNull null
            val anchor = Polylabel.pole(largest.exterior, largest.holes)
            val percent = percents[admCd2] ?: 0
            Feature.fromGeometry(Point.fromLngLat(anchor.lon, anchor.lat)).apply {
                addStringProperty("adm_cd2", admCd2)
                addStringProperty("name", name)
                // 이름을 숫자 덩어리 기준으로 쪼개 슬롯에 담는다 — 레이어가 그 사이에만 투명
                // 스페이서를 끼워 "3동"이 붙는 걸 막는다([DongOverlayLayer.NAME_SPACER_FONT_SCALE]).
                // 숫자가 없으면(대부분의 동) 슬롯을 **아예 안 쓴다** — 레이어가 `coalesce`로 `name`을
                // 집어 가므로 전국 3천여 동에 빈 속성을 다섯 개씩 달지 않아도 된다.
                val parts = splitNameAroundDigits(name)
                if (parts.size > 1) {
                    parts.take(NAME_PART_SLOTS).forEachIndexed { i, part -> addStringProperty(namePartKey(i), part) }
                }
                addNumberProperty("level", RunvealDong.levelOf(percent))
                addStringProperty("percentValue", "$percent")
                // 라벨끼리 겹칠 때 탐험률 높은 쪽을 살리는 데 쓴다([DongOverlayLayer]의 symbolSortKey).
                // 표시용 percentValue는 문자열이라 계산에 못 쓴다.
                addNumberProperty("percent", percent)
            }
        }
        return FeatureCollection.fromFeatures(features).toJson()
    }

    /**
     * 라벨 이름을 담는 슬롯 수 — `namePart0`..`namePart4`.
     *
     * [splitNameAroundDigits]가 "글자 덩어리 / 숫자 덩어리"를 번갈아 내므로 실제로는 **1개(숫자 없음)
     * 아니면 3개**("온양3동" → 온양·3·동)다. 5는 "가1나2다"처럼 숫자 덩어리가 둘인 이름까지 받는
     * 여유분이다. 남는 슬롯은 빈 문자열이라 아무것도 안 그린다.
     *
     * **표현식이 고정 구조라 슬롯 수가 필요하다** — `format`은 레이어를 만들 때 한 번 조립되므로
     * 피처마다 섹션 수가 달라질 수 없다. 레이어 쪽 상수와 **같은 값**이어야 한다.
     */
    internal const val NAME_PART_SLOTS = 5

    internal fun namePartKey(index: Int): String = "namePart$index"

    /**
     * 이름을 **숫자 덩어리**와 그 밖으로 번갈아 쪼갠다.
     * ```
     * "신사동"          -> [신사동]
     * "온양3동"         -> [온양, 3, 동]
     * "종로1·2·3·4가동"  -> [종로, 1·2·3·4, 가동]
     * ```
     * 숫자 덩어리는 **숫자로 시작해 숫자로 끝난다** — 가운뎃점 같은 구분자는 숫자 사이에 있을 때만
     * 덩어리에 들어간다. 그래야 "3·"처럼 구분자가 꼬리에 붙지 않는다.
     *
     * **덩어리 안쪽(1·2·3·4)은 쪼개지 않는다.** 거기까지 벌리면 숫자열이 흩어져 보인다 —
     * 자간 때문에 붙어 보이는 자리는 **한글과 숫자가 만나는 경계**다.
     */
    internal fun splitNameAroundDigits(name: String): List<String> {
        val digits = Regex("[0-9](?:[0-9·ㆍ・]*[0-9])?")
        val out = mutableListOf<String>()
        var last = 0
        digits.findAll(name).forEach { m ->
            if (m.range.first > last) out += name.substring(last, m.range.first)
            out += m.value
            last = m.range.last + 1
        }
        if (last < name.length) out += name.substring(last)
        return if (out.isEmpty()) listOf(name) else out
    }

    private fun Feature.withLevelProperties(admCd2: String, percents: Map<String, Int>): Feature {
        val percent = percents[admCd2] ?: 0
        addNumberProperty("level", RunvealDong.levelOf(percent))
        addStringProperty("percentValue", "$percent")
        return this
    }

    /** adm_cd2 -> 폴리곤 part(exterior + 구멍). 원본 GeoJSON에서 구멍·MultiPolygon을 그대로 보존해 뽑고,
     * 각 part는 [RingWinding.normalize]로 외곽은 반시계, 구멍은 시계로 맞춘다.
     *
     * 예전에는 인접 동의 공유 경계 정점을 15m 톨러런스로 합치는 보정(`VertexSnapper`)을 거쳤다 —
     * 서버 `index.geojson`이 동마다 따로 단순화돼 공유 경계가 몇 m씩 어긋났고, 그게 경계선이 두 줄로
     * 보이는 원인이었다. 2026-11-15 지도부터는 서버가 공유 경계를 같은 좌표로 내려주고(어긋난 정점
     * 0개), 번들 에셋도 원래 어긋나지 않아서 보정이 필요 없어졌다. 오히려 15m 안의 멀쩡한 정점까지
     * 합쳐 경계를 뭉갤 수 있어 걷어냈다. */
    private fun polygonPartsByAdmCd2(raw: FeatureCollection): Map<String, List<DongPolygonPart>> {
        val result = mutableMapOf<String, MutableList<DongPolygonPart>>()
        raw.features()?.forEach { feature ->
            val admCd2 = feature.getStringProperty("adm_cd2") ?: return@forEach
            polygonsOf(feature).forEach { polygon ->
                val rings = polygon.coordinates().map { ring ->
                    ring.map { LatLon(lat = it.latitude(), lon = it.longitude()) }
                }
                val part = RingWinding.normalize(exterior = rings.first(), holes = rings.drop(1))
                result.getOrPut(admCd2) { mutableListOf() }.add(part)
            }
        }
        return result
    }

    private fun polygonsOf(feature: Feature): List<Polygon> = when (val geometry = feature.geometry()) {
        is Polygon -> listOf(geometry)
        is MultiPolygon -> geometry.polygons()
        else -> emptyList()
    }

    private fun ringAreaAbs(ring: List<LatLon>): Double {
        var sum = 0.0
        for (i in ring.indices) {
            val a = ring[i]
            val b = ring[(i + 1) % ring.size]
            sum += a.lon * b.lat - b.lon * a.lat
        }
        return kotlin.math.abs(sum) / 2.0
    }
}
