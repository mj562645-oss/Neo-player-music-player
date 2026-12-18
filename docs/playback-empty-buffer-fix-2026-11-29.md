# Confirmed PCM empty-buffer playback failure

Baseline: `de81eabf838cdd0981cc030e57be5fbb0ecd245e`.

## Device evidence and assessment before implementation

User screenshot from the diagnostic build shows `ERROR_CODE_FAILED_RUNTIME_CHECK`, `IllegalArgumentException`, **API 29**, `ByteBuffer.put:606 ← DirectByteBuffer.put:256`, before playback advances from 0:00. Earlier user answers established local files and online previews fail even with Volume Normalization off.

There is one `ByteBuffer.put(ByteBuffer)` in the app's playback code: the disabled-normalization passthrough in `NormalizationAudioProcessor.queueInput`. The PCM processor stays installed even when normalization is off. Media3 1.5.1 `AudioProcessingPipeline.getOutput/processData` polls with `AudioProcessor.EMPTY_BUFFER`, including before first PCM. `BaseAudioProcessor` initially uses the same empty singleton internally. Calling `replaceOutputBuffer(0)` then `output.put(inputBuffer)` therefore attempts to copy that buffer into itself, which ByteBuffer forbids even when empty. Empty-input processing also cleared existing pending output.

Source inspected: androidx/media tag 1.5.1, common/audio/AudioProcessingPipeline.java and BaseAudioProcessor.java. The user's image was used only for diagnosis; no screenshot, media, paths or personal metadata were added to Git or sent to external services.

## Executed failing regression proof (before the fix)

Committed **tests only** at `9c599d39c04975f730764b2409fa26abb692b1b2` and ran exact-SHA CI:
https://github.com/mj562645-oss/Neo-player-music-player/actions/runs/49622163185

CI check 152820123591 reports **383 tests, 4 failures, 0 errors, 0 skips**:
- Shared empty sentinel before first PCM: `IllegalArgumentException: The source buffer is this buffer`.
- Real Media3 pipeline output polling before first input: same exception.
- Pipeline flush/reset/toggle/drain: same exception.
- Empty input preserving pending PCM: `expected:<8> but was:<0>`.

These are actual executed regressions against the old implementation, not inferred tests. The failed run is intentional reproduction evidence, not the deliverable build.

## Narrow fix

`NormalizationAudioProcessor.queueInput` immediately returns when input has no remaining bytes, before replacing or clearing any output buffer. This avoids self-copy, leaves the shared sentinel untouched and preserves pending PCM. Non-empty passthrough, normalization gain, live toggles, crossfade, queue ownership, decoder setup and all prior fixes are unchanged.

Affected production file: `app/src/main/java/com/neoplayer/app/playback/NormalizationAudioProcessor.kt` (one guard plus explanatory comment). Tests: existing `NormalizationAudioProcessorTest` grows from 10 to 14; the required manifest is updated accordingly. This report records evidence.

## Final verification scope

Required full suite: **383 tests / 34 suites**. Final fixed exact-SHA CI test/lint/debug APK/Room parity/permission/R8-signature results are supplied in the session handoff. Local Python CI-tool suite: 37 tests. No local Android/JDK/Gradle execution claimed.

Robolectric regression/pipeline tests use the repository's pinned API 36 runtime, not an API 29 device/emulator. The self-copy contract reproduces the device stack; actual audio on the affected API 29 phone still requires user confirmation with the corrected build. No claim that every decoder/OEM path is certified.

No schema/entity/migration/manifest/permission or user-data changes. No data reset, library clearing, merge, release or speculative dependency change. The unrelated engineering audit remains untouched.
