plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.jaysay.coursetable"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.jaysay.coursetable"
        minSdk = 26
        targetSdk = 35
        versionCode = 173
        versionName = "3.4.53"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    androidResources {
        // 仅保留中文语言资源（无英文资源，避免误导性裁剪配置）。
        localeFilters += listOf("zh")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
        // Macrobenchmark 目标变体：接近 Release 的 R8 配置，debuggable=false。
        // 不参与常规构建与发布（assembleDebug/assembleRelease 不受影响），
        // 仅由 benchmarks/macrobenchmark 模块在真机测量时组装。
        create("benchmark") {
            applicationIdSuffix = ".benchmark"
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            matchingFallbacks += listOf("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += setOf(
            // Unused language matching dictionaries, sampling tables and drawing metadata.
            "org/apache/commons/codec/language/**",
            "assets/org/apache/commons/math3/**",
            "org/apache/poi/sl/draw/geom/presetShapeDefinitions.xml",
            "font_metrics.properties",
            "META-INF/DEPENDENCIES",
            "META-INF/LICENSE",
            "META-INF/LICENSE.txt",
            "META-INF/NOTICE",
            "META-INF/NOTICE.txt"
        )
    }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

composeCompiler {
    stabilityConfigurationFiles.add(layout.projectDirectory.file("compose_stability.conf"))
    if (providers.gradleProperty("composeReports").orNull?.toBooleanStrictOrNull() == true) {
        reportsDestination.set(layout.buildDirectory.dir("compose_compiler"))
        metricsDestination.set(layout.buildDirectory.dir("compose_compiler"))
    }
}

tasks.withType<JavaCompile>().configureEach {
    // 源码编码在编译任务中声明，避免修改整个 Gradle JVM 的默认文件系统编码。
    options.encoding = "UTF-8"
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    // `.xlsx` 使用轻量 MinimalXlsxReader；Apache POI 仅保留用于旧版 `.xls`（OLE2/BIFF8）。
    implementation(libs.apache.poi)
    testImplementation(libs.apache.poi.ooxml)
    androidTestImplementation(libs.apache.poi.ooxml)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)

    androidTestImplementation(composeBom)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

/* Build the bounded inference core without a plugin, network access or prebuilt binaries.
 * CI requests it explicitly. Machines without Rust/NDK can still build the original readers.
 */
val isWindows = System.getProperty("os.name").startsWith("Windows")
val host = when {
    isWindows -> "windows-x86_64"
    System.getProperty("os.name").startsWith("Mac") -> "darwin-x86_64"
    else -> "linux-x86_64"
}
val suffix = if (isWindows) ".exe" else ""
val toolRoot = rootProject.file("../.build-tools/rust")
val localRust = toolRoot.resolve("cargo/bin/rustc$suffix")
val ndk = androidComponents.sdkComponents.sdkDirectory.get().asFile.resolve("ndk/28.2.13676358")
val clang = ndk.resolve("toolchains/llvm/prebuilt/$host/bin/clang$suffix")
val withRust = providers.gradleProperty("offlineGrid").orNull?.toBooleanStrict()
    ?: (localRust.isFile && clang.isFile)

if (withRust) {
    val nativeDir = layout.buildDirectory.dir("generated/offlineGrid")
    android.sourceSets.getByName("main").jniLibs.srcDir(nativeDir)
    val source = rootProject.file("offline-import/src/lib.rs")
    val bridge = rootProject.file("offline-import/bridge.c")
    listOf(
        Triple("arm64-v8a", "aarch64-linux-android", "aarch64-linux-android"),
        Triple("armeabi-v7a", "armv7-linux-androideabi", "armv7a-linux-androideabi"),
        Triple("x86", "i686-linux-android", "i686-linux-android"),
        Triple("x86_64", "x86_64-linux-android", "x86_64-linux-android")
    ).forEach { (abi, target, llvmTarget) ->
        val archive = layout.buildDirectory.file("offlineGrid/$abi/libgrid.a").get().asFile
        val library = nativeDir.get().file("$abi/liboffline_grid.so").asFile
        val compile = tasks.register<Exec>("compileGrid_$abi") {
            inputs.file(source)
            inputs.property("target", target)
            outputs.file(archive)
            doFirst { archive.parentFile.mkdirs() }
            if (localRust.isFile) {
                environment("RUSTUP_HOME", toolRoot.resolve("rustup").absolutePath)
                environment("CARGO_HOME", toolRoot.resolve("cargo").absolutePath)
            }
            commandLine(if (localRust.isFile) localRust.absolutePath else "rustc", "--edition=2021",
                "--crate-type=staticlib", "-Cpanic=abort", "-Copt-level=z", "-Clto=fat",
                "-Ccodegen-units=1", "--target", target, source, "-o", archive)
        }
        val link = tasks.register<Exec>("linkGrid_$abi") {
            dependsOn(compile)
            inputs.files(bridge, archive)
            outputs.file(library)
            doFirst { library.parentFile.mkdirs() }
            commandLine(clang, "--target=${llvmTarget}26", "-fPIC", "-Oz", "-shared",
                "-Wl,--gc-sections,-z,max-page-size=16384,--no-undefined,--exclude-libs,ALL",
                "-s", bridge, archive, "-o", library)
        }
        tasks.named("preBuild") { dependsOn(link) }
    }
}

tasks.withType<Test>().configureEach {
    providers.gradleProperty("gridHostLibrary").orNull?.let { path ->
        systemProperty("java.library.path", file(path).absolutePath)
        systemProperty("testOfflineGrid", "true")
    }
}
