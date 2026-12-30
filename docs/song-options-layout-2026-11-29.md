# Song options — restore the compact glass layout

Baseline: `aba87aaefe6bc7966cf1cfe5d9bc6da6a7b40088`.

## Assessment before changes

The screenshot shows the shared SongActionSheet scrolled through a long list of full-width centered TextButtons, without a visible song summary. The existing former-style TrackOptionsModal uses a centered, bounded rounded Liquid Glass dialog, an artwork summary and compact two-column icon tiles. Reuse that visual language rather than adding a different theme or removing actions.

## Changes

- Shared `SongActions.kt`: replace the tall generic bottom-sheet list with a centered glass dialog, max 470dp wide / 760dp high and bounded by available safe screen space. A 48dp close control and artwork/title/artist/album summary remain above the scrolling action area.
- Group actions into Quick actions, Discover · offline, Song & collection, Playback and Manage files. Use two-column icon tiles at normal widths; automatically use one column at large font scales or narrow widths. Labels wrap rather than ellipsizing action meaning/counts.
- Keep file-management actions full-width and separated; distinguish persistent Neo removal from physical deletion with supporting text and destructive tint. Existing confirmation callbacks are unchanged.
- Shorten repetitive radio/playback labels; keep the offline section label and exact collection selection count. Unknown/future action keys remain accessible under More actions.
- Preserve existing `song_action_sheet` and `song_action_${action.key}` tags, shared host routing and dismiss-before-dispatch behavior. Add explicit header/summary/list/close tags for layout regression tests.

No changes to MainAppShell callbacks, selection ordering, file consent/deletion behavior, playback (including the empty-buffer fix), database/entities/schema/migrations, manifest or permissions. No merge or release. Unrelated engineering audit remains untouched.

## Verification

`SongActionsUiTest`: 12 existing + 4 new tests. Added coverage for reachability and dismiss-before-dispatch of all 20 current menu keys, stationary header/summary/close after scrolling to file actions, large text with exact 1037 selection count and file-operation descriptions, unknown actions and light/dark recomposition. The menu's missing-song guard and existing song-row/selection/action tests remain mandatory.

Full required suite: **387 tests / 34 suites**. Local CI-tool Python suite, manifest/source parity and whitespace validation run before push. Android tests, lint, debug APK, schema/permission checks and R8 verification run only in exact-SHA CI; final results/link are in the handoff.

These are automated Compose interaction/layout-presence tests, not a captured visual screenshot or a physical Android 10/tablet/landscape/accessibility certification. The user should check the final appearance on their phone, especially large text or short landscape windows. No generated mockup is offered as proof of a real app render.
