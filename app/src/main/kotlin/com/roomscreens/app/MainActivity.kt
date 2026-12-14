package com.roomscreens.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.Bundle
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
import com.roomscreens.rendergl.SpatialGlSurfaceView
import com.roomscreens.rendergl.SpatialRenderer
import com.roomscreens.spatial.PanelContentType
import com.roomscreens.spatial.PanelRecord
import com.roomscreens.spatial.SpatialConstants
import com.roomscreens.spatial.SphericalPose

class MainActivity : AppCompatActivity() {

    private lateinit var glView: SpatialGlSurfaceView
    private lateinit var statusText: TextView
    private lateinit var cameraActionButton: Button
    private lateinit var recenterButton: Button

    private lateinit var cameraSource: CameraPassthroughSource
    private var cameraSurfaceTexture: SurfaceTexture? = null
    private var testPanelTapCount = 0
    private var cameraPermissionDeniedPermanently = false

    private val testPanel = PanelRecord(
        id = "phase1-test-panel",
        title = "Room Screens — Phase 1 Panel",
        contentType = PanelContentType.TEST_CARD,
        pose = SphericalPose(0f, 0f, SpatialConstants.DEFAULT_PANEL_DISTANCE_M),
        widthDeg = SpatialConstants.DEFAULT_PANEL_WIDTH_DEG,
    )

    private val requestCameraPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            cameraPermissionDeniedPermanently = false
            startCameraIfReady()
        } else {
            cameraPermissionDeniedPermanently =
                !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
            applyCameraFallback(getString(R.string.camera_denied_banner), showSettings = cameraPermissionDeniedPermanently)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        glView = findViewById(R.id.spatialGlView)
        statusText = findViewById(R.id.statusText)
        cameraActionButton = findViewById(R.id.cameraActionButton)
        recenterButton = findViewById(R.id.recenterButton)

        cameraSource = CameraPassthroughSource(this)

        glView.spatialRenderer.activePanels = listOf(testPanel)
        refreshTestPanelTexture(highlighted = false)

        glView.onPanelTapped = { panelId, _, _ ->
            if (panelId == testPanel.id) {
                testPanelTapCount++
                glView.spatialRenderer.highlightedPanelId = panelId
                refreshTestPanelTexture(highlighted = true)
            }
        }

        glView.onCameraSurfaceCreated = { st ->
            cameraSurfaceTexture = st
            runOnUiThread {
                checkAndStartCamera()
            }
        }

        recenterButton.setOnClickListener {
            glView.spatialRenderer.touchLook.reset()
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
        if (cameraSurfaceTexture != null && hasCameraPermission()) {
            startCameraIfReady()
        }
    }

    override fun onPause() {
        cameraSource.stop()
        glView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        cameraSource.release()
        super.onDestroy()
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
                            statusText.text = getString(R.string.status_camera_live)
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

    private fun refreshTestPanelTexture(highlighted: Boolean) {
        val bmp = SpatialRenderer.renderTestCardBitmap(
            title = getString(R.string.test_panel_title),
            subtitle = getString(R.string.test_panel_subtitle),
            tapCount = testPanelTapCount,
            isHighlighted = highlighted,
        )
        glView.spatialRenderer.updatePanelBitmap(testPanel.id, bmp)
    }
}
