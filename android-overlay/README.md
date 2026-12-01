# android-overlay

Compose accessibility overlay with non-focusable input companion and mascot entry.

The input companion stays collapsed to a non-focusable 40dp touch target with an 18dp background-free star while an eligible field and keyboard are visible. It anchors near the keyboard's top-left and avoids editable bounds; explicit generation opens a scrollable translucent reply bar that spans the screen with 8dp side margins, wrapped text and three compact right-side icon actions (44–112dp high). First-use acknowledgement is persisted only by an explicit acknowledgement/star tap.

Keyboard signals bypass context scanning. One prewarmed window is reused across keyboard sessions, identical layout updates are skipped, and a closing IME hides the helper instead of moving it down.

While the helper is eligible, a cancellable 32ms check reads only system IME visibility off the main thread. This handles devices where accessibility overlays receive no IME animation callbacks. Closing visibility is latched until the next keyboard appearance; geometry is a fallback. No polling of screenshots or app trees is added.

Chat uses a translucent 304 × 390dp maximum window, a draggable title, saved position, keyboard avoidance and explicit clipboard copy. Collapsing keeps the host's draft and last reply.
