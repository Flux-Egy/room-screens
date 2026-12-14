package com.roomscreens.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.roomscreens.inputcamera.CameraPassthroughSource
import com.roomscreens.inputcamera.CameraState
import com.roomscreens.inputgaze.DwellConfig
import com.roomscreens.inputgaze.DwellStateMachine
import com.roomscreens.inputgaze.HeadPoseSensor
import com.roomscreens.rendergl.SpatialGlSurfaceView
import com.roomscreens.rendergl.SpatialRenderer
import com.roomscreens.spatial.AddPanelResult
import com.roomscreens.spatial.InputArbitrator
import com.roomscreens.spatial.LayoutPersistence
import com.roomscreens.spatial.PanelContentType
import com.roomscreens.spatial.PanelRecord
import com.roomscreens.spatial.SceneGraph
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var glView: SpatialGlSurfaceView
    private lateinit var statusText: TextView
    private lateinit var cameraActionButton: Button
    private lateinit var addPanelButton: Button
    private lateinit var arrangeButton: Button
    private lateinit var recenterButton: Button
    private lateinit var edgeMarkersText: TextView
    private lateinit var debugAngleText: TextView

    private lateinit var cameraSource: CameraPassthroughSource
    private lateinit var headPoseSensor: HeadPoseSensor

    private val sceneGraph = SceneGraph()
    private val dwellStateMachine = DwellStateMachine(DwellConfig(dwellDurationMs = 1200L, jitterGuardDeg = 0.3f))
    private val inputArbitrator = InputArbitrator()
    private val panelTapCounts = mutableMapOf<String, Int>()
    private val uiHandler = Handler(Looper.getMainLooper())

    private var cameraSurfaceTexture: SurfaceTexture? = null
    private var cameraPermissionDeniedPermanently = false
    private var hasRotationSensor = false
    private var panelSeq = 1

    private val gazeLoop = object : Runnable {
        override fun run() {
            stepGazeAndHud()
            uiHandler.postDelayed(this, 33L)
        }
    }

    private val requestCameraPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            cameraPermissionDeniedPermanently = false
            startCameraIfReady()
        } else {
            cameraPermissionDeniedPermanently =
                !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
            applyCameraFallback(
                getString(R.string.camera_denied_banner),
                showSettings = cameraPermissionDeniedPermanently,
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        glView = findViewById(R.id.spatialGlView)
        statusText = findViewById(R.id.statusText)
        cameraActionButton = findViewById(R.id.cameraActionButton)
        addPanelButton = findViewById(R.id.addPanelButton)
        arrangeButton = findViewById(R.id.arrangeButton)
        recenterButton = findViewById(R.id.recenterButton)
        edgeMarkersText = findViewById(R.id.edgeMarkersText)
        debugAngleText = findViewById(R.id.debugAngleText)

        cameraSource = CameraPassthroughSource(this)
        headPoseSensor = HeadPoseSensor(this)

        restoreOrSeedPanels()

        glView.onPanelTapped = { panelId, _, _ ->
            inputArbitrator.reportTouch(System.currentTimeMillis())
            activatePanel(panelId)
        }

        glView.onCameraSurfaceCreated = { st ->
            cameraSurfaceTexture = st
            runOnUiThread { checkAndStartCamera() }
        }

        addPanelButton.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            spawnDemoPanel()
        }

        arrangeButton.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            sceneGraph.arrangeInFront(glView.spatialRenderer.effectiveHeadPose())
            syncPanelsToRenderer()
        }

        recenterButton.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            headPoseSensor.recenterZero()
            glView.spatialRenderer.touchLook.reset()
            sceneGraph.recenter(glView.spatialRenderer.effectiveHeadPose())
            syncPanelsToRenderer()
        }

        cameraActionButton.setOnClickListener {
            if (cameraPermissionDeniedPermanently) {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", packageName, null),
                )
                startActivity(intent)
            } else {
                showCameraRationaleAndRequest()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        glView.onResume()
        hasRotationSensor = headPoseSensor.start { pose ->
            glView.spatialRenderer.sensorHeadPose = pose
        }
        if (!hasRotationSensor) {
            statusText.text = getString(R.string.no_rotation_sensor_banner)
        }
        if (cameraSurfaceTexture != null && hasCameraPermission()) {
            startCameraIfReady()
        }
        uiHandler.post(gazeLoop)
    }

    override fun onPause() {
        uiHandler.removeCallbacks(gazeLoop)
        persistPanels()
        headPoseSensor.stop()
        cameraSource.stop()
        glView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        cameraSource.release()
        super.onDestroy()
    }

    private fun stepGazeAndHud() {
        val now = System.currentTimeMillis()
        val pose = glView.spatialRenderer.effectiveHeadPose()
        val arb = inputArbitrator.evaluate(now)
        glView.spatialRenderer.showCentreCursor = arb.showCentreCursor

        val hit = sceneGraph.hitTestRay(pose.forwardRay())
        val dwell = dwellStateMachine.update(hit?.panelId, pose, now)
        glView.spatialRenderer.highlightedPanelId = dwell.highlightedTargetId
        glView.spatialRenderer.cursorHighlighted = dwell.highlightedTargetId != null
        glView.spatialRenderer.dwellProgress = dwell.progress

        if (dwell.activatedTargetId != null) {
            activatePanel(dwell.activatedTargetId!!)
        }

        val markers = sceneGraph.computeOffscreenMarkers(pose)
        if (markers.isEmpty()) {
            edgeMarkersText.visibility = View.GONE
        } else {
            edgeMarkersText.visibility = View.VISIBLE
            edgeMarkersText.text = markers.joinToString(" | ") { m ->
                val arrow = when (m.direction) {
                    com.roomscreens.spatial.EdgeMarker.Direction.LEFT -> "◀"
                    com.roomscreens.spatial.EdgeMarker.Direction.RIGHT -> "▶"
                    com.roomscreens.spatial.EdgeMarker.Direction.UP -> "▲"
                    com.roomscreens.spatial.EdgeMarker.Direction.DOWN -> "▼"
                }
                "$arrow ${m.title}"
            }
        }

        val focusedId = sceneGraph.focusedPanelId
        val rel = focusedId?.let { sceneGraph.debugRelativeAngleDeg(it, pose) }
        debugAngleText.text = if (rel != null) {
            String.format(
                Locale.US,
                "Head %.1f°/%.1f° | Panel Δ%.1f°/%.1f° | %d/%d",
                pose.yawDeg,
                pose.pitchDeg,
                rel.first,
                rel.second,
                sceneGraph.listPanels().size,
                sceneGraph.maxLivePanels,
            )
        } else {
            String.format(Locale.US, "Head %.1f°/%.1f°", pose.yawDeg, pose.pitchDeg)
        }
    }

    private fun activatePanel(panelId: String) {
        sceneGraph.focusPanel(panelId)
        val count = (panelTapCounts[panelId] ?: 0) + 1
        panelTapCounts[panelId] = count
        syncPanelsToRenderer()
    }

    private fun spawnDemoPanel() {
        val id = "panel-${panelSeq++}"
        val width = if (panelSeq % 2 == 0) 68f else 40f
        when (
            val res = sceneGraph.addPanel(
                id = id,
                title = "${getString(R.string.test_panel_title)} #$panelSeq",
                contentType = PanelContentType.TEST_CARD,
                headPose = glView.spatialRenderer.effectiveHeadPose(),
                widthDeg = width,
            )
        ) {
            is AddPanelResult.Added -> syncPanelsToRenderer()
            is AddPanelResult.CapReached -> {
                AlertDialog.Builder(this)
                    .setMessage(res.message)
                    .setPositiveButton(R.string.panel_cap_close_one) { _, _ ->
                        val evicted = sceneGraph.evictLeastRecentlyUsedNonFocused()
                        if (evicted.evictedPanel != null) {
                            glView.spatialRenderer.removePanelTexture(evicted.evictedPanel!!.id)
                            syncPanelsToRenderer()
                        }
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }
    }

    private fun restoreOrSeedPanels() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedJson = prefs.getString(KEY_LAYOUT_JSON, null)
        val restored = if (!savedJson.isNullOrBlank()) {
            runCatching { LayoutPersistence.deserialize(savedJson) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        if (restored.isNotEmpty()) {
            sceneGraph.restorePanels(restored)
            panelSeq = restored.size + 1
        } else {
            sceneGraph.addPanel(
                id = "panel-1",
                title = getString(R.string.test_panel_title),
                contentType = PanelContentType.TEST_CARD,
            )
            panelSeq = 2
        }
        syncPanelsToRenderer()
    }

    private fun persistPanels() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LAYOUT_JSON, LayoutPersistence.serialize(sceneGraph.listPanels())).apply()
    }

    private fun syncPanelsToRenderer() {
        val list = sceneGraph.listPanels()
        glView.spatialRenderer.activePanels = list
        for (panel in list) {
            refreshPanelBitmap(panel)
        }
    }

    private fun refreshPanelBitmap(panel: PanelRecord) {
        val bmp = SpatialRenderer.renderTestCardBitmap(
            title = panel.title,
            subtitle = if (panel.isCurved) "${getString(R.string.test_panel_subtitle)} (curved ${panel.widthDeg.toInt()}°)" else getString(R.string.test_panel_subtitle),
            tapCount = panelTapCounts[panel.id] ?: 0,
            isHighlighted = panel.id == sceneGraph.focusedPanelId,
            sharedScreenBadge = panel.isSharedScreen,
            enlargeHint = panel.needsEnlargeHint,
        )
        glView.spatialRenderer.updatePanelBitmap(panel.id, bmp)
    }

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    private fun checkAndStartCamera() {
        if (hasCameraPermission()) {
            startCameraIfReady()
        } else {
            showCameraRationaleAndRequest()
        }
    }

    private fun showCameraRationaleAndRequest() {
        AlertDialog.Builder(this)
            .setTitle(R.string.camera_rationale_title)
            .setMessage(R.string.camera_rationale_message)
            .setPositiveButton(R.string.camera_rationale_allow) { _, _ ->
                requestCameraPermission.launch(Manifest.permission.CAMERA)
            }
            .setNegativeButton(R.string.camera_rationale_decline) { _, _ ->
                applyCameraFallback(getString(R.string.camera_denied_banner), showSettings = false)
            }
            .setCancelable(true)
            .show()
    }

    private fun startCameraIfReady() {
        val st = cameraSurfaceTexture ?: return
        cameraSource.start(
            lifecycleOwner = this,
            surfaceTexture = st,
            onStateChanged = { state ->
                runOnUiThread {
                    when (state) {
                        is CameraState.Active -> {
                            glView.spatialRenderer.cameraBackgroundEnabled = true
                            statusText.text = if (hasRotationSensor) {
                                getString(R.string.status_camera_live)
                            } else {
                                getString(R.string.no_rotation_sensor_banner)
                            }
                            cameraActionButton.visibility = View.GONE
                        }
                        is CameraState.Unavailable -> {
                            applyCameraFallback(
                                "${getString(R.string.camera_unavailable_banner)} (${state.reason})",
                                showSettings = false,
                            )
                        }
                        is CameraState.PermissionDenied -> {
                            applyCameraFallback(getString(R.string.camera_denied_banner), showSettings = true)
                        }
                        CameraState.Starting, CameraState.Idle -> Unit
                    }
                }
            },
        )
    }

    private fun applyCameraFallback(message: String, showSettings: Boolean) {
        glView.spatialRenderer.cameraBackgroundEnabled = false
        statusText.text = message
        cameraActionButton.visibility = View.VISIBLE
        cameraActionButton.text = if (showSettings) {
            getString(R.string.camera_open_settings)
        } else {
            getString(R.string.camera_enable_button)
        }
    }

    companion object {
        private const val PREFS_NAME = "room_screens_layout"
        private const val KEY_LAYOUT_JSON = "layout_json"
    }
}
