package com.sloth.runveal.data.local

/**
 * 루트 디렉터리(Android `Context.filesDir`, iOS `NSDocumentDirectory`) 기준 상대경로로 GPX 파일을
 * 읽고 쓰는 최소 인터페이스(docs/local-db/local-db-schema-design.md §4). DB 컬럼(`gpx_filtered_path`
 * 등)엔 이 상대경로만 저장한다 — 절대경로는 재설치/기기변경마다 바뀐다.
 */
expect class FileStore() {
    fun write(relativePath: String, content: String)

    /**
     * 파일 끝에 이어붙인다.
     *
     * ⚠ **비용이 플랫폼마다 다르다 — `expect`/`actual`이 그걸 가린다.** iOS 구현은 이어붙이지 않고
     * **파일을 통째로 다시 쓴다**(`write(path, read(path) + content)`). 즉 호출 n번이면 쓴 양이
     * n²에 비례한다. 공용 코드에서는 그냥 "append"로 보여서 **이 차이가 호출부에 안 드러난다** —
     * 그래서 여기 적어 둔다. 호출 빈도가 늘 자리면 iOS 비용을 먼저 생각해라.
     *
     * 지금 쓰는 곳은 [com.sloth.runveal.recording.RecordingJournal] 하나뿐이고, 한 러닝에 수십 줄
     * 수준이라 그 비용이 문제되지 않는다. **GPX는 이 함수를 쓰지 않는다** — 예전 주석이 "녹화 중
     * 포인트가 들어올 때마다 호출해 GPX를 이어붙인다"고 적어 뒀는데, 그 용도는 이미 아니고
     * iOS에서는 애초에 사실도 아니었다.
     *
     * 점 단위 저널처럼 **호출이 러닝 내내 쌓이는 용도를 iOS에 붙이게 되면** 그때 iOS 구현을
     * `NSFileHandle.seekToEndOfFile` 쪽으로 바꿔야 한다. 그 전에는 고칠 값이 안 된다.
     */
    fun append(relativePath: String, content: String)

    fun read(relativePath: String): String?

    fun delete(relativePath: String)

    fun exists(relativePath: String): Boolean
}
