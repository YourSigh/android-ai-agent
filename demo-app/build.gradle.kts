import java.util.Properties

plugins { id("com.android.application"); kotlin("android"); id("org.jetbrains.kotlin.plugin.compose") }
val releaseSigningFile = rootProject.file("signing.local.properties")
val releaseSigning = Properties().apply {
  if (releaseSigningFile.exists()) releaseSigningFile.inputStream().use { load(it) }
}
android {
  namespace = "dev.agent.demo"
  compileSdk = 36
  defaultConfig { minSdk = 30; applicationId = "dev.agent.demo"; targetSdk = 36; versionCode = 7; versionName = "0.1.6"; testInstrumentationRunner = "dev.agent.demo.UiSmokeInstrumentation" }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
  buildFeatures { compose = true; buildConfig = true }
  kotlinOptions { jvmTarget = "17" }
  signingConfigs {
    if (releaseSigningFile.exists()) create("release") {
      storeFile = rootProject.file(requireNotNull(releaseSigning.getProperty("storeFile")))
      storePassword = requireNotNull(releaseSigning.getProperty("storePassword"))
      keyAlias = requireNotNull(releaseSigning.getProperty("keyAlias"))
      keyPassword = requireNotNull(releaseSigning.getProperty("keyPassword"))
    }
  }
  buildTypes {
    getByName("release") {
      isDebuggable = false
      if (releaseSigningFile.exists()) signingConfig = signingConfigs.getByName("release")
    }
  }
}
dependencies {
  implementation(project(":agent-runtime"))
  implementation(project(":providers"))
  implementation(project(":ai-suggestion"))
  implementation(project(":perception-core"))
  implementation(project(":agent-core"))
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
  implementation("androidx.core:core-ktx:1.16.0")
  implementation(platform("androidx.compose:compose-bom:2025.04.01"))
  implementation("androidx.compose.ui:ui")
  implementation("androidx.compose.foundation:foundation")
  implementation("androidx.compose.material3:material3")
  implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
  implementation("androidx.activity:activity-compose:1.10.1")
  testImplementation("junit:junit:4.13.2")
}

// A release APK must never silently fall back to an unsigned or debug-signed build.
tasks.matching { it.name == "packageRelease" }.configureEach {
  doFirst { check(releaseSigningFile.exists()) { "Release signing missing. See docs/RELEASE.md." } }
}
