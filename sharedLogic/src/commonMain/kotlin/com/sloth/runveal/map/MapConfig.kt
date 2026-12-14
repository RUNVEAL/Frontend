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


    /** 새로 추가하는 이름 레이어의 상수 sortKey — [PLACE_LABEL_SPECS] 참고. */
    const val PLACE_LABEL_SORT_KEY: Double = 1000.0

    /** [PlaceLabelSpec.minZoom]에 주는 "줌 제한 없음" — 0이면 레이어에 하한이 안 걸린다. */
    private const val ALL_ZOOM: Double = 0.0

    /**
     * 지도 위 라벨의 자간(em) — 시안이 "사용된 폰트 전체 자간 조정"으로 지정한 **-5%**다.
     * 단위가 em이라 글자 크기가 섞인 라벨에서도 각 줄에 비례해 걸린다.
     *
     * 자간은 공용 spec이 아니라 **플랫폼 레이어 코드에서 거는 값**이라, 양쪽이 각자 숫자를 적으면
     * 조용히 갈린다. 그래서 상수를 여기 둔다.
     *
     * **쓰는 곳 — 안드로이드 동 라벨만 빠져 있다.**
     * ```
     * 장소 이름 (Android·iOS)   이 상수 (-0.05)
     * 동 라벨 (iOS)             이 상수 (-0.05)
     * 동 라벨 (Android)         -0.10  ← DongOverlayLayer.LABEL_LETTER_SPACING_EM_AOS
     * ```
     * 마지막 줄은 2026-12-03 사용자가 "동라벨 자간 -10퍼로 안드로이드만"이라고 해서 갈린 값이다.
     * 한때 넷이 전부 이 상수였으니 **"같아 보이는데 왜 안 합쳤지"가 아니라 일부러 가른 것**이다.
     *
     * **시군구·시도 라벨에는 아직 안 걸려 있다**(= 엔진 기본값 0). 사용자가 장소 이름을 물어본
     * 자리에 답한 값이라 거기까지 넓히지 않았다. "왜 얘만 다르냐"는 이 때문이다.
     */
    const val MAP_LABEL_LETTER_SPACING_EM: Double = -0.05

    /**
     * 띄울 장소 이름([PlaceLabelSpec]). **줌 구분이 없다 — 전부 모든 줌에서 띄운다**
     * (2026-12-03 사용자 지시: "장소 이름(POI)를 그냥 줌 관계 없이 다 띄워줘").
     *
     * 분류는 사용자가 준 다섯 묶음 그대로다 — 이동 / 러닝 중 찾는 것 / 운동·여가 / 생활 편의 /
     * 문화·기타. [PlaceLabelSpec.minZoom]은 필드를 남겨 두고 값만 0으로 뒀다(줌 단계를 되살릴 때
     * 구조를 다시 만들지 않아도 되게).
     *
     * ## 레이어 수 = spec 수
     * 양쪽 플랫폼 모두 spec 하나당 **심볼 레이어 하나**를 만들고, 레이어마다 매 프레임 충돌 판정이
     * 돈다. 그래서 **항목별로 쪼개지 않고 묶음으로 넣는다** — 같은 `sourceLayer`·`field`·크기면
     * `values`에 몰아넣는다. 항목 50개를 spec 50개로 풀면 레이어가 50개가 된다.
     *
     * ## `class`로 가르고, 꼭 필요할 때만 `subclass`
     * `class` 하나가 우리가 원하는 항목들과 그대로 겹치는 경우가 대부분이다(`railway` =
     * 지하철+기차역, `lodging` = 호텔+모텔+게스트하우스, `grocery` = 마트+백화점+시장). `class`로
     * 가르면 **`subclass`가 비어 있는 피처도 잡힌다** — 실측에서 `pitch`는 61개 중 9개가,
     * `place_of_worship`은 5개 중 4개가 `subclass` 없이 이름만 갖고 있었다.
     *
     * `subclass`가 필요한 건 **`class`가 원치 않는 것까지 끌고 오는 둘뿐**이라 한 레이어로 묶었다:
     * `shop`(편의점·쇼핑몰만 — 옷·화장품·문구까지 2,000개가 딸려 온다), `office`(관공서만 — 회사·
     * 로펌·보험까지 240개가 딸려 온다).
     *
     * ## 값은 추측이 아니라 타일 디코딩 결과다
     * z14 타일 6장(서울시청·강남·잠실·여의도·북한산·아산)의 `poi` 19,104개를 `class`/`subclass`별로
     * 세어서 골랐다. **이름이 있는 것만 라벨이 된다**(필터에 `has(name)`이 있다).
     *
     * ### 사용자 목록 중 띄울 수 없는 것 — 억지로 넣지 않았다
     * **타일에 분류 자체가 없다**: 케이블카, 벤치, 캠핑장, 동물원, 묘지, 등대, 교도소.
     *
     * **분류는 있는데 이름이 없다**(라벨로 띄울 글자가 없다):
     * ```
     * 쓰레기통  waste_basket      0 / 49
     * 출입구    subway_entrance   2 / 242   ("독립문역 5번출구"처럼 섞여 들어온 2개뿐)
     * 식수대    drinking_water    4 / 42
     * 화장실    toilets          12 / 117
     * 수영장    swimming_pool     0 / 4     (`swimming` 1개만 이름이 있다)
     * ```
     * 뒤 넷은 **그래도 넣어 뒀다** — 수가 적어 레이어를 늘리지 않고 기존 묶음에 얹히고, 이름이 붙은
     * 몇 개는 실제로 쓸모가 있어서다. `waste_basket`·`recycling`은 0개라 뺐다.
     *
     * **거의 없는 것**: 항구는 `ferry_terminal` 4개(이름 2개)가 전부다. `harbour`/`port` 분류가 없다.
     *
     * ### 뺀 것 — 음식점과 미용실
     * 2026-12-03 사용자: "음식점 헤어샵은 빼줄래?" **이 둘이 전체의 63%였다**(음식점 5,823 +
     * 미용실 3,415). 둘 다 `class`에 같은 이름 `subclass` 하나만 들어 있어서 — `restaurant`에는
     * `restaurant`만, `hairdresser`에는 `hairdresser`만 — **값 두 개를 빼는 것으로 끝났다.**
     * 패스트푸드·술집·베이커리·카페는 전부 **별도 `class`**(`fast_food`/`bar`/`beer`/`bakery`/
     * `cafe`)라 같이 빠지지 않는다. `subclass`로 가를 일이 없었으니 빈 `subclass` 손실도 없다.
     *
     * ## 대가 — 축소하면 화면이 글자로 덮인다
     * 타일 한 장(z14)에 들어가는 **이름 있는** 라벨 수다(음식점·미용실을 뺀 뒤).
     * ```
     *            뺀 뒤    (뺀 전)
     * 서울시청    2,613    5,489
     * 강남        1,131    5,126
     * 잠실          681    1,723
     * 여의도        638    1,931
     * 아산          371      403   ← 8%만 줄었다. 지방은 애초에 음식점·미용실 데이터가 적다
     * 북한산         35       35
     * ```
     * **지역 편차가 크게 남는다** — 서울 도심은 여전히 아산의 7배다. 더 줄여야 하면 다음 후보는
     * 편의점(672)·버스정류장(822)·카페(780)인데, 전부 사용자가 명시로 넣으라고 한 항목이라
     * **보고 판단할 몫이다.** 줌 단계를 되살리려면 `minZoom`에 값을 다시 넣으면 된다.
     *
     * **동 라벨과의 충돌은 미검증이다.** [PLACE_LABEL_SORT_KEY]와 레이어 순서로 우리 라벨이
     * 이기게 해 뒀지만(자세한 건 `PlaceLabelLayers` 주석), 하한이 0이 되면서 시도·시군구 뷰에서도
     * POI가 깔린다 — **축소 상태를 기기에서 꼭 봐야 한다.**
     *
     * 이름은 `name`을 그대로 쓴다. 국내 POI는 `name`이 한국어라 맞게 나오고(실측), `name:ko`는
     * 보유율이 15%뿐이라 오히려 비어 보인다. **기본 이름이 한국어가 아닌 POI는 영어로 나온다** —
     * 식으로 조립해 보정하지 않는다(SDK 버전마다 함수 이름이 달라 깨지기 쉽다).
     *
     * `rank`는 쓰지 않는다 — 같은 `class` 안에서 범위가 들쭉날쭉해(`grocery` 4~794,
     * `hospital` 1~391) "대형"을 가르지 못한다. 타일 안 정렬 순서지 중요도가 아니다.
     */
    val PLACE_LABEL_SPECS: List<PlaceLabelSpec> = listOf(
        // -- 이동 -- 지하철·기차역, 버스터미널·정류장, 출입구, 주차장, 주유소, 전기차 충전소, 항구.
        // 길을 잡는 기준점이라 한 단계 크게 띄운다.
        PlaceLabelSpec(
            layerId = "runveal-poi-transit",
            minZoom = ALL_ZOOM,
            sourceLayer = "poi",
            field = "class",
            values = listOf(
                "railway", // 지하철(subway) + 기차역(station)
                "bus", // 정류장(bus_stop 822개) + 터미널(bus_station)
                "parking", // 395개 중 이름은 41개 — 이름 있는 것만 뜬다
                "fuel", // 주유소 + 전기차 충전소(charging_station)
                "ferry_terminal", // 항구에 해당하는 유일한 분류
                "entrance", "gate", // 출입구 — 이름이 거의 없어 실제로는 몇 개 안 뜬다
            ),
            textSizeSp = 10.0,
            alongLine = false,
        ),
        // -- 러닝 중 찾는 것 -- 화장실, 식수대, 쉼터, 카페, 약국, 병원, 마트.
        // 편의점은 `shop` subclass라 아래 subclass 묶음에 있다.
        PlaceLabelSpec(
            layerId = "runveal-poi-running",
            minZoom = ALL_ZOOM,
            sourceLayer = "poi",
            field = "class",
            values = listOf(
                "toilets", "drinking_water", "shelter",
                "cafe",
                "pharmacy",
                "hospital", "doctors", "dentist", // 종합병원 + 의원 + 치과
                "grocery", // 마트(supermarket) + 백화점 + 시장(marketplace)
            ),
            textSizeSp = 9.0,
            alongLine = false,
        ),
        // -- 운동·여가 -- 운동장·경기장, 수영장, 골프장, 놀이터, 공원, 관광명소.
        PlaceLabelSpec(
            layerId = "runveal-poi-sports",
            minZoom = ALL_ZOOM,
            sourceLayer = "poi",
            field = "class",
            values = listOf(
                "stadium", "sports_centre", "pitch", // pitch는 축구장·테니스장 등 — subclass가 빈 것도 있다
                "swimming", "swimming_pool", "ice_rink",
                "golf",
                "playground", "dog_park",
                "park", "garden", // 동네 공원 — `park` 소스 레이어의 국립공원과 별개다(아래)
                "attraction", "theme_park", "aquarium", // 관광명소 + 전망대(viewpoint)
            ),
            textSizeSp = 9.0,
            alongLine = false,
        ),
        // -- 생활 편의 -- 은행·ATM, 우체국, 도서관, 학교·대학, 시청·관공서, 경찰서, 소방서,
        // 세탁소, 패스트푸드, 술집, 베이커리, 숙박.
        PlaceLabelSpec(
            layerId = "runveal-poi-daily",
            minZoom = ALL_ZOOM,
            sourceLayer = "poi",
            field = "class",
            values = listOf(
                "bank", "atm",
                "post", // 우체국(post_office) — 우체통(post_box)은 이름이 없어 안 뜬다
                "library", // 도서관 + 서점(books) — 가르려면 subclass가 필요한데 서점도 기준점이라 둔다
                "school", "college", // 학교 + 유치원 / 대학 + 전문대
                "town_hall", // 시청·주민센터(townhall) + 주민회관 + 법원
                "police", "fire_station",
                "laundry",
                // 음식점(`restaurant`)과 미용실(`hairdresser`)은 **일부러 뺐다** — 위 KDoc의 "뺀 것" 참고.
                "fast_food", "bakery",
                "bar", "beer", // 술집(bar·nightclub) + 펍
                "lodging", // 호텔·모텔·게스트하우스·호스텔
            ),
            textSizeSp = 9.0,
            alongLine = false,
        ),
        // -- 문화·기타 -- 미술관, 공연장, 성·유적, 기념물, 종교시설, 안내소, 동물병원.
        PlaceLabelSpec(
            layerId = "runveal-poi-culture",
            minZoom = ALL_ZOOM,
            sourceLayer = "poi",
            field = "class",
            values = listOf(
                "art_gallery", "museum", // 갤러리·아트센터·작품 + 박물관
                "theatre", "cinema",
                "castle", "monument", // 성·유적(ruins) + 기념물
                "place_of_worship", // 교회·사찰·향교 — subclass가 빈 것도 있어 class로 가른다
                "information", // 관광안내소 + 이정표(guidepost 193개) + 안내판
                "veterinary",
            ),
            textSizeSp = 9.0,
            alongLine = false,
        ),
        // -- `subclass`로만 가를 수 있는 것 -- `class`로 가르면 원치 않는 게 딸려 온다.
        PlaceLabelSpec(
            layerId = "runveal-poi-subclass",
            minZoom = ALL_ZOOM,
            sourceLayer = "poi",
            field = "subclass",
            values = listOf(
                // 편의점·쇼핑몰. `class = shop`으로 가르면 옷·화장품·문구·안경까지 2,000개가 온다.
                "convenience", "mall",
                // 관공서. `class = office`로 가르면 회사·로펌·보험·부동산까지 240개가 온다.
                "government",
            ),
            textSizeSp = 9.0,
            alongLine = false,
        ),
        // -- poi 말고 다른 소스 레이어 -- 공원·유적·강·하천·산·도로명. 사용자 목록 밖이지만 이미
        // 있던 기능이라 유지하고, 줌 하한만 함께 없앤다.
        PlaceLabelSpec(
            layerId = "runveal-label-park",
            minZoom = ALL_ZOOM,
            sourceLayer = "park",
            field = "class",
            // 국립공원. 도심 대형공원은 `poi.class = park`에만 있다(위 운동·여가 묶음).
            values = listOf("national_park"),
            textSizeSp = 10.0,
            alongLine = false,
        ),
        PlaceLabelSpec(
            layerId = "runveal-label-historic",
            minZoom = ALL_ZOOM,
            sourceLayer = "park",
            field = "class",
            // `park` 레이어의 유적(보신각·경교장 등) — 국립공원과 같은 레이어에 섞여 있다.
            values = listOf("historic"),
            textSizeSp = 9.0,
            alongLine = false,
        ),
        PlaceLabelSpec(
            layerId = "runveal-label-river",
            minZoom = ALL_ZOOM,
            sourceLayer = "waterway",
            field = "class",
            values = listOf("river"),
            textSizeSp = 10.0,
            alongLine = true,
        ),
        PlaceLabelSpec(
            layerId = "runveal-label-stream",
            minZoom = ALL_ZOOM,
            sourceLayer = "waterway",
            field = "class",
            // 작은 하천. `drain`·`ditch`는 이름이 거의 없어 뺀다.
            values = listOf("stream", "canal"),
            textSizeSp = 9.0,
            alongLine = true,
        ),
        PlaceLabelSpec(
            layerId = "runveal-label-peak",
            minZoom = ALL_ZOOM,
            sourceLayer = "mountain_peak",
            field = "class",
            values = listOf("peak"),
            textSizeSp = 10.0,
            alongLine = false,
        ),
        PlaceLabelSpec(
            layerId = "runveal-label-road",
            minZoom = ALL_ZOOM,
            sourceLayer = "transportation_name",
            field = "class",
            // "큰길"만. 스타일의 `highway_name_other`를 다시 켜면 `minor`·`service`·`path`까지
            // 전부 나와(타일 4장에 808개) 길이 글자에 덮인다. 그래서 상위 등급만 따로 만든다.
            values = listOf("motorway", "trunk", "primary", "secondary"),
            textSizeSp = 9.0,
            alongLine = true,
        ),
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
