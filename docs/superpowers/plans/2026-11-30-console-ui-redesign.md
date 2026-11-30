# Console UI redesign - implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give every screen the NVR console look from `docs/superpowers/specs/2026-11-30-console-ui-redesign-design.md`.

**Architecture:** Build the shared console parts once in `ui/Widgets.kt`. Then move each screen onto them, one screen per task. Pure rules (focus colour, last wall row, day step) live outside composables and get unit tests.

**Tech stack:** Kotlin, Jetpack Compose (foundation only), Media3. No new dependency.

**Check after every task:** `./gradlew testDebugUnitTest assembleRelease`

---

> **Changed after the first build:** the tabs moved from the key bar to the top bar. Up from the wall's top row reaches them again. `Wall.onLastRow` and its test were removed. Read every mention of them below with that in mind. The spec is up to date.

## Shared names (used by every later task)

Defined in Task 1 and Task 2. Later tasks must use exactly these.

```kotlin
// sources/Config.kt
enum class FocusColor(val label: String, val accent: Long, val badgeFill: Long, val badgeText: Long, val rowFill: Long) { GREEN, BLUE, CYAN }
data class Config(..., val focusColor: FocusColor = FocusColor.BLUE)
val Wall.onLastRow: Boolean   // the selection is on the row that holds the last camera

// ui/Widgets.kt
val VideoBlack, Background, Panel, PanelOverVideo, Line, TextHigh, TextMid, TextLow, Warn, Danger, Scrim: Color
val Accent: Color             // read from Theme.focus
val SafeX = 48.dp; val SafeY = 27.dp
object Theme { var focus: FocusColor }
const val KEY_LEFT, KEY_RIGHT, KEY_UP_DOWN, KEY_ARROWS: String
fun Label(text, modifier, size, color, weight, align, mono = false, maxLines = Int.MAX_VALUE)
fun Clock(full: Boolean)
fun StatusBar(modifier, overVideo = false, fullClock = true, content: RowScope.() -> Unit)
fun StatusBar(title: String, middle: String? = null)
fun KeyBar(keys: List<Pair<String, String>>, modifier, tab, marked, tabFocus, onTab, message, messageColor, overVideo)
enum class BadgeKind { ACCENT, WARN, DANGER, GREY }
fun Badge(text: String, kind: BadgeKind, modifier)
fun TileLabel(number: Int, name: String, modifier)
fun SectionHeader(text: String)
fun TableHeader(cells: List<String>, weights: List<Float>)
fun TableRow(cells: List<String>, weights: List<Float>, modifier, onClick)
fun MenuRow(label, value = "", modifier, opens = false, onClick)
fun TextRow(...)              // unchanged parameters
fun Page(title, status, tab, tabFocus, onTab, statusColor = TextMid, content)

// ui/CamPlayer.kt
enum class CamState { CONNECTING, LIVE, FAILED }
fun CamPlayer(..., errorTitle: String = "NO SIGNAL", onState: (CamState) -> Unit = {})

// ui/PlaybackScreen.kt
fun stepDay(daysBack: Int, older: Boolean): Int
fun PlaybackScreen(cam: Cam, number: Int, showDetails: Boolean)
```

## Task 1: Config rules

**Files:** `sources/Config.kt`, `test/.../sources/SourceTest.kt`

- [ ] Add tests first: `focusColor` in the config round trip, an unknown name loads as BLUE, `Wall.onLastRow`.

```kotlin
@Test
fun wall_onLastRow() {
    assertFalse(Wall(12, 9, 0).onLastRow)   // page 1 of a 3 x 3 wall: Down pages on
    assertFalse(Wall(12, 9, 8).onLastRow)
    assertTrue(Wall(12, 9, 9).onLastRow)    // the row with the last camera
    assertTrue(Wall(12, 9, 11).onLastRow)
    assertFalse(Wall(5, 4, 3).onLastRow)
    assertTrue(Wall(5, 4, 4).onLastRow)
    assertTrue(Wall(0, 4, 0).onLastRow)     // no cameras: Down goes to the tabs
}
```

- [ ] Run the tests, see them fail to compile.
- [ ] Add `FocusColor`, `Config.focusColor`, JSON save by name and load with BLUE as the default, `Wall.onLastRow = count == 0 || selected / columns == (count - 1) / columns`.
- [ ] Run the tests, see them pass.

## Task 2: Shared parts

**Files:** `ui/Widgets.kt`

- [ ] Replace the colour list with the spec table. `Accent` becomes a getter on `Theme.focus`.
- [ ] Add `Clock`, `StatusBar`, `KeyBar` (tabs inside it), `Badge`, `TileLabel`, `SectionHeader`, `TableHeader`, `TableRow`.
- [ ] Restyle `MenuRow`, `TextRow` and `Page` (fixed bars, only the rows scroll, tabs in the key bar).
- [ ] The left and right triangles carry `︎` so no TV draws them as emoji.
- [ ] Build. Other files still compile because `Label`, `MenuRow`, `TextRow`, `Page`, `Tab` and `KeyBox` keep their old parameters.

## Task 3: CamPlayer states

**Files:** `ui/CamPlayer.kt`

- [ ] Remove the ticking dots. Connecting shows a still "Connecting..." in grey.
- [ ] A failure shows `errorTitle` in red and the reason under it.
- [ ] The missing-login view gets an amber heading.
- [ ] Report `CamState` through `onState`.

## Task 4: Wall

**Files:** `ui/WallScreen.kt`

- [ ] `StatusBar("Live view", "Page 1 of 2 · 12 cameras")`, tiles with 1 dp lines, `TileLabel(index + 1, name)`, 2 dp accent frame on the selected tile.
- [ ] `KeyBar` with the tabs. Down goes to the tabs only when `wall.onLastRow`. Up leaves the tabs. The update note is the key bar message.

## Task 5: Full screen

**Files:** `ui/FullScreen.kt`

- [ ] Bars on top of the video (`overVideo = true`). Badge from `CamState`: LIVE, CONNECTING, NO SIGNAL.
- [ ] PTZ: amber badge, 3 dp amber frame, PTZ keys. Small-picture note amber, PTZ error red, both as the key bar message.
- [ ] Bars show when `showDetails || ptz || status != null`.

## Task 6: Playback

**Files:** `ui/PlaybackScreen.kt`, `test/.../ui/PlaybackTimeTest.kt`, `MainActivity.kt` (pass `number`)

- [ ] Test first:

```kotlin
@Test
fun stepDay_staysInWindow() {
    assertEquals(1, stepDay(0, older = true))
    assertEquals(0, stepDay(0, older = false))
    assertEquals(PLAYBACK_DAYS - 1, stepDay(PLAYBACK_DAYS - 1, older = true))
    assertEquals(PLAYBACK_DAYS - 2, stepDay(PLAYBACK_DAYS - 1, older = false))
}
```

- [ ] Layout: a column with the video box on top (weight 1) and, while the dock is open, the dock and the key bar under it. The `CamPlayer` call stays in the same place in both states, so the player is never rebuilt.
- [ ] Dock rows from the top: date box, transport buttons with the big recorded time, ruler. Row order for Up/Down follows the screen.
- [ ] Ruler: one `drawBehind` for the band, ticks and both lines. Hour labels "00" to "24".
- [ ] On-video box: number, name, badge. Time only when the dock is hidden. PAUSED shows even with Screen details = Hidden.
- [ ] `PlaybackTab` becomes a table: No., Camera, Recordings.
- [ ] Delete the private colour list, `DateStrip` and `ControlChip`.

## Task 7: Settings and list pages

**Files:** `MainActivity.kt`, `ui/SourcesScreen.kt`

- [ ] `Theme.focus` is set in `onCreate` and kept in step in `App()`.
- [ ] Settings: section headers, `opens = true` on Sources and Camera resolution, new Focus color row that cycles the three choices.
- [ ] Sources: two action rows, then a table (Name, Type, Address, Cameras). Titles carry a trail.
- [ ] Status colours: plain hints grey, results accent, warnings amber, failures red.

## Task 8: Checks

- [ ] `./gradlew testDebugUnitTest assembleRelease`
- [ ] Walk the app on a TV emulator as listed in the spec's Testing section.
- [ ] Ask before installing on a real TV. The playback resize risk needs a real low-end TV.
