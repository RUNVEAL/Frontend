import MapLibre

/// 지도 라벨 글꼴 — 기본 스타일(OpenFreeMap dark)의 글리프 세트에 있는 이름을 그대로 쓴다.
private let labelFontNames = ["Noto Sans Regular"]

/// 동 채우기/테두리/라벨.
///
/// 면은 탐험률 단계와 무관하게 0단계(투명) 고정이다 — 단계별 밝기는 [DongGlowImageLayer]가 올리는
/// 빛 이미지가 전담하므로, 그 아래 면까지 단계별로 다르면 이미지 로딩 전후로 같은 동이 두 번 다른
/// 색으로 보인다. 테두리는 반대로 단계별 색을 그대로 써서, 빛 이미지가 뜨기 전에도 테두리만으로
/// 단계를 알 수 있게 한다.
///
/// `SIGUNGU_SWITCH_ZOOM`부터 보인다 — **줌 상한은 없다**(v2). 예전에는 `ZOOM_IN_THRESHOLD`보다
/// 확대하면 숨겨서 가본 길에 자리를 내줬지만, 이제 길이냐 동네냐는 홈 토글이 정한다. 상한을 남겨
/// 두면 "동네 단위"로 두고 확대했을 때 경계가 사라져 "토글로만"이 깨진다.
enum DongOverlayLayer {
    private static let lineWidth: Double = 1.2
    private static let labelSize: Double = 11

    /**
     동 라벨 줄 간격(em 배수) — **레이어마다 다르다**(메인 1.09 / 일반 1.16, Android 실기 확정값).

     이 속성은 "보이는 간격"이 아니라 **베이스라인 간 거리**이고, **그 줄에서 가장 큰 섹션 크기**에
     곱해진다(레이어 기준 크기 11이 아니다 — 2026-12-03 Android 픽셀 실측으로 확인). 그래서 줄마다
     벌어지는 양이 다르고, **한 배수로 두 간격을 같게 만들 수 없다.**

     ⚠ **1 미만으로 내리지 말 것.** 0.47에서 **줄이 실제로 무너졌다**(꼬리표가 숫자 위로 포개졌다,
     Android 실기). "계산상 간격이 양수면 안 겹친다"는 추정이 틀렸다 — **하한은 1**이다.

     사양은 "줄 사이 2dp"가 아니라 **"숫자 줄의 위아래가 비슷해 보이게"**다 — 2dp는 구조적으로
     불가능하다(28pt 줄의 머리 여백만으로 그보다 크다).
     */
    private static let mainLabelLineHeight: Double = 1.09

    /// 일반 라벨(이름 11 / 숫자 14) 줄 간격 — 메인과 글자 크기 구성이 달라 값도 다르다
    /// ([mainLabelLineHeight] 참고).
    private static let normalLabelLineHeight: Double = 1.16

    /**
     자간 — **-5%**다(시안 "Noto Sans ver."에 "사용된 폰트 전체 자간 조정"으로 명시, 2026-12-02 확정).
     숫자는 **공용 상수**(`MapConfig.MAP_LABEL_LETTER_SPACING_EM`)에서 읽는다 — 장소 이름 레이어도
     같은 값을 쓰는데 양쪽 플랫폼이 각자 적으면 조용히 갈려서다.

     ⚠ **Android 동 라벨만 -0.10이다**(`DongOverlayLayer.LABEL_LETTER_SPACING_EM_AOS`, 2026-12-03
     사용자가 "안드로이드만"이라고 지정). **iOS 동 라벨은 이 상수(-0.05) 그대로**다 — 같아 보이는
     값을 일부러 가른 자리이니 "왜 안 합쳤나"로 되돌리지 말 것.

     단위가 **em**이라 섹션마다 글자 크기가 달라도(11~28) 각자 비율로 걸린다 — 고정 pt가 아니어서
     28pt 숫자와 11pt 꼬리표에 같은 값을 줘도 어긋나지 않는다. 레이어 속성이므로 **라벨 전체**에 걸린다.

     적용 범위는 **동 라벨 둘과 장소 이름**이다 — 시군구·시도 라벨은 `RegionOverlayLayerSupport`가
     그려서 이 값을 쓰지 않는다(= 엔진 기본값 0).
     */
    private static let labelLetterSpacing: Double = RunvealMapConfig.mapLabelLetterSpacingEm

    /// 메인 라벨의 겹침 정렬값 — 작을수록 먼저 자리를 잡는다. 일반 라벨은 `-percent`(0~-100)라
    /// 이 값이면 **어떤 일반 라벨보다도 앞선다**(Android도 같은 뜻으로 -1000을 쓴다).
    private static let mainLabelSortKey: Double = -1000

    /// 두 라벨 레이어가 **같이 쓰는** 설정 — 다른 건 줄 간격·필터·정렬값뿐이다.
    private static func applyLabelStyle(
        _ layer: MLNSymbolStyleLayer,
        colors: RunvealMapColors,
        lineHeight: Double
    ) {
        layer.text = MapExpressions.dongLabelText(colors: colors)
        layer.textFontNames = NSExpression(forConstantValue: labelFontNames)
        layer.textFontSize = NSExpression(forConstantValue: labelSize)
        layer.textColor = NSExpression(forConstantValue: colors.dongLabelPrimary)
        layer.textLineHeight = NSExpression(forConstantValue: lineHeight)
        layer.textLetterSpacing = NSExpression(forConstantValue: labelLetterSpacing)
        layer.minimumZoomLevel = Float(RunvealMapConfig.sigunguSwitchZoom)
    }

    static func apply(style: MLNStyle, overlay: DongOverlayGeoJson?, colors: RunvealMapColors) {
        MapSourceSupport.upsertShapeSource(
            style: style,
            sourceId: RunvealMapConfig.sourceDongFill,
            geoJson: overlay?.fillGeoJson
        ) { source in
            let layer = MLNFillStyleLayer(identifier: RunvealMapConfig.layerDongFill, source: source)
            layer.fillColor = NSExpression(forConstantValue: UIColor(RunvealDong.style(level: 0).fill))
            layer.minimumZoomLevel = Float(RunvealMapConfig.sigunguSwitchZoom)
            style.addLayer(layer)
        }

        MapSourceSupport.upsertShapeSource(
            style: style,
            sourceId: RunvealMapConfig.sourceDongLine,
            geoJson: overlay?.lineGeoJson
        ) { source in
            let layer = MLNLineStyleLayer(identifier: RunvealMapConfig.layerDongLine, source: source)
            layer.lineCap = NSExpression(forConstantValue: "round")
            layer.lineJoin = NSExpression(forConstantValue: "round")
            layer.lineColor = MapExpressions.levelColorStep(maxLevel: RunvealDong.maxLevel) { level in
                UIColor(RunvealDong.style(level: level).stroke)
            }
            layer.lineWidth = NSExpression(forConstantValue: lineWidth)
            layer.minimumZoomLevel = Float(RunvealMapConfig.sigunguSwitchZoom)
            style.addLayer(layer)
        }

        MapSourceSupport.upsertShapeSource(
            style: style,
            sourceId: RunvealMapConfig.sourceDongLabel,
            geoJson: overlay?.labelGeoJson
        ) { source in
            // **라벨 레이어가 둘이다 — 같은 소스, 서로의 여집합인 필터.**
            //
            // 메인 라벨은 **겹침 우선순위가 다르고**(아래 정렬값), 줄 간격도 따로 받아야 한다 —
            // MapLibre는 `text-line-height`를 **레이어당 하나**만 받으므로 한 레이어에 섞여 있으면
            // 둘에 같은 값이 걸린다. 레이어를 가르면 레이어별로 줄 수 있다.
            // (Android도 같은 모양이다: 소스 하나 + `LAYER_DONG_LABEL`/`LAYER_DONG_LABEL_MAIN` 둘 +
            //  배타 필터, 메인을 위에 얹는다.)
            //
            // 필터 기준은 GeoJSON 속성 `isMain`이고 **판단은 Kotlin에서** 한다
            // (`IosDongOverlay.buildDongLabelGeoJson`). 여집합이라 **같은 피처가 두 번 그려지지 않는다.**
            //
            // 글자 크기는 **속성 배수**(`scaleName`/`scaleNum`/`scaleUnit`)로 둔다 — 레이어 상수로
            // 옮기면 시안 수치가 Kotlin·Swift 두 곳에 생긴다.
            let normal = MLNSymbolStyleLayer(identifier: RunvealMapConfig.layerDongLabel, source: source)
            applyLabelStyle(normal, colors: colors, lineHeight: normalLabelLineHeight)
            normal.predicate = NSPredicate(format: "isMain == %@", NSNumber(value: false))
            // 겹쳐서 하나만 남을 때 탐험률 높은 동을 살린다.
            normal.symbolSortKey = MapExpressions.labelSortKeyByPercent
            style.addLayer(normal)

            // **메인은 일반 위에 얹는다.** MapLibre의 겹침 판정은 심볼 레이어 전체에 걸쳐 도는데
            // `symbolSortKey`는 **레이어 안에서만** 비교된다 — 레이어끼리의 우선순위는 **배치 순서**가
            // 정한다. 위에 얹고 큰 음수 정렬값을 줘서 **메인이 먼저 자리를 잡고 겹쳐도 지지 않게** 한다.
            // `symbolZOrder`는 주지 않는다 — 그건 **레이어 안의** 그리는 순서이고, 메인 레이어에는
            // 피처가 하나뿐이라 의미가 없다.
            let main = MLNSymbolStyleLayer(identifier: RunvealMapConfig.layerDongLabelMain, source: source)
            applyLabelStyle(main, colors: colors, lineHeight: mainLabelLineHeight)
            main.predicate = NSPredicate(format: "isMain == %@", NSNumber(value: true))
            main.symbolSortKey = NSExpression(forConstantValue: mainLabelSortKey)
            style.insertLayer(main, above: normal)
        }
    }
}

/// 시군구 테두리/라벨 — `SIDO_SWITCH_ZOOM`~`SIGUNGU_SWITCH_ZOOM` 사이에서만 보인다.
/// fill은 안 만든다(동 레벨과 같은 이유로 면은 빛 이미지가 전담). 테두리 색은 [RunvealDong] 단계별
/// 색 토큰을 그대로 재사용한다 — 시군구 전용 색 토큰은 따로 없고, 소속 동들의 탐험률을 집계한 값이라
/// 같은 단계 체계를 쓴다.
enum SigunguOverlayLayer {
    private static let lineWidth: Double = 1.5
    private static let labelSize: Double = 12

    static func apply(style: MLNStyle, overlay: RegionOverlayGeoJson?, colors: RunvealMapColors) {
        RegionOverlayLayerSupport.apply(
            style: style,
            overlay: overlay,
            colors: colors,
            lineSourceId: RunvealMapConfig.sourceSigunguLine,
            labelSourceId: RunvealMapConfig.sourceSigunguLabel,
            lineLayerId: RunvealMapConfig.layerSigunguLine,
            labelLayerId: RunvealMapConfig.layerSigunguLabel,
            lineWidth: lineWidth,
            labelSize: labelSize,
            // 줌아웃할수록 시군구가 촘촘해져서 다 띄우면 이름이 서로 겹쳐 읽을 수 없다 —
            // 겹치면 숨기고, 누가 남을지는 탐험률로 정한다(동 라벨과 같은 규칙).
            allowsLabelOverlap: false,
            minimumZoomLevel: RunvealMapConfig.sidoSwitchZoom,
            maximumZoomLevel: RunvealMapConfig.sigunguSwitchZoom
        )
    }
}

/// 시도 테두리/라벨 — `SIDO_SWITCH_ZOOM`보다 축소했을 때만 보인다.
enum SidoOverlayLayer {
    private static let lineWidth: Double = 2
    private static let labelSize: Double = 13

    static func apply(style: MLNStyle, overlay: RegionOverlayGeoJson?, colors: RunvealMapColors) {
        RegionOverlayLayerSupport.apply(
            style: style,
            overlay: overlay,
            colors: colors,
            lineSourceId: RunvealMapConfig.sourceSidoLine,
            labelSourceId: RunvealMapConfig.sourceSidoLabel,
            lineLayerId: RunvealMapConfig.layerSidoLine,
            labelLayerId: RunvealMapConfig.layerSidoLabel,
            lineWidth: lineWidth,
            labelSize: labelSize,
            // 17개뿐이라 겹칠 일이 거의 없다 — 항상 보이게 둔다.
            allowsLabelOverlap: true,
            minimumZoomLevel: nil,
            maximumZoomLevel: RunvealMapConfig.sidoSwitchZoom
        )
    }
}

/// 시군구·시도는 입력(소스/레이어 ID, 두께, 줌 범위)만 다르고 만드는 모양이 완전히 같다.
private enum RegionOverlayLayerSupport {
    static func apply(
        style: MLNStyle,
        overlay: RegionOverlayGeoJson?,
        colors: RunvealMapColors,
        lineSourceId: String,
        labelSourceId: String,
        lineLayerId: String,
        labelLayerId: String,
        lineWidth: Double,
        labelSize: Double,
        allowsLabelOverlap: Bool,
        minimumZoomLevel: Double?,
        maximumZoomLevel: Double
    ) {
        MapSourceSupport.upsertShapeSource(style: style, sourceId: lineSourceId, geoJson: overlay?.lineGeoJson) { source in
            let layer = MLNLineStyleLayer(identifier: lineLayerId, source: source)
            layer.lineCap = NSExpression(forConstantValue: "round")
            layer.lineJoin = NSExpression(forConstantValue: "round")
            layer.lineColor = MapExpressions.levelColorStep(maxLevel: RunvealDong.maxLevel) { level in
                UIColor(RunvealDong.style(level: level).stroke)
            }
            layer.lineWidth = NSExpression(forConstantValue: lineWidth)
            if let minimumZoomLevel { layer.minimumZoomLevel = Float(minimumZoomLevel) }
            layer.maximumZoomLevel = Float(maximumZoomLevel)
            style.addLayer(layer)
        }

        MapSourceSupport.upsertShapeSource(style: style, sourceId: labelSourceId, geoJson: overlay?.labelGeoJson) { source in
            let layer = MLNSymbolStyleLayer(identifier: labelLayerId, source: source)
            layer.text = MapExpressions.nameAttribute
            layer.textFontNames = NSExpression(forConstantValue: labelFontNames)
            layer.textFontSize = NSExpression(forConstantValue: labelSize)
            layer.textColor = NSExpression(forConstantValue: colors.sigunguLabel)
            if allowsLabelOverlap {
                layer.textAllowsOverlap = NSExpression(forConstantValue: true)
                layer.textIgnoresPlacement = NSExpression(forConstantValue: true)
            } else {
                // 겹치는 라벨은 MapLibre가 숨긴다(기본값) — 살아남을 쪽을 탐험률로 정한다.
                layer.symbolSortKey = MapExpressions.labelSortKeyByPercent
            }
            if let minimumZoomLevel { layer.minimumZoomLevel = Float(minimumZoomLevel) }
            layer.maximumZoomLevel = Float(maximumZoomLevel)
            style.addLayer(layer)
        }
    }
}
