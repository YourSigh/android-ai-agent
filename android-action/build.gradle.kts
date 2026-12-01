plugins { id("com.android.library"); kotlin("android") }
android {
  namespace = "dev.agent.androidaction"
  compileSdk = 36
  defaultConfig { minSdk = 30 }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
  kotlinOptions { jvmTarget = "17" }
}
dependencies {
  implementation(project(":agent-core"))
  implementation(project(":perception-core"))
  implementation(project(":android-perception"))
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
  implementation("androidx.core:core-ktx:1.16.0")
  testImplementation("junit:junit:4.13.2")
}
