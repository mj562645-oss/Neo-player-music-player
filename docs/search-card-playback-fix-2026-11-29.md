# Search song-card playback repair

Root cause: SearchBrowseSection rendered Added recently and On repeat through a private ShelfCard with no onClick parameter or clickable modifier. SearchScreen also never passed its existing onPlayTracks callback into the browse section. The play badge was decorative, so these cards could never reach the player.

Fix: require a playback callback on SearchBrowseSection, forward SearchScreen's real callback, and give each song card one accessible Button click owner across artwork, play badge and captions. Queue the corresponding visible shelf (recent date descending or play count descending, up to 12 songs) at the selected card's index. Missing/excluded tracks are omitted from playback shelves and their queues. Genre/artist/playlist discovery tiles retain their navigation behaviour. Existing typed-result playback, streaming, artwork, waveform, lyrics scrim and player styling are unchanged.

Four Compose regression tests cover artwork and caption clicks, exactly one callback per tap, queue order and selected index on both shelves, filtering unplayable identities, and SearchScreen-to-browse callback wiring. Required Android manifest: 651 tests. CI tools: 50 tests. Android tests/lint/APK validation are reported separately; local CI-tool success is not an Android execution claim.
