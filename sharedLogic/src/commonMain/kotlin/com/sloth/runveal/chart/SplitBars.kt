package com.sloth.runveal.chart

/**
 * 가장 느린 구간의 막대 길이 비율. 0으로 두면 막대가 사라져 "느렸다"가 아니라 "기록이 없다"로
 * 보이므로, 제일 느려도 이만큼은 그린다.
 */
const val SPLIT_BAR_MIN_RATIO: Double = 0.3

/**
 * 이 차이 이내면 같은 페이스로 본다(km당 초) — 라벨도 막대도 구분이 안 가는 수준이다.
 *
 * 분모가 정확히 0일 때만 평탄으로 치면, 범위가 0.3초인 기록에서 30~100%가 펼쳐져 **사실상 같은
 * 페이스인데 막대가 극단적으로 갈린다.** 양 플랫폼이 같은 값을 써야 같은 기록에서 같아 보이므로
 * 여기 한 곳에 둔다.
 */
const val SPLIT_PACE_EQUAL_TOLERANCE_SECONDS: Double = 1.0

/**
 * 구간 기록 막대를 그리는 데 필요한 것 전부. 호출부가 페이스를 다시 걸러 쓸 일이 없게 한 곳에서
 * 다 계산한다 — 양쪽 플랫폼이 각자 필터를 걸면 한쪽이 빼먹었을 때 **조용히** 갈린다(막대 길이는
 * 맞는데 강조만 엉뚱한 줄에 붙는 화면이 나온다).
 */
data class SplitBars(
    /** 막대 길이 비율([SPLIT_BAR_MIN_RATIO]~1.0). `null`은 "막대를 그리지 않음". 순서는 입력과 같다. */
    val ratios: List<Double?>,
    /** "가장 빠른 구간"으로 강조할 인덱스. 강조할 게 없으면 빈 집합. */
    val emphasizedIndices: Set<Int>,
)

/**
 * 구간 페이스(km당 초)로 막대 길이와 강조를 정한다.
 *
 * 길이는 **가장 느린 구간 [SPLIT_BAR_MIN_RATIO], 가장 빠른 구간 1.0이고 사이는 선형**이다
 * (시안 `구간기록 Graph Guide`). 역수(`가장 빠른 페이스 / 내 페이스`)로 잡으면 페이스 차이가
 * 작을 때 막대가 거의 다 꽉 차 보여 구간 비교가 안 된다.
 *
 * 예외 둘:
 * 1. **평탄한 기록**(유효 페이스 범위가 [SPLIT_PACE_EQUAL_TOLERANCE_SECONDS] 이내)은 전부 1.0이다.
 *    거기서 길이를 펼치면 눈에도 라벨에도 안 보이는 차이가 막대로만 과장된다.
 * 2. **페이스를 낼 수 없는 구간**은 `null`이다. 구간 거리는 항상 정확히 1km이므로([RunSplits]가
 *    마지막 자투리를 버린다) 이 길의 **유일한 방아쇠는 소요 시간이 0 이하**인 경우다 —
 *    타임스탬프가 같거나 거꾸로 간 GPX. 자투리 구간 대비는 필요 없다.
 *
 * 강조는 유효 페이스 중 가장 빠른 쪽(톨러런스 이내 동률 포함)에 붙는다. 다만 유효 구간이 둘 이상
 * 이면서 평탄하면 "가장 빠른 구간"이랄 게 없어 **강조하지 않고**, 유효 구간이 하나뿐이면 그게 곧
 * 가장 빠른 구간이라 **강조한다.** 무효 구간은 절대 강조하지 않는다 — 안 그리는 막대에 강조가
 * 붙고 실제로 가장 빠른 구간은 맨몸으로 남는다.
 */
fun splitBars(pacesSecondsPerKm: List<Double>): SplitBars {
    val validIndices = pacesSecondsPerKm.indices.filter { pacesSecondsPerKm[it].isValidPace() }
    if (validIndices.isEmpty()) {
        return SplitBars(ratios = pacesSecondsPerKm.map { null }, emphasizedIndices = emptySet())
    }

    // 가장 빠른 쪽·느린 쪽·강조 기준 **세 값 모두 유효 페이스에서만** 뽑는다.
    val validPaces = validIndices.map { pacesSecondsPerKm[it] }
    val fastest = validPaces.min()
    val slowest = validPaces.max()
    val isFlat = (slowest - fastest) <= SPLIT_PACE_EQUAL_TOLERANCE_SECONDS

    val ratios = pacesSecondsPerKm.map { pace ->
        when {
            !pace.isValidPace() -> null
            isFlat -> 1.0
            else -> SPLIT_BAR_MIN_RATIO +
                (1.0 - SPLIT_BAR_MIN_RATIO) * ((slowest - pace) / (slowest - fastest))
        }
    }

    val emphasizedIndices = when {
        // 혼자면 평탄 판정보다 먼저 본다 — 비교할 상대가 없는 것과 "다 같다"는 다르다.
        validIndices.size == 1 -> validIndices.toSet()
        isFlat -> emptySet()
        else -> validIndices
            .filter { pacesSecondsPerKm[it] - fastest <= SPLIT_PACE_EQUAL_TOLERANCE_SECONDS }
            .toSet()
    }

    return SplitBars(ratios = ratios, emphasizedIndices = emphasizedIndices)
}

/** 0 이하·NaN·무한은 페이스로 쓸 수 없다 — 예외 2의 그 경우다. */
private fun Double.isValidPace(): Boolean = isFinite() && this > 0.0
