package com.sloth.runveal.courserecommend.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sloth.runveal.chart.elevationAxisOf
import com.sloth.runveal.courserecommend.contract.ElevationPointUiModel
import com.sloth.runveal.designsystem.theme.RunvealTheme
import kotlin.math.roundToInt

private val CHART_HEIGHT = 80.dp
/** 라벨 칸 최소 폭 — 숫자가 길어지면 이보다 넓어진다. */
private val LEGEND_MIN_WIDTH = 30.dp

/**
 * 고도 프로필 그래프. 디자인시스템엔 이 차트 전용 컴포넌트가 없어 `RouteDto.elevationProfile`
 * 좌표로 여기서 직접 그린다.
 *
 * X축은 0~코스 전체 거리를 **그래프 너비에 맞춰** 눕힌다(가로 스크롤·라벨·눈금 없음). Y축은
 * [elevationAxisOf]가 정한 하한·상한을 쓰고 라벨은 그 셋(최저·중간·최고)이다 — 양 플랫폼이
 * 같은 숫자를 내야 해서 계산만 공용 모듈에 뒀다.
 *
 * 그릴 게 없으면(점이 둘 미만) **영역을 통째로 숨긴다** — 빈 축만 남으면 데이터가 있는 것처럼 보인다.
 */
@Composable
fun ElevationChart(points: List<ElevationPointUiModel>, modifier: Modifier = Modifier) {
    if (points.size < 2) return
    // 공용 함수는 **원시 최저·최고**를 받는다(고도 점 모델이 플랫폼마다 달라서) — 여기서 뽑아 넘긴다.
    val axis = elevationAxisOf(
        minElevationM = points.minOf { it.elevationM },
        maxElevationM = points.maxOf { it.elevationM },
    )

    val colors = RunvealTheme.colors
    val maxDistance = points.last().cumulativeDistanceM.coerceAtLeast(1.0)

    Row(
        modifier = modifier.fillMaxWidth().height(CHART_HEIGHT),
        horizontalArrangement = Arrangement.spacedBy(RunvealTheme.spacing.space8),
    ) {
        Column(
            // 라벨 칸은 **내용에 맞춰 늘어난다** — 스냅하면 자릿수가 늘 수 있고(98 → 100), 산악
            // 코스는 네 자리(국내 최고 약 1950m)까지 간다. 고정 폭이면 그런 숫자가 잘린다.
            modifier = Modifier.widthIn(min = LEGEND_MIN_WIDTH).fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // 위에서 아래로 — 최고, 가운데, 최저. 가운데는 늘 5의 배수라 정수로 적어도 안 깎인다.
            listOf(axis.maxM, axis.midM, axis.minM).forEach { label ->
                Text(
                    "${label.roundToInt()}m",
                    style = RunvealTheme.typography.unitS,
                    color = colors.text.tertiary,
                )
            }
        }
        Canvas(modifier = Modifier.weight(1f).fillMaxHeight()) {
            // 축 범위로 눕힌다 — 데이터 최저·최고가 아니라 스냅된 경계라, 평지도 과장되지 않는다.
            val elevationRange = (axis.maxM - axis.minM).coerceAtLeast(1.0)
            fun offsetFor(point: ElevationPointUiModel): Offset {
                val x = (point.cumulativeDistanceM / maxDistance).toFloat() * size.width
                val y = size.height - ((point.elevationM - axis.minM) / elevationRange).toFloat() * size.height
                return Offset(x, y)
            }

            val linePath = Path().apply {
                points.forEachIndexed { index, point ->
                    val offset = offsetFor(point)
                    if (index == 0) moveTo(offset.x, offset.y) else lineTo(offset.x, offset.y)
                }
            }
            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(fillPath, brush = Brush.verticalGradient(listOf(colors.accent.default.copy(alpha = 0.3f), colors.accent.default.copy(alpha = 0f))))
            drawPath(linePath, color = colors.accent.default, style = Stroke(width = 2.dp.toPx()))
        }
    }
}

@Preview
@Composable
private fun ElevationChartPreview() {
    RunvealTheme {
        ElevationChart(
            points = listOf(
                ElevationPointUiModel(0.0, 20.0),
                ElevationPointUiModel(500.0, 45.0),
                ElevationPointUiModel(1200.0, 30.0),
                ElevationPointUiModel(2000.0, 60.0),
                ElevationPointUiModel(2870.0, 25.0),
            ),
        )
    }
}
