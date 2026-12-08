package com.sloth.runveal.core.map.internal.maplibre

import androidx.compose.ui.graphics.toArgb
import com.sloth.runveal.core.map.DongOverlayGeoJson
import com.sloth.runveal.core.map.MapOverlayLevel
import com.sloth.runveal.core.map.RegionTier
import com.sloth.runveal.designsystem.map.RunvealDong
import com.sloth.runveal.map.MapConfig
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.Layer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection

/**
 * 동 채우기/테두리/라벨. 면은 완주율 단계와 무관하게 [RunvealDong.style] 0단계(투명) 고정이다 — 단계별
 * 밝기는 [com.sloth.runveal.core.map.internal.maplibre.DongGlowImageLayer]가 올리는 빛 이미지가 전담하므로,
 * 그 아래 면까지 단계별로 다르면 이미지 로딩 전후로 같은 동이 두 번 다른 색으로 보인다. 테두리는 반대로
 * [RunvealDong.style]의 단계별 색을 그대로 써서, 빛 이미지가 뜨기 전에도 테두리만으로 완주율 단계를
 * 바로 알 수 있게 한다. 라벨 글자색만 Composable 컨텍스트가 필요해서 [MapColors]로 받는다. 탭해서
 * 강조하는 선택 상태 같은 인터랙션은 feature 레이어 몫이라 이번 범위엔 넣지 않는다.
 *
 * [MapConfig.SIGUNGU_SWITCH_ZOOM]~[MapConfig.ZOOM_IN_THRESHOLD] 사이에서만 보인다. 그보다 축소하면
 * [SigunguOverlayLayer]의 시군구 레이어로 전환되고, 그보다 확대해 홈 탭이 "줌인"(러닝 시작 UI)
 * 상태로 바뀌면 동 라벨은 숨는다 — 러닝 포커스 화면에서 동 퍼센티지가 거슬리지 않게 하기 위함.
 */
internal object DongOverlayLayer {
    private const val LINE_WIDTH_DP = 1.2f
    /**
     * 라벨 글자 크기의 기준 — 동 이름(caption/s-regular)과 % 기호(unit/s)가 둘 다 11이라 이걸
     * 기준으로 두고, 더 큰 숫자(num/s = 14)만 [PERCENT_VALUE_FONT_SCALE]로 키운다.
     *
     * 글꼴은 지도 스타일이 가진 glyph(Noto Sans)만 쓸 수 있어서 Pretendard/Geist로는 못 바꾼다 —
     * 토큰에서 **크기와 색만** 옮겨 온다.
     */
    private const val LABEL_SIZE_SP = 11f

    /** 라벨 줄바꿈 — 소스 줄바꿈과 헷갈리지 않게 상수로 둔다. */
    private const val LINE_BREAK = "\n"

    /** num/s(14) ÷ 기준 11 — 퍼센트 숫자만 이만큼 키운다. */
    private const val PERCENT_VALUE_FONT_SCALE = 14f / LABEL_SIZE_SP
    private val LABEL_FONT = arrayOf("Noto Sans Regular")

    /**
     * 메인 동 라벨 배율 — 이름 14 · 숫자 28 · `%` 16을 기준 11로 나눈 값.
     *
     * **숫자 28 · `%` 16은 토큰(num/l 32 · unit/l 20)도, 시안도 아니다.** 지도 라벨은 **24px em SDF
     * 아틀라스**에서 글리프를 가져다 키워 그리므로 **키울수록 흐려진다** — density 2.63에서 32dp는
     * 84px이라 3.51배 확대고, 28dp는 73.6px이라 **3.07배**다. 흐림을 줄이려고 내린 값이다.
     * ```
     * 가장자리 전이 폭(실측, 같은 스크린샷 안에서 10~90% 선형보간)
     *   지도 "0"   28dp  → 2.92px     ← SDF 3.07배 확대
     *   Compose "0%" 패널 → 1.57px     ← 벡터를 직접 래스터라이즈
     * ```
     * **더 내리지 않는 한 패널만큼 선명해지지 않는다**(아직 1.86배 흐리다) — halo·opacity·중복
     * 렌더는 전부 배제했고 남은 원인은 확대뿐이다. "왜 아직 흐리냐"는 질문이 오면 이 트레이드오프다.
     *
     * **시안("Noto Sans ver." 프레임)도 숫자 32 · `%` 18이다 — 알고도 안 올린다.** 2026-12-08에
     * 시안을 다시 대조해 확인했고(시안의 행간 32·16은 `숫자 32 + 행간 1.00`에서 정확히 떨어진다),
     * 그래도 사용자가 **"자간만 보면 될듯"**이라고 정해 28 · 16 · 행간 1.09를 그대로 뒀다.
     * 올리려면 흐림이 3.07배 → 3.51배로 돌아가고 iOS([IosDongOverlay]도 28/16)까지 같이 올려야
     * 양쪽이 안 갈린다 — 둘 다 감수할 때만 손댈 것.
     *
     * **48px 글리프를 구워 해결하는 길은 접었다.** 글리프 PBF에 **em 크기를 담을 필드가 없어**
     * 엔진이 24를 상수로 가정하므로 `text-size`를 절반으로 주는 우회가 필요하고, 무엇보다
     * **한글까지 48px로 구우면 22~30MB**다. 한글을 `localIdeographFontFamily`로 기기 폰트에 넘기면
     * 1MB 미만이 되지만 **글꼴이 기기마다 달라져** Noto Sans 통일이 깨진다.
     */
    private const val MAIN_NAME_FONT_SCALE = 14f / LABEL_SIZE_SP
    private const val MAIN_PERCENT_VALUE_FONT_SCALE = 28f / LABEL_SIZE_SP
    private const val MAIN_PERCENT_UNIT_FONT_SCALE = 16f / LABEL_SIZE_SP

    /**
     * 동 라벨 자간 — **안드로이드만 -0.20이다.** 이 값이면 숫자와 `%`가 붙는데, 그건 그 자리에만
     * 폭을 되돌리는 [PERCENT_SPACER_FONT_SCALE]이 막는다. **둘은 한 묶음이라 따로 바꾸지 말 것.**
     *
     * ```
     *                     자간      상수
     * 동 라벨 (Android)   -0.20     여기, LABEL_LETTER_SPACING_EM_AOS
     * 동 라벨 (iOS)       -0.05     MapConfig.MAP_LABEL_LETTER_SPACING_EM
     * 장소 이름 (양쪽)     -0.05     MapConfig.MAP_LABEL_LETTER_SPACING_EM
     * ```
     *
     * **경위 — 두 번 갈라지고 한 번 합쳐진 자리다. 손대기 전에 읽을 것.**
     * - 2026-12-03 "동라벨 자간 -10퍼로 안드로이드만" → Android만 -0.10.
     * - 2026-12-08 양쪽 실기 스크린샷 비교에서 "자간이 다르다" → **-0.05(공용 상수)로 합쳤다.**
     * - 같은 날 "자간 문제 없으면 더 좁혀보자" → 에뮬레이터 실측으로 -0.15, 이어서 -0.20까지 내렸다.
     *   **iOS는 그대로 둔다**("IOS는 고치지 않는쪽으로", 사용자 지시) — 그래서 양쪽이 또 갈렸다.
     *   맞추려면 iOS 자간도 내리고 `MapExpressions.swift`에 같은 스페이서를 넣어야 한다.
     *
     * ## 실측 (에뮬레이터 density 2.625, 일반 라벨 "청운효자동" 이름 줄)
     * ```
     *   자간      이름 폭    0과 %
     *   0.0       137px     여유
     *  -0.05      131px     여유      ← 시안(-5%)·iOS 값
     *  -0.10      125px     빠듯
     *  -0.15      119px     닿는다
     *  -0.20      115px     파고든다  ← 지금 값. 스페이서로 되돌린다
     * ```
     * 한 단계(0.05em)가 칸당 `0.05 x 11sp x density = 1.44px`이고 실측이 그대로 맞았다 —
     * **엔진은 음수 자간도 정확히 반영한다.** "안 먹는 것 아니냐"는 의심을 이 표로 지웠으니,
     * 같은 의심이 또 오면 재지 말고 여기를 보면 된다.
     *
     * ⚠ **자간은 절대 px 상수다 — 섹션 크기에 비례하지 않는다.** 레이어 기준 크기(11sp)로만 정해져
     * 큰 라벨에서는 이름(14sp)에 -15.7%, 숫자(28sp)에 -7.9% 꼴로 걸린다. "큰 라벨이 덜 조여
     * 보인다"는 착시가 아니라 이 구조다.
     */
    private const val LABEL_LETTER_SPACING_EM_AOS = -0.20f

    /**
     * 메인·일반 라벨의 행간.
     *
     * ## 줄 간격이 정해지는 식 (실측으로 확인)
     * MapLibre는 다음 줄 baseline까지의 거리를 **행간만으로 정하지 않는다** — 그 줄에서 가장 큰
     * 세그먼트 배율이 더해진다(셰이퍼가 `lineHeight + (maxScale - 1) x ONE_EM`을 쌓는다).
     * ```
     * baseline 간격 = 기준크기 x 행간 + (줄 최대 섹션 크기 - 기준크기)
     *               = 11m + (S - 11)
     * 보이는 간격   = baseline 간격 - 아랫줄 잉크 높이
     * ```
     * density 2.63 스크린샷들을 이 식과 `행간 x 최대크기` 식에 맞춰 보면 오차 합이 **2.39dp 대
     * 4.67dp**로 갈린다 — 28dp 숫자 줄에서 실측 28.90에 대해 이 식은 28.99, 다른 식은 30.52다.
     * **"행간에 글자 크기를 곱한다"고 보면 안 된다.**
     *
     * ## 1 미만으로 내리지 마라 — 줄이 무너진다
     * 식만 보면 큰 글자가 든 줄은 `(S - 11)`이 이미 간격을 벌어 놓아 행간을 **0.29까지** 내려도
     * 간격이 양수로 남는다. **그렇지 않다.** 메인에 0.47을 넣고 실기에서 본 결과:
     * ```
     *            예측(식)   실측
     * 위 간격     2.02     0.76     거의 붙었다
     * 아래 간격   2.03    -7.98     꼬리표가 숫자 한가운데 포개졌다
     * ```
     * **라벨이 읽히지 않았다.** 1.09에서는 식이 잘 맞았으므로(28.99 대 28.90) **1 아래 어딘가에서
     * 동작이 달라진다** — 어디서부터인지는 안 재 봤다. **하한을 1로 보고 들어가지 않는다.**
     *
     * 따라서 **"줄 사이 2dp"는 이 구조에서 불가능하다.** 숫자 줄은 `(S - 11)`만으로 17dp를 벌어
     * 놓는데 잉크가 20.15dp라, 2dp까지 좁히려면 행간이 0.47이어야 하고 그건 무너지는 영역이다.
     * 2026-12-03 사용자가 사양을 **"숫자 기준 위아래가 비슷하게"**로 바꾼 배경이다.
     *
     * ## 값의 출처
     * 1.09·1.16은 원래 "줄 사이 2dp"를 틀린 식(`행간 x 최대크기`)으로 유도한 값이라 **근거가 있는
     * 수는 아니다.** 다만 실기에서 멀쩡히 읽히고(위 8.75, 일반 4.56) 사용자가 지적한 적도 없어
     * 그대로 둔다. **고칠 일이 생겨도 1 미만으로는 가지 말 것.**
     */
    private const val MAIN_LINE_HEIGHT_EM = 1.09f
    private const val LABEL_LINE_HEIGHT_EM = 1.16f

    /**
     * 꼬리표 줄에 끼우는 **보이지 않는 글자**의 배율과 글자.
     *
     * ## 왜 필요한가 — 숫자 줄의 위아래를 비슷하게 만든다
     * 사양은 **"퍼센테이지 숫자 기준으로 위아래가 비슷하게"**다(2026-12-03, 그 전의 "줄 사이 2dp"는
     * 폐기 — [MAIN_LINE_HEIGHT_EM] 참고). 위 간격은 숫자 크기가 정해서 8.75dp인데, 꼬리표 줄은
     * `S = 11`이라 `(S - 11)` 항이 0이라 3.80dp밖에 안 된다 — 아래가 절반 이하로 좁아 꼬리표가
     * 숫자에 붙어 보인다. 그 줄에도 큰 섹션을 넣어 위에 맞춘다.
     * ```
     * 11 x 1.09 + (S - 11) - 8.75 = 8.75  →  S = 16.51dp  →  배율 16.51 / 11 = 1.50
     * ```
     * 0.5dp 안쪽 차이는 눈에 안 보이므로 소수 둘째 자리까지 맞출 필요는 없다.
     *
     * ## 왜 투명 글자인가 — 줄바꿈 세그먼트는 안 먹는다(실측 확인)
     * 가장 먼저 떠오르는 길은 **줄바꿈 세그먼트에만 배율을 거는 것**이다. 글자가 안 보이니 꼬리표
     * 크기를 그대로 두고 줄 높이만 올릴 수 있을 것 같지만, **안 먹는다.** 1.59를 걸고 실기에서 재 보니
     * 아래 간격이 3.80dp였는데, 이는 배율이 **빠진** 모델(11m = 11.99 → 간격 3.24)에 맞고 들어간
     * 모델(19.02 → 간격 10.28)과는 7dp 어긋난다. **셰이퍼가 줄을 나눌 때 줄바꿈 문자를 버려서**
     * 어느 줄의 섹션에도 들어가지 않기 때문이다.
     *
     * 같은 이유로 **공백도 위험하다** — 줄 경계의 공백은 보통 함께 trim된다. 그래서 **실제 글리프가
     * 있는 글자를 투명색으로** 넣는다. 섹션에 확실히 잡히고, 색이 투명이라 안 보인다.
     * halo가 켜져 있으면 테두리만 남아 이 길이 막히는데, 이 레이어는 halo를 안 쓴다.
     *
     * 폭이 좁은 글자를 쓰고 **꼬리표 양쪽에 대칭으로** 넣는다 — 한쪽에만 넣으면 가운데 정렬이
     * 반 칸 밀린다. 대신 겹침 판정 상자가 글자 두 개분 넓어진다.
     */
    private const val TAG_SPACER_FONT_SCALE = 1.50f
    private const val TAG_SPACER_GLYPH = "l"

    /**
     * 숫자와 `%` 사이에 끼우는 **보이지 않는 글자**의 배율 — 자간이 그 자리에서 먹은 만큼을 되돌린다.
     *
     * ## 왜 필요한가 — 자간을 조이면 `%`가 숫자에 먼저 붙는다
     * [LABEL_LETTER_SPACING_EM_AOS]는 **레이어 속성**이라 글자 사이 **전부**에 똑같이 걸린다 — 이름
     * 글자 사이뿐 아니라 `0`과 `%` 사이에도. 그런데 그 둘 사이 여백은 원래 좁아서, 이름이 보기 좋아질
     * 만큼 조이면 `%`가 먼저 숫자를 파고든다(실측: 에뮬레이터 density 2.625, 일반 라벨 기준).
     * ```
     *   자간     이름 폭     0과 % 사이
     *   0.0      137px      여유
     *  -0.05     131px      여유
     *  -0.10     125px      빠듯
     *  -0.15     119px      닿는다
     *  -0.20     115px      파고든다
     * ```
     * `format` 섹션이 따로 가질 수 있는 건 `font-scale`·`text-font`·`text-color`뿐이라
     * **"이름만 조이고 숫자-%는 둔다"는 자간으로는 안 된다.** 그래서 그 자리에만 폭을 되돌린다.
     *
     * ## 배율의 근거
     * 글자를 하나 끼우면 그 자리가 `자간 → 2x자간 + 글리프 폭`이 된다. "l"의 자폭이 약 0.26em이라
     * 배율 s에서 `0.26 x 11sp x s = 7.5s px`만큼 벌어진다(density 2.625). 목표를 정하면 값이 나온다.
     * ```
     * 2 x 자간 + 7.5s = 목표
     * 2 x (-5.78) + 7.5s =  0.00  ->  s = 1.55   <- 지금 값. **자간이 없을 때와 같은 간격**
     * 2 x (-5.78) + 7.5s = -1.44  ->  s = 1.35      자간 -0.05일 때와 같은 간격(직전 값)
     * ```
     * 처음엔 -0.05 기준(1.35)으로 맞췄는데 2026-12-09 사용자가 **"조금만 더 떨어뜨려 달라"**고 해서
     * 기준을 자간 0으로 올렸다 — 숫자와 `%`는 자간을 안 줘도 원래 가까운 조합이라(실측 3px, 한글
     * 사이는 6~8px) 기준을 0으로 둬도 넉넉하지 않다.
     *
     * **자간을 바꾸면 이 값도 같이 바꾼다** — 안 바꾸면 그만큼 `%`가 다시 숫자로 파고든다.
     *
     * ## 왜 투명 글자인가
     * [TAG_SPACER_FONT_SCALE]과 같은 이유다 — 줄바꿈 세그먼트·공백은 셰이퍼가 버리거나 trim해서
     * 안 먹는다. 실제 글리프를 투명색으로 넣어야 섹션에 잡힌다. 이 레이어는 halo가 없어 자국도 안 남는다.
     * 꼬리표 쪽과 달리 **줄 높이에는 영향이 없다** — 이 줄의 최대 섹션은 숫자(28/14)라 11은 묻힌다.
     *
     * **iOS에는 없다.** 2026-12-08 사용자가 "iOS는 고치지 않는 쪽으로"라고 정했다 — 그래서 동 라벨
     * 자간이 양쪽에서 다시 갈린다(Android만 더 좁다). 맞추려면 `MapExpressions.swift`의 같은 자리에
     * 같은 섹션을 넣고 iOS 자간도 같이 내려야 한다.
     */
    private const val PERCENT_SPACER_FONT_SCALE = 1.55f

    /**
     * 이름 안 **한글과 숫자가 만나는 자리**에 끼우는 투명 글자의 배율 — [PERCENT_SPACER_FONT_SCALE]과
     * 같은 기법, 같은 이유다.
     *
     * ## 왜 거기만 붙나
     * 자간은 칸마다 **같은 px**를 뺀다(지금 -0.20em = 5.78px). 그런데 조합마다 원래 여백이 다르다 —
     * 한글은 **전각**이라 자폭 1em에 잉크가 0.8em(실측 23px / em 28.9px)이어서 양옆에 0.1em씩
     * 여백이 있고, 숫자는 **반각에 가까워**(자폭 0.57em) 여백이 거의 없다. 그래서 같은 양을 빼면
     * 한글끼리는 남고 숫자 옆이 먼저 0이 된다.
     * ```
     * 같은 라벨 실측 (자간 -0.15, 임계값 170 — -0.20에서는 더 심하다)
     *   한글 사이                     2~5px 남음
     *   "종로1·2·3·4가동"의 1·2·3·4     빈칸 0 — 한 덩어리로 붙었다
     * ```
     * **숫자 덩어리 안쪽은 일부러 안 벌린다** — 거기까지 넣으면 숫자열이 흩어져 보인다.
     * 쪼개는 규칙은 [DongGeoJsonBuilder.splitNameAroundDigits]에 있다.
     *
     * 이름은 데이터라 표현식만으로는 못 쪼갠다 — 빌더가 `namePart0..4` 슬롯에 담아 주고 여기서
     * 슬롯 사이에 스페이서를 넣는다. **빈 슬롯에는 안 넣는다**(`switchCase`) — 넣으면 숫자 없는
     * 이름까지 뒤가 벌어진다.
     *
     * 배율은 [PERCENT_SPACER_FONT_SCALE]과 **같은 식, 같은 값**이다 — 메우는 양을 자간 하나가
     * 정하므로 두 자리가 다를 이유가 없다. 자간을 바꾸면 둘 다 바꾼다.
     */
    private const val NAME_SPACER_FONT_SCALE = 1.35f

    /** [DongGeoJsonBuilder.NAME_PART_SLOTS]와 같아야 한다 — format은 레이어를 만들 때 한 번 조립된다. */
    private const val NAME_PART_SLOTS = 5
    private const val TRANSPARENT = 0

    /** 일반 라벨의 sortKey는 `-탐험률`이라 최솟값이 -100이다 — 그보다 작게 둬서 항상 먼저 놓인다. */
    private const val MAIN_LABEL_SORT_KEY = -1000f

    private val EMPTY_FEATURE_COLLECTION_JSON = FeatureCollection.fromFeatures(emptyList()).toJson()

    fun apply(
        style: Style,
        overlay: DongOverlayGeoJson?,
        colors: MapColors,
        mainDongCode: String?,
        /**
         * 메인 동 라벨에 붙일 꼬리표("현위치"·"내 동네"). null이면 안 붙는다. 문구는 string
         * resource라 Composable만 읽을 수 있어서 부르는 쪽이 넣는다([MapState.mainDongTag]).
         */
        mainDongTag: String?,
        /** null이면 줌이 가시성을 정한다(홈 밖 화면) — [MapOverlayLevel] 참고. */
        overlayLevel: MapOverlayLevel? = null,
        /** 동네 단위에서 지금 보여줄 행정 단계 — 읍·면·동일 때만 이 레이어가 보인다. */
        regionTier: RegionTier = RegionTier.Dong,
    ) {
        ensureSource(style, MapConfig.SOURCE_DONG_FILL, overlay?.fillGeoJson)
        ensureSource(style, MapConfig.SOURCE_DONG_LINE, overlay?.lineGeoJson)
        ensureSource(style, MapConfig.SOURCE_DONG_LABEL, overlay?.labelGeoJson)
        ensureLayers(style, colors)
        applyMainDong(style, mainDongCode, mainDongTag, colors)
        updateZoomRange(style, overlayLevel, regionTier)
    }

    /**
     * 레이어는 처음 한 번만 만들어지므로(ensureLayers), 보기 단위·행정 단계가 바뀔 때는 줌 범위만
     * 다시 맞춘다. 상한은 보기 단위가, 하한은 행정 단계가 정한다(히스테리시스 때문에 단계는 줌
     * 하나로 못 가른다 — [dongLayerMinZoom] 참고).
     */
    private fun updateZoomRange(style: Style, overlayLevel: MapOverlayLevel?, regionTier: RegionTier) {
        val maxZoom = dongLayerMaxZoom(overlayLevel)
        val minZoom = dongLayerMinZoom(overlayLevel, regionTier)
        listOf(
            MapConfig.LAYER_DONG_FILL,
            MapConfig.LAYER_DONG_LINE,
            MapConfig.LAYER_DONG_LABEL,
            MapConfig.LAYER_DONG_LABEL_MAIN,
        ).forEach { layerId ->
            style.getLayer(layerId)?.let { layer ->
                layer.maxZoom = maxZoom
                layer.minZoom = minZoom
            }
        }
    }

    /**
     * 메인 동이 바뀔 때마다 두 라벨 레이어의 필터만 갈아 끼운다 — 일반 레이어는 그 동을 빼고,
     * 메인 레이어는 그 동만 그린다. 같은 동이 두 크기로 겹쳐 보이지 않게 **서로 배타적**이어야 한다.
     *
     * 메인이 없으면(null) 일반 레이어가 전부 그리고 메인 레이어는 아무것도 그리지 않는다.
     */
    private fun applyMainDong(style: Style, mainDongCode: String?, mainDongTag: String?, colors: MapColors) {
        val isMain = mainDongCode?.let { Expression.eq(Expression.get("adm_cd2"), Expression.literal(it)) }
        style.getLayerAs<SymbolLayer>(MapConfig.LAYER_DONG_LABEL)
            ?.setFilter(isMain?.let { Expression.not(it) } ?: Expression.literal(true))
        style.getLayerAs<SymbolLayer>(MapConfig.LAYER_DONG_LABEL_MAIN)?.let { layer ->
            layer.setFilter(isMain ?: Expression.literal(false))
            // 꼬리표 문구는 레이어를 만든 뒤에도 바뀐다(현위치를 받으면 "내 동네" → "현위치").
            // 레이어는 한 번만 만들어지므로 textField를 여기서 매번 갈아 끼운다.
            layer.setProperties(PropertyFactory.textField(mainLabelTextField(colors, mainDongTag)))
        }
    }

    private fun ensureSource(style: Style, sourceId: String, geoJson: String?) {
        var source = style.getSourceAs<GeoJsonSource>(sourceId)
        if (source == null) {
            source = GeoJsonSource(sourceId)
            style.addSource(source)
        }
        source.setGeoJson(geoJson ?: EMPTY_FEATURE_COLLECTION_JSON)
    }

    /**
     * 동 채움·테두리를 **장소 이름 라벨 아래**에 넣는다. 빛 이미지도 테두리 기준으로 끼워지므로
     * ([DongGlowImageLayer]의 `addLayerBelow(LAYER_DONG_LINE)`) 따라서 내려간다.
     *
     * **안 그러면 글자가 동 채움·빛에 덮인다.** 레이어는 `addLayer`로 올린 순서대로 쌓이는데,
     * 장소 이름은 **스타일 로드 직후**([PlaceLabelLayers.show]) 올라가고 동 오버레이는 **데이터가
     * 온 뒤**라 나중이다 — 가만 두면 동 오버레이가 글자 위를 덮는다.
     *
     * **지금 화면에서는 안 드러난다** — 탐험률이 0인 동은 `RunvealDong.style(0).fill`이
     * `Color.Transparent`라 채움이 아예 투명하고 빛 이미지도 안 생긴다. **기록이 쌓여 레벨이
     * 오르면 그때 진짜로 가린다.** "지금 멀쩡한데?"로 되돌리지 말 것.
     *
     * **동 라벨 두 장은 일부러 안 내린다** — 겹침에서 장소 이름을 이겨야 하므로 맨 위가 맞다.
     * **가본 길·추천 코스·안내선도 그대로 위에 둔다**(`VisitedRoadLayer`·`RecommendedRouteLayer`·
     * [CourseGuideLayer]). 그 선들은 그 화면의 주인공이고 "데이터를 보여주는 선"이라 글자 위가
     * 맞다 — 배경 장식인 동 채움과는 성격이 다르다. **의도된 차이다.**
     *
     * 장소 이름 레이어가 아직 없으면(스타일이 안 올라왔거나 그 기능이 꺼진 지도) 예전처럼 맨 위에
     * 올린다 — [CourseGuideLayer]·[DongGlowImageLayer]가 쓰는 폴백과 같은 모양이다.
     */
    private fun addBelowPlaceLabels(style: Style, layer: Layer) {
        // 첫 spec이 가장 먼저 addLayer되므로 장소 이름 중에서는 이게 가장 아래다.
        val lowestPlaceLabel = MapConfig.PLACE_LABEL_SPECS.firstOrNull()?.layerId
        if (lowestPlaceLabel != null && style.getLayer(lowestPlaceLabel) != null) {
            style.addLayerBelow(layer, lowestPlaceLabel)
        } else {
            style.addLayer(layer)
        }
    }

    private fun ensureLayers(style: Style, colors: MapColors) {
        val baseStyle = RunvealDong.style(0)
        if (style.getLayer(MapConfig.LAYER_DONG_FILL) == null) {
            val layer = FillLayer(MapConfig.LAYER_DONG_FILL, MapConfig.SOURCE_DONG_FILL).withProperties(
                PropertyFactory.fillColor(baseStyle.fill.toArgb()),
            )
            layer.minZoom = MapConfig.SIGUNGU_SWITCH_ZOOM.toFloat()
            layer.maxZoom = MapConfig.ZOOM_IN_THRESHOLD.toFloat()
            addBelowPlaceLabels(style, layer)
        }
        if (style.getLayer(MapConfig.LAYER_DONG_LINE) == null) {
            val layer = LineLayer(MapConfig.LAYER_DONG_LINE, MapConfig.SOURCE_DONG_LINE).withProperties(
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                PropertyFactory.lineColor(levelColorStep { level -> RunvealDong.style(level).stroke.toArgb() }),
                PropertyFactory.lineWidth(LINE_WIDTH_DP),
            )
            layer.minZoom = MapConfig.SIGUNGU_SWITCH_ZOOM.toFloat()
            layer.maxZoom = MapConfig.ZOOM_IN_THRESHOLD.toFloat()
            addBelowPlaceLabels(style, layer)
        }
        if (style.getLayer(MapConfig.LAYER_DONG_LABEL) == null) {
            val layer = SymbolLayer(MapConfig.LAYER_DONG_LABEL, MapConfig.SOURCE_DONG_LABEL).withProperties(
                PropertyFactory.textField(labelTextField(colors)),
                PropertyFactory.textFont(LABEL_FONT),
                PropertyFactory.textSize(LABEL_SIZE_SP),
                PropertyFactory.textLetterSpacing(LABEL_LETTER_SPACING_EM_AOS),
                PropertyFactory.textLineHeight(LABEL_LINE_HEIGHT_EM),
                PropertyFactory.textColor(colors.dongLabelPrimary),
                PropertyFactory.textJustify(Property.TEXT_JUSTIFY_CENTER),
                // 겹쳐서 하나만 남을 때 탐험률 높은 동을 살린다 — sortKey가 낮은 라벨이 먼저 배치돼
                // 자리를 차지하므로 탐험률에 -1을 곱한다([SigunguOverlayLayer]와 같은 규칙).
                PropertyFactory.symbolSortKey(
                    Expression.product(Expression.literal(-1f), Expression.get("percent")),
                ),
            )
            layer.minZoom = MapConfig.SIGUNGU_SWITCH_ZOOM.toFloat()
            layer.maxZoom = MapConfig.ZOOM_IN_THRESHOLD.toFloat()
            style.addLayer(layer)
        }
        if (style.getLayer(MapConfig.LAYER_DONG_LABEL_MAIN) == null) {
            val layer = SymbolLayer(MapConfig.LAYER_DONG_LABEL_MAIN, MapConfig.SOURCE_DONG_LABEL).withProperties(
                PropertyFactory.textField(mainLabelTextField(colors, mainDongTag = null)),
                // 일반 라벨과 같은 Regular다 — 토큰은 body/m-semibold(600)지만 지도 글리프에 Regular와
                // Bold만 있고(SemiBold는 404), Bold로 근사하면 숫자가 뭉개져 SDF 흐림이 더 두드러진다.
                PropertyFactory.textFont(LABEL_FONT),
                PropertyFactory.textSize(LABEL_SIZE_SP),
                PropertyFactory.textLetterSpacing(LABEL_LETTER_SPACING_EM_AOS),
                PropertyFactory.textLineHeight(MAIN_LINE_HEIGHT_EM),
                PropertyFactory.textColor(colors.dongLabelPrimary),
                PropertyFactory.textJustify(Property.TEXT_JUSTIFY_CENTER),
                // 메인 동 라벨은 겹쳐도 지지 않아야 한다 — 가장 먼저 자리를 잡게 sortKey를 최하로 둔다.
                PropertyFactory.symbolSortKey(Expression.literal(MAIN_LABEL_SORT_KEY)),
                // 커진 라벨이 이웃 라벨에 밀려 사라지지 않게.
                PropertyFactory.symbolZOrder(Property.SYMBOL_Z_ORDER_SOURCE),
            )
            layer.minZoom = MapConfig.SIGUNGU_SWITCH_ZOOM.toFloat()
            layer.maxZoom = MapConfig.ZOOM_IN_THRESHOLD.toFloat()
            style.addLayerAbove(layer, MapConfig.LAYER_DONG_LABEL)
        }
    }

    /**
     * 동 이름(caption/s-regular) 줄과 "12%"(num/s + unit/s) 줄. 토큰대로 숫자만 크고(14),
     * 이름과 % 기호는 작고 연한 색이다.
     */
    /**
     * 메인 동 라벨 — 이름 body/m-semibold(14), 숫자 num/l(32), % unit/l(20).
     * 기준 [LABEL_SIZE_SP](11)에 각 토큰 크기를 나눈 배율을 세그먼트마다 준다.
     */
    /**
     * 메인 동 라벨에만 붙는 꼬리표 줄("현위치"·"내 동네"). 없으면 빈 배열이라 줄 자체가 안 생긴다.
     *
     * **일반 라벨에는 안 붙는다.** 예전엔 GeoJSON의 `isTopDong`으로 탐험률 1위 동을 가려 어느
     * 라벨에든 붙였는데, 메인 동을 현위치로 뽑게 되면서 **큰 라벨과 꼬리표가 다른 동에 갈 수**
     * 있게 됐다. 둘은 항상 같은 동이어야 하므로 꼬리표를 메인 레이어 전용으로 옮겼다.
     *
     * 글자 크기는 **스케일 1.0**이라 레이어 기본 크기 [LABEL_SIZE_SP](11)이 그대로 쓰인다 —
     * `caption/s-regular`의 크기(11)와 같다. **글꼴은 맞출 수 없다** — 지도 라벨은 스타일 글리프
     * 서버에서 오는 Noto Sans만 쓸 수 있어 Pretendard가 없다.
     *
     * 줌 단계로 퍼센트가 숨으면 이 줄도 같은 레이어라 함께 숨는다.
     */
    private fun myDongEntries(colors: MapColors, mainDongTag: String?): Array<Expression.FormatEntry> {
        if (mainDongTag == null) return emptyArray()
        return arrayOf(
            Expression.formatEntry(Expression.literal(LINE_BREAK)),
            tagSpacerEntry(),
            Expression.formatEntry(
                Expression.literal(mainDongTag),
                Expression.FormatOption.formatTextColor(colors.dongLabelTertiary),
            ),
            tagSpacerEntry(),
        )
    }

    /**
     * 이름 줄 — 빌더가 쪼개 놓은 슬롯을 이어 붙이고, 슬롯 **사이**에만 투명 스페이서를 넣는다.
     * 슬롯이 비어 있으면(숫자 없는 이름) 스페이서도 빈 문자열이라 아무 일도 안 일어난다.
     */
    private fun nameEntries(color: Int, fontScale: Float?): Array<Expression.FormatEntry> {
        val entries = mutableListOf<Expression.FormatEntry>()
        repeat(NAME_PART_SLOTS) { i ->
            if (i > 0) entries += nameSpacerEntry(i)
            val options = buildList {
                if (fontScale != null) add(Expression.FormatOption.formatFontScale(fontScale.toDouble()))
                add(Expression.FormatOption.formatTextColor(color))
            }
            entries += Expression.formatEntry(namePart(i), *options.toTypedArray())
        }
        return entries.toTypedArray()
    }

    /**
     * 슬롯 하나 — 숫자 없는 이름은 빌더가 슬롯을 안 쓰므로 **0번은 `name`으로 떨어지고** 나머지는
     * 빈 문자열이 된다. `coalesce`가 없으면 없는 속성이 null로 와서 섹션이 깨진다.
     */
    private fun namePart(index: Int): Expression = Expression.coalesce(
        Expression.get(DongGeoJsonBuilder.namePartKey(index)),
        if (index == 0) Expression.get("name") else Expression.literal(""),
    )

    /** [index] 슬롯이 비어 있지 않을 때만 들어가는 투명 글자 — [NAME_SPACER_FONT_SCALE] 참고. */
    private fun nameSpacerEntry(index: Int): Expression.FormatEntry = Expression.formatEntry(
        Expression.switchCase(
            Expression.neq(namePart(index), Expression.literal("")),
            Expression.literal(TAG_SPACER_GLYPH),
            Expression.literal(""),
        ),
        Expression.FormatOption.formatFontScale(NAME_SPACER_FONT_SCALE.toDouble()),
        Expression.FormatOption.formatTextColor(TRANSPARENT),
    )

    /** 숫자와 `%` 사이의 폭만 되돌리는 보이지 않는 글자 — [PERCENT_SPACER_FONT_SCALE] 참고. */
    private fun percentSpacerEntry(): Expression.FormatEntry = Expression.formatEntry(
        Expression.literal(TAG_SPACER_GLYPH),
        Expression.FormatOption.formatFontScale(PERCENT_SPACER_FONT_SCALE.toDouble()),
        Expression.FormatOption.formatTextColor(TRANSPARENT),
    )

    /** 꼬리표 줄의 높이만 올리는 보이지 않는 글자 — [TAG_SPACER_FONT_SCALE] 참고. */
    private fun tagSpacerEntry(): Expression.FormatEntry = Expression.formatEntry(
        Expression.literal(TAG_SPACER_GLYPH),
        Expression.FormatOption.formatFontScale(TAG_SPACER_FONT_SCALE.toDouble()),
        Expression.FormatOption.formatTextColor(TRANSPARENT),
    )

    private fun mainLabelTextField(colors: MapColors, mainDongTag: String?): Expression = Expression.format(
        *nameEntries(colors.dongLabelPrimary, MAIN_NAME_FONT_SCALE),
        Expression.formatEntry(Expression.literal("\n")),
        Expression.formatEntry(
            Expression.get("percentValue"),
            Expression.FormatOption.formatFontScale(MAIN_PERCENT_VALUE_FONT_SCALE.toDouble()),
            Expression.FormatOption.formatTextColor(colors.dongLabelPrimary),
        ),
        percentSpacerEntry(),
        Expression.formatEntry(
            Expression.literal("%"),
            Expression.FormatOption.formatFontScale(MAIN_PERCENT_UNIT_FONT_SCALE.toDouble()),
            Expression.FormatOption.formatTextColor(colors.dongLabelSecondary),
        ),
        *myDongEntries(colors, mainDongTag),
    )

    private fun labelTextField(colors: MapColors): Expression = Expression.format(
        *nameEntries(colors.dongLabelSecondary, fontScale = null),
        Expression.formatEntry(Expression.literal("\n")),
        Expression.formatEntry(
            Expression.get("percentValue"),
            Expression.FormatOption.formatFontScale(PERCENT_VALUE_FONT_SCALE.toDouble()),
            Expression.FormatOption.formatTextColor(colors.dongLabelPrimary),
        ),
        percentSpacerEntry(),
        Expression.formatEntry(
            Expression.literal("%"),
            Expression.FormatOption.formatTextColor(colors.dongLabelSecondary),
        ),
    )
}
