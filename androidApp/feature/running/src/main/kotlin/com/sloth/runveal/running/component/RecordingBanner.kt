package com.sloth.runveal.running.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.sloth.runveal.designsystem.RunvealIcons
import com.sloth.runveal.designsystem.component.map.RunvealNavigationBanner
import com.sloth.runveal.feature.running.R
import com.sloth.runveal.guide.CourseGuidance
import com.sloth.runveal.guide.CourseTurnKind
import com.sloth.runveal.running.contract.RecordingPhase

/**
 * 러닝 화면 상단에 띄울 배너 한 종류.
 *
 * **동시에 하나만 뜬다**(설계서 C0-1 11번). 예전에는 일시정지·GPS 약함이 각자 `if`로 그려져
 * **세로로 쌓이는** 구조였는데, `phase`가 우연히 배타라 겹치지 않았을 뿐이다. 길안내·이탈·도착이
 * 붙으면서 그대로 두면 다섯 개가 쌓인다 — 그래서 **고르는 자리를 [resolveRecordingBanner] 한
 * 곳으로** 모았다. 우선순위는 거기에만 적힌다.
 */
internal sealed interface RecordingBanner {
    data object Paused : RecordingBanner
    data object WeakGps : RecordingBanner
    data object OffCourse : RecordingBanner
    data object DestinationReached : RecordingBanner
    data class Guidance(val guidance: CourseGuidance) : RecordingBanner
}

/**
 * 지금 띄울 배너 하나를 고른다 — **우선순위가 적힌 유일한 자리다.**
 *
 * ```
 * 일시정지 > GPS 약함 > 코스 이탈 > 목적지 도착 > 방향 안내 · 도착 예정
 * ```
 * 높은 배너가 사라지면 그 아래 조건이 그대로 올라온다(설계서 11번). 러닝 시작 전·종료 후에는
 * 아무것도 띄우지 않는다.
 *
 * **길안내·이탈·도착은 코스를 켜고 달릴 때만** 들어온다 — 자유 러닝에서는 호출부가 셋 다
 * 비워서 넘기므로 GPS 약함·일시정지만 남는다(설계서 "적용 범위").
 */
internal fun resolveRecordingBanner(
    phase: RecordingPhase,
    isGpsWeak: Boolean,
    isOffCourse: Boolean,
    hasReachedDestination: Boolean,
    guidance: CourseGuidance?,
): RecordingBanner? = when {
    phase == RecordingPhase.IDLE -> null
    phase == RecordingPhase.PAUSED -> RecordingBanner.Paused
    // 일시정지 중에는 어차피 기록을 안 하므로 GPS 약함을 띄우지 않는다 — 위 분기에서 이미 걸러진다.
    isGpsWeak -> RecordingBanner.WeakGps
    isOffCourse -> RecordingBanner.OffCourse
    hasReachedDestination -> RecordingBanner.DestinationReached
    guidance != null -> RecordingBanner.Guidance(guidance)
    else -> null
}

/** [banner]가 있으면 그린다. 호출부는 이 한 번만 그린다 — 쌓이지 않는다. */
@Composable
internal fun RecordingBannerSlot(banner: RecordingBanner?) {
    when (banner) {
        null -> Unit
        RecordingBanner.Paused -> RunvealNavigationBanner(
            icon = RunvealIcons.Pause,
            instruction = stringResource(R.string.recording_paused_banner_title),
            description = stringResource(R.string.recording_paused_banner_description),
        )
        RecordingBanner.WeakGps -> RunvealNavigationBanner(
            icon = RunvealIcons.Alert,
            instruction = stringResource(R.string.recording_weak_gps_banner_title),
            description = stringResource(R.string.recording_weak_gps_banner_description),
        )
        RecordingBanner.OffCourse -> RunvealNavigationBanner(
            icon = RunvealIcons.Alert,
            instruction = stringResource(R.string.recording_off_course_banner_title),
            description = stringResource(R.string.recording_off_course_banner_description),
        )
        RecordingBanner.DestinationReached -> RunvealNavigationBanner(
            icon = RunvealIcons.Check,
            instruction = stringResource(R.string.recording_destination_banner_title),
            description = stringResource(R.string.recording_destination_banner_description),
        )
        is RecordingBanner.Guidance -> RunvealNavigationBanner(
            icon = banner.guidance.kind.icon(),
            instruction = banner.guidance.instruction(),
            // "{도로명} 방면"은 2차다 — `CourseGuidance.roadName`이 1차에서는 항상 null이라
            // 보조 문구가 비어 있다. 배선이 붙으면 여기서 그 값을 쓰면 된다.
            description = banner.guidance.roadName?.let { stringResource(R.string.recording_guide_toward, it) },
        )
    }
}

/**
 * ⚠ **유턴 아이콘이 없어서 좌회전 아이콘을 임시로 쓴다.**
 *
 * `design/icons`에 `turn-left`·`turn-right`·`pin`·`alert`·`pause`·`check`는 있는데 **`u-turn`만
 * 없다.** 그래서 유턴 안내가 **방향을 잘못 가리킨다** — 화살표가 왼쪽을 향한다. 아이콘이 오면
 * **이 분기부터 고쳐라.** iOS도 같은 임시 처리를 하고 있다.
 *
 * 아이콘을 받으면 `design/icons/`에 넣기 전에 `<g clip-path>`를 벗기고 viewBox가 24x24인지
 * 확인해라 — 그 폴더는 생성기가 스캔해서 **규칙을 어긴 svg를 두기만 해도 빌드가 깨진다**.
 */
@Composable
private fun CourseTurnKind.icon() = when (this) {
    CourseTurnKind.LEFT -> RunvealIcons.TurnLeft
    CourseTurnKind.RIGHT -> RunvealIcons.TurnRight
    CourseTurnKind.U_TURN -> RunvealIcons.TurnLeft
    CourseTurnKind.ARRIVAL -> RunvealIcons.Pin
}

/**
 * `{거리}m 앞 {방향}` 또는 `잠시 후 {방향}`.
 *
 * 거리 반올림과 "잠시 후" 전환은 **여기서 정하지 않는다** — `CourseGuideEngine`이 이미 끝낸
 * 값이다([CourseGuidance.distanceMeters]가 null이면 "잠시 후"). 양쪽 플랫폼이 같은 화면을 내야
 * 해서 그 판정이 공용에 있다.
 */
@Composable
private fun CourseGuidance.instruction(): String {
    val meters = distanceMeters
    return when (kind) {
        CourseTurnKind.LEFT -> if (meters == null) {
            stringResource(R.string.recording_guide_left_imminent)
        } else {
            stringResource(R.string.recording_guide_left_distance, meters)
        }
        CourseTurnKind.RIGHT -> if (meters == null) {
            stringResource(R.string.recording_guide_right_imminent)
        } else {
            stringResource(R.string.recording_guide_right_distance, meters)
        }
        CourseTurnKind.U_TURN -> if (meters == null) {
            stringResource(R.string.recording_guide_uturn_imminent)
        } else {
            stringResource(R.string.recording_guide_uturn_distance, meters)
        }
        CourseTurnKind.ARRIVAL -> if (meters == null) {
            stringResource(R.string.recording_guide_arrival_imminent)
        } else {
            stringResource(R.string.recording_guide_arrival_distance, meters)
        }
    }
}
