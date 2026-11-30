plugins {
    id("rolla.android.library")
    id("rolla.android.hilt")
    // SyncPairingStoreTest: androidx.core.util.AtomicFile logs through android.util.Log.
    id("rolla.android.robolectric")
}

android {
    namespace = "com.rolla.musicplayer.core.sync"
    // The instrumentation APK targets what the app targets (34), so the LAN probe sees the app's network rules.
    testOptions {
        targetSdk = 34
    }
}

dependencies {
    implementation(project(":core:model"))
    // TagSyncEngine: CustomTagRepository.exportLists and TagSyncRepository.applySyncResult.
    implementation(project(":core:data"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    // androidx.core.util.AtomicFile for the pairing file.
    implementation(libs.androidx.core.ktx)
    // TagSyncWorker: the 15-minute background check while paired.
    implementation(libs.androidx.work.runtime.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(project(":core:testing"))
    testImplementation(libs.androidx.work.testing)

    androidTestImplementation(libs.androidx.junit)
    // Brings androidx.test:runner (AndroidJUnitRunner) into the test APK, as in :core:database.
    androidTestImplementation(libs.androidx.espresso.core)
}
