import MapLibre
import UIKit

/**
 베이스 타일의 장소 이름을 **줌 단계별로** 띄우는 레이어들. 어느 분류를 어느 줌부터 보일지는 공용
 데이터([RunvealMapConfig.placeLabelSpecs])가 정하고, 여기서는 그걸 `NSPredicate`로 옮기기만 한다 —
 필터 식은 플랫폼 API가 달라(Android는 MapLibre Expression) 공유할 수 없다.

 **왜 레이어를 직접 만드는가**: 베이스 스타일(OpenFreeMap dark)에는 심볼 레이어가 `water_name`·
 `highway_name_*`·`place_*`뿐이고 그마저 우리가 숨긴다([BaseStyleLabels]). 역·공원·산·강·도로명은
 **스타일에 레이어가 없고 타일에만 데이터가 있어서** 쓰려면 추가해야 한다.

 **묶음마다 레이어를 따로 만든다** — 심볼 레이어는 `minimumZoomLevel`이 하나뿐이라 한 레이어에
 여러 단계를 담을 수 없다. 예전 `BaseStylePoiLabels`가 역과 터미널을 한 레이어(줌 14)에 섞어 둬서
 단계를 나눌 수 없었던 게 그 이유로 갈라졌다.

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
            // 필드 이름이 묶음마다 다르다(`poi`는 `subclass`, 나머지는 `class`) — `%K`로 넣는다.
            layer.predicate = NSPredicate(format: "%K IN %@", spec.field, spec.values)
            layer.minimumZoomLevel = Float(spec.minZoom)
            // **`spec.alongLine`은 아직 안 쓴다** — 강·도로를 선 위에 눕히려면 `symbolPlacement`에
            // 열거형을 `NSValue`로 싸서 넣어야 하는데, 이 저장소에 MapLibre 열거형 프로퍼티를 쓴
            // 선례가 없고(`NSValue(` 사용처 0건) Swift는 CI에서만 컴파일돼 이름을 추측하면 한 바퀴를
            // 날린다. 지금은 점 배치(기본값)로 **보이게만** 두고, CI가 한 번 돌면 한 줄로 켠다.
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
