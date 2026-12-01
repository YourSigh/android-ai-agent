# Signed release APK

This is a native Gradle project. Expo / EAS is not required for signing.

```sh
JAVA_HOME=$(/usr/libexec/java_home -v 17) ./gradlew :demo-app:assembleRelease
```

Output: `demo-app/build/outputs/apk/release/demo-app-release.apk`. Current distribution copy: `releases/android-ai-agent-0.1.5-release.apk` (versionCode 6), using the same certificate as the archived 0.1.3 release.

Local signing files (both excluded from Git):

- `.signing/release.jks`: independent RSA release signing key.
- `signing.local.properties`: keystore path, alias and generated passwords; mode 600.

Back up both files privately. Do not share them with APK recipients. All updates of this locally distributed app must retain this key and increase versionCode. Do not regenerate the key for each build.

For another checkout, restore both private files, or create your own keystore and configure `storeFile`, `storePassword`, `keyAlias`, `keyPassword` in `signing.local.properties`. Gradle loads this local configuration. Release APK packaging fails when it is absent; library-only builds and debug builds do not need it.

Debug and release currently share application ID `dev.agent.demo` but use different certificates. The release APK cannot update an existing debug installation. Remove the debug version first only after preserving any wanted settings; uninstall removes local app data. Existing releases signed with the same release key can be updated normally.

This release is signed and non-debuggable; the runtime remains V0 and retains its developer/demo entry points. Signing does not imply all device compatibility or store publication checks have been completed.
