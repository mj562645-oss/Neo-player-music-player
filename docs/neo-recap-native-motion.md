# Native Recap motion adaptation

The supplied React/DOM examples are visual/interaction references, not web bundles
embedded in the Android app. `RecapMotionComponents.kt` implements native Compose
counterparts with real library artwork. No Picsum/example images, CSS, WebView,
browser audio, tick sounds, dependencies or remote services have been introduced.

- Artist cards: front is only the artist image and name; tap or horizontal drag
  flips to listening stats. The back is counter-rotated for readable text. Rounded
  22dp corners, perspective, bounded touch tilt/glare and spring rotation. Story
  timer waits while the back is inspected; audio continues. Dashboard uses the
  same component with that artist's recorded rank/minutes/plays.
- Albums: focus-on-tap, horizontal native scrolling, natural square covers,
  captions, perspective/scale/twist-like rigid transforms. Story focus selects
  that album's existing context-matched local hook. No autoplay carousel. This is
  **not** a port of an unavailable liquid shader: no physical bend/refraction or
  optical dispersion is claimed. Dashboard is a browsing/focus shelf; the live
  Recap playlist and other playback routes remain available.
- Aurora: shared obsidian procedural translucent magenta/white bands behind the
  reel, slow phase drift, faint static anti-banding grain, bounded touch influence
  and a fading touch pulse. No per-frame bitmap allocation or RenderEffect is
  required, including Android 10–11.
- Expanded reel: 12 chapters, including a Top Song chapter and three 3.2-second
  drifting-artwork reveal interludes before song/artist/album results. Reveals use
  actual bounded, repeated artwork columns with alternating drift velocities and
  preserve the following result's track identity. Rankings are already measured;
  these are dramatic reveals, not fake live searches or progress percentages.
- Genre wheel: bounded click/vertical drag and accessibility previous/next actions,
  eased curved/faded options, optional supported-platform foreground defocus,
  and selected genre track details. Selection uses the existing audio engine.
  The currently playing track has the requested animated playback indicator;
  it is not represented as measured amplitude. Main-player waveform stays static.

Reduced motion/effects freeze decorative motion and use immediate face/selection
changes. Hold/background pauses remain enforced at the reel root. Interaction
animations and audio pause are separate, so holding to drag a card/wheel does not
cancel the gesture. Artist stats stay truthful to the existing selected-period
report/retained-history contracts; no inferred dates or global percentiles.

CI exercises flip-face visibility, genre representative selection, wheel bounds,
drift wrapping and reveal duration, alongside the existing story/audio gates.
Physical touch feel, GPU rendering, fold/hinge layouts, large fonts and codec
transitions still require device acceptance. Native adaptations do not imply an
exact reproduction of unprovided React component internals or CSS/shaders.
