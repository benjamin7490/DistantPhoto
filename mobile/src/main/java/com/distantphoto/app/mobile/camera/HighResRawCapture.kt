package com.distantphoto.app.mobile.camera

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.DngCreator
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.Image
import android.media.ImageReader
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.coroutines.resume

data class HighResCaptureResult(
    val jpegUri: Uri? = null,
    val dngUri: Uri? = null,
    val width: Int = 0,
    val height: Int = 0,
)

/**
 * Direct Camera2 single-shot capture engine for:
 * 1. Native Android 12+ SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION (true 50/108/200 MP JPEG on supported devices)
 * 2. True 12-bit RAW (.dng) + JPEG simultaneous capture via DngCreator (works on Fairphone 6 & all RAW phones)
 */
class HighResRawCapture(private val context: Context) {

    private val cameraManager = context.getSystemService(CameraManager::class.java)
    private val executor = Executors.newSingleThreadExecutor()

    @SuppressLint("MissingPermission")
    suspend fun captureRawAndJpeg(
        cameraId: String,
        rawSize: Size,
        jpegSize: Size,
        deviceOrientationDeg: Int,
        isoOverride: Int = 0,
        shutterNsOverride: Long = 0L,
        focusDistOverride: Float = -1f,
    ): HighResCaptureResult? = withTimeoutOrNull(8000L) {
        suspendCancellableCoroutine { cont ->
            val thread = HandlerThread("HighResRawCap").apply { start() }
            val handler = Handler(thread.looper)

            var device: CameraDevice? = null
            var session: CameraCaptureSession? = null
            var rawReader: ImageReader? = null
            var jpegReader: ImageReader? = null

            fun finish(res: HighResCaptureResult?) {
                runCatching { session?.close() }
                runCatching { device?.close() }
                runCatching { rawReader?.close() }
                runCatching { jpegReader?.close() }
                thread.quitSafely()
                if (cont.isActive) cont.resume(res)
            }

            try {
                val chars = cameraManager.getCameraCharacteristics(cameraId)
                val sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
                val isFront = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
                val jpegOrient = computeJpegOrientation(sensorOrientation, deviceOrientationDeg, isFront)

                var capturedRawImage: Image? = null
                var capturedJpegBytes: ByteArray? = null
                var capturedResult: TotalCaptureResult? = null
                val lock = Any()

                fun tryFinalize() {
                    synchronized(lock) {
                        val rawImg = capturedRawImage ?: return
                        val res = capturedResult ?: return
                        val jpgBytes = capturedJpegBytes ?: return

                        var dngUri: Uri? = null
                        var jpgUri: Uri? = null
                        try {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                            // 1. Save true 12-bit DNG
                            val dngValues = ContentValues().apply {
                                put(MediaStore.MediaColumns.DISPLAY_NAME, "DP_RAW_$stamp.dng")
                                put(MediaStore.MediaColumns.MIME_TYPE, "image/x-adobe-dng")
                                put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/DistantPhoto")
                            }
                            dngUri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, dngValues)
                            if (dngUri != null) {
                                context.contentResolver.openOutputStream(dngUri)?.use { out ->
                                    DngCreator(chars, res).use { creator ->
                                        creator.setOrientation(toExifOrientation(jpegOrient))
                                        creator.writeImage(out, rawImg)
                                    }
                                }
                            }
                            // 2. Save companion JPEG
                            val jpgValues = ContentValues().apply {
                                put(MediaStore.MediaColumns.DISPLAY_NAME, "DP_RAW_$stamp")
                                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                                put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/DistantPhoto")
                            }
                            jpgUri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, jpgValues)
                            if (jpgUri != null) {
                                context.contentResolver.openOutputStream(jpgUri)?.use { out ->
                                    out.write(jpgBytes)
                                }
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "RAW DNG write failed", e)
                        } finally {
                            runCatching { rawImg.close() }
                        }
                        finish(HighResCaptureResult(jpgUri, dngUri, jpegSize.width, jpegSize.height))
                    }
                }

                rawReader = ImageReader.newInstance(rawSize.width, rawSize.height, ImageFormat.RAW_SENSOR, 2).apply {
                    setOnImageAvailableListener({ r ->
                        synchronized(lock) {
                            capturedRawImage?.close()
                            capturedRawImage = r.acquireNextImage()
                        }
                        tryFinalize()
                    }, handler)
                }

                jpegReader = ImageReader.newInstance(jpegSize.width, jpegSize.height, ImageFormat.JPEG, 2).apply {
                    setOnImageAvailableListener({ r ->
                        val img = r.acquireNextImage() ?: return@setOnImageAvailableListener
                        val buf = img.planes[0].buffer
                        val bytes = ByteArray(buf.remaining())
                        buf.get(bytes)
                        img.close()
                        synchronized(lock) { capturedJpegBytes = bytes }
                        tryFinalize()
                    }, handler)
                }

                cameraManager.openCamera(
                    cameraId,
                    object : CameraDevice.StateCallback() {
                        override fun onOpened(cam: CameraDevice) {
                            device = cam
                            try {
                                val outputs = listOf(
                                    OutputConfiguration(rawReader!!.surface),
                                    OutputConfiguration(jpegReader!!.surface),
                                )
                                val cfg = SessionConfiguration(
                                    SessionConfiguration.SESSION_REGULAR,
                                    outputs,
                                    executor,
                                    object : CameraCaptureSession.StateCallback() {
                                        override fun onConfigured(s: CameraCaptureSession) {
                                            session = s
                                            try {
                                                val req = cam.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                                                    addTarget(rawReader!!.surface)
                                                    addTarget(jpegReader!!.surface)
                                                    set(CaptureRequest.JPEG_ORIENTATION, jpegOrient)
                                                    set(CaptureRequest.JPEG_QUALITY, 100.toByte())
                                                    set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_HIGH_QUALITY)
                                                    set(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY)
                                                    if (isoOverride > 0 || shutterNsOverride > 0L) {
                                                        set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                                                        set(CaptureRequest.SENSOR_SENSITIVITY, if (isoOverride > 0) isoOverride else 200)
                                                        set(CaptureRequest.SENSOR_EXPOSURE_TIME, if (shutterNsOverride > 0L) shutterNsOverride else 16_666_666L)
                                                    } else {
                                                        set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                                                    }
                                                    if (focusDistOverride >= 0f) {
                                                        set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                                                        set(CaptureRequest.LENS_FOCUS_DISTANCE, focusDistOverride)
                                                    } else {
                                                        set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                                                    }
                                                }
                                                s.capture(
                                                    req.build(),
                                                    object : CameraCaptureSession.CaptureCallback() {
                                                        override fun onCaptureCompleted(
                                                            session: CameraCaptureSession,
                                                            request: CaptureRequest,
                                                            result: TotalCaptureResult,
                                                        ) {
                                                            synchronized(lock) { capturedResult = result }
                                                            tryFinalize()
                                                        }
                                                    },
                                                    handler
                                                )
                                            } catch (e: Exception) {
                                                Log.e(TAG, "RAW capture request failed", e)
                                                finish(null)
                                            }
                                        }

                                        override fun onConfigureFailed(s: CameraCaptureSession) {
                                            finish(null)
                                        }
                                    }
                                )
                                cam.createCaptureSession(cfg)
                            } catch (e: Exception) {
                                Log.e(TAG, "RAW session creation failed", e)
                                finish(null)
                            }
                        }

                        override fun onDisconnected(cam: CameraDevice) = finish(null)
                        override fun onError(cam: CameraDevice, error: Int) = finish(null)
                    },
                    handler
                )
            } catch (e: Exception) {
                Log.e(TAG, "captureRawAndJpeg failed", e)
                finish(null)
            }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun captureNativeUltraHighResJpeg(
        cameraId: String,
        maxResSize: Size,
        deviceOrientationDeg: Int,
    ): HighResCaptureResult? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return withTimeoutOrNull(8000L) {
            suspendCancellableCoroutine { cont ->
                val thread = HandlerThread("UltraHighResCap").apply { start() }
                val handler = Handler(thread.looper)

                var device: CameraDevice? = null
                var session: CameraCaptureSession? = null
                var reader: ImageReader? = null

                fun finish(res: HighResCaptureResult?) {
                    runCatching { session?.close() }
                    runCatching { device?.close() }
                    runCatching { reader?.close() }
                    thread.quitSafely()
                    if (cont.isActive) cont.resume(res)
                }

                try {
                    val chars = cameraManager.getCameraCharacteristics(cameraId)
                    val sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
                    val isFront = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
                    val jpegOrient = computeJpegOrientation(sensorOrientation, deviceOrientationDeg, isFront)

                    reader = ImageReader.newInstance(maxResSize.width, maxResSize.height, ImageFormat.JPEG, 2).apply {
                        setOnImageAvailableListener({ r ->
                            val img = r.acquireNextImage() ?: return@setOnImageAvailableListener
                            val buf = img.planes[0].buffer
                            val bytes = ByteArray(buf.remaining())
                            buf.get(bytes)
                            img.close()

                            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                            val mp = ((maxResSize.width.toLong() * maxResSize.height.toLong()) / 1_000_000L)
                            val cv = ContentValues().apply {
                                put(MediaStore.MediaColumns.DISPLAY_NAME, "DP_${mp}MP_$stamp")
                                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                                put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/DistantPhoto")
                            }
                            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)
                            if (uri != null) {
                                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                            }
                            finish(HighResCaptureResult(uri, null, maxResSize.width, maxResSize.height))
                        }, handler)
                    }

                    cameraManager.openCamera(
                        cameraId,
                        object : CameraDevice.StateCallback() {
                            override fun onOpened(cam: CameraDevice) {
                                device = cam
                                try {
                                    val cfg = SessionConfiguration(
                                        SessionConfiguration.SESSION_REGULAR,
                                        listOf(OutputConfiguration(reader!!.surface)),
                                        executor,
                                        object : CameraCaptureSession.StateCallback() {
                                            override fun onConfigured(s: CameraCaptureSession) {
                                                session = s
                                                try {
                                                    val req = cam.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                                                        addTarget(reader!!.surface)
                                                        set(CaptureRequest.SENSOR_PIXEL_MODE, CaptureRequest.SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION)
                                                        set(CaptureRequest.JPEG_ORIENTATION, jpegOrient)
                                                        set(CaptureRequest.JPEG_QUALITY, 100.toByte())
                                                        set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_HIGH_QUALITY)
                                                        set(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY)
                                                    }
                                                    s.capture(req.build(), null, handler)
                                                } catch (e: Exception) {
                                                    Log.e(TAG, "UHR capture failed", e)
                                                    finish(null)
                                                }
                                            }

                                            override fun onConfigureFailed(s: CameraCaptureSession) = finish(null)
                                        }
                                    )
                                    cam.createCaptureSession(cfg)
                                } catch (e: Exception) {
                                    Log.e(TAG, "UHR session failed", e)
                                    finish(null)
                                }
                            }

                            override fun onDisconnected(cam: CameraDevice) = finish(null)
                            override fun onError(cam: CameraDevice, error: Int) = finish(null)
                        },
                        handler
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "captureNativeUltraHighResJpeg failed", e)
                    finish(null)
                }
            }
        }
    }

    private fun computeJpegOrientation(sensorOrientation: Int, deviceOrientationDeg: Int, isFront: Boolean): Int {
        val dev = ((deviceOrientationDeg + 45) / 90 * 90) % 360
        return if (isFront) {
            (sensorOrientation - dev + 360) % 360
        } else {
            (sensorOrientation + dev) % 360
        }
    }

    private fun toExifOrientation(degrees: Int): Int = when ((degrees + 360) % 360) {
        90 -> android.media.ExifInterface.ORIENTATION_ROTATE_90
        180 -> android.media.ExifInterface.ORIENTATION_ROTATE_180
        270 -> android.media.ExifInterface.ORIENTATION_ROTATE_270
        else -> android.media.ExifInterface.ORIENTATION_NORMAL
    }

    companion object {
        private const val TAG = "HighResRawCapture"
    }
}
