package com.sloth.runveal.core.map.internal.snapshot

import android.content.Context
import android.graphics.Bitmap
import com.sloth.runveal.core.map.CourseSnapshotRenderer
import com.sloth.runveal.core.map.SnapshotColors
import com.sloth.runveal.map.snapshot.SnapshotRequest
import com.sloth.runveal.map.snapshot.SnapshotVariant
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.snapshotter.MapSnapshot
import org.maplibre.android.snapshotter.MapSnapshotter

private const val SNAPSHOT_TIMEOUT_MS = 15_000L

/**
 * 출발·도착 점의 **겉지름**(테두리 포함) = 그림 높이 x 이 비율. **iOS와 맞춘 값이다** — 두
 * 플랫폼이 같은 그림이 되려면 눈에 보이는 지름이 같아야 한다.
 *
 * 기준이 겉지름인 건 사람이 보는 게 테두리까지 합친 점이어서다. 테두리가 그려지는 자리가 양쪽
 * 달라(iOS는 선 가운데, Android는 반지름 바깥) **칠 반지름을 구하는 식도 다르다** —
 * [endpointRadius] 참고.
 */
private const val ENDPOINT_OUTER_DIAMETER_RATIO = 0.08f

/**
 * [CourseSnapshotRenderer] 구현. [colors]는 Compose 컨텍스트가 없는 이 레이어에 Composable 쪽
 * ([CourseSnapshotImage])이 [MapColors]와 같은 패턴으로 미리 ARGB로 바꿔 넘긴다.
 */
internal class CourseSnapshotRendererImpl(
    private val context: Context,
    private val colors: SnapshotColors,
) : CourseSnapshotRenderer {
    private val density = context.resources.displayMetrics.density

    /** GL 컨텍스트 하나당 스냅샷 1개 — 동시 렌더링을 전역 1개로 제한한다. */
    private val renderMutex = Mutex()
    private val renderScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** 같은 캐시 키에 요청이 겹치면 하나만 렌더링하고 나머지는 그 `Deferred`를 같이 기다린다. */
    private val inFlight = mutableMapOf<String, Deferred<File?>>()
    private val inFlightLock = Mutex()

    /**
     * 캐시를 지울 때마다 올라가는 번호 — **지우기와 렌더링의 경쟁을 막는다.**
     *
     * 캐시 파일 이름에 그림 내용이 들어가지 않으므로([CourseSnapshotDiskCache]의 키는
     * variant·ownerId·크기뿐), 캐시를 비운 **직후에 끝난 옛 렌더링**이 같은 이름으로 파일을 쓰면
     * 새 요청이 다시 옛 그림을 읽는다. 그래서 렌더링을 시작할 때 이 번호를 적어 두고, 끝났을 때
     * 번호가 달라져 있으면 **쓰지 않고 버린다**(다음에 보일 때 새로 굽는다).
     */
    private val cacheGeneration = AtomicInteger(0)

    override suspend fun getOrRender(request: SnapshotRequest, widthPx: Int, heightPx: Int): File? {
        cachedFile(request, widthPx, heightPx)?.let { return it }

        val key = fileKey(request, widthPx, heightPx)
        val deferred = inFlightLock.withLock {
            inFlight.getOrPut(key) {
                renderScope.async {
                    try {
                        renderMutex.withLock { renderAndCache(request, widthPx, heightPx) }
                    } finally {
                        inFlightLock.withLock { inFlight.remove(key) }
                    }
                }
            }
        }
        return deferred.await()
    }

    override fun cachedFile(request: SnapshotRequest, widthPx: Int, heightPx: Int): File? =
        CourseSnapshotDiskCache.file(context, request, widthPx, heightPx, density).takeIf { it.exists() }

    override fun delete(ownerId: String) {
        // 번호를 **먼저** 올린다 — 지우는 동안 끝난 렌더링까지 버려지게 해야 한다.
        cacheGeneration.incrementAndGet()
        CourseSnapshotDiskCache.deleteAllForOwner(context, ownerId)
    }

    private suspend fun renderAndCache(request: SnapshotRequest, widthPx: Int, heightPx: Int): File? {
        val startedAtGeneration = cacheGeneration.get()
        // 동 썸네일만 가공 스타일을 쓴다 — 라벨을 빼고 색을 밝게 하고, 그릴 레이어까지 JSON에
        // 미리 넣어 둔 완성본이다(그래야 MapSnapshotter 생성자 안에서 소스를 추가하다 죽지 않는다).
        val styleJson = if (request.variant == SnapshotVariant.DONG_THUMBNAIL) {
            ZoomedInSnapshotStyle.styleJson(request, colors)
        } else {
            null
        }
        val bitmap = withTimeoutOrNull(SNAPSHOT_TIMEOUT_MS) {
            snapshot(request, widthPx, heightPx, styleJson)
        } ?: return null
        // 렌더링 도중 캐시가 비워졌으면 이 그림은 이미 낡았다 — 쓰지 않고 버린다(위 주석 참고).
        if (cacheGeneration.get() != startedAtGeneration) return null
        return withContext(Dispatchers.IO) {
            CourseSnapshotDiskCache.write(context, request, bitmap, widthPx, heightPx, density)
        }
    }

    /**
     * 출발·도착 점의 칠 반지름 — 그림 높이에 비례시킨다. 고정값으로 두면 157dp 카드에선 작아 보이고
     * 72dp 줄 썸네일에선 그림을 다 덮는다.
     *
     * **`heightDp`가 아니라 `heightPx`로 잰다.** [MapSnapshotter]에 넘기는 `circleRadius`는 이름과
     * 달리 dp가 아니라 **출력 비트맵의 논리 픽셀**이고, 거기에 `pixelRatio`가 곱해져 비트맵에
     * 그려진 뒤 그 비트맵이 다시 `pixelRatio`로 축소돼 화면에 올라온다. 결국 **화면에 보이는
     * 반지름(물리 px) = 여기서 돌려주는 값 그대로**다(실측: 요청 189x189px·pixelRatio 2.625에
     * 반지름 11.25를 주면 비트맵은 496x496, 화면에 찍히는 칠 지름은 22.5px).
     *
     * 그래서 예전처럼 dp로 재면 **보이는 크기가 의도의 1/density**가 되고, density가 다른 기기마다
     * 점 크기가 달라졌다. px끼리 비교하는 지금 식은 어느 기기에서나 같은 비율이 나온다.
     *
     * 겉지름이 `2 x (r + 테두리)`이고 테두리가 `r x 2/7`이라 겉지름은 `r x 18/7`이다 —
     * 목표 겉지름을 그 값으로 나눠 칠 반지름을 얻는다(= 높이 x 0.0311).
     *
     * **클램프(하한 11.25 / 상한 20)는 없앴다.** 비율을 그대로 쓰는 게 목표인데 하한이 작은
     * 썸네일만 부풀려서(72dp 썸네일이 8%가 아니라 12%로 나왔다) 양쪽 플랫폼이 어긋나는 원인이었다.
     * 가장 작은 썸네일(189px)에서도 겉지름이 15px이라 안 보일 걱정은 없다.
     */
    private fun endpointRadius(heightPx: Int): Float =
        heightPx * ENDPOINT_OUTER_DIAMETER_RATIO * 7f / 18f

    /** `MapSnapshotter`는 메인 스레드에서 만들고 시작해야 한다. */
    private suspend fun snapshot(
        request: SnapshotRequest,
        widthPx: Int,
        heightPx: Int,
        zoomedInStyleJson: String?,
    ): Bitmap? =
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { continuation ->
                val styleBuilder = SnapshotStyleBuilder.build(
                    request = request,
                    colors = colors,
                    endpointRadius = endpointRadius(heightPx),
                    zoomedInStyleJson = zoomedInStyleJson,
                )
                val options = MapSnapshotter.Options(widthPx, heightPx)
                    .withPixelRatio(density)
                    .withLogo(false)
                    .withAttribution(false)
                    .withStyleBuilder(styleBuilder)
                applyRegion(options, request)

                val snapshotter = MapSnapshotter(context, options)
                continuation.invokeOnCancellation { snapshotter.cancel() }

                android.util.Log.d("CourseSnapshotDebug", "snapshotter.start()")
                snapshotter.start(
                    object : MapSnapshotter.SnapshotReadyCallback {
                        override fun onSnapshotReady(snapshot: MapSnapshot) {
                            android.util.Log.d("CourseSnapshotDebug", "onSnapshotReady ${snapshot.bitmap.width}x${snapshot.bitmap.height}")
                            if (continuation.isActive) continuation.resumeWith(Result.success(snapshot.bitmap))
                        }
                    },
                    object : MapSnapshotter.ErrorHandler {
                        // 실패 사유(타일 로드, 스타일 로드 등)는 로그에 남기지 않는다 — 좌표가 섞여 들어올 수 있다.
                        override fun onError(error: String) {
                            android.util.Log.d("CourseSnapshotDebug", "onError: $error")
                            if (continuation.isActive) continuation.resumeWith(Result.success(null))
                        }
                    },
                )
            }
        }

    /**
     * 카메라는 **항상 bounds 그대로** 맞춘다([SnapshotRequest.bounds] = 경로 bbox + 여백 + 최소 범위).
     *
     * 예전엔 fit 줌(공용 `zoomToFit`)이 `MAX_ZOOM`(16)을 넘으면 bounds를 버리고 중심점 + 줌 16으로
     * 바꿔 썼는데, 그게 **짧은 경로가 잘게 보이던 원인**이었다. 최소 범위를 담는 데 필요한 줌이 큰
     * 지도에서 18을 넘어 거의 항상 그 가지를 탔고, 줌 16에서 보이는 범위는 1.5km가 넘어서 300m짜리
     * 러닝이 가로의 몇 %밖에 차지하지 않았다. 양쪽 플랫폼이 그 가지를 걷어낸 뒤 `zoomToFit`과
     * `MAX_ZOOM`도 **쓰는 데가 없어 지웠다.**
     *
     * 덤으로 **밀도 의존도 사라졌다** — fit 줌은 픽셀 수에 따라 달라져서 같은 경로가 고밀도 기기에서
     * 더 줌아웃됐는데, bounds는 밀도와 무관하다.
     *
     * 과확대 방지는 [SnapshotConfig.MIN_SPAN_METERS]가 맡는다 — 그 주석 참고.
     */
    private fun applyRegion(options: MapSnapshotter.Options, request: SnapshotRequest) {
        options.withRegion(request.bounds.toLatLngBounds())
    }

    private fun fileKey(request: SnapshotRequest, widthPx: Int, heightPx: Int): String =
        "${request.cacheKeyBase()}_${widthPx}x$heightPx"
}
