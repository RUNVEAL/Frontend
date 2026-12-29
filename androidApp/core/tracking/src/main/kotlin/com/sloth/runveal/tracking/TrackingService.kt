package com.sloth.runveal.tracking

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import androidx.core.content.ContextCompat
import com.sloth.runveal.core.map.DongAssetRepository
import com.sloth.runveal.core.map.LiveRoadClassifier
import com.sloth.runveal.core.map.RoadSegmentIndexImporter
import com.sloth.runveal.core.tracking.R
import com.sloth.runveal.data.local.RunvealDatabaseProvider
import com.sloth.runveal.data.local.FileStore
import com.sloth.runveal.data.local.TrackLocalStore
import com.sloth.runveal.data.local.TrackStoreVersion
import com.sloth.runveal.map.GeoMath
import com.sloth.runveal.map.LatLon
import com.sloth.runveal.dong.DongCoverageCalculator
import com.sloth.runveal.match.ChunkedMatcher
import com.sloth.runveal.match.LocalRoadSnapper
import com.sloth.runveal.match.MatchedPathFilter
import com.sloth.runveal.match.ServerRoadMatcher
import com.sloth.runveal.network.match.MatchPurpose
import com.sloth.runveal.network.meta.MetaApi
import com.sloth.runveal.network.meta.MetaHolder
import com.sloth.runveal.recording.RecordingRecoveryHolder
import com.sloth.runveal.recording.RecordingSavePolicy
import com.sloth.runveal.recording.RecordingJournal
import com.sloth.runveal.recording.RecordingState
import com.sloth.runveal.recording.RecoveredRunNotice
import com.sloth.runveal.recording.TrackPoint
import com.sloth.runveal.recording.TrackRecorder
import com.sloth.runveal.result.DongRateChange
import com.sloth.runveal.result.DongRateChanges
import com.sloth.runveal.result.LiveMatchHolder
import com.sloth.runveal.result.LiveNewRoadHolder
import com.sloth.runveal.analytics.RunvealAnalyticsLogger
import com.sloth.runveal.result.TrackResult
import com.sloth.runveal.result.TrackResultHolder
import com.sloth.runveal.recording.autopause.AutoPauseController
import com.sloth.runveal.tracking.autopause.AutoPauseSettings
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TAG = "TrackingService"
private const val MATCH_STATE_FAILED = "FAILED"

/** 러닝 중 도로 매칭 재요청 간격 — `/meta`의 분당 30회 제한(§5.6)에 여유 있게 걸리고, §3.6.1의
 * "10초 간격으로 줄인 것" 전처리 단위와도 맞춘다. */
/**
 * 러닝 중 선을 다시 까는 주기 — **GPS 수신 간격과 같은 5초**다.
 *
 * 서버 매칭이던 시절엔 10초였다(호출 비용 때문에 띄워 놨다). 지금은 로컬이고 [LocalRoadSnapper]가
 * **새 점만** 처리하므로 자주 돈다고 일이 늘지 않는다 — 총 작업량은 점 수로 고정이다. 그래서 GPS가
 * 들어오는 주기에 맞췄다. 더 짧게 잡아 봐야 새 점이 없어 헛돈다.
 */
private val LIVE_SNAP_INTERVAL_MS = TimeUnit.SECONDS.toMillis(5)

/**
 * 도로에 연속 이만큼 못 붙으면 "이 구 인덱스가 없나" 의심하고 적재를 한 번 확인한다.
 * 구 경계를 넘어 달린 경우를 **수요 기반으로** 잡는다 — 평소엔 좌표→구 판정을 아예 안 돌린다.
 */
private const val UNSNAPPED_STREAK_BEFORE_IMPORT = 3

/** 인덱스 적재를 다시 확인하기까지 최소 간격 — 서버에 그 구 파일이 아예 없을 때 매 틱 확인하지 않게. */
private val INDEX_RECHECK_INTERVAL_MS = TimeUnit.SECONDS.toMillis(30)

/**
 * 위치 수신 Foreground Service — `docs/running/recording-lifecycle.md` §3/§4.1/§5. 화면이 꺼져도
 * 기록이 끊기지 않게 알림을 띄워 둔다. 위치 권한은 이미 승인됐다고 전제한다(`core:permission`의
 * 흐름을 먼저 거친다) — 이 서비스는 권한을 직접 요청하지 않는다.
 *
 * GPS 요청 간격은 **5초**(문서 원안의 1초에서 조정 — 배터리/데이터량 고려). [TrackFilter]의 정확도/
 * 속도/거리 기준은 별개라 바뀌지 않는다.
 *
 * 녹화 중엔 [LIVE_SNAP_INTERVAL_MS]마다 **로컬로** 선을 깔아 [LiveMatchHolder]를 갈아 끼운다
 * ([LocalRoadSnapper]). 러닝 종료 시 최종 매칭([matchAndRecord])만 서버를 탄다.
 *
 * **예전엔 10초마다 `/match`(LIVE)에 누적 점 전부를 다시 보냈다.** 30분 러닝에 180회·32,580점이고
 * 업로드가 길이의 제곱으로 늘었다 — 서버가 같은 구간을 매번 처음부터 다시 매칭했다. 2026-12-26에
 * 로컬로 옮겨 **러닝 중 동적 매칭이 0회**가 됐다(`docs/2026-12-26/러닝중-도로매칭-로컬화-검토.md`).
 *
 * ## 기록을 잃지 않기 위한 두 가지
 * 포그라운드 서비스도 OEM 절전(삼성 "앱 절전" 등)이 프로세스째 재우면 같이 죽는다. 그래서
 *  - 녹화 중엔 점을 [RecordingJournal]에 같이 적어 두고, 다음 실행에서 [recoverInterruptedRun]이
 *    끊긴 지점까지 저장한다.
 *  - 종료 버튼 뒤의 저장·매칭이 **끝날 때까지 포그라운드를 유지한다**([finishService] 호출 자리).
 *    여기서 먼저 내려가면 다 뛴 러닝이 저장되기 전에 죽을 수 있다.
 */
class TrackingService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var fileStore: FileStore? = null
    private var trackLocalStore: TrackLocalStore? = null
    private var liveMatchJob: Job? = null
    private var indexImportJob: Job? = null

    /** 이번 러닝에서 적재를 이미 요청한 구 — 같은 구를 두 번 받지 않는다. */
    private val requestedSigunguCodes = mutableSetOf<String>()
    private var lastIndexCheckMs = 0L

    /** 인덱스가 도착했으니 처음부터 다시 깔아야 한다 — **스냅 루프가** 처리한다(아래 주석). */
    @Volatile
    private var needsResnap = false

    /** 번들 에셋이라 네트워크가 없어도 읽힌다. 252개 폴리곤이라 한 번만 읽어 둔다. */
    private val sigunguBoundaries by lazy { DongAssetRepository(this).loadSigunguBoundaries() }

    /** 정확도를 모르는 점이 몇 개였는지 — 러닝 끝에 **0이 아닐 때만** 한 줄 찍는다(아래 [finishService]).
     * 이 경로가 실제로 얼마나 밟히는지 아무도 모른다. 흔하면 점이 대량으로 버려지는 거라 보여야 한다. */
    private var invalidAccuracyPoints = 0
    private var totalReceivedPoints = 0
    private var wakeLock: PowerManager.WakeLock? = null

    /** 종료 처리가 이미 시작됐는지. 알림의 "종료"와 화면의 "종료하기"가 거의 동시에 눌리면
     * ACTION_STOP이 두 번 들어오는데, 두 번째가 저장이 끝나기 전에 스냅샷을 지우고 서비스를
     * 내려 버린다. */
    private var isFinishing = false

    private val locationCallback = object : LocationCallback() {
        /** 한 번에 점이 **여러 개** 올 수 있다 — 화면이 꺼진 동안 OS가 모아서 한꺼번에 주는 경우다.
         * `lastLocation` 하나만 읽으면 그 사이 좌표가 전부 버려져서 경로가 직선으로 이어진다.
         * `locations`는 오래된 것부터 정렬돼 있어, 그대로 넣으면 [com.sloth.runveal.recording.TrackFilter]의
         * "직전 유지 점" 비교도 시간 순으로 맞는다. */
        override fun onLocationResult(result: LocationResult) {
            if (result.locations.isEmpty()) return
            // 녹화 중이 아니면 [TrackRecorder]가 어차피 버리는 점이다. 여기서 같이 걸러 내야
            // 스냅샷에도 안 들어간다 — 한쪽에만 들어가면 복구한 기록이 원래 기록과 달라진다.
            //
            // **자동 일시정지 중에는 예외로 점을 계속 받는다**([AutoPauseController]) — "다시 뛴다"를
            // GPS로 알아야 재개할 수 있다. 그 점은 판정에만 쓰고 기록·저널에는 넣지 않는다.
            val isRecording = TrackRecorder.state.value is RecordingState.Recording
            if (!isRecording && !AutoPauseController.isAutoPaused.value) return
            // **"모른다"를 "0이다"로 적지 않는다.** `Location.getSpeed()`/`getAccuracy()`는
            // `has...()`가 false여도 **0.0을 돌려준다** — 예전엔 그대로 기록해서 "속도 0 = 멈춤",
            // "정확도 0m = 완벽한 점"이 됐다. 하필 속도를 못 재는 때가 GPS가 나쁠 때라, 측위가
            // 나빠질 때마다 멈추고 그 나쁜 점이 필터도 통과하는 상태였다(2026-12-28).
            //
            // 속도는 `null`(타입으로 구분), 정확도는 임계보다 큰 값으로 넣는다 — 왜 다르게
            // 다루는지는 [TrackPoint.speedMps]/[TrackPoint.accuracyMeters] KDoc에 있다.
            // **iOS도 결과가 같은 값이 되게 맞춰 뒀다**(그쪽은 음수가 "모름"이라 부호로 가른다).
            var unknownAccuracyCount = 0
            val points = result.locations.map { location ->
                val hasAccuracy = location.hasAccuracy()
                if (!hasAccuracy) unknownAccuracyCount++
                TrackPoint(
                    lat = location.latitude,
                    lon = location.longitude,
                    accuracyMeters = if (hasAccuracy) location.accuracy else TrackPoint.ACCURACY_UNKNOWN,
                    speedMps = if (location.hasSpeed()) location.speed else null,
                    timeEpochMs = location.time,
                )
            }
            invalidAccuracyPoints += unknownAccuracyCount
            totalReceivedPoints += points.size
            if (isRecording) {
                points.forEach { TrackRecorder.addRawPoint(it) }
                // 메모리와 파일 둘 다에 넣는다 — 파일은 프로세스가 죽었을 때만 읽힌다.
                RecordingJournal.appendPoints(points)
                updateNotification()
            }
            // 기록에 넣은 **뒤에** 판정한다 — 묶음으로 온 점은 이번 묶음까지 기록에 들어가고 다음
            // 묶음부터 멈춘 것으로 본다(제자리 점은 TrackFilter의 3m 기준에서 대부분 버려진다).
            points.forEach { AutoPauseController.onRawPoint(it) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        fileStore = FileStore()
        trackLocalStore = TrackLocalStore(RunvealDatabaseProvider.database, fileStore!!)
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // intent가 null이면 OS가 START_STICKY로 되살린 것이다(프로세스가 죽은 뒤). 그때 기록을
        // 다시 시작하면 안 된다 — 사용자가 시작하지도 않은 러닝이 부활하고, 죽은 원인이 그대로면
        // 되살아나자마자 또 죽어 앱을 켤 때마다 꺼지는 상태가 된다.
        if (intent == null) {
            android.util.Log.w(TAG, "시스템이 되살린 서비스 — 기록을 다시 시작하지 않고 끝낸다")
            stopSelf()
            return START_NOT_STICKY
        }

        when (intent.action) {
            ACTION_STOP -> stopTracking(saveRecord = intent.getBooleanExtra(EXTRA_SAVE_RECORD, true))
            ACTION_PAUSE -> pauseTracking()
            ACTION_RESUME -> resumeTracking()
            ACTION_RECOVER -> recoverInterruptedRun()
            else -> startTracking()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        fusedLocationClient.removeLocationUpdates(locationCallback)
        liveMatchJob?.cancel()
        releaseWakeLock() // stopTracking()을 안 거치고 서비스가 내려가는 경로의 백스톱.
        super.onDestroy()
    }

    @SuppressLint("MissingPermission") // 바로 아래에서 직접 확인한다.
    private fun startTracking() {
        if (TrackRecorder.state.value is RecordingState.Recording) return // 이미 기록 중이면 무시.

        // 호출부(HomeScreen.withLocationReady)가 먼저 받아 두지만, 여기서 한 번 더 본다 — 권한
        // 없이 들어오면 requestLocationUpdates()가 SecurityException을 던지고 그대로 앱이 죽는다.
        // 기록을 못 시작하는 건 참을 수 있어도 죽는 건 안 된다. 권한이 러닝 도중 회수되는 경우도
        // 있어서(설정에서 끄기) 호출부 보장만 믿을 수 없다.
        if (!hasLocationPermission()) {
            android.util.Log.w(TAG, "위치 권한이 없어 기록을 시작하지 않는다")
            stopSelf()
            return
        }

        TrackResultHolder.clear() // 이전 결과가 남아 있으면 새 결과 화면이 잠깐 옛 값을 보여준다.
        LiveMatchHolder.clear() // 지난 러닝의 매칭 선이 새 러닝 시작 직후 잠깐 겹쳐 보이지 않게.
        LiveNewRoadHolder.clear() // 같은 이유 — 새 러닝은 "새로 탐험한 길 0.00km"부터 시작해야 한다.
        val id = UUID.randomUUID().toString()
        val startedAtEpochMs = System.currentTimeMillis()
        TrackRecorder.start(id = id, startedAtEpochMs = startedAtEpochMs)
        // 첫 점이 들어오기 전에 헤더를 적어 둔다 — 시작 직후 죽어도 "러닝이 있었다"는 건 남는다
        // (점이 없으면 복구가 그냥 버린다).
        RecordingJournal.begin(id = id, startedAtEpochMs = startedAtEpochMs)
        // 공용 판정기에 **이 플랫폼의 설정 저장소**를 꽂는다 — 안 꽂으면 "항상 켜짐"으로 돌아
        // 사용자의 토글이 안 먹는다([com.sloth.runveal.recording.autopause.AutoPauseSettingsSource]).
        AutoPauseController.settings = AutoPauseSettings
        AutoPauseController.start(startedAtEpochMs)
        startForegroundWith(
            buildNotification(
                title = getString(R.string.tracking_notification_title),
                text = getString(R.string.tracking_notification_text_format, "00:00", "0.0km"),
                withStopAction = true,
            ),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
        )
        acquireWakeLock()
        requestLocationUpdates()
        startLiveSnapLoop()
    }

    /**
     * 녹화 중 주기적으로 GPS 점을 **로컬 도로 인덱스에 붙여** [LiveMatchHolder]에 publish한다 —
     * 예전의 `/match`(LIVE) 호출을 대신한다. 일시정지 중엔 새 점이 없어 건너뛴다.
     *
     * **스냅퍼를 이 코루틴 안에서만 건드린다.** [ensureRoadIndex]가 띄우는 적재 작업은 끝나도
     * 스냅퍼를 직접 만지지 않고 [needsResnap] 깃발만 올린다 — 두 코루틴이 같은 상태를 동시에
     * 고치면 선이 뒤섞인다.
     *
     * 네트워크를 안 타므로 **실패할 자리가 없다.** 지하·산길·서버 다운에서도 선이 끊기지 않는다
     * (예전엔 `/match`가 실패하면 로그만 남기고 선이 그대로 멈췄다).
     */
    private fun startLiveSnapLoop() {
        liveMatchJob?.cancel()
        requestedSigunguCodes.clear()
        lastIndexCheckMs = 0L
        needsResnap = false
        liveMatchJob = serviceScope.launch {
            val snapper = LocalRoadSnapper(LocalRoadSnapper.DatabaseRoads(RunvealDatabaseProvider.database))
            while (true) {
                delay(LIVE_SNAP_INTERVAL_MS)
                if (TrackRecorder.state.value !is RecordingState.Recording) continue
                val points = TrackRecorder.currentFilteredPoints().map { LatLon(lat = it.lat, lon = it.lon) }
                if (points.size < 2) continue
                ensureRoadIndex(points.last(), snapper)
                val paths = if (needsResnap) {
                    needsResnap = false
                    snapper.snapAll(points)
                } else {
                    snapper.snap(points)
                }
                LiveMatchHolder.publish(paths)
            }
        }
    }

    /**
     * 이 자리의 구 도로 인덱스가 없으면 **러닝 중에** 받아 둔다 — 스냅할 대상이 없으면 폴백이 GPS
     * 원본선이고, 그게 **건물 위에 선이 그려지는** 바로 그 문제다(2026-12-26 사용자 지적).
     *
     * 예전엔 러닝이 **끝난 뒤** `/match` 응답의 `sigunguCodes`로 받았다 — 닭과 달걀이었다. 좌표에서
     * 구 코드를 로컬로 알 수 있으므로(번들 `korea_sigungu.geojson`, `adm_cd2`가 5자리 구 코드)
     * 서버 응답을 기다릴 이유가 없다.
     *
     * **러닝 시작을 막지 않는다** — 따로 띄워 두고 끝나면 [needsResnap]만 올린다. 그래야 받기 전
     * 구간이 영영 원본 선으로 남지 않는다(다시 까는 건 점 수백 개라 한 번이면 끝난다).
     *
     * **평소엔 좌표→구 판정을 아예 안 돌린다.** 스냅이 잘 되고 있으면 인덱스가 있다는 뜻이다.
     * 연속 실패할 때만 확인하므로 구 경계를 넘어 달린 경우도 같은 길로 잡힌다.
     */
    private fun ensureRoadIndex(point: LatLon, snapper: LocalRoadSnapper) {
        if (snapper.hasSnapped && snapper.unsnappedStreak < UNSNAPPED_STREAK_BEFORE_IMPORT) return
        if (indexImportJob?.isActive == true) return
        val now = System.currentTimeMillis()
        if (now - lastIndexCheckMs < INDEX_RECHECK_INTERVAL_MS) return
        lastIndexCheckMs = now
        val store = trackLocalStore ?: return
        val sigunguCode = DongCoverageCalculator.findDong(sigunguBoundaries, point) ?: return
        if (!requestedSigunguCodes.add(sigunguCode)) return
        indexImportJob = serviceScope.launch {
            val imported = RoadSegmentIndexImporter(this@TrackingService, store.database)
                .importIfNeeded(listOf(sigunguCode))
            // 실패하면(오프라인이고 캐시도 없음) 다음 확인 때 다시 시도한다 — 그동안은 원본 선이다.
            if (imported) needsResnap = true else requestedSigunguCodes.remove(sigunguCode)
        }
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun requestLocationUpdates() {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, TimeUnit.SECONDS.toMillis(5))
            .setMinUpdateIntervalMillis(TimeUnit.SECONDS.toMillis(5))
            .build()
        fusedLocationClient.requestLocationUpdates(request, locationCallback, mainLooper)
    }

    /**
     * 화면이 꺼진 동안에도 위치 콜백과 실시간 매칭이 돌게 CPU를 깨워 둔다.
     *
     * 포그라운드 서비스만으로는 모자라다 — 서비스가 죽지 않는 것과 CPU가 깨어 있는 건 다른 얘기다.
     * 화면이 꺼지면 AP가 측위 사이사이 suspend되고, FLP 콜백은 oneway 바인더로 와서 wakelock을 앱에
     * 넘겨주지 않는다. 그래서 점이 몰려 오거나 아예 밀리고, [startLiveMatchLoop]의 `delay(10초)`도
     * 제때 깨지 않는다 — "화면 끄고 뛰면 좌표를 못 받는다"는 피드백의 원인이다.
     *
     * 참조 카운트를 끄고(acquire/release가 몇 번 겹쳐도 같은 결과) 타임아웃 없이 잡는다 — 러닝 길이에
     * 상한을 두지 않기 위해서다. 새는 걱정은 없다: 프로세스가 죽으면 OS가 알아서 풀어 주고, 러닝을
     * 멈추는 모든 경로([stopTracking]·[pauseTracking]·[onDestroy])에서 놓는다.
     */
    @SuppressLint("WakelockTimeout") // 위 KDoc — 러닝이 얼마나 길지 모른다.
    private fun acquireWakeLock() {
        val lock = wakeLock ?: getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)
            .apply { setReferenceCounted(false) }
            .also { wakeLock = it }
        if (!lock.isHeld) lock.acquire()
    }

    /** 일시정지에서도 놓는다 — 받을 점도, 보낼 매칭도 없는 동안 CPU를 붙잡아 둘 이유가 없다. */
    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
    }

    /** [saveRecord]가 false면 100m/1분을 못 채운 러닝이라 GPX·track row를 아예 만들지 않고 버린다
     * (판단은 호출부 — `RecordingViewModel`이 [com.sloth.runveal.recording.RecordingSavePolicy]로 한다).
     * 그때는 [TrackResultHolder]도 publish하지 않는다 — 결과 화면으로 넘어가지 않으니 기다리는 쪽이 없다. */
    private fun stopTracking(saveRecord: Boolean) {
        if (isFinishing) return
        isFinishing = true
        fusedLocationClient.removeLocationUpdates(locationCallback)
        releaseWakeLock()
        liveMatchJob?.cancel()
        liveMatchJob = null
        LiveMatchHolder.clear()
        LiveNewRoadHolder.clear()
        AutoPauseController.clear()
        // 정확도를 모르는 점이 **있었을 때만** 한 줄 남긴다 — 매번 `0/360`을 찍으면 금방 무시하게
        // 된다. iOS도 세션 종료에서 같은 줄을 찍는다(한쪽에만 있으면 "iOS에서만 생기는 문제"로
        // 오해한다). FLP에서는 거의 안 밟힐 것으로 보는데, 흔하면 점이 대량으로 버려지는 거라
        // 보여야 한다.
        if (invalidAccuracyPoints > 0) {
            android.util.Log.w(TAG, "정확도 모름 $invalidAccuracyPoints/$totalReceivedPoints")
        }
        invalidAccuracyPoints = 0
        totalReceivedPoints = 0
        val finished = TrackRecorder.finish(finishedAtEpochMs = System.currentTimeMillis())
        TrackRecorder.reset()

        if (finished == null) {
            // 끝낼 기록이 없다 — 녹화 중이던 서비스가 아니다. 스냅샷은 **건드리지 않는다**:
            // 남아 있다면 다른(끊긴) 러닝의 것이고, 그걸 지우면 복구할 게 없어진다.
            finishService()
            return
        }
        if (!saveRecord) {
            RecordingJournal.clear() // 사용자가 버린 러닝 — 복구할 이유가 없다.
            finishService()
            return
        }

        // 알림을 "저장 중"으로 바꿔 두고 **저장이 끝날 때까지** 포그라운드로 남는다. 예전엔 여기서
        // 바로 서비스를 내리고 저장·매칭을 뒤에 돌렸는데, 그러면 사용자가 결과 화면을 보다 앱을
        // 나가는 사이에 프로세스가 죽어 다 뛴 러닝이 사라질 수 있었다.
        postNotification(
            buildNotification(
                title = getString(R.string.tracking_notification_saving_title),
                text = getString(R.string.tracking_notification_saving_text),
                withStopAction = false,
            ),
        )
        serviceScope.launch {
            // 저장이 성공한 **뒤에** 스냅샷을 버린다 — 저장 중에 죽으면 다음 실행이 복구해야 한다.
            if (runCatchingSave(finished)) RecordingJournal.clear()
            finishService()
        }
    }

    /** 저장이 터져도 서비스를 정리하고 끝내야 한다(알림이 남으면 사용자가 끌 수도 없다). 실패하면
     * 스냅샷을 남겨 다음 실행의 [recoverInterruptedRun]에 넘긴다. */
    private suspend fun runCatchingSave(finished: RecordingState.Finished): Boolean = try {
        saveFinishedTrack(finished)
        true
    } catch (e: Exception) {
        android.util.Log.e(TAG, "기록 저장 실패 — 스냅샷을 남겨 다음 실행에서 다시 시도한다", e)
        false
    }

    private fun finishService() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /**
     * 지난 실행에서 끊긴 러닝을 **정상 종료와 같은 경로로** 저장한다 — 사용자에게 묻지 않는다.
     * 끊긴 지점까지 남기는 게 버리는 것보다 언제나 낫고, "이어서 뛰기"는 몇 시간 뒤에 앱을 열었을
     * 때 의미가 없다. 저장했다는 사실만 [RecordingRecoveryHolder]로 알린다.
     *
     * 위치를 쓰지 않으므로 포그라운드 타입은 `dataSync`다 — 안 쓰는 `location`으로 올리면 OS에
     * 거짓말을 하는 셈이고, Android 14+는 선언한 타입의 전제(위치 권한)를 실제로 요구한다.
     */
    private fun recoverInterruptedRun() {
        // `startForegroundService`로 올라왔으므로 **무조건 먼저** 포그라운드로 올린다 — 올리기
        // 전에 끝내면 OS가 "제때 안 올렸다"로 보고 앱을 죽이는 버전이 있다.
        startForegroundWith(
            buildNotification(
                title = getString(R.string.tracking_notification_recovering_title),
                text = getString(R.string.tracking_notification_recovering_text),
                withStopAction = false,
            ),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        // 녹화 중에 들어오면 지금 쓰고 있는 스냅샷을 읽어 같은 러닝을 두 번 저장한다.
        if (TrackRecorder.state.value !is RecordingState.Idle) {
            android.util.Log.w(TAG, "기록 중에 복구 요청이 들어왔다 — 무시한다")
            finishService()
            return
        }
        serviceScope.launch {
            val recovered = RecordingJournal.loadOrNull()
            if (recovered == null) {
                // 헤더가 깨졌거나 점이 하나도 없는 파일 — 시작 직후 죽은 경우다. 버린다.
                RecordingJournal.clear()
                finishService()
                return@launch
            }
            val finished = recovered.toFinished()
            val distanceMeters = GeoMath.totalDistanceMeters(
                finished.filteredPoints.map { LatLon(lat = it.lat, lon = it.lon) },
            )
            // 100m·1분은 정상 종료에서도 버리는 기준이다([RecordingSavePolicy]) — 복구라고 다르게
            // 두면 신호만 받아보려 몇 초 켠 러닝이 끊길 때마다 기록에 쌓인다.
            if (!RecordingSavePolicy.isSavable(distanceMeters, finished.elapsedMs)) {
                android.util.Log.i(TAG, "끊긴 러닝이 너무 짧아 버린다 — ${distanceMeters}m")
                RecordingJournal.clear()
                finishService()
                return@launch
            }
            // 이미 들어가 있으면 다시 넣지 않는다 — `track` row를 넣은 **뒤** 스냅샷을 지우기
            // 전에 죽으면 같은 파일이 그대로 남는다. 그때 또 insert하면 id가 PRIMARY KEY라
            // 터지고, 터지면 스냅샷을 못 지워서 앱을 켤 때마다 같은 실패를 되풀이한다.
            val alreadySaved = trackLocalStore
                ?.database?.trackQueries?.selectById(recovered.id)?.executeAsOneOrNull() != null

            if (alreadySaved || runCatchingSave(finished)) {
                RecordingJournal.clear()
                RecordingRecoveryHolder.publish(
                    RecoveredRunNotice(
                        trackId = finished.id,
                        distanceMeters = distanceMeters,
                        elapsedMs = finished.elapsedMs,
                    ),
                )
            }
            finishService()
        }
    }

    /** 위치 수신만 멈춘다 — Foreground Service 자체는 유지(알림도 그대로, 다만 더는 갱신되지 않는다). */
    private fun pauseTracking() {
        if (TrackRecorder.state.value !is RecordingState.Recording) return
        fusedLocationClient.removeLocationUpdates(locationCallback)
        releaseWakeLock()
        val now = System.currentTimeMillis()
        RecordingJournal.markPaused(now)
        TrackRecorder.pause(nowEpochMs = now)
        AutoPauseController.onManualPause()
    }

    @SuppressLint("MissingPermission") // startTracking()과 동일한 전제.
    private fun resumeTracking() {
        if (TrackRecorder.state.value !is RecordingState.Paused) return
        val now = System.currentTimeMillis()
        RecordingJournal.markResumed(now)
        TrackRecorder.resume(nowEpochMs = now)
        AutoPauseController.onManualResume()
        acquireWakeLock()
        requestLocationUpdates()
    }

    /** §5 "기록 종료 시": GPX 먼저 쓰고 성공해야 `track` insert — [TrackLocalStore.saveTrack]이 그 순서를
     * 그대로 지킨다. 저장 후 §6 최종본 매칭을 이어서 돌린다. */
    private suspend fun saveFinishedTrack(finished: RecordingState.Finished) {
        val store = trackLocalStore ?: return
        val distanceMeters = GeoMath.totalDistanceMeters(finished.filteredPoints.map { LatLon(lat = it.lat, lon = it.lon) })
        store.saveTrack(
            id = finished.id,
            startedAtEpochMs = finished.startedAtEpochMs,
            finishedAtEpochMs = finished.finishedAtEpochMs,
            distanceMeters = distanceMeters,
            pointCountFiltered = finished.filteredPoints.size,
            pointCountRaw = finished.rawPoints.size,
            filteredGpx = buildGpx(finished.filteredPoints),
            rawGpx = buildGpx(finished.rawPoints),
            nowEpochMs = finished.finishedAtEpochMs,
            pausedDurationMs = finished.pausedDurationMs,
        )
        // launch가 아니라 그대로 기다린다 — 호출부가 "저장이 끝났는지"로 포그라운드를 내릴 시점과
        // 스냅샷을 버릴 시점을 정한다.
        matchAndRecord(finished, store, distanceMeters)
        // 적립까지 끝났다 — 홈 지도·마이페이지가 DB를 다시 읽게 한다([TrackStoreVersion] KDoc).
        // 매칭이 실패해도 트랙과 GPX는 들어갔으므로 올린다.
        TrackStoreVersion.bump()
    }

    /** §6 "최종본 — 전체 매칭과 저장". 점이 2000개를 넘으면 [ChunkedMatcher]가 알아서 쪼갠다. 실패해도
     * raw/filtered GPX는 이미 저장돼 있으니(§6-3) `match_state = FAILED`로만 남긴다 — 재시도 큐/수동
     * "다시 매칭" 버튼은 이번 범위 밖. 성공/실패/점 부족 어느 경우든 결과 화면이 무한 로딩에 빠지지
     * 않게 [TrackResultHolder]는 항상 publish한다. */
    private suspend fun matchAndRecord(finished: RecordingState.Finished, store: TrackLocalStore, distanceMeters: Double) {
        val points = finished.filteredPoints.map { LatLon(lat = it.lat, lon = it.lon) }
        // 일시정지를 뺀 시간이다 — 결과 화면과 기록 탭이 러닝 화면에 찍히던 숫자와 같아야 한다.
        val elapsedMs = finished.elapsedMs

        if (points.size < 2) {
            publishResult(finished, distanceMeters, elapsedMs, newRoadMeters = 0.0, dongStats = emptyList(), routePaths = listOf(points))
            return
        }

        try {
            val mapVersion = resolveMapVersion()
            val matcher = ServerRoadMatcher(mapVersion = mapVersion, purpose = MatchPurpose.LIVE)
            val result = ChunkedMatcher.matchInChunks(matcher, points)
            // TEMP DEBUG — 실서버 /match 교체가 실제로 되는지 확인한다. 확인 끝나면 지운다.
            android.util.Log.i(
                "ServerMatchDebug",
                "매칭 성공 points=${points.size} segmentIds=${result.segmentIds.size} pathPoints=${result.path.size} mapVersion=$mapVersion",
            )
            // 이번에 달린 구의 road_segment 인덱스가 없으면 여기서 들여온다 — 없으면 segmentId를
            // 길이/동으로 못 바꿔서 이번 결과가 전부 집계에서 빠진다. 전국을 들여오면 896MB·400만
            // 구간이라 끝나지 않으므로 달린 구만 받는다(§3.6.2 sigunguCodes).
            RoadSegmentIndexImporter(this, store.database).importIfNeeded(result.sigunguCodes)
            val beforeWalked = store.walkedLengthByDong()
            // 서버 매칭 결과를 두 군데서 거른다 — 안 거르면 안 지난 길이 "가본 길"로 그려지고
            // 동 탐험률도 부풀려진다(서버가 도로 데이터 없는 구간을 도로망으로 메워서 주기 때문).
            //  - 경로: 실제 GPS와 동떨어진 부분을 잘라내고 조각으로 나눈다.
            //  - 구간: 로컬 구간 인덱스의 도로선과 대조해 GPS가 진짜 지나간 것만 적립한다.
            val matchedPaths = MatchedPathFilter.keepNearRecordedPoints(result.path, points)
            val runPaths = matchedPaths.ifEmpty { listOf(points) }
            // 탐험률에 적립할 구간도 러닝 중 색 판정과 **같은 규칙**으로 고른다 — 서버 segmentIds를
            // 그대로 믿으면 안 지난 도로가 섞여 들어오고, 반대로 로컬 인덱스에 없는 ID만 와서
            // 아무것도 적립 안 되는 일도 생긴다(러닝 중엔 새 길이었는데 탐험률은 그대로인 원인).
            // 구간 전체가 아니라 그 구간에서 **지나간 부분만** 적립한다(TrackLocalStore.coverageOnPaths).
            val coverages = store.coverageOnPaths(runPaths)

            // "새로 탐험한 길"은 러닝 중 배지·금색 선과 **같은 기준**으로 센다 — 달린 선에서 아직 안
            // 가본 도로 위를 지난 부분의 길이다. 적립(구간 단위)으로 세면 러닝 중엔 0.38km였는데 결과는
            // 0km로 나오는 일이 생긴다: 그 구간이 로컬 인덱스에 없거나 이미 적립돼 있으면 0이 되기 때문.
            // 적립보다 **먼저** 분류해야 이번 러닝으로 막 적립될 구간이 "가본 길"로 바뀌기 전 상태를 본다.
            val classifier = LiveRoadClassifier(store.database).also { it.refreshExploredSegments() }
            val classified = runPaths.map { classifier.classify(it) }
            val newRoadMeters = classified.sumOf { it.newRoadMeters }
            val newRoadPaths = classified.flatMap { it.newRuns }

            val summary = store.recordMatchResult(
                trackId = finished.id,
                matchedPaths = matchedPaths,
                coverages = coverages,
                nowEpochMs = System.currentTimeMillis(),
            )
            val afterWalked = store.walkedLengthByDong()
            val dongStats = buildDongStats(summary.touchedDongAdmCodes, beforeWalked, afterWalked)
            publishResult(
                finished, distanceMeters, elapsedMs, newRoadMeters, dongStats,
                // 결과 카드도 기록 탭 썸네일과 같은 선을 그리도록 **매칭 경로**를 넘긴다. 원본 GPS를
                // 그리면 도로를 들쭉날쭉 벗어나서, 도로를 따라 그려지는 금색 "새로 탐험한 길"과 어긋나
                // 보인다 — 같은 러닝인데 기록 탭에선 도로에 붙고 결과 화면에선 안 붙는 이유였다.
                // 매칭이 점 2개도 못 돌려주면 원본 GPS로 떨어진다.
                // 지도의 가본 길·러닝 중 선과 **같은** 경로를 쓴다 — 서버가 도로 데이터 없는 구간을
                // 메워 준 부분을 결과 카드만 그대로 그리면, 러닝 중 보던 선과 전혀 다른 길이 나온다.
                routePaths = runPaths,
                // 금색 덧그림도 구간 전체가 아니라 **실제로 지난 부분**이다 — 러닝 중 금색 선과 같다.
                newRoadPaths = newRoadPaths,
            )
        } catch (e: Exception) {
            // TEMP DEBUG — 확인 끝나면 catch (_: Exception)으로 되돌린다.
            android.util.Log.w("ServerMatchDebug", "매칭 실패 points=${points.size}", e)
            store.database.trackQueries.updateMatchState(
                match_state = MATCH_STATE_FAILED,
                confidence_score = null,
                unmatched_point_count = null,
                updated_at_epoch_ms = System.currentTimeMillis(),
                id = finished.id,
            )
            publishResult(finished, distanceMeters, elapsedMs, newRoadMeters = 0.0, dongStats = emptyList(), routePaths = listOf(points))
        }
    }

    private fun publishResult(
        finished: RecordingState.Finished,
        distanceMeters: Double,
        elapsedMs: Long,
        newRoadMeters: Double,
        dongStats: List<DongRateChange>,
        routePaths: List<List<LatLon>>,
        newRoadPaths: List<List<LatLon>> = emptyList(),
    ) {
        // 러닝 1회당 꼭 한 번 지나는 자리다 — 위 세 분기(점 부족·매칭 성공·매칭 실패)가 서로
        // 배타적이고, 저장하지 않는 러닝은 `stopTracking(saveRecord = false)`에서 여기까지 오지
        // 않는다. 화면이 아니라 여기서 쏘는 이유는 run_start와 같다: 결과 화면은 다시 들어올 수
        // 있어서 그쪽에 심으면 한 러닝이 여러 번 셰어진다.
        RunvealAnalyticsLogger.logRunComplete(distanceMeters, elapsedMs, newRoadMeters)

        TrackResultHolder.publish(
            TrackResult(
                trackId = finished.id,
                startedAtEpochMs = finished.startedAtEpochMs,
                distanceMeters = distanceMeters,
                elapsedMs = elapsedMs,
                newRoadMeters = newRoadMeters,
                dongStats = dongStats,
                routePaths = routePaths,
                newRoadPaths = newRoadPaths,
            ),
        )
    }

    /** 이번 트랙이 닿은 동만 — 거르는 규칙과 계산은 [DongRateChanges]에 있다(기록 불러오기 결과와
     * 같은 숫자를 보여 줘야 해서 공용). */
    private fun buildDongStats(
        touchedAdmCodes: Set<String>,
        beforeWalked: Map<String, Double>,
        afterWalked: Map<String, Double>,
    ): List<DongRateChange> {
        if (touchedAdmCodes.isEmpty()) return emptyList()
        // 동 이름은 계층 파일(150KB)에서 꺼낸다 — 예전엔 이름 하나 때문에 4.3MB 경계 geoJSON을
        // 통째로 파싱했다. 계층 파일도 서버 코드 체계로 만들어서 `adm_cd2`가 그대로 맞는다.
        val hierarchy = DongAssetRepository(this).loadRegionHierarchy()
        return DongRateChanges.build(
            touchedAdmCodes = touchedAdmCodes,
            beforeWalked = beforeWalked,
            afterWalked = afterWalked,
            totalLengths = trackLocalStore?.totalLengthByDong() ?: emptyMap(),
            namesByCode = hierarchy.sido
                .flatMap { sido -> sido.sigungu.flatMap { it.dongs } }
                .associate { it.code to it.name },
        )
    }

    /** 앱 실행 시 스플래시가 받아 둔 버전([MetaHolder])이 있으면 그대로 쓰고, 없으면(스플래시 호출
     * 실패·아직 전) 여기서 한 번 더 받는다 — `/match` 요청엔 `mapVersion`이 꼭 있어야 한다. */
    private suspend fun resolveMapVersion(): String =
        MetaHolder.state.value?.mapVersions?.current
            ?: MetaApi().fetchMeta().also { MetaHolder.publish(it) }.mapVersions.current

    private fun buildGpx(points: List<TrackPoint>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<gpx version=\"1.1\" creator=\"RUNVEAL\">\n  <trk>\n    <trkseg>\n")
        points.forEach { point ->
            val instant = java.time.Instant.ofEpochMilli(point.timeEpochMs)
            append("      <trkpt lat=\"${point.lat}\" lon=\"${point.lon}\">")
            append("<time>$instant</time>")
            // 속도를 모르면 **태그를 안 쓴다** — `HealthConnectImporter.buildGpx`가 외부
            // 기록에 쓰는 방식과 같다(같은 파서를 탄다). `<speed>`는 GPX 1.1 표준에 없는 1.0
            // 유물이라 생략이 규격상으로도 맞고, 우리는 이 태그를 되읽지 않는다.
            point.speedMps?.let { append("<speed>$it</speed>") }
            append("</trkpt>\n")
        }
        append("    </trkseg>\n  </trk>\n</gpx>\n")
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            getString(R.string.tracking_notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        )
        manager.createNotificationChannel(channel)
    }

    /**
     * [withStopAction]은 녹화 중에만 켠다 — 저장·복구 중에는 누를 수 있는 "종료"가 없다(이미 끝난
     * 러닝을 정리하는 중이라 멈출 대상이 없고, 눌리면 저장을 중간에 끊는다).
     */
    private fun buildNotification(title: String, text: String, withStopAction: Boolean): android.app.Notification {
        val builder = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_notification_tracking)
            .setOngoing(true)
        if (withStopAction) {
            val stopIntent = Intent(this, TrackingService::class.java).setAction(ACTION_STOP)
            val stopPendingIntent = android.app.PendingIntent.getService(
                this,
                0,
                stopIntent,
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.addAction(0, getString(R.string.tracking_notification_stop), stopPendingIntent)
        }
        return builder.build()
    }

    /**
     * 포그라운드로 올린다. Android 14+는 매니페스트에 선언한 타입 중 **지금 쓰는 것**을 여기서
     * 집어 줘야 한다 — 서비스가 녹화(location)와 저장(dataSync) 두 일을 하므로 매니페스트에는
     * 둘 다 선언돼 있다. [ServiceCompat]이 API 28에서는 타입을 무시해 준다(그 버전은 매니페스트
     * 선언만으로 정해진다).
     */
    private fun startForegroundWith(notification: android.app.Notification, type: Int) {
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun postNotification(notification: android.app.Notification) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
    }

    private fun updateNotification() {
        if (TrackRecorder.state.value !is RecordingState.Recording) return
        val elapsedSeconds = TrackRecorder.elapsedMs(System.currentTimeMillis()) / 1000
        val elapsedText = "%02d:%02d".format(elapsedSeconds / 60, elapsedSeconds % 60)
        val distanceKm = TrackRecorder.totalDistanceMeters() / 1000.0
        val distanceText = "%.1fkm".format(distanceKm)
        postNotification(
            buildNotification(
                title = getString(R.string.tracking_notification_title),
                text = getString(R.string.tracking_notification_text_format, elapsedText, distanceText),
                withStopAction = true,
            ),
        )
    }

    companion object {
        private const val NOTIFICATION_CHANNEL_ID = "tracking"
        /** `PowerManager`가 요구하는 "패키지:용도" 형식 — `dumpsys power`에서 이 이름으로 보인다. */
        private const val WAKE_LOCK_TAG = "runveal:tracking"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_STOP = "com.sloth.runveal.tracking.ACTION_STOP"
        private const val ACTION_PAUSE = "com.sloth.runveal.tracking.ACTION_PAUSE"
        private const val ACTION_RESUME = "com.sloth.runveal.tracking.ACTION_RESUME"
        private const val ACTION_RECOVER = "com.sloth.runveal.tracking.ACTION_RECOVER"
        private const val EXTRA_SAVE_RECORD = "com.sloth.runveal.tracking.EXTRA_SAVE_RECORD"

        fun start(context: Context) {
            val intent = Intent(context, TrackingService::class.java)
            context.startForegroundService(intent)
        }

        fun pause(context: Context) {
            val intent = Intent(context, TrackingService::class.java).setAction(ACTION_PAUSE)
            context.startService(intent)
        }

        fun resume(context: Context) {
            val intent = Intent(context, TrackingService::class.java).setAction(ACTION_RESUME)
            context.startService(intent)
        }

        /**
         * 지난 실행에서 끊긴 러닝이 남아 있으면 저장을 돌린다 — 앱 시작 때 한 번 부른다.
         * 남은 게 없으면 아무것도 하지 않으므로(흔한 경우) 조건 없이 불러도 된다.
         *
         * **앱이 화면에 보이는 동안 불러야 한다** — 포그라운드 서비스를 시작하기 때문이다.
         * 파일을 들여다보므로 **메인 스레드에서 부르지 않는다**.
         */
        fun recoverIfNeeded(context: Context) {
            // 녹화 중이면 그 스냅샷은 "지금 쓰는 중"이라 복구 대상이 아니다.
            if (TrackRecorder.state.value !is RecordingState.Idle) return
            if (!RecordingJournal.exists()) return
            val intent = Intent(context, TrackingService::class.java).setAction(ACTION_RECOVER)
            context.startForegroundService(intent)
        }

        /** [saveRecord]가 false면 이번 러닝을 기록으로 남기지 않고 버린다(너무 짧은 러닝). */
        fun stop(context: Context, saveRecord: Boolean = true) {
            val intent = Intent(context, TrackingService::class.java)
                .setAction(ACTION_STOP)
                .putExtra(EXTRA_SAVE_RECORD, saveRecord)
            context.startService(intent)
        }
    }
}
