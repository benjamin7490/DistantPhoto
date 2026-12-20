package com.distantphoto.app.mobile.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import com.distantphoto.app.shared.CameraCapabilities
import com.distantphoto.app.shared.LensFacing
import com.distantphoto.app.shared.PhotoResolutionOption
import com.distantphoto.app.shared.SlowMoSpeed
import com.distantphoto.app.shared.VideoFps
import com.distantphoto.app.shared.VideoQualityPreset
import kotlin.math.roundToInt

data class DiscoveredLenses(
    val logicalBackId: String? = null,
    val mainBackId: String? = null,
    val ultraWideBackId: String? = null,
    val telephotoBackId: String? = null,
    val telephotoZoomRatio: Float = 3.0f,
    val macroBackId: String? = null,
    val frontId: String? = null,
)

data class ProbedCameraHardware(
    val capabilities: CameraCapabilities,
    val nativeUltraHighResSize: Size? = null,
    val hasQuadBayerBinning: Boolean = false,
    val unbinnedPixelSize: Size? = null,
    val rawSensorSize: Size? = null,
)

object CameraCapabilityProbe {

    private const val TAG = "CameraCapabilityProbe"

    @OptIn(ExperimentalCamera2Interop::class)
    fun discoverLenses(context: Context, provider: ProcessCameraProvider): DiscoveredLenses {
        val cm = context.getSystemService(CameraManager::class.java)
        val availableIds = provider.availableCameraInfos.mapNotNull { info ->
            runCatching { Camera2CameraInfo.from(info).cameraId to info.lensFacing }.getOrNull()
        }

        val backIds = availableIds.filter { it.second == CameraSelector.LENS_FACING_BACK }.map { it.first }
        val frontId = availableIds.firstOrNull { it.second == CameraSelector.LENS_FACING_FRONT }?.first

        // Check if any single logical back camera natively exposes < 0.95x zoom (e.g., Pixel Pro, Galaxy)
        var logicalBack: String? = null
        val backFocalList = mutableListOf<Pair<String, Float>>()

        for (id in backIds) {
            val chars = runCatching { cm.getCameraCharacteristics(id) }.getOrNull() ?: continue
            val zoomRange = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
            } else null
            if (zoomRange != null && zoomRange.lower < 0.95f && logicalBack == null) {
                logicalBack = id
            }
            val focal = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.minOrNull()
            if (focal != null) {
                backFocalList.add(id to focal)
            }
        }

        // Classify discrete back lenses by focal length:
        // shortest (< 3.5mm) = Ultra-Wide, middle = Main, longest (> 1.8x main) = Telephoto
        val sortedByFocal = backFocalList.sortedBy { it.second }
        val ultraWide = sortedByFocal.firstOrNull { it.second < 3.5f }?.first
        val nonUw = sortedByFocal.filter { it.first != ultraWide }
        val mainBack = nonUw.firstOrNull()?.first ?: backIds.firstOrNull()
        val mainFocal = nonUw.firstOrNull()?.second ?: 5.0f

        val teleEntry = nonUw.lastOrNull()?.takeIf { it.first != mainBack && it.second > mainFocal * 1.75f }
        val teleZoom = if (teleEntry != null && mainFocal > 0f) {
            (teleEntry.second / mainFocal).roundToInt().toFloat().coerceIn(2f, 10f)
        } else 3.0f

        // Detect dedicated rear Macro lens (e.g. 2 MP / 5 MP dedicated macro sensors on Xiaomi/Samsung/OnePlus/Motorola):
        // Remaining back camera not used as main/UW/tele with close-focus capability (>= 12 diopters) or typical <= 6 MP macro sensor.
        val assigned = setOfNotNull(logicalBack, mainBack, ultraWide, teleEntry?.first)
        val macroBack = backIds.firstOrNull { id ->
            if (id in assigned) return@firstOrNull false
            val chars = runCatching { cm.getCameraCharacteristics(id) }.getOrNull() ?: return@firstOrNull false
            val minFocus = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
            val maxSize = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                ?.getOutputSizes(ImageFormat.JPEG)
                ?.maxByOrNull { it.width.toLong() * it.height.toLong() }
            val mp = if (maxSize != null) (maxSize.width.toLong() * maxSize.height.toLong()) / 1_000_000.0 else 0.0
            minFocus >= 12f || (mp in 1.5..6.5)
        }

        val result = DiscoveredLenses(
            logicalBackId = logicalBack,
            mainBackId = logicalBack ?: mainBack,
            ultraWideBackId = if (logicalBack == null) ultraWide else null,
            telephotoBackId = if (logicalBack == null) teleEntry?.first else null,
            telephotoZoomRatio = teleZoom,
            macroBackId = macroBack,
            frontId = frontId,
        )
        Log.d(TAG, "Discovered universal lenses: $result")
        return result
    }

    fun probeActiveCamera(
        context: Context,
        cameraId: String,
        lensFacing: LensFacing,
        lenses: DiscoveredLenses,
    ): ProbedCameraHardware {
        val cm = context.getSystemService(CameraManager::class.java)
        val chars = runCatching { cm.getCameraCharacteristics(cameraId) }.getOrNull()
            ?: return ProbedCameraHardware(CameraCapabilities())

        val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)

        // Front cameras always support Screen Flash (white full-screen flash + permanent white ring-light!)
        val hwFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        val hasFlash = hwFlash || lensFacing == LensFacing.FRONT
        val supportsManual = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
        val supportsRaw = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)

        val isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val expRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val minFocus = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 10f

        // Check Android 12+ ULTRA_HIGH_RESOLUTION_SENSOR (native 50/108/200 MP JPEG)
        var nativeUhrSize: Size? = null
        var hasQuadBayerBinning = false
        var unbinnedSize: Size? = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val maxResMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION)
            nativeUhrSize = maxResMap?.getOutputSizes(ImageFormat.JPEG)?.maxByOrNull { it.width.toLong() * it.height.toLong() }

            val binning = chars.get(CameraCharacteristics.SENSOR_INFO_BINNING_FACTOR)
            val pixelArray = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
            if (binning != null && pixelArray != null && (binning.width > 1 || binning.height > 1)) {
                hasQuadBayerBinning = true
                unbinnedSize = Size(pixelArray.width * binning.width, pixelArray.height * binning.height)
            }
        }

        // RAW sensor size (often exposes full sensor / 12-bit DNG)
        val rawSize = map?.getOutputSizes(ImageFormat.RAW_SENSOR)?.maxByOrNull { it.width.toLong() * it.height.toLong() }

        // Build clean selectable Photo Resolution list from real JPEG output sizes
        val jpegSizes = map?.getOutputSizes(ImageFormat.JPEG)
            ?.sortedByDescending { it.width.toLong() * it.height.toLong() }
            .orEmpty()
        val maxStandard = jpegSizes.firstOrNull()
        val maxStdMp = if (maxStandard != null) {
            ((maxStandard.width.toLong() * maxStandard.height.toLong()) / 1_000_000.0).roundToInt().coerceAtLeast(1)
        } else 12

        val uhrTarget = nativeUhrSize ?: unbinnedSize
        val uhrMp = if (uhrTarget != null) {
            ((uhrTarget.width.toLong() * uhrTarget.height.toLong()) / 1_000_000.0).roundToInt()
        } else 0
        val supportsUhr = uhrMp > maxStdMp + 4 // e.g., 50 MP vs 13 MP

        val resolutionOptions = buildList {
            if (supportsUhr && uhrTarget != null) {
                add(
                    PhotoResolutionOption(
                        id = "ULTRA_HIGH_RES",
                        width = uhrTarget.width,
                        height = uhrTarget.height,
                        mpLabel = "$uhrMp MP",
                        isUltraHighRes = true,
                    )
                )
            }
            // Pick up to 4 distinct clean resolution tiers from real camera output sizes
            val picked = mutableListOf<Size>()
            for (sz in jpegSizes) {
                val mp = (sz.width.toLong() * sz.height.toLong()) / 1_000_000.0
                if (mp < 2.0) continue
                val ratio = sz.width.toFloat() / sz.height.toFloat()
                // Prefer native 4:3 sizes for the resolution picker (aspect ratio handles 16:9 / 1:1)
                if (ratio in 1.25f..1.42f) {
                    val alreadyClose = picked.any {
                        val pMp = (it.width.toLong() * it.height.toLong()) / 1_000_000.0
                        kotlin.math.abs(pMp - mp) < 2.2
                    }
                    if (!alreadyClose) picked.add(sz)
                }
                if (picked.size >= 4) break
            }
            if (picked.isEmpty() && maxStandard != null) picked.add(maxStandard)
            picked.forEachIndexed { idx, sz ->
                val mp = ((sz.width.toLong() * sz.height.toLong()) / 1_000_000.0).roundToInt().coerceAtLeast(1)
                add(
                    PhotoResolutionOption(
                        id = if (idx == 0) "AUTO" else "${sz.width}x${sz.height}",
                        width = sz.width,
                        height = sz.height,
                        mpLabel = "$mp MP",
                        isUltraHighRes = false,
                    )
                )
            }
        }

        // Video resolutions supported by MediaRecorder on this sensor
        val videoSizes = map?.getOutputSizes(MediaRecorder::class.java).orEmpty()
        val videoQualities = buildList {
            if (videoSizes.any { it.width >= 1280 && it.height >= 720 }) add(VideoQualityPreset.HD)
            if (videoSizes.any { it.width >= 1920 && it.height >= 1080 }) add(VideoQualityPreset.FHD)
            if (videoSizes.any { it.width >= 3840 && it.height >= 2160 }) add(VideoQualityPreset.UHD)
        }.ifEmpty { listOf(VideoQualityPreset.FHD) }

        // Video FPS supported (check standard AE ranges + high-speed 60/120/240fps capability)
        val aeRanges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES).orEmpty()
        val hsSizes = runCatching { map?.highSpeedVideoSizes }.getOrNull().orEmpty()
        val hsMaxFps = hsSizes.flatMap { sz ->
            runCatching { map?.getHighSpeedVideoFpsRangesFor(sz)?.toList().orEmpty() }.getOrDefault(emptyList())
        }.maxOfOrNull { it.upper } ?: 30

        val videoFpsList = buildList {
            if (aeRanges.any { it.upper >= 24 && it.lower <= 24 }) add(VideoFps.FPS_24)
            add(VideoFps.FPS_30)
            if (aeRanges.any { it.upper >= 60 } || hsMaxFps >= 60) add(VideoFps.FPS_60)
        }

        val slowMoList = buildList {
            if (hsMaxFps >= 120) add(SlowMoSpeed.FPS_120)
            if (hsMaxFps >= 240) add(SlowMoSpeed.FPS_240)
        }

        // Stabilization modes
        val stabModes = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) ?: IntArray(0)
        val oisModes = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) ?: IntArray(0)
        val supportsVideoStab = stabModes.contains(CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_ON) ||
            oisModes.contains(CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON) ||
            lensFacing == LensFacing.BACK
        val supportsPreviewStab = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            stabModes.contains(CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION)

        // Dynamic zoom stops tailored to THIS exact phone & active lens
        val maxDigitalZoom = (chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 4f).coerceAtMost(10f)
        val zoomRange = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
        } else null
        val hwMinZoom = zoomRange?.lower ?: 1.0f
        val hwMaxZoom = (zoomRange?.upper ?: maxDigitalZoom).coerceAtMost(10f)

        val isBack = lensFacing == LensFacing.BACK
        val hasUw = isBack && (hwMinZoom < 0.85f || lenses.ultraWideBackId != null)
        val hasTele = isBack && lenses.telephotoBackId != null
        val zoomStops = buildList {
            if (hasUw) add(if (hwMinZoom < 0.85f) (hwMinZoom * 10f).roundToInt() / 10f else 0.5f)
            add(1.0f)
            if (hasTele) {
                add(lenses.telephotoZoomRatio)
            } else if (hwMaxZoom >= 2.0f) {
                add(2.0f)
            }
            if (hwMaxZoom >= 5.0f && !contains(5.0f)) add(5.0f)
        }

        val capabilities = CameraCapabilities(
            zoomStops = zoomStops,
            hasUltraWide = hasUw,
            hasTelephoto = hasTele,
            hasFrontCamera = lenses.frontId != null,
            hasFlash = hasFlash,
            hasTorch = hasFlash,
            supportsManualPro = supportsManual,
            supportsRawDng = supportsRaw && rawSize != null,
            supportsUltraHighRes = supportsUhr,
            ultraHighResMp = uhrMp,
            isoMin = isoRange?.lower ?: 100,
            isoMax = (isoRange?.upper ?: 3200).coerceAtMost(12800),
            exposureMinNs = expRange?.lower ?: 100_000L,
            exposureMaxNs = expRange?.upper ?: 1_000_000_000L,
            maxFocusDiopters = minFocus.coerceAtLeast(1f),
            supportedVideoQualities = videoQualities,
            supportedVideoFps = videoFpsList,
            supportedSlowMoSpeeds = slowMoList,
            supportsVideoStab = supportsVideoStab,
            supportsPreviewStab = supportsPreviewStab || supportsVideoStab,
            photoResolutions = resolutionOptions,
        )

        Log.d(
            TAG,
            "Probed cam=$cameraId: UHR=$supportsUhr (${uhrMp}MP native=${nativeUhrSize != null} bin=$hasQuadBayerBinning), " +
                "RAW=${capabilities.supportsRawDng}, Pro=$supportsManual, SlowMo=$slowMoList, Stops=$zoomStops"
        )

        return ProbedCameraHardware(
            capabilities = capabilities,
            nativeUltraHighResSize = nativeUhrSize,
            hasQuadBayerBinning = hasQuadBayerBinning,
            unbinnedPixelSize = unbinnedSize,
            rawSensorSize = rawSize,
        )
    }
}
