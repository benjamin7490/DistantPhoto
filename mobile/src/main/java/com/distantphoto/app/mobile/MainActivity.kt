package com.distantphoto.app.mobile

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.OrientationEventListener
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.distantphoto.app.mobile.camera.CameraController
import com.distantphoto.app.mobile.ui.DistantPhotoPhoneTheme
import com.distantphoto.app.mobile.ui.PermissionOnboardingScreen
import com.distantphoto.app.mobile.ui.PhoneCameraScreen
import com.distantphoto.app.mobile.wear.IncomingWearEvent
import com.distantphoto.app.mobile.wear.PhoneWearBridge
import com.distantphoto.app.mobile.wear.WearEventBus
import com.distantphoto.app.shared.RemoteCommand
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var wearBridge: PhoneWearBridge
    private lateinit var cameraController: CameraController
    private var hasCameraPermission by mutableStateOf(false)
    private var uiIconRotation by mutableFloatStateOf(0f)
    private var orientationListener: OrientationEventListener? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        hasCameraPermission = hasCameraPerm()

        wearBridge = PhoneWearBridge(applicationContext, lifecycleScope)
        cameraController = CameraController(
            context = applicationContext,
            scope = lifecycleScope,
            onStateChanged = { state ->
                wearBridge.sendState(state)
                applyScreenBrightness(
                    stealthDim = state.stealthDimScreen,
                    frontRingLight = state.lensFacing == com.distantphoto.app.shared.LensFacing.FRONT &&
                        state.flashMode == com.distantphoto.app.shared.FlashMode.TORCH,
                    frontFlashBurst = cameraController.frontScreenFlashActive.value,
                )
            },
            onCaptureEvent = { event ->
                wearBridge.sendCaptureEvent(event)
            },
            onThumbnailReady = { jpegBytes ->
                wearBridge.setAndSendThumbnail(jpegBytes)
            },
        )

        orientationListener = object : OrientationEventListener(this) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                cameraController.setDeviceOrientation(orientation)
                val snapped = when {
                    orientation in 60..120 -> -90f
                    orientation in 240..300 -> 90f
                    orientation in 150..210 -> 180f
                    orientation >= 330 || orientation <= 30 -> 0f
                    else -> uiIconRotation
                }
                if (snapped != uiIconRotation) {
                    uiIconRotation = snapped
                }
            }
        }

        wearBridge.startDiscovery()
        observeWearCommands()

        setContent {
            DistantPhotoPhoneTheme {
                val permLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { results ->
                    hasCameraPermission = results[Manifest.permission.CAMERA] == true || hasCameraPerm()
                }

                if (!hasCameraPermission) {
                    LaunchedEffect(Unit) {
                        val perms = mutableListOf(
                            Manifest.permission.CAMERA,
                            Manifest.permission.RECORD_AUDIO,
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            perms.add(Manifest.permission.POST_NOTIFICATIONS)
                            perms.add(Manifest.permission.READ_MEDIA_IMAGES)
                            perms.add(Manifest.permission.READ_MEDIA_VIDEO)
                        } else {
                            perms.add(Manifest.permission.READ_EXTERNAL_STORAGE)
                        }
                        permLauncher.launch(perms.toTypedArray())
                    }
                    PermissionOnboardingScreen(
                        onRequestPermissions = {
                            permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                        }
                    )
                } else {
                    val state by cameraController.state.collectAsStateWithLifecycle()
                    val watchStatus by wearBridge.watchStatus.collectAsStateWithLifecycle()
                    val lastThumb by cameraController.lastThumbnail.collectAsStateWithLifecycle()
                    val lastIsVideo by cameraController.lastMediaIsVideo.collectAsStateWithLifecycle()
                    val flashTick by cameraController.shutterFlashTick.collectAsStateWithLifecycle()
                    val reticle by cameraController.focusReticle.collectAsStateWithLifecycle()
                    val exposureIndex by cameraController.exposureIndex.collectAsStateWithLifecycle()
                    val exposureRange by cameraController.exposureRange.collectAsStateWithLifecycle()
                    val isSpecialSurface by cameraController.isSpecialSurfaceActive.collectAsStateWithLifecycle()
                    val frontScreenFlash by cameraController.frontScreenFlashActive.collectAsStateWithLifecycle()
                    val toast by cameraController.toastMessage.collectAsStateWithLifecycle()

                    LaunchedEffect(frontScreenFlash, state.stealthDimScreen, state.lensFacing, state.flashMode) {
                        applyScreenBrightness(
                            stealthDim = state.stealthDimScreen,
                            frontRingLight = state.lensFacing == com.distantphoto.app.shared.LensFacing.FRONT &&
                                state.flashMode == com.distantphoto.app.shared.FlashMode.TORCH,
                            frontFlashBurst = frontScreenFlash,
                        )
                    }

                    PhoneCameraScreen(
                        state = state,
                        watchStatus = watchStatus,
                        lastThumbnail = lastThumb,
                        lastMediaIsVideo = lastIsVideo,
                        shutterFlashTick = flashTick,
                        frontScreenFlashActive = frontScreenFlash,
                        focusReticle = reticle,
                        exposureIndex = exposureIndex,
                        exposureRange = exposureRange,
                        isSpecialSurfaceActive = isSpecialSurface,
                        uiRotationDegrees = uiIconRotation,
                        toastMessage = toast,
                        onPreviewViewCreated = { previewView ->
                            cameraController.attach(this@MainActivity, previewView)
                            startPreviewStream()
                        },
                        onSpecialSurfaceCreated = { sv -> cameraController.attachSpecialSurfaceView(sv) },
                        onShutter = { cameraController.triggerShutter() },
                        onStartBurstHold = { cameraController.startBurstHold() },
                        onStopBurstHold = { cameraController.stopBurstHold() },
                        onToggleVideoPause = { cameraController.toggleVideoPause() },
                        onCancelCountdown = { cameraController.cancelCountdown() },
                        onSetMode = { cameraController.setMode(it) },
                        onSetPhotoSubMode = { cameraController.setPhotoSubMode(it) },
                        onSetVideoSubMode = { cameraController.setVideoSubMode(it) },
                        onSetHighResMode = { cameraController.setHighResMode(it) },
                        onSetPhotoResolution = { cameraController.setPhotoResolution(it) },
                        onSetRawDng = { cameraController.setRawDng(it) },
                        onSetAiEnhance = { cameraController.setAiEnhance(it) },
                        onSetSuperNightMode = { cameraController.setSuperNightMode(it) },
                        onSetAspectRatio = { cameraController.setAspectRatio(it) },
                        onSetGridMode = { cameraController.setGridMode(it) },
                        onSetMirrorSelfie = { cameraController.setMirrorSelfie(it) },
                        onSetShutterSound = { cameraController.setShutterSound(it) },
                        onToggleLens = { cameraController.toggleLens() },
                        onCycleFlash = { cameraController.cycleFlash() },
                        onSetFlash = { cameraController.setFlash(it) },
                        onCycleTimer = { cameraController.cycleTimer() },
                        onSetTimer = { cameraController.setTimer(it) },
                        onSetZoom = { cameraController.setZoom(it) },
                        onTapFocus = { nx, ny -> cameraController.focusAtNormalized(nx, ny) },
                        onLockAeAf = { nx, ny -> cameraController.lockAeAfAtNormalized(nx, ny) },
                        onUnlockAeAf = { cameraController.unlockAeAf() },
                        onSetExposure = { cameraController.setExposureCompensation(it) },
                        onSetProIso = { cameraController.setProIso(it) },
                        onSetProShutterNs = { cameraController.setProShutterNs(it) },
                        onSetProWb = { cameraController.setProWb(it) },
                        onSetProFocusDistance = { cameraController.setProFocusDistance(it) },
                        onResetPro = { cameraController.resetProControls() },
                        onSetVideoQuality = { cameraController.setVideoQuality(it) },
                        onSetVideoFps = { cameraController.setVideoFps(it) },
                        onSetVideoStabilization = { cameraController.setVideoStabilization(it) },
                        onSetSlowMoSpeed = { cameraController.setSlowMoSpeed(it) },
                        onSetTimelapseSpeed = { cameraController.setTimelapseSpeed(it) },
                        onSetIntervalConfig = { sec, cnt -> cameraController.setIntervalConfig(sec, cnt) },
                        onSetRecordAudio = { cameraController.setRecordAudio(it) },
                        onSetPreviewQuality = { cameraController.setPreviewQuality(it) },
                        onSetStealthDim = { cameraController.setStealthDim(it) },
                        onOpenLastMedia = { openLastCapturedMedia() },
                        onEditLastMedia = { openLastCapturedMediaInEditor() },
                    )
                }
            }
        }
    }

    private fun startPreviewStream() {
        wearBridge.startStreamingLoop(
            getQuality = { cameraController.state.value.previewQuality },
            captureJpegOffMain = { maxDim, jpegQ -> cameraController.grabPreviewJpeg(maxDim, jpegQ) },
            onWifiEndpointReady = { wearBridge.sendState(cameraController.state.value) },
            onFpsUpdated = { fps -> cameraController.updateStreamFps(fps) },
        )
    }

    private fun observeWearCommands() {
        lifecycleScope.launch {
            WearEventBus.events.collect { event ->
                when (event) {
                    is IncomingWearEvent.Wake -> {
                        wearBridge.onWatchActive(event.nodeId, reopenChannel = true)
                        wearBridge.sendState(cameraController.state.value)
                        startPreviewStream()
                    }
                    is IncomingWearEvent.Ping -> {
                        wearBridge.onWatchActive(event.nodeId, reopenChannel = true)
                        wearBridge.sendState(cameraController.state.value)
                        startPreviewStream()
                    }
                    is IncomingWearEvent.StopStream -> wearBridge.onWatchPaused()
                    is IncomingWearEvent.Command -> {
                        wearBridge.onWatchActive(event.nodeId)
                        handleRemoteCommand(event.command)
                    }
                }
            }
        }
    }

    private fun handleRemoteCommand(cmd: RemoteCommand) {
        when (cmd) {
            RemoteCommand.Shutter -> cameraController.triggerShutter()
            RemoteCommand.StartBurstHold -> cameraController.startBurstHold()
            RemoteCommand.StopBurstHold -> cameraController.stopBurstHold()
            RemoteCommand.CancelCountdown -> cameraController.cancelCountdown()
            RemoteCommand.ToggleVideoPause -> cameraController.toggleVideoPause()
            is RemoteCommand.SetMode -> cameraController.setMode(cmd.mode)
            is RemoteCommand.SetPhotoSubMode -> cameraController.setPhotoSubMode(cmd.subMode)
            is RemoteCommand.SetVideoSubMode -> cameraController.setVideoSubMode(cmd.subMode)
            is RemoteCommand.SetHighResMode -> cameraController.setHighResMode(cmd.enabled)
            is RemoteCommand.SetPhotoResolution -> cameraController.setPhotoResolution(cmd.resolutionId)
            is RemoteCommand.SetRawDng -> cameraController.setRawDng(cmd.enabled)
            is RemoteCommand.SetAiEnhance -> cameraController.setAiEnhance(cmd.enabled)
            is RemoteCommand.SetSuperNightMode -> cameraController.setSuperNightMode(cmd.enabled)
            is RemoteCommand.SetAspectRatio -> cameraController.setAspectRatio(cmd.ratio)
            RemoteCommand.ToggleLens -> cameraController.toggleLens()
            is RemoteCommand.SetFlash -> cameraController.setFlash(cmd.flash)
            RemoteCommand.CycleFlash -> cameraController.cycleFlash()
            is RemoteCommand.SetTimer -> cameraController.setTimer(cmd.seconds)
            is RemoteCommand.SetZoom -> cameraController.setZoom(cmd.ratio)
            is RemoteCommand.ZoomDelta -> cameraController.adjustZoomByDelta(cmd.delta)
            is RemoteCommand.TapToFocus -> cameraController.focusAtNormalized(cmd.nx, cmd.ny)
            is RemoteCommand.LockAeAf -> cameraController.lockAeAfAtNormalized(cmd.nx, cmd.ny)
            RemoteCommand.UnlockAeAf -> cameraController.unlockAeAf()
            is RemoteCommand.SetExtension -> cameraController.setExtension(cmd.extension)
            is RemoteCommand.SetVideoQuality -> cameraController.setVideoQuality(cmd.quality)
            is RemoteCommand.SetVideoFps -> cameraController.setVideoFps(cmd.fps)
            is RemoteCommand.SetVideoStabilization -> cameraController.setVideoStabilization(cmd.stabilization)
            is RemoteCommand.SetSlowMoSpeed -> cameraController.setSlowMoSpeed(cmd.speed)
            is RemoteCommand.SetTimelapseSpeed -> cameraController.setTimelapseSpeed(cmd.speed)
            is RemoteCommand.SetIntervalConfig -> cameraController.setIntervalConfig(cmd.seconds, cmd.count)
            is RemoteCommand.SetRecordAudio -> cameraController.setRecordAudio(cmd.enabled)
            is RemoteCommand.SetPreviewQuality -> cameraController.setPreviewQuality(cmd.quality)
            is RemoteCommand.SetStealthDim -> cameraController.setStealthDim(cmd.enabled)
            RemoteCommand.RequestState -> {
                wearBridge.sendState(cameraController.state.value)
                startPreviewStream()
            }
            RemoteCommand.RequestThumbnail -> wearBridge.sendCachedThumbnail()
        }
    }

    /**
     * Opens the device's default gallery app (Google Photos, Samsung Gallery, etc.) directly
     * in full camera-roll review mode so the user can browse ALL phone photos and use native
     * Google Photos AI tools immediately.
     */
    private fun openLastCapturedMedia() {
        val uri = cameraController.lastMediaUri.value
        val mime = if (cameraController.lastMediaIsVideo.value) "video/*" else "image/*"

        if (uri != null) {
            // 1. Standard Android Camera Review intent (opens default gallery / Google Photos with full swipeable roll!)
            val reviewIntent = Intent("android.provider.action.REVIEW").apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (runCatching { startActivity(reviewIntent) }.isSuccess) return

            // 2. Fallback: ACTION_VIEW on the specific media URI
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (runCatching { startActivity(viewIntent) }.isSuccess) return
        }

        // 3. Fallback: Launch the phone's default Gallery app directly
        val galleryIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_GALLERY)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { startActivity(galleryIntent) }.isSuccess) return

        // 4. Final fallback: View external images collection
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI))
        }
    }

    /**
     * Long-press on bottom-right Gallery thumbnail -> launches Google Photos / default photo editor
     * directly on the latest photo (ACTION_EDIT) for 1-tap Google Photos AI tools!
     */
    private fun openLastCapturedMediaInEditor() {
        val uri = cameraController.lastMediaUri.value ?: return openLastCapturedMedia()
        val mime = if (cameraController.lastMediaIsVideo.value) "video/*" else "image/*"
        val editIntent = Intent(Intent.ACTION_EDIT).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        if (runCatching { startActivity(editIntent) }.isFailure) {
            openLastCapturedMedia()
        }
    }

    private fun applyScreenBrightness(
        stealthDim: Boolean,
        frontRingLight: Boolean = false,
        frontFlashBurst: Boolean = false,
    ) {
        runOnUiThread {
            val lp = window.attributes
            lp.screenBrightness = when {
                frontFlashBurst -> 1.0f
                stealthDim -> 0.01f
                frontRingLight -> 0.95f
                else -> WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
            window.attributes = lp
        }
    }

    private fun hasCameraPerm(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    override fun onResume() {
        super.onResume()
        WearEventBus.isUiForeground = true
        orientationListener?.enable()
        hasCameraPermission = hasCameraPerm()
        if (hasCameraPermission) {
            cameraController.loadLatestGalleryMedia()
            wearBridge.sendState(cameraController.state.value)
            startPreviewStream()
        }
    }

    override fun onPause() {
        super.onPause()
        WearEventBus.isUiForeground = false
        orientationListener?.disable()
        applyScreenBrightness(false)
        wearBridge.stopStreaming()
    }

    override fun onDestroy() {
        super.onDestroy()
        orientationListener?.disable()
        cameraController.release()
        wearBridge.release()
    }
}
