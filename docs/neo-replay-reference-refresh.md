# Neo Replay — artwork-led reference refinement

## Plan and file tree

Reuse the existing ten-slide MVVM implementation, never create a parallel player or seed production listening history. Use the supplied screenshots as direction for artwork prominence, ranked content, bold totals and a concise share composition, not as reusable artwork or exact layouts.

```
app/src/main/java/com/neoplayer/app/
  ui/replaystory/
    ReplayTokens.kt             # colors, type, spacing, motion
    ReplayData.kt               # repository, local/sample data, real history adapter
    ReplayStoryViewModel.kt     # StateFlow, slide order, pause/progress
    ReplayStoryScreen.kt        # ten slides, artwork intro/shelf/summary, export UI
    ReplayArtworkBackdrop.kt    # bounded artwork palette/blur snapshots and cache
    ReplayAdaptiveFrame.kt      # adaptive panes and hinge geometry
    ReplayExport.kt             # content URI and MediaStore export
    ReplayVisualPreviews.kt     # phone, tablet, large-font previews
  playback/ReplayStoryPreview.kt # owned Media3 preview and focus handling
app/src/test/java/com/neoplayer/app/ui/replaystory/
  ReplayStoryViewModelTest.kt
  ReplayStoryNavigationTest.kt
  ReplayAdaptiveTest.kt
  ReplayArtworkUiTest.kt
```

## Changes in this pass

- Three ranked artwork panels introduce nonempty Replay; missing artwork uses gradient placeholders. Empty history keeps a decorative static vinyl and friendly copy.
- Album slide is a horizontal ranked shelf with bounded covers and two-line metadata, rather than a cramped grid.
- Finale gives total minutes the primary display role with compact artist/song/album artwork rows. The export bitmap and visible card use the same contrast-treated background, not an unprotected saturated gradient.
- Hero type uses the requested 56sp display ceiling, fitting down for narrow widths/long totals; semantic labels announce final values rather than intermediate count-up values.
- Both foreground covers and palette backdrops explicitly enable Coil memory/disk caching. Local artwork works offline; cached remote artwork can be reused. An uncached remote image can download when connected and falls back to the gradient when offline. No network is required to view listening data.
- Added Compose coverage for finale/export control presence and horizontal album scrolling at 200% font scale.

## Data and truth

Sample JSON: `docs/samples/neo-replay.json`. `SampleReplayRepository` is a design/test harness only. Production reads retained device history via `LocalReplayRepository`. No global percentile is inferred from local data. No login, backend, paid dependency, analytics or additional settings are introduced. Now Playing is unchanged.

## Exact run steps

1. Open this repository in Android Studio with JDK 21 and the Android SDK requested by `app/build.gradle.kts` installed. Accept the SDK licenses through Android Studio.
2. Sync the project. Use an API 29+ emulator or attached device.
3. Run `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` (on Windows, use `gradlew.bat`).
4. Run the `app` configuration from Android Studio. Development/debug APKs have a separate identity; they are not production updates.
5. Play local library tracks to create real history. Open **Stats → Replay → Highlight Reel**. Select month/year/All Time on the Replay dashboard.
6. To inspect all ten slides without manufacturing history, open `SampleReplayStoryPreview` in Compose Preview Interactive Mode. Its timer is blocked intentionally; use Start, Next and Previous.
7. Test Share and Save to gallery on a device. Production APK installation uses the permanent signing identity and updates compatible existing production installs without clearing data.

## Acceptance limits

Source checks do not prove 60fps on low-end hardware, real TalkBack traversal, physical fold geometry, preview focus interruptions, share-target compatibility or Android 10 gallery acceptance. Snapshot frost is not live optical refraction. Full tabletop control relocation and progress restoration through Activity recreation remain pending from the previous adaptive implementation. No blanket warning-free or physical-device acceptance claim is made. Exact-source CI and release evidence will be recorded after execution.

## Release evidence

Published **v1.0.1000476** from `d19e88b393d20b20bbecd3bdf38f2df52966623a`.
[Workflow 52660607471](https://github.com/mj562645-oss/Neo-player-music-player/actions/runs/52660607471) succeeded: **849 tests, zero failures/errors/skips**, lint, Room schema, signed APK/AAB assembly, independent R8 check and gated production publication. CI-tool suite: **84 passing**. The earlier 52659883411 run was blocked by the new album-shelf test using an underspecified small viewport; the explicit phone-sized 200%-font test passed without removing its visibility assertion. Hardware acceptance limits above remain open.

[Production release](https://github.com/mj562645-oss/Neo-player-music-player/releases/tag/v1.0.1000476). Requires Android 10+, existing production package/signing identity; no uninstall/data clearing. PR remains open and unmerged.
