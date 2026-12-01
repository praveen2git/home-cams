package com.home.cams.ui

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.media3.common.PlaybackException
import com.home.cams.onvif.OnvifClient
import com.home.cams.onvif.OnvifSoap
import com.home.cams.sources.Cam
import com.home.cams.sources.Quality
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDateTime

private const val PTZ_SPEED = 0.5f

/**
 * Cameras whose main stream this TV could not decode (a cheap TV stops at 1920x1080, many cameras send more).
 * They play the sub stream in full screen until the app restarts or the user changes the camera's resolution.
 */
private val smallOnly = mutableStateListOf<String>()

fun clearSmallOnly(camId: String) {
    smallOnly.remove(camId)
}

/** Pan, tilt and zoom speeds for a remote key in PTZ mode, or null for other keys. */
private fun ptzMove(keyCode: Int): Triple<Float, Float, Float>? = when (keyCode) {
    KeyEvent.KEYCODE_DPAD_LEFT -> Triple(-PTZ_SPEED, 0f, 0f)
    KeyEvent.KEYCODE_DPAD_RIGHT -> Triple(PTZ_SPEED, 0f, 0f)
    KeyEvent.KEYCODE_DPAD_UP -> Triple(0f, PTZ_SPEED, 0f)
    KeyEvent.KEYCODE_DPAD_DOWN -> Triple(0f, -PTZ_SPEED, 0f)
    // Many TV remotes have no channel keys, so fast-forward and rewind zoom too.
    KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> Triple(0f, 0f, PTZ_SPEED)
    KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_MEDIA_REWIND -> Triple(0f, 0f, -PTZ_SPEED)
    else -> null
}

/**
 * One camera on the main stream. The wall is not on screen now, so its players are already released.
 * Up/Down change camera. OK starts PTZ mode on a camera that can move: hold a key to move, let go to stop.
 */
@Composable
fun FullScreen(
    cams: List<Cam>,
    index: Int,
    onvif: OnvifClient,
    /** Seconds the bars stay up after the last key press. 0 keeps them up. */
    detailsSeconds: Int,
    onIndex: (Int) -> Unit,
    onPlayback: () -> Unit,
    onDetails: () -> Unit = {}
) {
    val cam = cams[index]
    var ptz by remember(cam.id) { mutableStateOf(false) }
    var status by remember(cam.id) { mutableStateOf<String?>(null) }
    val canPlayBack = remember(cam.id) { cam.playbackUri(LocalDateTime.now()) != null }
    val scope = rememberCoroutineScope()
    // One command at a time and in order, so a Stop can never overtake its move.
    val order = remember { Mutex() }
    fun send(body: String) {
        scope.launch {
            order.withLock {
                runCatching { onvif.ptz(cam.source, body) }
                    .onSuccess { status = null }
                    .onFailure { status = it.message }
            }
        }
    }
    val token = cam.source.ptzToken.orEmpty()
    // Counts key presses: any key brings the bars back, and they hide again after the set time.
    var keyCount by remember { mutableIntStateOf(0) }
    var detailsUp by remember { mutableStateOf(true) }
    LaunchedEffect(keyCount, cam.id, detailsSeconds) {
        detailsUp = true
        if (detailsSeconds > 0) {
            delay(detailsSeconds * 1000L)
            detailsUp = false
        }
    }

    BackHandler(enabled = ptz) {
        send(OnvifSoap.ptzStop(token))
        ptz = false
    }
    KeyBox(Modifier.background(Color.Black), onKey = { e ->
        val native = e.nativeKeyEvent
        val code = native.keyCode
        val down = native.action == KeyEvent.ACTION_DOWN
        if (down) keyCount++
        if (ptz) {
            val move = ptzMove(code) ?: return@KeyBox false
            if (!down) send(OnvifSoap.ptzStop(token))
            else if (native.repeatCount == 0) send(OnvifSoap.continuousMove(token, move.first, move.second, move.third))
            return@KeyBox true
        }
        if (!down) return@KeyBox false
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> onIndex(Math.floorMod(index + 1, cams.size))
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> onIndex(Math.floorMod(index - 1, cams.size))
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                if (cam.hasPtz) ptz = true else return@KeyBox false
            KeyEvent.KEYCODE_DPAD_LEFT -> if (canPlayBack) onPlayback() else return@KeyBox false
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_INFO -> onDetails()
            else -> return@KeyBox false
        }
        true
    }) {
        val small = cam.quality.sub(tile = false) || (cam.quality == Quality.AUTO && cam.id in smallOnly)
        val uri = cam.liveUri(sub = small)
        var info by remember(uri) { mutableStateOf(StreamCache.info[uri]) }
        var decoderFails by remember(cam.id, small) { mutableIntStateOf(0) }
        var camState by remember(uri) { mutableStateOf(CamState.CONNECTING) }
        Box(Modifier.fillMaxSize()) {
        CamPlayer(
            uri, tile = false, modifier = Modifier.fillMaxSize(),
            errorText = { e ->
                // Only fall back automatically when on Auto, and ignore the first transient decoder-busy error
                // while the wall player is still releasing its decoder.
                val unsupported = e.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ||
                    e.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
                if (cam.quality == Quality.AUTO && !small && e.errorCode / 1000 == 4 && (unsupported || ++decoderFails >= 2)) {
                    smallOnly += cam.id
                }
                cameraErrorText(e)
            },
            onInfo = { info = it },
            onState = { camState = it }
        )
        if (ptz) Box(Modifier.fillMaxSize().border(3.dp, Warn, RoundedCornerShape(4.dp)))
        // PTZ mode and errors always show, so hidden details never hide a problem or a mode the user is in.
        if (detailsUp || ptz || status != null) {
            Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(92.dp).topVideoScrim())
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(92.dp).bottomVideoScrim())
            // The bars lie on top of the video, so the picture is not shrunk.
            StatusBar(Modifier.align(Alignment.TopCenter), overVideo = true, fullClock = false) {
                Label("%02d".format(index + 1), size = 16, color = Accent, weight = FontWeight.SemiBold, mono = true, maxLines = 1)
                Label(cam.name, size = 16, color = TextHigh, weight = FontWeight.Medium, maxLines = 1)
                // Live only while there is a picture. A dead camera must never look live.
                when (camState) {
                    CamState.LIVE -> Badge("Live", BadgeKind.ACCENT, dot = true)
                    CamState.CONNECTING -> Badge("Connecting", BadgeKind.GREY)
                    CamState.FAILED -> Badge("No signal", BadgeKind.DANGER)
                }
                if (ptz) Badge("PTZ", BadgeKind.WARN)
                Label(
                    listOf(if (small) "Sub" else "Main", info?.summary().orEmpty()).filter { it.isNotEmpty() }.joinToString(" · "),
                    Modifier.weight(1f), size = 13, color = TextHigh, mono = true, maxLines = 1
                )
            }
            val keys = if (ptz) {
                listOf(KEY_ARROWS to "Move", "CH / RW FF" to "Zoom", "Back" to "Leave PTZ")
            } else {
                listOfNotNull(
                    KEY_UP_DOWN to "Camera",
                    ("OK" to "PTZ").takeIf { cam.hasPtz },
                    (KEY_LEFT to "Playback").takeIf { canPlayBack },
                    KEY_RIGHT to "Options",
                    "Back" to "Wall"
                )
            }
            val smallNote = "Small picture: the large one is too big for this TV"
                .takeIf { cam.quality == Quality.AUTO && cam.id in smallOnly }
            KeyBar(
                keys, Modifier.align(Alignment.BottomCenter), overVideo = true,
                message = status ?: smallNote, messageColor = if (status != null) Danger else Warn
            )
        }
        }
    }
}
