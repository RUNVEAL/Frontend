package com.sloth.runveal.running.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sloth.runveal.designsystem.RunvealIcons
import com.sloth.runveal.designsystem.component.map.RunvealNavigationBanner
import com.sloth.runveal.feature.running.R
import com.sloth.runveal.recording.autopause.AutoPauseController

/**
 * 일시정지 배너 — **수동으로 멈춘 것과 자동으로 멈춘 것을 가려 그린다**(프로토타입
 * `v2/and-feat/auto-pause`).
 *
 * 자동 일시정지에 표시가 없으면 사용자는 시간이 멈춘 걸 고장으로 본다. 그래서 문구를 따로 두고,
 * "다시 뛰면 이어진다"까지 같이 알린다 — 자동으로 멈춘 러닝은 버튼을 누를 필요가 없다는 게
 * 수동과 가장 다른 점이다.
 *
 * 자동인지 여부는 [AutoPauseController]에서 직접 구독한다 — 프로토타입이라 `RecordingState`에
 * 필드를 늘리고 ViewModel에 수집기를 붙이는 대신 이 파일 안에서 끝낸다.
 *
 * 호출부는 일시정지 상태일 때만 이 컴포저블을 그린다([com.sloth.runveal.running.RecordingScreen]).
 */
@Composable
fun RecordingPausedBanner(modifier: Modifier = Modifier) {
    val isAutoPaused by AutoPauseController.isAutoPaused.collectAsStateWithLifecycle()

    RunvealNavigationBanner(
        icon = RunvealIcons.Pause,
        instruction = stringResource(
            if (isAutoPaused) R.string.recording_auto_paused_banner_title else R.string.recording_paused_banner_title,
        ),
        description = stringResource(
            if (isAutoPaused) {
                R.string.recording_auto_paused_banner_description
            } else {
                R.string.recording_paused_banner_description
            },
        ),
        modifier = modifier,
    )
}
