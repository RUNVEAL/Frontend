plugins {
    id("runveal.android.application")
    alias(libs.plugins.composeCompiler)
}

/*
 * Wear OS 앱. 폰 앱(`androidApp:app`)과 **별도 APK**지만 같은 applicationId를 쓴다 — Play가
 * 그래야 둘을 한 앱의 폰/워치 짝으로 보고 같이 배포한다. 따로 올리는 게 아니다.
 */
android {
    namespace = "com.sloth.runveal.wear"

    defaultConfig {
        applicationId = "com.sloth.runveal"

        /*
         * **폰(28)보다 높다.** Wear OS 3이 API 30이고, 그 아래(Wear OS 2)는 앱 구조 자체가 달라
         * 지원 대상이 아니다. Health Services도 30부터다 — 나중에 독립형으로 갈 때 필요하다.
         */
        minSdk = 30

        /*
         * 폰과 **같은 버전이어야 한다** — Play가 한 묶음으로 심사·배포하므로 버전이 어긋나면
         * 업로드가 막힌다. 폰 쪽은 local.properties/환경변수에서 읽는데, 여기서는 아직 서명·배포를
         * 붙이지 않아 리터럴로 둔다. 배포를 붙일 때 폰과 같은 방식으로 바꾼다.
         */
        versionCode = 1
        versionName = "1.2.0"
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    /*
     * 기록 로직은 폰과 **그대로 공유한다** — TrackRecorder·TrackFilter·RecordingJournal·GPX 생성·
     * SQLDelight DB가 전부 여기 있다. 워치에서 새로 짤 건 "좌표를 어디서 받아오나"뿐이다.
     */
    implementation(project(":sharedLogic"))

    /*
     * Wear Compose는 폰 Compose와 **다른 라이브러리**다. `androidx.wear.compose.material3`의
     * Button·Text는 폰 Material3의 그것과 다른 타입이라 섞어 쓰면 안 된다 — 둥근 화면과 작은
     * 터치 영역을 전제로 만들어진 쪽이다. 디자인시스템(`core:designsystem`)도 못 가져온다.
     */
    implementation(libs.androidx.wear.compose.material3)
    implementation(libs.androidx.wear.compose.foundation)
    implementation(libs.androidx.activity.compose)

    debugImplementation(libs.androidx.wear.toolingPreview)
    debugImplementation(libs.compose.uiTooling)
}
