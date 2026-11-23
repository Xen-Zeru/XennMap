import java.util.Properties
plugins { id("com.android.application") version "8.7.3" }
android {
    namespace = "com.xennmap.offlinesample"
    compileSdk = 35
    defaultConfig { applicationId = "com.xennmap.offlinesample.v2"; minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "feasibility-sample" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    sourceSets.getByName("main").assets.srcDir(providers.gradleProperty("sampleAssets").get())
}
dependencies { implementation("org.maplibre.gl:android-sdk:11.5.1") }

// Use the application's already-resolved versions rather than downloading older transitive variants.
val runtimeVersions = Properties().apply { rootProject.file("runtime-versions.properties").inputStream().use { load(it) } }
configurations.configureEach { resolutionStrategy.eachDependency {
    runtimeVersions.getProperty("${requested.group}/${requested.name}")?.let { useVersion(it) }
} }
