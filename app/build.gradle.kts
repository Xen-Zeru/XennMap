import java.security.MessageDigest
import java.util.Properties
import java.io.FileInputStream

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Release signing reads keystore.properties (gitignored). Without credentials,
// Gradle produces an explicitly unsigned APK; never fall back to the debug key.
val keystoreProperties = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) FileInputStream(f).use { load(it) }
}

android {
    namespace = "com.xennmap"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.xennmap"
        minSdk = 26
        targetSdk = 35
        versionCode = 7
        versionName = "1.0.5"

        testInstrumentationRunner = "com.xennmap.bathymetry.BathymetryRegressionInstrumentation"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (keystoreProperties.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties["storeFile"] as String)
                storePassword = keystoreProperties["storePassword"] as String
                keyAlias = keystoreProperties["keyAlias"] as String
                keyPassword = keystoreProperties["keyPassword"] as String
            }
        }
    }

    buildTypes {
        release {
            // Phones and tablets only: drops ~23 MB of x86/x86_64 MapLibre natives.
            // Debug builds keep every ABI so emulators still work.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (keystoreProperties.isNotEmpty()) {
                signingConfig = signingConfigs.getByName("release")
            }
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
        buildConfig = true
    }
    testOptions {
        // android.* stubs (e.g. Log) return defaults instead of throwing in JVM tests.
        unitTests.isReturnDefaultValues = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Run before producing a public artifact. Unsigned assembly remains available
// for build validation when the maintainer's private signing material is absent.
tasks.register("verifyReleaseSigning") {
    doLast {
        check(listOf("storeFile", "storePassword", "keyAlias", "keyPassword").all {
            !keystoreProperties.getProperty(it).isNullOrBlank()
        }) { "Release signing unavailable: configure the production identity in local keystore.properties. Do not publish an unsigned or debug-signed APK." }
        check(rootProject.file(keystoreProperties.getProperty("storeFile")).isFile) {
            "Release keystore file is missing. Restore the production identity retained for future updates."
        }
    }
}

dependencies {
    // Core / lifecycle
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.navigation.compose)

    // Dependency injection
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    // Persistence
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)

    // Background work
    implementation(libs.androidx.work.runtime.ktx)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)

    // Location
    implementation(libs.play.services.location)

    // Map (offline-capable, OpenStreetMap-based; no Google Maps tiles dependency)
    implementation(libs.maplibre.sdk)

    // JVM unit tests for navigation math (no device needed): ./gradlew testDebugUnitTest
    testImplementation(libs.junit)
}

// Large MBTiles remain ignored. Fail clearly on a fresh clone until the existing package is prepared.
val verifyBathymetryAssets by tasks.registering {
    val assetRoot = layout.projectDirectory.dir("src/main/assets")
    val manifest = assetRoot.file("bathymetry/bundled_manifest.json").asFile
    inputs.file(manifest)
    inputs.dir(assetRoot.dir("bathymetry"))
    doLast {
        val preparation = "Run: python3 gebco-pipeline/prepare_android_assets.py from the repository root."
        check(manifest.isFile) { "Missing GEBCO asset manifest. $preparation" }
        val parsed = groovy.json.JsonSlurper().parse(manifest) as Map<*, *>
        val entries = parsed["files"] as List<*>
        check(entries.size == 199) { "Incomplete GEBCO manifest. $preparation" }
        entries.forEach { raw ->
            val entry = raw as Map<*, *>
            val path = entry["path"] as String
            val asset = assetRoot.file(path).asFile
            check(asset.isFile && asset.length() == (entry["bytes"] as Number).toLong()) {
                "Missing or incomplete GEBCO asset: $path. $preparation"
            }
            val digest = MessageDigest.getInstance("SHA-256")
            asset.inputStream().use { input ->
                val buffer = ByteArray(65536)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            check(digest.digest().joinToString("") { "%02x".format(it) } == entry["sha256"]) {
                "GEBCO asset checksum mismatch: $path. $preparation"
            }
        }
    }
}
tasks.named("preBuild") { dependsOn(verifyBathymetryAssets) }

// The offline basemap is a release input: every manifest entry must exist and match.
val verifyBasemapAssets by tasks.registering {
    val assetRoot = layout.projectDirectory.dir("src/main/assets")
    val manifest = assetRoot.file("basemap/manifest.json").asFile
    inputs.file(manifest)
    inputs.dir(assetRoot.dir("basemap"))
    doLast {
        val preparation = "Run: python3 tools/basemap/generate_assets.py ... from the repository root."
        check(manifest.isFile) { "Missing basemap asset manifest. $preparation" }
        val parsed = groovy.json.JsonSlurper().parse(manifest) as Map<*, *>
        check((parsed["version"] as Number).toInt() == 1) { "Unsupported basemap manifest version. $preparation" }
        val database = parsed["database"] as Map<*, *>
        val entries = listOf(database) + (parsed["resources"] as List<*>)
        entries.forEach { raw ->
            val entry = raw as Map<*, *>
            val path = entry["asset"] as String
            check(path.startsWith("basemap/") && ".." !in path) { "Unsafe basemap asset path: $path" }
            val asset = assetRoot.file(path).asFile
            check(asset.isFile && asset.length() == (entry["bytes"] as Number).toLong()) {
                "Missing or incomplete basemap asset: $path. $preparation"
            }
            val digest = MessageDigest.getInstance("SHA-256")
            asset.inputStream().use { input ->
                val buffer = ByteArray(1024 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            check(digest.digest().joinToString("") { "%02x".format(it) } == entry["sha256"]) {
                "Basemap asset checksum mismatch: $path. $preparation"
            }
        }
        check((database["asset"] as String) == "basemap/ph/philippines.mbtiles") {
            "Unexpected basemap database path. $preparation"
        }
    }
}
tasks.named("preBuild") { dependsOn(verifyBasemapAssets) }
