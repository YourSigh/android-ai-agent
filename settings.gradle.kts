pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories { google(); mavenCentral() } }
rootProject.name = "android-ai-agent"
include("perception-core", "agent-core", "ai-suggestion", "providers", "android-perception", "android-action", "android-overlay", "agent-runtime")
if (providers.gradleProperty("includeDemo").orNull != "false") include(":demo-app")
