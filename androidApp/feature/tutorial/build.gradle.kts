plugins {
    id("runveal.android.feature")
}

android {
    namespace = "com.sloth.runveal.feature.tutorial"
}

dependencies {
    implementation(project(":androidApp:core:designsystem"))
    implementation(project(":androidApp:core:map"))
    implementation(project(":androidApp:core:navigation"))
    // 튜토리얼은 홈 화면과 **같은 UI**를 보여줘야 한다(앱에서 본 적 없는 모양을 가르치면 안 된다).
    // 그래서 홈 오버레이(`ZoomedInMapOverlay`)를 그대로 가져다 쓴다 — 복사하면 홈이 바뀔 때 갈린다.
    implementation(project(":androidApp:feature:tab-home"))
    // 같은 이유로 코스 만들기 패널(`MakeCoursePanel`)·추천 결과의 조건 칩 줄도 그대로 가져다 쓴다.
    implementation(project(":androidApp:feature:course-recommend"))
    // TU_04의 러닝 오버레이(배지·범례·하단 패널)도 마찬가지다.
    implementation(project(":androidApp:feature:running"))
    implementation(project(":sharedLogic"))

    implementation(libs.androidx.navigation.compose)
    implementation(libs.compose.material3)
}
