# Tablet editorial layout

Native Compose adaptation of `ipados-apple-style-tablet-ui-spec (1).pdf`.

## Navigation and surfaces

- Existing wide-screen gate is retained (840dp width, or landscape at least 720dp). Phone navigation, phone Home and phone two-tier dock are unchanged.
- Wide screens have a persistent 270dp sidebar: Search, Home, Library overview and Radar; saved collapsible Library and Playlists groups; theme switcher, Equalizer and Settings footer.
- Pins opens the existing six-slot Library overview/edit workflow; Recently Added opens the current sorted local-file collection. Folders opens the existing folders view with working import. All Playlists and Made For You filter the existing collection presenter; generated mixes remain offline. Search reuses the existing search/discovery hub. No duplicate navigation graph or playback session.
- Frosted sidebar/pill request 36 blur strength, 160% saturation and dark/light tint. Actual sampled blur remains dependent on Android renderer support. Original and Android glyphs are used, not Apple SF Symbols assets.
- Removed wide horizontal category chips and redundant utility header. Tablet Home has a real library-count header, Notifications and Profile actions, three editorial features and up-to-five-column Recently Played/Favourites artwork shelves. Grids reduce columns in split windows or with large fonts.
- The shell's existing active-artwork extraction, shared Home ambient canvas, palette transitions and backdrop sampler are reused across tablet routes. No new per-screen opaque background, continuous waveform animation or independent theme engine is introduced.

## Playback

- Tablet no longer renders mobile bottom navigation. The 720dp maximum floating capsule is centered within the content area, excluding the 270dp sidebar. It is approximately 64dp tall at ordinary font size; narrow windows/large text use two lines rather than truncating controls.
- Shuffle/previous/play/next/repeat; 44dp art, metadata and working scrubber; More/Lyrics/Queue/Equalizer. Expand uses the existing full-screen player and synced lyrics. Existing focus/call/recording policy, checkpointing and permanent signing are unchanged.
- Pill follows the existing visibility preference and hides for keyboard/forms/full-screen player. Measured clearance is zero without a visible tablet player, and otherwise supplied to scrolling content.
- Recently Added and every generated mix can be opened even when not included in the four-card quick shelf. Empty library/history/favourites are explicit, not populated with invented user activity. Featured fallback queues use accessible local songs and current metadata; Weekly Local Discovery is a latest-local-additions shelf, not a claimed weekly recommendation model.

## Verification

Local: 77 Python tooling tests, clean diff whitespace check. Added three Kotlin policy tests (registered in the required suite) for inaccessible/stale feature rows, empty shelves and responsive column counts. Android CI must compile/test/lint this exact SHA before treating it as an installable verified build. No tablet emulator or device visual/audio validation was performed locally.

Device checks still required: 1280×800/1024×768 landscape, narrow split screen, large text, light/dark/auto, route/back/rotation restoration, collapse groups, pins/import/generated mixes, real badge counts, every transport/seek action, bottom clearance and phone regression. The visual spec is expressed in Android dp/sp rather than raw screenshot pixels.
