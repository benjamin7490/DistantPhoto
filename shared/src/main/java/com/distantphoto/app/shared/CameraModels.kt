package com.distantphoto.app.shared

import org.json.JSONArray
import org.json.JSONObject

enum class CaptureMode {
    PHOTO,
    VIDEO;

    companion object {
        fun fromName(name: String?): CaptureMode =
            entries.firstOrNull { it.name == name } ?: PHOTO
    }
}

enum class PhotoSubMode {
    NIGHT,
    PORTRAIT,
    STANDARD,
    MACRO,
    HDR,
    PRO,
    INTERVAL;

    companion object {
        fun fromName(name: String?): PhotoSubMode =
            entries.firstOrNull { it.name == name } ?: STANDARD
    }
}

enum class VideoSubMode {
    SLOW_MOTION,
    STANDARD,
    TIMELAPSE;

    companion object {
        fun fromName(name: String?): VideoSubMode =
            entries.firstOrNull { it.name == name } ?: STANDARD
    }
}

enum class PhotoAspectRatio(val label: String, val portraitRatio: Float) {
    RATIO_4_3("4:3", 3f / 4f),
    RATIO_16_9("16:9", 9f / 16f),
    RATIO_1_1("1:1", 1f);

    companion object {
        fun fromName(name: String?): PhotoAspectRatio =
            entries.firstOrNull { it.name == name } ?: RATIO_4_3
    }
}

enum class GridOverlayMode {
    OFF,
    THIRDS,
    SQUARE_4X4,
    GOLDEN;

    companion object {
        fun fromName(name: String?): GridOverlayMode =
            entries.firstOrNull { it.name == name } ?: THIRDS
    }
}

enum class FlashMode {
    OFF,
    AUTO,
    ON,
    TORCH;

    companion object {
        fun fromName(name: String?): FlashMode =
            entries.firstOrNull { it.name == name } ?: AUTO
    }
}

enum class LensFacing {
    BACK,
    FRONT;

    companion object {
        fun fromName(name: String?): LensFacing =
            entries.firstOrNull { it.name == name } ?: BACK
    }
}

enum class CameraExtensionMode {
    NONE,
    AUTO,
    HDR,
    NIGHT,
    BOKEH;

    companion object {
        fun fromName(name: String?): CameraExtensionMode =
            entries.firstOrNull { it.name == name } ?: NONE
    }
}

enum class VideoQualityPreset(val label: String) {
    HD("720p"),
    FHD("1080p"),
    UHD("4K");

    companion object {
        fun fromName(name: String?): VideoQualityPreset =
            entries.firstOrNull { it.name == name } ?: FHD
    }
}

enum class VideoFps(val fps: Int, val label: String) {
    FPS_24(24, "24 fps"),
    FPS_30(30, "30 fps"),
    FPS_60(60, "60 fps");

    companion object {
        fun fromName(name: String?): VideoFps =
            entries.firstOrNull { it.name == name } ?: FPS_30
    }
}

enum class SlowMoSpeed(val fps: Int, val label: String, val factorLabel: String) {
    FPS_120(120, "120 fps", "4×"),
    FPS_240(240, "240 fps", "8×");

    companion object {
        fun fromName(name: String?): SlowMoSpeed =
            entries.firstOrNull { it.name == name } ?: FPS_120
    }
}

enum class TimelapseSpeed(val multiplier: Int, val label: String) {
    X2(2, "2×"),
    X5(5, "5×"),
    X10(10, "10×"),
    X30(30, "30×");

    companion object {
        fun fromName(name: String?): TimelapseSpeed =
            entries.firstOrNull { it.name == name } ?: X10
    }
}

enum class VideoStabilizationMode {
    OFF,
    STANDARD,
    ULTRA;

    companion object {
        fun fromName(name: String?): VideoStabilizationMode =
            entries.firstOrNull { it.name == name } ?: STANDARD
    }
}

enum class WhiteBalancePreset {
    AUTO,
    DAYLIGHT,
    CLOUDY,
    INCANDESCENT,
    FLUORESCENT;

    companion object {
        fun fromName(name: String?): WhiteBalancePreset =
            entries.firstOrNull { it.name == name } ?: AUTO
    }
}

enum class PreviewQuality(
    val maxDimension: Int,
    val jpegQuality: Int,
    val targetFps: Int,
) {
    ECO(200, 38, 25),
    BALANCED(256, 46, 20),
    SHARP(360, 60, 14);

    companion object {
        fun fromName(name: String?): PreviewQuality =
            entries.firstOrNull { it.name == name } ?: BALANCED
    }
}

data class PhotoResolutionOption(
    val id: String,          // "AUTO", "ULTRA_50MP", or "4096x3072"
    val width: Int,
    val height: Int,
    val mpLabel: String,     // e.g. "50 MP", "13 MP", "8 MP"
    val isUltraHighRes: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("w", width)
        put("h", height)
        put("mp", mpLabel)
        put("uhr", isUltraHighRes)
    }

    companion object {
        fun fromJson(obj: JSONObject): PhotoResolutionOption = PhotoResolutionOption(
            id = obj.optString("id", "AUTO"),
            width = obj.optInt("w", 0),
            height = obj.optInt("h", 0),
            mpLabel = obj.optString("mp", ""),
            isUltraHighRes = obj.optBoolean("uhr", false),
        )
    }
}

/**
 * Dynamically probed hardware capabilities of the active camera on ANY Android device.
 * Both Phone UI and Wear OS UI automatically enable/disable features based on this snapshot.
 */
data class CameraCapabilities(
    val zoomStops: List<Float> = listOf(1.0f, 2.0f, 5.0f),
    val hasUltraWide: Boolean = false,
    val hasTelephoto: Boolean = false,
    val hasFrontCamera: Boolean = true,
    val hasFlash: Boolean = true,
    val hasTorch: Boolean = true,
    val supportsManualPro: Boolean = true,
    val supportsRawDng: Boolean = false,
    val supportsUltraHighRes: Boolean = false,
    val ultraHighResMp: Int = 0,
    val isoMin: Int = 100,
    val isoMax: Int = 3200,
    val exposureMinNs: Long = 100_000L,
    val exposureMaxNs: Long = 1_000_000_000L,
    val maxFocusDiopters: Float = 10f,
    val supportedVideoQualities: List<VideoQualityPreset> = listOf(VideoQualityPreset.HD, VideoQualityPreset.FHD, VideoQualityPreset.UHD),
    val supportedVideoFps: List<VideoFps> = listOf(VideoFps.FPS_24, VideoFps.FPS_30, VideoFps.FPS_60),
    val supportedSlowMoSpeeds: List<SlowMoSpeed> = listOf(SlowMoSpeed.FPS_120),
    val supportsVideoStab: Boolean = true,
    val supportsPreviewStab: Boolean = true,
    val photoResolutions: List<PhotoResolutionOption> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("zoomStops", JSONArray().apply { zoomStops.forEach { put(it.toDouble()) } })
        put("hasUltraWide", hasUltraWide)
        put("hasTelephoto", hasTelephoto)
        put("hasFrontCamera", hasFrontCamera)
        put("hasFlash", hasFlash)
        put("hasTorch", hasTorch)
        put("supportsManualPro", supportsManualPro)
        put("supportsRawDng", supportsRawDng)
        put("supportsUltraHighRes", supportsUltraHighRes)
        put("ultraHighResMp", ultraHighResMp)
        put("isoMin", isoMin)
        put("isoMax", isoMax)
        put("exposureMinNs", exposureMinNs)
        put("exposureMaxNs", exposureMaxNs)
        put("maxFocusDiopters", maxFocusDiopters.toDouble())
        put("videoQualities", JSONArray().apply { supportedVideoQualities.forEach { put(it.name) } })
        put("videoFps", JSONArray().apply { supportedVideoFps.forEach { put(it.name) } })
        put("slowMoSpeeds", JSONArray().apply { supportedSlowMoSpeeds.forEach { put(it.name) } })
        put("supportsVideoStab", supportsVideoStab)
        put("supportsPreviewStab", supportsPreviewStab)
        put("photoResolutions", JSONArray().apply { photoResolutions.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(obj: JSONObject?): CameraCapabilities {
            if (obj == null) return CameraCapabilities()
            val stops = mutableListOf<Float>()
            obj.optJSONArray("zoomStops")?.let { arr ->
                for (i in 0 until arr.length()) stops.add(arr.optDouble(i, 1.0).toFloat())
            }
            val vq = mutableListOf<VideoQualityPreset>()
            obj.optJSONArray("videoQualities")?.let { arr ->
                for (i in 0 until arr.length()) vq.add(VideoQualityPreset.fromName(arr.optString(i)))
            }
            val vf = mutableListOf<VideoFps>()
            obj.optJSONArray("videoFps")?.let { arr ->
                for (i in 0 until arr.length()) vf.add(VideoFps.fromName(arr.optString(i)))
            }
            val sm = mutableListOf<SlowMoSpeed>()
            obj.optJSONArray("slowMoSpeeds")?.let { arr ->
                for (i in 0 until arr.length()) sm.add(SlowMoSpeed.fromName(arr.optString(i)))
            }
            val resList = mutableListOf<PhotoResolutionOption>()
            obj.optJSONArray("photoResolutions")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { resList.add(PhotoResolutionOption.fromJson(it)) }
                }
            }
            return CameraCapabilities(
                zoomStops = stops.ifEmpty { listOf(1.0f, 2.0f) },
                hasUltraWide = obj.optBoolean("hasUltraWide", false),
                hasTelephoto = obj.optBoolean("hasTelephoto", false),
                hasFrontCamera = obj.optBoolean("hasFrontCamera", true),
                hasFlash = obj.optBoolean("hasFlash", true),
                hasTorch = obj.optBoolean("hasTorch", true),
                supportsManualPro = obj.optBoolean("supportsManualPro", true),
                supportsRawDng = obj.optBoolean("supportsRawDng", false),
                supportsUltraHighRes = obj.optBoolean("supportsUltraHighRes", false),
                ultraHighResMp = obj.optInt("ultraHighResMp", 0),
                isoMin = obj.optInt("isoMin", 100),
                isoMax = obj.optInt("isoMax", 3200),
                exposureMinNs = obj.optLong("exposureMinNs", 100_000L),
                exposureMaxNs = obj.optLong("exposureMaxNs", 1_000_000_000L),
                maxFocusDiopters = obj.optDouble("maxFocusDiopters", 10.0).toFloat(),
                supportedVideoQualities = vq.ifEmpty { listOf(VideoQualityPreset.FHD) },
                supportedVideoFps = vf.ifEmpty { listOf(VideoFps.FPS_30) },
                supportedSlowMoSpeeds = sm,
                supportsVideoStab = obj.optBoolean("supportsVideoStab", true),
                supportsPreviewStab = obj.optBoolean("supportsPreviewStab", false),
                photoResolutions = resList,
            )
        }
    }
}

data class RemoteCameraState(
    val mode: CaptureMode = CaptureMode.PHOTO,
    val photoSubMode: PhotoSubMode = PhotoSubMode.STANDARD,
    val videoSubMode: VideoSubMode = VideoSubMode.STANDARD,
    val lensFacing: LensFacing = LensFacing.BACK,
    val flashMode: FlashMode = FlashMode.OFF,
    val timerSeconds: Int = 0,
    val countdownRemaining: Int = 0,
    val isRecording: Boolean = false,
    val isVideoPaused: Boolean = false,
    val recordingDurationSec: Long = 0L,
    val isCapturingPhoto: Boolean = false,
    val multiFrameProgress: Float = 0f,
    val isBurstHolding: Boolean = false,
    val burstHoldCount: Int = 0,
    val highResMode: Boolean = true,
    val selectedResolutionId: String = "AUTO",
    val maxMpLabel: String = "13 MP",
    val rawDngEnabled: Boolean = false,
    val aiEnhanceEnabled: Boolean = true,
    val superNightMode: Boolean = false,
    val photoAspectRatio: PhotoAspectRatio = PhotoAspectRatio.RATIO_4_3,
    val gridMode: GridOverlayMode = GridOverlayMode.THIRDS,
    val mirrorSelfie: Boolean = true,
    val shutterSoundEnabled: Boolean = true,
    val aeAfLocked: Boolean = false,
    val zoomRatio: Float = 1.0f,
    val minZoomRatio: Float = 1.0f,
    val maxZoomRatio: Float = 10.0f,
    val videoQuality: VideoQualityPreset = VideoQualityPreset.FHD,
    val videoFps: VideoFps = VideoFps.FPS_30,
    val videoStabilization: VideoStabilizationMode = VideoStabilizationMode.STANDARD,
    val slowMoSpeed: SlowMoSpeed = SlowMoSpeed.FPS_120,
    val timelapseSpeed: TimelapseSpeed = TimelapseSpeed.X10,
    val recordAudio: Boolean = true,
    val intervalSeconds: Int = 2,
    val intervalTotalCount: Int = 5,
    val intervalCapturedCount: Int = 0,
    val isIntervalRunning: Boolean = false,
    val proIso: Int = 0,
    val proShutterNs: Long = 0L,
    val proWb: WhiteBalancePreset = WhiteBalancePreset.AUTO,
    val proFocusDistance: Float = -1f,
    val extensionMode: CameraExtensionMode = CameraExtensionMode.NONE,
    val availableExtensions: List<CameraExtensionMode> = listOf(CameraExtensionMode.NONE),
    val previewQuality: PreviewQuality = PreviewQuality.BALANCED,
    val stealthDimScreen: Boolean = false,
    val previewRotationDeg: Int = 0,
    val cameraReady: Boolean = false,
    val phoneName: String = "Phone",
    val streamFps: Int = 0,
    val hasThumbnail: Boolean = false,
    val wifiHost: String = "",
    val wifiPort: Int = 0,
    val capabilities: CameraCapabilities = CameraCapabilities(),
) {
    fun toJsonBytes(): ByteArray = toJson().toByteArray(Charsets.UTF_8)

    fun toJson(): String = JSONObject().apply {
        put("mode", mode.name)
        put("photoSubMode", photoSubMode.name)
        put("videoSubMode", videoSubMode.name)
        put("lensFacing", lensFacing.name)
        put("flashMode", flashMode.name)
        put("timerSeconds", timerSeconds)
        put("countdownRemaining", countdownRemaining)
        put("isRecording", isRecording)
        put("isVideoPaused", isVideoPaused)
        put("recordingDurationSec", recordingDurationSec)
        put("isCapturingPhoto", isCapturingPhoto)
        put("multiFrameProgress", multiFrameProgress.toDouble())
        put("isBurstHolding", isBurstHolding)
        put("burstHoldCount", burstHoldCount)
        put("highResMode", highResMode)
        put("selectedResolutionId", selectedResolutionId)
        put("maxMpLabel", maxMpLabel)
        put("rawDngEnabled", rawDngEnabled)
        put("aiEnhanceEnabled", aiEnhanceEnabled)
        put("superNightMode", superNightMode)
        put("photoAspectRatio", photoAspectRatio.name)
        put("gridMode", gridMode.name)
        put("mirrorSelfie", mirrorSelfie)
        put("shutterSoundEnabled", shutterSoundEnabled)
        put("aeAfLocked", aeAfLocked)
        put("zoomRatio", zoomRatio.toDouble())
        put("minZoomRatio", minZoomRatio.toDouble())
        put("maxZoomRatio", maxZoomRatio.toDouble())
        put("videoQuality", videoQuality.name)
        put("videoFps", videoFps.name)
        put("videoStabilization", videoStabilization.name)
        put("slowMoSpeed", slowMoSpeed.name)
        put("timelapseSpeed", timelapseSpeed.name)
        put("recordAudio", recordAudio)
        put("intervalSeconds", intervalSeconds)
        put("intervalTotalCount", intervalTotalCount)
        put("intervalCapturedCount", intervalCapturedCount)
        put("isIntervalRunning", isIntervalRunning)
        put("proIso", proIso)
        put("proShutterNs", proShutterNs)
        put("proWb", proWb.name)
        put("proFocusDistance", proFocusDistance.toDouble())
        put("extensionMode", extensionMode.name)
        put("availableExtensions", JSONArray().apply { availableExtensions.forEach { put(it.name) } })
        put("previewQuality", previewQuality.name)
        put("stealthDimScreen", stealthDimScreen)
        put("previewRotationDeg", previewRotationDeg)
        put("cameraReady", cameraReady)
        put("phoneName", phoneName)
        put("streamFps", streamFps)
        put("hasThumbnail", hasThumbnail)
        put("wifiHost", wifiHost)
        put("wifiPort", wifiPort)
        put("capabilities", capabilities.toJson())
    }.toString()

    companion object {
        fun fromJsonBytes(bytes: ByteArray): RemoteCameraState =
            fromJson(String(bytes, Charsets.UTF_8))

        fun fromJson(raw: String): RemoteCameraState = runCatching {
            val obj = JSONObject(raw)
            val extList = mutableListOf<CameraExtensionMode>()
            obj.optJSONArray("availableExtensions")?.let { arr ->
                for (i in 0 until arr.length()) extList.add(CameraExtensionMode.fromName(arr.optString(i)))
            }
            if (extList.isEmpty()) extList.add(CameraExtensionMode.NONE)

            RemoteCameraState(
                mode = CaptureMode.fromName(obj.optString("mode")),
                photoSubMode = PhotoSubMode.fromName(obj.optString("photoSubMode")),
                videoSubMode = VideoSubMode.fromName(obj.optString("videoSubMode")),
                lensFacing = LensFacing.fromName(obj.optString("lensFacing")),
                flashMode = FlashMode.fromName(obj.optString("flashMode")),
                timerSeconds = obj.optInt("timerSeconds", 0),
                countdownRemaining = obj.optInt("countdownRemaining", 0),
                isRecording = obj.optBoolean("isRecording", false),
                isVideoPaused = obj.optBoolean("isVideoPaused", false),
                recordingDurationSec = obj.optLong("recordingDurationSec", 0L),
                isCapturingPhoto = obj.optBoolean("isCapturingPhoto", false),
                multiFrameProgress = obj.optDouble("multiFrameProgress", 0.0).toFloat(),
                isBurstHolding = obj.optBoolean("isBurstHolding", false),
                burstHoldCount = obj.optInt("burstHoldCount", 0),
                highResMode = obj.optBoolean("highResMode", true),
                selectedResolutionId = obj.optString("selectedResolutionId", "AUTO"),
                maxMpLabel = obj.optString("maxMpLabel", "13 MP"),
                rawDngEnabled = obj.optBoolean("rawDngEnabled", false),
                aiEnhanceEnabled = obj.optBoolean("aiEnhanceEnabled", true),
                superNightMode = obj.optBoolean("superNightMode", false),
                photoAspectRatio = PhotoAspectRatio.fromName(obj.optString("photoAspectRatio")),
                gridMode = GridOverlayMode.fromName(obj.optString("gridMode")),
                mirrorSelfie = obj.optBoolean("mirrorSelfie", true),
                shutterSoundEnabled = obj.optBoolean("shutterSoundEnabled", true),
                aeAfLocked = obj.optBoolean("aeAfLocked", false),
                zoomRatio = obj.optDouble("zoomRatio", 1.0).toFloat(),
                minZoomRatio = obj.optDouble("minZoomRatio", 1.0).toFloat(),
                maxZoomRatio = obj.optDouble("maxZoomRatio", 10.0).toFloat(),
                videoQuality = VideoQualityPreset.fromName(obj.optString("videoQuality")),
                videoFps = VideoFps.fromName(obj.optString("videoFps")),
                videoStabilization = VideoStabilizationMode.fromName(obj.optString("videoStabilization")),
                slowMoSpeed = SlowMoSpeed.fromName(obj.optString("slowMoSpeed")),
                timelapseSpeed = TimelapseSpeed.fromName(obj.optString("timelapseSpeed")),
                recordAudio = obj.optBoolean("recordAudio", true),
                intervalSeconds = obj.optInt("intervalSeconds", 2),
                intervalTotalCount = obj.optInt("intervalTotalCount", 5),
                intervalCapturedCount = obj.optInt("intervalCapturedCount", 0),
                isIntervalRunning = obj.optBoolean("isIntervalRunning", false),
                proIso = obj.optInt("proIso", 0),
                proShutterNs = obj.optLong("proShutterNs", 0L),
                proWb = WhiteBalancePreset.fromName(obj.optString("proWb")),
                proFocusDistance = obj.optDouble("proFocusDistance", -1.0).toFloat(),
                extensionMode = CameraExtensionMode.fromName(obj.optString("extensionMode")),
                availableExtensions = extList,
                previewQuality = PreviewQuality.fromName(obj.optString("previewQuality")),
                stealthDimScreen = obj.optBoolean("stealthDimScreen", false),
                previewRotationDeg = obj.optInt("previewRotationDeg", 0),
                cameraReady = obj.optBoolean("cameraReady", false),
                phoneName = obj.optString("phoneName", "Phone"),
                streamFps = obj.optInt("streamFps", 0),
                hasThumbnail = obj.optBoolean("hasThumbnail", false),
                wifiHost = obj.optString("wifiHost", ""),
                wifiPort = obj.optInt("wifiPort", 0),
                capabilities = CameraCapabilities.fromJson(obj.optJSONObject("capabilities")),
            )
        }.getOrDefault(RemoteCameraState())
    }
}

sealed class RemoteCommand {
    data object Shutter : RemoteCommand()
    data object StartBurstHold : RemoteCommand()
    data object StopBurstHold : RemoteCommand()
    data object CancelCountdown : RemoteCommand()
    data object ToggleVideoPause : RemoteCommand()
    data class SetMode(val mode: CaptureMode) : RemoteCommand()
    data class SetPhotoSubMode(val subMode: PhotoSubMode) : RemoteCommand()
    data class SetVideoSubMode(val subMode: VideoSubMode) : RemoteCommand()
    data class SetHighResMode(val enabled: Boolean) : RemoteCommand()
    data class SetPhotoResolution(val resolutionId: String) : RemoteCommand()
    data class SetRawDng(val enabled: Boolean) : RemoteCommand()
    data class SetAiEnhance(val enabled: Boolean) : RemoteCommand()
    data class SetSuperNightMode(val enabled: Boolean) : RemoteCommand()
    data class SetAspectRatio(val ratio: PhotoAspectRatio) : RemoteCommand()
    data object ToggleLens : RemoteCommand()
    data class SetFlash(val flash: FlashMode) : RemoteCommand()
    data object CycleFlash : RemoteCommand()
    data class SetTimer(val seconds: Int) : RemoteCommand()
    data class SetZoom(val ratio: Float) : RemoteCommand()
    data class ZoomDelta(val delta: Float) : RemoteCommand()
    data class TapToFocus(val nx: Float, val ny: Float) : RemoteCommand()
    data class LockAeAf(val nx: Float, val ny: Float) : RemoteCommand()
    data object UnlockAeAf : RemoteCommand()
    data class SetExtension(val extension: CameraExtensionMode) : RemoteCommand()
    data class SetVideoQuality(val quality: VideoQualityPreset) : RemoteCommand()
    data class SetVideoFps(val fps: VideoFps) : RemoteCommand()
    data class SetVideoStabilization(val stabilization: VideoStabilizationMode) : RemoteCommand()
    data class SetSlowMoSpeed(val speed: SlowMoSpeed) : RemoteCommand()
    data class SetTimelapseSpeed(val speed: TimelapseSpeed) : RemoteCommand()
    data class SetIntervalConfig(val seconds: Int, val count: Int) : RemoteCommand()
    data class SetRecordAudio(val enabled: Boolean) : RemoteCommand()
    data class SetPreviewQuality(val quality: PreviewQuality) : RemoteCommand()
    data class SetStealthDim(val enabled: Boolean) : RemoteCommand()
    data object RequestState : RemoteCommand()
    data object RequestThumbnail : RemoteCommand()

    fun toJsonBytes(): ByteArray = JSONObject().apply {
        when (this@RemoteCommand) {
            Shutter -> put("type", "SHUTTER")
            StartBurstHold -> put("type", "START_BURST_HOLD")
            StopBurstHold -> put("type", "STOP_BURST_HOLD")
            CancelCountdown -> put("type", "CANCEL_COUNTDOWN")
            ToggleVideoPause -> put("type", "TOGGLE_VIDEO_PAUSE")
            is SetMode -> { put("type", "SET_MODE"); put("mode", mode.name) }
            is SetPhotoSubMode -> { put("type", "SET_PHOTO_SUBMODE"); put("subMode", subMode.name) }
            is SetVideoSubMode -> { put("type", "SET_VIDEO_SUBMODE"); put("subMode", subMode.name) }
            is SetHighResMode -> { put("type", "SET_HIGH_RES"); put("enabled", enabled) }
            is SetPhotoResolution -> { put("type", "SET_PHOTO_RES"); put("resolutionId", resolutionId) }
            is SetRawDng -> { put("type", "SET_RAW_DNG"); put("enabled", enabled) }
            is SetAiEnhance -> { put("type", "SET_AI_ENHANCE"); put("enabled", enabled) }
            is SetSuperNightMode -> { put("type", "SET_SUPER_NIGHT"); put("enabled", enabled) }
            is SetAspectRatio -> { put("type", "SET_ASPECT_RATIO"); put("ratio", ratio.name) }
            ToggleLens -> put("type", "TOGGLE_LENS")
            is SetFlash -> { put("type", "SET_FLASH"); put("flash", flash.name) }
            CycleFlash -> put("type", "CYCLE_FLASH")
            is SetTimer -> { put("type", "SET_TIMER"); put("seconds", seconds) }
            is SetZoom -> { put("type", "SET_ZOOM"); put("ratio", ratio.toDouble()) }
            is ZoomDelta -> { put("type", "ZOOM_DELTA"); put("delta", delta.toDouble()) }
            is TapToFocus -> { put("type", "TAP_TO_FOCUS"); put("nx", nx.toDouble()); put("ny", ny.toDouble()) }
            is LockAeAf -> { put("type", "LOCK_AE_AF"); put("nx", nx.toDouble()); put("ny", ny.toDouble()) }
            UnlockAeAf -> put("type", "UNLOCK_AE_AF")
            is SetExtension -> { put("type", "SET_EXTENSION"); put("extension", extension.name) }
            is SetVideoQuality -> { put("type", "SET_VIDEO_QUALITY"); put("quality", quality.name) }
            is SetVideoFps -> { put("type", "SET_VIDEO_FPS"); put("fps", fps.name) }
            is SetVideoStabilization -> { put("type", "SET_VIDEO_STABILIZATION"); put("stabilization", stabilization.name) }
            is SetSlowMoSpeed -> { put("type", "SET_SLOWMO_SPEED"); put("speed", speed.name) }
            is SetTimelapseSpeed -> { put("type", "SET_TIMELAPSE_SPEED"); put("speed", speed.name) }
            is SetIntervalConfig -> { put("type", "SET_INTERVAL_CONFIG"); put("seconds", seconds); put("count", count) }
            is SetRecordAudio -> { put("type", "SET_RECORD_AUDIO"); put("enabled", enabled) }
            is SetPreviewQuality -> { put("type", "SET_PREVIEW_QUALITY"); put("quality", quality.name) }
            is SetStealthDim -> { put("type", "SET_STEALTH_DIM"); put("enabled", enabled) }
            RequestState -> put("type", "REQUEST_STATE")
            RequestThumbnail -> put("type", "REQUEST_THUMBNAIL")
        }
    }.toString().toByteArray(Charsets.UTF_8)

    companion object {
        fun fromJsonBytes(bytes: ByteArray): RemoteCommand? = runCatching {
            val obj = JSONObject(String(bytes, Charsets.UTF_8))
            when (obj.optString("type")) {
                "SHUTTER" -> Shutter
                "START_BURST_HOLD" -> StartBurstHold
                "STOP_BURST_HOLD" -> StopBurstHold
                "CANCEL_COUNTDOWN" -> CancelCountdown
                "TOGGLE_VIDEO_PAUSE" -> ToggleVideoPause
                "SET_MODE" -> SetMode(CaptureMode.fromName(obj.optString("mode")))
                "SET_PHOTO_SUBMODE" -> SetPhotoSubMode(PhotoSubMode.fromName(obj.optString("subMode")))
                "SET_VIDEO_SUBMODE" -> SetVideoSubMode(VideoSubMode.fromName(obj.optString("subMode")))
                "SET_HIGH_RES" -> SetHighResMode(obj.optBoolean("enabled", true))
                "SET_PHOTO_RES" -> SetPhotoResolution(obj.optString("resolutionId", "AUTO"))
                "SET_RAW_DNG" -> SetRawDng(obj.optBoolean("enabled", false))
                "SET_AI_ENHANCE" -> SetAiEnhance(obj.optBoolean("enabled", true))
                "SET_SUPER_NIGHT" -> SetSuperNightMode(obj.optBoolean("enabled", false))
                "SET_ASPECT_RATIO" -> SetAspectRatio(PhotoAspectRatio.fromName(obj.optString("ratio")))
                "TOGGLE_LENS" -> ToggleLens
                "SET_FLASH" -> SetFlash(FlashMode.fromName(obj.optString("flash")))
                "CYCLE_FLASH" -> CycleFlash
                "SET_TIMER" -> SetTimer(obj.optInt("seconds", 0))
                "SET_ZOOM" -> SetZoom(obj.optDouble("ratio", 1.0).toFloat())
                "ZOOM_DELTA" -> ZoomDelta(obj.optDouble("delta", 0.0).toFloat())
                "TAP_TO_FOCUS" -> TapToFocus(
                    nx = obj.optDouble("nx", 0.5).toFloat().coerceIn(0f, 1f),
                    ny = obj.optDouble("ny", 0.5).toFloat().coerceIn(0f, 1f),
                )
                "LOCK_AE_AF" -> LockAeAf(
                    nx = obj.optDouble("nx", 0.5).toFloat().coerceIn(0f, 1f),
                    ny = obj.optDouble("ny", 0.5).toFloat().coerceIn(0f, 1f),
                )
                "UNLOCK_AE_AF" -> UnlockAeAf
                "SET_EXTENSION" -> SetExtension(CameraExtensionMode.fromName(obj.optString("extension")))
                "SET_VIDEO_QUALITY" -> SetVideoQuality(VideoQualityPreset.fromName(obj.optString("quality")))
                "SET_VIDEO_FPS" -> SetVideoFps(VideoFps.fromName(obj.optString("fps")))
                "SET_VIDEO_STABILIZATION" -> SetVideoStabilization(VideoStabilizationMode.fromName(obj.optString("stabilization")))
                "SET_SLOWMO_SPEED" -> SetSlowMoSpeed(SlowMoSpeed.fromName(obj.optString("speed")))
                "SET_TIMELAPSE_SPEED" -> SetTimelapseSpeed(TimelapseSpeed.fromName(obj.optString("speed")))
                "SET_INTERVAL_CONFIG" -> SetIntervalConfig(obj.optInt("seconds", 2), obj.optInt("count", 5))
                "SET_RECORD_AUDIO" -> SetRecordAudio(obj.optBoolean("enabled", true))
                "SET_PREVIEW_QUALITY" -> SetPreviewQuality(PreviewQuality.fromName(obj.optString("quality")))
                "SET_STEALTH_DIM" -> SetStealthDim(obj.optBoolean("enabled", false))
                "REQUEST_STATE" -> RequestState
                "REQUEST_THUMBNAIL" -> RequestThumbnail
                else -> null
            }
        }.getOrNull()
    }
}

data class CaptureEvent(
    val kind: Kind,
    val message: String = "",
) {
    enum class Kind {
        PHOTO_SAVED,
        VIDEO_STARTED,
        VIDEO_SAVED,
        ERROR,
        FOCUS_TRIGGERED,
    }

    fun toJsonBytes(): ByteArray = JSONObject().apply {
        put("kind", kind.name)
        put("message", message)
    }.toString().toByteArray(Charsets.UTF_8)

    companion object {
        fun fromJsonBytes(bytes: ByteArray): CaptureEvent? = runCatching {
            val obj = JSONObject(String(bytes, Charsets.UTF_8))
            val kind = Kind.entries.firstOrNull { it.name == obj.optString("kind") } ?: return null
            CaptureEvent(kind, obj.optString("message", ""))
        }.getOrNull()
    }
}
