package com.distantphoto.app.mobile.camera

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CaptureRequest
import android.media.ExifInterface
import android.media.MediaActionSound
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.PixelCopy
import android.view.Surface
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalZeroShutterLag
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.distantphoto.app.shared.CameraExtensionMode
import com.distantphoto.app.shared.CaptureEvent
import com.distantphoto.app.shared.CaptureMode
import com.distantphoto.app.shared.FlashMode
import com.distantphoto.app.shared.GridOverlayMode
import com.distantphoto.app.shared.LensFacing
import com.distantphoto.app.shared.PhotoAspectRatio
import com.distantphoto.app.shared.PhotoSubMode
import com.distantphoto.app.shared.PreviewQuality
import com.distantphoto.app.shared.RemoteCameraState
import com.distantphoto.app.shared.SlowMoSpeed
import com.distantphoto.app.shared.TimelapseSpeed
import com.distantphoto.app.shared.VideoFps
import com.distantphoto.app.shared.VideoQualityPreset
import com.distantphoto.app.shared.VideoStabilizationMode
import com.distantphoto.app.shared.VideoSubMode
import com.distantphoto.app.shared.WhiteBalancePreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.roundToInt

data class FocusReticleEvent(
    val nx: Float,
    val ny: Float,
    val locked: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis(),
)

private enum class DiscreteBackLens { MAIN, ULTRA_WIDE, TELEPHOTO, MACRO }

class CameraController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onStateChanged: (RemoteCameraState) -> Unit,
    private val onCaptureEvent: (CaptureEvent) -> Unit,
    private val onThumbnailReady: (ByteArray) -> Unit,
) {
    private val mainExecutor = ContextCompat.getMainExecutor(context)
    private val shutterSound = runCatching { MediaActionSound() }.getOrNull()
    private val specialVideoRecorder = SpecialVideoRecorder(context)
    private val highResRawCapture = HighResRawCapture(context)

    private val pixelCopyThread = HandlerThread("DistantPhotoPixelCopy").apply { start() }
    private val pixelCopyHandler = Handler(pixelCopyThread.looper)
    private var reusableCopyBitmap: Bitmap? = null
    private val jpegBuffer = ByteArrayOutputStream(24 * 1024)

    private val _state = MutableStateFlow(
        RemoteCameraState(
            phoneName = Build.MODEL.ifBlank { "Android" },
        )
    )
    val state: StateFlow<RemoteCameraState> = _state.asStateFlow()

    private val _lastThumbnail = MutableStateFlow<Bitmap?>(null)
    val lastThumbnail: StateFlow<Bitmap?> = _lastThumbnail.asStateFlow()

    private val _lastMediaUri = MutableStateFlow<Uri?>(null)
    val lastMediaUri: StateFlow<Uri?> = _lastMediaUri.asStateFlow()

    private val _lastMediaIsVideo = MutableStateFlow(false)
    val lastMediaIsVideo: StateFlow<Boolean> = _lastMediaIsVideo.asStateFlow()

    private val _shutterFlashTick = MutableStateFlow(0L)
    val shutterFlashTick: StateFlow<Long> = _shutterFlashTick.asStateFlow()

    private val _frontScreenFlashActive = MutableStateFlow(false)
    val frontScreenFlashActive: StateFlow<Boolean> = _frontScreenFlashActive.asStateFlow()

    private val _focusReticle = MutableStateFlow<FocusReticleEvent?>(null)
    val focusReticle: StateFlow<FocusReticleEvent?> = _focusReticle.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _exposureIndex = MutableStateFlow(0)
    val exposureIndex: StateFlow<Int> = _exposureIndex.asStateFlow()

    private val _exposureRange = MutableStateFlow(0..0)
    val exposureRange: StateFlow<IntRange> = _exposureRange.asStateFlow()

    private val _isSpecialSurfaceActive = MutableStateFlow(false)
    val isSpecialSurfaceActive: StateFlow<Boolean> = _isSpecialSurfaceActive.asStateFlow()

    private var cameraProvider: ProcessCameraProvider? = null
    private var extensionsManager: ExtensionsManager? = null
    private var lifecycleOwner: LifecycleOwner? = null
    private var previewView: PreviewView? = null
    private var specialSurfaceView: SurfaceView? = null

    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null

    private var discoveredLenses = DiscoveredLenses()
    private var probedHardware = ProbedCameraHardware(com.distantphoto.app.shared.CameraCapabilities())
    private var activeBackLens = DiscreteBackLens.MAIN
    private var deviceOrientationDeg: Int = 0

    private var countdownJob: Job? = null
    private var recordingTimerJob: Job? = null
    private var recordingAccumulatedMs: Long = 0L
    private var recordingResumeWallMs: Long = 0L
    private var intervalJob: Job? = null
    private var burstHoldJob: Job? = null
    private var toastJob: Job? = null

    @Volatile
    private var lastMotionSpeedRadSec: Float = 0f
    private var gyroListener: SensorEventListener? = null
    private var sensorManager: SensorManager? = null

    private fun startMotionMonitor() {
        if (gyroListener != null) return
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE) ?: return
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val gx = event.values[0]
                val gy = event.values[1]
                val gz = event.values[2]
                val mag = kotlin.math.sqrt((gx * gx + gy * gy + gz * gz).toDouble()).toFloat()
                lastMotionSpeedRadSec = max(mag, lastMotionSpeedRadSec * 0.82f)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorManager = sm
        gyroListener = listener
        sm.registerListener(listener, gyro, SensorManager.SENSOR_DELAY_UI)
    }

    private fun stopMotionMonitor() {
        gyroListener?.let { sensorManager?.unregisterListener(it) }
        gyroListener = null
    }

    fun attach(owner: LifecycleOwner, view: PreviewView) {
        lifecycleOwner = owner
        previewView = view
        startMotionMonitor()
        view.implementationMode = PreviewView.ImplementationMode.PERFORMANCE
        view.scaleType = PreviewView.ScaleType.FILL_CENTER

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            runCatching {
                val provider = providerFuture.get()
                cameraProvider = provider
                discoveredLenses = CameraCapabilityProbe.discoverLenses(context, provider)
                val extFuture = ExtensionsManager.getInstanceAsync(context, provider)
                extFuture.addListener({
                    extensionsManager = runCatching { extFuture.get() }.getOrNull()
                    bindCamera()
                }, mainExecutor)
            }.onFailure { e ->
                Log.e(TAG, "Failed to initialize CameraProvider", e)
                showToast("Camera error: ${e.message}")
            }
        }, mainExecutor)
    }

    fun attachSpecialSurfaceView(sv: SurfaceView?) {
        specialSurfaceView = sv
    }

    fun setDeviceOrientation(degrees: Int) {
        deviceOrientationDeg = degrees
        val targetRot = when (((degrees + 45) / 90 * 90) % 360) {
            90 -> Surface.ROTATION_270
            180 -> Surface.ROTATION_180
            270 -> Surface.ROTATION_90
            else -> Surface.ROTATION_0
        }
        imageCapture?.targetRotation = targetRot
        videoCapture?.targetRotation = targetRot

        val snappedPreviewRot = when {
            degrees in 60..120 -> -90
            degrees in 240..300 -> 90
            degrees in 150..210 -> 180
            degrees >= 330 || degrees <= 30 -> 0
            else -> _state.value.previewRotationDeg
        }
        if (snappedPreviewRot != _state.value.previewRotationDeg) {
            updateState { it.copy(previewRotationDeg = snappedPreviewRot) }
        }
    }

    fun updateStreamFps(fps: Int) {
        if (_state.value.streamFps != fps) {
            _state.update { it.copy(streamFps = fps) }
        }
    }

    private fun emitState(newState: RemoteCameraState) {
        _state.value = newState
        onStateChanged(newState)
    }

    private fun updateState(transform: (RemoteCameraState) -> RemoteCameraState) {
        emitState(transform(_state.value))
    }

    private fun playSound(soundId: Int) {
        if (_state.value.shutterSoundEnabled) {
            runCatching { shutterSound?.play(soundId) }
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun selectorForCameraId(cameraId: String?, fallback: CameraSelector): CameraSelector {
        if (cameraId == null) return fallback
        return CameraSelector.Builder()
            .addCameraFilter { infos ->
                val matched = infos.filter {
                    runCatching { Camera2CameraInfo.from(it).cameraId == cameraId }.getOrDefault(false)
                }
                matched.ifEmpty { infos }
            }
            .build()
    }

    private fun activeCameraId(): String {
        if (_state.value.lensFacing == LensFacing.FRONT) {
            return discoveredLenses.frontId ?: "1"
        }
        return when (activeBackLens) {
            DiscreteBackLens.ULTRA_WIDE -> discoveredLenses.ultraWideBackId ?: discoveredLenses.mainBackId ?: "0"
            DiscreteBackLens.TELEPHOTO -> discoveredLenses.telephotoBackId ?: discoveredLenses.mainBackId ?: "0"
            DiscreteBackLens.MACRO -> discoveredLenses.macroBackId ?: discoveredLenses.ultraWideBackId ?: discoveredLenses.mainBackId ?: "0"
            DiscreteBackLens.MAIN -> discoveredLenses.mainBackId ?: "0"
        }
    }

    private fun querySupportedExtensions(baseSelector: CameraSelector): List<CameraExtensionMode> {
        val extMgr = extensionsManager ?: return listOf(CameraExtensionMode.NONE)
        val list = mutableListOf(CameraExtensionMode.NONE)
        val candidates = listOf(
            CameraExtensionMode.AUTO to ExtensionMode.AUTO,
            CameraExtensionMode.HDR to ExtensionMode.HDR,
            CameraExtensionMode.NIGHT to ExtensionMode.NIGHT,
            CameraExtensionMode.BOKEH to ExtensionMode.BOKEH,
        )
        for ((mode, extInt) in candidates) {
            if (runCatching { extMgr.isExtensionAvailable(baseSelector, extInt) }.getOrDefault(false)) {
                list.add(mode)
            }
        }
        return list
    }

    private fun toCameraXExtension(mode: CameraExtensionMode): Int = when (mode) {
        CameraExtensionMode.NONE -> ExtensionMode.NONE
        CameraExtensionMode.AUTO -> ExtensionMode.AUTO
        CameraExtensionMode.HDR -> ExtensionMode.HDR
        CameraExtensionMode.NIGHT -> ExtensionMode.NIGHT
        CameraExtensionMode.BOKEH -> ExtensionMode.BOKEH
    }

    @OptIn(ExperimentalCamera2Interop::class, ExperimentalZeroShutterLag::class)
    fun bindCamera() {
        if (specialVideoRecorder.isRecording) return
        val provider = cameraProvider ?: return
        val owner = lifecycleOwner ?: return
        val view = previewView ?: return

        val cur = _state.value
        val isBack = cur.lensFacing == LensFacing.BACK
        if (!isBack) activeBackLens = DiscreteBackLens.MAIN

        val camId = activeCameraId()
        probedHardware = CameraCapabilityProbe.probeActiveCamera(context, camId, cur.lensFacing, discoveredLenses)
        val caps = probedHardware.capabilities

        val defaultSelector = if (isBack) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
        val lensSelector = selectorForCameraId(camId, defaultSelector)

        val availableExts = if (cur.mode == CaptureMode.PHOTO) {
            querySupportedExtensions(lensSelector)
        } else {
            listOf(CameraExtensionMode.NONE)
        }

        val activeExt = when {
            cur.mode != CaptureMode.PHOTO -> CameraExtensionMode.NONE
            availableExts.contains(cur.extensionMode) && cur.extensionMode != CameraExtensionMode.NONE -> cur.extensionMode
            // Automatically use native vendor/Google AI ISP pipeline (ExtensionMode.AUTO) when available!
            cur.aiEnhanceEnabled && cur.photoSubMode == PhotoSubMode.STANDARD && availableExts.contains(CameraExtensionMode.AUTO) ->
                CameraExtensionMode.AUTO
            else -> CameraExtensionMode.NONE
        }

        val finalSelector = if (activeExt != CameraExtensionMode.NONE && extensionsManager != null) {
            val extInt = toCameraXExtension(activeExt)
            if (runCatching { extensionsManager!!.isExtensionAvailable(lensSelector, extInt) }.getOrDefault(false)) {
                extensionsManager!!.getExtensionEnabledCameraSelector(lensSelector, extInt)
            } else lensSelector
        } else lensSelector

        // Clamp active settings to what THIS device & lens actually support!
        var effectiveVideoQuality = if (caps.supportedVideoQualities.contains(cur.videoQuality)) {
            cur.videoQuality
        } else {
            caps.supportedVideoQualities.lastOrNull() ?: VideoQualityPreset.FHD
        }
        var effectiveVideoFps = if (caps.supportedVideoFps.contains(cur.videoFps)) {
            cur.videoFps
        } else {
            caps.supportedVideoFps.lastOrNull() ?: VideoFps.FPS_30
        }
        var effectiveVideoStab = when {
            !caps.supportsVideoStab -> VideoStabilizationMode.OFF
            cur.videoStabilization == VideoStabilizationMode.ULTRA && !caps.supportsPreviewStab -> VideoStabilizationMode.STANDARD
            else -> cur.videoStabilization
        }
        val effectiveSlowMo = if (caps.supportedSlowMoSpeeds.contains(cur.slowMoSpeed)) {
            cur.slowMoSpeed
        } else {
            caps.supportedSlowMoSpeeds.firstOrNull() ?: SlowMoSpeed.FPS_120
        }
        val effectiveFlash = if (!caps.hasFlash) FlashMode.OFF else cur.flashMode
        val effectiveRaw = cur.rawDngEnabled && caps.supportsRawDng
        val effectivePhotoSub = if (cur.photoSubMode == PhotoSubMode.PRO && !caps.supportsManualPro) {
            PhotoSubMode.STANDARD
        } else cur.photoSubMode
        val effectiveVideoSub = if (cur.videoSubMode == VideoSubMode.SLOW_MOTION && caps.supportedSlowMoSpeeds.isEmpty()) {
            VideoSubMode.STANDARD
        } else cur.videoSubMode

        val validResIds = caps.photoResolutions.map { it.id }.toSet()
        val effectiveResId = if (validResIds.contains(cur.selectedResolutionId)) cur.selectedResolutionId else "AUTO"
        val maxMpStr = if (caps.supportsUltraHighRes && caps.ultraHighResMp > 0) {
            "${caps.ultraHighResMp} MP"
        } else {
            caps.photoResolutions.firstOrNull()?.mpLabel ?: "Max"
        }

        try {
            provider.unbindAll()

            val boundCamera: Camera = if (cur.mode == CaptureMode.PHOTO) {
                val preview = Preview.Builder()
                    .build()
                    .also { it.surfaceProvider = view.surfaceProvider }

                val chosenResOption = caps.photoResolutions.firstOrNull { it.id == effectiveResId && !it.isUltraHighRes }
                val resStrategy = if (chosenResOption != null && chosenResOption.width > 0 && chosenResOption.height > 0) {
                    ResolutionStrategy(
                        Size(chosenResOption.width, chosenResOption.height),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    )
                } else {
                    ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY
                }

                // Use MINIMIZE_LATENCY for instant shutter response in standard/portrait/pro photos!
                // (Only use slower MAXIMIZE_QUALITY for Night & HDR where multi-frame quality beats speed.)
                val captureMode = when {
                    effectivePhotoSub == PhotoSubMode.NIGHT || effectivePhotoSub == PhotoSubMode.HDR ->
                        ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                    else ->
                        ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                }

                val captureBuilder = ImageCapture.Builder()
                    .setCaptureMode(captureMode)
                    .setJpegQuality(if (cur.highResMode) 100 else 92)
                    .setFlashMode(toImageCaptureFlash(effectiveFlash))
                    .setResolutionSelector(ResolutionSelector.Builder().setResolutionStrategy(resStrategy).build())

                if (activeExt == CameraExtensionMode.NONE) {
                    val ext = Camera2Interop.Extender(captureBuilder)
                    ext.setCaptureRequestOption(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE, CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON)
                    // Only force heavy HIGH_QUALITY ISP passes in slow modes (Night/HDR);
                    // forcing them in ZSL/standard mode disables hardware Zero-Shutter-Lag on Qualcomm HALs!
                    if (captureMode == ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY) {
                        ext.setCaptureRequestOption(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_HIGH_QUALITY)
                        ext.setCaptureRequestOption(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY)
                        ext.setCaptureRequestOption(CaptureRequest.TONEMAP_MODE, CaptureRequest.TONEMAP_MODE_HIGH_QUALITY)
                    } else {
                        ext.setCaptureRequestOption(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_FAST)
                        ext.setCaptureRequestOption(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_FAST)
                    }
                    if (effectivePhotoSub == PhotoSubMode.HDR) {
                        ext.setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_USE_SCENE_MODE)
                        ext.setCaptureRequestOption(CaptureRequest.CONTROL_SCENE_MODE, CaptureRequest.CONTROL_SCENE_MODE_HDR)
                    } else if (effectivePhotoSub == PhotoSubMode.MACRO) {
                        ext.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_MACRO)
                    }
                }

                val ic = captureBuilder.build()
                imageCapture = ic
                videoCapture = null
                setDeviceOrientation(deviceOrientationDeg)
                val cam = provider.bindToLifecycle(owner, finalSelector, preview, ic)
                Log.d(TAG, "Bound PHOTO mode=$captureMode zslSupported=${cam.cameraInfo.isZslSupported}")
                cam
            } else {
                val qualitySelector = when (effectiveVideoQuality) {
                    VideoQualityPreset.UHD -> QualitySelector.fromOrderedList(
                        listOf(Quality.UHD, Quality.FHD, Quality.HD),
                        FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)
                    )
                    VideoQualityPreset.FHD -> QualitySelector.fromOrderedList(
                        listOf(Quality.FHD, Quality.HD),
                        FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)
                    )
                    VideoQualityPreset.HD -> QualitySelector.fromOrderedList(
                        listOf(Quality.HD, Quality.FHD),
                        FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                    )
                }
                val recorder = Recorder.Builder().setQualitySelector(qualitySelector).build()

                val desiredFps = when (effectiveVideoSub) {
                    VideoSubMode.STANDARD -> effectiveVideoFps.fps
                    VideoSubMode.SLOW_MOTION -> if (caps.supportedVideoFps.contains(VideoFps.FPS_60)) 60 else 30
                    VideoSubMode.TIMELAPSE -> 30
                }
                val targetRange = Range(desiredFps, desiredFps)
                val usePreviewStab = effectiveVideoSub == VideoSubMode.STANDARD && effectiveVideoStab == VideoStabilizationMode.ULTRA
                val useVideoStab = effectiveVideoSub == VideoSubMode.STANDARD && effectiveVideoStab != VideoStabilizationMode.OFF

                fun buildPreview(fpsRange: Range<Int>?, previewStab: Boolean, stabMode: VideoStabilizationMode): Preview {
                    val builder = Preview.Builder()
                        .setResolutionSelector(
                            ResolutionSelector.Builder()
                                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                                .build()
                        )
                        .apply {
                            if (fpsRange != null) setTargetFrameRate(fpsRange)
                            if (previewStab) setPreviewStabilizationEnabled(true)
                        }
                    val ext = Camera2Interop.Extender(builder)
                    ext.setCaptureRequestOption(CaptureRequest.CONTROL_CAPTURE_INTENT, CaptureRequest.CONTROL_CAPTURE_INTENT_VIDEO_RECORD)
                    if (fpsRange != null) ext.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, fpsRange)
                    val cam2Stab = when (stabMode) {
                        VideoStabilizationMode.OFF -> CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
                        VideoStabilizationMode.STANDARD -> CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
                        VideoStabilizationMode.ULTRA -> CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION
                    }
                    ext.setCaptureRequestOption(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, cam2Stab)
                    return builder.build().also { it.surfaceProvider = view.surfaceProvider }
                }

                fun buildVideoCapture(fpsRange: Range<Int>?, videoStab: Boolean): VideoCapture<Recorder> {
                    val builder = VideoCapture.Builder(recorder).apply {
                        if (fpsRange != null) setTargetFrameRate(fpsRange)
                        setVideoStabilizationEnabled(videoStab)
                    }
                    if (fpsRange != null) {
                        Camera2Interop.Extender(builder).setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, fpsRange)
                    }
                    return builder.build()
                }

                imageCapture = null
                try {
                    val p = buildPreview(targetRange, usePreviewStab, effectiveVideoStab)
                    val vc = buildVideoCapture(targetRange, useVideoStab)
                    videoCapture = vc
                    setDeviceOrientation(deviceOrientationDeg)
                    provider.bindToLifecycle(owner, finalSelector, p, vc)
                } catch (_: Exception) {
                    provider.unbindAll()
                    try {
                        val relaxedStab = if (usePreviewStab) VideoStabilizationMode.STANDARD else VideoStabilizationMode.OFF
                        effectiveVideoStab = relaxedStab
                        val p = buildPreview(targetRange, false, relaxedStab)
                        val vc = buildVideoCapture(targetRange, relaxedStab != VideoStabilizationMode.OFF)
                        videoCapture = vc
                        provider.bindToLifecycle(owner, finalSelector, p, vc)
                    } catch (_: Exception) {
                        provider.unbindAll()
                        effectiveVideoFps = VideoFps.FPS_30
                        effectiveVideoQuality = VideoQualityPreset.FHD
                        val p = buildPreview(Range(30, 30), false, VideoStabilizationMode.OFF)
                        val vc = buildVideoCapture(Range(30, 30), false)
                        videoCapture = vc
                        provider.bindToLifecycle(owner, finalSelector, p, vc)
                    }
                }
            }

            camera = boundCamera
            applyTorchIfNeeded(boundCamera, effectiveFlash)

            val expState = boundCamera.cameraInfo.exposureState
            if (expState.isExposureCompensationSupported) {
                val range = expState.exposureCompensationRange
                _exposureRange.value = range.lower..range.upper
                _exposureIndex.value = expState.exposureCompensationIndex
            } else {
                _exposureRange.value = 0..0
                _exposureIndex.value = 0
            }

            if (cur.mode == CaptureMode.PHOTO && effectivePhotoSub == PhotoSubMode.PRO) {
                applyProControlsToCamera(boundCamera, cur)
            }

            val zoomState = boundCamera.cameraInfo.zoomState.value
            val hwMinZ = zoomState?.minZoomRatio ?: 1.0f
            val hwMaxZ = (zoomState?.maxZoomRatio ?: 10.0f).coerceAtMost(10.0f)
            val reportedMinZ = if (isBack && discoveredLenses.ultraWideBackId != null) 0.5f else hwMinZ
            val effectiveZoom = when {
                isBack && activeBackLens == DiscreteBackLens.ULTRA_WIDE && discoveredLenses.ultraWideBackId != null -> {
                    boundCamera.cameraControl.setZoomRatio(1.0f)
                    0.5f
                }
                isBack && activeBackLens == DiscreteBackLens.TELEPHOTO && discoveredLenses.telephotoBackId != null -> {
                    boundCamera.cameraControl.setZoomRatio(1.0f)
                    discoveredLenses.telephotoZoomRatio
                }
                else -> {
                    val clampedHw = cur.zoomRatio.coerceIn(hwMinZ, hwMaxZ)
                    boundCamera.cameraControl.setZoomRatio(clampedHw)
                    clampedHw
                }
            }

            updateState {
                it.copy(
                    photoSubMode = effectivePhotoSub,
                    videoSubMode = effectiveVideoSub,
                    flashMode = effectiveFlash,
                    rawDngEnabled = effectiveRaw,
                    selectedResolutionId = effectiveResId,
                    maxMpLabel = maxMpStr,
                    extensionMode = activeExt,
                    availableExtensions = availableExts,
                    videoQuality = effectiveVideoQuality,
                    videoFps = effectiveVideoFps,
                    videoStabilization = effectiveVideoStab,
                    slowMoSpeed = effectiveSlowMo,
                    aeAfLocked = false,
                    minZoomRatio = reportedMinZ,
                    maxZoomRatio = hwMaxZ,
                    zoomRatio = effectiveZoom,
                    capabilities = caps,
                    cameraReady = true,
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "bindCamera failed", e)
            showToast("Camera open failed")
            onCaptureEvent(CaptureEvent(CaptureEvent.Kind.ERROR, "Camera error"))
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun applyProControlsToCamera(cam: Camera?, st: RemoteCameraState) {
        if (cam == null) return
        val caps = probedHardware.capabilities
        val cam2Control = Camera2CameraControl.from(cam.cameraControl)
        val builder = CaptureRequestOptions.Builder()

        val manualAe = st.proIso > 0 || st.proShutterNs > 0L
        if (manualAe && caps.supportsManualPro) {
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            val iso = if (st.proIso > 0) st.proIso.coerceIn(caps.isoMin, caps.isoMax) else 200.coerceIn(caps.isoMin, caps.isoMax)
            val expNs = if (st.proShutterNs > 0L) st.proShutterNs.coerceIn(caps.exposureMinNs, caps.exposureMaxNs) else 16_666_666L
            builder.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, iso)
            builder.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, expNs)
        } else {
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, st.aeAfLocked)
        }

        val awbMode = when (st.proWb) {
            WhiteBalancePreset.AUTO -> CaptureRequest.CONTROL_AWB_MODE_AUTO
            WhiteBalancePreset.DAYLIGHT -> CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
            WhiteBalancePreset.CLOUDY -> CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
            WhiteBalancePreset.INCANDESCENT -> CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT
            WhiteBalancePreset.FLUORESCENT -> CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT
        }
        builder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, awbMode)

        if (st.proFocusDistance >= 0f) {
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            builder.setCaptureRequestOption(
                CaptureRequest.LENS_FOCUS_DISTANCE,
                st.proFocusDistance.coerceIn(0f, caps.maxFocusDiopters)
            )
        } else {
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
        }

        cam2Control.setCaptureRequestOptions(builder.build())
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun clearProControls(cam: Camera?) {
        if (cam == null) return
        Camera2CameraControl.from(cam.cameraControl).clearCaptureRequestOptions()
    }

    private fun toImageCaptureFlash(mode: FlashMode): Int = when (mode) {
        FlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
        FlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
        FlashMode.ON -> ImageCapture.FLASH_MODE_ON
        FlashMode.TORCH -> ImageCapture.FLASH_MODE_OFF
    }

    private fun applyTorchIfNeeded(cam: Camera?, mode: FlashMode) {
        if (cam == null) return
        if (cam.cameraInfo.hasFlashUnit()) {
            cam.cameraControl.enableTorch(mode == FlashMode.TORCH)
        }
    }

    fun setMode(mode: CaptureMode) {
        if (_state.value.isRecording) stopAnyVideoRecording()
        stopIntervalometer()
        stopBurstHold()
        cancelCountdown()
        if (_state.value.mode == mode) return
        val nextFlash = if (mode == CaptureMode.VIDEO && _state.value.flashMode != FlashMode.TORCH) {
            FlashMode.OFF
        } else if (mode == CaptureMode.PHOTO && _state.value.flashMode == FlashMode.TORCH) {
            FlashMode.AUTO
        } else {
            _state.value.flashMode
        }
        updateState { it.copy(mode = mode, flashMode = nextFlash, aeAfLocked = false) }
        bindCamera()
    }

    fun setPhotoSubMode(subMode: PhotoSubMode) {
        if (_state.value.isRecording) stopAnyVideoRecording()
        stopIntervalometer()
        stopBurstHold()
        cancelCountdown()

        val wasPro = _state.value.photoSubMode == PhotoSubMode.PRO
        val wasMacro = _state.value.photoSubMode == PhotoSubMode.MACRO
        val needModeSwitch = _state.value.mode != CaptureMode.PHOTO
        if (!needModeSwitch && _state.value.photoSubMode == subMode) return

        // Super Macro lens priority:
        // 1) Dedicated physical Macro camera (Xiaomi / Samsung A / OnePlus Nord / Motorola) -> native 1.0x
        // 2) Close-focus Ultra-Wide lens (Fairphone 6 / Pixel Pro / Galaxy S Ultra) -> cropped 0.85x
        // 3) Main camera fallback -> 2.0x + CONTROL_AF_MODE_MACRO
        val hasDedicatedMacro = discoveredLenses.macroBackId != null
        val hasUwMacro = !hasDedicatedMacro && discoveredLenses.ultraWideBackId != null
        val macroLensChange = (subMode == PhotoSubMode.MACRO || wasMacro) &&
            _state.value.lensFacing == LensFacing.BACK && (hasDedicatedMacro || hasUwMacro)
        if (subMode == PhotoSubMode.MACRO && _state.value.lensFacing == LensFacing.BACK) {
            activeBackLens = when {
                hasDedicatedMacro -> DiscreteBackLens.MACRO
                hasUwMacro -> DiscreteBackLens.ULTRA_WIDE
                else -> DiscreteBackLens.MAIN
            }
        } else if (wasMacro && subMode != PhotoSubMode.MACRO &&
            (activeBackLens == DiscreteBackLens.MACRO || activeBackLens == DiscreteBackLens.ULTRA_WIDE)
        ) {
            activeBackLens = DiscreteBackLens.MAIN
        }

        val nextZoom = when {
            subMode == PhotoSubMode.MACRO && _state.value.lensFacing == LensFacing.BACK -> when {
                hasDedicatedMacro -> 1.0f
                hasUwMacro -> 0.85f
                else -> 2.0f
            }
            wasMacro && subMode != PhotoSubMode.MACRO -> 1.0f
            subMode == PhotoSubMode.PORTRAIT && _state.value.lensFacing == LensFacing.BACK && _state.value.zoomRatio < 1.5f -> 2.0f
            _state.value.photoSubMode == PhotoSubMode.PORTRAIT && subMode != PhotoSubMode.PORTRAIT && _state.value.zoomRatio == 2.0f -> 1.0f
            else -> _state.value.zoomRatio
        }

        if (wasPro && subMode != PhotoSubMode.PRO) clearProControls(camera)

        updateState {
            it.copy(
                mode = CaptureMode.PHOTO,
                photoSubMode = subMode,
                zoomRatio = nextZoom,
            )
        }

        if (needModeSwitch || macroLensChange || subMode == PhotoSubMode.MACRO || wasMacro ||
            subMode == PhotoSubMode.HDR || _state.value.photoSubMode == PhotoSubMode.HDR
        ) {
            bindCamera()
        } else if (subMode == PhotoSubMode.PRO) {
            applyProControlsToCamera(camera, _state.value)
        } else {
            setZoom(nextZoom)
        }
    }

    fun setVideoSubMode(subMode: VideoSubMode) {
        if (_state.value.isRecording) stopAnyVideoRecording()
        stopIntervalometer()
        stopBurstHold()
        cancelCountdown()

        if (subMode == VideoSubMode.SLOW_MOTION && _state.value.capabilities.supportedSlowMoSpeeds.isEmpty()) {
            return
        }
        val needSwitch = _state.value.mode != CaptureMode.VIDEO
        if (!needSwitch && _state.value.videoSubMode == subMode) return
        val nextFlash = if (_state.value.flashMode == FlashMode.TORCH) FlashMode.TORCH else FlashMode.OFF
        updateState { it.copy(mode = CaptureMode.VIDEO, videoSubMode = subMode, flashMode = nextFlash) }
        bindCamera()
    }

    fun setHighResMode(enabled: Boolean) {
        if (_state.value.highResMode == enabled) return
        val nextResId = if (enabled && _state.value.capabilities.supportsUltraHighRes) {
            "ULTRA_HIGH_RES"
        } else if (!enabled && _state.value.selectedResolutionId == "ULTRA_HIGH_RES") {
            "AUTO"
        } else {
            _state.value.selectedResolutionId
        }
        updateState { it.copy(highResMode = enabled, selectedResolutionId = nextResId) }
        if (_state.value.mode == CaptureMode.PHOTO) bindCamera()
    }

    fun setPhotoResolution(resolutionId: String) {
        val isUhr = resolutionId == "ULTRA_HIGH_RES"
        updateState {
            it.copy(
                selectedResolutionId = resolutionId,
                highResMode = if (isUhr) true else it.highResMode,
                photoAspectRatio = if (isUhr) PhotoAspectRatio.RATIO_4_3 else it.photoAspectRatio,
            )
        }
        if (_state.value.mode == CaptureMode.PHOTO) {
            bindCamera()
        }
        if (isUhr) {
            val mp = _state.value.capabilities.ultraHighResMp.takeIf { it > 0 } ?: 50
            val suffix = if (probedHardware.nativeUltraHighResSize != null) "4:3" else "Super-Res · 4:3"
            showToast("$mp MP · $suffix")
        }
    }

    fun setRawDng(enabled: Boolean) {
        if (enabled && !_state.value.capabilities.supportsRawDng) return
        updateState { it.copy(rawDngEnabled = enabled) }
    }

    fun setAiEnhance(enabled: Boolean) {
        updateState { it.copy(aiEnhanceEnabled = enabled) }
    }

    fun setSuperNightMode(enabled: Boolean) {
        updateState { it.copy(superNightMode = enabled) }
    }

    fun setAspectRatio(ratio: PhotoAspectRatio) {
        updateState { it.copy(photoAspectRatio = ratio) }
    }

    fun setGridMode(grid: GridOverlayMode) {
        updateState { it.copy(gridMode = grid) }
    }

    fun setMirrorSelfie(enabled: Boolean) {
        updateState { it.copy(mirrorSelfie = enabled) }
    }

    fun setShutterSound(enabled: Boolean) {
        updateState { it.copy(shutterSoundEnabled = enabled) }
    }

    fun setSlowMoSpeed(speed: SlowMoSpeed) {
        if (_state.value.isRecording) return
        if (!_state.value.capabilities.supportedSlowMoSpeeds.contains(speed)) return
        updateState { it.copy(slowMoSpeed = speed) }
    }

    fun setTimelapseSpeed(speed: TimelapseSpeed) {
        if (_state.value.isRecording) return
        updateState { it.copy(timelapseSpeed = speed) }
    }

    fun setIntervalConfig(seconds: Int, totalCount: Int) {
        if (_state.value.isIntervalRunning) return
        updateState {
            it.copy(
                intervalSeconds = seconds.coerceIn(1, 30),
                intervalTotalCount = totalCount.coerceAtLeast(0),
            )
        }
    }

    fun setProIso(iso: Int) {
        updateState { it.copy(proIso = iso) }
        applyProControlsToCamera(camera, _state.value)
    }

    fun setProShutterNs(ns: Long) {
        updateState { it.copy(proShutterNs = ns) }
        applyProControlsToCamera(camera, _state.value)
    }

    fun setProWb(wb: WhiteBalancePreset) {
        updateState { it.copy(proWb = wb) }
        applyProControlsToCamera(camera, _state.value)
    }

    fun setProFocusDistance(dist: Float) {
        updateState { it.copy(proFocusDistance = dist) }
        applyProControlsToCamera(camera, _state.value)
    }

    fun resetProControls() {
        updateState {
            it.copy(
                proIso = 0,
                proShutterNs = 0L,
                proWb = WhiteBalancePreset.AUTO,
                proFocusDistance = -1f,
                aeAfLocked = false,
            )
        }
        applyProControlsToCamera(camera, _state.value)
    }

    fun toggleLens() {
        if (_state.value.isRecording || !_state.value.capabilities.hasFrontCamera) return
        stopIntervalometer()
        stopBurstHold()
        cancelCountdown()
        val nextLens = if (_state.value.lensFacing == LensFacing.BACK) LensFacing.FRONT else LensFacing.BACK
        activeBackLens = DiscreteBackLens.MAIN
        updateState {
            it.copy(
                lensFacing = nextLens,
                zoomRatio = 1.0f,
                extensionMode = CameraExtensionMode.NONE,
                aeAfLocked = false,
            )
        }
        bindCamera()
    }

    fun cycleFlash() {
        val cur = _state.value
        if (!cur.capabilities.hasFlash) return
        val next = if (cur.mode == CaptureMode.VIDEO) {
            if (cur.flashMode == FlashMode.TORCH) FlashMode.OFF else FlashMode.TORCH
        } else {
            when (cur.flashMode) {
                FlashMode.AUTO -> FlashMode.ON
                FlashMode.ON -> FlashMode.TORCH
                FlashMode.TORCH -> FlashMode.OFF
                FlashMode.OFF -> FlashMode.AUTO
            }
        }
        setFlash(next)
    }

    fun setFlash(flash: FlashMode) {
        if (!_state.value.capabilities.hasFlash && flash != FlashMode.OFF) return
        imageCapture?.flashMode = toImageCaptureFlash(flash)
        applyTorchIfNeeded(camera, flash)
        updateState { it.copy(flashMode = flash) }
    }

    fun setTimer(seconds: Int) {
        val valid = if (seconds in listOf(0, 3, 5, 10)) seconds else 0
        cancelCountdown()
        updateState { it.copy(timerSeconds = valid) }
    }

    fun cycleTimer() {
        val next = when (_state.value.timerSeconds) {
            0 -> 3
            3 -> 5
            5 -> 10
            else -> 0
        }
        setTimer(next)
    }

    fun setZoom(ratio: Float) {
        val cur = _state.value
        val clamped = ratio.coerceIn(cur.minZoomRatio, cur.maxZoomRatio)
        val isBack = cur.lensFacing == LensFacing.BACK

        if (isBack && !cur.isRecording) {
            // Automatic Ultra-Wide discrete switch (< 0.85x)
            if (discoveredLenses.ultraWideBackId != null) {
                if (clamped < 0.85f && activeBackLens != DiscreteBackLens.ULTRA_WIDE) {
                    activeBackLens = DiscreteBackLens.ULTRA_WIDE
                    updateState { it.copy(zoomRatio = 0.5f) }
                    bindCamera()
                    return
                } else if (clamped >= 0.85f && activeBackLens == DiscreteBackLens.ULTRA_WIDE) {
                    activeBackLens = DiscreteBackLens.MAIN
                    updateState { it.copy(zoomRatio = clamped.coerceAtLeast(1.0f)) }
                    bindCamera()
                    return
                }
            }
            // Automatic Telephoto discrete switch (>= telephotoZoomRatio)
            if (discoveredLenses.telephotoBackId != null) {
                val teleZ = discoveredLenses.telephotoZoomRatio
                if (clamped >= teleZ && activeBackLens != DiscreteBackLens.TELEPHOTO) {
                    activeBackLens = DiscreteBackLens.TELEPHOTO
                    updateState { it.copy(zoomRatio = teleZ) }
                    bindCamera()
                    return
                } else if (clamped < teleZ && activeBackLens == DiscreteBackLens.TELEPHOTO) {
                    activeBackLens = DiscreteBackLens.MAIN
                    updateState { it.copy(zoomRatio = clamped.coerceAtLeast(1.0f)) }
                    bindCamera()
                    return
                }
            }
        }

        val hwRatio = when (activeBackLens) {
            DiscreteBackLens.ULTRA_WIDE -> (clamped / 0.5f).coerceIn(1.0f, 1.7f)
            DiscreteBackLens.TELEPHOTO -> (clamped / discoveredLenses.telephotoZoomRatio).coerceIn(1.0f, 4.0f)
            DiscreteBackLens.MACRO -> clamped.coerceIn(1.0f, 4.0f)
            DiscreteBackLens.MAIN -> clamped.coerceAtLeast(1.0f)
        }
        camera?.cameraControl?.setZoomRatio(hwRatio)
        updateState { it.copy(zoomRatio = clamped) }
    }

    fun adjustZoomByDelta(delta: Float) {
        val cur = _state.value
        // Smooth, controlled logarithmic zoom step for Watch crown & rotating bezel
        val factor = kotlin.math.exp(delta * 0.13).toFloat()
        setZoom((cur.zoomRatio * factor).coerceIn(cur.minZoomRatio, cur.maxZoomRatio))
    }

    fun setExtension(ext: CameraExtensionMode) {
        if (_state.value.isRecording || _state.value.mode != CaptureMode.PHOTO) return
        if (!_state.value.availableExtensions.contains(ext)) return
        if (_state.value.extensionMode == ext) return
        updateState { it.copy(extensionMode = ext) }
        bindCamera()
    }

    fun setVideoQuality(quality: VideoQualityPreset) {
        if (_state.value.isRecording) return
        if (!_state.value.capabilities.supportedVideoQualities.contains(quality)) return
        if (_state.value.videoQuality == quality) return
        updateState { it.copy(videoQuality = quality) }
        if (_state.value.mode == CaptureMode.VIDEO) bindCamera()
    }

    fun setVideoFps(fps: VideoFps) {
        if (_state.value.isRecording) return
        if (!_state.value.capabilities.supportedVideoFps.contains(fps)) return
        if (_state.value.videoFps == fps) return
        updateState { it.copy(videoFps = fps) }
        if (_state.value.mode == CaptureMode.VIDEO) bindCamera()
    }

    fun setVideoStabilization(stab: VideoStabilizationMode) {
        if (_state.value.isRecording) return
        if (stab != VideoStabilizationMode.OFF && !_state.value.capabilities.supportsVideoStab) return
        if (_state.value.videoStabilization == stab) return
        updateState { it.copy(videoStabilization = stab) }
        if (_state.value.mode == CaptureMode.VIDEO) bindCamera()
    }

    fun setRecordAudio(enabled: Boolean) {
        updateState { it.copy(recordAudio = enabled) }
    }

    fun setPreviewQuality(quality: PreviewQuality) {
        updateState { it.copy(previewQuality = quality) }
    }

    fun setStealthDim(enabled: Boolean) {
        updateState { it.copy(stealthDimScreen = enabled) }
    }

    fun setExposureCompensation(index: Int) {
        val cam = camera ?: return
        val range = _exposureRange.value
        if (range.first == 0 && range.last == 0) return
        val clamped = index.coerceIn(range.first, range.last)
        cam.cameraControl.setExposureCompensationIndex(clamped)
        _exposureIndex.value = clamped
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun focusAtNormalized(nx: Float, ny: Float) {
        val view = previewView ?: return
        val cam = camera ?: return
        if (_state.value.aeAfLocked) {
            unlockAeAf()
        }
        val x = nx.coerceIn(0.05f, 0.95f) * view.width
        val y = ny.coerceIn(0.05f, 0.95f) * view.height
        val point = view.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(4, TimeUnit.SECONDS)
            .build()
        cam.cameraControl.startFocusAndMetering(action)
        _focusReticle.value = FocusReticleEvent(nx, ny, locked = false)
        onCaptureEvent(CaptureEvent(CaptureEvent.Kind.FOCUS_TRIGGERED))
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun lockAeAfAtNormalized(nx: Float, ny: Float) {
        val view = previewView ?: return
        val cam = camera ?: return
        val x = nx.coerceIn(0.05f, 0.95f) * view.width
        val y = ny.coerceIn(0.05f, 0.95f) * view.height
        val point = view.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .disableAutoCancel()
            .build()
        cam.cameraControl.startFocusAndMetering(action)
        Camera2CameraControl.from(cam.cameraControl).addCaptureRequestOptions(
            CaptureRequestOptions.Builder()
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, true)
                .build()
        )
        updateState { it.copy(aeAfLocked = true) }
        _focusReticle.value = FocusReticleEvent(nx, ny, locked = true)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun unlockAeAf() {
        val cam = camera
        if (cam != null) {
            cam.cameraControl.cancelFocusAndMetering()
            Camera2CameraControl.from(cam.cameraControl).addCaptureRequestOptions(
                CaptureRequestOptions.Builder()
                    .setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, false)
                    .build()
            )
        }
        if (_state.value.aeAfLocked) {
            updateState { it.copy(aeAfLocked = false) }
        }
        _focusReticle.value = null
    }

    /**
     * Long-press on Photo shutter button -> continuous burst capture until finger lifts!
     */
    fun startBurstHold() {
        val cur = _state.value
        if (cur.mode != CaptureMode.PHOTO || cur.isBurstHolding || cur.isIntervalRunning || cur.isCapturingPhoto) return
        burstHoldJob?.cancel()
        updateState { it.copy(isBurstHolding = true, burstHoldCount = 0) }
        burstHoldJob = scope.launch(Dispatchers.Main) {
            var count = 0
            while (isActive && _state.value.isBurstHolding) {
                count++
                updateState { it.copy(burstHoldCount = count) }
                val ok = suspendCancellableCoroutine<Boolean> { cont ->
                    captureStandardDirectPhoto(silentToast = true) {
                        if (cont.isActive) cont.resume(true)
                    }
                }
                if (!ok) break
                delay(140L)
            }
            val finalCount = count
            updateState { it.copy(isBurstHolding = false, burstHoldCount = 0) }
            if (finalCount > 0) {
                showToast("×$finalCount")
            }
        }
    }

    fun stopBurstHold() {
        if (!_state.value.isBurstHolding) return
        updateState { it.copy(isBurstHolding = false) }
    }

    fun toggleVideoPause() {
        val rec = activeRecording ?: return
        if (!_state.value.isRecording) return
        if (_state.value.isVideoPaused) {
            rec.resume()
        } else {
            rec.pause()
        }
    }

    fun triggerShutter() {
        val cur = _state.value
        if (cur.countdownRemaining > 0) {
            cancelCountdown()
            return
        }
        if (cur.isIntervalRunning) {
            stopIntervalometer()
            return
        }
        if (cur.mode == CaptureMode.VIDEO && cur.isRecording) {
            stopAnyVideoRecording()
            return
        }
        if (cur.isCapturingPhoto) return

        val delaySec = cur.timerSeconds
        if (delaySec > 0) {
            startCountdown(delaySec) { executeCaptureNow() }
        } else {
            executeCaptureNow()
        }
    }

    private fun startCountdown(seconds: Int, onComplete: () -> Unit) {
        countdownJob?.cancel()
        countdownJob = scope.launch(Dispatchers.Main) {
            for (rem in seconds downTo 1) {
                updateState { it.copy(countdownRemaining = rem) }
                delay(1000L)
            }
            updateState { it.copy(countdownRemaining = 0) }
            onComplete()
        }
    }

    fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        if (_state.value.countdownRemaining != 0) {
            updateState { it.copy(countdownRemaining = 0) }
        }
    }

    private fun executeCaptureNow() {
        val cur = _state.value
        if (cur.mode == CaptureMode.PHOTO) {
            when {
                cur.rawDngEnabled && cur.capabilities.supportsRawDng &&
                    (cur.photoSubMode == PhotoSubMode.PRO || cur.photoSubMode == PhotoSubMode.STANDARD) ->
                    captureRawDngPhoto()

                cur.selectedResolutionId == "ULTRA_HIGH_RES" && cur.capabilities.supportsUltraHighRes &&
                    (cur.photoSubMode == PhotoSubMode.STANDARD || cur.photoSubMode == PhotoSubMode.PRO) ->
                    captureUltraHighResPhoto()

                cur.photoSubMode == PhotoSubMode.HDR -> captureHdrBracketPhoto()
                cur.photoSubMode == PhotoSubMode.NIGHT -> captureNightSightPhoto()
                cur.photoSubMode == PhotoSubMode.PORTRAIT -> captureProcessedSinglePhoto(isPortrait = true)
                cur.photoSubMode == PhotoSubMode.INTERVAL -> startIntervalometer()
                else -> {
                    val needsProcessing = cur.aiEnhanceEnabled ||
                        cur.photoAspectRatio != PhotoAspectRatio.RATIO_4_3 ||
                        (cur.lensFacing == LensFacing.FRONT && cur.mirrorSelfie)
                    if (!needsProcessing) {
                        captureStandardDirectPhoto()
                    } else {
                        captureProcessedSinglePhoto(isPortrait = false)
                    }
                }
            }
        } else {
            when (cur.videoSubMode) {
                VideoSubMode.STANDARD -> startStandardVideoRecording()
                VideoSubMode.SLOW_MOTION -> startSpecialVideoRecording(isSlowMo = true)
                VideoSubMode.TIMELAPSE -> startSpecialVideoRecording(isSlowMo = false)
            }
        }
    }

    /**
     * Captures true 50/108/200 MP photo:
     * - Uses Android 12+ native SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION when exposed by HAL.
     * - Falls back cleanly on Quad-Bayer sensors (like Fairphone 6 8192x6144) to 3-frame aligned Super-Resolution 50 MP!
     */
    private fun captureUltraHighResPhoto() {
        scope.launch {
            val cur = _state.value
            val nativeSize = probedHardware.nativeUltraHighResSize
            val unbinnedSize = probedHardware.unbinnedPixelSize

            updateState { it.copy(isCapturingPhoto = true, multiFrameProgress = 0.15f) }
            _shutterFlashTick.value = System.currentTimeMillis()
            playSound(MediaActionSound.SHUTTER_CLICK)

            if (nativeSize != null) {
                val camId = activeCameraId()
                cameraProvider?.unbindAll()
                camera = null
                val res = highResRawCapture.captureNativeUltraHighResJpeg(camId, nativeSize, deviceOrientationDeg)
                updateState { it.copy(isCapturingPhoto = false, multiFrameProgress = 0f, hasThumbnail = res?.jpegUri != null || it.hasThumbnail) }
                if (res?.jpegUri != null) {
                    _lastMediaUri.value = res.jpegUri
                    _lastMediaIsVideo.value = false
                    val mp = ((res.width.toLong() * res.height.toLong()) / 1_000_000L)
                    showToast("${mp} MP")
                    onCaptureEvent(CaptureEvent(CaptureEvent.Kind.PHOTO_SAVED, "${mp} MP"))
                    extractAndDispatchPhotoThumbnail(res.jpegUri)
                }
                bindCamera()
                return@launch
            }

            // Multi-frame Super-Resolution reconstruction to full unbinned sensor dimensions (e.g., 8192x6144 = 50 MP on Fairphone 6)
            // If hand motion is detected, capture only 1 instant ZSL frame to avoid motion blur/lag!
            val target = unbinnedSize ?: Size(8192, 6144)
            val frameGoal = if (lastMotionSpeedRadSec > 0.25f) 1 else 3
            val frames = mutableListOf<Bitmap>()
            for (i in 1..frameGoal) {
                val f = captureInMemoryBitmap()
                if (f != null) frames.add(f)
                updateState { it.copy(multiFrameProgress = (i.toFloat() / frameGoal) * 0.80f) }
                if (i < frameGoal) delay(60L)
            }

            val savedUri = withContext(Dispatchers.Default) {
                if (frames.isEmpty()) return@withContext null
                try {
                    val superRes = ImageProcessing.buildSuperResUltraHighRes(
                        frames = frames,
                        targetW = target.width,
                        targetH = target.height,
                        applyAiEnhance = cur.aiEnhanceEnabled,
                    )
                    frames.forEach { if (it !== superRes && !it.isRecycled) it.recycle() }
                    val cropped = ImageProcessing.applyAspectRatioCrop(superRes, cur.photoAspectRatio)
                    if (cropped !== superRes) superRes.recycle()
                    val finalBmp = if (cur.lensFacing == LensFacing.FRONT && cur.mirrorSelfie) {
                        ImageProcessing.mirrorHorizontal(cropped).also { cropped.recycle() }
                    } else cropped
                    val mp = ((finalBmp.width.toLong() * finalBmp.height.toLong()) / 1_000_000.0).roundToInt()
                    val uri = saveBitmapToGallery(finalBmp, "DP_${mp}MP_", 96)
                    dispatchBitmapThumbnail(finalBmp)
                    finalBmp.recycle()
                    uri
                } catch (t: Throwable) {
                    Log.e(TAG, "50MP Super-Res failed (memory/error): ${t.message}", t)
                    // Graceful fallback: save the clean first frame instead of crashing!
                    val fallback = frames.firstOrNull { !it.isRecycled }
                    val uri = fallback?.let { saveBitmapToGallery(it, "DP_", 95) }
                    frames.forEach { if (!it.isRecycled) it.recycle() }
                    uri
                }
            }

            updateState { it.copy(isCapturingPhoto = false, multiFrameProgress = 0f, hasThumbnail = savedUri != null || it.hasThumbnail) }
            if (savedUri != null) {
                _lastMediaUri.value = savedUri
                _lastMediaIsVideo.value = false
                val label = "${cur.capabilities.ultraHighResMp} MP"
                showToast(label)
                onCaptureEvent(CaptureEvent(CaptureEvent.Kind.PHOTO_SAVED, label))
            }
        }
    }

    /**
     * Captures true 12-bit RAW (.dng) + companion full-res JPEG via Camera2 DngCreator!
     */
    private fun captureRawDngPhoto() {
        scope.launch {
            val rawSize = probedHardware.rawSensorSize ?: return@launch captureStandardDirectPhoto()
            val jpegOption = _state.value.capabilities.photoResolutions.firstOrNull { !it.isUltraHighRes }
            val jpegSize = if (jpegOption != null && jpegOption.width > 0) {
                Size(jpegOption.width, jpegOption.height)
            } else {
                Size(4096, 3072)
            }
            val camId = activeCameraId()
            val cur = _state.value

            updateState { it.copy(isCapturingPhoto = true, multiFrameProgress = 0.35f) }
            _shutterFlashTick.value = System.currentTimeMillis()
            playSound(MediaActionSound.SHUTTER_CLICK)

            cameraProvider?.unbindAll()
            camera = null

            val res = highResRawCapture.captureRawAndJpeg(
                cameraId = camId,
                rawSize = rawSize,
                jpegSize = jpegSize,
                deviceOrientationDeg = deviceOrientationDeg,
                isoOverride = if (cur.photoSubMode == PhotoSubMode.PRO) cur.proIso else 0,
                shutterNsOverride = if (cur.photoSubMode == PhotoSubMode.PRO) cur.proShutterNs else 0L,
                focusDistOverride = if (cur.photoSubMode == PhotoSubMode.PRO) cur.proFocusDistance else -1f,
            )

            updateState { it.copy(isCapturingPhoto = false, multiFrameProgress = 0f, hasThumbnail = res?.jpegUri != null || it.hasThumbnail) }
            if (res?.jpegUri != null || res?.dngUri != null) {
                val uri = res.jpegUri ?: res.dngUri!!
                _lastMediaUri.value = uri
                _lastMediaIsVideo.value = false
                showToast("RAW (DNG) + JPEG")
                onCaptureEvent(CaptureEvent(CaptureEvent.Kind.PHOTO_SAVED, "RAW + JPEG"))
                res.jpegUri?.let { extractAndDispatchPhotoThumbnail(it) }
            } else {
                showToast("RAW error")
            }
            bindCamera()
        }
    }

    private fun captureStandardDirectPhoto(silentToast: Boolean = false, onDone: (() -> Unit)? = null) {
        val ic = imageCapture ?: run {
            onDone?.invoke()
            return
        }
        val cur = _state.value
        val useFrontScreenFlash = !silentToast && cur.lensFacing == LensFacing.FRONT &&
            (cur.flashMode == FlashMode.ON || cur.flashMode == FlashMode.AUTO)

        scope.launch(Dispatchers.Main) {
            updateState { it.copy(isCapturingPhoto = true) }
            if (useFrontScreenFlash) {
                _frontScreenFlashActive.value = true
                delay(260L)
            }
            _shutterFlashTick.value = System.currentTimeMillis()
            playSound(MediaActionSound.SHUTTER_CLICK)

            val name = SimpleDateFormat("'DP_'yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/DistantPhoto")
            }
            val outputOptions = ImageCapture.OutputFileOptions.Builder(
                context.contentResolver,
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                contentValues
            ).build()

            ic.takePicture(
                outputOptions,
                mainExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                        if (useFrontScreenFlash) _frontScreenFlashActive.value = false
                        val uri = output.savedUri
                        updateState { it.copy(isCapturingPhoto = false, hasThumbnail = uri != null || it.hasThumbnail) }
                        if (!silentToast && !_state.value.isIntervalRunning) {
                            onCaptureEvent(CaptureEvent(CaptureEvent.Kind.PHOTO_SAVED, ""))
                        }
                        if (uri != null) {
                            _lastMediaUri.value = uri
                            _lastMediaIsVideo.value = false
                            extractAndDispatchPhotoThumbnail(uri)
                        }
                        onDone?.invoke()
                    }

                    override fun onError(exception: ImageCaptureException) {
                        if (useFrontScreenFlash) _frontScreenFlashActive.value = false
                        Log.e(TAG, "Photo capture failed: ${exception.message}", exception)
                        updateState { it.copy(isCapturingPhoto = false) }
                        onCaptureEvent(CaptureEvent(CaptureEvent.Kind.ERROR, ""))
                        onDone?.invoke()
                    }
                }
            )
        }
    }

    private suspend fun captureInMemoryBitmap(onSensorCaptured: (() -> Unit)? = null): Bitmap? = suspendCancellableCoroutine { cont ->
        val ic = imageCapture
        if (ic == null) {
            cont.resume(null)
            return@suspendCancellableCoroutine
        }
        val tStart = System.currentTimeMillis()
        ic.takePicture(
            mainExecutor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val sensorMs = System.currentTimeMillis() - tStart
                    Log.d(TAG, "Sensor captured in ${sensorMs}ms")
                    onSensorCaptured?.invoke()
                    scope.launch(Dispatchers.Default) {
                        val bmp = try {
                            val buf = image.planes[0].buffer
                            val bytes = ByteArray(buf.remaining())
                            buf.get(bytes)
                            val rot = image.imageInfo.rotationDegrees.toFloat()
                            val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            if (raw != null && rot != 0f) {
                                val m = Matrix().apply { postRotate(rot) }
                                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also {
                                    if (it !== raw) raw.recycle()
                                }
                            } else raw
                        } catch (_: Exception) {
                            null
                        } finally {
                            image.close()
                        }
                        if (cont.isActive) cont.resume(bmp)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        )
    }

    private fun saveBitmapToGallery(bitmap: Bitmap, prefix: String, quality: Int): Uri? {
        val now = Date()
        val name = prefix + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(now)
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/DistantPhoto")
            put(MediaStore.Images.Media.DATE_TAKEN, now.time)
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return null
        context.contentResolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        }
        runCatching {
            context.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                val exif = ExifInterface(pfd.fileDescriptor)
                val exifDate = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(now)
                exif.setAttribute(ExifInterface.TAG_MAKE, Build.MANUFACTURER)
                exif.setAttribute(ExifInterface.TAG_MODEL, Build.MODEL)
                exif.setAttribute(ExifInterface.TAG_SOFTWARE, "Distant Photo")
                exif.setAttribute(ExifInterface.TAG_DATETIME, exifDate)
                exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, exifDate)
                exif.saveAttributes()
            }
        }
        return uri
    }

    private fun captureProcessedSinglePhoto(isPortrait: Boolean) {
        scope.launch {
            val cur = _state.value
            val useFrontScreenFlash = cur.lensFacing == LensFacing.FRONT &&
                (cur.flashMode == FlashMode.ON || cur.flashMode == FlashMode.AUTO)

            updateState { it.copy(isCapturingPhoto = true) }
            if (useFrontScreenFlash) {
                _frontScreenFlashActive.value = true
                delay(240L)
            }

            // Capture immediately at tap instant; trigger shutter feedback & unlock the exact millisecond sensor finishes!
            val raw = captureInMemoryBitmap(
                onSensorCaptured = {
                    if (useFrontScreenFlash) _frontScreenFlashActive.value = false
                    _shutterFlashTick.value = System.currentTimeMillis()
                    playSound(MediaActionSound.SHUTTER_CLICK)
                    updateState { it.copy(isCapturingPhoto = false) }
                }
            )
            if (useFrontScreenFlash) _frontScreenFlashActive.value = false
            updateState { it.copy(isCapturingPhoto = false) }
            if (raw == null) return@launch

            // Show thumbnail immediately while Skia AI Auto-Enhance & JPEG save finish in background
            dispatchBitmapThumbnail(raw)

            scope.launch(Dispatchers.Default) {
                val savedUri = try {
                    val cropped = ImageProcessing.applyAspectRatioCrop(raw, cur.photoAspectRatio)
                    if (cropped !== raw) raw.recycle()
                    val aiTuned = if (cur.aiEnhanceEnabled && cur.photoSubMode != PhotoSubMode.PRO) {
                        ImageProcessing.applyAiAutoEnhance(cropped).also { if (it !== cropped) cropped.recycle() }
                    } else cropped
                    val styled = if (isPortrait) {
                        ImageProcessing.applyPortraitFinish(aiTuned).also { aiTuned.recycle() }
                    } else aiTuned
                    val finalBmp = if (cur.lensFacing == LensFacing.FRONT && cur.mirrorSelfie) {
                        ImageProcessing.mirrorHorizontal(styled).also { styled.recycle() }
                    } else styled
                    val prefix = if (isPortrait) "DP_PORTRAIT_" else "DP_"
                    val uri = saveBitmapToGallery(finalBmp, prefix, if (cur.highResMode) 96 else 92)
                    dispatchBitmapThumbnail(finalBmp)
                    finalBmp.recycle()
                    uri
                } catch (e: Throwable) {
                    Log.e(TAG, "Processed photo save failed: ${e.message}", e)
                    if (!raw.isRecycled) raw.recycle()
                    null
                }

                withContext(Dispatchers.Main) {
                    if (savedUri != null) {
                        _lastMediaUri.value = savedUri
                        _lastMediaIsVideo.value = false
                        updateState { it.copy(hasThumbnail = true) }
                        onCaptureEvent(CaptureEvent(CaptureEvent.Kind.PHOTO_SAVED, ""))
                    } else {
                        onCaptureEvent(CaptureEvent(CaptureEvent.Kind.ERROR, ""))
                    }
                }
            }
        }
    }

    private fun captureHdrBracketPhoto() {
        scope.launch {
            val cam = camera
            val range = _exposureRange.value
            val origEv = _exposureIndex.value
            val step = ((range.last - range.first) / 4).coerceIn(2, 8)
            val cur = _state.value

            updateState { it.copy(isCapturingPhoto = true, multiFrameProgress = 0.1f) }
            playSound(MediaActionSound.SHUTTER_CLICK)

            val underEv = (origEv - step).coerceIn(range.first, range.last)
            val overEv = (origEv + step).coerceIn(range.first, range.last)

            cam?.cameraControl?.setExposureCompensationIndex(underEv)
            delay(180L)
            val bUnder = captureInMemoryBitmap()
            updateState { it.copy(multiFrameProgress = 0.4f) }

            cam?.cameraControl?.setExposureCompensationIndex(origEv)
            delay(160L)
            val bNormal = captureInMemoryBitmap()
            updateState { it.copy(multiFrameProgress = 0.7f) }

            cam?.cameraControl?.setExposureCompensationIndex(overEv)
            delay(180L)
            val bOver = captureInMemoryBitmap()
            cam?.cameraControl?.setExposureCompensationIndex(origEv)
            updateState { it.copy(multiFrameProgress = 0.9f) }

            val savedUri = withContext(Dispatchers.Default) {
                val merged = if (bUnder != null && bNormal != null && bOver != null) {
                    ImageProcessing.fuseHdrBracket(bUnder, bNormal, bOver).also {
                        bUnder.recycle(); bNormal.recycle(); bOver.recycle()
                    }
                } else {
                    bNormal ?: bUnder ?: bOver
                } ?: return@withContext null

                val cropped = ImageProcessing.applyAspectRatioCrop(merged, cur.photoAspectRatio)
                if (cropped !== merged) merged.recycle()
                val enhanced = if (cur.aiEnhanceEnabled) {
                    ImageProcessing.applyAiAutoEnhance(cropped).also { if (it !== cropped) cropped.recycle() }
                } else cropped
                val finalBmp = if (cur.lensFacing == LensFacing.FRONT && cur.mirrorSelfie) {
                    ImageProcessing.mirrorHorizontal(enhanced).also { enhanced.recycle() }
                } else enhanced
                val uri = saveBitmapToGallery(finalBmp, "DP_HDR_", if (cur.highResMode) 99 else 94)
                dispatchBitmapThumbnail(finalBmp)
                finalBmp.recycle()
                uri
            }

            updateState { it.copy(isCapturingPhoto = false, multiFrameProgress = 0f, hasThumbnail = savedUri != null || it.hasThumbnail) }
            if (savedUri != null) {
                _lastMediaUri.value = savedUri
                _lastMediaIsVideo.value = false
                showToast("HDR+")
                onCaptureEvent(CaptureEvent(CaptureEvent.Kind.PHOTO_SAVED, "HDR+"))
            }
        }
    }

    private fun captureNightSightPhoto() {
        scope.launch {
            val cam = camera
            val range = _exposureRange.value
            val origEv = _exposureIndex.value
            val cur = _state.value
            val isSuper = cur.superNightMode

            val frameCount = if (isSuper) 7 else 4
            val boostEv = (origEv + if (isSuper) 5 else 3).coerceIn(range.first, range.last)
            val highlightEv = (origEv - 3).coerceIn(range.first, range.last)
            val frameGapMs = if (isSuper) 220L else 110L

            updateState { it.copy(isCapturingPhoto = true, multiFrameProgress = 0.06f) }
            showToast(if (isSuper) "Super Night · Keep steady" else "Night · Hold steady")

            // Step 1: Capture multi-frame high-exposure burst for light gathering & noise reduction
            cam?.cameraControl?.setExposureCompensationIndex(boostEv)
            delay(if (isSuper) 280L else 190L)

            val frames = mutableListOf<Bitmap>()
            for (i in 1..frameCount) {
                val frame = captureInMemoryBitmap()
                if (frame != null) frames.add(frame)
                updateState { it.copy(multiFrameProgress = (i.toFloat() / (frameCount + 1)) * 0.80f) }
                if (i < frameCount) delay(frameGapMs)
            }

            // Step 2: Capture under-exposed bracket frame to recover streetlamps & bright signs without halos
            cam?.cameraControl?.setExposureCompensationIndex(highlightEv)
            delay(170L)
            val highlightFrame = captureInMemoryBitmap()
            updateState { it.copy(multiFrameProgress = 0.88f) }

            cam?.cameraControl?.setExposureCompensationIndex(origEv)
            playSound(MediaActionSound.SHUTTER_CLICK)

            val savedUri = withContext(Dispatchers.Default) {
                if (frames.isEmpty()) {
                    highlightFrame?.recycle()
                    return@withContext null
                }
                // Put the sharpest frame first as the alignment anchor for Night Sight / Super Night!
                val ordered = if (frames.size > 1) {
                    val bestIdx = frames.indices.maxByOrNull { ImageProcessing.computeSharpnessScore(frames[it]) } ?: 0
                    if (bestIdx == 0) frames else listOf(frames[bestIdx]) + frames.filterIndexed { i, _ -> i != bestIdx }
                } else frames
                val merged = ImageProcessing.mergeNightFrames(
                    frames = ordered,
                    isSuperNight = isSuper,
                    highlightFrame = highlightFrame,
                )
                frames.forEach { if (it !== merged && !it.isRecycled) it.recycle() }
                if (highlightFrame != null && highlightFrame !== merged && !highlightFrame.isRecycled) {
                    highlightFrame.recycle()
                }
                val cropped = ImageProcessing.applyAspectRatioCrop(merged, cur.photoAspectRatio)
                if (cropped !== merged) merged.recycle()
                val finalBmp = if (cur.lensFacing == LensFacing.FRONT && cur.mirrorSelfie) {
                    ImageProcessing.mirrorHorizontal(cropped).also { cropped.recycle() }
                } else cropped
                val prefix = if (isSuper) "DP_SUPERNIGHT_" else "DP_NIGHT_"
                val uri = saveBitmapToGallery(finalBmp, prefix, if (cur.highResMode) 99 else 95)
                dispatchBitmapThumbnail(finalBmp)
                finalBmp.recycle()
                uri
            }

            updateState { it.copy(isCapturingPhoto = false, multiFrameProgress = 0f, hasThumbnail = savedUri != null || it.hasThumbnail) }
            if (savedUri != null) {
                _lastMediaUri.value = savedUri
                _lastMediaIsVideo.value = false
                val tag = if (isSuper) "Super Night" else "Night"
                showToast(tag)
                onCaptureEvent(CaptureEvent(CaptureEvent.Kind.PHOTO_SAVED, tag))
            }
        }
    }

    private fun startIntervalometer() {
        intervalJob?.cancel()
        val total = _state.value.intervalTotalCount
        val gapSec = _state.value.intervalSeconds
        updateState { it.copy(isIntervalRunning = true, intervalCapturedCount = 0) }

        intervalJob = scope.launch(Dispatchers.Main) {
            var count = 0
            while (isActive && _state.value.isIntervalRunning) {
                count++
                updateState { it.copy(intervalCapturedCount = count) }
                val done = suspendCancellableCoroutine<Boolean> { cont ->
                    captureStandardDirectPhoto(silentToast = true) {
                        if (cont.isActive) cont.resume(true)
                    }
                }
                if (!done || (total > 0 && count >= total)) break
                delay(gapSec * 1000L)
            }
            updateState { it.copy(isIntervalRunning = false, intervalCapturedCount = 0) }
            showToast("×$count")
        }
    }

    fun stopIntervalometer() {
        intervalJob?.cancel()
        intervalJob = null
        if (_state.value.isIntervalRunning) {
            updateState { it.copy(isIntervalRunning = false, intervalCapturedCount = 0) }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startStandardVideoRecording() {
        val vc = videoCapture ?: return
        val name = SimpleDateFormat("'DP_'yyyyMMdd_HHmmss", Locale.US).format(Date())
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/DistantPhoto")
        }
        val mediaStoreOutput = MediaStoreOutputOptions.Builder(
            context.contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(contentValues).build()

        var pending = vc.output.prepareRecording(context, mediaStoreOutput)
        val hasAudioPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (_state.value.recordAudio && hasAudioPerm) {
            pending = pending.withAudioEnabled()
        }

        playSound(MediaActionSound.START_VIDEO_RECORDING)

        activeRecording = pending.start(mainExecutor) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    recordingAccumulatedMs = 0L
                    recordingResumeWallMs = System.currentTimeMillis()
                    updateState { it.copy(isRecording = true, isVideoPaused = false, recordingDurationSec = 0L) }
                    startRecordingTimer()
                    onCaptureEvent(CaptureEvent(CaptureEvent.Kind.VIDEO_STARTED, ""))
                }
                is VideoRecordEvent.Pause -> {
                    recordingAccumulatedMs += (System.currentTimeMillis() - recordingResumeWallMs)
                    updateState { it.copy(isVideoPaused = true) }
                }
                is VideoRecordEvent.Resume -> {
                    recordingResumeWallMs = System.currentTimeMillis()
                    updateState { it.copy(isVideoPaused = false) }
                }
                is VideoRecordEvent.Finalize -> {
                    stopRecordingTimer()
                    activeRecording = null
                    playSound(MediaActionSound.STOP_VIDEO_RECORDING)
                    if (!event.hasError()) {
                        val uri = event.outputResults.outputUri
                        updateState {
                            it.copy(isRecording = false, isVideoPaused = false, recordingDurationSec = 0L, hasThumbnail = true)
                        }
                        onCaptureEvent(CaptureEvent(CaptureEvent.Kind.VIDEO_SAVED, ""))
                        _lastMediaUri.value = uri
                        _lastMediaIsVideo.value = true
                        extractAndDispatchVideoThumbnail(uri)
                    } else {
                        updateState { it.copy(isRecording = false, isVideoPaused = false, recordingDurationSec = 0L) }
                        onCaptureEvent(CaptureEvent(CaptureEvent.Kind.ERROR, ""))
                    }
                }
            }
        }
    }

    private fun startSpecialVideoRecording(isSlowMo: Boolean) {
        val camId = activeCameraId()
        val cur = _state.value
        val torch = cur.flashMode == FlashMode.TORCH

        cameraProvider?.unbindAll()
        camera = null
        _isSpecialSurfaceActive.value = true

        scope.launch(Dispatchers.Main) {
            var surface: Surface? = null
            for (attempt in 0 until 25) {
                val sv = specialSurfaceView
                if (sv != null && sv.holder?.surface?.isValid == true) {
                    surface = sv.holder.surface
                    break
                }
                delay(40L)
            }
            if (surface == null) {
                _isSpecialSurfaceActive.value = false
                bindCamera()
                return@launch
            }

            playSound(MediaActionSound.START_VIDEO_RECORDING)

            val onStarted = {
                scope.launch(Dispatchers.Main) {
                    recordingAccumulatedMs = 0L
                    recordingResumeWallMs = System.currentTimeMillis()
                    updateState { it.copy(isRecording = true, isVideoPaused = false, recordingDurationSec = 0L) }
                    startRecordingTimer()
                    onCaptureEvent(CaptureEvent(CaptureEvent.Kind.VIDEO_STARTED, ""))
                }
            }

            val onError: (String) -> Unit = { errMsg ->
                scope.launch(Dispatchers.Main) {
                    stopRecordingTimer()
                    _isSpecialSurfaceActive.value = false
                    updateState { it.copy(isRecording = false, isVideoPaused = false, recordingDurationSec = 0L) }
                    showToast(errMsg)
                    onCaptureEvent(CaptureEvent(CaptureEvent.Kind.ERROR, errMsg))
                    bindCamera()
                }
            }

            if (isSlowMo) {
                specialVideoRecorder.startSlowMotion(
                    cameraId = camId,
                    previewSurface = surface,
                    quality = cur.videoQuality,
                    speed = cur.slowMoSpeed,
                    torchOn = torch,
                    onStarted = { onStarted() },
                    onError = onError,
                )
            } else {
                specialVideoRecorder.startTimelapse(
                    cameraId = camId,
                    previewSurface = surface,
                    quality = cur.videoQuality,
                    speed = cur.timelapseSpeed,
                    torchOn = torch,
                    onStarted = { onStarted() },
                    onError = onError,
                )
            }
        }
    }

    fun stopAnyVideoRecording() {
        if (specialVideoRecorder.isRecording) {
            stopRecordingTimer()
            playSound(MediaActionSound.STOP_VIDEO_RECORDING)
            specialVideoRecorder.stop { savedUri ->
                scope.launch(Dispatchers.Main) {
                    _isSpecialSurfaceActive.value = false
                    updateState {
                        it.copy(
                            isRecording = false,
                            isVideoPaused = false,
                            recordingDurationSec = 0L,
                            hasThumbnail = savedUri != null || it.hasThumbnail,
                        )
                    }
                    if (savedUri != null) {
                        onCaptureEvent(CaptureEvent(CaptureEvent.Kind.VIDEO_SAVED, ""))
                        _lastMediaUri.value = savedUri
                        _lastMediaIsVideo.value = true
                        extractAndDispatchVideoThumbnail(savedUri)
                    }
                    delay(120L)
                    bindCamera()
                }
            }
        } else {
            activeRecording?.stop()
        }
    }

    private fun startRecordingTimer() {
        recordingTimerJob?.cancel()
        recordingTimerJob = scope.launch(Dispatchers.Main) {
            while (isActive && _state.value.isRecording) {
                if (!_state.value.isVideoPaused) {
                    val elapsed = (recordingAccumulatedMs + (System.currentTimeMillis() - recordingResumeWallMs)) / 1000L
                    if (elapsed != _state.value.recordingDurationSec) {
                        updateState { it.copy(recordingDurationSec = elapsed) }
                    }
                }
                delay(250L)
            }
        }
    }

    private fun stopRecordingTimer() {
        recordingTimerJob?.cancel()
        recordingTimerJob = null
    }

    private fun findSurfaceView(root: View?): SurfaceView? {
        if (root is SurfaceView) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val found = findSurfaceView(root.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    suspend fun grabPreviewJpeg(maxDim: Int, jpegQuality: Int): ByteArray? = withContext(Dispatchers.Default) {
        val sv = if (_isSpecialSurfaceActive.value) specialSurfaceView else findSurfaceView(previewView)
        if (sv == null) return@withContext null
        val sw = sv.width
        val sh = sv.height
        if (sw <= 0 || sh <= 0 || !sv.isAttachedToWindow) return@withContext null
        val surface = sv.holder?.surface ?: return@withContext null
        if (!surface.isValid) return@withContext null

        // Use the true scaled visual dimensions of the SurfaceView (CameraX applies scaleX/scaleY
        // to match sensor aspect ratio; ignoring them stretches the PixelCopy bitmap on the watch!)
        val effW = (sv.width * kotlin.math.abs(sv.scaleX).coerceAtLeast(0.1f))
        val effH = (sv.height * kotlin.math.abs(sv.scaleY).coerceAtLeast(0.1f))
        val scale = maxDim.toFloat() / max(effW, effH)
        val targetW = (effW * scale).roundToInt().coerceAtLeast(64)
        val targetH = (effH * scale).roundToInt().coerceAtLeast(64)

        val dest = reusableCopyBitmap?.takeIf { !it.isRecycled && it.width == targetW && it.height == targetH }
            ?: Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888).also {
                reusableCopyBitmap?.recycle()
                reusableCopyBitmap = it
            }

        val copyOk = withTimeoutOrNull(180L) {
            suspendCancellableCoroutine<Boolean> { cont ->
                try {
                    PixelCopy.request(sv, dest, { r -> if (cont.isActive) cont.resume(r == PixelCopy.SUCCESS) }, pixelCopyHandler)
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(false)
                }
            }
        } ?: false

        if (!copyOk) return@withContext null

        jpegBuffer.reset()
        dest.compress(Bitmap.CompressFormat.JPEG, jpegQuality, jpegBuffer)
        jpegBuffer.toByteArray()
    }

    private fun dispatchBitmapThumbnail(source: Bitmap) {
        val thumb = scaleToMax(source, 466)
        _lastThumbnail.value = thumb
        val out = ByteArrayOutputStream()
        thumb.compress(Bitmap.CompressFormat.JPEG, 78, out)
        onThumbnailReady(out.toByteArray())
    }

    /**
     * Queries the device's MediaStore for the most recent photo or video so the bottom-right
     * gallery button is always linked to the phone's real gallery (even on cold launch!).
     */
    fun loadLatestGalleryMedia() {
        scope.launch(Dispatchers.IO) {
            runCatching {
                var latestUri: Uri? = null
                var latestDate = -1L
                var isVideo = false

                context.contentResolver.query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_ADDED),
                    null,
                    null,
                    "${MediaStore.Images.Media.DATE_ADDED} DESC",
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val id = cursor.getLong(0)
                        val date = cursor.getLong(1)
                        latestUri = android.content.ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                        latestDate = date
                        isVideo = false
                    }
                }

                context.contentResolver.query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.DATE_ADDED),
                    null,
                    null,
                    "${MediaStore.Video.Media.DATE_ADDED} DESC",
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val id = cursor.getLong(0)
                        val date = cursor.getLong(1)
                        if (date > latestDate) {
                            latestUri = android.content.ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                            latestDate = date
                            isVideo = true
                        }
                    }
                }

                val foundUri = latestUri ?: return@launch
                if (foundUri != _lastMediaUri.value || _lastThumbnail.value == null) {
                    _lastMediaUri.value = foundUri
                    _lastMediaIsVideo.value = isVideo
                    withContext(Dispatchers.Main) {
                        updateState { it.copy(hasThumbnail = true) }
                    }
                    if (isVideo) {
                        extractAndDispatchVideoThumbnail(foundUri)
                    } else {
                        extractAndDispatchPhotoThumbnail(foundUri)
                    }
                }
            }
        }
    }

    private fun extractAndDispatchPhotoThumbnail(uri: Uri) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
                val largest = max(boundsOpts.outWidth, boundsOpts.outHeight)
                var sample = 1
                while (largest / sample > 960) sample *= 2

                val decoded = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                } ?: return@launch

                val rotation = context.contentResolver.openInputStream(uri)?.use { input ->
                    val exif = ExifInterface(input)
                    when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                } ?: 0f

                val oriented = if (rotation != 0f) {
                    val m = Matrix().apply { postRotate(rotation) }
                    Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true).also {
                        if (it !== decoded) decoded.recycle()
                    }
                } else decoded

                val thumb = scaleToMax(oriented, 466)
                if (thumb !== oriented) oriented.recycle()
                _lastThumbnail.value = thumb

                val out = ByteArrayOutputStream()
                thumb.compress(Bitmap.CompressFormat.JPEG, 78, out)
                onThumbnailReady(out.toByteArray())
            }
        }
    }

    private fun extractAndDispatchVideoThumbnail(uri: Uri) {
        scope.launch(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            runCatching {
                retriever.setDataSource(context, uri)
                val frame = retriever.getFrameAtTime(0) ?: return@runCatching
                val thumb = scaleToMax(frame, 466)
                if (thumb !== frame) frame.recycle()
                _lastThumbnail.value = thumb
                val out = ByteArrayOutputStream()
                thumb.compress(Bitmap.CompressFormat.JPEG, 78, out)
                onThumbnailReady(out.toByteArray())
            }
            runCatching { retriever.release() }
        }
    }

    private fun scaleToMax(src: Bitmap, maxDim: Int): Bitmap {
        val largest = max(src.width, src.height)
        if (largest <= maxDim) return src
        val scale = maxDim.toFloat() / largest.toFloat()
        return Bitmap.createScaledBitmap(
            src,
            (src.width * scale).roundToInt().coerceAtLeast(64),
            (src.height * scale).roundToInt().coerceAtLeast(64),
            true
        )
    }

    private fun showToast(msg: String) {
        toastJob?.cancel()
        _toastMessage.value = msg
        toastJob = scope.launch {
            delay(2000L)
            _toastMessage.value = null
        }
    }

    fun release() {
        stopMotionMonitor()
        cancelCountdown()
        stopIntervalometer()
        stopBurstHold()
        stopRecordingTimer()
        activeRecording?.stop()
        specialVideoRecorder.release()
        runCatching { shutterSound?.release() }
        reusableCopyBitmap?.recycle()
        reusableCopyBitmap = null
        pixelCopyThread.quitSafely()
    }

    companion object {
        private const val TAG = "CameraController"
    }
}
