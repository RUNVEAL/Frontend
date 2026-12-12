package com.sloth.runveal.ios

import com.sloth.runveal.data.local.FileStore
import com.sloth.runveal.network.maps.MapsApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask

/**
 * 서버 지도 파일(`GET /maps/{mapVersion}/...`, `docs/api/API.md` §3.1.2)을 받아 앱 Documents 아래
 * `maps/{mapVersion}/`에 캐시한다 — Android `ServerMapFileStore`의 iOS 버전.
 *
 * 같은 버전의 파일은 절대 안 바뀌므로 이미 받은 파일은 다시 받지 않는다. **필요한 파일만 이름으로
 * 지정해서 받는다** — manifest의 파일을 전부 받으면 전국 `segments-{구코드}.geojson` 255개(약 896MB)를
 * 통째로 내려받게 된다.
 *
 * 받는 파일이 모두 텍스트(`*.json`, `*.geojson`)라 [FileStore](문자열 전용)를 그대로 쓴다.
 * 바이너리(`segments.bin`)를 쓰게 되면 그때 바이트 저장을 따로 붙여야 한다.
 */
@OptIn(ExperimentalForeignApi::class)
class IosServerMapStore(
    private val fileStore: FileStore = FileStore(),
    private val mapsApi: MapsApi = MapsApi(),
) {

    /**
     * [fileNames] 중 아직 없는 것만 내려받고, 파일 이름 → 내용으로 돌려준다. 서버에 없는 파일이면
     * 받기가 실패하므로 호출부가 예외를 처리해야 한다. 다 받고 나서 다른 버전 폴더를 정리한다.
     */
    suspend fun ensureDownloaded(mapVersion: String, fileNames: List<String>): Map<String, String> {
        val result = mutableMapOf<String, String>()
        for (fileName in fileNames) {
            val relativePath = relativePath(mapVersion, fileName)
            val cached = fileStore.read(relativePath)
            if (cached != null) {
                result[fileName] = cached
                continue
            }
            val text = mapsApi.fetchFile(mapVersion, fileName).decodeToString()
            fileStore.write(relativePath, text)
            result[fileName] = text
        }
        deleteOtherVersions(mapVersion)
        return result
    }

    /**
     * 이미 받아 둔 파일만 디스크에서 읽는다 — 하나라도 없으면 null이고 네트워크를 타지 않는다.
     * 폴더 정리도 하지 않는다: 이걸 부르는 건 `/meta`를 못 받은 상황이라 "지금 쓰는 버전"을 몰라
     * 지울 기준이 없다.
     */
    fun readCached(mapVersion: String, fileNames: List<String>): Map<String, String>? {
        if (fileNames.any { !has(mapVersion, it) }) return null
        val result = mutableMapOf<String, String>()
        for (fileName in fileNames) {
            result[fileName] = fileStore.read(relativePath(mapVersion, fileName)) ?: return null
        }
        return result
    }

    fun has(mapVersion: String, fileName: String): Boolean =
        fileStore.exists(relativePath(mapVersion, fileName))

    /**
     * 동 색인 파일(`index.geojson`+`index.json`)을 다 받아 둔 버전을 디스크에 적어 둔다.
     *
     * 파일은 `maps/{mapVersion}/`에 캐시돼 있는데 **어느 버전 폴더를 열어야 하는지가 메모리(`MetaHolder`)
     * 에만** 있었다. 그래서 앱을 다시 켜고 `/meta`가 실패하면(서버 중단·오프라인) 받아 둔 파일을 두고도
     * 경로를 몰라 못 써서, 홈 지도의 경계·라벨·퍼센트 빛이 통째로 안 뜨고 탐험률이 전부 0%가 됐다.
     *
     * **두 파일을 다 읽어 쓴 뒤에** 부른다 — 반쪽만 받다 끊긴 폴더를 "성공한 버전"으로 적어 두면
     * 다음 실행의 폴백이 그 폴더를 열고 또 빈손으로 끝난다.
     */
    fun markDongDataCached(mapVersion: String) {
        NSUserDefaults.standardUserDefaults.setObject(mapVersion, CACHED_DONG_DATA_VERSION_KEY)
    }

    /** [markDongDataCached]로 적어 둔 버전. 아직 한 번도 다 받은 적이 없으면 null. */
    fun cachedDongDataVersion(): String? =
        NSUserDefaults.standardUserDefaults.stringForKey(CACHED_DONG_DATA_VERSION_KEY)

    /** 적어 둔 폴더가 사라졌을 때 기록을 지운다 — 없는 폴더를 매번 다시 열어 보지 않게. */
    fun clearCachedDongDataVersion() {
        NSUserDefaults.standardUserDefaults.removeObjectForKey(CACHED_DONG_DATA_VERSION_KEY)
    }

    private fun relativePath(mapVersion: String, fileName: String) = "$MAPS_DIR/$mapVersion/$fileName"

    /**
     * 지금 쓰는 버전이 아닌 폴더를 지운다. 서버가 지도를 고쳐 새 `mapVersion`으로 배포하면 폴더가
     * 통째로 새로 생기는데, 예전 폴더는 아무도 다시 안 쓰면서 자리만 차지한다 — 러닝한 구의
     * `segments-{구코드}.geojson`까지 들어 있어서 한 버전에 수백 MB까지 쌓인다.
     *
     * **받기 전이 아니라 다 받은 뒤에 지운다 — 앞으로 옮기지 마라.** 먼저 지우면, 새 버전을 받다가
     * 중간에 실패했을 때 멀쩡하던 옛 폴더가 이미 사라진 뒤라 오프라인 폴백([readCached])이 열 게
     * 없어진다. 한 번 실패한 업데이트로 쓸 수 있던 캐시를 잃는 셈이다. 받는 동안 두 버전이 잠깐 같이
     * 있긴 하지만, 성공하자마자 옛 폴더가 지워지니 원래 막으려던 누적은 그대로 막힌다.
     */
    private fun deleteOtherVersions(currentVersion: String) {
        val fileManager = NSFileManager.defaultManager
        val root = documentsRoot()?.let { "$it/$MAPS_DIR" } ?: return
        @Suppress("UNCHECKED_CAST")
        val entries = fileManager.contentsOfDirectoryAtPath(root, null) as? List<String> ?: return
        entries.filter { it != currentVersion }.forEach { stale ->
            fileManager.removeItemAtPath("$root/$stale", null)
        }
    }

    private fun documentsRoot(): String? =
        NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true)
            .firstOrNull() as? String

    private companion object {
        const val MAPS_DIR = "maps"

        /** Android `ServerMapFileStore`가 SharedPreferences에 적어 두는 기록에 대응한다. */
        const val CACHED_DONG_DATA_VERSION_KEY = "runveal.serverMap.cachedDongDataVersion"
    }
}
