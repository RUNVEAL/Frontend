package com.sloth.runveal.map

/**
 * 지도 스타일/카메라/레이어 ID를 한곳에 모은 상수. Android `core:map`과 (추후) iOS `RunvealMap`
 * 패키지가 이 값을 같이 참조해야 두 플랫폼의 레이어 ID·스타일이 어긋나지 않는다.
 */
object MapConfig {
    const val STYLE_URL: String = "https://tiles.openfreemap.org/styles/dark"

    val SEOUL_CITY_HALL: LatLon = LatLon(lat = 37.5665, lon = 126.9780)
    const val INITIAL_ZOOM: Double = 13.0
    /**
     * A3-4(줌 인) 전환 기준. 전환 히스테리시스는 추후 정교화.
     * 동 레이어가 사라지는 기준(홈 탭이 "줌인" 러닝 포커스 UI로 바뀌는 시점)도 이 값을 그대로 쓴다.
     */
    const val ZOOM_IN_THRESHOLD: Double = 14.0

    /** 러닝을 시작할 때 맞추는 줌 — 지금 달리는 길과 다음 갈림길이 같이 보이는 정도. */
    const val RECORDING_ZOOM: Double = 16.5

    /**
     * 다른 화면에서 홈 줌인 뷰로 보낼 때 맞추는 줌(기록 탭 "러닝 시작하기" 등) — 주변 도로와 동네
     * 범위가 같이 보이는 정도다.
     *
     * [ZOOM_IN_THRESHOLD]보다 넉넉히 위에 둔다. 임계값에 딱 맞추면 전환 히스테리시스가 없어서
     * 손가락이 살짝 스쳐 축소되는 것만으로 줌아웃 UI로 되돌아간다.
     */
    const val HOME_ZOOM_IN: Double = 15.0

    /**
     * A3-1 홈 "길 단위" 지도의 줌 범위와 진입 줌.
     *
     * 하한 12는 **시·군·구가 보이는 수준**이다 — 길 단위에서 더 축소하면 길 하나하나가 겹쳐 지저분해
     * 지고, 축소로는 동네 단위(A3-2)로 넘어가지 않으므로(토글 전용) 그 아래로 갈 이유가 없다.
     * 진입 줌 16은 반경 약 400m가 보이는 정도다.
     *
     * **동네 단위에는 걸지 않는다** — 시도/시군구 경계가 [SIDO_SWITCH_ZOOM]·[SIGUNGU_SWITCH_ZOOM]
     * (8.0/9.6)에서 나와서, 12에 묶이면 볼 수가 없다. 그쪽은 [MIN_ZOOM_PREFERENCE]를 그대로 쓴다.
     */
    const val ROAD_SCALE_MIN_ZOOM: Double = 12.0
    const val ROAD_SCALE_MAX_ZOOM: Double = 19.0
    const val ROAD_SCALE_ENTRY_ZOOM: Double = 16.0

    /**
     * A3-2 홈 "동네 단위" 지도의 줌 상한과 진입 줌.
     *
     * 상한 15.9는 길 단위 진입 줌([ROAD_SCALE_ENTRY_ZOOM] = 16) 바로 아래다 — 확대해도 길 단위로
     * 넘어가지 않으므로(토글 전용) 그 위로 갈 이유가 없다.
     *
     * **하한은 두지 않는다.** 축소하면 시·군·구/시·도로 가야 해서 [MIN_ZOOM_PREFERENCE]를 그대로
     * 쓴다. 읍·면·동이 보이는 구간의 아래쪽은 [SIGUNGU_SHOW_ZOOM]이 정한다 — 사양서는 그 값을
     * 13.0으로 뒀지만 사용자 결정으로 내려갔다(그쪽 주석 참고).
     */
    const val DONG_SCALE_MAX_ZOOM: Double = 15.9

    /**
     * 동네 단위로 들어올 때 맞추는 줌 — **보던 자리는 그대로 두고 줌만** 이 값으로 바꾼다.
     *
     * 사용자 결정으로 사양서의 "직전 중심이 속한 동 전체 + 주변 동 일부가 보이도록"을 덮었다 —
     * 중심을 옮기지 않으니 보고 있던 곳에서 축척만 동네 단위로 바뀐다.
     *
     * 13.0인 근거는 **"익숙한 축척"**이다. 배포 라인(`dev`)의 홈 첫 화면이 이 줌이고 사용자가 그
     * 화면을 "동네를 보는 화면"으로 익혔다 — `dev`는 [INITIAL_ZOOM]이 13.0이고 앱 시작 포커스가
     * 줌 인자 없이 중심만 옮겨 그 값을 유지하는데, [ZOOM_IN_THRESHOLD](14.0) 아래라 동 경계가
     * 보이는 화면이다.
     *
     * **동 하나를 꽉 채우는 쪽이 아니다.** 13.0이면 화면 가로가 약 6.2km라 동 하나(한 변 1.2km쯤)가
     * 약 19%이고 이웃 동이 함께 보인다. v2에서 한때 15.0(가로 1.56km, 동이 약 77%)까지 올렸다가
     * 기기로 보고 되돌렸다 — 그쪽이 "동 하나가 여유를 두고 들어오는" 값이었지만 너무 확대돼 보였다.
     */
    const val DONG_SCALE_ENTRY_ZOOM: Double = 13.0

    /**
     * 읍·면·동 ↔ 시·군·구 전환 **히스테리시스**. 축소하다 [SIGUNGU_SHOW_ZOOM] 이하가 되면 시·군·구로
     * 내려가고, 확대하다 [DONG_RESTORE_ZOOM] 이상이 되면 읍·면·동으로 돌아온다 — 그 사이 0.3은 어느
     * 쪽도 아닌 띠여서 경계에서 레이어가 깜빡이지 않는다.
     *
     * 구현은 **임계값을 지금 단계에 따라 바꾸는** 방식이다. 레이어의 min/maxZoom 메커니즘은 그대로
     * 쓰되, 읍·면·동을 보는 중이면 양쪽 경계를 [SIGUNGU_SHOW_ZOOM]에 두고(그 아래로 내려가야 넘어감),
     * 시·군·구를 보는 중이면 [DONG_RESTORE_ZOOM]에 둔다(그 위로 올라가야 돌아옴). 앱이 드는 상태는
     * "지금 어느 단계인가" 하나뿐이다.
     *
     * 고정된 값 하나([SIGUNGU_SWITCH_ZOOM])로는 두 기준을 낼 수 없어서 이렇게 한다.
     *
     * **사양서 A3-2의 12.7/13.0을 사용자 결정으로 덮었다** — 그 값에서는 행정동이 너무 빨리
     * 시·군·구로 바뀌어 동을 찾기 힘들었다. 더 축소해도 동이 보이게 한 쌍을 함께 내렸고, 0.3
     * 간격은 유지한다(그 띠가 경계에서 레이어가 깜빡이는 걸 막는다).
     *
     * 더 내릴 여지는 [SIGUNGU_SWITCH_ZOOM](9.6, 홈 밖 화면 기준)에 닿기 전까지다 — 그 아래로 가면
     * 홈과 홈 밖의 기준이 뒤섞여 뜻이 흐려진다.
     */
    const val SIGUNGU_SHOW_ZOOM: Double = 11.5
    const val DONG_RESTORE_ZOOM: Double = 11.8

    val KOREA_BOUNDS_NORTH_WEST: LatLon = LatLon(lat = 38.7, lon = 124.5)
    val KOREA_BOUNDS_SOUTH_EAST: LatLon = LatLon(lat = 33.0, lon = 131.0)
    const val MIN_ZOOM_PREFERENCE: Double = 6.0

    const val SOURCE_VISITED_ROAD: String = "visited"
    const val LAYER_VISITED_ROAD_GLOW_OUTER: String = "visited-glow-outer"
    const val LAYER_VISITED_ROAD_GLOW_MID: String = "visited-glow-mid"
    const val LAYER_VISITED_ROAD_LINE: String = "visited-line"

    /** 러닝 중 실시간 선 — 지금까지 달린 경로 중 이미 가본 구간(흰색, glow 없음). [VisitedRoadLayer]를
     * [SOURCE_VISITED_ROAD]와 다른 소스로 한 번 더 적용한다. */
    const val SOURCE_LIVE_RUN_OLD: String = "live-run-old"

    /** 러닝 중 실시간 선 — 지금까지 달린 경로 중 처음 가보는 구간(금색 + glow, 홈 지도 "새로 탐험한
     * 길"과 같은 톤). */
    const val SOURCE_LIVE_RUN_NEW: String = "live-run-new"

    /** 코스 추천 결과 — 선택 안 된 코스/선택된 코스를 `selected` 피처 속성으로 나눠 그린다(레이어 ID는
     * `RecommendedRouteLayer`가 이 소스 ID에서 그대로 파생시킨다). */
    const val SOURCE_RECOMMENDED_ROUTE: String = "recommended-route"

    /** 코스 상세 화면이 그리는 단일 코스 선 — [SOURCE_RECOMMENDED_ROUTE]와 소스를 공유하면, 결과
     * 화면(여러 코스) ↔ 상세 화면(코스 하나) 전환 시점에 둘의 Compose 생명주기가 겹치면서 한쪽이
     * 지우는 게 다른 쪽이 막 그린 걸 지워버리는 경합이 생겨 선이 사라져 보일 수 있다. 소스를
     * 분리해서 그 경합 자체를 없앤다. */
    const val SOURCE_COURSE_DETAIL_ROUTE: String = "course-detail-route"

    /** 러닝 중 지도에 그리는 "이 코스로 러닝 시작"의 추천 코스 안내선 — 흰색 점선 하나뿐이라
     * [SOURCE_RECOMMENDED_ROUTE]/[SOURCE_COURSE_DETAIL_ROUTE]와 별도 소스로 둔다. */
    const val SOURCE_RECORDING_COURSE_GUIDE: String = "recording-course-guide"

    const val SOURCE_DONG_FILL: String = "dong-fill-src"
    const val SOURCE_DONG_LINE: String = "dong-line-src"
    const val SOURCE_DONG_LABEL: String = "dong-label-src"
    const val LAYER_DONG_FILL: String = "dong-fill"
    const val LAYER_DONG_LINE: String = "dong-line"
    const val LAYER_DONG_LABEL: String = "dong-label"

    /** 지도 가운데 보이는 "메인" 행정동 라벨 — 같은 소스를 쓰지만 더 크고 굵게 그린다.
     * 한 레이어에서 피처별로 글꼴을 바꿀 수 없어 레이어를 따로 둔다. */
    const val LAYER_DONG_LABEL_MAIN: String = "dong-label-main"

    const val SOURCE_SIGUNGU_LINE: String = "sigungu-line-src"
    const val SOURCE_SIGUNGU_LABEL: String = "sigungu-label-src"
    const val LAYER_SIGUNGU_LINE: String = "sigungu-line"
    const val LAYER_SIGUNGU_LABEL: String = "sigungu-label"

    const val SOURCE_SIDO_LINE: String = "sido-line-src"
    const val SOURCE_SIDO_LABEL: String = "sido-label-src"
    const val LAYER_SIDO_LINE: String = "sido-line"
    const val LAYER_SIDO_LABEL: String = "sido-label"

    /** 이 줌보다 확대하면 동(행정동) 레이어로, 축소하면 시군구 레이어로 바뀐다. 기기 실측으로 정함. */
    const val SIGUNGU_SWITCH_ZOOM: Double = 9.6

    /** 이 줌보다 확대하면 시군구 레이어로, 축소하면 시도(광역시·도) 레이어로 바뀐다. */
    const val SIDO_SWITCH_ZOOM: Double = 8.0

    /**
     * 기본 스타일([STYLE_URL], OpenFreeMap dark)에 내장된 지명(시/군/구/읍/면/동 등) 라벨 레이어 ID.
     * 모든 줌에서 우리 동/시군구/시도 라벨과 겹쳐 보이지 않게 이 레이어들을 항상 숨긴다.
     */
    val BASE_STYLE_PLACE_LABEL_LAYERS: List<String> = listOf(
        "place_other",
        "place_suburb",
        "place_village",
        "place_town",
        "place_city",
        "place_city_large",
        "place_state",
        "place_country_other",
        "place_country_minor",
        "place_country_major",
    )

    /** 기본 스타일에 내장된 도로 이름 라벨 레이어 ID. [BASE_STYLE_PLACE_LABEL_LAYERS]와 같은 기준으로 숨긴다. */
    val BASE_STYLE_ROAD_LABEL_LAYERS: List<String> = listOf(
        "highway_name_other",
        "highway_name_motorway",
    )

    /** 기본 스타일에 내장된 행정구역 경계선(시/도·국가 테두리) 레이어 ID. 라벨과 별개로 항상 켜져
     * 있어서, 우리 동/시군구/시도 테두리([DongOverlayLayer] 등)와 겹쳐 보이지 않게 같이 숨긴다. */
    val BASE_STYLE_BOUNDARY_LAYERS: List<String> = listOf(
        "boundary_state",
        "boundary_country_z0-4",
        "boundary_country_z5-",
    )

    /**
     * 베이스 타일의 POI 레이어(OpenMapTiles `poi`). **스타일에는 정의가 없고 타일에만 들어 있어서**,
     * 쓰려면 레이어를 직접 추가해야 한다([LAYER_BASE_LANDCOVER_GRASS]와 같은 방식).
     */
    const val SOURCE_LAYER_BASE_POI: String = "poi"

    /** 줌인에서만 띄우는 주요 장소 이름 레이어 — 우리가 추가하는 것이라 ID도 우리 것이다. */
    const val LAYER_BASE_POI_LABEL: String = "runveal-poi-label"

    /**
     * 이름을 띄울 POI 종류(`poi.subclass`) — 역과 터미널만.
     *
     * **[PLACE_LABEL_SPECS]로 대체됐다.** 역은 1단계(줌 13), 터미널은 2단계(줌 15)로 갈라졌고
     * 한 레이어에 섞여 있던 구조가 없어졌다. iOS가 전환을 끝내면 이 상수와 [LAYER_BASE_POI_LABEL],
     * [SOURCE_LAYER_BASE_POI]를 같이 지운다 — Android는 이미 안 쓴다.
     *
     * 버스 정류장(`bus_stop`)이나 상점까지 켜면 줌인 화면이 글자로 덮여 도로와 가본 길이 안 보인다.
     * 지금 필요한 건 "여기가 어디쯤인지" 알려주는 큰 기준점뿐이다.
     */
    val BASE_POI_LABEL_SUBCLASSES: List<String> = listOf("station", "bus_station")


    /** 새로 추가하는 이름 레이어의 상수 sortKey — [PLACE_LABEL_SPECS] 참고. */
    const val PLACE_LABEL_SORT_KEY: Double = 1000.0

    /**
     * 줌 단계별로 띄울 장소 이름([PlaceLabelSpec]). 단계 구분은 사용자 사양 그대로다 —
     * 13부터 "넓게 봐도 위치를 잡는 최소한의 기준점", 15부터 "출발·도착지를 고를 때 쓰는
     * 기준점", 16부터 "코스가 어디를 지나는지 읽을 때 쓰는 정보".
     *
     * **값은 추측이 아니라 실제 타일을 디코딩해서 골랐다** — 서울 z14 타일 4장(시청·강남·잠실·
     * 여의도)과 북한산 타일 1장의 `poi.subclass`/`class` 분포를 보고 정했다. 베이스 스타일
     * (OpenFreeMap dark)에는 심볼 레이어가 `water_name`·`highway_name_*`·`place_*`뿐이어서
     * **역·공원·산·강·도로명 전부 레이어를 직접 만들어야 한다**(타일에는 데이터가 있다).
     *
     * 사양 중 **빠진 것 둘** — 타일에 데이터가 없다:
     *  - **아파트 단지명**: `poi`에 apartment/residential 계열 `class`·`subclass`가 없고,
     *    `building` 레이어에는 이름 필드 자체가 없다(`colour`/`render_height`만). `landuse`의
     *    `residential`도 이름이 없다.
     *  - **지하철 출입구 번호**: `poi`에 `subclass = "subway_entrance"`가 있긴 하지만(타일 4장에
     *    240개) **이름이 있는 건 2개뿐**이다("독립문역 5번출구"처럼 번호가 `name`에 섞여 들어온다).
     *    99%가 이름이 없어서 라벨로 띄울 게 없다.
     *
     * `rank`는 쓰지 않는다 — 같은 `class` 안에서 범위가 들쭉날쭉해(`grocery` 4~794,
     * `hospital` 1~391) "대형"을 가르지 못한다. 타일 안 정렬 순서지 중요도가 아니다. 그래서
     * 대형마트·종합병원은 `subclass`로 가른다(`supermarket`/`department_store`/`mall`,
     * `hospital`만 — `clinic` 제외).
     *
     * 이름은 `name`을 그대로 쓴다. 국내 POI는 `name`이 한국어라 맞게 나오고(실측), `name:ko`는
     * 보유율이 15%뿐이라 오히려 비어 보인다. **기본 이름이 한국어가 아닌 POI는 영어로 나온다** —
     * 식으로 조립해 보정하지 않는다(SDK 버전마다 함수 이름이 달라 깨지기 쉽다).
     */
    val PLACE_LABEL_SPECS: List<PlaceLabelSpec> = listOf(
        // ── 1단계: 줌 13~ (동 단위 화면부터). 동 이름·탐험률이 주인공인 구간이라 **정말 최소한**만.
        PlaceLabelSpec(
            layerId = "runveal-label-transit",
            minZoom = 13.0,
            sourceLayer = "poi",
            field = "subclass",
            // 지하철역(`subway`)과 기차역(`station`). 버스 정류장은 2·3단계에도 넣지 않는다 —
            // 타일 4장에 713개라 화면이 글자로 덮인다.
            values = listOf("station", "subway"),
            textSizeSp = 10.0,
            alongLine = false,
        ),
        PlaceLabelSpec(
            layerId = "runveal-label-park",
            minZoom = 13.0,
            sourceLayer = "park",
            field = "class",
            // "큰 공원"을 가를 수 있는 건 국립공원뿐이다 — 도심 대형공원(여의도공원 등)은
            // `poi.class = park`에만 있고 거기엔 동네 쌈지공원까지 섞여 있어(타일 4장 183개)
            // 크기로 가를 필드가 없다.
            values = listOf("national_park"),
            textSizeSp = 10.0,
            alongLine = false,
        ),
        PlaceLabelSpec(
            layerId = "runveal-label-river",
            minZoom = 13.0,
            sourceLayer = "waterway",
            field = "class",
            values = listOf("river"),
            textSizeSp = 10.0,
            alongLine = true,
        ),
        PlaceLabelSpec(
            layerId = "runveal-label-peak",
            minZoom = 13.0,
            sourceLayer = "mountain_peak",
            field = "class",
            values = listOf("peak"),
            textSizeSp = 10.0,
            alongLine = false,
        ),
        // ── 2단계: 줌 15~ (출발·도착지를 고를 때 쓰는 기준점).
        PlaceLabelSpec(
            layerId = "runveal-label-civic",
            minZoom = 15.0,
            sourceLayer = "poi",
            field = "subclass",
            values = listOf(
                // 학교·대학 — 유치원(`kindergarten`)은 기준점이 못 되어 뺀다.
                "school", "university", "college",
                // 버스터미널 — 정류장(`bus_stop`)과 다른 값이다.
                "bus_station",
                // 구청·주민센터 같은 관공서.
                "government", "townhall", "community_centre",
                // 도서관 — `books`는 서점이라 뺀다.
                "library",
                // 대형마트.
                "supermarket", "department_store", "mall",
                // 종합병원 — `clinic`(동네 의원)은 뺀다.
                "hospital",
            ),
            textSizeSp = 9.0,
            alongLine = false,
        ),
        PlaceLabelSpec(
            layerId = "runveal-label-road",
            minZoom = 15.0,
            sourceLayer = "transportation_name",
            field = "class",
            // "큰길"만. 스타일의 `highway_name_other`를 다시 켜면 `minor`·`service`·`path`까지
            // 전부 나와(타일 4장에 808개) 길이 글자에 덮인다. 그래서 상위 등급만 따로 만든다.
            values = listOf("motorway", "trunk", "primary", "secondary"),
            textSizeSp = 9.0,
            alongLine = true,
        ),
        // ── 3단계: 줌 16~ (코스가 어디를 지나는지 읽는 구간).
        PlaceLabelSpec(
            layerId = "runveal-label-leisure",
            minZoom = 16.0,
            sourceLayer = "poi",
            field = "subclass",
            values = listOf(
                // 운동장·경기장.
                "stadium", "sports_centre", "pitch",
                // 수영장.
                "swimming_pool", "swimming",
                // 관광명소.
                "attraction", "viewpoint", "theme_park", "aquarium",
                // 미술관·공연장 — `art`·`artwork`는 작품 하나라 뺀다.
                "gallery", "arts_centre", "museum", "theatre", "cinema",
                // 성·유적.
                "castle", "ruins", "monument",
                // 종교시설 — "큰"을 가를 필드가 없어 전부 넣는다(타일 4장에 94개로 많지 않다).
                "christian", "buddhist", "confucian",
            ),
            textSizeSp = 9.0,
            alongLine = false,
        ),
        PlaceLabelSpec(
            layerId = "runveal-label-historic",
            minZoom = 16.0,
            sourceLayer = "park",
            field = "class",
            // `park` 레이어의 유적(보신각·경교장 등) — 1단계 국립공원과 같은 레이어에 섞여 있다.
            values = listOf("historic"),
            textSizeSp = 9.0,
            alongLine = false,
        ),
        PlaceLabelSpec(
            layerId = "runveal-label-stream",
            minZoom = 16.0,
            sourceLayer = "waterway",
            field = "class",
            // 작은 하천. `drain`·`ditch`는 이름이 거의 없어 뺀다(타일 4장에 5개 전부 무명).
            values = listOf("stream", "canal"),
            textSizeSp = 9.0,
            alongLine = true,
        ),
        // ── 4단계(줌 17~, 지하철 출입구 번호)는 데이터가 없어 넣지 못했다 — 위 KDoc 참고.
    )

    /** 기본 스타일의 vector 소스 ID. [LAYER_BASE_LANDCOVER_GRASS]처럼 새 레이어를 추가할 때 필요하다. */
    const val SOURCE_BASE_STYLE: String = "openmaptiles"

    const val LAYER_BASE_BUILDING: String = "building"
    const val LAYER_BASE_LANDUSE_PARK: String = "landuse_park"
    const val LAYER_BASE_LANDCOVER_WOOD: String = "landcover_wood"

    /** 다크 스타일엔 원래 없는 레이어(liberty 스타일에만 있음) — 러닝 포커스에서 새로 추가해 그린다. */
    const val LAYER_BASE_LANDCOVER_GRASS: String = "landcover_grass"

    /**
     * 기본 스타일의 간선/고속도로 레이어 ID. 동/시군구/시도 뷰([ZOOM_IN_THRESHOLD] 미만)에서는 일반
     * 도로보다 더 흐리게 깔아서, 지금 보여주는 게 길이 아니라 동네 경계라는 걸 분명히 한다.
     */
    val BASE_STYLE_MAJOR_ROAD_LAYERS: List<String> = listOf(
        "highway_major_casing",
        "highway_major_inner",
        "highway_major_subtle",
        "highway_motorway_casing",
        "highway_motorway_inner",
        "highway_motorway_subtle",
    )

    /**
     * 기본 스타일의 도로 선 레이어 ID 전체 — 보행로/이면도로부터 간선/고속도로까지. 철도(`railway_*`)와
     * 부두(`road_pier`)는 도로가 아니라 제외한다. "안 가본 길" 보기에서 이 레이어들의 색을 한 번에
     * 바꿔 도로를 강조한다. `*_casing`은 `*_inner` 아래에 더 두껍게 깔리는 외곽선이라, 둘 다 같은 색으로
     * 덮어야 도로가 테두리 없는 한 덩어리 선으로 보인다.
     */
    val BASE_STYLE_ROAD_LAYERS: List<String> = listOf(
        "highway_path",
        "highway_minor",
    ) + BASE_STYLE_MAJOR_ROAD_LAYERS
}
