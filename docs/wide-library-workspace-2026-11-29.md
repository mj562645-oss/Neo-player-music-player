# Tablet / landscape library workspace — 2026-11-29

## Architecture and existing ownership

Wide library windows use a 240dp glass sidebar, a sticky title/source header and remaining lazy
content pane, plus one measured floating mini-player. Enable at >=840dp width, or >=720dp landscape;
smaller windows retain the existing phone UI. The wide sidebar replaces pager navigation, not the
NavController: a shared saved section index bridges phone swipes/sidebar taps and window resizing.
Existing album/artist/playlist/collection routes stay in the content pane; Search, Settings, Downloads
and other tools retain their existing dedicated screens. More opens the existing drawer.

The Chameleon palette/extraction/ambient renderer and Liquid Glass helpers are reused. Only the
wide dark library canvas gets the requested #0E0E12 base; adaptive light mode and other canvases keep
their existing defaults. No blur is added per scrolling card/row. Sidebar and dock are bounded glass
surfaces; grid cards use light translucent fills/borders and artwork/gradient overlays.

## Real hybrid data and source filtering

`HybridLibraryModel` projects Room's available, non-excluded rows plus known network streams in the
current queue/current track. It never resurrects queued stale local files or manufactures remote
recommendations, saved catalogue entries or play history. Streaming is actual HTTP(S) audio URIs;
local files are file/content URIs (including downloaded local audio). Unknown URIs remain unknown
and appear only in All. MP3/FLAC/M4A/WAV/OGG badges reflect stored MIME metadata, not guessed quality.

All / Streaming / Local Files filters visible tracks, group membership/counts, quick mixes, recent
plays, albums, artists, playlists, folders and quick-access entries. A read-only PlaylistDao member
projection gives ordered available membership without per-card database observers. Album/artist
routes merge their existing DAO data with known session streams; playlist/collection routes filter
display/play queues without changing saved membership. Local-only filtering hides remote artist
catalogue panels. Empty streaming views explain the known-entry scope and open the existing licensed
catalogue search; existing preview/download licensing restrictions are unchanged.

Quick mixes rebind the existing offline Neo mix IDs to current filtered rows, with real favourites,
recently added local files and known session streams as available. Recent play cards require recorded
last-played data. Responsive grids adapt up to 4 featured / 5 regular columns and reduce columns for
narrow panes/large text. No filler cards or fabricated counts.

Folders group actual relative parent paths (or available file-path parents) by storage volume.
Unlocated SAF/imported files are honestly labelled Imported / other files, not a fictional directory.
Folder/playlist pins persist in one additive DataStore string set; unavailable pins are retained for
returning media, not erased. No Room entity/schema/version changes or destructive migrations.

## Actions, mini-player and clearance

Local track rows keep the shared selection/song-action host, collection ordering, metadata editor,
fix, queue, playlist and consented file-action flows. Session streams use playback-only rows rather
than exposing local deletion/edit operations. Wide detail lists are now lazy as well. Playlist
creation/M3U import, Neo mix refresh and artist portrait sync keep the existing callbacks.

The mini-player uses the same PlaybackUiState and PlayerViewModel callbacks: shuffle/previous/white
play-pause/next/repeat, artwork/title/artist/source and progress, favourite/lyrics/queue/volume. At
smaller wide widths or large font scale it uses two rows and a volume popup; wider windows have an
inline volume slider. Lyrics sets the existing integrated mode and expands Now Playing; the info
area expands standard Now Playing. No new playback service, controller, scanner or network provider.

Measured dock height is supplied via existing LocalBottomBarHeight to both sidebar/content. Forms,
IME, Now Playing and the lyrics studio keep the shell's existing hide rules; a missing current track
or disabled mini-player reserves no stale dock gap. The sidebar stays useful when the dock is hidden.

## Verification

New tests: 8 pure source/group/policy regressions, 10 Compose workspace/grid/filter/row/pin/clearance/
mini-player regressions, 1 DataStore pin persistence test, and 1 read-only DAO membership regression.
Required manifest: **463 tests / 43 suites**. Existing required literal UI tags are retained.
Python CI tooling and source/manifest parity run locally; Android compilation, Robolectric, lint,
APK, schema/permission parity and R8 run **only in CI**. Exact final pushed SHA/run evidence belongs
in the handoff; passing earlier revisions do not validate later edits.

The supplied Gemini reference opened a generic sign-in page; implementation follows the written
specification, not inaccessible reference content. Device acceptance remains for tablet/landscape
visual spacing, cutouts/system bars, large-font/IME/form behavior, real media changes and licensed
stream playback, and measured 60fps/frame pacing. No physical-device benchmark is claimed.
