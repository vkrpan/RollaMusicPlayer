import com.android.build.api.artifact.SingleArtifact
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import java.util.Properties

plugins {
    id("rolla.android.application")
    id("rolla.android.hilt")
    id("rolla.android.robolectric")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.androidx.baselineprofile)
}

// ── Release signing (reading side only) ─────────────────────────────────────────────────────
// The keystore + credentials are provisioned locally and NEVER committed: `local.properties` and
// `keystore/*.jks` are gitignored (see .gitignore's "Local configuration" / "Keystore" sections).
// This block only *reads* four well-known keys -- RELEASE_STORE_FILE, RELEASE_STORE_PASSWORD,
// RELEASE_KEY_ALIAS, RELEASE_KEY_PASSWORD -- first from `local.properties`, falling back to
// same-named environment variables (for CI signing without a checked-in properties file).
// Passwords are read into memory only; never printed/logged. If any of the four is missing, the
// `release` build type is left WITHOUT a signingConfig (an explicit unsigned build + a Gradle
// warning) rather than silently falling back to debug signing -- an unsigned release APK is
// obviously unsigned and safe to spot; a debug-signed one looks legitimate and is the real footgun.
val localProperties =
    Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.exists()) {
            file.inputStream().use(::load)
        }
    }

fun releaseSigningProperty(key: String): String? = (localProperties.getProperty(key) ?: System.getenv(key))?.takeIf(String::isNotBlank)

val releaseStoreFile = releaseSigningProperty("RELEASE_STORE_FILE")
val releaseStorePassword = releaseSigningProperty("RELEASE_STORE_PASSWORD")
val releaseKeyAlias = releaseSigningProperty("RELEASE_KEY_ALIAS")
val releaseKeyPassword = releaseSigningProperty("RELEASE_KEY_PASSWORD")
val hasReleaseSigningConfig =
    releaseStoreFile != null && releaseStorePassword != null &&
        releaseKeyAlias != null && releaseKeyPassword != null

if (!hasReleaseSigningConfig) {
    logger.warn("release keystore not configured — building unsigned")
}

android {
    namespace = "com.rolla.musicplayer"
    defaultConfig {
        applicationId = "com.rolla.musicplayer"
    }
    buildFeatures {
        compose = true
    }
    if (hasReleaseSigningConfig) {
        signingConfigs {
            create("release") {
                // rootProject.file: RELEASE_STORE_FILE is documented as repo-root-relative (e.g.
                // "keystore/rolla-release.jks"); plain file(...) would resolve against app/.
                storeFile = rootProject.file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }
    buildTypes {
        // Minified + shrunk release build, signed with the release keystore when local.properties
        // (or env vars -- see the signing block above) provide one; unsigned + a build-time warning
        // otherwise. Keep rules live in proguard-rules.pro; see that file's header for the
        // per-library rationale (kotlinx-serialization route classes and jaudiotagger need explicit
        // rules; Media3/Room/Hilt/Glance ship their own consumer rules and are verified post-build
        // instead of duplicated here).
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseSigningConfig) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        // A release-like, non-debuggable build for Macrobenchmark/Baseline Profile generation to
        // drive (see .claude/skills/generate-baseline-profile/SKILL.md). Deliberately keeps debug
        // signing (benchmarking doesn't need/want the release keystore); everything else
        // (minification, shrinking, proguard rules) is inherited from `release` via initWith.
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isDebuggable = false
        }
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(project(":core:data"))
    implementation(project(":core:media"))
    implementation(project(":core:permissions"))
    implementation(project(":core:sync"))
    implementation(project(":feature:library"))
    implementation(project(":feature:search"))
    implementation(project(":feature:player"))
    implementation(project(":feature:equalizer"))
    implementation(project(":feature:playlists"))
    implementation(project(":feature:tageditor"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:widget"))

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.coil)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.profileinstaller)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
    testImplementation(project(":core:testing"))
    // ManageTagsDestinationsTest builds ManageCustomTagsViewModel from fakes; its constructor takes RollaTagsFileIo.
    testImplementation(project(":core:tagio"))

    // Producer module: generates/bundles the Baseline Profile consumed by `benchmark`/`release`.
    baselineProfile(project(":baselineprofile"))
}

// ── Privacy first, LAN sync only: the release manifest carries exactly these permissions ──
// Copied from the merged release manifest on 2026-11-17, plus INTERNET (declared by :core:sync for LAN tag sync with
// YoutubePlaylistService and nothing else) and POST_NOTIFICATIONS (declared by :core:sync for the tag sync file-update
// notification; the user's call, 2026-11-26). Any other permission a dependency merges in fails the build; adding one
// is a deliberate edit here, never a side effect.
val allowedReleasePermissions =
    setOf(
        "android.permission.WRITE_EXTERNAL_STORAGE",
        "android.permission.READ_EXTERNAL_STORAGE",
        "android.permission.WAKE_LOCK",
        "android.permission.FOREGROUND_SERVICE",
        "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
        "android.permission.READ_MEDIA_AUDIO",
        "android.permission.RECEIVE_BOOT_COMPLETED",
        "com.rolla.musicplayer.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
        "android.permission.INTERNET",
        "android.permission.POST_NOTIFICATIONS",
        // 2026-11-26: declared by :core:sync for automatic tag sync's Wi-Fi check and WorkManager's unmetered
        // constraint.
        "android.permission.ACCESS_NETWORK_STATE",
    )

// Wired via the Variant API (SingleArtifact.MERGED_MANIFEST) rather than a hardcoded
// build/intermediates path, so it (a) survives AGP output-layout changes across versions and
// (b) is correctly task-dependency-wired -- Gradle infers the manifest-merge task dependency
// straight from the Provider<RegularFile>, no explicit dependsOn needed.
androidComponents {
    // :app's Robolectric tests host composables in the androidx ComponentActivity, which only the debug variant's
    // manifest declares (debugImplementation ui-test-manifest; it must never ship in release). JVM tests compile the
    // same sources in every variant, so they run on debug only rather than failing on release/benchmark.
    beforeVariants(selector().all()) { variantBuilder ->
        if (variantBuilder.buildType != "debug") variantBuilder.enableUnitTest = false
    }
    onVariants(selector().withBuildType("release")) { variant ->
        val mergedManifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
        tasks.register("checkReleaseManifestPermissions") {
            group = "verification"
            description =
                "Fails the build if the release merged manifest declares any permission outside " +
                "allowedReleasePermissions (Privacy first, LAN sync only)."
            inputs.file(mergedManifest)
            inputs.property("allowedReleasePermissions", allowedReleasePermissions.sorted())
            val marker = layout.buildDirectory.file("checkReleaseManifestPermissions/verified.txt")
            outputs.file(marker)
            doLast {
                val androidNs = "http://schemas.android.com/apk/res/android"
                val document =
                    javax.xml.parsers.DocumentBuilderFactory
                        .newInstance()
                        .apply { isNamespaceAware = true }
                        .newDocumentBuilder()
                        .parse(mergedManifest.get().asFile)
                val declared =
                    listOf("uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m").flatMap { tag ->
                        val nodes = document.getElementsByTagName(tag)
                        (0 until nodes.length).map { i ->
                            (nodes.item(i) as org.w3c.dom.Element).getAttributeNS(androidNs, "name")
                        }
                    }
                val offenders = declared.filterNot(allowedReleasePermissions::contains).distinct().sorted()
                require(offenders.isEmpty()) {
                    "Unexpected permission(s) in the release manifest: $offenders (allowed: Privacy first, LAN sync only)"
                }
                val markerFile = marker.get().asFile
                markerFile.parentFile.mkdirs()
                markerFile.writeText("OK — release manifest permissions: ${declared.distinct().sorted()}\n")
            }
        }
    }
}

// ── Privacy first, LAN sync only: no network library in the release runtime classpath ──
// The root checkNoNetwork scans our own imports; this scans what ships. Every module in the release runtime graph whose
// group is in forbiddenNetworkLibraryGroups (or a subgroup of one) fails the build, with one exact exception:
// com.squareup.okhttp3:okhttp when every module that depends on it is Coil (group io.coil-kt). Coil 2 depends on OkHttp
// for its http(s) fetcher; the app never loads an image from the network (RollaApp's ImageLoader refuses http(s) data
// with NetworkImageRefusedInterceptor), and the LAN tag sync uses the platform's HttpsURLConnection in :core:sync. Any
// other OkHttp module, or OkHttp required by anything but Coil (one of our modules included), fails. Okio
// (com.squareup.okio) is not a network library and is not listed.
val forbiddenNetworkLibraryGroups =
    listOf(
        "com.squareup.retrofit2",
        "com.squareup.okhttp3",
        "io.ktor",
        "com.google.firebase",
        "com.android.volley",
        "org.apache.httpcomponents",
    )
val coilOkHttpException = "com.squareup.okhttp3:okhttp"
val coilGroup = "io.coil-kt"

// Registered from the release variant, whose runtimeConfiguration is the release runtime classpath (AGP creates it
// after this script runs, so it cannot be looked up by name here). No declared outputs: the task runs on every build
// (resolving the graph is cheap), so it is never skipped as up to date against a changed dependency graph.
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val releaseRuntimeGraph = variant.runtimeConfiguration.incoming.resolutionResult.rootComponent
        tasks.register("checkReleaseNetworkLibraries") {
            group = "verification"
            description =
                "Fails the build if the release runtime classpath holds a network library " +
                "(Privacy first, LAN sync only; only Coil's OkHttp is allowed)."
            doLast {
                val seen = mutableSetOf<ResolvedComponentResult>()
                val pending = ArrayDeque(listOf(releaseRuntimeGraph.get()))
                while (pending.isNotEmpty()) {
                    val component = pending.removeFirst()
                    if (seen.add(component)) {
                        component.dependencies
                            .filterIsInstance<ResolvedDependencyResult>()
                            .forEach { pending += it.selected }
                    }
                }
                val offenders =
                    seen.mapNotNull { component ->
                        val module = component.moduleVersion ?: return@mapNotNull null
                        val group = module.group
                        if (forbiddenNetworkLibraryGroups.none { group == it || group.startsWith("$it.") }) {
                            return@mapNotNull null
                        }
                        val requiredBy =
                            component.dependents.map { dependent ->
                                dependent.from.moduleVersion?.let { "${it.group}:${it.name}" }
                                    ?: dependent.from.id.displayName
                            }.distinct().sorted()
                        val coilOnly =
                            "${module.group}:${module.name}" == coilOkHttpException &&
                                requiredBy.isNotEmpty() && requiredBy.all { it.startsWith("$coilGroup:") }
                        val coordinates = "${module.group}:${module.name}:${module.version}"
                        if (coilOnly) null else "$coordinates (required by $requiredBy)"
                    }.sorted()
                require(offenders.isEmpty()) {
                    "Network library in the release runtime classpath: $offenders (Privacy first, LAN sync only: the " +
                        "only allowed one is $coilOkHttpException, and only when Coil ($coilGroup) alone requires it)"
                }
                val coilOkHttpVersions =
                    seen.mapNotNull { it.moduleVersion }.filter { "${it.group}:${it.name}" == coilOkHttpException }
                        .map { it.version }
                logger.lifecycle(
                    "Release runtime classpath: ${seen.size} components, no network library " +
                        "(allowed: $coilOkHttpException $coilOkHttpVersions, required by Coil only)",
                )
            }
        }
    }
}

// Wire into `:app:check` (and therefore the root `./gradlew check`, which runs the check task of
// every subproject), mirroring how the root-level checkNoNetwork is wired into the root `check`.
tasks.named("check") {
    dependsOn("checkReleaseManifestPermissions")
    dependsOn("checkReleaseNetworkLibraries")
}
