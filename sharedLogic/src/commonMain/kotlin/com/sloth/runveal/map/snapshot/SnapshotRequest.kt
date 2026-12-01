package com.sloth.runveal.map.snapshot

import com.sloth.runveal.map.LatLon

/**
 * `docs/running/COURSE_MAP_SNAPSHOT.md` §2 — 코스 목록/기록 목록 썸네일과 러닝 결과 카드.
 *
 * [DONG_THUMBNAIL]은 홈 요약 카드의 행정동 그림이다. 경로 한 줄이 아니라 **그 동 안의 가본 길
 * 전체**를 그리고, 출발·도착 마커가 없다 — 그래서 같은 렌더러(캐시·중복 제거·MapSnapshotter)를
 * 쓰면서 그릴 레이어만 다르게 간다.
 */
enum class SnapshotVariant { THUMBNAIL, RESULT_CARD, DONG_THUMBNAIL }

data class GeoBounds(val south: Double, val west: Double, val north: Double, val east: Double)

/** 지도 스냅샷 렌더링 요청 — 크기(px)·pixelRatio·테마는 플랫폼(Android `core:map` 등)이 캐시 키에 붙인다. */
data class SnapshotRequest(
    val ownerId: String,
    val variant: SnapshotVariant,
    val routeGeoJson: String,
    val bounds: GeoBounds,
    val start: LatLon?,
    val end: LatLon?,
    /** 아직 안 가본 길만 골라 [routeGeoJson] 위에 금색으로 덧그릴 선. 전부 가본 길이면 `null`이고,
     * 그때는 [isTwoToneRoute]가 true여도 흰색 한 가지만 남는다. */
    val highlightGeoJson: String? = null,
    /**
     * 경로를 **2색으로** 그릴지 — `true`면 전체를 "이미 가본 길"(흰색)로 깔고 [highlightGeoJson]을
     * 금색으로 덧그린다. `false`면 경로색 한 가지로만 그린다.
     *
     * 러닝 기록(오늘 달린 길 / 그중 처음 간 길)과 저장한 코스(이미 가본 길 / 아직 안 가본 길)가
     * **같은 그림**을 쓴다 — 흰 선 위에 금색을 덧그리는 그 그림이다. 그래서 이름이 "러닝 기록인지"가
     * 아니라 "2색인지"다(예전 이름 `isRunRoute`는 코스에도 쓰이기 시작하면서 거짓이 됐다).
     */
    val isTwoToneRoute: Boolean = false,
    /**
     * 동 썸네일에서 **동 밖을 덮을** 폴리곤([DongThumbnailGeometry.maskGeoJson]) — 주면 그 동 모양
     * 으로 잘린 것처럼 보인다. 다른 variant는 null이다.
     */
    val dongMaskGeoJson: String? = null,
    /** 동 썸네일에 얹을 경계선([DongThumbnailGeometry.outlineGeoJson]). 주지 않으면 안 그린다. */
    val dongOutlineGeoJson: String? = null,
) {
    fun cacheKeyBase(): String = "${variant.name.lowercase()}_$ownerId"
}

object SnapshotConfig {
    const val PADDING_RATIO = 0.12
    const val MIN_SPAN_METERS = 300.0
    const val MAX_ZOOM = 16.0

    /** 스타일·선 디자인이 바뀌면 올려서 캐시를 무효화한다. 4 = 코스 썸네일에 출발지 점을 그리기
     * 시작하고(그 전엔 카드가 썸네일 **한가운데** 점을 얹고 있었다) 경로 선을 3dp → 4dp로 굵힌 버전.
     * 5 = 그 출발지 점을 지름 기준 2.5배로 키우고 도착지 점까지 그리는 버전. */
    const val STYLE_VERSION = 5

    const val ROUTE_SOURCE_ID = "snapshot-route-source"
    const val ROUTE_LAYER_ID = "snapshot-route-layer"
    const val HIGHLIGHT_SOURCE_ID = "snapshot-highlight-source"
    const val HIGHLIGHT_LAYER_ID = "snapshot-highlight-layer"
    const val ENDPOINT_SOURCE_ID = "snapshot-endpoint-source"
    const val ENDPOINT_LAYER_ID = "snapshot-endpoint-layer"
    const val START_SOURCE_ID = "snapshot-start-source"
    const val START_LAYER_ID = "snapshot-start-layer"
    const val END_SOURCE_ID = "snapshot-end-source"
    const val END_LAYER_ID = "snapshot-end-layer"

    const val DONG_MASK_SOURCE_ID = "snapshot-dong-mask-source"
    const val DONG_MASK_LAYER_ID = "snapshot-dong-mask-layer"
    const val DONG_OUTLINE_SOURCE_ID = "snapshot-dong-outline-source"
    const val DONG_OUTLINE_LAYER_ID = "snapshot-dong-outline-layer"

    /**
     * 동 썸네일의 가본 길 두께(dp). 84dp 프레임에 동 하나가 다 들어가 길이 아주 얇아지므로
     * 코스 경로([ROUTE_WIDTH_DP]와 다른 값)보다 가늘게 둔다 — 굵으면 길이 뭉쳐 덩어리로 보인다.
     */
    const val DONG_ROAD_WIDTH_DP = 1.5

    /** 동 경계선 두께(dp) — 작은 프레임이라 가늘게. */
    const val DONG_OUTLINE_WIDTH_DP = 1.0
}
