plugins {
    id("runveal.android.feature")
}

// design/images/* → Android drawable-xxxhdpi 리소스로 복사
apply(from = rootProject.file("gradle/runveal-images.gradle.kts"))

tasks.named("preBuild") {
    dependsOn("generateRunvealImages")
}

android {
    sourceSets["main"].res.srcDir(layout.buildDirectory.dir("generated/runvealImages/res").get())

    namespace = "com.sloth.runveal.feature.main"
}

dependencies {
    implementation(project(":androidApp:core:designsystem"))
    // 스플래시 로고 모션 — designsystem은 lottie를 implementation으로 들고 있어 전파되지 않는다.
    implementation(libs.lottie.compose)
    implementation(project(":androidApp:core:map"))
    implementation(project(":androidApp:core:navigation"))
    implementation(project(":androidApp:feature:home"))
    implementation(project(":androidApp:feature:sign"))
    implementation(project(":androidApp:feature:tutorial"))
    implementation(project(":sharedLogic"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.compose.material3)
}
