package com.sloth.runveal.core.map.internal.snapshot

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import com.sloth.runveal.map.snapshot.SnapshotConfig
import com.sloth.runveal.map.snapshot.SnapshotRequest
import com.sloth.runveal.map.snapshot.SnapshotVariant
import java.io.File

/** `filesDir/course_snapshots/{variant}_{ownerId}_{STYLE_VERSION}_{w}x{h}@{ratio}.webp`
 * ([DongGlowDiskCache]와 같은 파일 캐시 패턴 — `docs/running/COURSE_MAP_SNAPSHOT.md`는 `cacheDir`를
 * 예로 들지만, 이 프로젝트의 기존 이미지 캐시는 전부 `filesDir`를 쓰므로 그 관례를 따른다). 모든 함수는
 * 블로킹 I/O라 호출 쪽에서 `Dispatchers.IO`로 불러야 한다. */
internal object CourseSnapshotDiskCache {
    private const val ROOT_DIR = "course_snapshots"
    private const val WEBP_QUALITY = 90

    /**
     * **Android에서만** 그림이 바뀔 때 올리는 번호. 공용 [SnapshotConfig.STYLE_VERSION]을 올리면
     * iOS 캐시 키에도 그 값이 들어가서(`CourseSnapshotDiskCache.swift`) 아무 상관 없는 iOS 그림까지
     * 버리게 된다 — iOS도 같은 이유로 `iosRenderVersion`을 따로 둔다.
     *
     * 1 = 2색 경로의 금색 구간에 번짐(글로우)을 넣은 버전.
     * 2 = 그 번짐을 **내 코스 썸네일에서만** 뺀 버전(러닝 결과 카드에는 남는다).
     */
    private const val ANDROID_RENDER_VERSION = 2

    fun file(context: Context, request: SnapshotRequest, widthPx: Int, heightPx: Int, pixelRatio: Float): File =
        File(rootDir(context), fileName(request, widthPx, heightPx, pixelRatio))

    /**
     * 임시 파일에 쓴 뒤 rename해서 원자적으로 저장하고, **같은 자리의 낡은 버전**만 지운다
     * ([deleteStaleVersions]).
     */
    fun write(context: Context, request: SnapshotRequest, bitmap: Bitmap, widthPx: Int, heightPx: Int, pixelRatio: Float): File {
        val dir = rootDir(context).apply { if (!exists()) mkdirs() }
        val name = fileName(request, widthPx, heightPx, pixelRatio)
        val target = File(dir, name)
        val temp = File(dir, "$name.tmp")
        temp.outputStream().use { out -> bitmap.compress(webpFormat(), WEBP_QUALITY, out) }
        temp.renameTo(target)
        deleteStaleVersions(dir, request.cacheKeyBase(), sizeSuffix(widthPx, heightPx, pixelRatio), keepFileName = name)
        return target
    }

    fun deleteAllForOwner(context: Context, ownerId: String) {
        val dir = rootDir(context)
        val prefixes = SnapshotVariant.entries.map { "${it.name.lowercase()}_${ownerId}_" }
        dir.listFiles()?.forEach { file -> if (prefixes.any { file.name.startsWith(it) }) file.delete() }
    }

    /**
     * 같은 코스의 **같은 크기·density** 그림 중 버전([SnapshotConfig.STYLE_VERSION]·
     * [ANDROID_RENDER_VERSION])만 다른 낡은 파일을 지운다.
     *
     * **크기가 다른 건 "이전 버전"이 아니라 동시에 필요한 다른 그림이다** — 한 코스가 "내 코스"
     * 탭에서 큰 카드(996x420)와 목록 썸네일(189x189)로 **둘 다** 쓰인다. 예전엔
     * [SnapshotRequest.cacheKeyBase]만 접두사로 비교해서 **한쪽을 구우면 다른 쪽을 지웠고**, 막
     * 경로를 돌려받은 쪽이 그 파일을 읽으려다 실패해 **썸네일이 영원히 로딩 모션으로 남았다**
     * (2026-12-02 실기 재현 — 같은 코스의 두 크기가 캐시에 한 번도 공존하지 않았다).
     *
     * 그래서 접두사(코스)뿐 아니라 **접미사(크기·density)까지** 같아야 지운다. 가운데 버전 토막만
     * 다른 파일이 대상이다.
     */
    private fun deleteStaleVersions(dir: File, cacheKeyBase: String, sizeSuffix: String, keepFileName: String) {
        val prefix = "${cacheKeyBase}_"
        dir.listFiles()?.forEach { file ->
            val name = file.name
            if (name.startsWith(prefix) && name.endsWith(sizeSuffix) && name != keepFileName) file.delete()
        }
    }

    private fun rootDir(context: Context): File = File(context.filesDir, ROOT_DIR)

    private fun fileName(request: SnapshotRequest, widthPx: Int, heightPx: Int, pixelRatio: Float): String =
        "${request.cacheKeyBase()}_${SnapshotConfig.STYLE_VERSION}r$ANDROID_RENDER_VERSION${sizeSuffix(widthPx, heightPx, pixelRatio)}"

    /** 파일명 뒤쪽의 "그 자리"를 가리키는 토막 — 코스가 같아도 이게 다르면 **다른 그림**이다. */
    private fun sizeSuffix(widthPx: Int, heightPx: Int, pixelRatio: Float): String =
        "_${widthPx}x${heightPx}@$pixelRatio.webp"

    private fun webpFormat(): Bitmap.CompressFormat =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
}
