package com.distantphoto.app.mobile.ui

import android.content.Context
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.SurfaceView
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Exposure
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.HdrOn
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RawOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.distantphoto.app.mobile.camera.FocusReticleEvent
import com.distantphoto.app.mobile.wear.WatchConnectionStatus
import com.distantphoto.app.shared.CaptureMode
import com.distantphoto.app.shared.FlashMode
import com.distantphoto.app.shared.GridOverlayMode
import com.distantphoto.app.shared.LensFacing
import com.distantphoto.app.shared.PhotoAspectRatio
import com.distantphoto.app.shared.PhotoSubMode
import com.distantphoto.app.shared.PreviewQuality
import com.distantphoto.app.shared.R as SharedR
import com.distantphoto.app.shared.RemoteCameraState
import com.distantphoto.app.shared.SlowMoSpeed
import com.distantphoto.app.shared.TimelapseSpeed
import com.distantphoto.app.shared.VideoFps
import com.distantphoto.app.shared.VideoQualityPreset
import com.distantphoto.app.shared.VideoStabilizationMode
import com.distantphoto.app.shared.VideoSubMode
import com.distantphoto.app.shared.WhiteBalancePreset
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

private enum class ActiveProDial { NONE, ISO, SHUTTER, WB, FOCUS }
private enum class ActiveQuickPopup { NONE, RESOLUTION, ASPECT_RATIO, FLASH, TIMER, GRID, VIDEO_RES, VIDEO_FPS, VIDEO_STAB }

private val SHUTTER_OPTIONS: List<Pair<Long, String>> = listOf(
    0L to "Auto",
    500_000L to "1/2000",
    1_000_000L to "1/1000",
    2_000_000L to "1/500",
    4_000_000L to "1/250",
    8_000_000L to "1/125",
    16_666_666L to "1/60",
    33_333_333L to "1/30",
    66_666_666L to "1/15",
    250_000_000L to "1/4s",
    1_000_000_000L to "1s",
    2_000_000_000L to "2s",
    4_000_000_000L to "4s",
    8_000_000_000L to "8s",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneCameraScreen(
    state: RemoteCameraState,
    watchStatus: WatchConnectionStatus,
    lastThumbnail: Bitmap?,
    lastMediaIsVideo: Boolean,
    shutterFlashTick: Long,
    frontScreenFlashActive: Boolean,
    focusReticle: FocusReticleEvent?,
    exposureIndex: Int,
    exposureRange: IntRange,
    isSpecialSurfaceActive: Boolean,
    uiRotationDegrees: Float,
    toastMessage: String?,
    onPreviewViewCreated: (PreviewView) -> Unit,
    onSpecialSurfaceCreated: (SurfaceView?) -> Unit,
    onShutter: () -> Unit,
    onStartBurstHold: () -> Unit,
    onStopBurstHold: () -> Unit,
    onToggleVideoPause: () -> Unit,
    onCancelCountdown: () -> Unit,
    onSetMode: (CaptureMode) -> Unit,
    onSetPhotoSubMode: (PhotoSubMode) -> Unit,
    onSetVideoSubMode: (VideoSubMode) -> Unit,
    onSetHighResMode: (Boolean) -> Unit,
    onSetPhotoResolution: (String) -> Unit,
    onSetRawDng: (Boolean) -> Unit,
    onSetAiEnhance: (Boolean) -> Unit,
    onSetSuperNightMode: (Boolean) -> Unit,
    onSetAspectRatio: (PhotoAspectRatio) -> Unit,
    onSetGridMode: (GridOverlayMode) -> Unit,
    onSetMirrorSelfie: (Boolean) -> Unit,
    onSetShutterSound: (Boolean) -> Unit,
    onToggleLens: () -> Unit,
    onCycleFlash: () -> Unit,
    onSetFlash: (FlashMode) -> Unit,
    onCycleTimer: () -> Unit,
    onSetTimer: (Int) -> Unit,
    onSetZoom: (Float) -> Unit,
    onTapFocus: (Float, Float) -> Unit,
    onLockAeAf: (Float, Float) -> Unit,
    onUnlockAeAf: () -> Unit,
    onSetExposure: (Int) -> Unit,
    onSetProIso: (Int) -> Unit,
    onSetProShutterNs: (Long) -> Unit,
    onSetProWb: (WhiteBalancePreset) -> Unit,
    onSetProFocusDistance: (Float) -> Unit,
    onResetPro: () -> Unit,
    onSetVideoQuality: (VideoQualityPreset) -> Unit,
    onSetVideoFps: (VideoFps) -> Unit,
    onSetVideoStabilization: (VideoStabilizationMode) -> Unit,
    onSetSlowMoSpeed: (SlowMoSpeed) -> Unit,
    onSetTimelapseSpeed: (TimelapseSpeed) -> Unit,
    onSetIntervalConfig: (Int, Int) -> Unit,
    onSetRecordAudio: (Boolean) -> Unit,
    onSetPreviewQuality: (PreviewQuality) -> Unit,
    onSetStealthDim: (Boolean) -> Unit,
    onOpenLastMedia: () -> Unit,
    onEditLastMedia: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var showLevel by remember { mutableStateOf(true) }
    var showQuickSettings by remember { mutableStateOf(false) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var showShutterFlash by remember { mutableStateOf(false) }
    var visibleReticle by remember { mutableStateOf<FocusReticleEvent?>(null) }
    var showExposureBar by remember { mutableStateOf(false) }
    var activeProDial by remember { mutableStateOf(ActiveProDial.NONE) }
    var activePopup by remember { mutableStateOf(ActiveQuickPopup.NONE) }
    var flipSpinCount by remember { mutableIntStateOf(0) }

    val iconRotation by animateFloatAsState(
        targetValue = uiRotationDegrees,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "iconRot",
    )
    val flipIconAngle by animateFloatAsState(
        targetValue = flipSpinCount * 180f + uiRotationDegrees,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "flipSpin",
    )

    val caps = state.capabilities

    LaunchedEffect(state.photoSubMode, state.mode) {
        if (state.mode != CaptureMode.PHOTO || state.photoSubMode != PhotoSubMode.PRO) {
            activeProDial = ActiveProDial.NONE
        }
        activePopup = ActiveQuickPopup.NONE
    }

    LaunchedEffect(shutterFlashTick) {
        if (shutterFlashTick > 0L) {
            showShutterFlash = true
            delay(85L)
            showShutterFlash = false
        }
    }

    LaunchedEffect(focusReticle) {
        if (focusReticle != null) {
            visibleReticle = focusReticle
            if (exposureRange.first != exposureRange.last) {
                showExposureBar = true
            }
            if (!focusReticle.locked) {
                delay(3200L)
                if (!state.aeAfLocked) visibleReticle = null
            }
        } else {
            visibleReticle = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                // Respect both status/navigation bars AND front camera punch-hole / notch (displayCutout) on every phone!
                .windowInsetsPadding(
                    WindowInsets.statusBars
                        .union(WindowInsets.displayCutout)
                        .union(WindowInsets.navigationBars)
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 1. Minimalist Top Bar (extracted so PhoneCameraScreen stays well below ART JIT limit!)
            CameraTopBar(
                state = state,
                watchStatus = watchStatus,
                activePopup = activePopup,
                iconRotation = iconRotation,
                onTogglePopup = { popup ->
                    activePopup = if (activePopup == popup) ActiveQuickPopup.NONE else popup
                },
                onSetStealthDim = onSetStealthDim,
            )

            // 2. Rounded Pixel Viewfinder (Tap = Focus, Double-Tap = Flip Cam, Long-Press = AE/AF Lock, Pinch = Zoom!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                val frameModifier = if (state.mode == CaptureMode.PHOTO) {
                    when (state.photoAspectRatio) {
                        PhotoAspectRatio.RATIO_4_3 -> Modifier.fillMaxWidth().aspectRatio(3f / 4f)
                        PhotoAspectRatio.RATIO_1_1 -> Modifier.fillMaxWidth().aspectRatio(1f)
                        PhotoAspectRatio.RATIO_16_9 -> Modifier.fillMaxSize()
                    }
                } else {
                    Modifier.fillMaxSize()
                }

                val latestZoom by rememberUpdatedState(state.zoomRatio)
                val latestMinZ by rememberUpdatedState(state.minZoomRatio)
                val latestMaxZ by rememberUpdatedState(state.maxZoomRatio)

                Box(
                    modifier = frameModifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF0A0A0C))
                        .onSizeChanged { previewSize = it }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, _, zoomChange, _ ->
                                if (abs(zoomChange - 1f) > 0.005f) {
                                    onSetZoom((latestZoom * zoomChange).coerceIn(latestMinZ, latestMaxZ))
                                }
                            }
                        }
                        .pointerInput(caps.hasFrontCamera, state.isRecording) {
                            detectTapGestures(
                                onTap = { offset ->
                                    if (activePopup != ActiveQuickPopup.NONE) {
                                        activePopup = ActiveQuickPopup.NONE
                                    } else if (previewSize.width > 0 && previewSize.height > 0) {
                                        onTapFocus(
                                            (offset.x / previewSize.width).coerceIn(0f, 1f),
                                            (offset.y / previewSize.height).coerceIn(0f, 1f),
                                        )
                                    }
                                },
                                onDoubleTap = {
                                    if (!state.isRecording && caps.hasFrontCamera) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        flipSpinCount++
                                        onToggleLens()
                                    }
                                },
                                onLongPress = { offset ->
                                    if (previewSize.width > 0 && previewSize.height > 0) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onLockAeAf(
                                            (offset.x / previewSize.width).coerceIn(0f, 1f),
                                            (offset.y / previewSize.height).coerceIn(0f, 1f),
                                        )
                                    }
                                }
                            )
                        }
                ) {
                    AndroidView(
                        factory = { ctx -> PreviewView(ctx).also(onPreviewViewCreated) },
                        modifier = Modifier.fillMaxSize(),
                    )

                    if (isSpecialSurfaceActive) {
                        AndroidView(
                            factory = { ctx -> SurfaceView(ctx).also { onSpecialSurfaceCreated(it) } },
                            onRelease = { onSpecialSurfaceCreated(null) },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    // Framing Grid Overlay (Off / 3x3 / 4x4 / Golden Ratio)
                    FramingGridOverlay(mode = state.gridMode)

                    // Isolated Horizon Level (owns its own sensor state -> zero root recompositions!)
                    if (showLevel && !state.isRecording && !state.stealthDimScreen) {
                        HorizonLevelSection(uiRotationDegrees = iconRotation)
                    }

                    // Landscape-oriented floating status badge on the true top edge when holding phone horizontally!
                    val isLandscape = abs(uiRotationDegrees) > 45f && abs(uiRotationDegrees) < 135f
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isLandscape && (state.isRecording || state.isBurstHolding),
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(if (uiRotationDegrees > 0f) Alignment.CenterEnd else Alignment.CenterStart)
                            .padding(horizontal = 4.dp)
                            .rotate(iconRotation),
                    ) {
                        Surface(
                            color = if (state.isVideoPaused || state.isBurstHolding) PixelAmber else PixelRed,
                            shape = CircleShape,
                        ) {
                            Text(
                                text = if (state.isBurstHolding) {
                                    "${stringResource(SharedR.string.burst_label)} ×${state.burstHoldCount}"
                                } else {
                                    "● ${formatDuration(state.recordingDurationSec)}"
                                },
                                color = if (state.isVideoPaused || state.isBurstHolding) PureBlack else Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }

                    // Focus / AE-AF Lock Reticle
                    visibleReticle?.let { ret ->
                        val density = LocalDensity.current
                        val ringPx = with(density) { 64.dp.toPx() }
                        val xPx = (ret.nx * previewSize.width - ringPx / 2f).roundToInt()
                        val yPx = (ret.ny * previewSize.height - ringPx / 2f).roundToInt()
                        val ringColor = if (ret.locked) PixelAmber else Color.White.copy(alpha = 0.92f)
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(xPx, yPx) }
                                .size(64.dp)
                                .border(if (ret.locked) 2.4.dp else 1.8.dp, ringColor, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (ret.locked) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = PixelAmber,
                                    modifier = Modifier.size(18.dp).rotate(iconRotation),
                                )
                            } else {
                                Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(PixelAmber))
                            }
                        }
                    }

                    // AE/AF Locked top badge
                    androidx.compose.animation.AnimatedVisibility(
                        visible = state.aeAfLocked,
                        enter = fadeIn() + scaleIn(initialScale = 0.9f),
                        exit = fadeOut() + scaleOut(targetScale = 0.9f),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .rotate(iconRotation),
                    ) {
                        Surface(
                            onClick = onUnlockAeAf,
                            color = PixelAmber,
                            shape = CircleShape,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = PureBlack, modifier = Modifier.size(13.dp))
                                Text(
                                    text = stringResource(SharedR.string.ae_af_locked),
                                    color = PureBlack,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    // Exposure Compensation Slider
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showExposureBar && exposureRange.first < exposureRange.last,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = if (state.aeAfLocked) 42.dp else 10.dp),
                    ) {
                        Surface(color = PixelGlass, shape = CircleShape) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = PixelAmber, modifier = Modifier.size(16.dp))
                                Slider(
                                    value = exposureIndex.toFloat(),
                                    onValueChange = { onSetExposure(it.roundToInt()) },
                                    valueRange = exposureRange.first.toFloat()..exposureRange.last.toFloat(),
                                    modifier = Modifier.width(145.dp),
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = PixelAmber,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                                    ),
                                )
                                Text(
                                    text = if (exposureIndex == 0) "0" else if (exposureIndex > 0) "+$exposureIndex" else "$exposureIndex",
                                    color = PixelAmber,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(SharedR.string.close),
                                    tint = Color.White.copy(alpha = 0.7f),
                                    modifier = Modifier.size(16.dp).clickable { showExposureBar = false },
                                )
                            }
                        }
                    }

                    // Shutter blink feedback
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showShutterFlash,
                        enter = fadeIn(tween(30)),
                        exit = fadeOut(tween(115)),
                    ) {
                        Box(modifier = Modifier.fillMaxSize().background(PureBlack.copy(alpha = 0.68f)))
                    }

                    // Toast pill
                    androidx.compose.animation.AnimatedVisibility(
                        visible = toastMessage != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = if (showExposureBar) 62.dp else 14.dp)
                            .rotate(iconRotation),
                    ) {
                        Surface(color = PixelGlass, shape = CircleShape) {
                            Text(
                                text = toastMessage.orEmpty(),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                    }

                    // Inline Pop-up Menus (extracted into lightweight composable for instant 120Hz opening!)
                    CameraQuickPopupOverlays(
                        activePopup = activePopup,
                        state = state,
                        onSetFlash = onSetFlash,
                        onSetTimer = onSetTimer,
                        onSetGridMode = onSetGridMode,
                        onSetPhotoResolution = onSetPhotoResolution,
                        onSetAspectRatio = onSetAspectRatio,
                        onSetVideoQuality = onSetVideoQuality,
                        onSetVideoFps = onSetVideoFps,
                        onSetVideoStabilization = onSetVideoStabilization,
                        onDismiss = { activePopup = ActiveQuickPopup.NONE },
                    )

                    // Pro Manual Dial Tray (ISO / Shutter / WB / MF)
                    if (state.mode == CaptureMode.PHOTO && state.photoSubMode == PhotoSubMode.PRO && activeProDial != ActiveProDial.NONE) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 66.dp, start = 10.dp, end = 10.dp)
                        ) {
                            ProDialTray(
                                activeDial = activeProDial,
                                state = state,
                                onSelectIso = onSetProIso,
                                onSelectShutter = onSetProShutterNs,
                                onSelectWb = onSetProWb,
                                onSelectFocus = onSetProFocusDistance,
                            )
                        }
                    }

                    // Interactive Zoom Pill with Long-Press Precision Zoom Ruler (labels rotate smoothly!)
                    if (!isSpecialSurfaceActive && caps.zoomStops.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp)
                        ) {
                            PrecisionZoomControl(
                                zoomRatio = state.zoomRatio,
                                minZoom = state.minZoomRatio,
                                maxZoom = state.maxZoomRatio,
                                stops = caps.zoomStops,
                                iconRotation = iconRotation,
                                onSelectZoom = onSetZoom,
                            )
                        }
                    }

                    // Countdown Overlay (rotates cleanly with phone orientation!)
                    if (state.countdownRemaining > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f))
                                .clickable { onCancelCountdown() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.rotate(iconRotation),
                            ) {
                                Text(
                                    text = state.countdownRemaining.toString(),
                                    color = Color.White,
                                    fontSize = 104.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Surface(color = PixelGlass, shape = CircleShape) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                        Text(stringResource(SharedR.string.cancel), color = Color.White, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Bottom Ergonomic Thumb Zone
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PureBlack)
                    .padding(top = 10.dp, bottom = 12.dp, start = 14.dp, end = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 3a. Context-Aware Direct Controls Bar (direct pop-up pickers — no blind cycling!)
                ContextAwareControlsBar(
                    state = state,
                    exposureIndex = exposureIndex,
                    showExposureBar = showExposureBar,
                    activeProDial = activeProDial,
                    activePopup = activePopup,
                    onToggleExposureBar = {
                        activePopup = ActiveQuickPopup.NONE
                        showExposureBar = !showExposureBar
                    },
                    onOpenResolutionMenu = {
                        if (caps.photoResolutions.isNotEmpty()) {
                            activePopup = if (activePopup == ActiveQuickPopup.RESOLUTION) ActiveQuickPopup.NONE else ActiveQuickPopup.RESOLUTION
                        } else {
                            onSetHighResMode(!state.highResMode)
                        }
                    },
                    onOpenAspectRatioMenu = {
                        activePopup = if (activePopup == ActiveQuickPopup.ASPECT_RATIO) ActiveQuickPopup.NONE else ActiveQuickPopup.ASPECT_RATIO
                    },
                    onToggleHighRes = { onSetHighResMode(!state.highResMode) },
                    onToggleAiEnhance = { onSetAiEnhance(!state.aiEnhanceEnabled) },
                    onToggleSuperNight = { onSetSuperNightMode(!state.superNightMode) },
                    onToggleRaw = { onSetRawDng(!state.rawDngEnabled) },
                    onSelectProDial = { dial ->
                        activePopup = ActiveQuickPopup.NONE
                        activeProDial = if (activeProDial == dial) ActiveProDial.NONE else dial
                    },
                    onResetPro = {
                        activeProDial = ActiveProDial.NONE
                        onResetPro()
                    },
                    onCycleIntervalGap = {
                        val next = when (state.intervalSeconds) { 1 -> 2; 2 -> 5; 5 -> 10; else -> 1 }
                        onSetIntervalConfig(next, state.intervalTotalCount)
                    },
                    onCycleIntervalCount = {
                        val next = when (state.intervalTotalCount) { 3 -> 5; 5 -> 10; 10 -> 0; else -> 3 }
                        onSetIntervalConfig(state.intervalSeconds, next)
                    },
                    onOpenVideoQualityMenu = {
                        activePopup = if (activePopup == ActiveQuickPopup.VIDEO_RES) ActiveQuickPopup.NONE else ActiveQuickPopup.VIDEO_RES
                    },
                    onOpenVideoFpsMenu = {
                        activePopup = if (activePopup == ActiveQuickPopup.VIDEO_FPS) ActiveQuickPopup.NONE else ActiveQuickPopup.VIDEO_FPS
                    },
                    onOpenVideoStabMenu = {
                        activePopup = if (activePopup == ActiveQuickPopup.VIDEO_STAB) ActiveQuickPopup.NONE else ActiveQuickPopup.VIDEO_STAB
                    },
                    onToggleAudio = { onSetRecordAudio(!state.recordAudio) },
                    onToggleSlowMoSpeed = {
                        val list = caps.supportedSlowMoSpeeds
                        if (list.size > 1) {
                            onSetSlowMoSpeed(list[(list.indexOf(state.slowMoSpeed) + 1) % list.size])
                        }
                    },
                    onCycleTimelapseSpeed = {
                        val list = TimelapseSpeed.entries
                        onSetTimelapseSpeed(list[(list.indexOf(state.timelapseSpeed) + 1) % list.size])
                    },
                )

                // 3b. Dynamic Hardware-Filtered Mode Carousel
                val availablePhotoModes = remember(caps.supportsManualPro) {
                    PhotoSubMode.entries.filter { it != PhotoSubMode.PRO || caps.supportsManualPro }
                }
                val availableVideoModes = remember(caps.supportedSlowMoSpeeds) {
                    VideoSubMode.entries.filter { it != VideoSubMode.SLOW_MOTION || caps.supportedSlowMoSpeeds.isNotEmpty() }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.mode == CaptureMode.PHOTO) {
                        availablePhotoModes.forEach { sub ->
                            val selected = state.photoSubMode == sub
                            val txtColor by animateColorAsState(
                                targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.48f),
                                label = "photoSubTxt"
                            )
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) PixelTonalButton else Color.Transparent)
                                    .clickable(enabled = !state.isIntervalRunning && !state.isCapturingPhoto && !state.isBurstHolding) {
                                        onSetPhotoSubMode(sub)
                                    }
                                    .padding(horizontal = 13.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = photoSubModeLabel(sub),
                                    color = txtColor,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                )
                            }
                        }
                    } else {
                        availableVideoModes.forEach { sub ->
                            val selected = state.videoSubMode == sub
                            val txtColor by animateColorAsState(
                                targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.48f),
                                label = "videoSubTxt"
                            )
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) PixelTonalButton else Color.Transparent)
                                    .clickable(enabled = !state.isRecording) {
                                        onSetVideoSubMode(sub)
                                    }
                                    .padding(horizontal = 15.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = videoSubModeLabel(sub),
                                    color = txtColor,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                )
                            }
                        }
                    }
                }

                // 3c. Iconic Pixel Shutter Row: Flip (or Video Pause!) | Shutter (Tap or Long-Press Burst!) | Gallery Thumbnail
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.isRecording && state.videoSubMode == VideoSubMode.STANDARD) {
                        // Video Pause / Resume button during active recording!
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(PixelTonalButton)
                                .clickable { onToggleVideoPause() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (state.isVideoPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = null,
                                tint = if (state.isVideoPaused) PixelAmber else Color.White,
                                modifier = Modifier.size(26.dp).rotate(iconRotation),
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(PixelTonalButton)
                                .clickable(enabled = !state.isRecording && !state.isIntervalRunning && caps.hasFrontCamera) {
                                    flipSpinCount++
                                    onToggleLens()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cameraswitch,
                                contentDescription = null,
                                tint = if (state.isRecording || !caps.hasFrontCamera) Color.White.copy(alpha = 0.3f) else Color.White,
                                modifier = Modifier.size(24.dp).rotate(flipIconAngle),
                            )
                        }
                    }

                    // Shutter Button supporting Tap AND Long-Press Continuous Burst!
                    PixelShutterButton(
                        state = state,
                        iconRotation = iconRotation,
                        onTap = onShutter,
                        onStartBurstHold = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onStartBurstHold()
                        },
                        onStopBurstHold = onStopBurstHold,
                    )

                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(PixelTonalButton)
                            .border(
                                width = 1.5.dp,
                                color = if (lastThumbnail != null) Color.White.copy(alpha = 0.35f) else Color.Transparent,
                                shape = CircleShape,
                            )
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = { onOpenLastMedia() },
                                    onLongPress = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onEditLastMedia()
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (lastThumbnail != null) {
                            Image(
                                bitmap = lastThumbnail.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().rotate(iconRotation),
                            )
                            if (lastMediaIsVideo) {
                                Icon(
                                    imageVector = Icons.Rounded.Videocam,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .rotate(iconRotation)
                                        .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                                        .padding(2.dp),
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.55f),
                                modifier = Modifier.size(21.dp).rotate(iconRotation),
                            )
                        }
                    }
                }

                // 3d. Bottom-most Pixel 9 Bar: Settings (left) + Photo / Video Pill (center)
                Box(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(PixelSurface)
                            .clickable { showQuickSettings = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = stringResource(SharedR.string.settings_title),
                            tint = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(20.dp).rotate(iconRotation),
                        )
                    }

                    Surface(color = PixelSurface, shape = CircleShape) {
                        Row(
                            modifier = Modifier.padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            CaptureMode.entries.forEach { mode ->
                                val selected = state.mode == mode
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) PixelTonalButton else Color.Transparent)
                                        .clickable(enabled = !state.isRecording && !state.isIntervalRunning && !state.isBurstHolding) {
                                            onSetMode(mode)
                                        }
                                        .padding(horizontal = 18.dp, vertical = 7.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (mode == CaptureMode.PHOTO) Icons.Rounded.CameraAlt else Icons.Rounded.Videocam,
                                            contentDescription = null,
                                            tint = if (selected) PixelAccent else Color.White.copy(alpha = 0.55f),
                                            modifier = Modifier.size(16.dp).rotate(iconRotation),
                                        )
                                        Text(
                                            text = if (mode == CaptureMode.PHOTO) {
                                                stringResource(SharedR.string.mode_photo)
                                            } else {
                                                stringResource(SharedR.string.mode_video)
                                            },
                                            color = if (selected) Color.White else Color.White.copy(alpha = 0.55f),
                                            fontSize = 13.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Permanent Front-Camera White Ring-Light Border (when Front Lens + Flash TORCH is enabled!)
        if (state.lensFacing == LensFacing.FRONT && state.flashMode == FlashMode.TORCH && !state.stealthDimScreen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(
                        width = 24.dp,
                        color = Color(0xFFFFFBF2),
                        shape = RoundedCornerShape(36.dp),
                    )
            )
        }

        // Full-Screen Bright White Flash Burst (when taking a Front Selfie with Flash ON / AUTO!)
        androidx.compose.animation.AnimatedVisibility(
            visible = frontScreenFlashActive,
            enter = fadeIn(tween(40)),
            exit = fadeOut(tween(120)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFFFFDF7))
            )
        }

        // Stealth Screen-Dim Overlay
        if (state.stealthDimScreen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.96f))
                    .clickable { onSetStealthDim(false) },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(32.dp).rotate(iconRotation),
                ) {
                    Icon(Icons.Rounded.Watch, contentDescription = null, tint = PixelAccent.copy(alpha = 0.65f), modifier = Modifier.size(38.dp))
                    Text(stringResource(SharedR.string.stealth_title), color = Color.White.copy(alpha = 0.72f), fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                    Text(stringResource(SharedR.string.stealth_sub), color = Color.White.copy(alpha = 0.42f), fontSize = 12.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }

    // Clean, Categorized Advanced Settings Sheet (extracted composable -> instant smooth opening!)
    if (showQuickSettings) {
        CameraSettingsSheet(
            state = state,
            showLevel = showLevel,
            onShowLevelChange = { showLevel = it },
            onSetAiEnhance = onSetAiEnhance,
            onSetHighResMode = onSetHighResMode,
            onSetRawDng = onSetRawDng,
            onSetMirrorSelfie = onSetMirrorSelfie,
            onSetPreviewQuality = onSetPreviewQuality,
            onSetRecordAudio = onSetRecordAudio,
            onSetShutterSound = onSetShutterSound,
            onDismiss = { showQuickSettings = false },
        )
    }
}

@Composable
private fun CameraTopBar(
    state: RemoteCameraState,
    watchStatus: WatchConnectionStatus,
    activePopup: ActiveQuickPopup,
    iconRotation: Float,
    onTogglePopup: (ActiveQuickPopup) -> Unit,
    onSetStealthDim: (Boolean) -> Unit,
) {
    val caps = state.capabilities
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            state.isRecording -> {
                val recPrefix = when (state.videoSubMode) {
                    VideoSubMode.SLOW_MOTION -> "${state.slowMoSpeed.factorLabel} · "
                    VideoSubMode.TIMELAPSE -> "${state.timelapseSpeed.label} · "
                    VideoSubMode.STANDARD -> ""
                }
                Surface(
                    color = if (state.isVideoPaused) PixelAmber else PixelRed,
                    shape = CircleShape,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (state.isVideoPaused) PureBlack else Color.White)
                        )
                        Text(
                            text = "$recPrefix${formatDuration(state.recordingDurationSec)}",
                            color = if (state.isVideoPaused) PureBlack else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
            state.isBurstHolding -> {
                Surface(color = PixelAmber, shape = CircleShape) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.BurstMode, contentDescription = null, tint = PureBlack, modifier = Modifier.size(15.dp))
                        Text(
                            text = "${stringResource(SharedR.string.burst_label)} ×${state.burstHoldCount}",
                            color = PureBlack,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
            state.isIntervalRunning -> {
                val totalStr = if (state.intervalTotalCount > 0) "/${state.intervalTotalCount}" else ""
                Surface(color = PixelAmber.copy(alpha = 0.22f), shape = CircleShape) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.BurstMode, contentDescription = null, tint = PixelAmber, modifier = Modifier.size(15.dp))
                        Text(
                            text = "${stringResource(SharedR.string.burst_label)} ${state.intervalCapturedCount}$totalStr",
                            color = PixelAmber,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
            else -> {
                MinimalWatchChip(
                    watchStatus = watchStatus,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }

        Spacer(Modifier.width(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (caps.hasFlash) {
                MinimalTopButton(
                    onClick = { onTogglePopup(ActiveQuickPopup.FLASH) },
                    highlighted = state.flashMode != FlashMode.OFF || activePopup == ActiveQuickPopup.FLASH,
                    iconRotation = iconRotation,
                ) {
                    val icon = when (state.flashMode) {
                        FlashMode.OFF -> Icons.Rounded.FlashOff
                        FlashMode.AUTO -> Icons.Rounded.FlashAuto
                        FlashMode.ON -> Icons.Rounded.FlashOn
                        FlashMode.TORCH -> Icons.Rounded.FlashlightOn
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = stringResource(SharedR.string.settings_flash),
                        tint = if (state.flashMode == FlashMode.OFF) Color.White.copy(alpha = 0.72f) else PixelAmber,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            MinimalTopButton(
                onClick = { onTogglePopup(ActiveQuickPopup.TIMER) },
                highlighted = state.timerSeconds > 0 || activePopup == ActiveQuickPopup.TIMER,
                iconRotation = iconRotation,
            ) {
                if (state.timerSeconds > 0) {
                    Text(
                        text = "${state.timerSeconds}s",
                        color = PixelAmber,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = stringResource(SharedR.string.settings_timer),
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            MinimalTopButton(
                onClick = { onTogglePopup(ActiveQuickPopup.GRID) },
                highlighted = state.gridMode != GridOverlayMode.OFF || activePopup == ActiveQuickPopup.GRID,
                iconRotation = iconRotation,
            ) {
                Icon(
                    imageVector = Icons.Rounded.GridOn,
                    contentDescription = stringResource(SharedR.string.settings_grid),
                    tint = if (state.gridMode != GridOverlayMode.OFF) PixelAccent else Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.size(18.dp),
                )
            }

            MinimalTopButton(
                onClick = { onSetStealthDim(true) },
                highlighted = false,
                iconRotation = iconRotation,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bedtime,
                    contentDescription = stringResource(SharedR.string.stealth_title),
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.CameraQuickPopupOverlays(
    activePopup: ActiveQuickPopup,
    state: RemoteCameraState,
    onSetFlash: (FlashMode) -> Unit,
    onSetTimer: (Int) -> Unit,
    onSetGridMode: (GridOverlayMode) -> Unit,
    onSetPhotoResolution: (String) -> Unit,
    onSetAspectRatio: (PhotoAspectRatio) -> Unit,
    onSetVideoQuality: (VideoQualityPreset) -> Unit,
    onSetVideoFps: (VideoFps) -> Unit,
    onSetVideoStabilization: (VideoStabilizationMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val caps = state.capabilities

    androidx.compose.animation.AnimatedVisibility(
        visible = activePopup in listOf(ActiveQuickPopup.FLASH, ActiveQuickPopup.TIMER, ActiveQuickPopup.GRID),
        enter = fadeIn(tween(100)) + scaleIn(initialScale = 0.95f),
        exit = fadeOut(tween(80)) + scaleOut(targetScale = 0.96f),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 10.dp, start = 12.dp, end = 12.dp),
    ) {
        when (activePopup) {
            ActiveQuickPopup.FLASH -> {
                val flashOptions = if (state.mode == CaptureMode.VIDEO) {
                    listOf(
                        FlashMode.OFF to stringResource(SharedR.string.off),
                        FlashMode.TORCH to stringResource(SharedR.string.torch),
                    )
                } else {
                    listOf(
                        FlashMode.OFF to stringResource(SharedR.string.off),
                        FlashMode.AUTO to stringResource(SharedR.string.auto),
                        FlashMode.ON to stringResource(SharedR.string.on),
                        FlashMode.TORCH to stringResource(SharedR.string.torch),
                    )
                }
                InlineQuickMenuStrip(
                    options = flashOptions,
                    selected = state.flashMode,
                    onSelect = { onSetFlash(it); onDismiss() },
                )
            }
            ActiveQuickPopup.TIMER -> {
                InlineQuickMenuStrip(
                    options = listOf(0 to stringResource(SharedR.string.off), 3 to "3 s", 5 to "5 s", 10 to "10 s"),
                    selected = state.timerSeconds,
                    onSelect = { onSetTimer(it); onDismiss() },
                )
            }
            ActiveQuickPopup.GRID -> {
                InlineQuickMenuStrip(
                    options = listOf(
                        GridOverlayMode.OFF to stringResource(SharedR.string.grid_off),
                        GridOverlayMode.THIRDS to stringResource(SharedR.string.grid_thirds),
                        GridOverlayMode.SQUARE_4X4 to stringResource(SharedR.string.grid_4x4),
                        GridOverlayMode.GOLDEN to stringResource(SharedR.string.grid_golden),
                    ),
                    selected = state.gridMode,
                    onSelect = { onSetGridMode(it); onDismiss() },
                )
            }
            else -> Unit
        }
    }

    androidx.compose.animation.AnimatedVisibility(
        visible = state.mode == CaptureMode.PHOTO && state.photoSubMode == PhotoSubMode.NIGHT && state.superNightMode && activePopup == ActiveQuickPopup.NONE,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = if (state.aeAfLocked) 42.dp else 10.dp),
    ) {
        Surface(color = PixelGlass, shape = CircleShape) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.NightlightRound, contentDescription = null, tint = PixelAmber, modifier = Modifier.size(14.dp))
                Text(
                    text = stringResource(SharedR.string.super_night_tripod_hint),
                    color = PixelAmber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }

    androidx.compose.animation.AnimatedVisibility(
        visible = activePopup in listOf(
            ActiveQuickPopup.RESOLUTION,
            ActiveQuickPopup.ASPECT_RATIO,
            ActiveQuickPopup.VIDEO_RES,
            ActiveQuickPopup.VIDEO_FPS,
            ActiveQuickPopup.VIDEO_STAB,
        ),
        enter = fadeIn(tween(100)) + scaleIn(initialScale = 0.95f),
        exit = fadeOut(tween(80)) + scaleOut(targetScale = 0.96f),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 64.dp, start = 12.dp, end = 12.dp),
    ) {
        when (activePopup) {
            ActiveQuickPopup.RESOLUTION -> {
                InlineQuickMenuStrip(
                    options = caps.photoResolutions.map { it.id to it.mpLabel },
                    selected = state.selectedResolutionId,
                    onSelect = { onSetPhotoResolution(it); onDismiss() },
                )
            }
            ActiveQuickPopup.ASPECT_RATIO -> {
                InlineQuickMenuStrip(
                    options = PhotoAspectRatio.entries.map { it to it.label },
                    selected = state.photoAspectRatio,
                    onSelect = { onSetAspectRatio(it); onDismiss() },
                )
            }
            ActiveQuickPopup.VIDEO_RES -> {
                InlineQuickMenuStrip(
                    options = caps.supportedVideoQualities.map { it to it.label },
                    selected = state.videoQuality,
                    onSelect = { onSetVideoQuality(it); onDismiss() },
                )
            }
            ActiveQuickPopup.VIDEO_FPS -> {
                InlineQuickMenuStrip(
                    options = caps.supportedVideoFps.map { it to it.label },
                    selected = state.videoFps,
                    onSelect = { onSetVideoFps(it); onDismiss() },
                )
            }
            ActiveQuickPopup.VIDEO_STAB -> {
                val stabOpts = buildList {
                    add(VideoStabilizationMode.OFF to stringResource(SharedR.string.stab_label_off))
                    if (caps.supportsVideoStab) add(VideoStabilizationMode.STANDARD to stringResource(SharedR.string.stab_label_standard))
                    if (caps.supportsPreviewStab) add(VideoStabilizationMode.ULTRA to stringResource(SharedR.string.stab_label_ultra))
                }
                InlineQuickMenuStrip(
                    options = stabOpts,
                    selected = state.videoStabilization,
                    onSelect = { onSetVideoStabilization(it); onDismiss() },
                )
            }
            else -> Unit
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CameraSettingsSheet(
    state: RemoteCameraState,
    showLevel: Boolean,
    onShowLevelChange: (Boolean) -> Unit,
    onSetAiEnhance: (Boolean) -> Unit,
    onSetHighResMode: (Boolean) -> Unit,
    onSetRawDng: (Boolean) -> Unit,
    onSetMirrorSelfie: (Boolean) -> Unit,
    onSetPreviewQuality: (PreviewQuality) -> Unit,
    onSetRecordAudio: (Boolean) -> Unit,
    onSetShutterSound: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val caps = state.capabilities
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.windowInsetsPadding(
            WindowInsets.statusBars.union(WindowInsets.displayCutout)
        ),
        containerColor = PixelSurface,
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(SharedR.string.settings_title),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )

            SettingsSectionHeader(stringResource(SharedR.string.settings_section_capture))

            SettingToggleRow(
                icon = Icons.Rounded.AutoAwesome,
                title = stringResource(SharedR.string.settings_ai_enhance),
                subtitle = stringResource(SharedR.string.settings_ai_enhance_sub),
                checked = state.aiEnhanceEnabled,
                onCheckedChange = onSetAiEnhance,
            )

            SettingPillRow(
                title = stringResource(SharedR.string.settings_photo_quality),
                options = listOf(
                    true to stringResource(SharedR.string.settings_photo_quality_max, state.maxMpLabel),
                    false to stringResource(SharedR.string.settings_photo_quality_fast),
                ),
                selected = state.highResMode,
                onSelect = onSetHighResMode,
            )

            if (caps.supportsRawDng) {
                SettingToggleRow(
                    icon = Icons.Rounded.RawOn,
                    title = stringResource(SharedR.string.settings_raw_dng),
                    subtitle = stringResource(SharedR.string.settings_raw_dng_sub),
                    checked = state.rawDngEnabled,
                    onCheckedChange = onSetRawDng,
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            SettingsSectionHeader(stringResource(SharedR.string.settings_section_framing))

            SettingToggleRow(
                icon = Icons.Rounded.Straighten,
                title = stringResource(SharedR.string.settings_horizon),
                subtitle = stringResource(SharedR.string.settings_horizon_sub),
                checked = showLevel,
                onCheckedChange = onShowLevelChange,
            )

            SettingToggleRow(
                icon = Icons.Rounded.Flip,
                title = stringResource(SharedR.string.settings_mirror_selfie),
                subtitle = stringResource(SharedR.string.settings_mirror_selfie_sub),
                checked = state.mirrorSelfie,
                onCheckedChange = onSetMirrorSelfie,
            )

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            SettingsSectionHeader(stringResource(SharedR.string.settings_section_device))

            SettingPillRow(
                title = stringResource(SharedR.string.settings_watch_stream),
                options = listOf(
                    PreviewQuality.ECO to stringResource(SharedR.string.preview_eco),
                    PreviewQuality.BALANCED to stringResource(SharedR.string.preview_balanced),
                    PreviewQuality.SHARP to stringResource(SharedR.string.preview_sharp),
                ),
                selected = state.previewQuality,
                onSelect = onSetPreviewQuality,
            )

            SettingToggleRow(
                icon = if (state.recordAudio) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                title = stringResource(SharedR.string.settings_audio),
                subtitle = stringResource(SharedR.string.settings_audio_sub),
                checked = state.recordAudio,
                onCheckedChange = onSetRecordAudio,
            )

            SettingToggleRow(
                icon = if (state.shutterSoundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                title = stringResource(SharedR.string.settings_shutter_sound),
                subtitle = stringResource(SharedR.string.settings_shutter_sound_sub),
                checked = state.shutterSoundEnabled,
                onCheckedChange = onSetShutterSound,
            )
        }
    }
}

/**
 * Interactive Zoom Pill with smooth spring-animated expansion into a Precision Graduated Zoom Ruler
 * when long-pressed or dragged horizontally!
 */
@Composable
private fun PrecisionZoomControl(
    zoomRatio: Float,
    minZoom: Float,
    maxZoom: Float,
    stops: List<Float>,
    iconRotation: Float,
    onSelectZoom: (Float) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var expanded by remember { mutableStateOf(false) }
    var lastHapticStop by remember { mutableFloatStateOf(-1f) }

    val latestZoom by rememberUpdatedState(zoomRatio)
    val latestMin by rememberUpdatedState(minZoom)
    val latestMax by rememberUpdatedState(maxZoom)

    // Auto-collapse ruler 2.8s after last adjustment
    LaunchedEffect(expanded, zoomRatio) {
        if (expanded) {
            delay(2800L)
            expanded = false
        }
    }

    AnimatedContent(
        targetState = expanded,
        transitionSpec = {
            (fadeIn(tween(150)) + scaleIn(initialScale = 0.88f, animationSpec = spring(stiffness = Spring.StiffnessMedium))) togetherWith
                (fadeOut(tween(120)) + scaleOut(targetScale = 0.9f))
        },
        label = "zoomRulerAnim",
    ) { isRuler ->
        if (!isRuler) {
            // Compact Pixel Zoom Pill — tap to jump, deliberate firm long-press (480 ms) to open precision ruler!
            Surface(
                color = PixelGlass,
                shape = CircleShape,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    stops.forEach { preset ->
                        val isClosest = stops.minByOrNull { abs(it - zoomRatio) } == preset
                        val displayText = if (isClosest) {
                            formatZoomPixel(zoomRatio, withSuffix = true)
                        } else {
                            formatZoomPixel(preset, withSuffix = false)
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isClosest) Color.White.copy(alpha = 0.24f) else Color.Transparent)
                                .pointerInput(preset) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val up = withTimeoutOrNull(480L) {
                                            waitForUpOrCancellation()
                                        }
                                        if (up != null) {
                                            // Crisp tap -> jump immediately to preset
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectZoom(preset)
                                        } else {
                                            // Deliberate 480ms hold -> open precision ruler smoothly!
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            expanded = true
                                            waitForUpOrCancellation()
                                        }
                                    }
                                }
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = displayText,
                                color = if (isClosest) Color.White else Color.White.copy(alpha = 0.72f),
                                fontSize = 12.sp,
                                fontWeight = if (isClosest) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.rotate(iconRotation),
                            )
                        }
                    }
                }
            }
        } else {
            // Precision Graduated Zoom Ruler (damped smooth logarithmic scale, haptic detents at optical stops!)
            Surface(
                color = PixelGlass,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .pointerInput(stops) {
                        detectHorizontalDragGestures(
                            onDragEnd = { },
                            onHorizontalDrag = { _, dragAmount ->
                                val logMin = ln(latestMin.coerceAtLeast(0.4f).toDouble())
                                val logMax = ln(latestMax.coerceAtLeast(1.1f).toDouble())
                                val logCur = ln(latestZoom.coerceAtLeast(0.4f).toDouble())
                                // Damped sensitivity (460 px full sweep) for silky, controlled precision zoom
                                val deltaLog = (dragAmount / 460.0) * (logMax - logMin)
                                val next = exp((logCur + deltaLog).coerceIn(logMin, logMax)).toFloat()

                                // Haptic tick when crossing an optical lens stop
                                val nearStop = stops.firstOrNull { abs(it - next) < 0.05f }
                                if (nearStop != null && nearStop != lastHapticStop) {
                                    lastHapticStop = nearStop
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                } else if (nearStop == null) {
                                    lastHapticStop = -1f
                                }
                                onSelectZoom(next)
                            }
                        )
                    }
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = formatZoomPixel(minZoom, withSuffix = true),
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 10.sp,
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f×", zoomRatio),
                            color = PixelAmber,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.rotate(iconRotation),
                        )
                        Text(
                            text = formatZoomPixel(maxZoom, withSuffix = true),
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 10.sp,
                        )
                    }

                    // Graduated ruler ticks canvas
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                    ) {
                        val logMin = ln(minZoom.coerceAtLeast(0.4f).toDouble())
                        val logMax = ln(maxZoom.coerceAtLeast(1.1f).toDouble())
                        val frac = if (logMax > logMin) {
                            ((ln(zoomRatio.coerceAtLeast(0.4f).toDouble()) - logMin) / (logMax - logMin)).toFloat().coerceIn(0f, 1f)
                        } else 0f

                        val tickCount = 32
                        for (i in 0..tickCount) {
                            val x = size.width * (i.toFloat() / tickCount)
                            val major = i % 4 == 0
                            val h = if (major) size.height * 0.72f else size.height * 0.42f
                            val yTop = (size.height - h) / 2f
                            drawLine(
                                color = if (major) Color.White.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.30f),
                                start = Offset(x, yTop),
                                end = Offset(x, yTop + h),
                                strokeWidth = if (major) 1.6.dp.toPx() else 1.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }

                        // Active zoom amber needle
                        val needleX = size.width * frac
                        drawLine(
                            color = PixelAmber,
                            start = Offset(needleX, 0f),
                            end = Offset(needleX, size.height),
                            strokeWidth = 2.8.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContextAwareControlsBar(
    state: RemoteCameraState,
    exposureIndex: Int,
    showExposureBar: Boolean,
    activeProDial: ActiveProDial,
    activePopup: ActiveQuickPopup,
    onToggleExposureBar: () -> Unit,
    onOpenResolutionMenu: () -> Unit,
    onOpenAspectRatioMenu: () -> Unit,
    onToggleHighRes: () -> Unit,
    onToggleAiEnhance: () -> Unit,
    onToggleSuperNight: () -> Unit,
    onToggleRaw: () -> Unit,
    onSelectProDial: (ActiveProDial) -> Unit,
    onResetPro: () -> Unit,
    onCycleIntervalGap: () -> Unit,
    onCycleIntervalCount: () -> Unit,
    onOpenVideoQualityMenu: () -> Unit,
    onOpenVideoFpsMenu: () -> Unit,
    onOpenVideoStabMenu: () -> Unit,
    onToggleAudio: () -> Unit,
    onToggleSlowMoSpeed: () -> Unit,
    onCycleTimelapseSpeed: () -> Unit,
) {
    val caps = state.capabilities
    val activeRes = caps.photoResolutions.firstOrNull { it.id == state.selectedResolutionId }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.mode == CaptureMode.PHOTO) {
            when (state.photoSubMode) {
                PhotoSubMode.PRO -> {
                    QuickChip(
                        text = if (state.proIso == 0) "ISO ${stringResource(SharedR.string.auto)}" else "ISO ${state.proIso}",
                        active = activeProDial == ActiveProDial.ISO || state.proIso > 0,
                        onClick = { onSelectProDial(ActiveProDial.ISO) },
                    )
                    QuickChip(
                        text = SHUTTER_OPTIONS.firstOrNull { it.first == state.proShutterNs }?.second
                            ?: stringResource(SharedR.string.shutter_speed),
                        active = activeProDial == ActiveProDial.SHUTTER || state.proShutterNs > 0L,
                        onClick = { onSelectProDial(ActiveProDial.SHUTTER) },
                    )
                    QuickChip(
                        text = "WB ${wbLabel(state.proWb)}",
                        active = activeProDial == ActiveProDial.WB || state.proWb != WhiteBalancePreset.AUTO,
                        onClick = { onSelectProDial(ActiveProDial.WB) },
                    )
                    QuickChip(
                        text = if (state.proFocusDistance < 0f) stringResource(SharedR.string.af_short) else stringResource(SharedR.string.mf_short),
                        active = activeProDial == ActiveProDial.FOCUS || state.proFocusDistance >= 0f,
                        onClick = { onSelectProDial(ActiveProDial.FOCUS) },
                    )
                    if (caps.supportsRawDng) {
                        QuickChip(
                            text = stringResource(SharedR.string.raw_dng),
                            icon = Icons.Rounded.RawOn,
                            active = state.rawDngEnabled,
                            onClick = onToggleRaw,
                        )
                    }
                    if (state.proIso > 0 || state.proShutterNs > 0L || state.proWb != WhiteBalancePreset.AUTO || state.proFocusDistance >= 0f) {
                        QuickChip(
                            text = stringResource(SharedR.string.auto),
                            icon = Icons.Rounded.Refresh,
                            active = false,
                            onClick = onResetPro,
                        )
                    }
                }
                PhotoSubMode.INTERVAL -> {
                    QuickChip(
                        text = stringResource(SharedR.string.every_x_sec, state.intervalSeconds),
                        icon = Icons.Rounded.Timer,
                        active = true,
                        enabled = !state.isIntervalRunning,
                        onClick = onCycleIntervalGap,
                    )
                    QuickChip(
                        text = if (state.intervalTotalCount == 0) {
                            stringResource(SharedR.string.infinite_photos)
                        } else {
                            stringResource(SharedR.string.x_photos, state.intervalTotalCount)
                        },
                        icon = Icons.Rounded.BurstMode,
                        active = true,
                        enabled = !state.isIntervalRunning,
                        onClick = onCycleIntervalCount,
                    )
                    QuickChip(
                        text = if (state.highResMode) stringResource(SharedR.string.high_quality_short) else stringResource(SharedR.string.fast_zsl),
                        active = state.highResMode,
                        enabled = !state.isIntervalRunning,
                        onClick = onToggleHighRes,
                    )
                }
                PhotoSubMode.NIGHT -> {
                    // Night mode: direct Super Night (tripod/steady long exposure) toggle + MP menu + Ratio menu + EV!
                    QuickChip(
                        text = if (state.superNightMode) stringResource(SharedR.string.super_night) else stringResource(SharedR.string.night_standard),
                        icon = Icons.Rounded.NightlightRound,
                        active = state.superNightMode,
                        onClick = onToggleSuperNight,
                    )
                    QuickChip(
                        text = activeRes?.mpLabel ?: state.maxMpLabel,
                        icon = Icons.Rounded.HighQuality,
                        hasDropdown = caps.photoResolutions.size > 1,
                        active = activePopup == ActiveQuickPopup.RESOLUTION || activeRes?.isUltraHighRes == true,
                        onClick = onOpenResolutionMenu,
                    )
                    QuickChip(
                        text = state.photoAspectRatio.label,
                        hasDropdown = true,
                        active = activePopup == ActiveQuickPopup.ASPECT_RATIO || state.photoAspectRatio != PhotoAspectRatio.RATIO_4_3,
                        onClick = onOpenAspectRatioMenu,
                    )
                    QuickChip(
                        text = if (exposureIndex == 0) "EV" else if (exposureIndex > 0) "+$exposureIndex EV" else "$exposureIndex EV",
                        icon = Icons.Rounded.Exposure,
                        active = showExposureBar || exposureIndex != 0,
                        onClick = onToggleExposureBar,
                    )
                }
                else -> {
                    // STANDARD, HDR+, PORTRAIT — direct pop-up pickers for MP & Ratio + AI Auto-Enhance + RAW + EV!
                    QuickChip(
                        text = activeRes?.mpLabel ?: if (state.highResMode) state.maxMpLabel else stringResource(SharedR.string.fast_zsl),
                        icon = Icons.Rounded.HighQuality,
                        hasDropdown = caps.photoResolutions.size > 1,
                        active = activePopup == ActiveQuickPopup.RESOLUTION || activeRes?.isUltraHighRes == true,
                        onClick = onOpenResolutionMenu,
                    )
                    QuickChip(
                        text = state.photoAspectRatio.label,
                        hasDropdown = true,
                        active = activePopup == ActiveQuickPopup.ASPECT_RATIO || state.photoAspectRatio != PhotoAspectRatio.RATIO_4_3,
                        onClick = onOpenAspectRatioMenu,
                    )
                    QuickChip(
                        text = stringResource(SharedR.string.ai_enhance_short),
                        icon = Icons.Rounded.AutoAwesome,
                        active = state.aiEnhanceEnabled,
                        onClick = onToggleAiEnhance,
                    )
                    if (caps.supportsRawDng && state.photoSubMode == PhotoSubMode.STANDARD) {
                        QuickChip(
                            text = stringResource(SharedR.string.raw_dng),
                            active = state.rawDngEnabled,
                            onClick = onToggleRaw,
                        )
                    }
                    QuickChip(
                        text = if (exposureIndex == 0) "EV" else if (exposureIndex > 0) "+$exposureIndex EV" else "$exposureIndex EV",
                        icon = Icons.Rounded.Exposure,
                        active = showExposureBar || exposureIndex != 0,
                        onClick = onToggleExposureBar,
                    )
                }
            }
        } else {
            when (state.videoSubMode) {
                VideoSubMode.STANDARD -> {
                    QuickChip(
                        text = state.videoQuality.label,
                        hasDropdown = caps.supportedVideoQualities.size > 1,
                        active = activePopup == ActiveQuickPopup.VIDEO_RES || state.videoQuality == VideoQualityPreset.UHD,
                        enabled = !state.isRecording && caps.supportedVideoQualities.size > 1,
                        onClick = onOpenVideoQualityMenu,
                    )
                    QuickChip(
                        text = state.videoFps.label,
                        hasDropdown = caps.supportedVideoFps.size > 1,
                        active = activePopup == ActiveQuickPopup.VIDEO_FPS || state.videoFps == VideoFps.FPS_60,
                        enabled = !state.isRecording && caps.supportedVideoFps.size > 1,
                        onClick = onOpenVideoFpsMenu,
                    )
                    if (caps.supportsVideoStab) {
                        QuickChip(
                            text = when (state.videoStabilization) {
                                VideoStabilizationMode.OFF -> stringResource(SharedR.string.stab_off)
                                VideoStabilizationMode.STANDARD -> stringResource(SharedR.string.stab_standard)
                                VideoStabilizationMode.ULTRA -> stringResource(SharedR.string.stab_ultra)
                            },
                            icon = Icons.Rounded.Vibration,
                            hasDropdown = true,
                            active = activePopup == ActiveQuickPopup.VIDEO_STAB || state.videoStabilization != VideoStabilizationMode.OFF,
                            enabled = !state.isRecording,
                            onClick = onOpenVideoStabMenu,
                        )
                    }
                    QuickChip(
                        text = if (state.recordAudio) stringResource(SharedR.string.sound_on) else stringResource(SharedR.string.sound_muted),
                        icon = if (state.recordAudio) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                        active = state.recordAudio,
                        enabled = !state.isRecording,
                        onClick = onToggleAudio,
                    )
                }
                VideoSubMode.SLOW_MOTION -> {
                    QuickChip(
                        text = "${state.slowMoSpeed.label} (${state.slowMoSpeed.factorLabel})",
                        icon = Icons.Rounded.SlowMotionVideo,
                        active = true,
                        enabled = !state.isRecording && caps.supportedSlowMoSpeeds.size > 1,
                        onClick = onToggleSlowMoSpeed,
                    )
                    QuickChip(
                        text = if (state.videoQuality == VideoQualityPreset.HD) "720p" else "1080p",
                        hasDropdown = caps.supportedVideoQualities.size > 1,
                        active = activePopup == ActiveQuickPopup.VIDEO_RES || state.videoQuality != VideoQualityPreset.HD,
                        enabled = !state.isRecording,
                        onClick = onOpenVideoQualityMenu,
                    )
                }
                VideoSubMode.TIMELAPSE -> {
                    QuickChip(
                        text = stringResource(SharedR.string.speed_label, state.timelapseSpeed.label),
                        icon = Icons.Rounded.FastForward,
                        active = true,
                        enabled = !state.isRecording,
                        onClick = onCycleTimelapseSpeed,
                    )
                    QuickChip(
                        text = state.videoQuality.label,
                        hasDropdown = caps.supportedVideoQualities.size > 1,
                        active = activePopup == ActiveQuickPopup.VIDEO_RES || state.videoQuality == VideoQualityPreset.UHD,
                        enabled = !state.isRecording && caps.supportedVideoQualities.size > 1,
                        onClick = onOpenVideoQualityMenu,
                    )
                }
            }
        }
    }
}

@Composable
private fun <T> InlineQuickMenuStrip(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Surface(
        color = PixelGlass,
        shape = CircleShape,
        modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) PixelAccent else Color.Transparent)
                        .clickable { onSelect(value) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) PureBlack else Color.White.copy(alpha = 0.88f),
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title.uppercase(Locale.getDefault()),
        color = PixelAccent.copy(alpha = 0.85f),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
    )
}

@Composable
private fun ProDialTray(
    activeDial: ActiveProDial,
    state: RemoteCameraState,
    onSelectIso: (Int) -> Unit,
    onSelectShutter: (Long) -> Unit,
    onSelectWb: (WhiteBalancePreset) -> Unit,
    onSelectFocus: (Float) -> Unit,
) {
    val caps = state.capabilities
    val dynamicIsoOptions = remember(caps.isoMin, caps.isoMax) {
        buildList {
            add(0)
            listOf(100, 200, 400, 800, 1600, 3200, 6400, 12800).forEach { v ->
                if (v in caps.isoMin..caps.isoMax) add(v)
            }
        }
    }
    val dynamicShutterOptions = remember(caps.exposureMinNs, caps.exposureMaxNs) {
        SHUTTER_OPTIONS.filter { it.first == 0L || it.first in caps.exposureMinNs..caps.exposureMaxNs }
    }

    Surface(color = PixelGlass, shape = RoundedCornerShape(20.dp)) {
        when (activeDial) {
            ActiveProDial.ISO -> {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    dynamicIsoOptions.forEach { iso ->
                        DialOptionChip(
                            label = if (iso == 0) stringResource(SharedR.string.auto) else iso.toString(),
                            selected = state.proIso == iso,
                            onClick = { onSelectIso(iso) },
                        )
                    }
                }
            }
            ActiveProDial.SHUTTER -> {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    dynamicShutterOptions.forEach { (ns, label) ->
                        DialOptionChip(
                            label = if (ns == 0L) stringResource(SharedR.string.auto) else label,
                            selected = state.proShutterNs == ns,
                            onClick = { onSelectShutter(ns) },
                        )
                    }
                }
            }
            ActiveProDial.WB -> {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    WhiteBalancePreset.entries.forEach { wb ->
                        DialOptionChip(
                            label = wbLabel(wb),
                            selected = state.proWb == wb,
                            onClick = { onSelectWb(wb) },
                        )
                    }
                }
            }
            ActiveProDial.FOCUS -> {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DialOptionChip(
                        label = stringResource(SharedR.string.af_short),
                        selected = state.proFocusDistance < 0f,
                        onClick = { onSelectFocus(-1f) },
                    )
                    Text("∞", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                    Slider(
                        value = if (state.proFocusDistance < 0f) 0f else state.proFocusDistance,
                        onValueChange = { onSelectFocus(it) },
                        valueRange = 0f..caps.maxFocusDiopters.coerceAtLeast(1f),
                        modifier = Modifier.width(150.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = PixelAmber,
                            activeTrackColor = PixelAmber,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                        ),
                    )
                    Text(stringResource(SharedR.string.macro), color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                }
            }
            ActiveProDial.NONE -> Unit
        }
    }
}

@Composable
private fun DialOptionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) PixelAmber else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            color = if (selected) PureBlack else Color.White.copy(alpha = 0.85f),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

@Composable
private fun QuickChip(
    text: String,
    icon: ImageVector? = null,
    hasDropdown: Boolean = false,
    active: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val bg = if (active) PixelAccent.copy(alpha = 0.22f) else PixelTonalButton
    val fg = if (active) PixelAccent else Color.White.copy(alpha = 0.84f)
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
            }
            Text(
                text = text,
                color = fg,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
            )
            if (hasDropdown) {
                Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = fg.copy(alpha = 0.75f), modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun MinimalWatchChip(
    watchStatus: WatchConnectionStatus,
    modifier: Modifier = Modifier,
) {
    val dotColor = when {
        watchStatus.isStreaming -> PixelGreen
        watchStatus.isConnected -> PixelAmber
        else -> Color.White.copy(alpha = 0.35f)
    }
    val defaultName = stringResource(SharedR.string.watch_default_name)
    val shortName = watchStatus.watchName
        .replace("OnePlus ", "")
        .replace(Regex("\\s+[0-9A-Za-z]{4}$"), "")
        .ifBlank { defaultName }
    val text = when {
        watchStatus.isStreaming && watchStatus.fps > 0 -> {
            val linkTag = if (watchStatus.transport.isNotBlank()) " · ${watchStatus.transport}" else ""
            "$shortName$linkTag · ${watchStatus.fps} fps"
        }
        watchStatus.isConnected -> shortName
        else -> stringResource(SharedR.string.watch_waiting)
    }

    Surface(color = PixelSurface, shape = CircleShape, modifier = modifier) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dotColor))
            Text(
                text = text,
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MinimalTopButton(
    onClick: () -> Unit,
    highlighted: Boolean,
    iconRotation: Float,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (highlighted) PixelTonalButton else Color.Transparent)
            .clickable(onClick = onClick)
            .rotate(iconRotation),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * Iconic Pixel Shutter Button with smooth spring animation AND Long-Press Continuous Burst!
 */
@Composable
private fun PixelShutterButton(
    state: RemoteCameraState,
    iconRotation: Float,
    onTap: () -> Unit,
    onStartBurstHold: () -> Unit,
    onStopBurstHold: () -> Unit,
) {
    val latestMode by rememberUpdatedState(state.mode)
    val latestCanBurst by rememberUpdatedState(
        state.mode == CaptureMode.PHOTO &&
            !state.isIntervalRunning &&
            state.photoSubMode != PhotoSubMode.NIGHT &&
            state.photoSubMode != PhotoSubMode.HDR
    )

    val isStoppable = state.isRecording || state.isIntervalRunning
    val outerSize by animateDpAsState(
        targetValue = if (state.isBurstHolding) 84.dp else 76.dp,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "shutterOuter",
    )
    val innerCorner by animateDpAsState(
        targetValue = if (isStoppable) 10.dp else 32.dp,
        animationSpec = tween(200),
        label = "pixelShutterCorner",
    )
    val innerSize by animateDpAsState(
        targetValue = when {
            isStoppable -> 28.dp
            state.isBurstHolding -> 54.dp
            state.isCapturingPhoto -> 50.dp
            else -> 60.dp
        },
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "pixelShutterSize",
    )
    val ringColor by animateColorAsState(
        targetValue = if (state.isBurstHolding) PixelAmber else Color.White.copy(alpha = 0.92f),
        label = "shutterRingColor",
    )
    val innerColor = when {
        state.mode == CaptureMode.VIDEO -> PixelRed
        state.isIntervalRunning || state.isBurstHolding -> PixelAmber
        else -> Color.White
    }

    Box(
        modifier = Modifier
            .size(outerSize)
            .clip(CircleShape)
            .border(3.5.dp, ringColor, CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    // Wait up to 420ms for finger release; if still held in Photo mode -> trigger continuous Burst!
                    val upEarly = withTimeoutOrNull(420L) { waitForUpOrCancellation() }
                    if (upEarly != null) {
                        onTap()
                    } else if (latestCanBurst && latestMode == CaptureMode.PHOTO) {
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
        if (state.multiFrameProgress > 0f) {
            CircularProgressIndicator(
                progress = { state.multiFrameProgress },
                modifier = Modifier.size(74.dp),
                color = PixelAmber,
                trackColor = Color.Transparent,
                strokeWidth = 4.dp,
            )
        }
        Box(
            modifier = Modifier
                .size(innerSize)
                .clip(RoundedCornerShape(innerCorner))
                .background(innerColor),
            contentAlignment = Alignment.Center,
        ) {
            if (state.isBurstHolding) {
                Text(
                    text = "×${state.burstHoldCount}",
                    color = PureBlack,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.rotate(iconRotation),
                )
            } else if (!isStoppable) {
                when {
                    state.mode == CaptureMode.PHOTO && state.photoSubMode == PhotoSubMode.NIGHT -> {
                        Icon(Icons.Rounded.NightlightRound, contentDescription = null, tint = PureBlack, modifier = Modifier.size(24.dp).rotate(iconRotation))
                    }
                    state.mode == CaptureMode.PHOTO && state.photoSubMode == PhotoSubMode.MACRO -> {
                        Icon(Icons.Rounded.LocalFlorist, contentDescription = null, tint = PureBlack, modifier = Modifier.size(24.dp).rotate(iconRotation))
                    }
                    state.mode == CaptureMode.PHOTO && state.photoSubMode == PhotoSubMode.HDR -> {
                        Icon(Icons.Rounded.HdrOn, contentDescription = null, tint = PureBlack, modifier = Modifier.size(26.dp).rotate(iconRotation))
                    }
                    state.mode == CaptureMode.PHOTO && state.photoSubMode == PhotoSubMode.INTERVAL -> {
                        Icon(Icons.Rounded.BurstMode, contentDescription = null, tint = PureBlack, modifier = Modifier.size(24.dp).rotate(iconRotation))
                    }
                    state.mode == CaptureMode.VIDEO && state.videoSubMode == VideoSubMode.SLOW_MOTION -> {
                        Icon(Icons.Rounded.SlowMotionVideo, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp).rotate(iconRotation))
                    }
                    state.mode == CaptureMode.VIDEO && state.videoSubMode == VideoSubMode.TIMELAPSE -> {
                        Icon(Icons.Rounded.FastForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp).rotate(iconRotation))
                    }
                }
            }
        }
    }
}

@Composable
private fun FramingGridOverlay(mode: GridOverlayMode) {
    if (mode == GridOverlayMode.OFF) return
    Canvas(modifier = Modifier.fillMaxSize()) {
        val lineColor = Color.White.copy(alpha = 0.22f)
        val stroke = 0.8.dp.toPx()
        val fractions = when (mode) {
            GridOverlayMode.THIRDS -> listOf(1f / 3f, 2f / 3f)
            GridOverlayMode.SQUARE_4X4 -> listOf(0.25f, 0.5f, 0.75f)
            GridOverlayMode.GOLDEN -> listOf(0.382f, 0.618f)
            GridOverlayMode.OFF -> emptyList()
        }
        fractions.forEach { f ->
            drawLine(lineColor, Offset(size.width * f, 0f), Offset(size.width * f, size.height), stroke)
            drawLine(lineColor, Offset(0f, size.height * f), Offset(size.width, size.height * f), stroke)
        }
    }
}

@Composable
private fun HorizonLevelSection(uiRotationDegrees: Float) {
    val tiltDegrees = rememberHorizonTiltDegrees(enabled = true)
    HorizonLevelOverlay(tiltDegrees = tiltDegrees, uiRotationDegrees = uiRotationDegrees)
}

@Composable
private fun HorizonLevelOverlay(tiltDegrees: Float, uiRotationDegrees: Float) {
    if (abs(tiltDegrees) > 22f) return
    val isLevel = abs(tiltDegrees) <= 1.5f
    val color = if (isLevel) PixelGreen else Color.White.copy(alpha = 0.72f)

    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val barHalf = 36.dp.toPx()
        val gap = 10.dp.toPx()
        val stroke = if (isLevel) 2.2.dp.toPx() else 1.5.dp.toPx()

        // Rotate the entire horizon reference frame to match portrait/landscape orientation!
        rotate(degrees = uiRotationDegrees, pivot = Offset(cx, cy)) {
            drawLine(Color.White.copy(alpha = 0.45f), Offset(cx - barHalf - 14.dp.toPx(), cy), Offset(cx - barHalf - 4.dp.toPx(), cy), 1.5.dp.toPx(), StrokeCap.Round)
            drawLine(Color.White.copy(alpha = 0.45f), Offset(cx + barHalf + 4.dp.toPx(), cy), Offset(cx + barHalf + 14.dp.toPx(), cy), 1.5.dp.toPx(), StrokeCap.Round)

            rotate(degrees = -tiltDegrees, pivot = Offset(cx, cy)) {
                if (isLevel) {
                    drawLine(color, Offset(cx - barHalf, cy), Offset(cx + barHalf, cy), stroke, StrokeCap.Round)
                } else {
                    drawLine(color, Offset(cx - barHalf, cy), Offset(cx - gap, cy), stroke, StrokeCap.Round)
                    drawLine(color, Offset(cx + gap, cy), Offset(cx + barHalf, cy), stroke, StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
private fun rememberHorizonTiltDegrees(enabled: Boolean): Float {
    val context = LocalContext.current
    var angle by remember { mutableFloatStateOf(0f) }

    DisposableEffect(enabled) {
        if (!enabled) {
            onDispose { }
        } else {
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val ax = event.values[0]
                    val ay = event.values[1]
                    val az = event.values[2]
                    if (abs(az) > 8.5f) {
                        angle = 90f
                        return
                    }
                    val rawDeg = Math.toDegrees(atan2(ax.toDouble(), ay.toDouble())).toFloat()
                    val nearest90 = (rawDeg / 90f).roundToInt() * 90f
                    val delta = rawDeg - nearest90
                    val smoothed = angle * 0.72f + delta * 0.28f
                    val quantized = (smoothed * 4f).roundToInt() / 4f
                    if (quantized != angle) angle = quantized
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            if (sensor != null) sm?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            onDispose { sm?.unregisterListener(listener) }
        }
    }
    return angle
}

@Composable
private fun <T> SettingPillRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Color.White.copy(alpha = 0.72f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Surface(
            color = PureBlack.copy(alpha = 0.45f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                options.forEach { (value, label) ->
                    val isSelected = value == selected
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) PixelAccent else Color.Transparent)
                            .clickable { onSelect(value) }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = if (isSelected) PixelOnAccent else Color.White.copy(alpha = 0.8f),
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
        ) {
            Icon(icon, contentDescription = null, tint = if (checked) PixelAccent else Color.White.copy(alpha = 0.55f), modifier = Modifier.size(20.dp))
            Column {
                Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(subtitle, color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = PixelOnAccent, checkedTrackColor = PixelAccent),
        )
    }
}

@Composable
fun PermissionOnboardingScreen(onRequestPermissions: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().background(PureBlack).padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Box(
                modifier = Modifier.size(84.dp).clip(CircleShape).background(PixelSurface),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = PixelAccent, modifier = Modifier.size(40.dp))
            }
            Text(stringResource(SharedR.string.app_name), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = stringResource(SharedR.string.perm_description),
                color = Color.White.copy(alpha = 0.68f),
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = onRequestPermissions,
                colors = ButtonDefaults.buttonColors(containerColor = PixelAccent, contentColor = PixelOnAccent),
                shape = CircleShape,
            ) {
                Text(
                    text = stringResource(SharedR.string.perm_button),
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun photoSubModeLabel(sub: PhotoSubMode): String = when (sub) {
    PhotoSubMode.NIGHT -> stringResource(SharedR.string.submode_night)
    PhotoSubMode.PORTRAIT -> stringResource(SharedR.string.submode_portrait)
    PhotoSubMode.STANDARD -> stringResource(SharedR.string.submode_standard_photo)
    PhotoSubMode.MACRO -> stringResource(SharedR.string.submode_macro)
    PhotoSubMode.HDR -> stringResource(SharedR.string.submode_hdr)
    PhotoSubMode.PRO -> stringResource(SharedR.string.submode_pro)
    PhotoSubMode.INTERVAL -> stringResource(SharedR.string.submode_interval)
}

@Composable
private fun videoSubModeLabel(sub: VideoSubMode): String = when (sub) {
    VideoSubMode.SLOW_MOTION -> stringResource(SharedR.string.submode_slowmo)
    VideoSubMode.STANDARD -> stringResource(SharedR.string.submode_standard_video)
    VideoSubMode.TIMELAPSE -> stringResource(SharedR.string.submode_timelapse)
}

@Composable
private fun wbLabel(wb: WhiteBalancePreset): String = when (wb) {
    WhiteBalancePreset.AUTO -> stringResource(SharedR.string.wb_auto)
    WhiteBalancePreset.DAYLIGHT -> stringResource(SharedR.string.wb_daylight)
    WhiteBalancePreset.CLOUDY -> stringResource(SharedR.string.wb_cloudy)
    WhiteBalancePreset.INCANDESCENT -> stringResource(SharedR.string.wb_incandescent)
    WhiteBalancePreset.FLUORESCENT -> stringResource(SharedR.string.wb_fluorescent)
}

private fun formatZoomPixel(z: Float, withSuffix: Boolean): String {
    val base = if (abs(z - z.roundToInt()) < 0.05f && z >= 1f) {
        "${z.roundToInt()}"
    } else {
        String.format(Locale.US, "%.1f", z).removePrefix("0")
    }
    return if (withSuffix) "${base}×" else base
}

private fun formatDuration(totalSeconds: Long): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d", m, s)
}
