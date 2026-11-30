package com.sloth.runveal.map.snapshot

import com.sloth.runveal.map.LatLon
import kotlin.test.Test
import kotlin.test.assertTrue

class SnapshotZoomTest {

    @Test
    fun largerViewportNeedsHigherZoomForSameBounds() {
        val bounds = listOf(LatLon(37.5665, 126.9780)).snapshotBounds() // 최소 범위로 넓혀진 bbox

        val small = bounds.zoomToFit(widthPx = 72, heightPx = 72)
        val large = bounds.zoomToFit(widthPx = 600, heightPx = 600)
        assertTrue(large > small)
    }

    @Test
    fun widerBoundsNeedsLowerZoomForSameViewport() {
        val tight = listOf(LatLon(37.0, 127.0), LatLon(37.01, 127.01)).snapshotBounds()
        val wide = listOf(LatLon(37.0, 127.0), LatLon(38.0, 128.0)).snapshotBounds()

        assertTrue(tight.zoomToFit(300, 300) > wide.zoomToFit(300, 300))
    }

    @Test
    fun minimumSpanBoundsAtLargeThumbnailSizeCanExceedMaxZoom() {
        // 제자리 러닝(최소 범위)을 큰 결과 카드 크기(예: 1000x268px@3x)로 찍으면 MAX_ZOOM(16)을
        // 쉽게 넘는다. **Android는 그래서 상한 가지를 없앴다** — 넘을 때 bounds를 버리면 보이는 범위가
        // 1.5km를 넘어 짧은 러닝이 잘게 보였다(CourseSnapshotRendererImpl.applyRegion 주석). 이 테스트는
        // "상한을 넘는다"는 사실 자체를 남겨 둔다 — iOS가 아직 그 폴백을 쓴다.
        val bounds = listOf(LatLon(37.5665, 126.9780)).snapshotBounds()
        val zoom = bounds.zoomToFit(widthPx = 1000, heightPx = 268)
        assertTrue(zoom > SnapshotConfig.MAX_ZOOM)
    }
}
