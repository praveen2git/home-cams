package com.home.cams.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.home.cams.sources.FocusColor
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

val VideoBlack = Color(0xFF000000)
val Background = Color(0xFF0A0A0E)
val Panel = Color(0xFF14141A)
/** [Panel] at the configured overlay opacity, for bars and docks that lie on top of video. */
val PanelOverVideo: Color get() = Color(0xFF111116).copy(alpha = Theme.overlayOpacity / 100f)
val Line = Color(0xFF272730)
val BorderSubtle = Color(0x1FFFFFFF)
val DividerSubtle = Color(0x12FFFFFF)
val TextHigh = Color(0xFFF4F4F5)
val TextMid = Color(0xFFA1A1AA)
val TextLow = Color(0xFF71717A)
val Warn = Color(0xFFF59E0B)
val Danger = Color(0xFFEF4444)
val Scrim = Color(0xCC0A0A0E)
val ControlFill = Color(0xC718181E)

val CardShape = RoundedCornerShape(12.dp)
val ControlShape = RoundedCornerShape(8.dp)
val ChipShape = RoundedCornerShape(6.dp)
val KeyCapShape = RoundedCornerShape(4.dp)

/** TV overscan: text and buttons stay this far from the screen edges. */
val SafeX = 48.dp
val SafeY = 27.dp

/** Display choices picked in Settings. Every screen reads them, so a change shows at once. */
object Theme {
    var focus by mutableStateOf(FocusColor.BLUE)
    var overlayOpacity by mutableIntStateOf(60)
}

val Accent: Color get() = Color(Theme.focus.accent)

// U+FE0E keeps the side triangles as plain text. Without it some TVs draw them as colour emoji.
const val KEY_LEFT = "◀︎"
const val KEY_RIGHT = "▶︎"
const val KEY_UP_DOWN = "▲▼"
const val KEY_ARROWS = "$KEY_LEFT$KEY_UP_DOWN$KEY_RIGHT"

private val CLOCK_FULL = DateTimeFormatter.ofPattern("EEE d MMM · h:mm:ss a", Locale.US)
private val CLOCK_TIME = DateTimeFormatter.ofPattern("h:mm:ss a", Locale.US)

fun Modifier.topVideoScrim(): Modifier = background(
    Brush.verticalGradient(listOf(Color(0xB8000000), Color.Transparent))
)

fun Modifier.bottomVideoScrim(): Modifier = background(
    Brush.verticalGradient(listOf(Color.Transparent, Color(0xC7000000)))
)

@Composable
fun Label(
    text: String,
    modifier: Modifier = Modifier,
    size: Int = 16,
    color: Color = TextMid,
    weight: FontWeight = FontWeight.Normal,
    align: TextAlign = TextAlign.Start,
    mono: Boolean = false,
    maxLines: Int = Int.MAX_VALUE
) {
    BasicText(
        text, modifier,
        TextStyle(
            color = color, fontSize = size.sp, fontWeight = weight, textAlign = align,
            fontFeatureSettings = if (mono) "tnum" else null
        ),
        overflow = TextOverflow.Ellipsis, softWrap = maxLines != 1, maxLines = maxLines
    )
}

/** A full-screen box that takes the remote's keys. [onKey] returns true when it used the key. */
@Composable
fun KeyBox(modifier: Modifier = Modifier, onKey: (KeyEvent) -> Boolean, content: @Composable () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(modifier.fillMaxSize().onPreviewKeyEvent(onKey).focusRequester(focus).focusable()) { content() }
}

private fun Modifier.lineBelow() = drawBehind {
    val h = 1.dp.toPx()
    drawRect(DividerSubtle, Offset(0f, size.height - h), Size(size.width, h))
}

private fun Modifier.lineAbove() = drawBehind { drawRect(DividerSubtle, size = Size(size.width, 1.dp.toPx())) }

/** The date and time, or the time only. Only the top bar uses it, so one clock ticks at a time. */
@Composable
fun Clock(full: Boolean) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = LocalDateTime.now()
        }
    }
    Label(now.format(if (full) CLOCK_FULL else CLOCK_TIME), size = 14, color = TextHigh, weight = FontWeight.Medium, mono = true, maxLines = 1)
}

/** The top bar: [content] on the left, the clock on the right. [overVideo] floats it as a translucent rounded bar. */
@Composable
fun StatusBar(
    modifier: Modifier = Modifier,
    overVideo: Boolean = false,
    fullClock: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val barModifier = if (overVideo) {
        modifier
            .padding(start = SafeX, end = SafeX, top = SafeY)
            .fillMaxWidth()
            .clip(CardShape)
            .background(PanelOverVideo)
            .border(1.dp, BorderSubtle, CardShape)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    } else {
        modifier
            .fillMaxWidth()
            .background(Panel)
            .lineBelow()
            .padding(start = SafeX, end = SafeX, top = SafeY, bottom = 8.dp)
    }
    Row(barModifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        content()
        Clock(fullClock)
    }
}

/**
 * The top bar of a page: a title, which can hold a trail, and a quiet text after it.
 * A main page passes its [tab], and the tabs then take the title's place.
 */
@Composable
fun StatusBar(
    title: String,
    middle: String? = null,
    tab: Tab? = null,
    marked: Tab? = null,
    tabFocus: FocusRequester? = null,
    onTab: ((Tab) -> Unit)? = null
) {
    StatusBar {
        if (tab != null) TabBar(tab, marked, tabFocus, onTab)
        else Label(title, size = 18, color = TextHigh, weight = FontWeight.SemiBold, maxLines = 1)
        Label(middle.orEmpty(), Modifier.weight(1f).padding(start = 12.dp), size = 13, maxLines = 1)
    }
}

/** The three top-level places. */
enum class Tab(val label: String) { LIVE("Live"), PLAYBACK("Playback"), SETTINGS("Settings") }

/**
 * The tabs inside the top bar. With [onTab] the tabs take focus and OK opens one.
 * Without it the screen handles the keys itself and shows where the remote is through [marked].
 * [focus] goes on the current tab, for a page that has no row to focus.
 */
@Composable
private fun TabBar(current: Tab, marked: Tab?, focus: FocusRequester?, onTab: ((Tab) -> Unit)?) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Tab.entries.forEach { tab ->
            var focused by remember { mutableStateOf(false) }
            val hasFocus = focused || marked == tab
            val isCurrent = tab == current
            var m: Modifier = Modifier
            if (isCurrent && focus != null) m = m.focusRequester(focus)
            if (onTab != null) {
                m = m.onFocusChanged { focused = it.isFocused }
                    .clickable(remember { MutableInteractionSource() }, indication = null) { onTab(tab) }
            }
            val fill = when {
                isCurrent -> Color(Theme.focus.rowFill)
                hasFocus -> Color(0x14FFFFFF)
                else -> Color.Transparent
            }
            val border = when {
                hasFocus -> Accent
                isCurrent -> Accent.copy(alpha = 0.45f)
                else -> Color.Transparent
            }
            Box(
                m
                    .clip(ControlShape)
                    .background(fill)
                    .border(if (hasFocus) 2.dp else 1.dp, border, ControlShape)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Label(
                    tab.label, size = 15, maxLines = 1,
                    color = if (isCurrent || hasFocus) TextHigh else TextMid,
                    weight = if (isCurrent || hasFocus) FontWeight.SemiBold else FontWeight.Medium
                )
            }
        }
    }
}

/**
 * The bottom bar. [keys] are key hints, each a key name and what it does.
 * When space runs out the hints are cut first, never the [message].
 */
@Composable
fun KeyBar(
    keys: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
    message: String? = null,
    messageColor: Color = Warn,
    overVideo: Boolean = false,
    embedded: Boolean = false
) {
    val barModifier = when {
        embedded -> modifier
            .fillMaxWidth()
            .background(Color(0x52000000))
            .lineAbove()
            .padding(horizontal = 16.dp, vertical = 8.dp)
        overVideo -> modifier
            .padding(start = SafeX, end = SafeX, bottom = SafeY)
            .fillMaxWidth()
            .clip(CardShape)
            .background(PanelOverVideo)
            .border(1.dp, BorderSubtle, CardShape)
            .padding(horizontal = 16.dp, vertical = 8.dp)
        else -> modifier
            .fillMaxWidth()
            .background(Panel)
            .lineAbove()
            .padding(start = SafeX, end = SafeX, top = 8.dp, bottom = SafeY)
    }
    Row(
        barModifier,
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically
    ) {
        Row(Modifier.weight(1f).clipToBounds(), Arrangement.spacedBy(16.dp, Alignment.End), Alignment.CenterVertically) {
            keys.forEach { (key, text) ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Label(
                        key,
                        Modifier
                            .background(Color(0x14FFFFFF), KeyCapShape)
                            .border(1.dp, BorderSubtle, KeyCapShape)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        size = 11, color = TextHigh, weight = FontWeight.Medium, mono = true, maxLines = 1
                    )
                    Label(text, size = 12, color = TextMid, maxLines = 1)
                }
            }
        }
        if (message != null) Label(message, size = 12, color = messageColor, weight = FontWeight.Medium, maxLines = 1)
    }
}

enum class BadgeKind { ACCENT, WARN, DANGER, GREY }

/** A small status chip such as Live or Paused, optionally showing a live accent dot. */
@Composable
fun Badge(text: String, kind: BadgeKind, modifier: Modifier = Modifier, dot: Boolean = false) {
    val (fill, ink) = when (kind) {
        BadgeKind.ACCENT -> Color(Theme.focus.badgeFill) to Color(Theme.focus.badgeText)
        BadgeKind.WARN -> Color(0xFF78350F) to Color(0xFFFCD34D)
        BadgeKind.DANGER -> Color(0xFF7F1D1D) to Color(0xFFFCA5A5)
        BadgeKind.GREY -> Color(0xFF272730) to TextHigh
    }
    Row(
        modifier.background(fill, ChipShape).padding(horizontal = 8.dp, vertical = 2.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically
    ) {
        if (dot) Box(Modifier.size(6.dp).background(Accent, CircleShape))
        Label(text, size = 11, color = ink, weight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** "01 Cam 1" on a dark chip. [number] is the camera's place in the whole list, from 1. */
@Composable
fun TileLabel(number: Int, name: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .background(Scrim, ChipShape)
            .border(1.dp, BorderSubtle, ChipShape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically
    ) {
        Label("%02d".format(number), size = 12, color = Accent, weight = FontWeight.SemiBold, mono = true, maxLines = 1)
        Label(name, size = 12, color = TextHigh, weight = FontWeight.Medium, maxLines = 1)
    }
}

/**
 * A page of rows between the top bar and the key bar. The bars stay put and only the rows scroll.
 * A main page passes its [tab] to show the tabs in the top bar.
 */
@Composable
fun Page(
    title: String,
    status: String? = null,
    tab: Tab? = null,
    tabFocus: FocusRequester? = null,
    onTab: (Tab) -> Unit = {},
    statusColor: Color = TextMid,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxSize().background(Background)) {
        StatusBar(title, tab = tab, tabFocus = tabFocus, onTab = onTab)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = SafeX, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (status != null) Label(status, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), size = 14, color = statusColor)
            content()
        }
        KeyBar(listOf(KEY_UP_DOWN to "Move", "OK" to "Select", "Back" to "Back"))
    }
}

/** A small grey heading above a group of rows. */
@Composable
fun SectionHeader(text: String) {
    Label(
        text, Modifier.padding(start = 8.dp, top = 8.dp, bottom = 2.dp),
        size = 12, color = TextLow, weight = FontWeight.SemiBold
    )
}

/** A rounded dark card grouping related rows. */
@Composable
fun SectionCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(ControlShape)
            .background(Panel)
            .border(1.dp, BorderSubtle, ControlShape),
        content = content
    )
}

/** The look of a row: a thin divider under it, and an accent left edge on a lit background when focused. */
private fun Modifier.consoleRow(focused: Boolean, accent: Color, fill: Color) = this
    .background(if (focused) fill else Color.Transparent)
    .drawBehind {
        val h = 1.dp.toPx()
        drawRect(DividerSubtle, Offset(0f, size.height - h), Size(size.width, h))
        if (focused) drawRect(accent, size = Size(3.dp.toPx(), size.height))
    }
    .padding(horizontal = 16.dp, vertical = 8.dp)

/** One row of a page. OK on the remote presses it. [opens] marks a row that leads to another page. */
@Composable
fun MenuRow(label: String, value: String = "", modifier: Modifier = Modifier, opens: Boolean = false, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .consoleRow(focused, Accent, Color(Theme.focus.rowFill)),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Label(label, size = 16, color = TextHigh, weight = FontWeight.Medium)
        Label(value, Modifier.weight(1f), size = 14, color = if (focused) Accent else TextMid, align = TextAlign.End)
        if (opens) Label("›", size = 16, color = if (focused) Accent else TextLow)
    }
}

/** The grey heading line of a table. [weights] are the column widths, the same as in its [TableRow]s. */
@Composable
fun TableHeader(cells: List<String>, weights: List<Float>) {
    Row(Modifier.fillMaxWidth().lineBelow().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(16.dp)) {
        cells.forEachIndexed { i, cell ->
            Label(cell, Modifier.weight(weights[i]), size = 12, color = TextLow, weight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/** A row with several columns. OK on the remote presses it. */
@Composable
fun TableRow(cells: List<String>, weights: List<Float>, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .consoleRow(focused, Accent, Color(Theme.focus.rowFill)),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        cells.forEachIndexed { i, cell ->
            Label(
                cell, Modifier.weight(weights[i]), size = if (i == 0) 16 else 14, maxLines = 1,
                color = if (i == 0) TextHigh else if (focused) Accent else TextMid,
                weight = if (i == 0) FontWeight.Medium else FontWeight.Normal
            )
        }
    }
}

/** A row that opens a text box when pressed. OK on the keyboard saves, Back cancels. */
@Composable
fun TextRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text,
    /** What an empty box starts with, so the viewer types less. */
    start: String = "",
    onValue: (String) -> Unit
) {
    var editing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(TextFieldValue()) }
    val rowFocus = remember { FocusRequester() }
    val fieldFocus = remember { FocusRequester() }
    val ime = LocalSoftwareKeyboardController.current
    fun close() {
        runCatching { rowFocus.requestFocus() }
        editing = false
    }

    val shown = when {
        value.isEmpty() -> "Not set"
        password -> "•".repeat(6)
        else -> value
    }
    MenuRow(label, shown, modifier.focusRequester(rowFocus)) {
        // The cursor goes to the end, or typing would land in front of the old text.
        text = value.ifEmpty { start }.let { TextFieldValue(it, TextRange(it.length)) }
        editing = true
    }
    if (editing) {
        BackHandler { close() }
        LaunchedEffect(Unit) {
            fieldFocus.requestFocus()
            ime?.show()
        }
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            textStyle = TextStyle(color = TextHigh, fontSize = 16.sp, fontFeatureSettings = "tnum"),
            cursorBrush = SolidColor(Accent),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                imeAction = ImeAction.Done,
                keyboardType = if (password) KeyboardType.Password else keyboard
            ),
            keyboardActions = KeyboardActions(onDone = {
                onValue(if (password) text.text else text.text.trim())
                close()
            }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(fieldFocus)
                .background(Color(0x0DFFFFFF), ControlShape)
                .border(2.dp, Accent, ControlShape)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}
