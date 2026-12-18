# Lyrics controls, synced following and search safe areas

Baseline: `ef2d836e5458c9126f8c4b182228368e6e2e48ec`.

## Assessment before implementation

Lyrics already had a small static play/pause button, but three competing effects unconditionally snapped the current line to the top, including during/after a manual drag. The active font size also changed line measurement. Search hides TopSearchHeader; the remaining empty Scaffold topBar did not supply replacement status-bar space. Search also used fixed 28dp results padding rather than the existing measured floating-dock height.

## Changes

- `LyricsPlayPauseButton`: more prominent 52–64dp transport disc, subtle playing-state breathing halo, press feedback and play/pause crossfade. Keeps `lyrics_play_pause_button`, existing playback callback and buffering indication. Disabled without a selected song. Exposes Play/Pause and Playing/Paused/Buffering semantics. Reduced motion disables decorative motion and uses a steady buffering glyph; the halo is not presented as beat-synchronized.
- `SyncedLyricsList`: one follow-animation owner, stable lyric typography with opacity/scale emphasis, active-line context anchor and enough trailing space for the last line. Manual drags cancel auto-follow rather than fighting the finger/fling. Resume sync explicitly, tap a line to seek/resume, or let playback resume following after five idle seconds. Paused manual browsing stays put. Track/source changes and slider scrubbing reset following; long jumps/reduced motion reposition without animated travel. Coroutine cancellation propagates normally rather than being swallowed by runCatching.
- `LyricsSheet`: integrates these components with its existing transport, LRC import/search/editor and seek callbacks; keeps its system-bar padding and existing adaptive metrics.
- `SearchScreen`: owns safe-drawing/IME padding, a modest top gutter, and dock-aware results-bottom padding using existing ScreenMetrics/LocalBottomBarHeight. Retains glass search layout, query/debounce/results/actions and required tags.
- `MainAppShell`: search-only status-bar replacement for the hidden top header (also protects selection toolbar); consumes already-applied Scaffold padding inside the search route to prevent double system-bar padding. Other route inset handling is unchanged.

No playback engine, empty-buffer fix, scanner, entity/Room schema/migration, manifest or permission changes. No merge/release. Unrelated engineering audit remains untouched.

## Verification scope

Required full suite: **400 tests / 36 suites** (previous 387 plus 10 LyricsInteractionsTest and 3 SearchInsetsTest). New tests cover play/pause dispatch, buffering/reduced motion, disabled state, animated-control operability, active-line/timestamp seeking, manual browse and resume, idle grace, track/source reset including a new song’s instrumental intro before its first timestamp, explicit scrub resync, top/bottom safe areas, consumed-inset no-double-padding and measured dock clearance.

Local CI-tool Python tests, source/manifest parity and whitespace checks run before push. Android execution is exact-final-SHA CI only; test/lint/debug APK/schema/permission/R8 results are in the handoff. No local JDK/Gradle/device run claimed.

Automated Compose interaction/geometry checks are not real-device screenshot/animation smoothness evidence. Physical API29 gesture/three-button navigation, cutouts, keyboard/OEM behavior, long/wrapped lyrics, small landscape and large accessibility-font layouts still need device inspection. The former compact grouped song-options dialog and verified PCM empty-buffer fix remain intact.
