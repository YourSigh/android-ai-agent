plugins { id("com.android.library"); kotlin("android") }
android {
  namespace = "dev.agent.agentruntime"
  compileSdk = 36
  defaultConfig { minSdk = 30 }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
  kotlinOptions { jvmTarget = "17" }
}
dependencies {
  api(project(":agent-core"))
  api(project(":perception-core"))
  api(project(":ai-suggestion"))
  api(project(":providers"))
  api(project(":android-perception"))
  api(project(":android-action"))
  api(project(":android-overlay"))
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
  implementation("androidx.core:core-ktx:1.16.0")
  testImplementation("junit:junit:4.13.2")
}
