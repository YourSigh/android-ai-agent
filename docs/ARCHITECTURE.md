# Runtime architecture

`Screen → Accessibility / Screenshot → Diff / ROI / ScreenState → AgentSession → Suggestion / Action → Verify`

Pure JVM: perception-core, agent-core, ai-suggestion, providers. Android: android-perception, android-action, android-overlay, agent-runtime. demo-app depends on the SDK; the SDK never depends on demo-app.

Global host: the system binds AgentAccessibilityService. The user explicitly starts observation. Events are conflated; nodes are re-read after layout settles. Input identity includes package/window/resource/path; suggestions bind to initial input text. Fill re-resolves the node and verifies resulting text. No automatic send.

IME geometry and focused-input identity bypass the coalesced context scanner. Full app trees are scanned off the UI thread; publication discards stale revisions. The input window is prewarmed/reused and identical layouts are skipped. A scoped 32ms visibility check reads only global IME insets while the helper is eligible, then hides it at the closing signal without chasing downward animation frames. It stops when hidden/chat is open/observation stops. A bounded visibility recheck restores the star if an IME reopens with the same window/coordinates without first removing its window. Settings fields explicitly bring themselves into view after focus and IME-height changes.

Explicit single-target OpenApp user commands are parsed locally, resolved against installed launcher apps and executed without model credentials. Ambiguous/partial names display a picker. The application catalog never enters a model prompt; model output is not executable. Launch requires interaction policy and is verified against the foreground package. Closing chat cancels pending lookup work; a dispatched launch collapses chat without cancelling itself.

Embedded host: accepts ScreenState from the host and uses the same SuggestionController without accessibility. A future Expo Module wraps this API; bitmaps and live nodes never cross JS.

Background screenshot work is optional, local-only, event-driven and throttled. Frames live only in memory; manual ROI recognition uploads just the chosen changed region. Chat is a separate path: a user Send may attach the current app only after an app + endpoint + text/vision model grant. Without a vision model it remains text chat. API 34+ uses the exact target application window; API 30–33 hides our overlays and keyboard and validates/crops the display image to the unobscured app window; invalid or changed windows are rejected, not silently replaced by the whole display. No chat screenshot is uploaded in response to keyboard or page events.

Policies independently gate observation, cloud upload and interaction. Password nodes are excluded. Unknown financial apps cannot be detected reliably by package heuristics; users configure deny lists. Generic click/back require explicit confirmation, and click on editable/submit-like targets is rejected by default.

Core artifacts are JAR; Android modules are AAR. Publish with dependency metadata or integrate Gradle projects; a single AAR does not embed all its dependencies.
