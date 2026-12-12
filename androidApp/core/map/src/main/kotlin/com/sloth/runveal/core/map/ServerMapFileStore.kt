package com.sloth.runveal.core.map

import android.content.Context
import com.sloth.runveal.network.maps.MapsApi
import java.io.File

/**
 * 서버 지도 파일(`GET /maps/{mapVersion}/...`, `docs/api/API.md` §3.1.2)을 받아 기기 내부
 * 저장소(`context.filesDir/maps/{mapVersion}/`)에 캐시한다. 같은 버전의 파일은 절대 안 바뀌므로
 * 이미 받은 파일은 다시 받지 않는다.
 *
 * **필요한 파일만 이름으로 지정해서 받는다.** 예전엔 manifest의 파일을 전부 받았는데, 실제 서버
 * manifest엔 전국 구별 `segments-{구코드}.geojson`이 다 들어 있어서 255개 파일 896MB를 통째로
 * 내려받았다 — 러닝이 끝날 때마다 그걸 기다리느라 결과 화면이 무한 로딩에 빠졌다.
 */
class ServerMapFileStore(
    private val context: Context,
    private val mapsApi: MapsApi = MapsApi(),
) {
    /** `{mapVersion}` 폴더 — 없으면 만든다. 폴더 이름이 곧 버전이라, 어느 폴더를 열어야 하는지는
     * `/meta` 또는 [cachedDongDataVersion]으로만 알 수 있다. */
    fun versionDir(mapVersion: String): File =
        File(context.filesDir, "$MAPS_DIR/$mapVersion").apply { mkdirs() }

    /** [fileNames] 중 아직 없는 것만 내려받고, 그 파일들이 들어있는 디렉터리를 돌려준다. 서버에 없는
     * 파일이면 받기가 실패하므로 호출부가 예외를 처리해야 한다. 다 받은 뒤에 다른 버전 폴더를
     * 정리한다([deleteOtherVersions]). */
    suspend fun ensureDownloaded(mapVersion: String, fileNames: List<String>): File {
        val dir = versionDir(mapVersion)
        for (fileName in fileNames) {
            val file = File(dir, fileName)
            if (file.exists()) continue
            file.writeBytes(mapsApi.fetchFile(mapVersion, fileName))
        }
        deleteOtherVersions(mapVersion)
        return dir
    }

    fun file(mapVersion: String, fileName: String): File = File(versionDir(mapVersion), fileName)

    /**
     * 홈 지도 동 오버레이에 필요한 파일(`index.geojson`/`index.json`)을 **전부** 받아 둔 지도 버전을
     * 기기에 적어 둔다.
     *
     * 폴더 이름이 곧 `mapVersion`인데 그 값이 `/meta` 응답(메모리의
     * [com.sloth.runveal.network.meta.MetaHolder])에만 있어서, 앱을 다시 켜고 `/meta`가 실패하면
     * 받아 둔 파일이 멀쩡히 있어도 어느 폴더를 열지 몰라 동 경계·라벨·빛이 통째로 사라졌다.
     * 디스크에 적어 두면 서버에 닿지 못해도 그 폴더를 그대로 읽을 수 있다 — 같은 버전의 서버 파일은
     * 절대 안 바뀌니 캐시가 낡을 일도 없다.
     *
     * **파일을 다 읽은 뒤에** 불러야 한다. 반쪽만 받은 폴더를 "성공 버전"으로 적으면 다음 오프라인
     * 실행이 그 폴더를 읽다 또 실패한다.
     */
    fun markDongDataCached(mapVersion: String) {
        prefs().edit().putString(KEY_DONG_DATA_VERSION, mapVersion).apply()
    }

    /** [markDongDataCached]로 적어 둔 버전 — 한 번도 다 받은 적이 없으면 `null`(첫 실행 오프라인). */
    fun cachedDongDataVersion(): String? = prefs().getString(KEY_DONG_DATA_VERSION, null)

    /** 적어 둔 버전의 폴더가 비어 있는 걸 발견했을 때 기록을 지운다 — 없는 폴더를 가리키는 기록을
     * 남겨 두면 매번 열어 보고 실패하는 로그만 쌓인다. */
    fun clearCachedDongDataVersion() {
        prefs().edit().remove(KEY_DONG_DATA_VERSION).apply()
    }

    private fun prefs() = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * 지금 쓰는 버전이 아닌 폴더를 지운다. 서버가 지도를 고쳐 새 `mapVersion`으로 배포하면 폴더가
     * 통째로 새로 생기는데, 예전 폴더는 아무도 다시 안 쓰면서 자리만 차지한다 — 러닝한 구의
     * `segments-{구코드}.geojson`까지 들어 있어서 실제로 한 버전에 수백 MB까지 쌓였다(2026-11-10 → 896MB).
     *
     * 서버가 `/meta`의 `supported`에서 옛 버전을 빼지 않는 한 되돌아갈 일은 없고, 되돌아가더라도
     * 다시 받으면 되는 캐시라 지워도 안전하다.
     *
     * **받기 전이 아니라 다 받은 뒤에 지운다.** 예전엔 받기 전에 지웠는데, 서버가 새 버전을 배포한 뒤
     * 파일 받기가 중간에 실패하면 멀쩡했던 옛 버전 폴더가 이미 사라져서 — [cachedDongDataVersion]에는
     * 아직 옛 버전이 적혀 있는데 폴더가 없어 — 다음 오프라인 실행이 동 경계를 통째로 잃었다.
     * 쓸 수 있던 캐시를 실패한 업데이트 한 번으로 버리는 셈이다. 받는 동안 두 버전이 잠깐 같이
     * 있게 되지만, 성공하는 순간 옛 폴더가 지워지니 원래 막으려던 누적(896MB)은 그대로 막힌다.
     */
    private fun deleteOtherVersions(currentVersion: String) {
        val root = File(context.filesDir, MAPS_DIR)
        root.listFiles()?.forEach { entry ->
            if (entry.isDirectory && entry.name != currentVersion) entry.deleteRecursively()
        }
    }

    private companion object {
        const val MAPS_DIR = "maps"
        const val PREFS_NAME = "server_map_file_store"
        const val KEY_DONG_DATA_VERSION = "cached_dong_data_map_version"
    }
}
