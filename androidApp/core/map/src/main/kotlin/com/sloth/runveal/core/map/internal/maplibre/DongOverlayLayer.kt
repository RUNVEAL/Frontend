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
     * **숫자 28 · `%` 16은 토큰(num/l 32 · unit/l 20)이 아니다.** 지도 라벨은 **24px em SDF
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
     * **48px 글리프를 구워 해결하는 길은 접었다.** 글리프 PBF에 **em 크기를 담을 필드가 없어**
     * 엔진이 24를 상수로 가정하므로 `text-size`를 절반으로 주는 우회가 필요하고, 무엇보다
     * **한글까지 48px로 구우면 22~30MB**다. 한글을 `localIdeographFontFamily`로 기기 폰트에 넘기면
     * 1MB 미만이 되지만 **글꼴이 기기마다 달라져** Noto Sans 통일이 깨진다.
     */
    private const val MAIN_NAME_FONT_SCALE = 14f / LABEL_SIZE_SP
    private const val MAIN_PERCENT_VALUE_FONT_SCALE = 28f / LABEL_SIZE_SP
    private const val MAIN_PERCENT_UNIT_FONT_SCALE = 16f / LABEL_SIZE_SP

    /**
     * 자간 — 시안이 "사용된 폰트 전체 자간 조정"으로 **-5%**를 지정했다. 단위가 em이라 글자 크기가
     * 섞인 라벨에서도 각 줄에 비례해 걸린다.
     */
    private const val LABEL_LETTER_SPACING_EM = -0.05f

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

    private fun ensureLayers(style: Style, colors: MapColors) {
        val baseStyle = RunvealDong.style(0)
        if (style.getLayer(MapConfig.LAYER_DONG_FILL) == null) {
            val layer = FillLayer(MapConfig.LAYER_DONG_FILL, MapConfig.SOURCE_DONG_FILL).withProperties(
                PropertyFactory.fillColor(baseStyle.fill.toArgb()),
            )
            layer.minZoom = MapConfig.SIGUNGU_SWITCH_ZOOM.toFloat()
            layer.maxZoom = MapConfig.ZOOM_IN_THRESHOLD.toFloat()
            style.addLayer(layer)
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
            style.addLayer(layer)
        }
        if (style.getLayer(MapConfig.LAYER_DONG_LABEL) == null) {
            val layer = SymbolLayer(MapConfig.LAYER_DONG_LABEL, MapConfig.SOURCE_DONG_LABEL).withProperties(
                PropertyFactory.textField(labelTextField(colors)),
                PropertyFactory.textFont(LABEL_FONT),
                PropertyFactory.textSize(LABEL_SIZE_SP),
                PropertyFactory.textLetterSpacing(LABEL_LETTER_SPACING_EM),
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
                PropertyFactory.textLetterSpacing(LABEL_LETTER_SPACING_EM),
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
            Expression.formatEntry(
                Expression.literal(mainDongTag),
                Expression.FormatOption.formatTextColor(colors.dongLabelTertiary),
            ),
        )
    }

    private fun mainLabelTextField(colors: MapColors, mainDongTag: String?): Expression = Expression.format(
        Expression.formatEntry(
            Expression.get("name"),
            Expression.FormatOption.formatFontScale(MAIN_NAME_FONT_SCALE.toDouble()),
            Expression.FormatOption.formatTextColor(colors.dongLabelPrimary),
        ),
        Expression.formatEntry(Expression.literal("\n")),
        Expression.formatEntry(
            Expression.get("percentValue"),
            Expression.FormatOption.formatFontScale(MAIN_PERCENT_VALUE_FONT_SCALE.toDouble()),
            Expression.FormatOption.formatTextColor(colors.dongLabelPrimary),
        ),
        Expression.formatEntry(
            Expression.literal("%"),
            Expression.FormatOption.formatFontScale(MAIN_PERCENT_UNIT_FONT_SCALE.toDouble()),
            Expression.FormatOption.formatTextColor(colors.dongLabelSecondary),
        ),
        *myDongEntries(colors, mainDongTag),
    )

    private fun labelTextField(colors: MapColors): Expression = Expression.format(
        Expression.formatEntry(Expression.get("name"), Expression.FormatOption.formatTextColor(colors.dongLabelSecondary)),
        Expression.formatEntry(Expression.literal("\n")),
        Expression.formatEntry(
            Expression.get("percentValue"),
            Expression.FormatOption.formatFontScale(PERCENT_VALUE_FONT_SCALE.toDouble()),
            Expression.FormatOption.formatTextColor(colors.dongLabelPrimary),
        ),
        Expression.formatEntry(
            Expression.literal("%"),
            Expression.FormatOption.formatTextColor(colors.dongLabelSecondary),
        ),
    )
}
