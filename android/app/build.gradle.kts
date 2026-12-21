import org.gradle.api.GradleException
import org.gradle.api.tasks.Exec

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.ferrumindustries.navee"
    compileSdk = 35
    ndkVersion = "27.2.12479018"

    defaultConfig {
        applicationId = "com.ferrumindustries.navee"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-alpha"
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    sourceSets.getByName("main").jniLibs.srcDir(layout.buildDirectory.dir("rustJniLibs"))
    packaging {
        jniLibs.useLegacyPackaging = false
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
    lint {
        abortOnError = true
        checkReleaseBuilds = false
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

// --- Rust engine -------------------------------------------------------------

val repoRoot: File = rootProject.projectDir.parentFile
val rustTarget = "aarch64-linux-android"
val androidApi = 26

val hostOs = System.getProperty("os.name").lowercase()
val ndkPrebuilt = when {
    hostOs.contains("win") -> "windows-x86_64"
    hostOs.contains("mac") -> "darwin-x86_64"
    else -> "linux-x86_64"
}
val ndkDir: String = System.getenv("ANDROID_NDK_HOME")
    ?: System.getenv("ANDROID_HOME")?.let { "$it/ndk/${android.ndkVersion}" }
    ?: ""
val clangName = if (ndkPrebuilt.startsWith("windows")) "clang.exe" else "clang"
val ndkClang = "$ndkDir/toolchains/llvm/prebuilt/$ndkPrebuilt/bin/$clangName"
val ndkSysroot = "$ndkDir/toolchains/llvm/prebuilt/$ndkPrebuilt/sysroot"
val rustSo = "$repoRoot/target/$rustTarget/release/libferrum_navee.so"

val cargoBuildArm64 = tasks.register<Exec>("cargoBuildArm64") {
    group = "rust"
    description = "Builds the read-only Rust engine for arm64-v8a."
    workingDir = repoRoot
    inputs.files(
        fileTree("$repoRoot/src") { include("**/*.rs") },
        "$repoRoot/Cargo.toml",
    )
    outputs.file(rustSo)
    doFirst {
        if (ndkDir.isEmpty() || !File(ndkClang).exists()) {
            throw GradleException(
                "Android NDK not found. Set ANDROID_NDK_HOME (NDK ${android.ndkVersion}) " +
                    "and run scripts/fetch-toolchain.sh. Looked for: $ndkClang",
            )
        }
    }
    environment("CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER", ndkClang)
    environment(
        "RUSTFLAGS",
        "-C link-arg=--target=$rustTarget$androidApi " +
            "-C link-arg=--sysroot=$ndkSysroot " +
            "-C link-arg=-Wl,-z,max-page-size=16384",
    )
    commandLine(
        "cargo",
        "build",
        "--release",
        "--target",
        rustTarget,
        "--no-default-features",
        "--features",
        "jni",
    )
}

val copyRustLib = tasks.register<Copy>("copyRustLib") {
    group = "rust"
    dependsOn(cargoBuildArm64)
    from(rustSo)
    into(layout.buildDirectory.dir("rustJniLibs/arm64-v8a"))
}

tasks.named("preBuild").configure { dependsOn(copyRustLib) }
