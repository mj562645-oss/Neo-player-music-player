# Sidebar and equalizer refinement

Implements the attached Apple-style sidebar/equalizer specification in native Compose; no web UI, SF Symbols assets, new dependency, permission, or DSP replacement.

- Sidebar uses the existing backdrop pipeline at 32 blur strength, a dense dark tint, and one-physical-pixel right edge. Light mode retains a light surface. Actual backdrop support still depends on Android/rendering capabilities.
- Coral #FA2D48 active row, 12dp corners, uniform 20dp icons with 8dp gap (28dp leading column). Original 1.8-unit rounded-stroke faders, folder/import and waveform/search vectors supplement Android outline equivalents. Counts and Radar badge remain real data, not the PDF's sample counts. Divider separates primary views from Lyrics/Scan/Settings/About utilities.
- Equalizer has four 16dp grouped surfaces: master switch; preset menu + ten faders/reset; bass/normalization/gain; speed/sleep timer. Response graph and its renderer are deleted. Existing presets, persistence, audio callbacks and normalization gain-bypass policy remain unchanged.
- Faders now have solid coral lower fills, 18dp white thumbs and offset shadows; bass/gain use white thumbs/coral fills. Numeric fader values use tabular typography. Reset updates the local bank immediately. Faders additionally expose adjustable accessibility semantics and use the latest callback during a gesture.
- Speed and sleep choices use compact coral/inactive pills. Existing 2x and End of Track choices are retained alongside the PDF's requested options rather than removing working functionality. Group separators are inset hairlines; the shared ambient sheet background remains.

Local validation: 77 existing Python tooling tests and git diff whitespace check. These do not compile Compose or prove on-device appearance/audio. Android CI and device acceptance remain necessary, including preset/reset, persistence, TalkBack fader adjustment, narrow screen scrolling, large fonts, dark/light drawer readability, real queue/badge counts, normalization bypass, speed and sleep timer.
