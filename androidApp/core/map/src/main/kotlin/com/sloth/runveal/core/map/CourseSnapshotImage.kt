package com.sloth.runveal.core.map

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import com.sloth.runveal.core.map.internal.snapshot.CourseSnapshotRendererImpl
import com.sloth.runveal.designsystem.component.overlay.RunvealLoading
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.map.snapshot.SnapshotRequest
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 코스 목록/기록 목록 썸네일, 러닝 결과 카드에 쓰는 지도 스냅샷 이미지. 실제로 그려질 픽셀 크기를
 * [Modifier.onSizeChanged]로 직접 재서 [CourseSnapshotRenderer]에 넘긴다 — 코스 목록(72dp)과 기록
 * 목록(80dp)처럼 자리마다 크기가 달라도 호출 쪽 레이아웃을 바꿀 필요가 없다(`docs/running/COURSE_MAP_SNAPSHOT.md`
 * §4 Step 3·4). 캐시가 있으면 바로 보여주고, 없으면 [placeholder]를 보여주며 렌더링한 뒤 전환한다.
 * 실패하면 [placeholder]를 유지한다 — 재시도 버튼은 없고, 다음에 이 컴포저블이 다시 그려질 때 자동으로
 * 재시도된다.
 */
@Composable
fun CourseSnapshotImage(
    request: SnapshotRequest?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    /** 그림이 없는 동안 그 자리를 채운다. 인자는 **그릴 거리가 있는지**(요청이 만들어졌는지)로,
     * 없으면 기다릴 것도 없으니 로딩 모션을 돌리지 않는다. */
    placeholder: @Composable (willRender: Boolean) -> Unit = { RunvealMapPlaceholder(willRender = it) },
) {
    val context = LocalContext.current
    val colors = RunvealTheme.colors
    // 출발·도착 점은 디자인시스템 마커(`RunvealMapMarker`)와 같은 색 — 출발은 금색, 도착은 흰색에
    // 둘 다 어두운 테두리(icon/onAccent). ViewModel이 쓰는 [SnapshotColors.DesignTokens]와 같은 값이다.
    val snapshotColors = SnapshotColors(
        route = colors.map.roadExplored.toArgb(),
        start = colors.accent.glow.toArgb(),
        startStroke = colors.icon.onAccent.toArgb(),
        end = colors.icon.primary.toArgb(),
        endStroke = colors.icon.onAccent.toArgb(),
        resultEndpoint = colors.map.location.toArgb(),
        resultEndpointStroke = colors.text.primary.toArgb(),
        newRoad = colors.map.roadNew.toArgb(),
        todayRoad = colors.map.roadToday.toArgb(),
        newRoadGlow = colors.map.roadNewHalo.toArgb(),
        dongMask = colors.bg.map.toArgb(),
        dongOutline = colors.border.default.toArgb(),
    )
    val renderer = remember(snapshotColors) { CourseSnapshotRendererImpl(context = context, colors = snapshotColors) }

    var sizePx by remember { mutableStateOf(IntSize.Zero) }

    // 그릴 게 없는 요청([SnapshotRequest]를 못 만든 코스)은 **기다릴 것도 없다** — 로딩 모션을
    // 돌리면 영원히 도는 스피너가 된다([RunvealMapPlaceholder] 주석).
    val hasRequest = request != null

    val bitmap by produceState<ImageBitmap?>(initialValue = null, request, sizePx, renderer) {
        value = null
        if (request == null || sizePx.width <= 0 || sizePx.height <= 0) return@produceState
        val file = renderer.cachedFile(request, sizePx.width, sizePx.height)
            ?: renderer.getOrRender(request, sizePx.width, sizePx.height)
        val decoded = file?.let { decodeBitmap(it) }
        // **못 읽었으면 한 번만 다시 굽는다.** 캐시 파일이 그 사이 지워졌을 수 있다 — 예전엔 한
        // 코스의 큰 카드와 목록 썸네일이 서로의 파일을 지워서 이 자리가 그대로 멈췄다
        // (`CourseSnapshotDiskCache.deleteStaleVersions` 주석). 그 뿌리는 고쳤지만, 비슷한 경쟁이
        // 또 나도 화면이 안 멈추게 안전망을 둔다.
        //
        // **한 번뿐이다.** 두 번째도 실패하면 원인이 경쟁이 아니라 그림 자체(스타일·좌표·메모리)라,
        // 더 돌려도 같은 결과에 배터리만 쓴다. 그때는 빈 자리로 남는 게 맞다.
        value = decoded ?: renderer.getOrRender(request, sizePx.width, sizePx.height)?.let { decodeBitmap(it) }
    }

    Box(modifier = modifier.onSizeChanged { sizePx = it }) {
        val currentBitmap = bitmap
        if (currentBitmap != null) {
            Image(
                bitmap = currentBitmap,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            placeholder(hasRequest)
        }
    }
}

/**
 * 캐시가 있으면 그림이 거의 바로 올라온다 — 그때 로딩 모션이 한 프레임 스쳐 지나가면 깜빡임으로
 * 보여서 **이만큼 기다린 뒤에만** 띄운다. 디스크에서 읽어 디코딩하는 데 드는 시간(작은 썸네일은
 * 한 자리 ms)보다 넉넉히 길고, 사람이 "멈췄다"고 느끼기 전에는 뜨는 길이다.
 */
private const val LOADING_INDICATOR_DELAY_MS = 150L

/**
 * 스냅샷이 아직 없는 동안 지도 자리를 채운다.
 *
 * 예전엔 `bg.map` 색만 칠해서, 처음 굽는 동안(캐시를 비운 뒤나 러닝 직후) **까맣게 빈 자리로 보여
 * 고장처럼 읽혔다.** 그래서 공용 로딩 모션([RunvealLoading])을 얹는다 — 시안에 없는 자리라 새 모양을
 * 만들지 않고 저장소가 쓰는 그 모션을 빌렸다.
 *
 * 크기는 자리의 **절반**으로 둔다. 모션 원본이 80x80이라 그대로 두면 72dp 썸네일을 꽉 채우고, 반대로
 * 큰 카드에서는 작아 보인다. 비율은 Lottie가 맞춰 그린다.
 */
@Composable
private fun RunvealMapPlaceholder(willRender: Boolean) {
    // 이 컴포저블은 그림이 없는 동안만 구성에 올라와 있다 — 그림이 오면 같이 사라지므로 이 효과도
    // 자동으로 취소된다.
    //
    // **[willRender]가 false면 모션을 아예 안 켠다.** 그릴 거리가 없는 코스(좌표가 모자라
    // `SnapshotRequest`를 못 만든 경우)는 아무리 기다려도 그림이 안 오는데, 로딩 모션은 스스로
    // 꺼지지 않아 **영원히 도는 스피너**가 된다. 그런 코스는 애초에 저장되지 않게 막는 게 본 대책이고
    // (`CourseDetailViewModel.saveCourse`), 여기선 이미 저장된 것이 화면을 멈춘 것처럼 보이지 않게만 한다.
    var showIndicator by remember { mutableStateOf(false) }
    LaunchedEffect(willRender) {
        if (!willRender) return@LaunchedEffect
        delay(LOADING_INDICATOR_DELAY_MS)
        showIndicator = true
    }

    Box(
        modifier = Modifier.fillMaxSize().background(RunvealTheme.colors.bg.map),
        contentAlignment = Alignment.Center,
    ) {
        if (showIndicator) {
            RunvealLoading(modifier = Modifier.fillMaxSize(fraction = 0.5f))
        }
    }
}

private suspend fun decodeBitmap(file: File): ImageBitmap? = withContext(Dispatchers.IO) {
    BitmapFactory.decodeFile(file.path)?.asImageBitmap()
}
