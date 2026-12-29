package com.sloth.runveal.recording

import com.sloth.runveal.data.local.FileStore

/**
 * 녹화 중인 러닝을 파일에 적어 두는 자리 — **프로세스가 죽어도 거기까지는 남기기 위한 것**이다.
 *
 * 이름이 "Snapshot"이 아니라 **Journal**인 건 둘 다에 이유가 있다. 하나는 동작이 스냅샷(한 시점을
 * 통째로 뜨기)이 아니라 **사건을 일어난 순서대로 이어붙이는 일지**라서고, 다른 하나는
 * `com.sloth.runveal.ios.RecordingSnapshot`이 이미 있어서다 — 그쪽은 Swift에 넘기는 현재 상태
 * 값이라 하는 일이 전혀 다른데, 복구를 iOS에 붙이면 두 이름이 한 파일에서 만난다.
 *
 * [TrackRecorder]는 점을 메모리에만 들고 있다가 종료할 때 한 번에 GPX를 쓴다. 그래서 러닝 도중
 * 프로세스가 죽으면(배터리 절전으로 OEM이 앱을 재우는 경우가 대표적이다) 그때까지 뛴 게 통째로
 * 사라졌다 — "화면 끄고 뛰었는데 기록이 없다"는 피드백의 다른 한 축이다.
 *
 * ## raw 점만 적는다
 * filtered는 적지 않고 복구할 때 [TrackFilter]를 다시 돌려 얻는다([RecoveredRecording.toFinished]).
 * 필터는 "직전 유지 점"만 보는 순수 함수라 같은 raw 순서를 넣으면 같은 결과가 나온다 — 두 줄을
 * 따로 적어 두면 쓰는 양이 두 배가 되고, 둘이 어긋날 여지만 생긴다.
 *
 * ## DB가 아니라 파일인 이유
 * `track` row는 녹화가 끝난 뒤에만 들어간다는 게 스키마의 전제다(Track.sq 주석). 녹화 중 상태를
 * DB에 두려면 테이블을 새로 만들어야 하고, 그러면 스키마 버전이 올라 설치된 앱들이 마이그레이션을
 * 타야 한다. 끝나면 버릴 임시 데이터라 파일 한 장으로 충분하다.
 *
 * ## 형식 — 한 줄에 한 사건
 * ```
 * H,<트랙 id>,<시작 시각>
 * L,<위도>,<경도>,<정확도>,<속도>,<시각>
 * P,<일시정지 시각>
 * R,<재개 시각>
 * ```
 * 줄 단위로 이어붙이기만 하는 형식을 쓰는 이유는 **언제 죽을지 모르기 때문**이다. GPX 같은 XML은
 * 닫는 태그가 있어야 읽히므로 중간에 끊기면 파일 전체가 못 쓰게 된다. 여기서는 마지막 줄이
 * 잘려 있어도 그 줄만 버리고 나머지를 그대로 읽는다([loadOrNull]).
 */
object RecordingJournal {
    /** 끝나면 지우는 임시 파일이라 `tracks/`(보관용 GPX)와 섞지 않는다. */
    private const val PATH = "recording/in_progress.csv"

    private val fileStore = FileStore()

    /** 녹화를 시작할 때 — 이전 러닝의 찌꺼기가 남아 있어도 헤더부터 덮어쓴다. */
    fun begin(id: String, startedAtEpochMs: Long) {
        fileStore.write(PATH, "H,$id,$startedAtEpochMs\n")
    }

    /**
     * 점이 들어올 때마다 — 묶음으로 왔으면 한 번에 이어붙인다.
     *
     * **동기로 쓴다.** 5초에 한 번 100바이트쯤이라 비용이 크지 않고, 무엇보다 순서가 뒤집히면
     * 복구할 때 [TrackFilter] 재생 결과가 달라진다. 같은 콜백에서 이미 NotificationManager를
     * 부르고 있어(`updateNotification`) 이 쓰기가 그보다 무겁지도 않다.
     */
    fun appendPoints(points: List<TrackPoint>) {
        if (points.isEmpty()) return
        fileStore.append(
            PATH,
            points.joinToString(separator = "") { point ->
                // 속도를 모르면 **빈 칸**으로 적는다(`L,lat,lon,acc,,time`) — 필드 수가 6으로
                // 유지돼서 옛 줄과 새 줄을 같은 파서가 읽는다.
                //
                // 7번째 필드로 "모름" 플래그를 두는 안도 봤다(옛 코드가 읽어도 점을 안 버리게).
                // **접었다** — 이 저장소는 이미 롤백이 지원되지 않고(SQLDelight 다운그레이드로 앱이
                // 죽는다) 저널 점 몇 개보다 그게 먼저 터진다. 그걸 막자고 포맷을 비틀 값이 없다.
                "L,${point.lat},${point.lon},${point.accuracyMeters},${point.speedMps ?: ""},${point.timeEpochMs}\n"
            },
        )
    }

    /** 일시정지/재개도 적어 둬야 복구한 기록의 경과 시간이 화면에 찍혔던 숫자와 같아진다. */
    fun markPaused(atEpochMs: Long) = fileStore.append(PATH, "P,$atEpochMs\n")

    fun markResumed(atEpochMs: Long) = fileStore.append(PATH, "R,$atEpochMs\n")

    /** 정상 종료로 기록이 저장된 뒤 — **저장이 끝난 다음에** 지운다. 먼저 지우면 저장 중에 죽었을 때
     * 복구할 것이 없어진다. */
    fun clear() = fileStore.delete(PATH)

    fun exists(): Boolean = fileStore.exists(PATH)

    /**
     * 끊긴 러닝을 읽어 온다. 파일이 없거나, 헤더가 깨졌거나, 쓸 점이 없으면 null —
     * 그 경우 호출부는 복구할 게 없는 것으로 보고 파일만 지우면 된다.
     *
     * 읽기 중에 깨진 줄은 **조용히 버린다**. 마지막 줄이 쓰다 말고 끊기는 건 이 파일의 정상적인
     * 상태다(프로세스가 죽은 자리라서 생긴 파일이다).
     */
    fun loadOrNull(): RecoveredRecording? = parse(fileStore.read(PATH) ?: return null)

    /** 파일 내용에서 바로 읽는 쪽 — 파일을 끼지 않고 테스트할 수 있게 떼어 뒀다. 잘린 줄 처리와
     * 일시정지 누적이 이 함수에서 가장 틀리기 쉬운 부분이다. */
    internal fun parse(text: String): RecoveredRecording? {
        val lines = text.lineSequence()
        var id: String? = null
        var startedAtEpochMs = 0L
        val points = mutableListOf<TrackPoint>()
        var pausedDurationMs = 0L
        var pausedAtEpochMs: Long? = null
        var lastEventAtEpochMs = 0L

        for (line in lines) {
            val parts = line.split(',')
            when (parts.firstOrNull()) {
                "H" -> {
                    if (parts.size < 3) continue
                    id = parts[1]
                    startedAtEpochMs = parts[2].toLongOrNull() ?: continue
                    lastEventAtEpochMs = startedAtEpochMs
                }
                "L" -> {
                    if (parts.size < 6) continue
                    val lat = parts[1].toDoubleOrNull() ?: continue
                    val lon = parts[2].toDoubleOrNull() ?: continue
                    val accuracy = parts[3].toFloatOrNull() ?: continue
                    // **`?: continue`가 없다.** 빈 칸이면 null = "속도 모름"이고, 그건 점을 버릴
                    // 이유가 아니다 — 예전엔 여기서 통째로 버려져 복구가 조용히 짧아졌다.
                    //
                    // 거래 하나: speed 필드가 **손상된** 줄도 이제 "모름"으로 읽힌다. 점 손실보다
                    // 속도 손실이 낫다고 보고 고른 것이다.
                    val speed = parts[4].toFloatOrNull()
                    val timeEpochMs = parts[5].toLongOrNull() ?: continue
                    points += TrackPoint(
                        lat = lat,
                        lon = lon,
                        accuracyMeters = accuracy,
                        speedMps = speed,
                        timeEpochMs = timeEpochMs,
                    )
                    lastEventAtEpochMs = timeEpochMs
                }
                "P" -> {
                    val at = parts.getOrNull(1)?.toLongOrNull() ?: continue
                    pausedAtEpochMs = at
                    lastEventAtEpochMs = at
                }
                "R" -> {
                    val at = parts.getOrNull(1)?.toLongOrNull() ?: continue
                    pausedAtEpochMs?.let { pausedDurationMs += at - it }
                    pausedAtEpochMs = null
                    lastEventAtEpochMs = at
                }
            }
        }

        // 일시정지 상태로 끊겼으면 거기서 끝난 것으로 본다 — 멈춰 둔 뒤로 흐른 시간을 경과 시간에
        // 넣으면 "3분 뛰고 두 시간 기록"이 된다.
        pausedAtEpochMs?.let { lastEventAtEpochMs = it }

        if (id == null || startedAtEpochMs <= 0L || points.isEmpty()) return null
        return RecoveredRecording(
            id = id,
            startedAtEpochMs = startedAtEpochMs,
            finishedAtEpochMs = lastEventAtEpochMs,
            pausedDurationMs = pausedDurationMs,
            rawPoints = points,
        )
    }
}

/**
 * 끊긴 러닝에서 읽어낸 것. [finishedAtEpochMs]는 **마지막 사건의 시각**이지 복구를 돌리는 지금이
 * 아니다 — 러닝은 프로세스가 죽은 그때 끝났고, 다음 날 앱을 열었다고 해서 그 사이가 러닝 시간이
 * 되면 안 된다.
 */
data class RecoveredRecording(
    val id: String,
    val startedAtEpochMs: Long,
    val finishedAtEpochMs: Long,
    val pausedDurationMs: Long,
    val rawPoints: List<TrackPoint>,
) {
    /** 화면에 찍혔던 것과 같은 기준의 경과 시간 — 일시정지를 뺀다([TrackRecorder.elapsedMs]와 같다). */
    val elapsedMs: Long get() = (finishedAtEpochMs - startedAtEpochMs - pausedDurationMs).coerceAtLeast(0)


    /**
     * 정상 종료와 **같은 모양**으로 바꾼다 — 그래야 저장·매칭이 분기 없이 같은 경로를 탄다.
     * filtered는 raw를 [TrackFilter]에 다시 통과시켜 얻는다(KDoc 참고).
     */
    fun toFinished(): RecordingState.Finished {
        val filtered = mutableListOf<TrackPoint>()
        val dropCounts = mutableMapOf<DropReason, Int>()
        rawPoints.forEach { point ->
            when (val reason = TrackFilter.evaluate(point, filtered.lastOrNull())) {
                null -> filtered += point
                else -> dropCounts[reason] = (dropCounts[reason] ?: 0) + 1
            }
        }
        return RecordingState.Finished(
            id = id,
            startedAtEpochMs = startedAtEpochMs,
            finishedAtEpochMs = finishedAtEpochMs,
            pausedDurationMs = pausedDurationMs,
            filteredPoints = filtered,
            rawPoints = rawPoints,
            dropCounts = dropCounts,
        )
    }
}
