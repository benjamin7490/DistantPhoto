package com.distantphoto.app.wear.presentation

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.HdrOn
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RawOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import com.distantphoto.app.shared.CaptureEvent
import com.distantphoto.app.shared.CaptureMode
import com.distantphoto.app.shared.FlashMode
import com.distantphoto.app.shared.PhotoAspectRatio
import com.distantphoto.app.shared.PhotoSubMode
import com.distantphoto.app.shared.PreviewQuality
import com.distantphoto.app.shared.R as SharedR
import com.distantphoto.app.shared.RemoteCameraState
import com.distantphoto.app.shared.RemoteCommand
import com.distantphoto.app.shared.SlowMoSpeed
import com.distantphoto.app.shared.TimelapseSpeed
import com.distantphoto.app.shared.VideoFps
import com.distantphoto.app.shared.VideoQualityPreset
import com.distantphoto.app.shared.VideoStabilizationMode
import com.distantphoto.app.shared.VideoSubMode
import com.distantphoto.app.wear.data.PhoneLinkStatus
import com.distantphoto.app.wear.data.PreviewFrame
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

private enum class WatchOverlay { NONE, SETTINGS, MODE_PICKER, RES_PICKER, REVIEW_THUMB }

@Composable
fun WatchCameraScreen(
    linkStatus: PhoneLinkStatus,
    state: RemoteCameraState,
    previewFrameFlow: StateFlow<PreviewFrame?>,
    lastThumbnail: Bitmap?,
    captureEvents: SharedFlow<CaptureEvent>,
    rotaryZoomEvents: SharedFlow<Float>,
    onViewfinderRotaryActiveChanged: (Boolean) -> Unit,
    onOverlayVisibleChanged: (Boolean) -> Unit,
    onWakePhone: () -> Unit,
    onSendCommand: (RemoteCommand) -> Unit,
    onHapticTick: (Boolean) -> Unit,
    onRotarySoftTick: () -> Unit,
) {
    var overlay by remember { mutableStateOf(WatchOverlay.NONE) }
    var fillCircle by remember { mutableStateOf(true) }
    var showGrid by remember { mutableStateOf(false) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var focusPoint by remember { mutableStateOf<Triple<Float, Float, Boolean>?>(null) }
    var showShutterBlink by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var lastZoomTouchMs by remember { mutableLongStateOf(0L) }
    var showZoomArc by remember { mutableStateOf(false) }
    var lastRotaryEventMs by remember { mutableLongStateOf(0L) }
    var lastRotaryHapticMs by remember { mutableLongStateOf(0L) }
    var optimisticZoom by remember { mutableFloatStateOf(state.zoomRatio) }
    var pendingZoomToSend by remember { mutableFloatStateOf(-1f) }
    var lastSentZoom by remember { mutableFloatStateOf(-1f) }

    val latestMinZoom by rememberUpdatedState(state.minZoomRatio)
    val latestMaxZoom by rememberUpdatedState(state.maxZoomRatio)

    // Keep optimistic zoom in sync with phone whenever user isn't actively turning crown
    LaunchedEffect(state.zoomRatio) {
        if (System.currentTimeMillis() - lastZoomTouchMs > 380L) {
            optimisticZoom = state.zoomRatio
        }
    }

    // Coalesced 65ms zoom sender: eliminates Bluetooth/Wi-Fi queue backlog so phone camera zooms smoothly!
    LaunchedEffect(Unit) {
        while (true) {
            val target = pendingZoomToSend
            if (target > 0f && abs(target - lastSentZoom) > 0.015f) {
                lastSentZoom = target
                onSendCommand(RemoteCommand.SetZoom(target))
            }
            delay(65L)
        }
    }

    fun handleAdaptiveRotaryDelta(deltaPx: Float) {
        val now = System.currentTimeMillis()
        val dtMs = (now - lastRotaryEventMs).coerceIn(8L, 500L)
        lastRotaryEventMs = now

        val velocityBoost = when {
            dtMs < 30L && abs(deltaPx) >= 5f -> 1.45f
            dtMs < 65L -> 1.18f
            else -> 1.0f
        }
        val factor = exp((deltaPx * velocityBoost) * 0.0046).toFloat()
        val next = (optimisticZoom * factor).coerceIn(latestMinZoom, latestMaxZoom)
        optimisticZoom = next
        pendingZoomToSend = next
        lastZoomTouchMs = now

        if (now - lastRotaryHapticMs >= 220L) {
            lastRotaryHapticMs = now
            onRotarySoftTick()
        }
    }

    val focusRequester = remember { FocusRequester() }
    val caps = state.capabilities
    val isRoundScreen = LocalConfiguration.current.isScreenRound
    val hasLiveFeed = linkStatus.isReceivingStream || (state.cameraReady && previewFrameFlow.value != null)
    val viewfinderRotaryActive = hasLiveFeed && overlay == WatchOverlay.NONE

    val photoSavedLabel = stringResource(SharedR.string.toast_photo_saved)
    val videoSavedLabel = stringResource(SharedR.string.toast_video_saved)
    val errorLabel = stringResource(SharedR.string.toast_error)

    LaunchedEffect(overlay) {
        onOverlayVisibleChanged(overlay != WatchOverlay.NONE)
    }

    LaunchedEffect(viewfinderRotaryActive) {
        onViewfinderRotaryActiveChanged(viewfinderRotaryActive)
        if (viewfinderRotaryActive) {
            delay(60L)
            runCatching { focusRequester.requestFocus() }
        }
    }

    // Collect Activity-level rotary events (works on OnePlus Watch crown + Samsung physical & virtual bezel!)
    LaunchedEffect(rotaryZoomEvents) {
        rotaryZoomEvents.collect { deltaPx ->
            if (overlay == WatchOverlay.NONE) {
                handleAdaptiveRotaryDelta(deltaPx)
            }
        }
    }

    LaunchedEffect(state.countdownRemaining) {
        if (state.countdownRemaining > 0) onHapticTick(false)
    }

    LaunchedEffect(lastZoomTouchMs) {
        if (lastZoomTouchMs > 0L) {
            showZoomArc = true
            delay(1500L)
            showZoomArc = false
        }
    }

    LaunchedEffect(captureEvents) {
        captureEvents.collect { event ->
            when (event.kind) {
                CaptureEvent.Kind.PHOTO_SAVED -> {
                    onHapticTick(true)
                    showShutterBlink = true
                    statusBanner = event.message.ifBlank { photoSavedLabel }
                    delay(110L)
                    showShutterBlink = false
                    delay(1400L)
                    statusBanner = null
                }
                CaptureEvent.Kind.VIDEO_STARTED -> onHapticTick(true)
                CaptureEvent.Kind.VIDEO_SAVED -> {
                    onHapticTick(true)
                    statusBanner = event.message.ifBlank { videoSavedLabel }
                    delay(1700L)
                    statusBanner = null
                }
                CaptureEvent.Kind.ERROR -> {
                    onHapticTick(true)
                    statusBanner = event.message.ifBlank { errorLabel }
                    delay(1800L)
                    statusBanner = null
                }
                CaptureEvent.Kind.FOCUS_TRIGGERED -> Unit
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WatchPureBlack)
    ) {
        if (!hasLiveFeed) {
            WatchWaitingScreen(
                linkStatus = linkStatus,
                onWakePhone = {
                    onHapticTick(false)
                    onWakePhone()
                },
            )
        } else {
            // Live Viewfinder (Crown/Bezel zoom + Swipe zoom fallback + Tap focus + Double-tap flip + Long-press AE/AF lock!)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { viewSize = it }
                    .onRotaryScrollEvent { rotary ->
                        if (overlay == WatchOverlay.NONE) {
                            handleAdaptiveRotaryDelta(rotary.verticalScrollPixels)
                            true
                        } else false
                    }
                    .focusRequester(focusRequester)
                    .focusable()
                    // Vertical drag zoom fallback for Wear OS watches without a rotating crown!
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onVerticalDrag = { _, dragAmount ->
                                val factor = exp(-dragAmount * 0.0055).toFloat()
                                val next = (optimisticZoom * factor).coerceIn(latestMinZoom, latestMaxZoom)
                                optimisticZoom = next
                                pendingZoomToSend = next
                                lastZoomTouchMs = System.currentTimeMillis()
                            }
                        )
                    }
                    .pointerInput(caps.hasFrontCamera, state.isRecording) {
                        detectTapGestures(
                            onTap = { offset ->
                                if (viewSize.width > 0 && viewSize.height > 0) {
                                    val nx = (offset.x / viewSize.width).coerceIn(0.05f, 0.95f)
                                    val ny = (offset.y / viewSize.height).coerceIn(0.05f, 0.95f)
                                    focusPoint = Triple(nx, ny, false)
                                    onHapticTick(false)
                                    onSendCommand(RemoteCommand.TapToFocus(nx, ny))
                                }
                            },
                            onDoubleTap = {
                                if (!state.isRecording && caps.hasFrontCamera) {
                                    onHapticTick(true)
                                    onSendCommand(RemoteCommand.ToggleLens)
                                }
                            },
                            onLongPress = {
                                if (!state.isRecording && !state.isIntervalRunning) {
                                    onHapticTick(true)
                                    overlay = WatchOverlay.MODE_PICKER
                                }
                            }
                        )
                    }
            ) {
                LivePreviewLayer(
                    previewFrameFlow = previewFrameFlow,
                    fillCircle = fillCircle,
                    rotationDegrees = -state.previewRotationDeg.toFloat(),
                )

                if (showGrid) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val c = Color.White.copy(alpha = 0.28f)
                        val sw = 0.8.dp.toPx()
                        drawLine(c, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), sw)
                        drawLine(c, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), sw)
                        drawLine(c, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), sw)
                        drawLine(c, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), sw)
                    }
                }

                // Focus / AE-AF Lock Reticle
                focusPoint?.let { (nx, ny, locked) ->
                    LaunchedEffect(nx, ny, locked) {
                        if (!locked) {
                            delay(1100L)
                            focusPoint = null
                        }
                    }
                    val density = LocalDensity.current
                    val ringPx = with(density) { 40.dp.toPx() }
                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (nx * viewSize.width - ringPx / 2f).roundToInt(),
                                    (ny * viewSize.height - ringPx / 2f).roundToInt(),
                                )
                            }
                            .size(40.dp)
                            .border(1.8.dp, if (locked) WatchAmber else Color.White, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (locked) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = WatchAmber, modifier = Modifier.size(13.dp))
                        }
                    }
                }

                // Top & bottom subtle gradient vignettes
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f))))
                )

                // Bezel Zoom Arc Indicator (logarithmic progress for natural crown feel!)
                AnimatedVisibility(
                    visible = showZoomArc,
                    enter = fadeIn(tween(120)),
                    exit = fadeOut(tween(300)),
                ) {
                    val logMin = ln(state.minZoomRatio.coerceAtLeast(0.4f).toDouble())
                    val logMax = ln(state.maxZoomRatio.coerceAtLeast(1.1f).toDouble())
                    val progress = if (logMax > logMin) {
                        ((ln(optimisticZoom.coerceAtLeast(0.4f).toDouble()) - logMin) / (logMax - logMin)).toFloat().coerceIn(0f, 1f)
                    } else 0f

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val inset = 6.dp.toPx()
                        val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                        val topLeft = Offset(inset, inset)
                        drawArc(
                            color = Color.White.copy(alpha = 0.22f),
                            startAngle = -35f,
                            sweepAngle = 70f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                        )
                        drawArc(
                            color = WatchAccent,
                            startAngle = 35f - (70f * progress),
                            sweepAngle = (70f * progress).coerceAtLeast(2f),
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                }

                // Top Status Capsule (adapts top inset for both round & square Wear OS screens!)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = if (isRoundScreen) 10.dp else 6.dp),
                ) {
                    when {
                        state.isRecording -> {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (state.isVideoPaused) WatchAmber else WatchRed.copy(alpha = 0.92f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (state.isVideoPaused) WatchPureBlack else Color.White)
                                )
                                Text(
                                    text = formatWatchDuration(state.recordingDurationSec),
                                    color = if (state.isVideoPaused) WatchPureBlack else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        state.isBurstHolding -> {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(WatchAmber)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = "${stringResource(SharedR.string.burst_label)} ×${state.burstHoldCount}",
                                    color = WatchPureBlack,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        else -> {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(WatchGlass)
                                    .clickable {
                                        val presets = caps.zoomStops.ifEmpty { listOf(1.0f, 2.0f) }
                                        val next = presets.firstOrNull { it > optimisticZoom + 0.15f } ?: presets.first()
                                        onHapticTick(false)
                                        optimisticZoom = next
                                        pendingZoomToSend = next
                                        lastSentZoom = next
                                        onSendCommand(RemoteCommand.SetZoom(next))
                                        lastZoomTouchMs = System.currentTimeMillis()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (linkStatus.isReceivingStream) WatchGreen else WatchAmber)
                                )
                                Text(
                                    text = formatWatchZoom(optimisticZoom),
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                val modeTag = if (state.mode == CaptureMode.PHOTO) {
                                    when {
                                        state.isIntervalRunning -> "· ×${state.intervalCapturedCount}"
                                        state.photoSubMode != PhotoSubMode.STANDARD -> "· ${watchPhotoSubLabel(state.photoSubMode)}"
                                        state.selectedResolutionId == "ULTRA_HIGH_RES" -> "· ${state.maxMpLabel}"
                                        else -> ""
                                    }
                                } else {
                                    when (state.videoSubMode) {
                                        VideoSubMode.STANDARD -> "· ${state.videoQuality.label} ${state.videoFps.fps}"
                                        VideoSubMode.SLOW_MOTION -> "· ${state.slowMoSpeed.factorLabel}"
                                        VideoSubMode.TIMELAPSE -> "· ${state.timelapseSpeed.label}"
                                    }
                                }
                                if (modeTag.isNotEmpty()) {
                                    Text(
                                        text = modeTag,
                                        color = if (state.mode == CaptureMode.VIDEO) WatchAmber else WatchAccent,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }

                // Left Edge Quick Micro-Controls: Flash (if supported) & Timer
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 7.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (caps.hasFlash) {
                        WatchMicroButton(
                            onClick = {
                                onHapticTick(false)
                                onSendCommand(RemoteCommand.CycleFlash)
                            },
                            highlighted = state.flashMode != FlashMode.OFF,
                        ) {
                            val icon = when (state.flashMode) {
                                FlashMode.OFF -> Icons.Rounded.FlashOff
                                FlashMode.AUTO -> Icons.Rounded.FlashAuto
                                FlashMode.ON -> Icons.Rounded.FlashOn
                                FlashMode.TORCH -> Icons.Rounded.FlashlightOn
                            }
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (state.flashMode == FlashMode.OFF) Color.White.copy(alpha = 0.85f) else WatchAmber,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    WatchMicroButton(
                        onClick = {
                            onHapticTick(false)
                            val next = when (state.timerSeconds) { 0 -> 3; 3 -> 5; 5 -> 10; else -> 0 }
                            onSendCommand(RemoteCommand.SetTimer(next))
                        },
                        highlighted = state.timerSeconds > 0,
                    ) {
                        if (state.timerSeconds > 0) {
                            Text("${state.timerSeconds}s", color = WatchAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Rounded.Timer, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
                        }
                    }

                    // Always-visible Full-Frame / Fill-Circle framing toggle (never hidden by gallery thumb!)
                    WatchMicroButton(
                        onClick = {
                            onHapticTick(false)
                            fillCircle = !fillCircle
                        },
                        highlighted = !fillCircle,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CropFree,
                            contentDescription = null,
                            tint = if (!fillCircle) WatchAccent else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }

                // Right Edge Quick Micro-Controls: Settings & Last Capture Thumbnail
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 7.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WatchMicroButton(
                        onClick = {
                            onHapticTick(false)
                            overlay = WatchOverlay.SETTINGS
                        },
                        highlighted = false,
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }

                    if (lastThumbnail != null) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                                .clickable {
                                    onHapticTick(false)
                                    overlay = WatchOverlay.REVIEW_THUMB
                                },
                        ) {
                            Image(
                                bitmap = lastThumbnail.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }

                // Bottom Ergonomic Controls: adapts bottom inset for round vs square Wear OS watches!
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            bottom = if (isRoundScreen) 12.dp else 8.dp,
                            start = if (isRoundScreen) 24.dp else 14.dp,
                            end = if (isRoundScreen) 24.dp else 14.dp,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.isRecording && state.videoSubMode == VideoSubMode.STANDARD) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(WatchGlass)
                                .border(1.dp, WatchAmber.copy(alpha = 0.5f), CircleShape)
                                .clickable {
                                    onHapticTick(false)
                                    onSendCommand(RemoteCommand.ToggleVideoPause)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (state.isVideoPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = null,
                                tint = if (state.isVideoPaused) WatchAmber else Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(WatchGlass)
                                .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                .pointerInput(state.mode, state.isRecording) {
                                    detectTapGestures(
                                        onTap = {
                                            if (!state.isRecording) {
                                                onHapticTick(false)
                                                val next = if (state.mode == CaptureMode.PHOTO) CaptureMode.VIDEO else CaptureMode.PHOTO
                                                onSendCommand(RemoteCommand.SetMode(next))
                                            }
                                        },
                                        onLongPress = {
                                            if (!state.isRecording) {
                                                onHapticTick(true)
                                                overlay = WatchOverlay.MODE_PICKER
                                            }
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (state.mode == CaptureMode.PHOTO) Icons.Rounded.Videocam else Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                tint = if (state.isRecording) Color.White.copy(alpha = 0.3f) else Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    WatchShutterButton(
                        state = state,
                        onTap = {
                            onHapticTick(true)
                            onSendCommand(RemoteCommand.Shutter)
                        },
                        onStartBurstHold = {
                            onHapticTick(true)
                            onSendCommand(RemoteCommand.StartBurstHold)
                        },
                        onStopBurstHold = {
                            onSendCommand(RemoteCommand.StopBurstHold)
                        },
                    )

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(WatchGlass)
                            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                            .clickable(enabled = !state.isRecording && caps.hasFrontCamera) {
                                onHapticTick(false)
                                onSendCommand(RemoteCommand.ToggleLens)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cameraswitch,
                            contentDescription = null,
                            tint = if (state.isRecording || !caps.hasFrontCamera) Color.White.copy(alpha = 0.3f) else Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Shutter capture blink
                AnimatedVisibility(
                    visible = showShutterBlink,
                    enter = fadeIn(tween(30)),
                    exit = fadeOut(tween(115)),
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.45f)))
                }

                // Confirmation toast pill
                AnimatedVisibility(
                    visible = statusBanner != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.Center).padding(bottom = 26.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.82f))
                            .border(1.dp, WatchGreen.copy(alpha = 0.55f), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(statusBanner.orEmpty(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }

                // Countdown Overlay
                if (state.countdownRemaining > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.58f))
                            .clickable {
                                onHapticTick(false)
                                onSendCommand(RemoteCommand.CancelCountdown)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        val frac = if (state.timerSeconds > 0) state.countdownRemaining.toFloat() / state.timerSeconds.toFloat() else 1f
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val pad = 8.dp.toPx()
                            drawArc(
                                color = WatchAmber,
                                startAngle = -90f,
                                sweepAngle = 360f * frac,
                                useCenter = false,
                                topLeft = Offset(pad, pad),
                                size = Size(size.width - pad * 2, size.height - pad * 2),
                                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(state.countdownRemaining.toString(), color = Color.White, fontSize = 56.sp, fontWeight = FontWeight.Bold)
                            Text(stringResource(SharedR.string.watch_tap_cancel), color = Color.White.copy(alpha = 0.72f), fontSize = 10.sp)
                        }
                    }
                }
            }
        }

        // Hardware-Aware Settings Overlay (smooth spring transition + paused background stream!)
        AnimatedVisibility(
            visible = overlay == WatchOverlay.SETTINGS,
            enter = fadeIn(tween(130)) + scaleIn(initialScale = 0.92f),
            exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.94f),
        ) {
            WatchSettingsOverlay(
                state = state,
                fillCircle = fillCircle,
                showGrid = showGrid,
                onToggleFill = { onHapticTick(false); fillCircle = !fillCircle },
                onToggleGrid = { onHapticTick(false); showGrid = !showGrid },
                onCyclePhotoSubMode = {
                    onHapticTick(false)
                    overlay = WatchOverlay.MODE_PICKER
                },
                onCycleVideoSubMode = {
                    onHapticTick(false)
                    overlay = WatchOverlay.MODE_PICKER
                },
                onCyclePhotoResolution = {
                    onHapticTick(false)
                    if (caps.photoResolutions.size > 1) {
                        overlay = WatchOverlay.RES_PICKER
                    } else {
                        onSendCommand(RemoteCommand.SetHighResMode(!state.highResMode))
                    }
                },
                onToggleRaw = {
                    onHapticTick(false)
                    onSendCommand(RemoteCommand.SetRawDng(!state.rawDngEnabled))
                },
                onCycleAspectRatio = {
                    onHapticTick(false)
                    val list = PhotoAspectRatio.entries
                    onSendCommand(RemoteCommand.SetAspectRatio(list[(list.indexOf(state.photoAspectRatio) + 1) % list.size]))
                },
                onToggleVideoQuality = {
                    onHapticTick(false)
                    val list = caps.supportedVideoQualities
                    if (list.size > 1) {
                        onSendCommand(RemoteCommand.SetVideoQuality(list[(list.indexOf(state.videoQuality) + 1) % list.size]))
                    }
                },
                onToggleVideoFps = {
                    onHapticTick(false)
                    val list = caps.supportedVideoFps
                    if (list.size > 1) {
                        onSendCommand(RemoteCommand.SetVideoFps(list[(list.indexOf(state.videoFps) + 1) % list.size]))
                    }
                },
                onCycleVideoStabilization = {
                    onHapticTick(false)
                    val list = buildList {
                        add(VideoStabilizationMode.OFF)
                        if (caps.supportsVideoStab) add(VideoStabilizationMode.STANDARD)
                        if (caps.supportsPreviewStab) add(VideoStabilizationMode.ULTRA)
                    }
                    if (list.size > 1) {
                        onSendCommand(RemoteCommand.SetVideoStabilization(list[(list.indexOf(state.videoStabilization) + 1) % list.size]))
                    }
                },
                onToggleSlowMoSpeed = {
                    onHapticTick(false)
                    val list = caps.supportedSlowMoSpeeds
                    if (list.size > 1) {
                        onSendCommand(RemoteCommand.SetSlowMoSpeed(list[(list.indexOf(state.slowMoSpeed) + 1) % list.size]))
                    }
                },
                onCycleTimelapseSpeed = {
                    onHapticTick(false)
                    val list = TimelapseSpeed.entries
                    onSendCommand(RemoteCommand.SetTimelapseSpeed(list[(list.indexOf(state.timelapseSpeed) + 1) % list.size]))
                },
                onToggleAudio = {
                    onHapticTick(false)
                    onSendCommand(RemoteCommand.SetRecordAudio(!state.recordAudio))
                },
                onCyclePreviewQuality = {
                    onHapticTick(false)
                    val list = PreviewQuality.entries
                    onSendCommand(RemoteCommand.SetPreviewQuality(list[(list.indexOf(state.previewQuality) + 1) % list.size]))
                },
                onToggleStealthDim = {
                    onHapticTick(false)
                    onSendCommand(RemoteCommand.SetStealthDim(!state.stealthDimScreen))
                },
                onReconnect = {
                    onHapticTick(false)
                    onWakePhone()
                    overlay = WatchOverlay.NONE
                },
                onClose = {
                    onHapticTick(false)
                    overlay = WatchOverlay.NONE
                },
            )
        }

        // Animated Visual Mode Picker (triggered by long-pressing the viewfinder or mode button!)
        AnimatedVisibility(
            visible = overlay == WatchOverlay.MODE_PICKER,
            enter = fadeIn(tween(170)) + scaleIn(
                initialScale = 0.86f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
            ),
            exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.90f),
        ) {
            WatchModePickerOverlay(
                state = state,
                onSelectCaptureMode = { mode ->
                    onHapticTick(false)
                    onSendCommand(RemoteCommand.SetMode(mode))
                },
                onSelectPhotoSubMode = { sub ->
                    onHapticTick(true)
                    onSendCommand(RemoteCommand.SetPhotoSubMode(sub))
                    overlay = WatchOverlay.NONE
                },
                onSelectVideoSubMode = { sub ->
                    onHapticTick(true)
                    onSendCommand(RemoteCommand.SetVideoSubMode(sub))
                    overlay = WatchOverlay.NONE
                },
                onClose = {
                    onHapticTick(false)
                    overlay = WatchOverlay.NONE
                },
            )
        }

        // Animated Direct Photo Resolution Picker (50 MP / 13 MP / 8 MP / 5 MP / 3 MP in 1 tap!)
        AnimatedVisibility(
            visible = overlay == WatchOverlay.RES_PICKER,
            enter = fadeIn(tween(150)) + scaleIn(
                initialScale = 0.88f,
                animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
            ),
            exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.92f),
        ) {
            WatchResolutionPickerOverlay(
                state = state,
                onSelectResolution = { resId ->
                    onHapticTick(true)
                    onSendCommand(RemoteCommand.SetPhotoResolution(resId))
                    overlay = WatchOverlay.SETTINGS
                },
                onClose = {
                    onHapticTick(false)
                    overlay = WatchOverlay.SETTINGS
                },
            )
        }

        // Last Photo Review Overlay
        if (overlay == WatchOverlay.REVIEW_THUMB && lastThumbnail != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(WatchPureBlack)
                    .clickable { overlay = WatchOverlay.NONE },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = lastThumbnail.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp)
                        .clip(CircleShape)
                        .background(WatchGlass)
                        .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                        .clickable { overlay = WatchOverlay.NONE }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Text(stringResource(SharedR.string.close), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchWaitingScreen(
    linkStatus: PhoneLinkStatus,
    onWakePhone: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "radar")
    val pulse by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pulse",
    )
    val phoneName = linkStatus.phoneName.ifBlank { stringResource(SharedR.string.phone_default_name) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WatchPureBlack)
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size((50f * pulse).dp)
                    .clip(CircleShape)
                    .background(WatchAccent.copy(alpha = 0.16f))
                    .border(1.5.dp, WatchAccent.copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = WatchAccent, modifier = Modifier.size(24.dp))
            }

            Text(stringResource(SharedR.string.app_name), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)

            Text(
                text = when {
                    linkStatus.isConnecting -> stringResource(SharedR.string.watch_connecting, phoneName)
                    linkStatus.phoneConnected -> stringResource(SharedR.string.watch_open_phone_hint, phoneName)
                    else -> stringResource(SharedR.string.watch_waiting_phone)
                },
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                lineHeight = 14.sp,
            )

            if (!linkStatus.isConnecting) {
                Button(
                    onClick = onWakePhone,
                    colors = ButtonDefaults.buttonColors(containerColor = WatchAccent, contentColor = WatchOnAccent),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Text(stringResource(SharedR.string.watch_open_camera_btn), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun WatchSettingsOverlay(
    state: RemoteCameraState,
    fillCircle: Boolean,
    showGrid: Boolean,
    onToggleFill: () -> Unit,
    onToggleGrid: () -> Unit,
    onCyclePhotoSubMode: () -> Unit,
    onCycleVideoSubMode: () -> Unit,
    onCyclePhotoResolution: () -> Unit,
    onToggleRaw: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onToggleVideoQuality: () -> Unit,
    onToggleVideoFps: () -> Unit,
    onCycleVideoStabilization: () -> Unit,
    onToggleSlowMoSpeed: () -> Unit,
    onCycleTimelapseSpeed: () -> Unit,
    onToggleAudio: () -> Unit,
    onCyclePreviewQuality: () -> Unit,
    onToggleStealthDim: () -> Unit,
    onReconnect: () -> Unit,
    onClose: () -> Unit,
) {
    val caps = state.capabilities
    val scrollState = rememberScrollState()
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WatchPureBlack.copy(alpha = 0.96f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .focusable()
                .verticalScroll(scrollState)
                .padding(horizontal = 18.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(SharedR.string.watch_settings_title), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)

            WatchSettingTile(
                icon = Icons.Rounded.CropFree,
                title = stringResource(SharedR.string.watch_preview_crop),
                value = if (fillCircle) stringResource(SharedR.string.watch_preview_fill) else stringResource(SharedR.string.watch_preview_fit),
                onClick = onToggleFill,
            )

            if (state.mode == CaptureMode.PHOTO) {
                WatchSettingTile(
                    icon = Icons.Rounded.AutoAwesome,
                    title = stringResource(SharedR.string.watch_photo_mode),
                    value = watchPhotoSubLabel(state.photoSubMode),
                    accentValue = state.photoSubMode != PhotoSubMode.STANDARD,
                    onClick = onCyclePhotoSubMode,
                )
                val activeRes = caps.photoResolutions.firstOrNull { it.id == state.selectedResolutionId }
                WatchSettingTile(
                    icon = Icons.Rounded.HighQuality,
                    title = stringResource(SharedR.string.settings_photo_resolution),
                    value = activeRes?.mpLabel ?: state.maxMpLabel,
                    accentValue = activeRes?.isUltraHighRes == true,
                    onClick = onCyclePhotoResolution,
                )
                if (caps.supportsRawDng) {
                    WatchSettingTile(
                        icon = Icons.Rounded.RawOn,
                        title = stringResource(SharedR.string.raw_dng),
                        value = if (state.rawDngEnabled) stringResource(SharedR.string.on) else stringResource(SharedR.string.off),
                        accentValue = state.rawDngEnabled,
                        onClick = onToggleRaw,
                    )
                }
                WatchSettingTile(
                    icon = Icons.Rounded.AspectRatio,
                    title = stringResource(SharedR.string.settings_photo_format),
                    value = state.photoAspectRatio.label,
                    onClick = onCycleAspectRatio,
                )
            } else {
                WatchSettingTile(
                    icon = Icons.Rounded.Videocam,
                    title = stringResource(SharedR.string.watch_video_mode),
                    value = watchVideoSubLabel(state.videoSubMode),
                    accentValue = state.videoSubMode != VideoSubMode.STANDARD,
                    onClick = onCycleVideoSubMode,
                )
                if (state.videoSubMode == VideoSubMode.SLOW_MOTION && caps.supportedSlowMoSpeeds.size > 1) {
                    WatchSettingTile(
                        icon = Icons.Rounded.SlowMotionVideo,
                        title = stringResource(SharedR.string.watch_slowmo_speed),
                        value = "${state.slowMoSpeed.label} (${state.slowMoSpeed.factorLabel})",
                        accentValue = true,
                        onClick = onToggleSlowMoSpeed,
                    )
                } else if (state.videoSubMode == VideoSubMode.TIMELAPSE) {
                    WatchSettingTile(
                        icon = Icons.Rounded.FastForward,
                        title = stringResource(SharedR.string.watch_timelapse_speed),
                        value = state.timelapseSpeed.label,
                        accentValue = true,
                        onClick = onCycleTimelapseSpeed,
                    )
                }
                if (caps.supportedVideoQualities.size > 1) {
                    WatchSettingTile(
                        icon = Icons.Rounded.HighQuality,
                        title = stringResource(SharedR.string.settings_video_resolution),
                        value = state.videoQuality.label,
                        accentValue = state.videoQuality == VideoQualityPreset.UHD,
                        onClick = onToggleVideoQuality,
                    )
                }
                if (state.videoSubMode == VideoSubMode.STANDARD) {
                    if (caps.supportedVideoFps.size > 1) {
                        WatchSettingTile(
                            icon = Icons.Rounded.Speed,
                            title = stringResource(SharedR.string.settings_video_fps),
                            value = state.videoFps.label,
                            accentValue = state.videoFps == VideoFps.FPS_60,
                            onClick = onToggleVideoFps,
                        )
                    }
                    if (caps.supportsVideoStab) {
                        WatchSettingTile(
                            icon = Icons.Rounded.Vibration,
                            title = stringResource(SharedR.string.settings_video_stab),
                            value = when (state.videoStabilization) {
                                VideoStabilizationMode.OFF -> stringResource(SharedR.string.stab_label_off)
                                VideoStabilizationMode.STANDARD -> stringResource(SharedR.string.stab_label_standard)
                                VideoStabilizationMode.ULTRA -> stringResource(SharedR.string.stab_label_ultra)
                            },
                            accentValue = state.videoStabilization != VideoStabilizationMode.OFF,
                            onClick = onCycleVideoStabilization,
                        )
                    }
                    WatchSettingTile(
                        icon = if (state.recordAudio) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                        title = stringResource(SharedR.string.settings_audio),
                        value = if (state.recordAudio) stringResource(SharedR.string.sound_on) else stringResource(SharedR.string.sound_muted),
                        accentValue = state.recordAudio,
                        onClick = onToggleAudio,
                    )
                }
            }

            WatchSettingTile(
                icon = Icons.Rounded.GridOn,
                title = stringResource(SharedR.string.settings_grid),
                value = if (showGrid) stringResource(SharedR.string.on) else stringResource(SharedR.string.off),
                accentValue = showGrid,
                onClick = onToggleGrid,
            )

            WatchSettingTile(
                icon = Icons.Rounded.Speed,
                title = stringResource(SharedR.string.settings_watch_stream),
                value = when (state.previewQuality) {
                    PreviewQuality.ECO -> stringResource(SharedR.string.preview_eco)
                    PreviewQuality.BALANCED -> stringResource(SharedR.string.preview_balanced)
                    PreviewQuality.SHARP -> stringResource(SharedR.string.preview_sharp)
                },
                onClick = onCyclePreviewQuality,
            )

            WatchSettingTile(
                icon = Icons.Rounded.Bedtime,
                title = stringResource(SharedR.string.watch_phone_screen),
                value = if (state.stealthDimScreen) stringResource(SharedR.string.watch_phone_screen_dim) else stringResource(SharedR.string.watch_phone_screen_on),
                accentValue = state.stealthDimScreen,
                onClick = onToggleStealthDim,
            )

            WatchSettingTile(
                icon = Icons.Rounded.Refresh,
                title = stringResource(SharedR.string.watch_reconnect),
                value = stringResource(SharedR.string.watch_reconnect_sub),
                onClick = onReconnect,
            )

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = onClose,
                colors = ButtonDefaults.buttonColors(containerColor = WatchAccent, contentColor = WatchOnAccent),
                modifier = Modifier.fillMaxWidth(0.72f).height(36.dp),
            ) {
                Text(stringResource(SharedR.string.back), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun WatchSettingTile(
    icon: ImageVector,
    title: String,
    value: String,
    accentValue: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(WatchSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (accentValue) WatchAccent else Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, color = if (accentValue) WatchAccent else Color.White.copy(alpha = 0.58f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun WatchMicroButton(
    onClick: () -> Unit,
    highlighted: Boolean,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(if (highlighted) WatchAmber.copy(alpha = 0.24f) else WatchGlass)
            .border(1.dp, if (highlighted) WatchAmber.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.16f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun WatchShutterButton(
    state: RemoteCameraState,
    onTap: () -> Unit,
    onStartBurstHold: () -> Unit,
    onStopBurstHold: () -> Unit,
) {
    val latestCanBurst by rememberUpdatedState(state.mode == CaptureMode.PHOTO && !state.isIntervalRunning)
    val isStoppable = state.isRecording || state.isIntervalRunning
    val innerCorner by animateDpAsState(if (isStoppable) 6.dp else 22.dp, tween(180), label = "wCorner")
    val innerSize by animateDpAsState(
        targetValue = when {
            isStoppable -> 22.dp
            state.isCapturingPhoto -> 36.dp
            else -> 42.dp
        },
        animationSpec = tween(140),
        label = "wSize",
    )
    val innerColor = when {
        state.mode == CaptureMode.VIDEO -> WatchRed
        state.isBurstHolding -> WatchAmber
        else -> Color.White
    }

    Box(
        modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(WatchGlass)
            .border(3.dp, if (state.isBurstHolding) WatchAmber else Color.White, CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    val upEarly = withTimeoutOrNull(420L) { waitForUpOrCancellation() }
                    if (upEarly != null) {
                        onTap()
                    } else if (latestCanBurst) {
                        onStartBurstHold()
                        waitForUpOrCancellation()
                        onStopBurstHold()
                    } else {
                        onTap()
                        waitForUpOrCancellation()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(innerSize)
                .clip(RoundedCornerShape(innerCorner))
                .background(innerColor),
            contentAlignment = Alignment.Center,
        ) {
            if (state.isBurstHolding) {
                Text("×${state.burstHoldCount}", color = WatchPureBlack, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun LivePreviewLayer(
    previewFrameFlow: StateFlow<PreviewFrame?>,
    fillCircle: Boolean,
    rotationDegrees: Float,
) {
    val frame by previewFrameFlow.collectAsStateWithLifecycle()
    val animatedRot by animateFloatAsState(
        targetValue = rotationDegrees,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "watchPreviewRot",
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        val current = frame ?: return@Canvas
        @Suppress("UNUSED_VARIABLE")
        val tick = current.frameId
        val img = current.imageBitmap
        val srcW = img.width.toFloat()
        val srcH = img.height.toFloat()
        if (srcW <= 0f || srcH <= 0f) return@Canvas

        // Account for 90/-90 deg rotation when computing Fit vs Fill scale so image is NEVER stretched!
        val isQuarterTurn = abs(rotationDegrees) > 45f && abs(rotationDegrees) < 135f
        val visW = if (isQuarterTurn) srcH else srcW
        val visH = if (isQuarterTurn) srcW else srcH
        val scale = if (fillCircle) {
            maxOf(size.width / visW, size.height / visH)
        } else {
            minOf(size.width / visW, size.height / visH)
        }
        val dstW = (srcW * scale).roundToInt()
        val dstH = (srcH * scale).roundToInt()
        val dstX = ((size.width - dstW) / 2f).roundToInt()
        val dstY = ((size.height - dstH) / 2f).roundToInt()

        rotate(degrees = animatedRot, pivot = Offset(size.width / 2f, size.height / 2f)) {
            drawImage(
                image = img,
                dstOffset = IntOffset(dstX, dstY),
                dstSize = IntSize(dstW, dstH),
                filterQuality = FilterQuality.Low,
            )
        }
    }
}

@Composable
private fun watchPhotoSubLabel(sub: PhotoSubMode): String = when (sub) {
    PhotoSubMode.NIGHT -> stringResource(SharedR.string.submode_night)
    PhotoSubMode.PORTRAIT -> stringResource(SharedR.string.submode_portrait)
    PhotoSubMode.STANDARD -> stringResource(SharedR.string.submode_standard_photo)
    PhotoSubMode.MACRO -> stringResource(SharedR.string.submode_macro)
    PhotoSubMode.HDR -> stringResource(SharedR.string.submode_hdr)
    PhotoSubMode.PRO -> stringResource(SharedR.string.submode_pro)
    PhotoSubMode.INTERVAL -> stringResource(SharedR.string.submode_interval)
}

@Composable
private fun watchVideoSubLabel(sub: VideoSubMode): String = when (sub) {
    VideoSubMode.SLOW_MOTION -> stringResource(SharedR.string.submode_slowmo)
    VideoSubMode.STANDARD -> stringResource(SharedR.string.submode_standard_video)
    VideoSubMode.TIMELAPSE -> stringResource(SharedR.string.submode_timelapse)
}

private fun formatWatchZoom(z: Float): String {
    return if (abs(z - z.roundToInt()) < 0.05f && z >= 1f) {
        "${z.roundToInt()}×"
    } else {
        String.format(Locale.US, "%.1f×", z)
    }
}

private fun formatWatchDuration(totalSeconds: Long): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d", m, s)
}

@Composable
private fun WatchModePickerOverlay(
    state: RemoteCameraState,
    onSelectCaptureMode: (CaptureMode) -> Unit,
    onSelectPhotoSubMode: (PhotoSubMode) -> Unit,
    onSelectVideoSubMode: (VideoSubMode) -> Unit,
    onClose: () -> Unit,
) {
    val caps = state.capabilities
    val photoModes = remember(caps.supportsManualPro) {
        PhotoSubMode.entries.filter { it != PhotoSubMode.PRO || caps.supportsManualPro }
    }
    val videoModes = remember(caps.supportedSlowMoSpeeds) {
        VideoSubMode.entries.filter { it != VideoSubMode.SLOW_MOTION || caps.supportedSlowMoSpeeds.isNotEmpty() }
    }

    val isRound = LocalConfiguration.current.isScreenRound
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.88f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = if (isRound) 18.dp else 10.dp,
                    vertical = if (isRound) 22.dp else 10.dp,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Top Photo / Video quick toggle pill
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFF1E222B))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                CaptureMode.entries.forEach { mode ->
                    val active = state.mode == mode
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) WatchAccent else Color.Transparent)
                            .clickable { onSelectCaptureMode(mode) }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = if (mode == CaptureMode.PHOTO) {
                                stringResource(SharedR.string.mode_photo)
                            } else {
                                stringResource(SharedR.string.mode_video)
                            },
                            color = if (active) WatchPureBlack else Color.White.copy(alpha = 0.78f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            if (state.mode == CaptureMode.PHOTO) {
                // 2-column visual grid of photo modes — 1 tap to select!
                photoModes.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        pair.forEach { sub ->
                            val selected = state.photoSubMode == sub
                            val icon = when (sub) {
                                PhotoSubMode.NIGHT -> Icons.Rounded.NightlightRound
                                PhotoSubMode.PORTRAIT -> Icons.Rounded.Person
                                PhotoSubMode.STANDARD -> Icons.Rounded.CameraAlt
                                PhotoSubMode.MACRO -> Icons.Rounded.LocalFlorist
                                PhotoSubMode.HDR -> Icons.Rounded.HdrOn
                                PhotoSubMode.PRO -> Icons.Rounded.Tune
                                PhotoSubMode.INTERVAL -> Icons.Rounded.BurstMode
                            }
                            WatchModeGridTile(
                                label = watchPhotoSubLabel(sub),
                                icon = icon,
                                selected = selected,
                                onClick = { onSelectPhotoSubMode(sub) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                videoModes.forEach { sub ->
                    val selected = state.videoSubMode == sub
                    val icon = when (sub) {
                        VideoSubMode.SLOW_MOTION -> Icons.Rounded.SlowMotionVideo
                        VideoSubMode.STANDARD -> Icons.Rounded.Videocam
                        VideoSubMode.TIMELAPSE -> Icons.Rounded.FastForward
                    }
                    WatchModeGridTile(
                        label = watchVideoSubLabel(sub),
                        icon = icon,
                        selected = selected,
                        onClick = { onSelectVideoSubMode(sub) },
                        modifier = Modifier.fillMaxWidth(0.86f),
                    )
                }
            }

            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF232730))
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun WatchModeGridTile(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) WatchAccent else Color(0xFF1D212A)
    val fg = if (selected) WatchPureBlack else Color.White.copy(alpha = 0.90f)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(
                width = 1.dp,
                color = if (selected) WatchAccent else Color.White.copy(alpha = 0.10f),
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
        Text(
            text = label,
            color = fg,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun WatchResolutionPickerOverlay(
    state: RemoteCameraState,
    onSelectResolution: (String) -> Unit,
    onClose: () -> Unit,
) {
    val options = state.capabilities.photoResolutions
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.90f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text(
                text = stringResource(SharedR.string.settings_photo_resolution),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            options.forEach { opt ->
                val selected = opt.id == state.selectedResolutionId
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.84f)
                        .clip(CircleShape)
                        .background(if (selected) WatchAccent else Color(0xFF1D212A))
                        .clickable { onSelectResolution(opt.id) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = opt.mpLabel,
                        color = if (selected) WatchPureBlack else Color.White,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF232730))
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
            }
        }
    }
}
