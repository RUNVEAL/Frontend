import MapLibre
import SharedLogic
import UIKit

/// 코스/기록 썸네일, 러닝 결과 카드용 지도 스냅샷 이미지(`docs/running/COURSE_MAP_SNAPSHOT.md`) —
/// Android `CourseSnapshotRenderer`에 해당한다.
///
/// **Android와 구현이 다른 지점**: Android는 `MapSnapshotter.Options.withStyleBuilder(...)`로 스냅샷
/// 스타일에 경로 레이어를 끼워 넣지만, iOS `MLNMapSnapshotter`에는 스타일에 소스·레이어를 주입하는
/// API가 없다. 그래서 베이스 지도만 스냅샷으로 받고, 경로선과 시작·끝 점은 `MLNMapSnapshot.point(for:)`로
/// 좌표를 화면 점으로 바꿔 Core Graphics로 직접 그린다. 선 두께·색은 Android `SnapshotStyleBuilder`와
/// 같은 값을 쓴다.
@MainActor
final class CourseSnapshotRenderer {
    static let shared = CourseSnapshotRenderer()

    private static let routeWidth: CGFloat = 3
    /// 러닝 결과 카드의 출발·도착 점 — 카드 크기가 고정이라 상수로 둔다.
    private static let endpointRadius: CGFloat = 5
    private static let endpointStrokeWidth: CGFloat = 2

    /**
     코스 썸네일 출발·도착 점의 **보이는 지름** = 그림 높이 x 이 비율. 큰 카드든 목록 썸네일이든
     같은 비율이다(2026-12-01 사용자 결정 — 8%).

     **"보이는 지름"은 테두리 바깥까지**다. 칠 반지름은 거기서 역산한다([thumbnailEndpointRadius]) —
     테두리가 반지름에 비례해서, 칠 지름만 맞추면 테두리만큼 더 커진다.

     ⚠ **Android와 맞추는 건 "같은 상수"가 아니라 "같은 보이는 비율"이다.** 전에는 양쪽이
     `17.5f/160f`라는 **같은 숫자**를 들고 "맞춰져 있다"고 믿었는데, 화면에서 재 보니 마커 지름이
     Android 약 12% / iOS 약 33%로 **2.5~3배** 벌어져 있었다(2026-12-01 양쪽 스크린샷 실측).

     **그 배수의 정체가 확인됐다**(2026-12-01 Android 실측): density가 아니라 **pixelRatio**다(두
     값이 같아서 헷갈렸다). `MapSnapshotter.Options(widthPx, heightPx)`가 넘긴 수를 **논리 픽셀로
     해석**하고 거기에 pixelRatio를 곱한 비트맵을 만든 뒤, 그 비트맵이 원래 자리로 축소돼 올라온다 —
     그래서 Android에서는 **`circleRadius`에 넣은 숫자가 곧 보이는 물리 픽셀**이고, dp로 읽히지
     않는다. iOS는 포인트 = 보이는 크기라 공식 그대로 그려져 33%였다.

     그래서 **양쪽이 같은 식을 쓸 수 없다** — 보이는 비율만 같으면 된다. 확정된 두 식:
     - iOS: 칠 반지름 = **높이(pt) x 0.035**(= `0.08 / (2 + 2/7)`, 아래 [thumbnailEndpointRadius])
     - Android: 칠 반지름 = **heightPx x 0.03111**(= `0.08 x 7/18`, 테두리가 반지름 바깥이라 배수가 다르다)

     둘 다 겉지름이 높이의 8%로 재진다(Android는 density 2.625·3.0에서 7.5~8.0%).
     */
    private static let thumbnailEndpointDiameterRatio: CGFloat = 0.08

    /// 테두리는 반지름에 비례한다 — 점을 키워도 실처럼 얇아지지 않게.
    ///
    /// ⚠ 그려지는 자리가 Android와 다르다: MapLibre `circle-stroke-width`는 반지름 **바깥**이고,
    /// 여기 `strokeEllipse(in:)`는 경로 **가운데**라 절반만 바깥이다. 그래서 같은 반지름이어도
    /// 겉지름이 Android `2r + 2(r·2/7)` = 2.571r, iOS `2r + r·2/7` = 2.286r로 갈린다 — 겉지름을
    /// 비교할 때 꼭 감안한다.
    private static let thumbnailEndpointStrokeRatio: CGFloat = 2.0 / 7.0

    /// 칠 반지름 → 보이는 겉지름 배수. 테두리가 경로 가운데라 바깥으로 `선폭/2`씩만 나간다:
    /// `2r + 2 x (r·2/7)/2` = `r x (2 + 2/7)`.
    private static var thumbnailEndpointOuterFactor: CGFloat { 2 + thumbnailEndpointStrokeRatio }

    /**
     [height]짜리 그림에 그릴 **칠 반지름** — 보이는 겉지름이 [thumbnailEndpointDiameterRatio]가
     되게 역산한다. 160pt 카드에서 5.6pt(겉지름 12.8pt), 80pt 썸네일에서 2.8pt(6.4pt)다.

     **클램프가 없다**(2026-12-01). 전에는 `11.25...20`을 뒀는데, 그 **하한이 작은 썸네일을
     부풀리는 주범**이었다 — 80pt 썸네일이면 비율로는 반지름 2.8pt인데 하한이 11.25pt로 끌어올려
     지름이 높이의 28%가 됐다(사용자가 "너무 크다"고 한 그림). 하한의 원래 목적은 "아주 작은
     썸네일에서도 점이 보이게"였지만, **비율을 그대로 쓰는 게 목표**라 그 목적과 양립하지 않는다.
     상한 20도 같은 이유로 뺐다 — 큰 그림에서도 8%면 과하지 않다(가장 큰 쓰임이 160pt 카드다).
     가장 작은 쓰임(72pt 줄)에서 겉지름 5.8pt로 작지만, 장식이라 눌리는 대상이 아니다.
     */
    private static func thumbnailEndpointRadius(height: CGFloat) -> CGFloat {
        height * thumbnailEndpointDiameterRatio / thumbnailEndpointOuterFactor
    }
    private static let timeout: TimeInterval = 15

    /**
     스냅샷 아래쪽에 합성돼 오는 **출처 표기 띠의 높이**(pt). 이만큼 **위아래로 더 찍고 잘라 낸다.**

     MapLibre iOS `MLNMapSnapshotter`에는 Android의 `withLogo(false)`·`withAttribution(false)`에
     해당하는 옵션이 없다. 위아래를 **같은 양**으로 버리는 이유는 경로를 가운데에 그대로 두기
     위해서다(한쪽만 버리면 그만큼 내려앉는다). 더 찍는 만큼 카메라도 넓게 잡으므로
     ([boundsFittingVisibleBand]) **이 값을 키워도 보이는 구도는 그대로다** — 픽셀만 더 그린다.

     **22 → 44로 키웠다**(2026-12-01). 22로는 표기가 다 안 가려져 카드 바닥에 글자가 걸쳐 보였다
     (사용자 스크린샷). 띠의 실제 높이를 기기에서 재지 못해 **넉넉한 쪽으로** 잡았다 — 구도 비용이
     0이라 크게 잡는 것이 손해가 아니다.

     출처 표기 의무는 **앱의 다른 자리에 있는 표기로 지킨다**(2026-12-01 사용자 확인) — 썸네일마다
     찍지 않아도 된다. 라이선스 걱정으로 되돌리지 말 것.
     */
    private static let attributionInset: CGFloat = 44

    /// 같은 캐시 키에 요청이 겹치면 하나만 렌더링하고 나머지는 그 결과를 같이 기다린다.
    private var inFlight: [String: Task<URL?, Never>] = [:]

    /**
     **한 번에 하나만 굽는다** — 앞 렌더링이 끝날 때까지 다음이 기다리는 사슬이다.

     `MLNMapSnapshotter`는 인스턴스마다 렌더러를 띄우는데, 내 코스 탭은 **큰 카드 + 목록 줄들이
     한꺼번에** 뜨면서 네다섯 개를 동시에 돌린다. 그러면 일부가 실패하거나 15초 상한에 걸려
     `nil`이 되고, 그 자리는 **빈 지도색(검정)** 으로 남는다(2026-12-01 사용자 스크린샷의 "코스 A
     썸네일만 비어 있음"). 실패한 요청은 캐시에 쓰지 않으니 다음 표시 때 다시 굽지만, 화면 맨 위
     카드처럼 다시 뜨지 않는 자리는 검은 채로 남는다.

     Android는 같은 목적으로 `renderMutex.withLock`을 쓴다 — iOS에만 없었다. `@MainActor`라
     이 사슬을 건드리는 건 경합이 없다.
     */
    private var renderChain: Task<Void, Never>?

    /// 캐시를 비울 때마다 올라가는 번호. **렌더링 도중 비워졌는지**를 가리는 데 쓴다 —
    /// [invalidateCourseThumbnails] 참고.
    private var generation = 0

    private init() {}

    /// 캐시가 있으면 바로 반환하고, 없으면 렌더링해서 저장한 뒤 파일 URL을 반환한다. 실패하면 nil.
    func imageURL(request: SnapshotRequest, widthPx: Int, heightPx: Int) async -> URL? {
        if let cached = cachedURL(request: request, widthPx: widthPx, heightPx: heightPx) { return cached }

        let key = CourseSnapshotDiskCache.fileName(
            request: request,
            widthPx: widthPx,
            heightPx: heightPx,
            pixelRatio: Self.pixelRatio
        )
        if let running = inFlight[key] { return await running.value }

        let startGeneration = generation
        // 앞 렌더링이 끝날 때까지 기다린다([renderChain]) — 동시에 여러 장을 굽지 않는다.
        let previous = renderChain
        let task = Task<URL?, Never> { [weak self] in
            await previous?.value
            guard let self else { return nil }
            defer { self.inFlight.removeValue(forKey: key) }
            guard let image = await self.snapshot(request: request, widthPx: widthPx, heightPx: heightPx) else {
                return nil
            }
            // **렌더링 도중 캐시가 비워졌으면 쓰지 않는다.** 파일 이름에 내용이 안 들어가므로,
            // 옛 분할로 구운 그림을 쓰면 **새 요청이 그 파일을 캐시로 읽는다**. 버리고 nil을 돌려주면
            // 다음 표시 때 새 분할로 다시 굽는다.
            guard self.generation == startGeneration else { return nil }
            return CourseSnapshotDiskCache.write(
                request: request,
                image: image,
                widthPx: widthPx,
                heightPx: heightPx,
                pixelRatio: Self.pixelRatio
            )
        }
        inFlight[key] = task
        // 다음 요청이 기다릴 꼬리를 갱신한다. 결과를 버리는 래퍼라 실패해도 사슬이 끊기지 않는다.
        renderChain = Task { _ = await task.value }
        return await task.value
    }

    /// 렌더링 없이 캐시만 조회한다.
    func cachedURL(request: SnapshotRequest, widthPx: Int, heightPx: Int) -> URL? {
        CourseSnapshotDiskCache.existingFile(
            request: request,
            widthPx: widthPx,
            heightPx: heightPx,
            pixelRatio: Self.pixelRatio
        )
    }

    /// 기록이나 코스가 삭제됐을 때 호출 — 그 소유자의 모든 variant/크기 캐시를 지운다.
    func delete(ownerId: String) {
        CourseSnapshotDiskCache.deleteAll(ownerId: ownerId)
    }

    /**
     "가본 길"이 바뀌어 코스 썸네일을 다시 그려야 할 때 호출한다.

     **디스크 캐시 키에 가본 길 상태가 안 들어가서**(variant + ownerId뿐) 그냥 두면 옛 그림이 계속
     나온다. 그래서 명시적으로 지운다.

     [generation]을 같이 올려 **이미 돌고 있는 렌더링의 결과를 버린다** — 그게 없으면 비운 직후에
     끝난 옛 렌더링이 같은 파일 이름으로 써서, 새 요청이 다시 옛 그림을 읽는다.
     */
    func invalidateCourseThumbnails(ownerIds: [String]) {
        guard !ownerIds.isEmpty else { return }
        generation += 1
        CourseSnapshotDiskCache.deleteThumbnails(ownerIds: ownerIds)
    }

    /**
     적립 리비전이 지난번과 다르면 코스 썸네일 캐시를 비운다 — 같으면 아무것도 하지 않는다.

     **러닝 종료 훅을 쓰지 않는 이유**: 적립이 바뀌는 길이 여럿이다(러닝 종료, 기록 가져오기, 기록
     삭제 뒤 커버리지 재생성). 한 군데만 빠뜨리면 옛 그림이 조용히 남는다. 목록을 읽을 때마다
     **결과를 보고 판단**하면 그 길들을 일일이 알 필요가 없다.

     리비전은 `UserDefaults` 한 키에 둔다 — 값 하나뿐이라 DB를 쓸 이유가 없다. Android는 자기
     `app_setting` 테이블에 두는데, **서로 보지 않는 값**이라 저장 위치가 달라도 무해하다.
     */
    func invalidateCourseThumbnailsIfCoverageChanged(revision: Int64, ownerIds: [String]) {
        let defaults = UserDefaults.standard
        // `Int`로 넣고 꺼낸다 — `UserDefaults`에 `Int64` 전용 오버로드가 없어서 `Int64`를 그대로
        // 쓰면 `Any?` 쪽으로 넘어가 암묵 브리징에 기대게 된다. 64비트 iOS에서 `Int`는 `Int64`와
        // 같은 폭이라 값이 깎이지 않는다.
        let current = Int(revision)
        // 저장된 값이 없으면 0이 나온다. 적립이 아예 없는 사용자는 리비전도 0이라 그대로 건너뛴다 —
        // 그릴 때 쓴 적립이 없으니 묵은 그림도 없다.
        guard defaults.integer(forKey: Self.coverageRevisionKey) != current else { return }
        invalidateCourseThumbnails(ownerIds: ownerIds)
        defaults.set(current, forKey: Self.coverageRevisionKey)
    }

    private static let coverageRevisionKey = "course_thumbnail_coverage_revision"

    private static var pixelRatio: CGFloat { UIScreen.main.scale }

    /**
     [bounds]를 **세로로 미리 벌려서**, 위아래 띠를 잘라 낸 뒤에 원래 bounds가 보이는 칸을 꽉 채우게
     한다. 세로 비율 `찍는 높이 / 보이는 높이`만큼 벌리면 된다.

     **메르카토르 y에서 벌린다.** 위도를 그냥 비례로 늘리면 투영이 비선형이라(고위도가 더 늘어난다)
     벌린 양이 화면에서 정확히 그 비율이 되지 않는다 — 서울 위도에서 22pt면 오차가 작지만, 공식이
     맞으면 어디서나 맞는다.

     가로는 손대지 않는다 — 잘라 내는 건 위아래뿐이다. 둘 중 **가로가 걸리는** 그림이면(짧고 넓은
     경로) 세로에 여유가 생겨 이 보정이 저절로 아무 일도 하지 않는다.
     */
    private static func boundsFittingVisibleBand(
        _ bounds: MLNCoordinateBounds,
        visibleHeight: CGFloat,
        renderedHeight: CGFloat
    ) -> MLNCoordinateBounds {
        guard visibleHeight > 0, renderedHeight > visibleHeight else { return bounds }
        let factor = Double(renderedHeight / visibleHeight)
        let southY = mercatorY(bounds.sw.latitude)
        let northY = mercatorY(bounds.ne.latitude)
        let centerY = (southY + northY) / 2
        let halfY = (northY - southY) / 2 * factor
        return MLNCoordinateBounds(
            sw: CLLocationCoordinate2D(latitude: latitude(fromMercatorY: centerY - halfY), longitude: bounds.sw.longitude),
            ne: CLLocationCoordinate2D(latitude: latitude(fromMercatorY: centerY + halfY), longitude: bounds.ne.longitude)
        )
    }

    /// 웹 메르카토르 y — 위도를 화면 세로 좌표에 **선형으로** 대응시키는 좌표다.
    private static func mercatorY(_ latitude: CLLocationDegrees) -> Double {
        let clamped = min(max(latitude, -Self.mercatorLatitudeLimit), Self.mercatorLatitudeLimit)
        return log(tan(.pi / 4 + clamped * .pi / 360))
    }

    private static func latitude(fromMercatorY y: Double) -> CLLocationDegrees {
        let degrees = (2 * atan(exp(y)) - .pi / 2) * 180 / .pi
        return min(max(degrees, -Self.mercatorLatitudeLimit), Self.mercatorLatitudeLimit)
    }

    /// 메르카토르가 발산하는 극지 경계 — 지도 타일이 쓰는 값과 같다.
    private static let mercatorLatitudeLimit: CLLocationDegrees = 85.05112878

    // MARK: - 렌더링

    private func snapshot(request: SnapshotRequest, widthPx: Int, heightPx: Int) async -> UIImage? {
        guard widthPx > 0, heightPx > 0, let styleURL = RunvealMapConfig.styleURL else { return nil }
        let scale = Self.pixelRatio
        let size = CGSize(width: CGFloat(widthPx) / scale, height: CGFloat(heightPx) / scale)
        // 출처 표기를 잘라 내려고 위아래로 더 찍는다. 지도 내용이 들어갈 자리는 그만큼 세로로 넓어진다.
        let renderSize = CGSize(width: size.width, height: size.height + Self.attributionInset * 2)

        let bounds = MLNCoordinateBounds(
            sw: CLLocationCoordinate2D(latitude: request.bounds.south, longitude: request.bounds.west),
            ne: CLLocationCoordinate2D(latitude: request.bounds.north, longitude: request.bounds.east)
        )
        // ⚠ **보이는 띠에 맞춰 벌린 bounds를 준다.** 아래 `coordinateBounds`는 찍는 크기
        // ([renderSize]) 전체에 bounds를 맞추는데, 그 중 위아래 [attributionInset]씩은 잘라 버린다 —
        // 그대로 두면 공용 `SnapshotConfig.PADDING_RATIO`(12%)로 둔 여백을 그 띠가 다 먹고 경로까지
        // 잘린다(160 카드에서 경로가 2.3pt, 출발점 마커는 지름의 56%가 잘렸다 — 2026-12-01 사용자
        // 스크린샷의 "출발점이 모서리에 반쯤 잘림"이 이것이다).
        let fitted = Self.boundsFittingVisibleBand(
            bounds,
            visibleHeight: size.height,
            renderedHeight: renderSize.height
        )
        let options = MLNMapSnapshotOptions(styleURL: styleURL, camera: MLNMapCamera(), size: renderSize)
        options.scale = scale
        // **항상 bounds에 맞춘다.**
        //
        // 예전에는 `zoomToFit`이 낸 줌이 `MAX_ZOOM`(16)을 넘으면 **중심점 + 고정 줌 16**으로 바꿔
        // 지정했다. 그게 "경로에 비해 너무 줌아웃"의 원인이었다 — 고정 줌에서는 bounds가 버려지고
        // 창이 **이미지 크기에만** 비례한다. 줌 16은 위도 37.5°에서 1pt ≈ 1.9m이라 358pt 지도가
        // **678m**를 담았다. bbox 100m짜리 러닝은 가로의 **15%**밖에 못 채웠다(Android 실측과 일치).
        //
        // 상한을 없애도 **과확대는 `MIN_SPAN_METERS`가 막는다** — bounds가 그 아래로 좁아지지 않으니
        // 제자리 러닝도 일정한 실제 거리를 보여 준다. 같은 목적의 장치가 둘이어서 서로를 덮어쓰고
        // 있었고, 좁은 쪽(고정 줌)이 이겨서 bounds 계산이 무의미해졌다.
        //
        // 덤으로 **밀도 의존이 사라진다**: bounds 맞춤은 밀도와 무관한데, 고정 줌 경로는 고밀도 기기가
        // 픽셀이 많아 fit 줌이 깊게 나와 상한에 더 세게 걸렸다(같은 경로가 기기마다 다르게 보였다).
        options.coordinateBounds = fitted

        let snapshotter = MLNMapSnapshotter(options: options)
        let snapshot: MLNMapSnapshot? = await withCheckedContinuation { continuation in
            var finished = false
            snapshotter.start { snapshot, _ in
                guard !finished else { return }
                finished = true
                continuation.resume(returning: snapshot)
            }
            DispatchQueue.main.asyncAfter(deadline: .now() + Self.timeout) {
                guard !finished else { return }
                finished = true
                snapshotter.cancel()
                continuation.resume(returning: nil)
            }
        }
        guard let snapshot else { return nil }
        return draw(request: request, on: snapshot, size: size, renderSize: renderSize, scale: scale)
    }

    /// 베이스 스냅샷 위에 경로선 → (처음 간 길) 하이라이트 → (결과 카드면) 시작·끝 점을 그린다.
    ///
    /// 러닝 기록은 "오늘 달린 길"(흰색)로 깔고 그 위에 "새로 탐험한 길"(금색)을 덧그려 둘을 구분한다 —
    /// 결과 화면 범례가 그 두 색으로 설명하고 있어서 기본선도 범례와 같아야 한다. 아직 달리지 않은
    /// 코스는 그 구분이 없어 경로색(금색) 한 가지로 그린다.
    private func draw(
        request: SnapshotRequest,
        on snapshot: MLNMapSnapshot,
        size: CGSize,
        renderSize: CGSize,
        scale: CGFloat
    ) -> UIImage {
        let colors = RunvealTheme.colors
        let baseColor = UIColor(request.isTwoToneRoute ? colors.map.roadToday : colors.map.roadExplored)
        let highlightColor = UIColor(colors.map.roadNew)
        let endpointColor = UIColor(colors.map.location)
        let endpointStrokeColor = UIColor(colors.text.primary)

        let format = UIGraphicsImageRendererFormat.default()
        format.scale = scale
        let renderer = UIGraphicsImageRenderer(size: size, format: format)

        return renderer.image { context in
            let cgContext = context.cgContext
            // 위로 밀어 올려서 위아래 띠를 같이 버린다 — 아래 띠에 출처 표기가 들어 있다.
            // 좌표 변환(`snapshot.point(for:)`)은 찍은 크기 기준이라, 이 이동을 먼저 걸어 두면
            // 배경과 경로·점이 한꺼번에 같은 만큼 따라간다.
            cgContext.translateBy(x: 0, y: -Self.attributionInset)
            snapshot.image.draw(in: CGRect(origin: .zero, size: renderSize))

            func stroke(_ lines: [[LatLon]], color: UIColor) {
                cgContext.setStrokeColor(color.cgColor)
                cgContext.setLineWidth(Self.routeWidth)
                cgContext.setLineCap(.round)
                cgContext.setLineJoin(.round)
                for line in lines where line.count >= 2 {
                    cgContext.beginPath()
                    for (index, point) in line.enumerated() {
                        let screenPoint = snapshot.point(for: point.coordinate)
                        if index == 0 {
                            cgContext.move(to: screenPoint)
                        } else {
                            cgContext.addLine(to: screenPoint)
                        }
                    }
                    cgContext.strokePath()
                }
            }

            stroke(SnapshotGeoJson.lines(from: request.routeGeoJson), color: baseColor)
            if let highlight = request.highlightGeoJson {
                let highlightLines = SnapshotGeoJson.lines(from: highlight)
                // **"새로 탐험한 길" 글로우는 결과 카드에만 남긴다**(2026-12-02 사용자 요청 — 내 코스
                // 카드·목록 썸네일에서 번짐을 빼 달라). 선 색은 그대로고 **번짐만** 없앤다.
                //
                // 결과 카드를 예외로 두는 근거는 토큰 설명이다 — `effect/glow-gold-strong`이
                // "새로 탐험한 길, 활성 마커, **결과 공유 이미지**"용이라고 적고 있고, 사용자가
                // 지목한 건 내 코스 쪽이다. 같은 블록을 타던 자리라 변종으로 가른다.
                //
                // 번짐을 만들던 건 `cgContext.setShadow(blur:)`다 — 토큰의 두 겹(blur 16 @80% +
                // blur 4 @100%)을 그림자로 깔고 그 위에 본선을 한 번 더 그려 Figma와 같은 순서로
                // 쌓았다. 그림자를 안 걸면 선 단면이 `배경 → 금색 3pt → 배경`으로 딱 끊긴다.
                //
                // 여기서는 **실제 블러를 쓸 수 있다**(경로를 지도 스타일 레이어가 아니라 Core
                // Graphics로 그리기 때문이다) — 토큰 설명의 "지도 SDK가 블러를 못 쓰면 두 겹 선으로
                // 대체"는 지도 위 실시간 레이어 이야기다. 안쪽 빛(`inset`)은 선에 쓸 수 없어 건너뛴다.
                if request.variant == .resultCard {
                    for glow in RunvealEffects.glowGoldStrong where !glow.inset {
                        cgContext.saveGState()
                        cgContext.setShadow(
                            offset: .zero,
                            blur: glow.blur,
                            color: UIColor(glow.color).cgColor
                        )
                        stroke(highlightLines, color: highlightColor)
                        cgContext.restoreGState()
                    }
                }
                stroke(highlightLines, color: highlightColor)
            }

            func fillCircle(at coordinate: LatLon, radius: CGFloat, strokeWidth: CGFloat,
                            color: UIColor, strokeColor: UIColor) {
                let center = snapshot.point(for: coordinate.coordinate)
                let rect = CGRect(
                    x: center.x - radius,
                    y: center.y - radius,
                    width: radius * 2,
                    height: radius * 2
                )
                cgContext.setFillColor(color.cgColor)
                cgContext.setStrokeColor(strokeColor.cgColor)
                cgContext.setLineWidth(strokeWidth)
                cgContext.fillEllipse(in: rect)
                cgContext.strokeEllipse(in: rect)
            }

            if request.variant == .resultCard {
                // 결과 카드는 두 점이 같은 색이다 — 코스 썸네일과 색 체계가 다르다.
                for coordinate in [request.start, request.end].compactMap({ $0 }) {
                    fillCircle(
                        at: coordinate,
                        radius: Self.endpointRadius,
                        strokeWidth: Self.endpointStrokeWidth,
                        color: endpointColor,
                        strokeColor: endpointStrokeColor
                    )
                }
            } else {
                // 코스 썸네일은 디자인시스템 마커와 같은 색 — 출발은 금색, 도착은 흰색(둘 다 어두운
                // 테두리). 순환 코스면 도착 점이 아예 안 실려 온다(`toSnapshotRequest`).
                let radius = Self.thumbnailEndpointRadius(height: size.height)
                let strokeWidth = radius * Self.thumbnailEndpointStrokeRatio
                let markerStrokeColor = UIColor(colors.icon.onAccent)

                // 도착을 먼저 깔아 두 점이 가까울 때 출발이 위에 오게 한다 — 출발이 더 중요하다.
                if let end = request.end {
                    fillCircle(
                        at: end,
                        radius: radius,
                        strokeWidth: strokeWidth,
                        color: UIColor(colors.icon.primary),
                        strokeColor: markerStrokeColor
                    )
                }
                if let start = request.start {
                    fillCircle(
                        at: start,
                        radius: radius,
                        strokeWidth: strokeWidth,
                        color: UIColor(colors.accent.glow),
                        strokeColor: markerStrokeColor
                    )
                }
            }
        }
    }
}

/// 스냅샷 요청의 경로 GeoJSON(`LineString`/`MultiLineString`/`FeatureCollection`)에서 좌표 줄만 뽑는다.
///
/// Android는 GeoJSON을 지도 소스에 그대로 넘기지만, iOS는 직접 그려야 해서 좌표가 필요하다 —
/// `SnapshotRequest`는 두 플랫폼이 같이 쓰는 타입이라 좌표 배열을 따로 담지 않는다.
enum SnapshotGeoJson {
    static func lines(from geoJson: String) -> [[LatLon]] {
        guard let data = geoJson.data(using: .utf8),
              let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return [] }
        return lines(fromGeoJsonObject: root)
    }

    private static func lines(fromGeoJsonObject object: [String: Any]) -> [[LatLon]] {
        switch object["type"] as? String {
        case "FeatureCollection":
            let features = object["features"] as? [[String: Any]] ?? []
            return features.flatMap { lines(fromGeoJsonObject: $0) }
        case "Feature":
            guard let geometry = object["geometry"] as? [String: Any] else { return [] }
            return lines(fromGeoJsonObject: geometry)
        case "LineString":
            guard let coordinates = object["coordinates"] as? [[Double]] else { return [] }
            return [points(coordinates)]
        case "MultiLineString":
            guard let coordinates = object["coordinates"] as? [[[Double]]] else { return [] }
            return coordinates.map(points)
        default:
            return []
        }
    }

    private static func points(_ coordinates: [[Double]]) -> [LatLon] {
        coordinates.compactMap { pair in
            guard pair.count >= 2 else { return nil }
            return LatLon(lat: pair[1], lon: pair[0])
        }
    }
}
