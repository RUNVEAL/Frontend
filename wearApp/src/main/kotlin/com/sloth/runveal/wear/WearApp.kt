package com.sloth.runveal.wear

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import androidx.wear.tooling.preview.devices.WearDevices

/**
 * 골격 화면.
 *
 * **폰 화면과 구조가 다르다** — Wear Compose의 [AppScaffold]/[ScreenScaffold]가 둥근 화면의
 * 가장자리 여백과 [TimeText](화면 맨 위 시계)를 맡는다. 폰의 `Scaffold`와는 다른 타입이고,
 * `core:designsystem`의 컴포넌트는 여기서 쓸 수 없다.
 *
 * 좌우 여백 16dp(폰의 `marginScreen`)도 그대로 가져오면 안 된다 — 둥근 화면은 모서리로 갈수록
 * 쓸 수 있는 폭이 좁아져서, 보통 화면 폭의 비율로 잡는다. 디자인이 나오면 그때 정한다.
 */
@Composable
fun WearApp() {
    MaterialTheme {
        AppScaffold {
            ScreenScaffold(timeText = { TimeText() }) { contentPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(contentPadding)
                        .padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = stringResource(R.string.wear_placeholder_title),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.wear_placeholder_body),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** 둥근·네모 두 모양을 같이 본다 — 둥근 화면에서 글자가 잘리는지는 네모로는 안 보인다. */
@Preview(device = WearDevices.SMALL_ROUND, showSystemUi = true)
@Preview(device = WearDevices.LARGE_ROUND, showSystemUi = true)
@Composable
private fun WearAppPreview() = WearApp()
