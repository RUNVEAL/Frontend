package com.sloth.runveal.data.local

/**
 * "가본 길" 적립 상태를 **한 숫자로 접는** 계산. 공개 진입점은 [ExploredCoverageIndex.revision]이고,
 * 이 object는 그 순수 계산만 떼어 둔 것이다(테스트용).
 *
 * **러닝 종료 훅에 거는 대신 이 값을 비교하는 이유**: 적립이 바뀌는 경로가 여럿이다 — 러닝 종료,
 * Health Connect 가져오기, 기록 삭제 뒤 커버리지 재생성. 훅을 하나라도 빠뜨리면 **조용히 틀린
 * 그림이 남는다.** 값으로 비교하면 어느 경로로 바뀌어도 따라 잡히고, 안 바뀌면 다시 그리지 않는다.
 *
 * 총 길이 합 같은 단일 수치로는 부족하다 — 같은 총량에 **다른 분포**가 가능하다(A 구간의 커버리지를
 * B 구간으로 옮기면 합이 같다). 그래서 구간 ID와 커버리지 마스크를 **둘 다** 섞는다.
 */
internal object CoverageRevision {

    /** FNV-1a 64비트 — 짧고 구현이 같으면 플랫폼마다 같은 값이 나온다(Kotlin Long은 넘침이 감싼다). */
    private const val FNV_OFFSET_BASIS: Long = -3750763034362895579L // 0xcbf29ce484222325
    private const val FNV_PRIME: Long = 1099511628211L

    /**
     * [masksBySegment]는 `explored_segment`의 `segment_id → covered_mask`다.
     *
     * **맵 순회 순서에 기대지 않는다** — 항목별 해시를 합과 XOR로 모으므로 순서가 달라도 같은 값이
     * 나오고, 정렬을 하지 않아 구간이 수만 개여도 O(n)이다. 합만 쓰면 두 항목의 커버리지를 맞바꿔도
     * 같아질 수 있어 XOR을 같이 섞고, 개수까지 넣어 빈 항목이 생기거나 사라지는 것도 잡는다.
     */
    fun of(masksBySegment: Map<Long, String>): Long {
        var sum = 0L
        var xor = 0L
        var count = 0L
        for ((segmentId, mask) in masksBySegment) {
            val hash = hash(segmentId, mask)
            sum += hash
            xor = xor xor hash
            count++
        }
        var result = FNV_OFFSET_BASIS
        result = (result xor sum) * FNV_PRIME
        result = (result xor xor) * FNV_PRIME
        result = (result xor count) * FNV_PRIME
        return result
    }

    private fun hash(segmentId: Long, mask: String): Long {
        var hash = FNV_OFFSET_BASIS
        var remaining = segmentId
        repeat(Long.SIZE_BYTES) {
            hash = (hash xor (remaining and 0xFF)) * FNV_PRIME
            remaining = remaining ushr 8
        }
        for (char in mask) {
            hash = (hash xor char.code.toLong()) * FNV_PRIME
        }
        return hash
    }
}
