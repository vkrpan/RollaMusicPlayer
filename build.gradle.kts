// Top-level build file — plugin declarations + project-wide tooling configuration.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
    // Baseline Profile consumer/producer plugin (applied in app/build.gradle.kts and
    // baselineprofile/build.gradle.kts); declared here (apply false) to put it on the classpath.
    alias(libs.plugins.androidx.baselineprofile) apply false
    // detekt is applied per-module via the rolla.static.analysis convention plugin;
    // declaring it here (apply false) puts the plugin jar on the classpath for subprojects.
    alias(libs.plugins.detekt) apply false
    // Spotless is applied at root so it can target all *.kt / *.gradle.kts files at once.
    alias(libs.plugins.spotless)
}

// ── Spotless / ktlint formatting ────────────────────────────────────────────
spotless {
    kotlin {
        target("**/*.kt")
        // Exclude build outputs, Gradle cache, and scaffolding placeholder files.
        // Placeholder.kt files contain only a package declaration (no declarations)
        // which triggers ktlint's no-empty-file rule; they will be replaced by
        // real code by feature agents and will be automatically included then.
        targetExclude("**/build/**", "**/.gradle/**", "**/Placeholder.kt")
        ktlint("1.2.1").editorConfigOverride(
            mapOf("ktlint_standard_function-naming" to "disabled"),
        )
    }
    kotlinGradle {
        target("**/*.gradle.kts")
        targetExclude("**/build/**")
        ktlint("1.2.1")
    }
}

// ── Privacy first, LAN sync only: network imports ────────────────────────────
// HTTP client libraries and analytics stay forbidden in every file. JDK networking (java.net / javax.net) is allowed
// only in :core:sync (its paths start with core/sync/src/), which talks to YoutubePlaylistService on the LAN.
val forbiddenImports =
    listOf(
        "retrofit2",
        "okhttp3",
        "com.google.firebase",
        "io.ktor.client",
    )
val jdkNetworkImports = listOf("java.net.", "javax.net.")
val jdkNetworkAllowedPathPrefix = "core/sync/src/"

tasks.register("checkNoNetwork") {
    group = "verification"
    description =
        "Fails the build on any network library import, or on a java.net/javax.net import outside core/sync/src/"
    doLast {
        val offenders =
            fileTree(rootDir) {
                include("**/*.kt")
                exclude("**/build/**", "**/.gradle/**")
            }.flatMap { f ->
                val relativePath = f.relativeTo(rootDir).invariantSeparatorsPath
                val jdkNetworkAllowed = relativePath.startsWith(jdkNetworkAllowedPathPrefix)
                f.readLines().mapIndexedNotNull { i, line ->
                    val forbiddenLibrary = forbiddenImports.any { lib -> line.contains("import $lib") }
                    val jdkNetwork = jdkNetworkImports.any { pkg -> line.contains("import $pkg") }
                    if (forbiddenLibrary || (jdkNetwork && !jdkNetworkAllowed)) {
                        "$relativePath:${i + 1}: $line"
                    } else {
                        null
                    }
                }
            }
        require(offenders.isEmpty()) {
            "Network import outside the allowed scope (Privacy first, LAN sync only; java.net/javax.net only under " +
                "$jdkNetworkAllowedPathPrefix):\n" + offenders.joinToString("\n")
        }
    }
}

// Wire checkNoNetwork into the root-level check lifecycle task.
// The base plugin is applied explicitly to ensure the check task exists at root
// so `./gradlew check` runs checkNoNetwork in addition to all subproject checks.
apply(plugin = "base")
tasks.named("check") {
    dependsOn("checkNoNetwork")
}
