package com.sloth.runveal.devicestate

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * 배터리 사용량 최적화 설정 목록을 연다 — 러닝 중 프로세스가 절전으로 죽는 걸 사용자가 직접
 * 막을 수 있는 자리다.
 *
 * ## 권한을 쓰지 않는다
 * `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`를 선언하면 "한 번 탭으로 해제" 다이얼로그를 띄울 수
 * 있지만, Play가 제한하는 권한이라 사용 사유를 따로 소명해야 한다. 여기서 여는 설정 목록은
 * 권한이 필요 없고, 어차피 **삼성 "앱 절전"·샤오미 자동시작처럼 딥링크가 없는 OEM 설정**은
 * 어느 쪽으로도 못 열어서 설명이 필요하다 — 그 설명을 할 자리를 통일했다.
 *
 * 설정 화면이 없는 기기(제조사가 걷어낸 경우)에서는 앱 상세 설정으로 떨어진다. 그쪽에도 보통
 * "배터리" 항목이 있다.
 */
fun Context.openBatteryOptimizationSettings() {
    try {
        startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.fromParts("package", packageName, null),
            ),
        )
    }
}
