// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Lucas04-nhr

import hookprint.UpstreamSources
import java.util.Properties
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    // Open source licenses page: writes res/raw/aboutlibraries.json during the build
    alias(libs.plugins.aboutlibraries.android)
}

// The published package name. Installed copies could no longer be updated if it changed.
val appId = "top.lucas04.hyperpasskey"

// The hooks, the icons and the Xposed metadata stay where upstream has them, with the upstream package
// name, so that upstream commits can still be picked. The app is built from a copy with the name of this fork.
// Written while Gradle configures the project, outside build/, so that "clean" does not remove it.
val upstream: File = rootDir.resolve("out/upstream")
val hookPrint: String =
    UpstreamSources.prepare(rootDir.toPath(), projectDir.toPath().resolve("src/main/java"), upstream.toPath(), appId)
logger.lifecycle("Hook fingerprint: $hookPrint")

// Signing comes from the SIGNING_* environment variables (CI) or from signing.* in local.properties.
// Without either, the build falls back to the debug key.
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun signingValue(key: String, env: String): String? =
    System.getenv(env)?.takeIf { it.isNotBlank() }
        ?: localProps.getProperty("signing.$key")?.takeIf { it.isNotBlank() }
val signingStoreFile = signingValue("storeFile", "SIGNING_STORE_FILE")
    ?.replaceFirst(Regex("^~(?=/|$)"), System.getProperty("user.home"))

/** Copies the license texts from the repository root into the assets, for the licenses page. */
abstract class CopyLicenseTexts : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val texts: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Inject
    abstract val fileSystem: FileSystemOperations

    @TaskAction
    fun copyTexts() {
        fileSystem.sync {
            from(texts)
            into(outputDir.dir("licenses"))
        }
    }
}

androidComponents {
    onVariants { variant ->
        val copyTexts = tasks.register<CopyLicenseTexts>("copy${variant.name.replaceFirstChar { it.uppercase() }}LicenseTexts") {
            val repository = rootProject.layout.projectDirectory
            texts.from(listOf("LICENSE", "LICENSE-APACHE", "NOTICE").map { repository.file(it) })
        }
        variant.sources.assets?.addGeneratedSourceDirectory(copyTexts, CopyLicenseTexts::outputDir)
    }
}

android {
    namespace = appId
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }
    defaultConfig {
        applicationId = appId
        minSdk = 34
        targetSdk = 37
        versionCode = providers.environmentVariable("BUILD_VERSION_CODE").orNull?.toInt() ?: 1000
        // The next stable version, without a suffix. Raise it right after a release: every CI build that is
        // not stable is a nightly of this version (2.0.0-stable < 2.0.1-nightly < 2.0.1-stable).
        // Always three numbers: upstream tags have two (v1.6).
        // CI sets RELEASE_BUILD for version tags. Local builds end in "-debug".
        versionName = "2.0.1"
        val ci = providers.environmentVariable("GITHUB_ACTIONS").orNull == "true"
        val stable = providers.environmentVariable("RELEASE_BUILD").orNull == "true"
        versionNameSuffix = if (!ci) "-debug" else if (stable) "-stable" else "-nightly"
    }
    sourceSets.getByName("main") {
        this.java.directories.add(upstream.resolve("java").path)
        this.res.directories.add(upstream.resolve("res").path)
        this.resources.directories.add(upstream.resolve("resources").path)
    }
    signingConfigs {
        if (signingStoreFile != null) {
            create("local") {
                storeFile = file(signingStoreFile)
                storePassword = signingValue("storePassword", "SIGNING_STORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "SIGNING_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "SIGNING_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        getByName("release") {
            // R8: the mapping file is build/outputs/mapping/release/mapping.txt
            isMinifyEnabled = true
            isShrinkResources = true
            vcsInfo.include = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        if (signingStoreFile != null) {
            getByName("debug") { signingConfig = signingConfigs.getByName("local") }
            getByName("release") { signingConfig = signingConfigs.getByName("local") }
        }
    }
    buildFeatures {
        compose = true
    }
    compileOptions {
        // Keep Java and AGP's Kotlin target aligned with :ui and Miuix.
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
        disable += "BlockedPrivateApi"
    }
}
dependencies {
    implementation(project(":ui"))
    compileOnly(libs.libxposed.api)
    implementation(libs.libxposed.service)
    implementation(libs.aboutlibraries.core)
    testImplementation(libs.junit)
}
