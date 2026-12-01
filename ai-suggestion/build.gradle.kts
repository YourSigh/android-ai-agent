plugins { kotlin("jvm") }
kotlin { jvmToolchain(17) }
dependencies {
  implementation(project(":agent-core"))
  implementation(project(":perception-core"))
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
  testImplementation("junit:junit:4.13.2")
}
