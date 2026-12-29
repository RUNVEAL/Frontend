package com.sloth.runveal.tabmypage.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sloth.runveal.designsystem.component.input.RunvealToggleSwitch
import com.sloth.runveal.designsystem.component.list.RunvealListItem
import com.sloth.runveal.designsystem.theme.RunvealTheme
import com.sloth.runveal.feature.tabmypage.R
import com.sloth.runveal.tracking.autopause.AutoPauseSettings

/**
 * "자동 일시정지" 켜기/끄기 줄 — 프로토타입(`v2/and-feat/auto-pause`).
 *
 * 값은 [AutoPauseSettings]가 직접 읽고 쓴다. ViewModel을 거치지 않는 이유는 위치 권한 줄과 같다 —
 * 화면 상태가 아니라 **바깥에 있는 값**을 비추는 줄이라, `MyState`에 필드를 늘리면 켜고 끌 때마다
 * ViewModel을 지나가야 하는데 얻는 게 없다. 러닝 중에 끄면 [AutoPauseSettings]를 매 점마다 보는
 * `AutoPauseController`가 그 자리에서 멈춤을 풀어 준다.
 *
 * 줄 전체와 스위치가 같은 동작을 하도록 묶는 모양도 위치 권한 줄과 같다(`RunvealListItem`의
 * trailing으로는 토글을 못 그린다).
 */
@Composable
fun AutoPauseSettingItem(modifier: Modifier = Modifier) {
    val isEnabled by AutoPauseSettings.isEnabledFlow.collectAsStateWithLifecycle()
    val toggle = { AutoPauseSettings.setEnabled(!isEnabled) }

    Box(modifier = modifier.fillMaxWidth()) {
        RunvealListItem(
            title = stringResource(R.string.my_menu_auto_pause),
            description = stringResource(
                if (isEnabled) R.string.my_menu_auto_pause_on else R.string.my_menu_auto_pause_off,
            ),
            onClick = toggle,
        )
        RunvealToggleSwitch(
            checked = isEnabled,
            onCheckedChange = { toggle() },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = RunvealTheme.spacing.space12),
        )
    }
}
