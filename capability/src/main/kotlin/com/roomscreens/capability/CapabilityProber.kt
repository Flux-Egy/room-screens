package com.roomscreens.capability

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.view.InputDevice

data class CapabilitySnapshot(
    val deviceModel: String,
    val androidVersion: String,
    val apiLevel: Int,
    val abis: String,
    val screenPx: String,
    val screenDp: String,
    val gpuRenderer: String,
    val glesVersion: String,
    val maxTextureSize: Int,
    val gles30Supported: Boolean,
    val rearCameraCount: Int,
    val cameraFocalMm: String,
    val cameraFovDeg: String,
    val hasRotationVector: Boolean,
    val hasGyroscope: Boolean,
    val arCoreAvailability: String,
    val handModelPresent: Boolean,
    val handDelegate: String,
    val handAvgInferenceMs: String,
    val connectedGamepads: String,
    val hasHardwareKeyboard: Boolean,
    val hasMouse: Boolean,
    val mediaProjectionAvailable: Boolean,
    val foregroundServiceState: String,
    val thermalStatus: String,
    val thermalHistorySummary: String,
    val batterySummary: String,
    val stereoState: String,
    val viewerProfileSummary: String,
    val buildSummary: String,
    val cameraLatencySummary: String = "unmeasured",
) {
    fun toPlainTextReport(): String = buildString {
        appendLine("=== Room Screens Capability Report ===")
        appendLine("Device: $deviceModel | Android $androidVersion (API $apiLevel) | ABI: $abis")
        appendLine("Screen: $screenPx ($screenDp)")
        appendLine("GPU: $gpuRenderer | GLES: $glesVersion | MaxTex: $maxTextureSize | GLES 3.0: $gles30Supported")
        appendLine("Rear Cameras: $rearCameraCount | Focal: $cameraFocalMm | FOV: $cameraFovDeg | Pipeline latency: $cameraLatencySummary")
        appendLine("Sensors: rotation_vector=$hasRotationVector, gyroscope=$hasGyroscope")
        appendLine("ARCore (optional): $arCoreAvailability")
        appendLine("Hand Tracking: model_present=$handModelPresent, delegate=$handDelegate, avg_ms=$handAvgInferenceMs")
        appendLine("Peripherals: gamepads=$connectedGamepads, keyboard=$hasHardwareKeyboard, mouse=$hasMouse")
        appendLine("Mirroring: MediaProjection_api=$mediaProjectionAvailable, FGS=$foregroundServiceState")
        appendLine("Thermal: current=$thermalStatus | transitions=$thermalHistorySummary")
        appendLine("Battery: $batterySummary")
        appendLine("Stereo/Viewer: $stereoState | profile=$viewerProfileSummary")
        appendLine("Build: $buildSummary")
    }

    fun toArabicReport(): String = buildString {
        fun yn(v: Boolean): String = if (v) "متوفر" else "غير متوفر"
        val thermalAr = when (thermalStatus) {
            "NONE" -> "طبيعية"
            "LIGHT" -> "دافئة قليلاً"
            "MODERATE" -> "متوسطة"
            "SEVERE" -> "مرتفعة جداً"
            "CRITICAL" -> "حرجة"
            "EMERGENCY" -> "طارئة"
            "SHUTDOWN" -> "إيقاف طارئ"
            else -> "غير معروفة"
        }
        val stereoAr = if (stereoState == "stereo_on") "عرض مجسم مزدوج" else "عرض مسطح أحادي"
        val arCoreAr = when {
            arCoreAvailability.startsWith("not_installed") -> "غير مدمج (اختياري؛ التثبيت بالدوران نشط)"
            arCoreAvailability.startsWith("SUPPORTED") -> "مدعوم"
            arCoreAvailability.startsWith("UNSUPPORTED") -> "غير مدعوم على هذا الجهاز"
            else -> "غير معروف"
        }
        val padsAr = if (connectedGamepads == "none") "لا يوجد" else connectedGamepads
        val histAr = if (thermalHistorySummary == "none") "لا توجد تحولات" else thermalHistorySummary
        val inferAr = if (handAvgInferenceMs == "unmeasured") "غير مقاس" else handAvgInferenceMs
        val latAr = if (cameraLatencySummary == "unmeasured") "غير مقاس" else cameraLatencySummary
        val batAr = batterySummary
            .replace("level=", "الشحن ")
            .replace(", charging=true, temp=", " | قيد الشحن | الحرارة ")
            .replace(", charging=false, temp=", " | غير متصل بالشاحن | الحرارة ")
            .replace("unknown", "غير معروف")
        val profAr = viewerProfileSummary
            .replace("Neutral (uncalibrated)", "ملف محايد")
            .replace("(calibrated=true)", "(معاير)")
            .replace("(calibrated=false)", "(غير معاير)")
        appendLine("تقرير قدرات الجهاز — شاشات الغرفة")
        appendLine("────────────────────────")
        appendLine("الجهاز: $deviceModel")
        appendLine("نظام التشغيل: أندرويد $androidVersion (مستوى الواجهة $apiLevel)")
        appendLine("المعمارية: $abis")
        appendLine("الشاشة: $screenPx")
        appendLine("معالج الرسوميات: $gpuRenderer")
        appendLine("إصدار الرسوميات المفتوح: $glesVersion (الإصدار الثالث: ${yn(gles30Supported)})")
        appendLine("الحد الأقصى لحجم النسيج: $maxTextureSize")
        appendLine("الكاميرات الخلفية: $rearCameraCount | البعد البؤري: ${cameraFocalMm.replace("unknown", "غير معروف")} | مجال الرؤية: ${cameraFovDeg.replace("unknown", "غير معروف")}")
        appendLine("تأخير مسار الكاميرا الداخلي: $latAr")
        appendLine("المستشعرات: متجه الدوران (${yn(hasRotationVector)})، الجيروسكوب (${yn(hasGyroscope)})")
        appendLine("التتبع المكاني الاختياري: $arCoreAr")
        appendLine("نموذج تتبع اليد: ${yn(handModelPresent)} | المعالج: $handDelegate | زمن الاستدلال: $inferAr")
        appendLine("الأجهزة المتصلة: ذراع التحكم ($padsAr)، لوحة مفاتيح (${yn(hasHardwareKeyboard)})، فأرة (${yn(hasMouse)})")
        appendLine("مشاركة الشاشة: واجهة البث (${yn(mediaProjectionAvailable)}) | خدمة العمل: $foregroundServiceState")
        appendLine("الحالة الحرارية: $thermalAr | التحولات: $histAr")
        appendLine("البطارية: $batAr")
        appendLine("الوضع البصري: $stereoAr | ملف النظارة: $profAr")
        appendLine("الإصدار: $buildSummary")
    }
}

/**
 * Live runtime device prober (section 13.1).
 * Every field comes from an actual runtime query; unprobeable fields report "unknown", never "supported".
 */
class CapabilityProber(private val context: Context) {

    fun probe(
        gpuRenderer: String,
        glesVersion: String,
        maxTextureSize: Int,
        handModelAssetName: String = "hand_landmarker.task",
        handDelegate: String = "unknown",
        handAvgInferenceMs: Float? = null,
        foregroundServiceState: String = "stopped",
        thermalHistory: List<ThermalTraceEntry> = emptyList(),
        stereoEnabled: Boolean = false,
        viewerProfileName: String = "Neutral (uncalibrated)",
        viewerCalibrated: Boolean = false,
        buildType: String = "debug",
        versionName: String = "unknown",
        gitCommitSha: String = "unknown",
        cameraLatencySummary: String = "unmeasured",
    ): CapabilitySnapshot {
        val dm = context.resources.displayMetrics
        val dpW = (dm.widthPixels / dm.density).toInt()
        val dpH = (dm.heightPixels / dm.density).toInt()

        // Camera probe
        var rearCount = 0
        var focalStr = "unknown"
        var fovStr = "unknown"
        runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            cm?.cameraIdList?.forEach { id ->
                val c = cm.getCameraCharacteristics(id)
                if (c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK) {
                    rearCount++
                    if (focalStr == "unknown") {
                        val focals = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                        val phys = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
                        if (focals != null && focals.isNotEmpty()) {
                            val f = focals[0]
                            focalStr = "${"%.2f".format(f)} mm"
                            if (phys != null && f > 0f) {
                                val hfov = Math.toDegrees(2.0 * kotlin.math.atan(phys.width / (2.0 * f)))
                                val vfov = Math.toDegrees(2.0 * kotlin.math.atan(phys.height / (2.0 * f)))
                                fovStr = "${"%.1f".format(hfov)}° x ${"%.1f".format(vfov)}°"
                            }
                        }
                    }
                }
            }
        }

        // Sensors
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val hasRot = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null ||
            sm?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) != null
        val hasGyro = sm?.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null

        // Optional ARCore probe via reflection so ARCore is never a hard build/runtime dependency (section 13.3)
        val arCoreStatus = probeArCoreOptional()

        // Hand model presence
        val handModelPresent = runCatching {
            context.assets.open(handModelAssetName).use { it.available() > 0 }
        }.getOrDefault(false)

        // Input devices
        val gamepads = mutableListOf<String>()
        var hasKb = false
        var hasMouse = false
        for (id in InputDevice.getDeviceIds()) {
            val dev = InputDevice.getDevice(id) ?: continue
            val src = dev.sources
            if ((src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (src and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            ) {
                gamepads.add(dev.name ?: "Gamepad #$id")
            }
            if ((src and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD &&
                dev.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC
            ) {
                hasKb = true
            }
            if ((src and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE) {
                hasMouse = true
            }
        }

        // Thermal
        val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null) ThermalLevel.fromAndroidCode(pm.currentThermalStatus).name else "unknown"
        } else {
            "unknown (API < 29)"
        }

        // Battery
        val batterySummary = runCatching {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
            val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            val tempStr = if (tempTenths != Int.MIN_VALUE) "${"%.1f".format(tempTenths / 10f)}°C" else "unknown"
            "level=${if (pct >= 0) "$pct%" else "unknown"}, charging=$charging, temp=$tempStr"
        }.getOrDefault("unknown")

        return CapabilitySnapshot(
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = Build.VERSION.RELEASE ?: "unknown",
            apiLevel = Build.VERSION.SDK_INT,
            abis = Build.SUPPORTED_ABIS.joinToString(", "),
            screenPx = "${dm.widthPixels}x${dm.heightPixels} px",
            screenDp = "${dpW}x${dpH} dp",
            gpuRenderer = gpuRenderer,
            glesVersion = glesVersion,
            maxTextureSize = maxTextureSize,
            gles30Supported = glesVersion.contains("3."),
            rearCameraCount = rearCount,
            cameraFocalMm = focalStr,
            cameraFovDeg = fovStr,
            hasRotationVector = hasRot,
            hasGyroscope = hasGyro,
            arCoreAvailability = arCoreStatus,
            handModelPresent = handModelPresent,
            handDelegate = handDelegate,
            handAvgInferenceMs = handAvgInferenceMs?.let { "${"%.1f".format(it)} ms" } ?: "unmeasured",
            connectedGamepads = if (gamepads.isEmpty()) "none" else gamepads.joinToString("; "),
            hasHardwareKeyboard = hasKb,
            hasMouse = hasMouse,
            mediaProjectionAvailable = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) != null,
            foregroundServiceState = foregroundServiceState,
            thermalStatus = thermalStatus,
            thermalHistorySummary = if (thermalHistory.isEmpty()) "none" else "${thermalHistory.size} transitions (last=${thermalHistory.last().step.name})",
            batterySummary = batterySummary,
            stereoState = if (stereoEnabled) "stereo_on" else "flat_single_view",
            viewerProfileSummary = "$viewerProfileName (calibrated=$viewerCalibrated)",
            buildSummary = "$buildType v$versionName (commit $gitCommitSha)",
            cameraLatencySummary = cameraLatencySummary,
        )
    }

    private fun probeArCoreOptional(): String {
        return try {
            val clazz = Class.forName("com.google.ar.core.ArCoreApk")
            val getInstance = clazz.getMethod("getInstance")
            val instance = getInstance.invoke(null)
            val check = clazz.getMethod("checkAvailability", Context::class.java)
            val avail = check.invoke(instance, context)
            avail?.toString() ?: "unknown"
        } catch (_: ClassNotFoundException) {
            "not_installed_in_build (optional; rotation anchoring + recenter active)"
        } catch (t: Throwable) {
            "unknown (${t.javaClass.simpleName})"
        }
    }
}
