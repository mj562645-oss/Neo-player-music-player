# Dark-only theme, call-aware focus and mini-player swipes

## Appearance

Dark is the only supported and selectable theme. Legacy `LIGHT`, `SYSTEM` and unknown preference
strings decode to Dark; storing a theme selection writes Dark. The device's light/dark setting
cannot change the Compose scheme, launch window or system-bar icon appearance. The base canvas is
`#0E0E12`; existing Chameleon accent, artwork, glass materials and layouts remain. Light surface
branches have been removed, including the drawer/Settings selector options. White transport buttons
and artwork highlights are intentional foreground controls, not light-theme fallbacks.

## Playback ownership

The primary ExoPlayer uses `USAGE_MEDIA` / `CONTENT_TYPE_MUSIC` with Media3 automatic focus handling
disabled. A single service-owned AudioFocusRequest handles both the primary and crossfade deck.
`willPauseWhenDucked=true` requests callbacks rather than Android's automatic notification ducking;
non-call LOSS, LOSS_TRANSIENT and MAY_DUCK callbacks do not change transport, volume or resume intent.
The gaining app's usage is **not** available in an ordinary audio-focus callback.

Call evidence comes from AudioManager's RINGTONE, IN_CALL and IN_COMMUNICATION modes (including VoIP)
and, when granted, TelephonyManager RINGING/OFFHOOK state. Mode callbacks run on API 31+; a 500ms
service-owned poll also covers older devices, telephony transitions and permission changes. The
optional Phone-state permission is requested only by tapping **Enable incoming-call detection** in
Settings → Playback. It is not needed for media scanning or basic audio-mode detection. We do not
request call log, microphone, phone-number or call-control permissions, or inspect callers.

A call pauses the primary and cancels/releases crossfade audio. Only pre-existing playback intent
(or an explicit Play requested during the call) can resume afterward. Explicit Pause/Stop, clearing
the queue, end-of-stream, player failure and unplugging headphones cancel pending resumption. All
MediaSession transports use a ForwardingPlayer boundary so even a Pause while already call-paused
cancels resume. Widget Play/Pause uses the same policy. Focus gain alone never autoplays.

### Android limitations / device acceptance

Android 12+ can enforce focus-loss fades or call muting outside the app, and Android 15+ can reject a
focus request when the app is neither foreground nor an eligible foreground service. The app does
not bypass those restrictions, falsely label music as speech, or repeatedly steal focus. Calls that
neither publish call/communication modes nor expose telephony state cannot reliably be distinguished
from media/notifications. Early cellular ringing detection depends on optional Phone-state access;
VoIP detection depends on that app using Android communication mode. These cases need real-device
acceptance; uninterrupted playback across every app/OS is not guaranteed.

## Mini-player

Both dock variants share a density-aware horizontal gesture policy. After horizontal touch slop,
56dp commits Next for a left swipe and Previous for a right swipe, with one subtle haptic. Only the
artwork/title group translates/fades, inside a clipped viewport; the capsule and transport targets
stay stationary. Spring settling returns content to rest on completion/cancellation. Short drags,
cancellation and vertical gestures never skip. Tapping still expands Now Playing; transport clicks
keep their callbacks. Screen readers have Next/Previous custom actions. Reduced motion preserves
swipe/haptic behavior without translation/fade.

Tests cover dark preference fallback and device-light appearance, remaining theme controls, both
swipe variants, threshold/cancel/tap/vertical-axis behavior, call-only pause/resume ownership,
non-call focus loss without volume changes, focus denial, headphone removal, end-of-stream/Stop cancellation and audio-mode detection.
Pre-31 fallback is implemented but still requires device acceptance; CI uses its pinned API 36 SDK.
No database schema or file-recovery behavior changes.
