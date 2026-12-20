package com.distantphoto.app.wear.presentation

import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.InputDeviceCompat
import androidx.core.view.ViewConfigurationCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.distantphoto.app.wear.data.WatchWearClient
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlin.math.abs

class MainActivity : ComponentActivity() {

    private lateinit var wearClient: WatchWearClient

    /**
     * Activity-level rotary stream (digital crown on OnePlus / Pixel Watch + physical & virtual
     * rotating bezel on Samsung Galaxy Watch). Intercepting here guarantees rotary zoom works
     * regardless of Compose focus state on any Wear OS vendor skin.
     */
    private val _rotaryZoomEvents = MutableSharedFlow<Float>(
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private var viewfinderRotaryActive: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        wearClient = WatchWearClient(applicationContext, lifecycleScope)

        setContent {
            DistantPhotoWearTheme {
                val linkStatus by wearClient.linkStatus.collectAsStateWithLifecycle()
                val cameraState by wearClient.cameraState.collectAsStateWithLifecycle()
                val lastThumbnail by wearClient.lastThumbnail.collectAsStateWithLifecycle()

                WatchCameraScreen(
                    linkStatus = linkStatus,
                    state = cameraState,
                    previewFrameFlow = wearClient.previewFrame,
                    lastThumbnail = lastThumbnail,
                    captureEvents = wearClient.captureEvents,
                    rotaryZoomEvents = _rotaryZoomEvents.asSharedFlow(),
                    onViewfinderRotaryActiveChanged = { active -> viewfinderRotaryActive = active },
                    onOverlayVisibleChanged = { overlayOpen -> wearClient.pauseDecoding = overlayOpen },
                    onWakePhone = { wearClient.wakePhone() },
                    onSendCommand = { wearClient.sendCommand(it) },
                    onHapticTick = { strong -> triggerHaptic(strong) },
                    onRotarySoftTick = { triggerRotaryHaptic() },
                )
            }
        }
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (viewfinderRotaryActive && ev.action == MotionEvent.ACTION_SCROLL) {
            val isRotary = ev.isFromSource(InputDeviceCompat.SOURCE_ROTARY_ENCODER) ||
                ev.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)
            val rawScroll = when {
                abs(ev.getAxisValue(MotionEvent.AXIS_SCROLL)) > 0f -> ev.getAxisValue(MotionEvent.AXIS_SCROLL)
                abs(ev.getAxisValue(MotionEvent.AXIS_VSCROLL)) > 0f -> ev.getAxisValue(MotionEvent.AXIS_VSCROLL)
                else -> 0f
            }
            if ((isRotary || rawScroll != 0f) && rawScroll != 0f) {
                val scrollFactor = ViewConfigurationCompat.getScaledVerticalScrollFactor(
                    ViewConfiguration.get(this),
                    this
                ).coerceAtLeast(32f)
                // Clockwise / up-crown rotation zooms IN (+), counter-clockwise zooms OUT (-)
                val scrollPx = -rawScroll * scrollFactor
                Log.d("WatchRotary", "Rotary event: raw=$rawScroll px=$scrollPx src=${ev.source}")
                _rotaryZoomEvents.tryEmit(scrollPx)
                return true
            }
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    private fun getDefaultVibrator(): Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Vibrator::class.java)
    }

    private fun triggerRotaryHaptic() {
        runCatching {
            val vibrator = getDefaultVibrator() ?: return
            if (!vibrator.hasVibrator()) return
            val effect = if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
            ) {
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.15f)
                    .compose()
            } else if (vibrator.hasAmplitudeControl()) {
                VibrationEffect.createOneShot(6L, 24)
            } else {
                VibrationEffect.createOneShot(5L, VibrationEffect.DEFAULT_AMPLITUDE)
            }
            vibrator.vibrate(effect)
        }
    }

    private fun triggerHaptic(strong: Boolean) {
        runCatching {
            val vibrator = getDefaultVibrator() ?: return
            if (!vibrator.hasVibrator()) return
            val effect = if (strong) {
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
            } else if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK)
            ) {
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.35f)
                    .compose()
            } else {
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
            }
            vibrator.vibrate(effect)
        }
    }

    override fun onResume() {
        super.onResume()
        wearClient.start()
    }

    override fun onPause() {
        super.onPause()
        wearClient.stop()
    }
}
