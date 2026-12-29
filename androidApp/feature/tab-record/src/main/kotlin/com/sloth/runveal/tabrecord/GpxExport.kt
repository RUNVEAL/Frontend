package com.sloth.runveal.tabrecord

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * GPX 내보내기가 쓰는 **이름과 자리** — ViewModel(파일을 만드는 쪽)과 화면(URI로 바꿔 공유 시트에
 * 넘기는 쪽)이 같은 값을 봐야 해서 한자리에 모았다.
 *
 * 내보낼 파일은 내부 저장소의 원본(`tracks/<trackId>.gpx`)을 **캐시로 복사한 것**이다. 원본을 그대로
 * 넘기지 않는 이유는 `@xml/gpx_export_paths` 주석 참고(이름에 UUID가 보이고, 폴더를 열면 다른
 * 기록까지 닿는다).
 */
internal object GpxExport {
    /** `@xml/gpx_export_paths`의 `path`와 **같은 문자열이어야 한다** — 다르면 URI를 못 만든다. */
    private const val CACHE_DIR_NAME = "gpx-export"

    private const val MIME_TYPE = "application/gpx+xml"

    private const val TAG = "GpxExport"

    /** 분까지만 적는다 — 같은 분에 시작한 러닝 둘은 이름이 겹치지만 현실에서 생기지 않는다. */
    private val FILE_NAME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm")

    /** 공유 시트에 보일 이름. iOS와 **한 글자까지 같다** — 같은 러닝을 받은 사람이 두 앱에서 다른
     * 파일을 보면 안 된다. 재료는 표시용 날짜 라벨이 아니라 `started_at_epoch_ms`다(라벨은 로케일과
     * 포맷을 타고, 파일명에 못 쓰는 문자가 섞여 들어온다). */
    fun fileName(startedAtEpochMs: Long, zoneId: ZoneId): String =
        "runveal_${stamp(startedAtEpochMs, zoneId)}.gpx"

    /** 보정 전 GPX의 이름 — 접미사가 내부 저장 경로(`tracks/<trackId>_raw.gpx`)와 **같은 규칙**이다.
     * [fileName]과 반드시 달라야 한다(둘을 한 번에 보내는데 이름이 같으면 하나가 덮인다). */
    fun rawFileName(startedAtEpochMs: Long, zoneId: ZoneId): String =
        "runveal_${stamp(startedAtEpochMs, zoneId)}_raw.gpx"

    /**
     * debug 빌드인가 — 보정 전 GPX를 같이 보낼지 가른다. `BuildConfig.DEBUG`를 안 쓰는 건 이 모듈이
     * 라이브러리라 BuildConfig를 만들지 않기 때문이다(켜자고 모듈 설정을 늘리는 것보다 이 한 줄이 싸다).
     *
     * ## ⚠ 테스터가 Firebase로 받는 빌드는 **Release다**
     * `.github/workflows/build-debug.yml`은 이름과 달리 `assembleRelease`를 돌려 `app-release.apk`를
     * 배포한다. 즉 이 경로는 **우리가 직접 뽑아 건넨 debug APK에서만** 열린다 — QA가 평소 받는
     * 빌드에서 이상을 발견하면 그때도 raw를 못 꺼낸다(이 기능을 만든 동기가 바로 그 상황이었다).
     * 그 경우 debug 빌드를 다시 건네야 한다. 플래그를 `BuildConfig.DEBUG`로 바꿔도 같다 — 가르는
     * 기준이 아니라 **배포하는 빌드 타입**이 문제다.
     */
    fun isDebugBuild(context: Context): Boolean =
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    fun cacheDir(context: Context): File = File(context.cacheDir, CACHE_DIR_NAME)

    /** `${applicationId}.fileprovider` — 매니페스트의 선언과 맞춘다. 런타임의 `packageName`은 늘
     * 설치된 `applicationId`라 접미사가 붙어도 따라간다. */
    fun authority(context: Context): String = "${context.packageName}.fileprovider"

    /**
     * 캐시에 복사해 둔 파일들을 공유 시트로 띄운다. 띄우지 못하면 false — 부르는 쪽이 안내를 띄운다
     * (여기서 조용히 삼키면 메뉴가 고장 난 것으로 보인다).
     *
     * MIME을 `application/gpx+xml`로 준다 — GPX의 실제 타입이다. 공유 시트에 뜨는 앱이 너무
     * 적으면(메일·드라이브·파일 정도) `application/octet-stream`으로 넓힐 수 있다. 그쪽을 기본으로
     * 두지 않은 건 받는 앱이 확장자를 멋대로 바꾸는 경우가 있어서다.
     */
    fun share(context: Context, fileNames: List<String>): Boolean = runCatching {
        val authority = authority(context)
        val uris = fileNames.map { FileProvider.getUriForFile(context, authority, File(cacheDir(context), it)) }
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.single())
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
        intent.type = MIME_TYPE
        // 고른 앱 하나에게만, 그 번만 읽기를 연다 — 선언(exported=false)만으로는 아무도 못 읽는다.
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, null))
        true
    }.getOrElse { error ->
        Log.w(TAG, "GPX 공유 시트를 띄우지 못했다", error)
        false
    }

    private fun stamp(startedAtEpochMs: Long, zoneId: ZoneId): String =
        Instant.ofEpochMilli(startedAtEpochMs).atZone(zoneId).format(FILE_NAME_FORMATTER)
}
