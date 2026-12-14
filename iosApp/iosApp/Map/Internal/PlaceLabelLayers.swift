import MapLibre
import UIKit

/**
 베이스 타일의 장소 이름을 띄우는 레이어들 — **줌 구분이 없다. 전부 모든 줌에서 띄운다**
 (2026-12-03 사용자: "장소 이름(POI)를 그냥 줌 관계 없이 다 띄워줘"). 어느 분류를 띄울지는 공용
 데이터([RunvealMapConfig.placeLabelSpecs])가 정하고, 여기서는 그걸 `NSPredicate`로 옮기기만 한다 —
 필터 식은 플랫폼 API가 달라(Android는 MapLibre Expression) 공유할 수 없다.

 **왜 레이어를 직접 만드는가**: 베이스 스타일(OpenFreeMap dark)에는 심볼 레이어가 `water_name`·
 `highway_name_*`·`place_*`뿐이고 그마저 우리가 숨긴다([BaseStyleLabels]). 역·공원·산·강·도로명은
 **스타일에 레이어가 없고 타일에만 데이터가 있어서** 쓰려면 추가해야 한다.

 **묶음마다 레이어를 따로 만든다** — 글자 크기·선 배치(`alongLine`)·소스 레이어가 묶음마다 달라서
 한 레이어에 담을 수 없다. 줌 구분이 사라진 뒤에도 이 구조는 그대로다(= 레이어 수는 spec 수다).

 스타일이 로드된 직후 한 번 부른다. [BaseStyleLabels.hide] **뒤에** 불러야 한다 — 숨기기는 로드
 시점의 레이어만 보므로 순서가 뒤집히면 여기서 추가한 레이어까지 숨는다.
 */
enum PlaceLabelLayers {
    /// 동 라벨과 같은 글꼴 — 크기만 공용 데이터의 `textSizeSp`로 단계별로 다르다.
    private static let fontNames = ["Noto Sans Regular"]
    private static let haloWidth: Double = 1.2

    static func show(style: MLNStyle, colors: RunvealMapColors) {
        // 베이스 스타일의 벡터 소스를 그대로 쓴다 — 타일에 `poi`/`park`/`waterway` 등이 들어 있다.
        guard let source = style.source(withIdentifier: RunvealMapConfig.sourceBaseStyle)
            as? MLNVectorTileSource
        else { return }

        for spec in RunvealMapConfig.placeLabelSpecs {
            guard style.layer(withIdentifier: spec.layerId) == nil else { continue }

            let layer = MLNSymbolStyleLayer(identifier: spec.layerId, source: source)
            layer.sourceLayerIdentifier = spec.sourceLayer
            // `name:ko`가 아니라 `name`이다 — 국내 POI는 `name`이 한국어이고, `name:ko` 보유율은
            // 15%뿐이라 그걸 쓰면 오히려 비어 보인다(Android 실측). 기본 이름이 한국어가 아닌 POI는
            // 영어로 나오는데, 식으로 조립해 보정하지 않는다(SDK 버전마다 함수 이름이 달라진다).
            layer.text = NSExpression(forKeyPath: "name")
            layer.textFontNames = NSExpression(forConstantValue: fontNames)
            layer.textFontSize = NSExpression(forConstantValue: spec.textSizeSp)
            layer.textColor = NSExpression(forConstantValue: colors.poiLabel)
            layer.textHaloColor = NSExpression(forConstantValue: colors.poiLabelHalo)
            layer.textHaloWidth = NSExpression(forConstantValue: haloWidth)
            layer.textLetterSpacing = NSExpression(
                forConstantValue: RunvealMapConfig.mapLabelLetterSpacingEm
            )
            // **이름이 있는 피처만.** 필드 이름이 묶음마다 다르니(`poi`는 `subclass`, 나머지는
            // `class`) 값은 `%K`로 넣는다.
            //
            // `name != NULL`이 **반드시 있어야 한다.** 이름 없는 피처가 압도적으로 많아서다 —
            // 주차장 395개 중 354개, 화장실 117개 중 105개, 지하철 출입구 242개 중 240개가 이름이
            // 없다(Android 타일 디코딩 실측). 빼면 **빈 라벨이 충돌 자리를 차지해** 우리 동 라벨을
            // 밀어낸다. 속성 존재 여부는 `NULL`/`NIL` 비교로 쓰는 게 MapLibre 술어의 정석이다
            // (Android는 같은 뜻으로 `Expression.has("name")`을 쓴다).
            layer.predicate = NSPredicate(format: "name != NULL AND %K IN %@", spec.field, spec.values)
            layer.minimumZoomLevel = Float(spec.minZoom)
            if spec.alongLine {
                // 강·하천·도로명은 선 geometry라 **글자를 선 위에 눕힌다** — 점 배치로 두면 선
                // 한가운데에 한 번만 찍혀서, 긴 하천이 어디로 이어지는지 읽을 수 없다.
                // 공용 데이터에서 이 값이 참인 건 셋이다(river·stream·road).
                //
                // `symbolPlacement`는 `NSExpression`인데 상수가 **열거형을 `NSValue`에 싼 값**이어야
                // 한다 — 숫자나 문자열을 넣으면 조용히 무시된다.
                layer.symbolPlacement = NSExpression(
                    forConstantValue: NSValue(mlnSymbolPlacement: .line)
                )
            }
            // **우리 라벨이 이기게 하는 무해한 수.** `symbolSortKey`는 값이 낮은 쪽이 먼저 배치돼
            // 자리를 차지한다. 동 라벨은 `-탐험률`(최소 −100), 메인 동 라벨은 −1000이라, MapLibre가
            // 정렬 키를 레이어를 넘어 비교하면 이 큰 값(1000)이 밀려 우리 라벨이 남는다. 레이어
            // 내부만 비교한다면 아무 변화도 없다 — 어느 쪽이어도 나빠지지 않는다.
            layer.symbolSortKey = NSExpression(
                forConstantValue: RunvealMapConfig.placeLabelSortKey
            )
            style.addLayer(layer)
        }
    }
}
