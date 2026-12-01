# Validation — 2026-10-08 (Asia/Shanghai)

## Build and automated checks

Environment: JDK 17, Gradle 8.14.3, Kotlin 2.1.20, AGP 8.10.1, compileSdk 36.

Passed:

```sh
./gradlew :demo-app:assembleDebug lint :perception-core:test :agent-core:test :providers:test
./gradlew -PincludeDemo=false :agent-runtime:assembleRelease :android-perception:assembleRelease :android-action:assembleRelease :android-overlay:assembleRelease :agent-core:jar :perception-core:jar :ai-suggestion:jar :providers:jar
```

18 JVM tests passed (12 original plus 6 keyboard-gate/explicit-command tests). Coverage: unchanged/partial/resized screen diffs, adjacent-region merge, placement bounds, closing IME behavior, policy exclusion, explicit OpenApp command parsing, SetText verification, endpoint normalization/HTTPS, local TLS Chat Completions response, SSE parsing and stalled-request cancellation.

Android Lint: no errors. Warnings remain for pinned dependency updates, Android compatibility APIs, fixture text localization and optional KTX style suggestions. No blanket lint suppression or baseline.

## Initial emulator checks (0.1.0)

Pixel 9 Pro XL, Android 15 / API 35. Debug APK installed and launched.

- Home is a settings page, with empty manual model URL/API Key/model fields.
- Bottom model input moves above IME; Save can be reached by scrolling.
- Accessibility service enabled; observer starts and displays mascot on fixture screen.
- Fixture editable node produces non-focusable input suggestion bar; keyboard remains open.
- Local test suggestion is filled into the actual EditText via ACTION_SET_TEXT; send is not clicked.
- Debug input rectangle coordinates verified after correcting window-origin offsets.
- Chat overlay accepts typed input; the visible input and action stay accessible with the emulator keyboard toolbar. Docked/floating IME matrix and final automatic resize changes require more device QA.
- Runtime library builds without configuring demo-app.



## Not yet verified

- Real cloud provider responses (no user credentials were supplied); network protocol tests use a local HTTPS mock server.
- Real devices / OEM restrictions, third-party chat app fill compatibility, Android 11–13 screenshot fallback.
- Live VLM quality, long-running battery use, banking-app classification, broad IME and split-screen coverage.
- Full Expo Module: deliberately deferred; facade and Embedded Host are prepared.

Do not interpret compilation or fixture results as universal device/app compatibility. See QA.md for remaining manual cases.

## Signed release APK

`./gradlew :demo-app:assembleRelease lint :perception-core:test :agent-core:test :providers:test` passed. APK verified with Android SDK apksigner: v2 signature valid (supported on all target Android versions); manifest non-debuggable. Release certificate is distinct from debug signing. Local key/config are Git-ignored. Distribution copy: `releases/android-ai-agent-0.1.0-release.apk`. This signing check does not add device compatibility coverage.

## 0.1.1 UI update

- Shared navy/cyan/blue/purple theme for settings and chat; gradient outline and fill action on the input suggestion card.
- Countdown-sized 42dp mascot; real 8dp edge handle, 20dp × 68dp touch area, 320ms long press, inward swipe, separate persisted side/Y ratio. Narrow handle excludes Android back gestures only inside its touch area.
- Chat panel also avoids the emulator's compact IME toolbar and updates width on rotation.
- Release build, Lint (no errors), 12 JVM tests and demo-free runtime release build passed. `releases/android-ai-agent-0.1.1-release.apk`: versionCode 2, same release certificate as 0.1.0, valid v2 signature. Release manifest has no debuggable attribute (Android default: false).

Native device smoke runner on the API 35 emulator passed: mascot/strip dimensions, inward swipe opening, long-press movement, per-mode position restoration, input suggestion placement and retained focus, actual EditText SetText, invalidation after draft changes, settings model field/save reachability, chat input/send above the compact IME toolbar, and rotated mascot bounds. This emulator currently exposes a compact keyboard toolbar; full docked and floating keyboard combinations remain manual QA.

The smoke test requires a dedicated emulator with the fixture service enabled and blank API credentials. It preserves accessibility services through UiAutomation, rebinds the target service after instrumentation restarts the app, and enables IME display with a hardware keyboard. Screenshots use fixture data. The settings screenshot temporarily clears FLAG_SECURE only inside the test after confirming empty credentials; production retains screenshot protection.

```sh
./gradlew :demo-app:assembleDebug :demo-app:assembleDebugAndroidTest
adb install -r demo-app/build/outputs/apk/debug/demo-app-debug.apk
adb install -r demo-app/build/outputs/apk/androidTest/debug/demo-app-debug-androidTest.apk
adb shell am instrument -w dev.agent.demo.test/dev.agent.demo.UiSmokeInstrumentation
```



## 0.1.2 compact input helper and floating chat

Release/Debug builds, Android Lint (no errors), 12 JVM tests, demo-free runtime release build, and the updated native device smoke runner passed. `releases/android-ai-agent-0.1.2-release.apk` has versionCode 3, a valid v2 signature with the existing release certificate, and no debuggable attribute (default false).

- Countdown-sized chat window (304 × 390dp maximum) with translucent navy background, draggable title, saved position, persistent draft/last reply across collapse, and explicit clipboard copy.
- Input helper appears only while the keyboard and eligible input anchor exist. Default 44dp star uses a 23dp glyph. It follows the keyboard's left/top edge and moves above the editable field only when they would intersect. Reply card adapts from 76 to 120dp; full text remains scrollable. Icon actions are 18dp inside 36dp touch targets.
- First-use guide has a pointer toward the star. Only “知道了” or clicking the star persists acknowledgement. Closing the keyboard does not acknowledge the guide; it hides the helper and cancels input generation. Opening chat also cancels an outstanding input suggestion so the two surfaces do not receive each other's results.
- Device runner checks guide reappearance before acknowledgement, persisted acknowledgement flags and keyboard reentry, AI-click acknowledgement, star dimensions/focus, native exact SetText/stale invalidation, chat dimensions/drag/position restore, keyboard reachability and clipboard copy matching displayed local reply text. The test resets only fixture UI/entry preferences and disables cloud requests/screenshots; no live provider requests are made.


The keyboard coverage remains the API 35 emulator's compact IME toolbar. Full docked/floating IMEs, small split-screen layouts, real devices and third-party chat applications still require manual QA. Clipboard verification uses the locally displayed cloud-policy response, not an actual cloud-generated answer.

## 0.1.3 input layout, keyboard latency and local app launching

Release/Debug builds, Android Lint (no errors), 18 JVM tests and the demo-free runtime release build passed. New tests cover hiding on closing IME frames, geometry jitter, interrupted close/reopen, closing-signal latching, explicit Chinese/English/package commands and rejecting informational/negative/chained commands.

`releases/android-ai-agent-0.1.3-release.apk`: versionCode 4, existing release certificate, valid v2 signature, non-debuggable manifest. The test-only keyboard service and `QUERY_ALL_PACKAGES` are absent from the release. SHA-256: `eb58e30f8e30b58db110d6624fefd55135df66c8db1724c020e5154045b4d242`.

- Background-free 18dp star with a 40dp touch area. Translucent reply bar spans the available width with 8dp side margins; the heading is removed, text follows the AI icon and wraps, and three 16dp icons in 30dp targets sit at the right. Height is 44–112dp with internal scrolling after the cap.
- IME/focus signals bypass the coalesced tree scan; full trees are read off the UI thread with stale-publication protection. The prewarmed input window is reused, identical layouts are skipped, and hidden windows are untouchable. A cancellable check of global IME visibility runs every 32ms off the main thread only while the helper is eligible. No extra screenshot/app-tree polling was added. Closing is latched instead of following the downward animation. Rotation resets old keyboard geometry and hidden state.
- Settings fields explicitly bring themselves into view after focus/IME-height changes. Bottom input and Save reachability passed with both keyboard configurations.
- Explicit user commands such as “打开 Chrome” use a local installed-app catalog and OpenApp action; no model/cloud configuration is needed. Exact names/packages resolve directly, partial/ambiguous names display a picker. Missing/excluded apps return a clear result. Closing chat cancels pending lookup work. The model cannot execute its generated text, and the app list remains local.

Both native smoke runs passed on the API 35 emulator: a full docked test-APK InputMethodService and the original Gboard hardware-keyboard toolbar. The full keyboard is an actual system IME window with normal show/hide behavior, not mocked geometry; it is excluded from the production APK. Tests cover onboarding repetition/acknowledgement, background-free entry size/focus, full-width short and wrapped replies, native exact SetText/stale clearing, draggable chat/position restoration/copy, settings/chat keyboard reachability, ball/strip gestures, rotation, 5 repeated warm keyboard cycles and local app commands. Chrome was actually launched and verified as the foreground package through both direct matching and picker selection. A missing app and excluded Settings were not launched.

Measured warm cycles (milliseconds, debug emulator):

| Keyboard | IME signal → first pre-draw | Hide request → helper absent |
| --- | --- | --- |
| Full docked | 14, 17, 18, 18, 15 | 48, 154, 75, 37, 41 |
| Gboard toolbar | 17, 15, 18, 17, 14 | 69, 134, 91, 44, 87 |

An earlier full-keyboard run that waited for the accessibility window to disappear measured 245–277ms for hide. The new full-keyboard median is 48ms; toolbar median is 87ms. Show timings begin at the first received IME geometry signal and end at pre-draw, not physical display presentation. Hide timings include UiAutomation polling/IPC overhead; these are a small emulator sample, not device performance guarantees. Full-window renderer statistics include instrumentation and software/emulator GPU overhead, so no blanket claim of zero jank is made.

The final isolated five-cycle warm IME renderer sample contains 55 frames: P50 17ms, P90 18ms, P95 19ms, P99 20ms and zero frames marked “Slow UI thread”. Android's frame-deadline counter still labels 23/55 frames janky on this debug emulator; this is not a release/real-device performance result.

Reproduce the additional original-IME run with:

```sh
adb shell am instrument -w -e keyboard_mode original dev.agent.demo.test/dev.agent.demo.UiSmokeInstrumentation
```

The runner drains setup commands before continuing and restores the original IME before finishing. No real model credentials were used. Actual WeChat launching/fill, floating/OEM keyboards, real devices, release-device profiling and long-term battery cost of the scoped geometry checks remain unverified.

## 2026-11-16 · Blue/violet UI preview

- The final debug app and instrumentation APKs built with JDK 17. Lint and all 18 JVM tests passed. The pinned Gradle/AGP downloads could not finish in time, so verification used Gradle 9.0/AGP 8.12 in a temporary copy with identical source and dependency versions otherwise; the checkout's toolchain configuration was unchanged.
- Android 15/API 35 Pixel emulator: focused UI instrumentation passed with both Gboard and the full docked test IME. It exercised the compact three-icon reply bar with wrapping and exact draft fill, stale reply clearing, a focusable chat composer with send and copy, chat drag and remembered resize, rotation, five keyboard show/hide cycles, settings keyboard reachability, and synthetic custom-icon normalization/restore.
- Use `adb shell am instrument -w -e ui_only true dev.agent.demo.test/dev.agent.demo.UiSmokeInstrumentation` on a dedicated fixture emulator; add `-e keyboard_mode original` for its configured IME. The broader legacy runner was not counted as passed: on the fresh emulator, Chrome was observed in the foreground but the exact runtime success-status assertion timed out.
- No production provider, physical handset, OEM keyboard, or release APK was verified for this preview.

The icon-only follow-up replaced the green launch asset with the blue/violet adaptive icon (also used for the round icon and with a monochrome layer on Android 13+). Debug and app lint passed; the new mark was verified in the Android 15 Pixel app drawer, and focused Gboard UI passed after the emulator's System UI dialog was cleared. The new fill and region-recognition glyphs were visually checked. No changes to the user's default floating mascot.

## 2026-11-16 · 0.1.4 keyboard and page attachment

- Debug build, app lint and 23 JVM tests passed in the temporary cached build using the same source. The local HTTPS provider fixture asserts the selected vision model and the JPEG attachment payload. The repository's pinned toolchain was not changed.
- Focused Gboard instrumentation passed on Android 15: a synthetic page with 420 visible nodes before the editor retains the focused anchor and fills exactly the intended draft; the attachment chip defaults to text, arms for one question, and resets after send with an explicit offline permission diagnosis.
- API 34+ captures the selected application window on request. On Android 11–13, the fallback hides the assistant and refuses capture if the keyboard remains visible or the foreground window changes. No screenshot is sent on ordinary text questions.
- No user's WeChat, real provider account or physical Android device was accessed; app-specific compatibility and visual-model quality remain handset/provider checks.


## 2026-11-16 · 0.1.5 keyboard and automatic-on-send chat capture

- Compared the archived 0.1.3 standalone APK with the new code. The old normal-input path shows its star before chat is opened, expands on one press, and hides/reappears with the keyboard. The standalone archived APK has separate text chat and manual ROI routes; it is not the Countdown app's automatic screenshot route.
- Pinned Gradle 8.14.3/AGP 8.10.1: debug, instrumentation and signed release build passed. App lint passed (0 errors); 33 JVM tests passed, including IME reconfirmation with reused bounds, consent scope/change/revocation, legacy crop fallback, and mock HTTPS JPG request construction. The runtime-only AAR build passed with the demo excluded.
- Exact 0.1.5 Android 15 instrumentation with Gboard: five warm open/close cycles, 420-node focused editor and exact fill, stale reply cancellation, rotation, saved panel resize, no per-message attachment chip, text fallback with vision disabled, first deny/allow remembered, and repeat Send without the permission prompt. Screenshot capture advanced to the local-only loopback model transport. External synthetic text editor also showed the keyboard star with the service active. This test did not use real model credentials, WeChat, a physical phone, or API 30–33 hardware. Legacy crop geometry was tested on JVM only.
- XML generated by shell `uiautomator dump` may temporarily suppress accessibility services; that observation is not evidence that the on-device service connection itself failed. Use nonsuppressing instrumentation or separate exterior screenshots for this regression.
- The archived 0.1.3 release and new 0.1.5 release have the same certificate. An Android 15 installer upgrade with `adb install -r` succeeded without clearing data between those signed versions. The debug package has a separate, matching lineage for the previously sent debug 0.1.4 package.
