# Neo Recap: separate story and dashboard

## Entry points
- Navigation opens `NeoRecapDashboardScreen`; it never starts audio on entry.
- Highlight Reel opens `NeoRecapStoryScreen` with eight chapters and automatic local
  soundtrack playback, including Intro. The old ReplayScreen/MinimalReplayScreen
  names are compatibility delegates, not additional navigation destinations.
- Everything, including story artwork, starts below the status bar. Navigation-bar
  padding is separate. The story has no bottom navigation or transport dock.

## Production story
Eight stable chapters: Intro, Year Overview, Artist + artist history, Albums,
Five Shades of Me, First Retained Song, Personality, Summary. No Start pill, mute,
editorial-gallery toggle or previous/next buttons. Top: eight 2dp progress segments,
center title, one small translucent X at top right. Intro bottom: Get Started and a
subtle chevron. Other chapters: a single bottom-right share action capturing that
chapter, not silently redirecting to Summary. Taps and horizontal swipes navigate;
hold pauses audio and timer synchronously. Screen readers have named next/previous
actions, and automatic advance/decorative motion stop with reduced motion or touch
exploration. Text-heavy cards scroll at large font scales.

Artwork is arranged in three staggered horizontal strips with an alpha-mask
dissolve into the palette wash, replacing the old tall album filmstrip/echoed years.
Background colors/art interpolate for 450ms; private dual-deck audio uses 400ms
equal-power fades and exact track-ID continuity. Main playback, calls, recording
and external focus remain guarded. No new key, service, cloud or database schema.

## Audio and data provenance
`NeoRecapContext` resolves artist and album tracks from their own ranked local
members; genre representatives from period receipts (metadata fallback only when
receipts are absent); personality soundtrack from measured hour-specific listens.
The welcome song is the leading playable ranked track. Cached offline hook offsets
are validated; otherwise 32% clamped to 25–75s is used immediately. There is no
blocking PCM scan during slide entry. A standby decoder is prepared for the next
chapter. Selecting album/genre rows resets that chapter's timer and crossfades.
The selected genre row has an explicitly requested animated activity indicator;
it follows decoder playing state and freezes with hold/reduced motion. It is not
claimed to be an amplitude meter. Neo Player's main waveform remains static.

Artist history can use all retained Room events while rankings/audio stay in the
selected timeframe. A retained song requires at least three actual plays spanning
at least two measured months, choosing the earliest first retained timestamp among
eligible local tracks. This is evidence of recurrence, **not proof of heavy rotation
all year or the user's first-ever listen**. Missing dates/history remain visibly
unavailable. No invented percentiles, eras, locations or demographics.

## Dashboard
A separate dark editorial hub: large Neo Recap title, year/All Time dropdown,
share, Highlight Reel banner, square ranked horizontal artist/song/album shelves,
genres, measured monthly top picks, milestones and a square Recap playlist cover
with circular Play. The live Top 100 card derives from reactive Room-backed report
rankings. Saving creates an explicitly labelled user-owned snapshot; existing saved
playlists are not silently overwritten or falsely described as auto-synchronized.
History reset confirmation and existing save/playback callbacks remain intact.

## Verification limits
Automated checks cover context selection, identity/hook bounds, missing-history
behavior, chrome without Start/mute, direct share callback and existing audio/focus
regressions. Exact physical optics, audible codec transitions, fold/hinge layouts,
all font configurations and frame rate still require device acceptance. This is an
original Neo interpretation of the supplied layout reference, with Neo vectors and
real library artwork, not proprietary Apple assets or a pixel-perfect claim.
