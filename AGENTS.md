# Repository guidelines

- Kotlin Android multi-module SDK. Keep Core JVM-only; never depend on demo-app from library modules.
- JDK 17, compileSdk 36, minSdk 30. Build with `./gradlew :demo-app:assembleDebug`.
- Check `./gradlew lint :perception-core:test :agent-core:test :providers:test`.
- Verify library-only builds with `./gradlew -PincludeDemo=false :agent-runtime:assembleRelease`.
- Do not embed API keys or endpoints copied from other projects. Users configure providers in settings.
- All observation/cloud/action paths must honor policies. Password nodes are excluded; automatic submission remains disabled.
- Input and overlay changes require emulator/device keyboard QA, stale-context checks and rotation checks.
- Never claim broad cross-app compatibility from fixture tests. Record unverified cases in docs/VALIDATION.md.
- Assets have separate provenance in NOTICE.md; code license does not confer image redistribution rights.
- Do not publish, deploy or migrate back into countdown unless explicitly requested.
