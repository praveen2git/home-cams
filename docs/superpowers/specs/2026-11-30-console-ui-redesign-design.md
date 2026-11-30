# Console UI redesign - design

Date: 2026-11-30
Status: reviewed, review fixes applied

## Goal

Make every screen look like a professional security monitor (an "NVR console"):
flat dark bars, a clock in the top bar, numbered tiles with no gaps, an accent
focus colour and a key bar at the bottom. This is a look change. App behaviour,
streams and settings stay the same, except where this spec says otherwise.

Where this spec says "green" it means the accent colour. The default accent is
blue. Green and cyan are the other choices.

## Rules that still apply

- No brand names in the UI. NVR formats stay "NVR type 1/2/3".
- Low-end TVs first: no image library, no font files, no blur, no glow, no
  extra animation. Only one ticking clock on screen at a time.
- A failed camera shows its own reason on its own tile.
- Plain hyphens only.
- TV overscan: bars and tiles run edge to edge, but all text and buttons inside
  them stay 48 dp from the left and right edges and 27 dp from the top and
  bottom, as today. The one exception is a tile label, which sits 6 dp inside
  its own tile so it stays with its picture.
- The arrow marks in key hints and the date box are drawn shapes or checked on
  the emulator, so they never show as colour emoji.

## Approach

Build the shared console parts once in `ui/Widgets.kt`, then move each screen
onto them. No new dependency.

## Colours

All in `Widgets.kt`. Every other file uses these names, and `PlaybackScreen.kt`
drops its private colour list (`PanelTopFill`, `LiveBadgeFill` and the rest).

| Name | Value | Use |
|------|-------|-----|
| `VideoBlack` | `#000000` | behind video |
| `Background` | `#0A0A0A` | page background |
| `Panel` | `#111111` | top bar, key bar, playback dock |
| `Line` | `#262626` | lines between tiles and rows, bar borders |
| `TextHigh` | `#E5E5E5` | main text |
| `TextMid` | `#A3A3A3` | quiet text, values |
| `TextLow` | `#737373` | hints, ruler labels |
| `Accent` | from the Focus color setting (default blue `#3B82F6`) | focus, tile numbers, LIVE and PLAYBACK |
| `Warn` | `#F59E0B` | PAUSED, PTZ, warnings |
| `Danger` | `#EF4444` | errors, NO SIGNAL, NO RECORDING |
| `Scrim` | `#000000` at 55% | box behind a tile label and other text on video |
| `PanelOverVideo` | `Panel` at 82% | top bar and key bar on top of video |

Badges use a dark fill with light text of the same colour family (accent
badge from the focus colour below, amber `#78350F`/`#FCD34D`, red
`#7F1D1D`/`#FCA5A5`, grey `#262626`/`#A3A3A3`). Corners are square or 2 dp at
most.

### Focus color setting

A new Settings row, **Focus color**, under Display. OK cycles through three
choices. The choice is saved in the config.

| Choice | Accent | Badge fill / text | Focused row fill |
|--------|--------|-------------------|------------------|
| Green | `#22C55E` | `#14532D` / `#86EFAC` | `#14211A` |
| Blue (default) | `#3B82F6` | `#1E3A8A` / `#93C5FD` | `#111A2B` |
| Cyan | `#06B6D4` | `#164E63` / `#67E8F9` | `#0F2126` |

White is not offered: it is the same as the main text colour, so tile numbers,
focused values and the timeline's pick line would no longer stand out.

- It changes: focus frames and edges, tile numbers, the selected tab mark,
  LIVE and PLAYBACK badges, the Play/Pause button, the timeline's pick line,
  flag and shaded band, good-news status lines.
- It never changes: amber (`Warn`) for PAUSED, PTZ and warnings, and red
  (`Danger`) for errors. Amber is not offered as a focus colour so that PTZ and
  PAUSED always stand out.
- Text drawn on an accent fill (the timeline flag) is black for every choice.
- Code: `enum class FocusColor(label, accent, badgeFill, badgeText, rowFill)` in
  `sources/Config.kt`. The colours are plain `Long` hex numbers there, so
  `sources/` stays free of Compose. `Config` gets `focusColor: FocusColor = BLUE`, saved by
  name. A missing or unknown name loads as Blue. `Widgets.kt` holds the current
  choice in one Compose state (`Theme.focus`), set from the config in
  `MainActivity.App()`. `Accent` and the other accent values read from it, so a
  change shows at once on every screen without a restart.

Clock, tile numbers, stream details and the timeline use `FontFamily.Monospace`.
Everything else uses the system font.

## Shared parts (`Widgets.kt`)

- **`StatusBar(title, middle, clock)`** - the top bar. Title on the left (can
  hold a trail like "Settings › Sources"), optional middle text, clock on the
  right. On the three main pages the tabs take the title's place (current tab
  has a green square, the tab under the remote has a green frame). Solid
  `Panel` on pages, about 82% opaque over video.
- **`Clock(full: Boolean)`** - date and time, or time only, ticking once a
  second. Only the top bar uses it.
- **`KeyBar(keys, message)`** - the bottom bar. Key hints on the right, each
  key drawn in a small box. An optional message at the right end, amber or
  red. When space runs out the key hints are cut first, never the message.
- **`Badge(text, kind)`** - LIVE, CONNECTING, NO SIGNAL, PLAYBACK, PAUSED,
  NO RECORDING, LOADING, PTZ.
- **`TableRow(cells, weights)`** - a focusable row with several columns, in the
  `MenuRow` look. `TableHeader(cells, weights)` is its grey heading line.
- **`TileLabel(number, name)`** - "01 Cam 1" in the top-left corner of a tile,
  number in green, on a dark see-through box.
- **`MenuRow`** and **`TextRow`** keep their parameters and behaviour. New look:
  full-width row, 1 px line under it, green left edge plus lit background and
  green value when focused, "›" when the row opens another page.
- **`SectionHeader(text)`** - a small grey sentence-case heading above a group of rows.
- **`Page`** keeps its job but draws `StatusBar` and `KeyBar` around the rows
  and shows its status line at the top in green, amber or red.

## Wall

- `StatusBar`: "Live view", "Page 1 of 2 · 12 cameras", full date and clock.
- Tiles touch, with 1 px `Line` between them. The selected tile has a 2 dp green
  frame. Each tile has a `TileLabel` with its place in the whole camera list
  (01, 02 ...), so page 2 of a 3 x 3 wall starts at 10. Full screen, playback
  and the Playback tab show the same number.
- A failed tile shows "NO SIGNAL" in red and the real reason under it, on its
  own tile. A connecting tile shows "Connecting..." in grey. The text does not
  move (today's ticking dots go away).
- The "Update is ready in Settings" note shows as the key bar message.
- No per-tile clock, no REC mark and no "online" count (the app cannot know
  these for cameras off the current page or the NVR's recording state).
- The top bar holds the tabs. Up from the top row moves the remote onto them
  and Down comes back, as before the redesign. Left/Right move along the tabs,
  OK opens one. Down pages to the next page. Menu still opens Settings.
- No cameras: centred "No cameras yet" and the hint to press OK.

## Full screen

- Video fills the screen. The top bar and key bar sit on top of it, about 82%
  opaque, so the picture is not shrunk.
- Top bar: tile number, name, state badge, stream detail (MAIN or SUB, then
  size, codec and frame rate when known), clock.
- The badge follows the picture: LIVE in the accent colour only while the player
  is ready, CONNECTING in grey before that, NO SIGNAL in red after an error.
  `CamPlayer` gets an `onState` callback for this.
- Key bar: one hint per working key. Hints for keys that do nothing on this
  camera are left out, as today.
- PTZ mode: amber PTZ badge, 3 dp amber frame around the screen, key bar shows
  the PTZ keys.
- The "small picture" note shows in amber and PTZ errors in red, at the right
  end of the key bar.
- **Screen details setting:** the bars show when the camera opens and on any
  key press, then hide on their own after the set time: 2, 5 (default) or 10
  seconds, or "Always shown". The key that brings them back also does its job,
  so nothing needs a second press. PTZ mode and an error keep the bars up.

## Playback (layout A: docked control strip)

The seek behaviour stays as today. The layout changes, and with it the row
order (see the key change below):

- **Video above the dock.** While the dock is open the video sits in the space
  above it (letterboxed, never covered). When the dock hides, the video goes
  back to full screen.
- **Risk:** the dock hides on its own after 7 seconds, so the video changes size
  each time. Check this first on a low-end TV. If the picture flashes or
  stutters, the fallback is the dock on top of the video at 82%, as in full
  screen, with no size change.
- **On-video text,** top left: tile number, name, badge (PLAYBACK green, PAUSED
  amber, NO RECORDING red, LOADING grey). The recorded time is not repeated
  here, it is in the dock.
- A recording that fails shows "NO RECORDING" and "No recording at this time",
  never "NO SIGNAL". `CamPlayer` takes the heading as a parameter.
- **Dock**, solid `Panel`, three focus rows from top to bottom:
  1. **Date box** - "◀ Today 30 Nov ▶". Left is one day older, Right is one day
     newer, inside the 14-day window. The arrow at an end of the window is
     greyed. OK plays that day at the picked time. Replaces the 14 date chips.
  2. **Transport buttons** - -30m, -10m, -1m, Play/Pause (bigger, green), +1m,
     +10m, +30m. The big recorded time is shown to the right of the buttons.
  3. **Timeline ruler** - 24 hours across the screen, a two-digit hour label
     ("00" to "24") every hour, a tick every 30 minutes. The ticks are drawn in
     one `drawBehind`, not one box each. The times you can pick are shaded green
     (the past within the window, not the NVR's real recording list). A white
     line marks what is playing, a green line with a time flag marks where OK
     will jump. A small "24h" tag sits in the corner.
- **Key change:** the timeline is now the bottom row, so Up leaves it (it was
  Down). Up/Down move between the three rows (date at the top, timeline at the
  bottom). The dock opens on the timeline row, as today.
- Key bar under the dock: "▲▼ Date / buttons / timeline", "◀▶ Change",
  "RW FF -10m +10m", "Back Hide". The OK hint follows the focused row: "OK Play
  this day" on the date box, "OK Press" on the buttons, "OK Play here" on the
  timeline while a time is picked and "OK Pause" or "OK Play" otherwise.
- Dock hidden: a small console box top left with number, name, badge and time.
  The dock and this box follow the same Screen details time: they hide that
  long after the last key press, and any key brings them back. With "Always
  shown" the box stays and the dock hides after 7 seconds as before. The PAUSED
  badge always shows, so a paused picture is never mistaken for a frozen one.
- Out of scope: real recording blocks from the NVR, timeline zoom.

## Settings and list pages

- Same frame: `StatusBar` on top, `KeyBar` at the bottom. Tabs only on the three
  main pages, in the top bar. Sub-pages show a trail in the title ("Settings › Sources").
- **Settings** is grouped under `SectionHeader`s: Cameras (Sources, Camera
  resolution), Display (Live tile cap, Wall layout, Screen details, Focus
  color), System (App update). Same rows and actions, plus the new Focus color
  row.
- **Sources**: "Add an NVR or a camera" and "Find ONVIF cameras" stay on top,
  then a table with columns Name, Type, Address, Cameras.
- **Playback tab**: a table with No., Camera and Recordings ("Last 14 days").
- **Edit source, Camera resolution, Camera details**: same rows in the new row
  style. The text box while typing has a green frame and the mono font.
- The top bar and key bar stay fixed. Only the rows between them scroll.
- On Settings and the Playback tab the tabs are in the top bar, so Up from the
  first row reaches them. A Playback tab with no cameras starts on the tabs.
- Row order and what each row does do not change.

## Files

- `sources/Config.kt` - `FocusColor` enum, `focusColor` field, save and load.
- `ui/Widgets.kt` - colours, `Theme.focus`, shared parts.
- `ui/WallScreen.kt` - tiles, labels, tabs in the top bar.
- `ui/CamPlayer.kt` - restyle the error, "Connecting..." and missing-login views,
  error heading parameter, `onState` callback.
- `ui/FullScreen.kt` - bars, badges, PTZ frame.
- `ui/PlaybackScreen.kt` - dock layout, date box, transport row, ruler.
- `ui/SourcesScreen.kt`, `MainActivity.kt` (Settings, Camera resolution, Camera
  details) - page frame, sections, tables.

## Testing

- `./gradlew testDebugUnitTest assembleRelease` must pass. Existing playback
  time tests stay. Add a test for any new pure helper (for example the date
  box's day step and clamp). The config round-trip test
  covers `focusColor`, and an unknown name loads as Blue.
- Walk the app on a TV emulator: wall (3 x 3 with a failed camera, Down pages
  to page 2, Up from the top row reaches the tabs), full screen (normal, PTZ, details hiding after the set time), playback (all three
  dock rows, dock hidden), Settings (cycle Focus color and check the wall,
  full screen and playback follow it), Sources, Edit source. Ask before installing
  on a real TV.
