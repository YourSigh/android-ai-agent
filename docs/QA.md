# Manual QA

- Settings: bottom model/vision/blocked-list fields stay above IME; Save is reachable by scrolling. API key masked; main settings screenshot blocked.
- Compact input helper: only appears with an editable anchor and visible IME; initial star is a background-free 18dp glyph in a 40dp touch area. Anchor to keyboard top-left, moving above the field only when their bounds overlap. Reply bars span the screen with 8dp side margins. Text follows the AI glyph and wraps, with three 16dp icons in 30dp targets at the far right. Heights are 44–112dp; capped text scrolls internally.
- IME latency: repeat show/hide 5 times; entry should appear promptly and vanish on close without tracking downward frames. Check full docked, compact-toolbar, floating IMEs and interrupted close/reopen; rotate with keyboard open and verify recovery. Confirm a hidden prewarmed window cannot intercept touches.
- Onboarding: dismiss keyboard without acknowledgement, reopen and check guide repeats; acknowledge with “知道了” or tap AI, reopen/restart and confirm it stays dismissed. Cramped screens must still show the star even if the guide does not fit.
- Floating chat: 304 × 390dp maximum, translucent backdrop; drag title, collapse/reopen and verify position and draft/reply persist. Open IME, verify field/send stay reachable; copy displayed reply and compare clipboard text. Touch underlying apps outside the small window.
- Global input: enable service and observer, enter fixture or other compatible app, focus bottom input; bar appears above input without stealing IME.
- Entry modes: switch ball/strip in settings; verify 42dp ball, 8dp strip with 20dp × 68dp touch area; inward swipe opens, long press drags; each mode restores its own side and position. Check Android back gesture still works outside the handle.
- Move/scroll/rotate: bar follows physical input bounds; disappears when focus is lost or insufficient space. Drag dog and check edge snapping.
- Generate/fill: configure provider and allow cloud, generate then fill. Exact text replaces draft; Send remains untouched.
- Stale request: change draft/focus/app during generation; old result cannot be filled. Switch to excluded app: overlays and frame cleared.
- Screenshot: enable local screenshots/debug bounds; capture baseline, change fixture color/text, capture again after one second; magenta ROI covers local change.
- Vision: only explicit ROI understanding uploads an eligible ROI; baseline full-screen region is refused. Non-vision model fails with clear message.
- Actions: fixture “verify click” changes target area; Back returns, action result is verified. Changed revision alone must not prove SetText success.
- Open apps: type “打开 Chrome” / “帮我打开微信” / “open com.android.chrome”; verify the actual foreground package. Partial/repeated names require selection. Missing, uninstalled and excluded targets show clear messages without launching. No cloud configuration is needed for local commands. General model output must not execute actions.
- Lifecycle: stop/unbind/restart/rotation; no leftover windows. Network timeout/key error displays error; cancelled response does not update a new context.
- Embedded: service disabled, configure model and allow cloud, embedded page generates and fills its own draft.
- Test Android 11–13 screenshot fallback and Android 14+ window screenshots separately. Test at least one real device and multiple IMEs before claiming universal support.
