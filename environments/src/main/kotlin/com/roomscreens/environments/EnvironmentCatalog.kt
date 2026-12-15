package com.roomscreens.environments

import android.graphics.Bitmap
import android.graphics.Color
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class EnvironmentSet {
    DEFAULT_SIX,
    EXTENDED_FOUR,
}

enum class EnvironmentScene(
    val id: String,
    val arabicLabel: String,
    val englishLabel: String,
    val set: EnvironmentSet,
    val usesCamera: Boolean = false,
) {
    YOUR_ROOM("your_room", "غرفتك", "Your Room", EnvironmentSet.DEFAULT_SIX, usesCamera = true),
    BEACH("beach", "شاطئ", "Beach", EnvironmentSet.DEFAULT_SIX),
    DARK_CINEMA("dark_cinema", "سينما مظلمة", "Dark Cinema", EnvironmentSet.DEFAULT_SIX),
    LUXURY_LOUNGE("luxury_lounge", "صالة فخمة", "Luxury Lounge", EnvironmentSet.DEFAULT_SIX),
    STARRY_NIGHT("starry_night", "ليل النجوم", "Starry Night", EnvironmentSet.DEFAULT_SIX),
    LAKE("lake", "بحيرة", "Lake", EnvironmentSet.DEFAULT_SIX),
    NIGHT_FOREST_CAMPFIRE("night_forest_campfire", "غابة ليلية مع نار", "Night Forest & Campfire", EnvironmentSet.EXTENDED_FOUR),
    DESERT("desert", "صحراء", "Desert", EnvironmentSet.EXTENDED_FOUR),
    SNOW("snow", "ثلج", "Snow", EnvironmentSet.EXTENDED_FOUR),
    DAY_FOREST("day_forest", "غابة نهارية", "Day Forest", EnvironmentSet.EXTENDED_FOUR),
    ;

    /** Bundled 360-degree equirectangular panorama filename under `assets/environments/`, or null for camera passthrough. */
    val assetFileName: String?
        get() = if (usesCamera) null else "$id.jpg"

    /** Bundled 16:9 preview thumbnail filename under `assets/environments/`, or null for camera passthrough. */
    val thumbnailFileName: String?
        get() = if (usesCamera) null else "thumb_$id.jpg"

    /** Relative Android asset path for the 360-degree equirectangular panorama, or null for camera passthrough. */
    val panoramaAssetPath: String?
        get() = assetFileName?.let { "${EnvironmentAssetLoader.ASSETS_DIRECTORY}/$it" }

    /** Relative Android asset path for the preview thumbnail, or null for camera passthrough. */
    val thumbnailAssetPath: String?
        get() = thumbnailFileName?.let { "${EnvironmentAssetLoader.ASSETS_DIRECTORY}/$it" }

    companion object {
        fun byId(id: String): EnvironmentScene = entries.firstOrNull { it.id == id } ?: YOUR_ROOM
        fun defaultSet(): List<EnvironmentScene> = entries.filter { it.set == EnvironmentSet.DEFAULT_SIX }
        fun extendedSet(): List<EnvironmentScene> = entries.filter { it.set == EnvironmentSet.EXTENDED_FOUR }
        fun virtualScenes(): List<EnvironmentScene> = entries.filter { !it.usesCamera }
    }
}

/**
 * Generates original seamless equirectangular panorama bitmaps (periodic in longitude u)
 * with zero seam at u = 0 / u = 1 (section 11.4, R-26).
 */
object ProceduralPanoramaGenerator {

    fun generate(scene: EnvironmentScene, width: Int = 1024, height: Int = 512): Bitmap {
        val pixels = IntArray(width * height)
        val rng = Random(scene.ordinal * 9973 + 17)
        val starCoords = if (scene == EnvironmentScene.STARRY_NIGHT || scene == EnvironmentScene.NIGHT_FOREST_CAMPFIRE) {
            List(320) { Triple(rng.nextInt(width), rng.nextInt((height * 0.56f).toInt()), rng.nextInt(180, 255)) }
        } else {
            emptyList()
        }

        for (y in 0 until height) {
            val v = y.toFloat() / (height - 1).coerceAtLeast(1)
            for (x in 0 until width) {
                val u = x.toFloat() / width.toFloat()
                val theta = 2.0 * PI * u
                val ridge = (0.045 * sin(theta * 3.0) + 0.025 * cos(theta * 5.0 + 1.1) + 0.012 * sin(theta * 9.0 - 0.5)).toFloat()
                val horizon = 0.52f + ridge
                pixels[y * width + x] = sampleSceneColor(scene, u, v, horizon, theta)
            }
        }

        for ((sx, sy, bri) in starCoords) {
            pixels[sy * width + sx] = Color.rgb(bri, bri, 255)
            if (bri > 235 && sx + 1 < width) {
                pixels[sy * width + (sx + 1)] = Color.rgb(200, 210, 240)
            }
        }

        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, width, 0, 0, width, height)
        return bmp
    }

    private fun sampleSceneColor(
        scene: EnvironmentScene,
        u: Float,
        v: Float,
        horizon: Float,
        theta: Double,
    ): Int {
        val wave = (0.5 + 0.5 * sin(theta * 4.0)).toFloat()
        return when (scene) {
            EnvironmentScene.YOUR_ROOM -> lerpColor(Color.rgb(20, 32, 52), Color.rgb(10, 14, 24), v)
            EnvironmentScene.BEACH -> if (v < horizon) {
                lerpColor(Color.rgb(42, 128, 214), Color.rgb(184, 224, 248), (v / horizon).coerceIn(0f, 1f))
            } else if (v < horizon + 0.16f) {
                lerpColor(Color.rgb(16, 118, 168), Color.rgb(34, 152, 192), wave)
            } else {
                lerpColor(Color.rgb(218, 196, 148), Color.rgb(192, 164, 116), ((v - horizon) / 0.5f).coerceIn(0f, 1f))
            }
            EnvironmentScene.DARK_CINEMA -> if (v < 0.55f) {
                lerpColor(Color.rgb(8, 8, 14), Color.rgb(22, 14, 24), v / 0.55f)
            } else {
                lerpColor(Color.rgb(48, 12, 18), Color.rgb(18, 6, 10), (v - 0.55f) / 0.45f)
            }
            EnvironmentScene.LUXURY_LOUNGE -> if (v < 0.52f) {
                lerpColor(Color.rgb(34, 26, 22), Color.rgb(74, 54, 40), v / 0.52f)
            } else {
                lerpColor(Color.rgb(58, 42, 30), Color.rgb(26, 18, 14), (v - 0.52f) / 0.48f)
            }
            EnvironmentScene.STARRY_NIGHT -> if (v < horizon) {
                lerpColor(Color.rgb(4, 8, 24), Color.rgb(16, 28, 64), (v / horizon).coerceIn(0f, 1f))
            } else {
                lerpColor(Color.rgb(10, 16, 30), Color.rgb(4, 6, 12), ((v - horizon) / 0.5f).coerceIn(0f, 1f))
            }
            EnvironmentScene.LAKE -> if (v < horizon) {
                lerpColor(Color.rgb(66, 118, 178), Color.rgb(216, 188, 162), (v / horizon).coerceIn(0f, 1f))
            } else {
                lerpColor(Color.rgb(36, 78, 112), Color.rgb(18, 40, 64), ((v - horizon) / 0.5f).coerceIn(0f, 1f))
            }
            EnvironmentScene.NIGHT_FOREST_CAMPFIRE -> {
                val fireGlow = if (u in 0.45f..0.55f && v in 0.52f..0.72f) {
                    (1f - kotlin.math.abs(u - 0.50f) / 0.05f) * (1f - kotlin.math.abs(v - 0.62f) / 0.10f)
                } else {
                    0f
                }
                val base = if (v < horizon) {
                    lerpColor(Color.rgb(6, 12, 22), Color.rgb(16, 28, 34), (v / horizon).coerceIn(0f, 1f))
                } else {
                    lerpColor(Color.rgb(12, 26, 16), Color.rgb(8, 14, 10), ((v - horizon) / 0.5f).coerceIn(0f, 1f))
                }
                if (fireGlow > 0.05f) lerpColor(base, Color.rgb(255, 138, 36), fireGlow.coerceIn(0f, 1f)) else base
            }
            EnvironmentScene.DESERT -> if (v < horizon) {
                lerpColor(Color.rgb(74, 146, 214), Color.rgb(242, 206, 152), (v / horizon).coerceIn(0f, 1f))
            } else {
                lerpColor(Color.rgb(218, 168, 98), Color.rgb(176, 122, 62), ((v - horizon) / 0.5f).coerceIn(0f, 1f))
            }
            EnvironmentScene.SNOW -> if (v < horizon) {
                lerpColor(Color.rgb(124, 158, 198), Color.rgb(214, 228, 242), (v / horizon).coerceIn(0f, 1f))
            } else {
                lerpColor(Color.rgb(232, 240, 248), Color.rgb(188, 204, 222), ((v - horizon) / 0.5f).coerceIn(0f, 1f))
            }
            EnvironmentScene.DAY_FOREST -> if (v < horizon) {
                lerpColor(Color.rgb(72, 152, 224), Color.rgb(182, 224, 198), (v / horizon).coerceIn(0f, 1f))
            } else {
                lerpColor(Color.rgb(34, 96, 44), Color.rgb(20, 56, 24), ((v - horizon) / 0.5f).coerceIn(0f, 1f))
            }
        }
    }

    private fun lerpColor(c1: Int, c2: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        val r = (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * k).toInt()
        val g = (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * k).toInt()
        val b = (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * k).toInt()
        return Color.rgb(r, g, b)
    }
}

/**
 * Procedural per-environment ambient audio synthesizer with stop-on-switch and panel-audio ducking (R-27).
 * Ambient audio is CLAIMED in the reference (audio track never analysed); gated behind a settings toggle.
 */
class AmbientAudioController {
    private var track: AudioTrack? = null
    private var currentScene: EnvironmentScene? = null
    @Volatile var enabled: Boolean = false
    @Volatile var ducked: Boolean = false
        private set

    fun setDucking(shouldDuck: Boolean) {
        ducked = shouldDuck
        track?.setVolume(if (shouldDuck) 0.18f else 0.70f)
    }

    fun startForScene(scene: EnvironmentScene) {
        stop()
        if (!enabled || scene.usesCamera) return
        currentScene = scene
        val sampleRate = 16000
        val sampleCount = sampleRate * 2 // 2-second seamless loop
        val pcm = synthesizeLoop(scene, sampleCount, sampleRate)
        val audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(pcm.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        audioTrack.write(pcm, 0, pcm.size)
        audioTrack.setLoopPoints(0, sampleCount, -1)
        audioTrack.setVolume(if (ducked) 0.18f else 0.70f)
        audioTrack.play()
        track = audioTrack
    }

    fun stop() {
        val t = track
        track = null
        currentScene = null
        if (t != null) {
            runCatching { t.stop() }
            runCatching { t.release() }
        }
    }

    companion object {
        fun synthesizeLoop(scene: EnvironmentScene, sampleCount: Int, sampleRate: Int): ShortArray {
            val out = ShortArray(sampleCount)
            val rng = Random(scene.ordinal + 101)
            var lp = 0.0
            val baseFreq = when (scene) {
                EnvironmentScene.BEACH, EnvironmentScene.LAKE -> 110.0
                EnvironmentScene.NIGHT_FOREST_CAMPFIRE -> 160.0
                EnvironmentScene.DESERT, EnvironmentScene.SNOW -> 95.0
                EnvironmentScene.DAY_FOREST -> 220.0
                else -> 75.0
            }
            for (i in 0 until sampleCount) {
                val t = i.toDouble() / sampleRate
                val env = 0.6 + 0.4 * sin(2.0 * PI * 0.5 * t)
                val white = rng.nextDouble(-1.0, 1.0)
                lp = lp * 0.92 + white * 0.08
                val crackle = if (scene == EnvironmentScene.NIGHT_FOREST_CAMPFIRE && rng.nextInt(900) == 0) 0.5 else 0.0
                val tone = 0.06 * sin(2.0 * PI * baseFreq * t)
                val sample = ((lp * 0.35 + tone + crackle) * env).coerceIn(-0.9, 0.9)
                out[i] = (sample * Short.MAX_VALUE * 0.35).toInt().toShort()
            }
            return out
        }
    }
}
