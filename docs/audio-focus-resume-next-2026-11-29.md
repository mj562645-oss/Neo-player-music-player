# Audio interruption and paused Next behaviour

This supersedes the older call-only policy that explicitly ignored non-call focus loss. Media3 automatic focus remains disabled; the existing service boundary remains the single focus owner, including during crossfade.

- LOSS, LOSS_TRANSIENT and LOSS_TRANSIENT_CAN_DUCK now pause the owned player and cancel crossfade without changing playback volume. Automatic pauses preserve the listener's playback intent, unlike explicit pause/stop/noisy/queue-clear/end/error commands.
- GAIN resumes once only when playback was requested, the queue still exists, there is no player error, and no call remains active. A call ending while another app still holds focus waits. Focus gain during a call waits for the call to end. Duplicate callbacks do not restart the song or issue repeated play commands.
- Manual pause, headphone removal, sleep timer pause, stop, queue clearing, playback error/end and disposal cancel resume intent. A denied focus request does not start playback or create later surprise autoplay.
- Audio-focus request/release failures and runtime playback/state failures in interruption callbacks are logged and contained rather than escaping the callback. This is defensive handling, not a guarantee against every unrelated decoder/device crash.
- The MediaSession player now overrides both Next variants. Next advances, prepares an idle player if necessary and requests playback through the same focus/call guard, even when initially paused. At the end of a non-repeating queue it does nothing. App, notification/headset and widget Next use this boundary; shuffle/repeat queue navigation remains the player's responsibility. Previous behaviour is unchanged.

Android limitations: automatic resume requires Android to return audio focus. Another full music app may take permanent focus and never return a GAIN callback; Neo does not poll other apps or steal their focus. Apps that play audio without requesting focus may not generate any interruption callback. No microphone, cross-app recording, accessibility service or new permission is introduced.

Regression suite: 17 focus/session tests, including all loss types, duplicate callbacks, overlapping call/focus events, manual cancellation, denied requests, runtime failures and paused/idle/call-gated Next. Required complete Android manifest: 658 tests. Local CI tools: 50 tests. Exact-SHA Android/lint/schema/APK signature/R8 results are reported separately. Physical-device inter-app/headset/call testing remains pending.
