import MapLibre

/// 가본 길 선 레이어 — 소스 1개 + 코어 LineLayer([glowColor]를 주면 글로우 2개 더).
/// [sourceId]를 호출하는 쪽이 넘겨서, 홈 지도의 누적 "가본 길"과 러닝 중 실시간 선(이미 가본 구간/
/// 새 구간)이 서로 다른 소스·레이어를 쓰게 한다 — 레이어 ID는 소스 ID에서 그대로 파생시킨다.
///
/// 블러·두께·줌 보간 값은 토큰에 없는 지도 SDK 전용 튜닝이라 Android와 같은 숫자를 여기 상수로 둔다.
///
/// [minimumZoom]보다 축소하면 숨긴다. **홈의 누적 가본 길은 그 하한을 쓰지 않는다**(v2) — 길이
/// 보이냐 동네가 보이냐를 이제 홈 토글이 정해서, 줌으로도 가리면 "토글로만"이 깨진다. 러닝 중
/// 실시간 선은 기본값을 그대로 둔다.
enum VisitedRoadLayer {
    private static let glowWidth: Double = 16
    private static let glowOpacity: Double = 0.45
    private static let glowBlur: Double = 14

    private static let coreWidth: Double = 3
    private static let coreOpacity: Double = 1

    private static let zoomSmall: Double = 12
    private static let zoomBase: Double = 16
    private static let smallScale: Double = 0.4

    static func apply(
        style: MLNStyle,
        sourceId: String,
        geoJson: String?,
        coreColor: UIColor,
        glowColor: UIColor? = nil,
        minimumZoom: Double? = RunvealMapConfig.zoomInThreshold
    ) {
        MapSourceSupport.upsertShapeSource(style: style, sourceId: sourceId, geoJson: geoJson) { source in
            if let glowColor {
                addLineLayer(
                    style: style,
                    source: source,
                    layerId: "\(sourceId)-glow-outer",
                    color: glowColor,
                    width: glowWidth,
                    opacity: glowOpacity,
                    blur: glowBlur,
                    minimumZoom: minimumZoom
                )
                addLineLayer(
                    style: style,
                    source: source,
                    layerId: "\(sourceId)-glow-mid",
                    color: glowColor,
                    width: glowWidth / 2,
                    opacity: glowOpacity,
                    blur: glowBlur / 2,
                    minimumZoom: minimumZoom
                )
            }
            addLineLayer(
                style: style,
                source: source,
                layerId: "\(sourceId)-line",
                color: coreColor,
                width: coreWidth,
                opacity: coreOpacity,
                blur: 0,
                minimumZoom: minimumZoom
            )
        }
    }

    /**
     **이미 만들어진** 레이어들의 줌 하한만 다시 건다.

     레이어는 소스를 만들 때 한 번만 생기므로(`MapSourceSupport.upsertShapeSource`의 `onCreate`)
     [apply]에 넘긴 하한은 **첫 화면에서 정해진 그대로 남는다.** 같은 지도를 여러 화면이 돌려 쓰면
     (튜토리얼이 그렇다 — TU_04가 러닝 중 규칙으로 만든 레이어를 TU_05가 물려받는다) 하한도 같이
     바뀌어야 하므로, 동 경계가 `applyRegionSwitchZoom`으로 하는 것과 같이 매번 덮어쓴다.

     nil이면 **하한을 놓는다**(0) — 줌이 아니라 보기 단위가 선을 정하는 화면이다.
     */
    static func applyMinimumZoom(style: MLNStyle, sourceId: String, minimumZoom: Double?) {
        for suffix in ["-glow-outer", "-glow-mid", "-line"] {
            style.layer(withIdentifier: sourceId + suffix)?.minimumZoomLevel = Float(minimumZoom ?? 0)
        }
    }

    private static func addLineLayer(
        style: MLNStyle,
        source: MLNShapeSource,
        layerId: String,
        color: UIColor,
        width: Double,
        opacity: Double,
        blur: Double,
        minimumZoom: Double?
    ) {
        guard style.layer(withIdentifier: layerId) == nil else { return }
        let layer = MLNLineStyleLayer(identifier: layerId, source: source)
        layer.lineCap = NSExpression(forConstantValue: "round")
        layer.lineJoin = NSExpression(forConstantValue: "round")
        layer.lineColor = NSExpression(forConstantValue: color)
        layer.lineWidth = MapExpressions.zoomInterpolated(
            base: width,
            zoomSmall: zoomSmall,
            zoomBase: zoomBase,
            smallScale: smallScale
        )
        layer.lineOpacity = NSExpression(forConstantValue: opacity)
        layer.lineBlur = MapExpressions.zoomInterpolated(
            base: blur,
            zoomSmall: zoomSmall,
            zoomBase: zoomBase,
            smallScale: smallScale
        )
        if let minimumZoom { layer.minimumZoomLevel = Float(minimumZoom) }
        style.addLayer(layer)
    }
}

/// 추천 코스 레이어 — 소스 1개 + LineLayer 3개(선택 안 된 코스, 선택된 코스 글로우, 선택된 코스 코어).
/// 피처의 `selected` 속성으로 필터링해서 선택된 코스만 강조한다.
///
/// [sourceId]를 호출하는 쪽이 넘긴다 — 코스 추천 결과(여러 코스)와 코스 상세(코스 하나)가 서로 다른
/// 소스를 쓰게 해서, 두 화면 전환 시점에 한쪽의 레이어 정리가 다른 쪽이 막 그린 선을 지워버리는
/// 경합이 생기지 않게 한다.
enum RecommendedRouteLayer {
    private static let altWidth: Double = 3
    private static let altOpacity: Double = 0.7

    /**
     선택된 코스 본선 폭 — **화살표 직각 폭과 같게** [RouteArrowLayer.arrowSize]에서 파생한다
     (2026-12-17 사용자 결정: "선이 화살표 끝에 딱 붙어야 한다").

     **숫자로 박지 마라.** 화살표를 90도 눕히면 직각 폭이 viewBox 6단위이고 스케일 기준이
     "6단위 = `arrowSize`"라, 직각 폭과 `arrowSize`가 **정확히 같다**. 따로 박아 두면 화살표 크기를
     바꾼 날 선만 그대로 남아 어긋난다.
     */
    private static let coreWidth: Double = Double(RouteArrowLayer.arrowSize)

    /**
     글로우 폭 — 본선에서 **+8** 파생이다. 우연한 숫자가 아니라 **원래 관계를 복원한 식**이다:
     본선 4 / 글로우 12이던 시절의 차이가 8이었다.

     ⚠ **본선보다 좁아지면 글로우가 통째로 안 보인다.** 상수로 박아 두면 본선을 올릴 때마다 그
     사고가 난다 — 글로우를 켜는 건 **튜토리얼 하나뿐**이라(`showsGlow`) 조용히 사라지는 자리다.
     */
    private static let glowWidth: Double = coreWidth + 8
    private static let glowOpacity: Double = 0.5
    private static let glowBlur: Double = 10


    /**
     선택된 코스를 **2색**으로 그린다 — 이미 달려본 구간은 흰색, 처음 가는 구간은 금색. 선택되지
     않은 코스는 회색 한 색이다(2026-12-02 사용자 요청).

     색을 가르는 근거는 피처 속성 `explored`이고, 그 값은 적립 분류가 넣는다
     (`IosRouteGeoJson.recommendedRoutesWithSplitSelection`). 속성이 **없는** GeoJSON이 들어오면
     어느 필터에도 안 걸려 선이 사라지므로, 한 색으로 그리는 쪽도 `explored = false`를 넣는다
     (그쪽 주석에 적어 뒀다).

     - Parameter showsGlow: 선택된 코스 아래 금색 글로우를 깔지. **튜토리얼만 true**다 —
       추천·상세에서는 사용자가 빼라고 했고(2026-12-02), 튜토리얼은 **그대로 두라고** 했다.
       화면마다 다른 설정을 같은 소스 ID에 걸면 규칙이 두 군데로 갈라지므로, 튜토리얼은 **소스
       ID를 따로 쓴다**(`RunvealMapConfig.sourceTutorialRoute`) — 레이어 묶음이 소스 ID에서
       파생되므로 그 한 자리만 보면 어느 화면이 글로우를 쓰는지 읽힌다.
     */
    static func apply(
        style: MLNStyle,
        sourceId: String,
        geoJson: String?,
        colors: RunvealMapColors,
        showsGlow: Bool = false,
        showsArrows: Bool = false
    ) {
        MapSourceSupport.upsertShapeSource(style: style, sourceId: sourceId, geoJson: geoJson) { source in
            addLineLayer(
                style: style,
                source: source,
                layerId: "\(sourceId)-alt",
                color: colors.recommendedRouteAlt,
                width: altWidth,
                opacity: altOpacity,
                blur: 0,
                selected: false,
                explored: nil
            )
            if showsGlow {
                addLineLayer(
                    style: style,
                    source: source,
                    layerId: "\(sourceId)-selected-glow",
                    color: colors.recommendedRouteSelectedGlow,
                    width: glowWidth,
                    opacity: glowOpacity,
                    blur: glowBlur,
                    selected: true,
                    // 글로우는 2색을 가리지 않는다 — 선택된 코스 전체 아래에 한 겹 깐다.
                    explored: nil
                )
            }
            // **흰색을 먼저, 금색을 위에** 올린다 — 겹치는 지점에서 "새 길"이 보이는 쪽이 맞다
            // (스냅샷도 같은 순서다).
            addLineLayer(
                style: style,
                source: source,
                layerId: "\(sourceId)-selected-explored",
                color: colors.recommendedRouteExplored,
                width: coreWidth,
                opacity: 1,
                blur: 0,
                selected: true,
                explored: true
            )
            addLineLayer(
                style: style,
                source: source,
                layerId: "\(sourceId)-selected",
                color: colors.recommendedRouteSelected,
                width: coreWidth,
                opacity: 1,
                blur: 0,
                selected: true,
                explored: false
            )
            // 화살표는 **항상 만든다** — 보일지는 아래에서 정한다(그 이유는
            // [RouteArrowLayer.apply] 주석에 있다 — 이 클로저는 소스 첫 생성 때만 돌아서
            // 여기서 걸러 내면 먼저 온 화면의 설정이 굳는다).
            RouteArrowLayer.apply(style: style, source: source, sourceId: sourceId, colors: colors)
        }
        RouteArrowLayer.setVisible(style: style, sourceId: sourceId, visible: showsArrows)
    }

    /// [explored]가 nil이면 `selected`만 보고 필터한다(회색·글로우처럼 2색을 가르지 않는 레이어).
    private static func addLineLayer(
        style: MLNStyle,
        source: MLNShapeSource,
        layerId: String,
        color: UIColor,
        width: Double,
        opacity: Double,
        blur: Double,
        selected: Bool,
        explored: Bool?
    ) {
        guard style.layer(withIdentifier: layerId) == nil else { return }
        let layer = MLNLineStyleLayer(identifier: layerId, source: source)
        layer.lineCap = NSExpression(forConstantValue: "round")
        layer.lineJoin = NSExpression(forConstantValue: "round")
        layer.lineColor = NSExpression(forConstantValue: color)
        layer.lineWidth = NSExpression(forConstantValue: width)
        layer.lineOpacity = NSExpression(forConstantValue: opacity)
        layer.lineBlur = NSExpression(forConstantValue: blur)
        if let explored {
            layer.predicate = NSPredicate(
                format: "selected == %@ AND explored == %@",
                NSNumber(value: selected),
                NSNumber(value: explored)
            )
        } else {
            layer.predicate = NSPredicate(format: "selected == %@", NSNumber(value: selected))
        }
        style.addLayer(layer)
    }
}

/// 러닝 중("이 코스로 러닝 시작") 지도에 그리는 추천 코스 안내선 — 흰색 점선 하나뿐이라
/// [RecommendedRouteLayer]처럼 glow/selected로 여러 겹 두지 않는다.
enum CourseGuideLayer {
    private static let lineWidth: Double = 3

    /// `lineWidth`의 배수 단위 — [대시, 간격]. 일반 점선보다 살짝 긴 대시, 간격은 촘촘하게.
    private static let dashPattern: [Double] = [1.4, 0.5]

    static func apply(style: MLNStyle, sourceId: String, geoJson: String?, colors: RunvealMapColors) {
        MapSourceSupport.upsertShapeSource(style: style, sourceId: sourceId, geoJson: geoJson) { source in
            let layerId = "\(sourceId)-line"
            guard style.layer(withIdentifier: layerId) == nil else { return }
            let layer = MLNLineStyleLayer(identifier: layerId, source: source)
            layer.lineCap = NSExpression(forConstantValue: "butt")
            layer.lineJoin = NSExpression(forConstantValue: "round")
            layer.lineColor = NSExpression(forConstantValue: colors.courseGuide)
            layer.lineWidth = NSExpression(forConstantValue: lineWidth)
            layer.lineDashPattern = NSExpression(forConstantValue: dashPattern)

            // "오늘 달린 길" 바로 위에 그린다 — 효과 실행 순서에 기대지 않고 명시적으로 고정한다.
            if let visitedLine = style.layer(withIdentifier: RunvealMapConfig.layerVisitedRoadLine) {
                style.insertLayer(layer, above: visitedLine)
            } else {
                style.addLayer(layer)
            }

            // ⚠ **2026-12-14에 러닝 중 적용도 보류됐다 — 화살표는 추천 코스 화면으로 옮겨갔다**
            // ([RouteArrowLayer]를 `RecommendedRouteLayer`가 부른다). **안내선 흰 점선은 그대로다.**
            // 호출 한 줄만 주석 처리해 둔다 — 되살릴 때 여기만 풀면 된다. 어떤 값을 어떻게 정했는지는
            // [RouteArrowLayer] 머리의 보류 기록에 있다(이미지 등록도 그 `apply`가 같이 한다).
            //
            // 되살릴 때 같이 돌려야 하는 것: 안내선 GeoJSON은 피처가 한 줄이라
            // "새 길/가본 길"을 모른다. 2색으로 찍으려면 `IosLiveRoadClassifier`로 쪼개야 하는데,
            // 그게 **점마다 DB를 타서** 뷰의 계산 프로퍼티에서 부르면 러닝 내내 메인 스레드가
            // 묶인다 — 뷰모델이 `Task.detached`로 한 번 돌려 상태에 담아야 한다. 그 배선을
            // 지금 넣어 두면 화살표도 없으면서 러닝 진입 때 DB만 훑게 돼서 걷어냈다.
            //
            // RouteArrowLayer.apply(style: style, source: source, sourceId: sourceId, colors: colors)
        }
    }
}

/**
 코스 경로 위에 **진행 방향 화살표를 반복해서** 깔기 위한 심볼 레이어 묶음 — 같은 길을 두 번 지나는
 코스에서 "이번엔 어느 쪽"인지가 선만으로는 안 보여서다(2026-12-02 사용자 요청).

 처음엔 러닝 중 안내선([CourseGuideLayer])에 깔려고 만들었고, 2026-12-14에 **추천 코스
 경로로 옮겨갔다.** 그래서 여기 따로 놓는다 — 안내선 쪽에 되살릴 때도 같은 걸 부르면 된다.
 */
enum RouteArrowLayer {
    // MARK: - 진행 방향 화살표

    /*
     이 묶음은 2026-12-02에 한 번 **보류**됐다가(디자인 대기) 2026-12-14에 **추천 결과 화면에만**
     올라갔다. 러닝 중 안내선 적용은 그때 같이 보류됐고([CourseGuideLayer]에 호출을 주석으로 남겨 두었다),
     코스 상세·튜토리얼은 사용자 답 대기다(`RunvealMap`의 `showsArrows`). **밖에서 알아낸 것을 다시
     알아내지 않도록** 아래를 남긴다.

     **무엇을 풀려던 것인가** — 추천 코스로 달릴 때 **겹치는 구간에서 "지금 어느 쪽으로 가는
     차례인지"** 를 읽을 수 없다. 안내는 흰 점선 한 겹이 전부이고 턴바이턴이 없다. 같은 길을 두 번
     지나는 코스에서 선만 보고는 방향을 모른다.

     **확정값과 근거**는 아래 각 상수 주석에 있다(크기 6 · 간격 24 — 2026-12-17 확정, 그전엔 14 · 56이었다).
     배치는 [addArrowLayer], 이미지는 [arrowImage]에 근거까지 적어 뒀다.

     아이콘은 두 번 바뀌었다. 2026-12-14에 `chevron`(획) → `direction_arrow.svg`(속이 찬 다트)로
     가면서 **획 두께 2.5가 없어졌고**, 2026-12-16에 `new_direction_arrow.svg`/
     `visited_direction_arrow.svg`(색까지 나뉜 삼각 다트)로 다시 바뀌었다 — 이때부터 **에셋이
     위를 가리켜** 굽는 단계에서 90도 돌린다([arrowImage]). 크기 14는 내내 그대로다: 묵직해
     보일 수 있지만 iOS는 눈으로 확인할 수단이 없어 임의로 바꾸지 않는다. 실기는 사용자가 보고 정한다.

     ⚠ **미해결 — 다시 집을 때 여기서 시작할 것.** 두 겹이 **거의 포개지는** 자리에서 →, ←가 번갈아
     찍혀 **오히려 헷갈린다**(2026-12-02 Android 실기). 겹침 허용을 끄면 한쪽만 남아 "어느 쪽
     차례인지 모름"이 되어 더 나쁘다. 후보 둘:
      - **(가) 아직 안 지난 구간에만 화살표를 깐다** — 코스 진행도를 아는 쪽에서 안내선 GeoJSON을
        그만큼 잘라 넘기면 된다(유력).
      - **(나) 아이콘을 선 옆으로 밀어** 두 겹을 분리한다(`iconOffset` 계열).

     ⚠ **코너에서 어긋난다 — 에셋 기울기는 무죄다(2026-12-14 Android 스크린샷 픽셀 실측).**
     금색 덩어리의 축과 주변 흰 점선 방향의 차이:
     ```
      직선 구간 5개   +0.6 / +3.2 / +1.9 / -3.3 / +1.7도
      꺾이는 지점     +35.5도
      출발점 근처     +13.2도
     ```
     직선에서 이미 ±3.3도 안이라 **회전 보정을 넣지 않는다.** 어긋나 보이는 건 `symbolPlacement`가
     `.line`일 때 MapLibre가 **꺾이는 자리에서 두 세그먼트 평균 각도로** 눈히는 동작이다. 고치려면
     `.point`로 바꾸고 지점마다 `bearing`을 미리 계산해 넣어야 하는데, 대가로 **간격이 화면 픽셀이
     아니라 월드 좌표 기준이 된다**(줌에 따라 춘다). 추천 결과 화면에서 실제로 거슬리는지
     사용자가 보고 정한다 — **그전에 구현하지 마라.**

     ⚠ **미검증**: `NSValue(mlnSymbolPlacement:)` 이름을 **헤더 없이 추론**했고 이 묶음은 **CI를 한
     번도 거치지 않았다.** 다시 집으면 그 한 줄부터 확인할 것 — 이 저장소에 MapLibre 열거형
     프로퍼티를 쓴 선례가 아직 0건이다.
     */

    /// 진행 방향 화살표 이미지 이름 — **색마다 하나씩** 올린다. 심볼 레이어는 등록된 이미지를
    /// **이름으로만** 집을 수 있어서, 2색을 내려면 이미지도 둘이어야 한다.
    private static let arrowImageNameNew = "runveal-course-guide-arrow-new"
    /// 같은 화살표의 "이미 달려본 구간" 색판. 근거는 [arrowImageNameNew].
    private static let arrowImageNameExplored = "runveal-course-guide-arrow-explored"

    /**
     화살표 도형 — `design/icons/new_direction_arrow.svg`·`visited_direction_arrow.svg`의 경로다.
     **두 파일의 도형이 완전히 같고 fill만 다르다**(`#AD9F64` = gold500 / `#A79C98` = neutral400,
     둘 다 토큰 값과 정확히 일치한다). 그래서 경로는 하나만 두고 색만 갈아 끼워 두 번 굽는다
     ([RouteArrowLayer.apply]) — 파일의 fill을 하드코딩하지 않고 `routeArrowNew`/`routeArrowExplored`
     토큰을 쓴다.

     속이 **찬** 네 점짜리 삼각 다트다: 팁 `(3,0)`, 밑변 `(0,5.0004)`·`(6,5.0004)`, 노치 `(3,3.786)`.
     **`x = 3` 좌우 대칭**이라 무게중심(3, 2.9288)과 bbox 중심(3, 2.5002)이 **가로로는 어긋나지
     않는다**(차이 0). 세로 차이 0.4286은 진행 방향 축 **위**라 앞뒤로 0.43pt(스케일 1:1) 밀릴 뿐 옆으로 비끼지
     않는다 — 예전 `chevron`이 `x 9~16.5`로 치우쳐 앵커가 도형 밖에 잡히던 문제가 이 에셋엔 없다.

     ⚠ **`design/icons`에 커밋하지 마라 — iOS 빌드가 깨진다.** 둘 다 `<g clip-path>`로 감싸져 있는데
     iOS 생성기(`gradle/runveal-icons-swift.gradle.kts`)는 문서 루트의 `path`/`circle`만 지원하고
     그 외 엘리먼트를 만나면 **`error(...)`로 빌드를 멈춘다.** viewBox도 `0 0 6 5`라 24를 전제한
     `RunvealIconSpec.viewBox`와 안 맞는다(그쪽은 조용한 함정, 이쪽은 즉시 실패). 그래서 경로를 여기
     적어 둔다. Android 생성기는 viewBox를 제대로 읽지만 **폴더가 양쪽 공용**이라 결론은 같다.
     */
    private static let arrowPathData = "M0 5.0004L3 0L6 5.0004L3 3.786L0 5.0004Z"

    /// [arrowPathData]의 좌표계 기준 — **viewBox 6단위가 [arrowSize]pt**다. 세로는 5단위짜리
    /// 상자지만(`0 0 6 5`) 스케일 기준은 가로 6으로 잡는다.
    private static let arrowViewBox: CGFloat = 6

    /**
     화살표 크기 — **viewBox 6단위에 대응하는 pt**다. 6이면 스케일이 1:1이라 피그마 원본 치수
     그대로 나간다(2026-12-17 사용자 결정, 전에는 14였다).

     돌린 뒤 글리프는 **진행 방향 5.0 x 직각 폭 6.0pt**다. 세로 5단위짜리 상자(`0 0 6 5`)가 90도
     누우면서 진행 방향 길이가 되고, 가로 6단위가 직각 폭이 된다.

     **`private`이 아니다** — `RecommendedRouteLayer.coreWidth`가 이 값에서 파생한다. 선이 화살표
     끝에 딱 맞아야 해서(사용자 결정) 선 폭을 따로 박지 않고 여기서 가져간다. 스케일 기준이
     "viewBox 6단위 = 이 값"이라 **직각 폭이 정확히 이 값과 같아지는** 게 그 파생의 근거다.
     */
    static let arrowSize: CGFloat = 6

    /**
     화살표 간격(pt) — **24**다(2026-12-17).

     **실측이 아니라 비례 계산이다**: 화살표가 작아진 만큼(진행 방향 길이 11.67 -> 5.0pt) 간격도
     줄였다 — `56 x 5.0 / 11.67 = 24`. 앞선 56은 Android 실기 판정값이었고(2026-12-02, 러닝 중
     줌에서 화면을 가로지르는 한 줄에 8~9개), 크기만 바뀌었으니 같은 밀도를 유지하는 쪽으로 환산했다.
     Android도 같은 식으로 계산했다 — **다시 실기에서 보면 바뀔 수 있는 값이다.**
     */
    private static let arrowSpacing: Double = 24


    /**
     두 색판 레이어를 **둘 다 만든다** — 보일지는 [setVisible]이 정한다.

     **만들 때 가시성을 굳히지 않는 게 중요하다.** 레이어는 소스가 **처음 생길 때만** 만들어지고
     (`MapSourceSupport.upsertShapeSource`의 `onCreate`), 그 뒤 같은 소스로 다시 `apply`가 와도
     클로저가 안 돈다. 만들 때 `if showsArrows`로 걸러 버리면 **먼저 온 화면의 설정이 굳어서**
     나중 화면이 켜도 레이어가 없다. 그래서 항상 만들고 가시성만 매번 다시 정한다
     (Android도 글로우를 같은 이유로 그렇게 다룬다).
     */
    static func apply(style: MLNStyle, source: MLNShapeSource, sourceId: String, colors: RunvealMapColors) {
        style.setImage(arrowImage(color: colors.routeArrowNew), forName: arrowImageNameNew)
        style.setImage(arrowImage(color: colors.routeArrowExplored), forName: arrowImageNameExplored)
        // **"가본 길"을 먼저, "새 길"을 위에** — 겹치는 자리에서 금색이 보이는 쪽이 맞다
        // (2색 선도 같은 순서다). `addLayer`는 맨 위에 쌓으므로 부르는 순서가 곷 쌓는 순서다.
        addArrowLayer(
            style: style,
            source: source,
            layerId: layerId(sourceId, explored: true),
            imageName: arrowImageNameExplored,
            explored: true
        )
        addArrowLayer(
            style: style,
            source: source,
            layerId: layerId(sourceId, explored: false),
            imageName: arrowImageNameNew,
            explored: false
        )
    }

    /// 화살표를 보일지 — **매 `apply`마다 다시 정한다**(위 이유). 레이어가 아직 없으면 아무것도 안 한다.
    static func setVisible(style: MLNStyle, sourceId: String, visible: Bool) {
        for explored in [true, false] {
            style.layer(withIdentifier: layerId(sourceId, explored: explored))?.isVisible = visible
        }
    }

    private static func layerId(_ sourceId: String, explored: Bool) -> String {
        "\(sourceId)-arrow-\(explored ? "explored" : "new")"
    }


    /**
     경로 위에 **진행 방향 화살표를 반복해서** 깐다 — 겹치는 구간에서 "이번엔 어느 쪽"인지가
     선만으로는 안 보여서다(2026-12-02 사용자 요청).

     **방향은 좌표 순서에서 나온다.** `symbolPlacement = .line`이면 MapLibre가 선을 따라 심볼을
     놓고 **좌표가 나아가는 쪽**으로 돌려 주는데, 안내선 GeoJSON이 `courseGuide(path:)`에 들어온
     순서를 그대로 쓰므로(`IosRouteGeoJson.lines`) **출발 → 도착 순서**다. 러닝 중 화면은 코스
     경로를 그 순서로 넘기고(`RecordingScreen.courseGuideLayers`), 튜토리얼 TU_04는 **뒤집은
     코스**를 넘기므로 화살표도 그쪽이 달리는 방향을 가리킨다 — 둘 다 의도대로다.

     `iconRotationAlignment`는 **주지 않는다**. 스타일 스펙이 기본값 `auto`를 "`symbol-placement`가
     `line`이면 `map`과 같다"로 정의하므로 Android가 명시한 `map`과 **같은 그림**이고, 열거형을 하나
     더 넘기지 않아도 된다(이 저장소에 MapLibre 열거형을 쓴 선례가 없어 추측을 줄이는 쪽을 택했다 —
     아래 ⚠).

     ## ⚠ 단위 — iOS에는 보정이 **없어도** 된다

     Android는 `addImage`로 넣는 비트맵만 **물리 픽셀 그대로**여서 크기를 그대로 넘기면 그만큼의 px(≈1/3dp)짜리 점이
     되고, 그래서 비트맵에만 density를 곱했다(2026-12-02). iOS는 `UIImage`가 **`scale`을 들고 다니고**
     MapLibre가 그 값을 이미지의 pixelRatio로 쓴다 — 그래서 scale 3 기기에서 3배 크기 비트맵에
     `scale = 3`이 붙어 있으면 지도는 그 1/3인 **pt 크기**로 그린다. [arrowImage]가 `UIGraphicsImageRendererFormat`
     의 `scale`을 화면 배율로 **명시**하는 것이 그 전제다(기본값도 화면 배율이지만, 이 값이 틀리면
     화살표 크기가 배율만큼 어긋나므로 기대지 않고 적어 둔다).

     `symbolSpacing`은 양쪽 다 보정이 없다 — 스타일 스펙의 길이 단위가 이미 밀도 독립이다.

     아이콘은 `new_direction_arrow.svg`/`visited_direction_arrow.svg`의 다트이고 **위를 가리킨다** —
     그래서 [arrowImage]가 굽는 단계에서 시계방향 90도 돌려 오른쪽을 보게 만든다(그 이유와 근거는
     거기 적어 뒀다). MapLibre 쪽에는 회전값을 주지 않는다.

     `iconAllowsOverlap`을 켜 둔다 — **겹치는 구간에서 두 방향 화살표가 다 보여야** 하는 게 이
     기능의 목적이다. 지저분해 보이면 그때 끈다(그 판정도 Android 실기에 올라가 있다).
     */
    private static func addArrowLayer(
        style: MLNStyle,
        source: MLNShapeSource,
        layerId: String,
        imageName: String,
        explored: Bool
    ) {
        guard style.layer(withIdentifier: layerId) == nil else { return }
        let layer = MLNSymbolStyleLayer(identifier: layerId, source: source)
        layer.iconImageName = NSExpression(forConstantValue: imageName)
        layer.symbolPlacement = NSExpression(forConstantValue: NSValue(mlnSymbolPlacement: .line))
        layer.symbolSpacing = NSExpression(forConstantValue: arrowSpacing)
        layer.iconAllowsOverlap = NSExpression(forConstantValue: true)
        // 다른 심볼(장소 이름 등)이 이 자리를 차지했다고 화살표를 빼지 않는다 — Android도 같이 켰다.
        layer.iconIgnoresPlacement = NSExpression(forConstantValue: true)
        // 2색을 가르는 자리 — 선 레이어(`RecommendedRouteLayer`)가 쓰는 것과 **같은 속성·같은 idiom**이다.
        //
        // ⚠⚠ **`IosRouteGeoJson`이 넣는 `explored = false`를 지우지 마라 — iOS에서만 화살표가 통째로
        // 사라진다.** 레이어가 두 장(`explored == true` / `== false`)이라 **속성이 없는 피처는 어느
        // 필터에도 안 걸린다.** 가르지 않는 경로(`courseGuide(path:)`, 튜토리얼 TU_04)도 반드시 값을
        // 넣어야 한다.
        //
        // **Android는 구조가 다르다 — 통일하지 마라.** 거기는 레이어 **한 장**에 `iconImage`를
        // expression으로 갈랐다(`switchCase(eq(get("explored"), true) → 회색, else → 금색)`).
        // 그쪽은 속성이 없으면 `else`로 떨어져 금색이 되므로 위 보장이 필요 없다. 대신 iOS 쪽
        // 두 장 구조는 **쌓는 순서를 통제할 수 있다**(가본 길 먼저, 새 길 위 — `apply` 참고).
        // iOS가 expression을 안 쓴 이유는 이 묶음이 이미 처음 쓰는 MapLibre API를 셋
        // (`mlnSymbolPlacement`·`predicate`·`iconImageName`) 들고 있고 전부 CI 미검증이라,
        // 거기에 네 번째를 더 얹지 않기로 한 것이다. 차이가 눈에 보이는 건 금색과 회색이 정확히
        // 같은 픽셀에 놓이는 경계 한 점뿐이다.
        layer.predicate = NSPredicate(
            format: "selected == %@ AND explored == %@",
            NSNumber(value: true),
            NSNumber(value: explored)
        )
        style.addLayer(layer)
    }

    /**
     [arrowPathData]를 [color]로 칠한 이미지로 굽는다 — 심볼 레이어는 이름으로 등록된 이미지만 쓸 수
     있어서(벡터를 바로 못 넘긴다) 한 번 래스터로 만든다. **색마다 한 번씩** 부른다.

     **채운다, 긋지 않는다.** 에셋이 `fill`인 닫힌 다트라 획 두께 개념이 없다(예전 `chevron`은 획이라
     `strokePath`에 두께를 줬고, 그래서 그 상수가 없어졌다).

     ## ⚠ 시계방향 90도 — 에셋이 **위**를 가리킨다

     `symbolPlacement = .line`일 때 MapLibre는 **이미지의 오른쪽을 0°로 보고** 선이 나아가는 쪽에
     맞춰 돌린다. 그 전제는 추측이 아니라 **실측으로 확인됐다** — 2026-12-14 Android 스크린샷에서
     직선 구간 다섯 곳의 "화살표 축 − 선 방향" 차이가 `+0.6 / +3.2 / +1.9 / -3.3 / +1.7°`로
     **±3.3도 안**이었다(그때 쓰던 에셋은 오른쪽을 가리켰다).

     그런데 지금 에셋은 **위**를 가리킨다(팁 `(3,0)`, 노치 `(3,3.786)`). 그대로 쓰면 **전부 90도
     틀어진다.** 그래서 굽는 단계에서 경로를 시계방향 90도 돌린다. 화면 좌표(y가 아래로 증가)에서
     `CGAffineTransform(rotationAngle: .pi / 2)`가 곧 `(x, y) → (−y, x)`라 **위가 오른쪽**이 된다 —
     돌린 뒤 팁 `(0, 3)`이 노치 `(−3.786, 3)`의 **오른쪽**에 온다(그게 맞게 돌았는지 보는 눈금이다).

     **MapLibre 쪽에 회전값을 주지 않는다.** `iconRotate`로 보정하면 앵커 기준이 플랫폼마다 달라
     같은 숫자가 다른 결과를 낸다 — 도형 자체를 눕혀 두면 그 변수가 사라진다.

     ## 캔버스는 돌린 글리프에 딱 맞춘다

     돌리고 나면 글리프 상자가 `6 × 5.0004` → **`5.0004 × 6`**(단위)으로 바뀐다. 캔버스를 그 크기로
     잡아 여백을 남기지 않는다 — 그러면 심볼 앵커(이미지 중심)가 곧 글리프 bbox 중심이고, 이 도형은
     **진행 방향 축 대칭**이라 그 중심이 축 위에 놓인다(가로 어긋남 0). 무게중심으로 잡으면 축을 따라
     0.43pt 앞으로 갈 뿐이라 굳이 바꾸지 않는다 — 근거는 [arrowPathData] 주석에 있다.

     ⚠ `RunvealIcon`·`RunvealIcons`를 쓰지 않는다 — 전자는 SwiftUI 뷰이고(여기 필요한 건 `UIImage`다),
     후자는 이 에셋을 아예 못 받는다([arrowPathData]의 ⚠). 경로 문자열만 [RunvealSvgPath]로 푼다.
     */
    private static func arrowImage(color: UIColor) -> UIImage {
        let format = UIGraphicsImageRendererFormat.default()
        // **배율을 명시한다.** `UIImage.scale`이 곧 MapLibre가 쓰는 pixelRatio라, 이 값이 맞으면
        // 아래 `arrowSize`가 **pt로** 해석된다(단위 함정 설명은 [addArrowLayer] 참고).
        format.scale = UIScreen.main.scale
        let scale = arrowSize / arrowViewBox
        let rotated = RunvealSvgPath.path(from: arrowPathData)
            .applying(CGAffineTransform(rotationAngle: .pi / 2))
            .applying(CGAffineTransform(scaleX: scale, y: scale))
        // 돌리면 좌표가 음수로 가므로(위 주석의 `(x, y) → (−y, x)`) 원점으로 당겨 캔버스에 앉힌다.
        let bounds = rotated.boundingRect
        let placed = rotated.applying(
            CGAffineTransform(translationX: -bounds.minX, y: -bounds.minY)
        )
        let renderer = UIGraphicsImageRenderer(size: bounds.size, format: format)
        return renderer.image { context in
            let cgContext = context.cgContext
            cgContext.addPath(placed.cgPath)
            cgContext.setFillColor(color.cgColor)
            cgContext.fillPath()
        }
    }
}
