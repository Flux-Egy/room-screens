package com.roomscreens.contentmirror

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat

/**
 * Per-session MediaProjection screen mirror controller (sections 9.4, 15.3, R-37, GT-8).
 * - Never embeds another app's window; always displays a non-dismissible SHARED SCREEN label.
 * - Uses Android 14+ MediaProjectionConfig.createConfigForUserChoice() so the user picks app-only or whole screen.
 * - Stops cleanly when consent is denied, screen locks, or system stops capture.
 */
class MirrorSessionController(
    private val context: Context,
    private val onFrame: (Bitmap) -> Unit,
    private val onStopped: (reason: String) -> Unit,
) {
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    val permanentLabel: String = "SHARED SCREEN"

    fun createConsentIntent(): Intent {
        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            mgr.createScreenCaptureIntent(MediaProjectionConfig.createConfigForUserChoice())
        } else {
            mgr.createScreenCaptureIntent()
        }
    }

    fun startForegroundAndProjection(resultCode: Int, data: Intent, width: Int = 720, height: Int = 405) {
        ScreenMirrorForegroundService.onStopRequested = {
            stop("Shared screen stopped from notification.")
        }
        ContextCompat.startForegroundService(context, Intent(context, ScreenMirrorForegroundService::class.java))

        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val mp = mgr.getMediaProjection(resultCode, data)
        if (mp == null) {
            stop("Screen capture consent was not granted.")
            return
        }
        projection = mp
        mp.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() {
                    stop("Shared screen ended by system.")
                }
            },
            mainHandler,
        )

        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        reader.setOnImageAvailableListener(
            { r ->
                val img = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    val plane = img.planes[0]
                    val buffer = plane.buffer
                    val pixelStride = plane.pixelStride
                    val rowStride = plane.rowStride
                    val rowPadding = rowStride - pixelStride * width
                    val bmp = Bitmap.createBitmap(
                        width + rowPadding / pixelStride,
                        height,
                        Bitmap.Config.ARGB_8888,
                    )
                    bmp.copyPixelsFromBuffer(buffer)
                    val cropped = if (bmp.width != width) Bitmap.createBitmap(bmp, 0, 0, width, height) else bmp
                    onFrame(cropped)
                } catch (_: Throwable) {
                    // Drop malformed frame without crashing app
                } finally {
                    img.close()
                }
            },
            mainHandler,
        )

        virtualDisplay = mp.createVirtualDisplay(
            "RoomScreensMirror",
            width,
            height,
            context.resources.displayMetrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            mainHandler,
        )
    }

    fun stop(reason: String = "Shared screen closed.") {
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        val mp = projection
        projection = null
        if (mp != null) {
            runCatching { mp.stop() }
        }
        context.stopService(Intent(context, ScreenMirrorForegroundService::class.java))
        onStopped(reason)
    }
}

/**
 * Honest intent launcher for separately user-installed third-party launchers/emulators
 * (section 10.2–10.4, GT-11, GT-12). Zero GPL code bundled or linked.
 */
object ExternalAppLauncher {
    data class ExternalAppSpec(
        val id: String,
        val displayName: String,
        val candidatePackages: List<String>,
        val honestNotice: String,
    )

    val ZALITH_LAUNCHER_2 = ExternalAppSpec(
        id = "zalith",
        displayName = "Zalith Launcher 2",
        candidatePackages = listOf("com.movtery.zalithlauncher", "com.movtery.zalithlauncher.v2"),
        honestNotice = "Zalith Launcher 2 is a separate third-party app (GPL-3.0) installed by you. Room Screens can launch it by intent and show it only as a user-consented SHARED SCREEN mirror; performance is unmeasured until gate GT-11 passes.",
    )

    val WINLATOR = ExternalAppSpec(
        id = "winlator",
        displayName = "Winlator",
        candidatePackages = listOf("com.winlator", "com.winlator.debug"),
        honestNotice = "Winlator is a separate third-party app installed by you. Room Screens can launch it by intent and show it only as a user-consented SHARED SCREEN mirror; performance is unmeasured until gate GT-12 passes.",
    )

    fun findLaunchIntent(context: Context, spec: ExternalAppSpec): Intent? {
        val pm = context.packageManager
        for (pkg in spec.candidatePackages) {
            val intent = pm.getLaunchIntentForPackage(pkg)
            if (intent != null) return intent
        }
        return null
    }
}
