plugins {
    id("rolla.android.feature")
    id("rolla.android.library.compose")
    id("rolla.android.robolectric")
}

android {
    namespace = "com.rolla.musicplayer.feature.tageditor"
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":core:media"))
    implementation(project(":core:model"))
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(project(":core:tagio"))
    // The "Pair with PC" screen: discovery (PcDiscovery) and pairing (TagSyncEngine). No java.net here: a typed
    // address is resolved inside :core:sync (PcDiscovery.discoverAt).
    implementation(project(":core:sync"))
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.core.ktx)
    implementation(libs.coil.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Offline, on-device ID3v2 / Vorbis comment / MP4 atom tag read-write.
    // No network stack: pulls in only okio (local I/O) at runtime — verified via
    // `:feature:tageditor:dependencies`. See build-tooling-agent report.
    implementation(libs.jaudiotagger)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
    testImplementation(project(":core:testing"))
}
