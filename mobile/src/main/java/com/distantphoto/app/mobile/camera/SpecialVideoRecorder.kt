package com.distantphoto.app.mobile.camera

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraConstrainedHighSpeedCaptureSession
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.Surface
import com.distantphoto.app.shared.SlowMoSpeed
import com.distantphoto.app.shared.TimelapseSpeed
import com.distantphoto.app.shared.VideoQualityPreset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Hardware Camera2 recorder for true Constrained High-Speed Slow Motion (120/240 fps)
 * and hardware Timelapse (2x/5x/10x/30x) saved directly to MediaStore Movies/DistantPhoto.
 */
class SpecialVideoRecorder(private val context: Context) {

    private val cameraManager = context.getSystemService(CameraManager::class.java)
    private var bgThread: HandlerThread? = null
    private var bgHandler: Handler? = null

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var mediaRecorder: MediaRecorder? = null
    private var outputUri: Uri? = null
    private var outputPfd: ParcelFileDescriptor? = null

    @Volatile
    var isRecording: Boolean = false
        private set

    private fun ensureThread(): Handler {
        if (bgThread == null || bgThread?.isAlive != true) {
            bgThread = HandlerThread("SpecialVideoCam2").apply { start() }
            bgHandler = Handler(bgThread!!.looper)
        }
        return bgHandler!!
    }

    @SuppressLint("MissingPermission")
    fun startSlowMotion(
        cameraId: String,
        previewSurface: Surface,
        quality: VideoQualityPreset,
        speed: SlowMoSpeed,
        torchOn: Boolean,
        onStarted: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val handler = ensureThread()
        handler.post {
            try {
                val chars = cameraManager.getCameraCharacteristics(cameraId)
                val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                val sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
                val isFront = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT

                // Pick best supported high-speed size + range matching requested speed (120 or 240 fps)
                val preferredSizes = when (quality) {
                    VideoQualityPreset.HD -> listOf(Size(1280, 720), Size(1920, 1080))
                    else -> listOf(Size(1920, 1080), Size(1280, 720))
                }
                var chosenSize: Size? = null
                var chosenRange: Range<Int>? = null

                for (size in preferredSizes) {
                    val ranges = runCatching { map?.getHighSpeedVideoFpsRangesFor(size) }.getOrNull() ?: continue
                    val exact = ranges.firstOrNull { it.lower == speed.fps && it.upper == speed.fps }
                        ?: ranges.firstOrNull { it.upper == speed.fps }
                    if (exact != null) {
                        chosenSize = size
                        chosenRange = exact
                        break
                    }
                }
                // Fallback to any 120fps high-speed config if 240fps isn't available on this lens
                if (chosenSize == null || chosenRange == null) {
                    for (size in preferredSizes) {
                        val ranges = runCatching { map?.getHighSpeedVideoFpsRangesFor(size) }.getOrNull() ?: continue
                        val best = ranges.maxByOrNull { it.upper }
                        if (best != null) {
                            chosenSize = size
                            chosenRange = best
                            break
                        }
                    }
                }

                if (chosenSize == null || chosenRange == null) {
                    onError("Ralenti non supporté sur cet objectif")
                    return@post
                }

                val targetFps = chosenRange.upper
                val (uri, pfd) = createPendingVideoUri("DP_SLOWMO_${targetFps}fps_") ?: run {
                    onError("Impossible de créer le fichier vidéo")
                    return@post
                }
                outputUri = uri
                outputPfd = pfd

                val mr = createMediaRecorder().apply {
                    setVideoSource(MediaRecorder.VideoSource.SURFACE)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setOutputFile(pfd.fileDescriptor)
                    setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                    setVideoSize(chosenSize.width, chosenSize.height)
                    setVideoEncodingBitRate(if (chosenSize.width >= 1920) 24_000_000 else 14_000_000)
                    // Capture at 120/240 fps, play back at 30 fps -> true 4x/8x slow motion!
                    setCaptureRate(targetFps.toDouble())
                    setVideoFrameRate(30)
                    setOrientationHint(if (isFront) (360 - sensorOrientation) % 360 else sensorOrientation)
                    prepare()
                }
                mediaRecorder = mr
                val recSurface = mr.surface

                val finalRange = Range(targetFps, targetFps).takeIf {
                    map?.getHighSpeedVideoFpsRangesFor(chosenSize)?.contains(it) == true
                } ?: chosenRange

                cameraManager.openCamera(
                    cameraId,
                    object : CameraDevice.StateCallback() {
                        override fun onOpened(device: CameraDevice) {
                            cameraDevice = device
                            try {
                                @Suppress("DEPRECATION")
                                device.createConstrainedHighSpeedCaptureSession(
                                    listOf(previewSurface, recSurface),
                                    object : CameraCaptureSession.StateCallback() {
                                        override fun onConfigured(session: CameraCaptureSession) {
                                            captureSession = session
                                            try {
                                                val hsSession = session as CameraConstrainedHighSpeedCaptureSession
                                                val reqBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                                                    addTarget(previewSurface)
                                                    addTarget(recSurface)
                                                    set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, finalRange)
                                                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                                                    if (torchOn) {
                                                        set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
                                                    }
                                                }
                                                val burst = hsSession.createHighSpeedRequestList(reqBuilder.build())
                                                hsSession.setRepeatingBurst(burst, null, handler)
                                                mr.start()
                                                isRecording = true
                                                Log.d(TAG, "Slow-Mo started: ${chosenSize.width}x${chosenSize.height} @ $finalRange")
                                                onStarted()
                                            } catch (e: Exception) {
                                                Log.e(TAG, "Slow-Mo start failed", e)
                                                cleanupOnError()
                                                onError("Erreur démarrage ralenti")
                                            }
                                        }

                                        override fun onConfigureFailed(session: CameraCaptureSession) {
                                            cleanupOnError()
                                            onError("Configuration ralenti échouée")
                                        }
                                    },
                                    handler
                                )
                            } catch (e: Exception) {
                                Log.e(TAG, "createConstrainedHighSpeedCaptureSession failed", e)
                                cleanupOnError()
                                onError("Ralenti indisponible sur ce capteur")
                            }
                        }

                        override fun onDisconnected(device: CameraDevice) {
                            cleanupOnError()
                        }

                        override fun onError(device: CameraDevice, error: Int) {
                            cleanupOnError()
                            onError("Erreur caméra ($error)")
                        }
                    },
                    handler
                )
            } catch (e: Exception) {
                Log.e(TAG, "startSlowMotion exception", e)
                cleanupOnError()
                onError("Erreur ralenti : ${e.message}")
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startTimelapse(
        cameraId: String,
        previewSurface: Surface,
        quality: VideoQualityPreset,
        speed: TimelapseSpeed,
        torchOn: Boolean,
        onStarted: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val handler = ensureThread()
        handler.post {
            try {
                val chars = cameraManager.getCameraCharacteristics(cameraId)
                val sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
                val isFront = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT

                val size = when (quality) {
                    VideoQualityPreset.UHD -> Size(3840, 2160)
                    VideoQualityPreset.FHD -> Size(1920, 1080)
                    VideoQualityPreset.HD -> Size(1280, 720)
                }

                val (uri, pfd) = createPendingVideoUri("DP_TIMELAPSE_${speed.multiplier}x_") ?: run {
                    onError("Impossible de créer le fichier timelapse")
                    return@post
                }
                outputUri = uri
                outputPfd = pfd

                // Capture at (30 / multiplier) fps, play back at 30 fps -> true hardware Timelapse!
                val captureFps = (30.0 / speed.multiplier.toDouble()).coerceAtLeast(0.5)
                val mr = createMediaRecorder().apply {
                    setVideoSource(MediaRecorder.VideoSource.SURFACE)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setOutputFile(pfd.fileDescriptor)
                    setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                    setVideoSize(size.width, size.height)
                    setVideoEncodingBitRate(if (size.width >= 3840) 32_000_000 else 16_000_000)
                    setVideoFrameRate(30)
                    setCaptureRate(captureFps)
                    setOrientationHint(if (isFront) (360 - sensorOrientation) % 360 else sensorOrientation)
                    prepare()
                }
                mediaRecorder = mr
                val recSurface = mr.surface

                cameraManager.openCamera(
                    cameraId,
                    object : CameraDevice.StateCallback() {
                        override fun onOpened(device: CameraDevice) {
                            cameraDevice = device
                            try {
                                @Suppress("DEPRECATION")
                                device.createCaptureSession(
                                    listOf(previewSurface, recSurface),
                                    object : CameraCaptureSession.StateCallback() {
                                        override fun onConfigured(session: CameraCaptureSession) {
                                            captureSession = session
                                            try {
                                                val reqBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                                                    addTarget(previewSurface)
                                                    addTarget(recSurface)
                                                    set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(30, 30))
                                                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                                                    set(
                                                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                                                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
                                                    )
                                                    if (torchOn) {
                                                        set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
                                                    }
                                                }
                                                session.setRepeatingRequest(reqBuilder.build(), null, handler)
                                                mr.start()
                                                isRecording = true
                                                Log.d(TAG, "Timelapse started: ${size.width}x${size.height} @ ${speed.label}")
                                                onStarted()
                                            } catch (e: Exception) {
                                                Log.e(TAG, "Timelapse start failed", e)
                                                cleanupOnError()
                                                onError("Erreur démarrage accéléré")
                                            }
                                        }

                                        override fun onConfigureFailed(session: CameraCaptureSession) {
                                            cleanupOnError()
                                            onError("Configuration accéléré échouée")
                                        }
                                    },
                                    handler
                                )
                            } catch (e: Exception) {
                                cleanupOnError()
                                onError("Accéléré indisponible")
                            }
                        }

                        override fun onDisconnected(device: CameraDevice) {
                            cleanupOnError()
                        }

                        override fun onError(device: CameraDevice, error: Int) {
                            cleanupOnError()
                            onError("Erreur caméra ($error)")
                        }
                    },
                    handler
                )
            } catch (e: Exception) {
                Log.e(TAG, "startTimelapse exception", e)
                cleanupOnError()
                onError("Erreur accéléré : ${e.message}")
            }
        }
    }

    fun stop(onFinished: (Uri?) -> Unit) {
        val handler = bgHandler
        if (handler == null) {
            onFinished(null)
            return
        }
        handler.post {
            val savedUri = outputUri
            var validSave = false
            try {
                runCatching { captureSession?.stopRepeating() }
                runCatching { captureSession?.abortCaptures() }
                if (isRecording) {
                    runCatching {
                        mediaRecorder?.stop()
                        validSave = true
                    }.onFailure { e ->
                        Log.w(TAG, "MediaRecorder stop warning: ${e.message}")
                    }
                }
            } finally {
                isRecording = false
                runCatching { mediaRecorder?.reset() }
                runCatching { mediaRecorder?.release() }
                mediaRecorder = null

                runCatching { captureSession?.close() }
                captureSession = null

                runCatching { cameraDevice?.close() }
                cameraDevice = null

                runCatching { outputPfd?.close() }
                outputPfd = null
                outputUri = null

                if (savedUri != null) {
                    if (validSave) {
                        val doneValues = ContentValues().apply {
                            put(MediaStore.Video.Media.IS_PENDING, 0)
                        }
                        runCatching { context.contentResolver.update(savedUri, doneValues, null, null) }
                    } else {
                        runCatching { context.contentResolver.delete(savedUri, null, null) }
                    }
                }
            }
            onFinished(if (validSave) savedUri else null)
        }
    }

    private fun createMediaRecorder(): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
    }

    private fun createPendingVideoUri(prefix: String): Pair<Uri, ParcelFileDescriptor>? {
        val name = prefix + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/DistantPhoto")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv) ?: return null
        val pfd = context.contentResolver.openFileDescriptor(uri, "rw") ?: run {
            context.contentResolver.delete(uri, null, null)
            return null
        }
        return uri to pfd
    }

    private fun cleanupOnError() {
        isRecording = false
        runCatching { mediaRecorder?.reset() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        runCatching { captureSession?.close() }
        captureSession = null
        runCatching { cameraDevice?.close() }
        cameraDevice = null
        runCatching { outputPfd?.close() }
        outputPfd = null
        outputUri?.let { runCatching { context.contentResolver.delete(it, null, null) } }
        outputUri = null
    }

    fun release() {
        if (isRecording) {
            stop {}
        }
        bgThread?.quitSafely()
        bgThread = null
        bgHandler = null
    }

    companion object {
        private const val TAG = "SpecialVideoRecorder"
    }
}
