# Immersive album environment and cinematic lyrics

Latest visual brief supersedes the normal square-card and moderate-blur revisions.
This change is confined to playback visuals. It does not implement the separate
interruption/gapless proposal, alter audio processing or change queue ownership.

## Composition

`ImmersiveAlbumBackdrop` is hosted once inside the existing status-padded player
surface. It renders the same persistent `ArtworkMesh` for Cover, Lyrics and Queue.
The existing black status boundary is retained. A sharp artwork integration layer
uses the source drawable's actual aspect ratio, `ContentScale.Fit`, and bounded
viewport dimensions; it is not stretched/cropped into a screen-shaped rectangle.
Horizontal, top and progressive lower alpha masks reveal the atmosphere underneath.
No cover card, raised border, corner container or substitute artwork is drawn in
Cover mode. The former hero slot remains measured solely to retain existing
metadata, transport, gestures and accessibility anchors. A compact 40dp thumbnail
remains in Lyrics mode. The immersive composition replaces the conventional album-cover hero. The explicit
user-selected alternate vinyl mode remains available; stored preferences are untouched.

The sharp integration fades away in Lyrics and Queue. This reveals the same
already-running Gaussian atmosphere rather than replacing the background node.
Layer transitions use Coil's cached prior sharp artwork when available and 600ms
crossfade; reduced motion disables crossfades and decorative motion. The original
artwork stays separate from the 32px worker-blurred source. Remote and local URIs
use the existing Coil loader/cache. No AI images or new remote services are used.

## Atmosphere and color

Artwork diffusion is 100dp-equivalent on the existing worker-side 32px Gaussian
plane; broad palette masks use 80dp diffusion and GPU-only orbit transforms.
The v5 cache identity prevents reuse of earlier moderate blur. Actual sampled
Vibrant/DarkVibrant/Muted/Dominant hues are retained. Complementary-color invention
for monochrome/single-hue artwork is removed: gray/black albums stay neutral.
Ambient input luminance is limited to .02–.22 before compositing, rather than
raising all dark artwork to .16. This is NOT a final-framebuffer luminance lock.
Existing local gradients protect controls; no image processing runs per frame.

## Lyrics

The existing LRC/enhanced-LRC parser, actual word playback clock, seek-on-line,
manual browsing, resume-sync action, share handling and auto-hide controls remain.
No inferred word timestamps are added. Playback-shell lines use 28sp bold/35sp
line height. Active text is fully opaque and unblurred with a restrained bloom and
1.02x emphasis (no scale animation under reduced motion). Nearby upcoming lines
start at 44%, previous at 34%; more distant context falls to 10%. Blur progresses
from 1.5dp to 4dp. Blur radii change at line boundaries, while opacity/scale animate;
there is deliberately no per-frame recreation of Gaussian radii. Android 12+
provides GPU text blur; Android 10/11 retain opacity depth without pretending they
support Compose RenderEffect. Background Gaussian diffusion works on all API29+.
Reduced motion removes lyric context blur and decorative scaling.

## Scope and verification limits

The product remains dark-only per the explicit standing user setting; no theme
switches are restored by this visual brief. Foreground functionality and data are
unchanged. No microphone, backend, billing or signing changes. Unit/Compose CI
checks accompany the implementation, but physical-device optical matching,
accessibility at 200% text, foldables and frame-time/thermal profiling remain
pending. No guaranteed 60fps, sample-accurate playback, universal flash-free cache
miss behavior or audio-interruption upgrade is claimed. No merge authorized.
