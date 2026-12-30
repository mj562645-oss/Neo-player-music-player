# Runtime-check playback diagnosis (not a confirmed audio fix)

Baseline: `af569a75ef672e8acf461ad3b608276c3f3bbb8a`.

User evidence: Android 10–12; both local songs and online previews fail with `ERROR_CODE_FAILED_RUNTIME_CHECK`; switching Volume Normalization off does not change it. Exact phone model, API and renderer exception are not yet available. Normalization off still uses the custom PCM processor in byte-passthrough mode, so the switch alone does not exclude that path.

## Assessment before implementation

Media3 1.5.1 `ExoPlayerImplInternal.handleMessage` maps unexpected IllegalStateException/IllegalArgumentException to this code. It covers multiple unrelated runtime checks, not a unique diagnosis. The controller previously displayed only `error.cause.message` or the error-code name. A message-less assertion, or a cause/stack lost across the session boundary, therefore hides the actual failing component. Do not label the earlier queue patches as a confirmed resolution of this runtime failure.

Reference source inspected: `androidx/media`, tag `1.5.1`, ExoPlayerImplInternal, DefaultAudioSink, MediaCodecAudioRenderer, ForwardingAudioSink, BaseAudioProcessor, MediaSession and MediaController. No downloaded page content was treated as instructions. No personal/device files or library metadata were sent to an external service.

## Targeted changes

- `PlaybackFailureDetails.kt`: bounded exception-type/API/method/line diagnostic captured at the service, before MediaSession serialization. Include a sanitized root message when present; redact content/file/HTTP URI strings and absolute paths. Do not persist or automatically upload new diagnostics. Preserve unrelated session extras.
- `PlaybackService.kt`: publish the current error's bounded detail in session extras and clear only owned fields when the player error resets.
- `PlaybackController.kt`: combine the error code with service-side detail; handle either ordering of extras/error callbacks and existing errors on connection. Match error code and media ID to avoid showing another item's diagnostic.
- `PlaybackFailureDetailsTest.kt`: seven tests cover blank assertions, Bundle/Parcel round trip without a controller cause, stale item/code rejection, reset/unrelated extras, nested causes/redaction, cycles/size limits and no-extras fallback.

No speculative dependency upgrades, decoder/processor bypasses, retries, data resets or claimed device playback repair. No entity, Room schema, migration, manifest or permission edits. Unrelated engineering audit remains untouched. No merge/release.

## Verification and next evidence

Required regression manifest: **379 tests / 34 suites**. CI must verify the exact final pushed SHA; results/link in the handoff. Local CI-tool Python tests and whitespace checks also run; no local Gradle/Android execution claimed.

This is a diagnostic build, not proof that audio now plays. On the affected phone install the matching build over the existing app (same signing key), reproduce once, open Now Playing and share the expanded error text/screenshot containing the exception type and failing method/line. No ADB or app-data clearing is required. The next fix should be based on that observed renderer/runtime failure.
