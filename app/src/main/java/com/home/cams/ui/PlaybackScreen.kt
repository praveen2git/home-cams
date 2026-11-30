package com.home.cams.ui

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.home.cams.sources.Cam
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

const val PLAYBACK_DAYS = 14
private const val DAY_MINUTES = 24 * 60
private const val HUD_HIDE_MS = 7_000L

private val DATE_TEXT = DateTimeFormatter.ofPattern("EEE d MMM")
private val SHORT_DATE_TEXT = DateTimeFormatter.ofPattern("d MMM")
private val FULL_TEXT = DateTimeFormatter.ofPattern("EEE d MMM HH:mm:ss")

private val TrackFill = Color(0xFF1A1A1A)

/** The dock's rows, from the top of the screen down. */
private enum class PlaybackRow { DATES, CONTROLS, TIMELINE }

/** A jump button. [minutes] 0 is the Play/Pause button. */
private data class JumpControl(val label: String, val minutes: Long)

private val QUICK_CONTROLS = listOf(
    JumpControl("-30m", -30L),
    JumpControl("-10m", -10L),
    JumpControl("-1m", -1L),
    JumpControl("Pause", 0L),
    JumpControl("+1m", 1L),
    JumpControl("+10m", 10L),
    JumpControl("+30m", 30L)
)
private val PLAY_PAUSE_INDEX = QUICK_CONTROLS.indexOfFirst { it.minutes == 0L }

/** The picker's choice as a time: [daysBack] days before [today], [minute] minutes after midnight. */
fun pickedTime(today: LocalDate, daysBack: Int, minute: Int): LocalDateTime =
    today.minusDays(daysBack.toLong()).atStartOfDay().plusMinutes(minute.toLong())

/** Where a jump of [minutes] lands, counted from what is on screen now. It never goes past [now]. */
fun jumpTime(start: LocalDateTime, positionMs: Long, minutes: Long, now: LocalDateTime): LocalDateTime =
    minOf(start.plusSeconds(positionMs / 1000).plusMinutes(minutes), now.minusMinutes(1))

/** Initial playback start time: 30 minutes ago, aligned to the minute. */
fun defaultPlaybackStart(now: LocalDateTime): LocalDateTime =
    now.minusMinutes(30).withSecond(0).withNano(0)

/** Latest selectable minute of the day for [daysBack] days before [today]. */
fun maxMinuteForDay(today: LocalDate, daysBack: Int, now: LocalDateTime): Int =
    if (today.minusDays(daysBack.toLong()) == now.toLocalDate()) (now.hour * 60 + now.minute - 1).coerceAtLeast(0)
    else DAY_MINUTES - 1

/** Clamps [daysBack] and [minute] into the valid 14-day window ending before [now]. */
fun clampPlaybackTime(today: LocalDate, daysBack: Int, minute: Int, now: LocalDateTime): LocalDateTime {
    val safeDay = daysBack.coerceIn(0, PLAYBACK_DAYS - 1)
    val safeMinute = minute.coerceIn(0, maxMinuteForDay(today, safeDay, now))
    return pickedTime(today, safeDay, safeMinute)
}

/** Step size for timeline scrubbing so tapping is 1-minute precise and holding moves quickly. */
fun scrubStepMinutes(repeatCount: Int): Int = when {
    repeatCount >= 15 -> 15
    repeatCount >= 5 -> 5
    else -> 1
}

/** Current playback timestamp on screen, clamped so it never runs past [now]. */
fun livePlaybackTime(start: LocalDateTime, positionMs: Long, now: LocalDateTime): LocalDateTime =
    minOf(start.plusSeconds((positionMs / 1000).coerceAtLeast(0L)), now)

/** The date box's next day: one day [older] or one day newer, kept inside the 14-day window. */
fun stepDay(daysBack: Int, older: Boolean): Int =
    (daysBack + if (older) 1 else -1).coerceIn(0, PLAYBACK_DAYS - 1)

private fun dayLabel(today: LocalDate, daysBack: Int): String {
    val date = today.minusDays(daysBack.toLong())
    return when (daysBack) {
        0 -> "Today ${date.format(SHORT_DATE_TEXT)}"
        1 -> "Yesterday ${date.format(SHORT_DATE_TEXT)}"
        else -> date.format(DATE_TEXT)
    }
}

private fun daysBackFor(today: LocalDate, date: LocalDate): Int =
    ChronoUnit.DAYS.between(date, today).toInt().coerceIn(0, PLAYBACK_DAYS - 1)

private val TAB_COLUMNS = listOf("No.", "Camera", "Recordings")
private val TAB_WEIGHTS = listOf(0.12f, 0.5f, 0.38f)

/** The Playback tab: the cameras that have recordings. [onOpen] gets the camera's place in [cams]. */
@Composable
fun PlaybackTab(cams: List<Cam>, onTab: (Tab) -> Unit, onOpen: (Int) -> Unit) {
    val list = remember(cams) { cams.withIndex().filter { it.value.playbackUri(LocalDateTime.now()) != null } }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    Page(
        "Playback",
        if (list.isEmpty()) "No camera here has recordings. Playback needs an NVR that supports it. Add one in Settings › Sources."
        else "Pick a camera to play recordings and choose a date or time",
        tab = Tab.PLAYBACK,
        // With no camera to focus, the remote starts on the tabs.
        tabFocus = first.takeIf { list.isEmpty() },
        onTab = onTab,
        statusColor = if (list.isEmpty()) Warn else TextMid
    ) {
        if (list.isNotEmpty()) TableHeader(TAB_COLUMNS, TAB_WEIGHTS)
        list.forEachIndexed { i, (index, cam) ->
            TableRow(
                listOf("%02d".format(index + 1), cam.name, "Last $PLAYBACK_DAYS days"), TAB_WEIGHTS,
                if (i == 0) Modifier.focusRequester(first) else Modifier
            ) { onOpen(index) }
        }
    }
}

/**
 * Recorded video with a control dock under it: a date box, jump buttons and a 24-hour ruler. The dock hides on its own while the
 * video plays, and the video then fills the screen. [number] is the camera's place in the whole list, from 1.
 * [detailsSeconds] is how long the dock and the on-video details stay up after the last key press. 0 keeps the details up.
 * There is no speed control (Media3 RTSP has no Scale header), so seeking restarts the stream at the new time.
 */
@Composable
fun PlaybackScreen(cam: Cam, number: Int, detailsSeconds: Int) {
    val initialNow = remember { LocalDateTime.now() }
    var playingStart by remember(cam.id) { mutableStateOf(defaultPlaybackStart(initialNow)) }
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    var positionMs by remember(playingStart) { mutableLongStateOf(0L) }
    var playbackState by remember(playingStart) { mutableIntStateOf(Player.STATE_BUFFERING) }
    var hasError by remember(playingStart) { mutableStateOf(false) }
    var paused by remember(playingStart) { mutableStateOf(false) }

    var hudVisible by remember { mutableStateOf(true) }
    var focusRow by remember { mutableStateOf(PlaybackRow.TIMELINE) }
    var controlIndex by remember { mutableIntStateOf(PLAY_PAUSE_INDEX) }
    var draftDay by remember(cam.id) { mutableIntStateOf(daysBackFor(initialNow.toLocalDate(), playingStart.toLocalDate())) }
    var draftMinute by remember(cam.id) { mutableIntStateOf(playingStart.hour * 60 + playingStart.minute) }
    var scrubbing by remember { mutableStateOf(false) }
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val now = LocalDateTime.now()
    val today = now.toLocalDate()
    val currentPlayTime = livePlaybackTime(playingStart, positionMs, now)
    val isReady = playbackState == Player.STATE_READY

    // Poll player progress so the on-screen time and the ruler's playing line keep moving.
    LaunchedEffect(player, playingStart) {
        while (true) {
            val p = player
            if (p != null) {
                positionMs = p.currentPosition.coerceAtLeast(0L)
                playbackState = p.playbackState
                hasError = p.playerError != null
            }
            delay(250L)
        }
    }

    // Keep the ruler's pick line on the playing time when the user is not scrubbing.
    LaunchedEffect(currentPlayTime, scrubbing) {
        if (!scrubbing) {
            draftDay = daysBackFor(LocalDate.now(), currentPlayTime.toLocalDate())
            draftMinute = currentPlayTime.hour * 60 + currentPlayTime.minute
        }
    }

    // Hide the dock while video is playing and the user is idle.
    LaunchedEffect(hudVisible, lastInteractionMs, paused, scrubbing, playbackState) {
        if (!hudVisible || paused || scrubbing || playbackState != Player.STATE_READY) return@LaunchedEffect
        delay(if (detailsSeconds > 0) detailsSeconds * 1000L else HUD_HIDE_MS)
        hudVisible = false
    }

    // The on-video details come back on any key press and hide again after the set time.
    var infoUp by remember { mutableStateOf(true) }
    LaunchedEffect(lastInteractionMs, detailsSeconds) {
        infoUp = true
        if (detailsSeconds > 0) {
            delay(detailsSeconds * 1000L)
            infoUp = false
        }
    }

    fun noteInteraction() {
        lastInteractionMs = System.currentTimeMillis()
    }

    fun seekTo(target: LocalDateTime) {
        val currentNow = LocalDateTime.now()
        val bounded = minOf(target, currentNow.minusMinutes(1))
        val oldest = currentNow.toLocalDate().minusDays((PLAYBACK_DAYS - 1).toLong()).atStartOfDay()
        val clamped = if (bounded.isBefore(oldest)) oldest else bounded
        paused = false
        scrubbing = false
        playingStart = clamped
        draftDay = daysBackFor(currentNow.toLocalDate(), clamped.toLocalDate())
        draftMinute = clamped.hour * 60 + clamped.minute
        noteInteraction()
    }

    fun jumpBy(minutes: Long) {
        seekTo(jumpTime(playingStart, player?.currentPosition ?: positionMs, minutes, LocalDateTime.now()))
    }

    fun togglePause() {
        val p = player ?: return
        val nextPaused = !paused
        paused = nextPaused
        p.playWhenReady = !nextPaused
        if (!nextPaused && p.playbackState == Player.STATE_IDLE) p.prepare()
        noteInteraction()
    }

    /** Moves the date box one day and keeps the picked minute inside that day. */
    fun changeDay(older: Boolean) {
        val currentNow = LocalDateTime.now()
        draftDay = stepDay(draftDay, older)
        draftMinute = draftMinute.coerceAtMost(maxMinuteForDay(currentNow.toLocalDate(), draftDay, currentNow))
        scrubbing = true
        noteInteraction()
    }

    // Only intercept Back to close the dock while video is ready; otherwise Back exits Playback immediately.
    BackHandler(enabled = hudVisible && isReady) {
        scrubbing = false
        hudVisible = false
    }

    KeyBox(Modifier.background(VideoBlack), onKey = { e ->
        if (e.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@KeyBox false
        val native = e.nativeKeyEvent
        val code = native.keyCode
        val currentNow = LocalDateTime.now()
        val currentToday = currentNow.toLocalDate()

        // Media keys work regardless of whether the dock is open.
        when (code) {
            KeyEvent.KEYCODE_MEDIA_REWIND -> {
                jumpBy(-10L)
                return@KeyBox true
            }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                jumpBy(10L)
                return@KeyBox true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                hudVisible = true
                togglePause()
                return@KeyBox true
            }
        }

        if (!hudVisible) {
            when (code) {
                KeyEvent.KEYCODE_DPAD_LEFT -> jumpBy(-1L)
                KeyEvent.KEYCODE_DPAD_RIGHT -> jumpBy(1L)
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_INFO -> {
                    hudVisible = true
                    focusRow = PlaybackRow.TIMELINE
                    noteInteraction()
                }
                else -> return@KeyBox false
            }
            return@KeyBox true
        }

        noteInteraction()
        when (code) {
            // The rows follow the screen: the date box is on top and the timeline at the bottom.
            KeyEvent.KEYCODE_DPAD_UP -> focusRow = PlaybackRow.entries[(focusRow.ordinal - 1).coerceAtLeast(0)]
            KeyEvent.KEYCODE_DPAD_DOWN -> focusRow = PlaybackRow.entries[(focusRow.ordinal + 1).coerceAtMost(PlaybackRow.entries.size - 1)]
            KeyEvent.KEYCODE_DPAD_LEFT -> when (focusRow) {
                PlaybackRow.TIMELINE -> {
                    val step = scrubStepMinutes(native.repeatCount)
                    draftMinute = (draftMinute - step).coerceIn(0, maxMinuteForDay(currentToday, draftDay, currentNow))
                    scrubbing = true
                }
                PlaybackRow.CONTROLS -> controlIndex = (controlIndex - 1).coerceAtLeast(0)
                PlaybackRow.DATES -> changeDay(older = true)
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> when (focusRow) {
                PlaybackRow.TIMELINE -> {
                    val step = scrubStepMinutes(native.repeatCount)
                    draftMinute = (draftMinute + step).coerceIn(0, maxMinuteForDay(currentToday, draftDay, currentNow))
                    scrubbing = true
                }
                PlaybackRow.CONTROLS -> controlIndex = (controlIndex + 1).coerceAtMost(QUICK_CONTROLS.lastIndex)
                PlaybackRow.DATES -> changeDay(older = false)
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> when (focusRow) {
                PlaybackRow.TIMELINE -> {
                    if (scrubbing) seekTo(clampPlaybackTime(currentToday, draftDay, draftMinute, currentNow))
                    else togglePause()
                }
                PlaybackRow.CONTROLS -> {
                    val item = QUICK_CONTROLS[controlIndex]
                    if (item.minutes == 0L) togglePause() else jumpBy(item.minutes)
                }
                PlaybackRow.DATES -> seekTo(clampPlaybackTime(currentToday, draftDay, draftMinute, currentNow))
            }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_INFO -> {
                if (isReady) {
                    scrubbing = false
                    hudVisible = false
                }
            }
            else -> return@KeyBox false
        }
        true
    }) {
        Column(Modifier.fillMaxSize()) {
            // The video box stays in this place whether the dock is open or not, so the player is never rebuilt.
            // shortcut: the video changes size when the dock opens and hides. If a low-end TV flashes or stutters on
            // that, lay the dock on top of the video (PanelOverVideo) as full screen does.
            Box(Modifier.weight(1f).fillMaxWidth()) {
                // A new start time gives a new address, so the player restarts there.
                CamPlayer(
                    cam.playbackUri(playingStart).orEmpty(),
                    tile = false,
                    modifier = Modifier.fillMaxSize(),
                    errorText = { "No recording at this time" },
                    errorTitle = "NO RECORDING",
                    onPlayer = { player = it }
                )
                // With the details hidden and the dock closed only PAUSED shows, so a paused picture never looks frozen.
                val showInfo = hudVisible || infoUp
                if (showInfo || paused) {
                    Row(
                        Modifier
                            .padding(start = SafeX, top = SafeY)
                            .background(Scrim)
                            .clickable(remember { MutableInteractionSource() }, indication = null) {
                                hudVisible = true
                                noteInteraction()
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showInfo) {
                            Label("%02d".format(number), size = 14, color = Accent, weight = FontWeight.SemiBold, mono = true)
                            Label(cam.name, size = 14, color = TextHigh, weight = FontWeight.Medium)
                        }
                        when {
                            paused -> Badge("PAUSED", BadgeKind.WARN)
                            isReady -> Badge("PLAYBACK", BadgeKind.ACCENT)
                            hasError -> Badge("NO RECORDING", BadgeKind.DANGER)
                            else -> Badge("LOADING", BadgeKind.GREY)
                        }
                        // The dock shows the time itself, so it is only repeated here when the dock is hidden.
                        if (showInfo && !hudVisible) Label(currentPlayTime.format(FULL_TEXT), size = 14, color = TextHigh, mono = true)
                    }
                }
            }

            if (hudVisible) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Panel)
                        .drawBehind { drawRect(Line, size = Size(size.width, 1.dp.toPx())) }
                        .padding(horizontal = SafeX, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val maxMin = maxMinuteForDay(today, draftDay, now)
                    val playingSameDay = currentPlayTime.toLocalDate() == today.minusDays(draftDay.toLong())
                    val playingMinute = (currentPlayTime.hour * 60 + currentPlayTime.minute).coerceIn(0, DAY_MINUTES - 1)

                    DateBox(
                        text = dayLabel(today, draftDay),
                        focused = focusRow == PlaybackRow.DATES,
                        canOlder = draftDay < PLAYBACK_DAYS - 1,
                        canNewer = draftDay > 0,
                        onStep = { older ->
                            focusRow = PlaybackRow.DATES
                            changeDay(older)
                        }
                    )

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        QUICK_CONTROLS.forEachIndexed { idx, item ->
                            val playPause = item.minutes == 0L
                            TransportButton(
                                text = if (playPause) (if (paused) "Play" else "Pause") else item.label,
                                focused = focusRow == PlaybackRow.CONTROLS && controlIndex == idx,
                                big = playPause,
                                onClick = {
                                    focusRow = PlaybackRow.CONTROLS
                                    controlIndex = idx
                                    if (playPause) togglePause() else jumpBy(item.minutes)
                                }
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Label(currentPlayTime.format(FULL_TEXT), size = 22, color = TextHigh, weight = FontWeight.Medium, mono = true, maxLines = 1)
                    }

                    Ruler(
                        draftMinute = draftMinute,
                        maxMinute = maxMin,
                        playingMinute = playingMinute.takeIf { playingSameDay },
                        focused = focusRow == PlaybackRow.TIMELINE,
                        onSelectMinute = { minute ->
                            focusRow = PlaybackRow.TIMELINE
                            seekTo(clampPlaybackTime(today, draftDay, minute, LocalDateTime.now()))
                        }
                    )
                }
                // The OK hint says what OK does on the focused row.
                val okText = when (focusRow) {
                    PlaybackRow.DATES -> "Play this day"
                    PlaybackRow.CONTROLS -> "Press"
                    PlaybackRow.TIMELINE -> if (scrubbing) "Play here" else if (paused) "Play" else "Pause"
                }
                KeyBar(
                    listOf(
                        KEY_UP_DOWN to "Date / buttons / timeline",
                        "$KEY_LEFT$KEY_RIGHT" to "Change",
                        "OK" to okText,
                        "RW FF" to "-10m +10m",
                        "Back" to "Hide"
                    )
                )
            }
        }
    }
}

/** "< Today 30 Nov >": Left is one day older, Right one day newer. An arrow is greyed at the end of the window. */
@Composable
private fun DateBox(text: String, focused: Boolean, canOlder: Boolean, canNewer: Boolean, onStep: (older: Boolean) -> Unit) {
    Row(
        Modifier
            .border(if (focused) 2.dp else 1.dp, if (focused) Accent else Line)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Label(
            KEY_LEFT, Modifier.clickable(remember { MutableInteractionSource() }, indication = null) { onStep(true) },
            size = 13, color = if (canOlder) TextHigh else Line
        )
        Label(text, Modifier.width(150.dp), size = 15, color = if (focused) Accent else TextHigh, weight = FontWeight.Medium, align = TextAlign.Center, maxLines = 1)
        Label(
            KEY_RIGHT, Modifier.clickable(remember { MutableInteractionSource() }, indication = null) { onStep(false) },
            size = 13, color = if (canNewer) TextHigh else Line
        )
    }
}

/** A jump button. The [big] one is Play/Pause, in the accent colour. */
@Composable
private fun TransportButton(text: String, focused: Boolean, big: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .background(if (big) Color(Theme.focus.badgeFill) else Color.Transparent)
            .border(if (focused) 2.dp else 1.dp, if (focused) Accent else Line)
            .padding(horizontal = if (big) 24.dp else 16.dp, vertical = if (big) 8.dp else 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Label(
            text, size = if (big) 15 else 13, mono = !big, maxLines = 1,
            color = if (big) Color(Theme.focus.badgeText) else if (focused) Accent else TextHigh,
            weight = if (big || focused) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

/**
 * The 24-hour ruler. The shaded band is the time that can be picked (the past, not the NVR's real recording list).
 * The white line is what plays now. The accent line with the time flag is where OK will jump.
 */
@Composable
private fun Ruler(
    draftMinute: Int,
    maxMinute: Int,
    playingMinute: Int?,
    focused: Boolean,
    onSelectMinute: (Int) -> Unit
) {
    val accent = Accent
    val density = LocalDensity.current
    Box(
        Modifier
            .fillMaxWidth()
            .border(if (focused) 2.dp else 1.dp, if (focused) accent else Line)
            .padding(horizontal = 20.dp, vertical = 6.dp)
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(58.dp)
                .pointerInput(maxMinute) {
                    detectTapGestures { offset ->
                        val fraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onSelectMinute((fraction * (DAY_MINUTES - 1)).roundToInt().coerceIn(0, maxMinute))
                    }
                }
        ) {
            val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val available = ((maxMinute + 1).toFloat() / DAY_MINUTES).coerceIn(0f, 1f)
            val pick = (draftMinute.toFloat() / (DAY_MINUTES - 1)).coerceIn(0f, 1f)
            val playing = playingMinute?.let { (it.toFloat() / (DAY_MINUTES - 1)).coerceIn(0f, 1f) }

            Label("24h", Modifier.align(Alignment.TopEnd), size = 10, color = TextLow, mono = true)

            // The time flag over the pick line. It stops at the ends of the ruler.
            val flagWidth = 48.dp
            val flagPx = with(density) { flagWidth.toPx() }
            val flagX = (pick * widthPx - flagPx / 2f).coerceIn(0f, (widthPx - flagPx).coerceAtLeast(0f)).roundToInt()
            Label(
                "%02d:%02d".format(draftMinute / 60, draftMinute % 60),
                Modifier.offset { IntOffset(flagX, 0) }.width(flagWidth).background(accent).padding(vertical = 1.dp),
                size = 11, color = Color.Black, weight = FontWeight.SemiBold, align = TextAlign.Center, mono = true
            )

            // The band, the ticks and both lines in one draw call, not one box per tick.
            Box(
                Modifier.padding(top = 20.dp).fillMaxWidth().height(22.dp).drawBehind {
                    drawRect(TrackFill)
                    drawRect(accent.copy(alpha = 0.25f), size = Size(size.width * available, size.height))
                    val tick = 1.dp.toPx()
                    for (i in 0..48) {
                        // A tall tick on the hour, a short one on the half hour.
                        val h = size.height * if (i % 2 == 0) 0.5f else 0.25f
                        val x = (size.width - tick) * i / 48f
                        drawRect(TextLow, Offset(x, size.height - h), Size(tick, h))
                    }
                    if (playing != null) {
                        val w = 2.dp.toPx()
                        drawRect(TextHigh, Offset((size.width - w) * playing, 0f), Size(w, size.height))
                    }
                    val w = 3.dp.toPx()
                    drawRect(accent, Offset((size.width - w) * pick, 0f), Size(w, size.height))
                }
            )

            val labelWidth = 20.dp
            val labelPx = with(density) { labelWidth.toPx() }
            val labelY = with(density) { 44.dp.roundToPx() }
            for (hour in 0..24) {
                Label(
                    "%02d".format(hour),
                    Modifier.offset { IntOffset((widthPx * hour / 24f - labelPx / 2f).roundToInt(), labelY) }.width(labelWidth),
                    size = 10, color = TextLow, align = TextAlign.Center, mono = true, maxLines = 1
                )
            }
        }
    }
}
