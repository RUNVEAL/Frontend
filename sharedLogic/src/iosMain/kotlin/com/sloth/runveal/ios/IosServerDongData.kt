package com.sloth.runveal.ios

import com.sloth.runveal.network.meta.MetaHolder
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 서버 지도 파일에서 받은 동 경계와 동별 전체 도로 길이 — Android `DongAssetRepository.ServerDongMapData`. */
data class ServerDongMapData(
    val boundaryGeoJson: String,
    val totalLengthsByDong: Map<String, Double>,
    val mapVersion: String,
)

/**
 * 서버 `index.geojson`/`index.json`(`docs/api/API.md` §3.1.2)을 받아 온다 —
 * Android `DongAssetRepository.syncFromServer()`에 해당한다.
 *
 * **동 경계는 서버에서만 온다.** 2026-11부터 번들에서 `korea_dong.geojson`을 뺐다 — 번들 스냅샷은
 * 서버와 행정동 코드 체계가 약 13% 달라서(광주·전남 통합 `12` vs 분리 `29`/`46`, 인천 중구 재배정 등),
 * 그걸로 대신 그리면 완주율의 분자·분모와 지도 경계가 조용히 어긋난다. 못 받으면 호출부가 동 레이어를
 * 비운 채 넘어간다 — 틀린 숫자를 보여주는 것보다 안 보여주는 쪽이 낫다.
 *
 * 다만 **한 번 받아 둔 파일은 서버가 꺼져 있어도 쓴다**([fetch]의 `fallbackToCache`). 번들이 아니라
 * 서버가 준 바로 그 파일이라 코드 체계가 어긋날 일이 없다 — 어느 버전 폴더가 다 받아진 상태인지는
 * [IosServerMapStore.markDongDataCached]가 디스크에 적어 둔다.
 *
 * 동/시군구/시도 오버레이([IosDongOverlayLoader])와 구간 인덱스 들여오기
 * ([IosRoadSegmentIndexImporter])가 같은 경로를 쓰므로 여기 모아 둔다.
 */
object IosServerDongData {

    /** 스플래시가 이미 쏴 둔 `/api/v1/meta`([MetaHolder])를 기다리는 최대 시간. */
    private const val META_WAIT_TIMEOUT_MS = 5_000L

    /** 동 경계와 동별 전체 도로 길이가 들어 있는 서버 지도 파일. 둘 다 있어야 오버레이를 만든다. */
    private val INDEX_FILE_NAMES = listOf("index.geojson", "index.json")

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * 실패하면 null.
     *
     * @param fallbackToCache `/meta`를 못 받았거나(5초 타임아웃·예외) 파일 받기가 실패했을 때, 지난번에
     *   받아 둔 버전 폴더의 색인 파일로 대신 만든다. 홈 지도(동 오버레이)만 이걸 켠다 — 구간 인덱스
     *   들여오기는 어차피 `segments-{구코드}.geojson`을 새로 받아야 해서 경계만 있어도 소용이 없다.
     *   캐시도 없는 첫 실행 오프라인은 그대로 null이다.
     */
    suspend fun fetch(fallbackToCache: Boolean = false): ServerDongMapData? {
        val mapStore = IosServerMapStore()
        val meta = withTimeoutOrNull(META_WAIT_TIMEOUT_MS) {
            MetaHolder.state.filterNotNull().first()
        } ?: return if (fallbackToCache) fromCache(mapStore) else null

        return try {
            val version = meta.mapVersions.current
            val files = mapStore.ensureDownloaded(version, INDEX_FILE_NAMES)
            build(files, version).also { mapStore.markDongDataCached(version) }
        } catch (_: Exception) {
            if (fallbackToCache) fromCache(mapStore) else null
        }
    }

    /**
     * 지난번에 받아 둔 버전 폴더에 색인 파일이 둘 다 있으면 그걸로 만든다 — 네트워크를 타지 않는다.
     *
     * 적어 둔 버전을 [ServerDongMapData.mapVersion]에 **그대로** 쓰는 게 중요하다. 호출부가 그 값으로
     * `boundarySourceKey`(`"server:<버전>"`)를 만들고 퍼센트 빛 이미지 디스크 캐시 키에도 그게 들어가
     * 있어서, 버전을 달리 적으면 빛을 전부 다시 그리게 된다.
     */
    private fun fromCache(mapStore: IosServerMapStore): ServerDongMapData? {
        val version = mapStore.cachedDongDataVersion() ?: return null
        val files = mapStore.readCached(version, INDEX_FILE_NAMES)
        if (files == null) {
            mapStore.clearCachedDongDataVersion()
            return null
        }
        return try {
            build(files, version)
        } catch (_: Exception) {
            null
        }
    }

    private fun build(files: Map<String, String>, mapVersion: String) = ServerDongMapData(
        boundaryGeoJson = IosDongOverlayBuilder.normalizeDongCodeKey(files.getValue("index.geojson")),
        totalLengthsByDong = json.decodeFromString<IndexJson>(files.getValue("index.json")).dongLengthM,
        mapVersion = mapVersion,
    )
}

@Serializable
private data class IndexJson(val dongLengthM: Map<String, Double> = emptyMap())
