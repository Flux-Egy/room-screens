package com.roomscreens.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.roomscreens.capability.ThermalGovernor
import com.roomscreens.capability.ThermalLevel
import com.roomscreens.contentmedia.MediaPanelController
import com.roomscreens.contentmirror.ExternalAppLauncher
import com.roomscreens.contentmirror.MirrorSessionController
import com.roomscreens.contentmirror.MirrorTapAccessibilityService
import com.roomscreens.contentmirror.ScreenMirrorForegroundService
import com.roomscreens.contentremote.RemotePcClient
import com.roomscreens.contentremote.RemotePcPairingInfo
import com.roomscreens.contentremote.RemotePcState
import com.roomscreens.contentweb.WebPanelController
import com.roomscreens.environments.AmbientAudioController
import com.roomscreens.environments.EnvironmentScene
import com.roomscreens.environments.ProceduralPanoramaGenerator
import com.roomscreens.games.BackroomsGame
import com.roomscreens.games.CubesPuzzleGame
import com.roomscreens.games.IslandDefenseGame
import com.roomscreens.inputcamera.CameraPassthroughSource
import com.roomscreens.inputcamera.CameraState
import com.roomscreens.inputgaze.DwellConfig
import com.roomscreens.inputgaze.DwellStateMachine
import com.roomscreens.inputgaze.HeadPoseSensor
import com.roomscreens.inputhand.HandTrackerSettings
import com.roomscreens.inputhand.HandTrackerStatus
import com.roomscreens.inputhand.MediaPipeHandTracker
import com.roomscreens.inputpad.GamepadAction
import com.roomscreens.inputpad.GamepadController
import com.roomscreens.rendergl.SpatialGlSurfaceView
import com.roomscreens.rendergl.SpatialRenderer
import com.roomscreens.spatial.AddPanelResult
import com.roomscreens.spatial.EdgeMarker
import com.roomscreens.spatial.HandGestureConfig
import com.roomscreens.spatial.HandGestureEngine
import com.roomscreens.spatial.HandGrabMode
import com.roomscreens.spatial.HandInteractionTarget
import com.roomscreens.spatial.HandPosture
import com.roomscreens.spatial.InputArbitrator
import com.roomscreens.spatial.LandmarkPoint
import com.roomscreens.spatial.LayoutPersistence
import com.roomscreens.spatial.PanelContentType
import com.roomscreens.spatial.PanelRecord
import com.roomscreens.spatial.SceneGraph
import com.roomscreens.spatial.ViewerProfile
import com.roomscreens.spatial.ViewerProfilePersistence
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var glView: SpatialGlSurfaceView
    private lateinit var handSkeletonOverlay: HandSkeletonOverlayView
    private lateinit var topStatusPill: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var cameraActionButton: Button
    private lateinit var launcherButton: Button
    private lateinit var environmentsButton: Button
    private lateinit var handsButton: Button
    private lateinit var vrViewerButton: Button
    private lateinit var capabilityButton: Button
    private lateinit var recenterButton: Button
    private lateinit var monoscopicChip: TextView
    private lateinit var edgeMarkersText: TextView
    private lateinit var debugAngleText: TextView
    private lateinit var launcherOverlay: LauncherOverlayView
    private lateinit var onScreenKeyboard: OnScreenKeyboardView

    private lateinit var focusedPanelContainer: LinearLayout
    private lateinit var windowHandleBar: View
    private lateinit var focusedPanelTitle: TextView
    private lateinit var sharedScreenBadge: TextView
    private lateinit var toolbarRewind: Button
    private lateinit var toolbarPlayPause: Button
    private lateinit var toolbarForward: Button
    private lateinit var toolbarSpeed: Button
    private lateinit var toolbarVolume: Button
    private lateinit var toolbarShrink: Button
    private lateinit var toolbarExpand: Button
    private lateinit var toolbarCloseRedX: Button
    private lateinit var panelNoticeBar: LinearLayout
    private lateinit var panelNoticeText: TextView
    private lateinit var panelOpenExternalBtn: Button
    private lateinit var focusedPanelContentSlot: FrameLayout
    private lateinit var panelBottomBar: LinearLayout
    private lateinit var webBackBtn: Button
    private lateinit var webForwardBtn: Button
    private lateinit var webPhoneBtn: Button
    private lateinit var webMicBtn: Button
    private lateinit var webUrlInput: EditText
    private lateinit var webKeyboardBtn: Button
    private lateinit var webGoBtn: Button

    private lateinit var cameraSource: CameraPassthroughSource
    private lateinit var headPoseSensor: HeadPoseSensor
    private lateinit var handTracker: MediaPipeHandTracker

    private val sceneGraph = SceneGraph()
    private val dwellStateMachine = DwellStateMachine(DwellConfig(dwellDurationMs = 1200L, jitterGuardDeg = 0.3f))
    private val inputArbitrator = InputArbitrator()
    private val thermalGovernor = ThermalGovernor()
    private val ambientAudio = AmbientAudioController()
    private val handGestureEngine = HandGestureEngine()
    private val gamepadController = GamepadController()
    private val backroomsGame = BackroomsGame()
    private val cubesGame = CubesPuzzleGame()
    private val islandGame = IslandDefenseGame()
    private var mirrorController: MirrorSessionController? = null
    private var mirrorImageView: ImageView? = null
    private var remotePcClient: RemotePcClient? = null
    private var remotePcImageView: ImageView? = null
    private var handTrackerSettings = HandTrackerSettings()
    private var handTrackingRequested = false
    @Volatile private var latestHandPosture: HandPosture = HandPosture.NONE
    @Volatile private var tintedHandlePanelId: String? = null

    private val webControllers = mutableMapOf<String, WebPanelController>()
    private val mediaControllers = mutableMapOf<String, MediaPanelController>()
    private val panelTapCounts = mutableMapOf<String, Int>()
    private val uiHandler = Handler(Looper.getMainLooper())

    private var cameraSurfaceTexture: SurfaceTexture? = null
    private var cameraPermissionDeniedPermanently = false
    private var hasRotationSensor = false
    private var currentEnvironment: EnvironmentScene = EnvironmentScene.YOUR_ROOM
    private var activeViewerProfile: ViewerProfile = ViewerProfile.NEUTRAL_UNCALIBRATED
    private var activeOverlayPanelId: String? = null
    private var panelSeq = 1
    private var lastThermalPollMs = 0L
    private var dwellPulseUntilMs = 0L

    private val gazeLoop = object : Runnable {
        override fun run() {
            stepGazeAndThermal()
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

    private val pickVideoLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val panelId = activeOverlayPanelId ?: return@registerForActivityResult
        if (uri != null) {
            openMediaInPanel(panelId, uri)
        }
    }

    private val speechRecognizerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            webUrlInput.setText(spoken)
            activeOverlayPanelId?.let { id -> webControllers[id]?.loadUrl(spoken) }
        }
    }

    private val viewerWizardLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val json = result.data?.getStringExtra(ViewerSetupWizardActivity.EXTRA_PROFILE_JSON)
        if (!json.isNullOrBlank()) {
            val loaded = runCatching { ViewerProfilePersistence.deserialize(json).firstOrNull() }.getOrNull()
            if (loaded != null) {
                applyViewerProfile(loaded)
            }
        }
    }

    private val mirrorConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null) {
            startMirrorSession(result.resultCode, data)
        } else {
            statusText.text = getString(R.string.mirror_consent_denied)
            closePanel("mirror-panel")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        bindViews()

        cameraSource = CameraPassthroughSource(this)
        headPoseSensor = HeadPoseSensor(this)
        handTracker = MediaPipeHandTracker(
            context = this,
            onLandmarks = { pts, ts -> handleHandLandmarks(pts, ts) },
            onStatusChanged = { status ->
                runOnUiThread {
                    if (status is HandTrackerStatus.Failed) {
                        handTrackingRequested = false
                        statusText.text = status.reason
                    }
                }
            },
        )

        restoreOrSeedPanels()
        restoreViewerProfile()
        cubesGame.restoreUnlockedLevel(getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt("cubes_unlocked", 1))
        wireHudAndLauncher()
        wirePanelChrome()
        wireKeyboard()
        configureSpeechCapability()

        glView.onPanelTapped = { panelId, _, _ ->
            inputArbitrator.reportTouch(System.currentTimeMillis())
            activatePanel(panelId)
        }
        glView.onCameraSurfaceCreated = { st ->
            cameraSurfaceTexture = st
            runOnUiThread {
                if (currentEnvironment.usesCamera) checkAndStartCamera()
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
        if (currentEnvironment.usesCamera && cameraSurfaceTexture != null && hasCameraPermission()) {
            startCameraIfReady()
        }
        uiHandler.post(gazeLoop)
    }

    override fun onPause() {
        uiHandler.removeCallbacks(gazeLoop)
        persistPanels()
        headPoseSensor.stop()
        cameraSource.stop()
        handTracker.stop()
        ambientAudio.stop()
        glView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        webControllers.values.forEach { it.destroy() }
        webControllers.clear()
        mediaControllers.values.forEach { it.release() }
        mediaControllers.clear()
        mirrorController?.stop()
        remotePcClient?.disconnect()
        ambientAudio.stop()
        cameraSource.release()
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val action = gamepadController.mapKeyDown(event.keyCode)
            if (action != null) {
                inputArbitrator.reportGamepad(System.currentTimeMillis())
                handleGamepadAction(action)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val analog = gamepadController.mapMotionEvent(event)
        if (analog.pointerMoveX != 0f || analog.pointerMoveY != 0f || analog.resizeDeltaDeg != 0f) {
            inputArbitrator.reportGamepad(System.currentTimeMillis())
            glView.spatialRenderer.touchLook.onDrag(-analog.pointerMoveX * 14f, -analog.pointerMoveY * 14f)
            if (analog.resizeDeltaDeg != 0f) {
                sceneGraph.focusedPanelId?.let { id ->
                    val p = sceneGraph.getPanel(id)
                    if (p != null) {
                        sceneGraph.resizePanel(id, p.widthDeg + analog.resizeDeltaDeg)
                        syncPanelsToRenderer()
                    }
                }
            }
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    private fun handleGamepadAction(action: GamepadAction) {
        when (action) {
            GamepadAction.TOGGLE_LAUNCHER -> {
                launcherOverlay.visibility = if (launcherOverlay.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }
            GamepadAction.ROTATE_OR_PREV_PAGE -> {
                if (launcherOverlay.visibility == View.VISIBLE) {
                    launcherOverlay.switchPage(-1)
                } else if (activeOverlayPanelId == "game-cubes") {
                    cubesGame.rotatePiece(clockwise = false)
                }
            }
            GamepadAction.ROTATE_OR_NEXT_PAGE -> {
                if (launcherOverlay.visibility == View.VISIBLE) {
                    launcherOverlay.switchPage(1)
                } else if (activeOverlayPanelId == "game-cubes") {
                    cubesGame.rotatePiece(clockwise = true)
                }
            }
            GamepadAction.CONFIRM -> {
                if (activeOverlayPanelId == "game-backrooms") {
                    backroomsGame.pressConfirmX()
                } else {
                    sceneGraph.focusedPanelId?.let { activatePanel(it) }
                }
            }
            GamepadAction.BACK -> {
                if (launcherOverlay.visibility == View.VISIBLE) {
                    launcherOverlay.visibility = View.GONE
                } else if (focusedPanelContainer.visibility == View.VISIBLE) {
                    focusedPanelContainer.visibility = View.GONE
                    activeOverlayPanelId = null
                }
            }
            GamepadAction.DPAD_LEFT -> if (activeOverlayPanelId == "game-backrooms") backroomsGame.move(-1, 0) else glView.spatialRenderer.touchLook.onDrag(40f, 0f)
            GamepadAction.DPAD_RIGHT -> if (activeOverlayPanelId == "game-backrooms") backroomsGame.move(1, 0) else glView.spatialRenderer.touchLook.onDrag(-40f, 0f)
            GamepadAction.DPAD_UP -> if (activeOverlayPanelId == "game-backrooms") backroomsGame.move(0, -1) else glView.spatialRenderer.touchLook.onDrag(0f, 30f)
            GamepadAction.DPAD_DOWN -> if (activeOverlayPanelId == "game-backrooms") backroomsGame.move(0, 1) else glView.spatialRenderer.touchLook.onDrag(0f, -30f)
        }
    }

    private fun bindViews() {
        glView = findViewById(R.id.spatialGlView)
        handSkeletonOverlay = findViewById(R.id.handSkeletonOverlay)
        topStatusPill = findViewById(R.id.topStatusPill)
        statusText = findViewById(R.id.statusText)
        cameraActionButton = findViewById(R.id.cameraActionButton)
        launcherButton = findViewById(R.id.launcherButton)
        environmentsButton = findViewById(R.id.environmentsButton)
        handsButton = findViewById(R.id.handsButton)
        vrViewerButton = findViewById(R.id.vrViewerButton)
        capabilityButton = findViewById(R.id.capabilityButton)
        recenterButton = findViewById(R.id.recenterButton)
        monoscopicChip = findViewById(R.id.monoscopicChip)
        edgeMarkersText = findViewById(R.id.edgeMarkersText)
        debugAngleText = findViewById(R.id.debugAngleText)
        launcherOverlay = findViewById(R.id.launcherOverlay)
        onScreenKeyboard = findViewById(R.id.onScreenKeyboard)

        focusedPanelContainer = findViewById(R.id.focusedPanelContainer)
        windowHandleBar = findViewById(R.id.windowHandleBar)
        focusedPanelTitle = findViewById(R.id.focusedPanelTitle)
        sharedScreenBadge = findViewById(R.id.sharedScreenBadge)
        toolbarRewind = findViewById(R.id.toolbarRewind)
        toolbarPlayPause = findViewById(R.id.toolbarPlayPause)
        toolbarForward = findViewById(R.id.toolbarForward)
        toolbarSpeed = findViewById(R.id.toolbarSpeed)
        toolbarVolume = findViewById(R.id.toolbarVolume)
        toolbarShrink = findViewById(R.id.toolbarShrink)
        toolbarExpand = findViewById(R.id.toolbarExpand)
        toolbarCloseRedX = findViewById(R.id.toolbarCloseRedX)
        panelNoticeBar = findViewById(R.id.panelNoticeBar)
        panelNoticeText = findViewById(R.id.panelNoticeText)
        panelOpenExternalBtn = findViewById(R.id.panelOpenExternalBtn)
        focusedPanelContentSlot = findViewById(R.id.focusedPanelContentSlot)
        panelBottomBar = findViewById(R.id.panelBottomBar)
        webBackBtn = findViewById(R.id.webBackBtn)
        webForwardBtn = findViewById(R.id.webForwardBtn)
        webPhoneBtn = findViewById(R.id.webPhoneBtn)
        webMicBtn = findViewById(R.id.webMicBtn)
        webUrlInput = findViewById(R.id.webUrlInput)
        webKeyboardBtn = findViewById(R.id.webKeyboardBtn)
        webGoBtn = findViewById(R.id.webGoBtn)
    }

    private fun wireHudAndLauncher() {
        launcherButton.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            if (launcherOverlay.visibility == View.VISIBLE) {
                animateGlassHide(launcherOverlay)
            } else {
                launcherOverlay.showEnvironmentsInline(false)
                animateGlassShow(launcherOverlay)
            }
        }
        environmentsButton.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            launcherOverlay.showEnvironmentsInline(true)
            animateGlassShow(launcherOverlay)
        }
        handsButton.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            HandSettingsDialog.show(
                context = this,
                currentlyEnabled = handTrackingRequested && handTracker.isEnabled(),
                showSkeleton = handSkeletonOverlay.showDiagnosticSkeleton,
                trackerSettings = handTrackerSettings,
                gestureConfig = handGestureEngine.config,
                currentPostureProvider = { latestHandPosture },
            ) { enabled, showSkeleton, newSettings, newConfig ->
                handSkeletonOverlay.showDiagnosticSkeleton = showSkeleton
                handTrackerSettings = newSettings
                handGestureEngine.config = newConfig
                setHandTrackingEnabled(enabled)
            }
        }
        vrViewerButton.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            showStereoAndComfortMenu()
        }
        capabilityButton.setOnClickListener {
            val intent = Intent(this, CapabilityReportActivity::class.java).apply {
                putExtra(CapabilityReportActivity.EXTRA_GPU_RENDERER, glView.spatialRenderer.gpuRendererString)
                putExtra(CapabilityReportActivity.EXTRA_GLES_VERSION, glView.spatialRenderer.glesVersionString)
                putExtra(CapabilityReportActivity.EXTRA_MAX_TEX_SIZE, glView.spatialRenderer.maxTextureSize)
                putExtra(CapabilityReportActivity.EXTRA_HAND_DELEGATE, handTracker.activeDelegateName)
                putExtra(CapabilityReportActivity.EXTRA_HAND_MS, handTracker.averageInferenceMs() ?: -1f)
                putExtra(CapabilityReportActivity.EXTRA_FGS_STATE, if (ScreenMirrorForegroundService.isRunning) "running (mediaProjection)" else "stopped")
                putExtra(CapabilityReportActivity.EXTRA_STEREO_ENABLED, glView.spatialRenderer.stereoEnabled)
                putExtra(CapabilityReportActivity.EXTRA_VIEWER_PROFILE, activeViewerProfile.name)
                putExtra(CapabilityReportActivity.EXTRA_VIEWER_CALIBRATED, activeViewerProfile.calibrated)
            }
            startActivity(intent)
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
                startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", packageName, null),
                    ),
                )
            } else {
                showCameraRationaleAndRequest()
            }
        }

        launcherOverlay.onArrangeInFront = {
            sceneGraph.arrangeInFront(glView.spatialRenderer.effectiveHeadPose())
            syncPanelsToRenderer()
            animateGlassHide(launcherOverlay)
        }
        launcherOverlay.onEnvironmentSelected = { scene ->
            animateGlassHide(launcherOverlay)
            selectEnvironment(scene)
        }
        launcherOverlay.onOpenEnvironments = {
            animateGlassHide(launcherOverlay)
            showEnvironmentPicker()
        }
        launcherOverlay.onExitLauncher = {
            animateGlassHide(launcherOverlay)
        }
        launcherOverlay.onItemSelected = { item ->
            animateGlassHide(launcherOverlay)
            handleLauncherItem(item)
        }
    }

    private fun handleLauncherItem(item: LauncherItem) {
        when (item.id) {
            "youtube" -> spawnOrFocusWebPanel("yt", "YouTube", "https://m.youtube.com", widthDeg = 68f)
            "instagram" -> spawnOrFocusWebPanel("ig", "Instagram", "https://www.instagram.com")
            "tiktok" -> spawnOrFocusWebPanel("tt", "TikTok", "https://www.tiktok.com")
            "browser" -> spawnOrFocusWebPanel("web-${panelSeq++}", "Web Browser", "https://example.org")
            "open_url" -> spawnOrFocusWebPanel("url-${panelSeq++}", "Web Page", "https://example.org", showKeyboard = true)
            "roblox_web" -> spawnOrFocusWebPanel("roblox", "Roblox (WebView)", "https://www.roblox.com")
            "crazygames_web" -> spawnOrFocusWebPanel("crazygames", "CrazyGames (WebView)", "https://www.crazygames.com")
            "gallery" -> spawnOrFocusGalleryPanel()
            "game_backrooms" -> openOwnGamePanel("game-backrooms", "Backrooms", PanelContentType.GAME_BACKROOMS)
            "game_cubes" -> openOwnGamePanel("game-cubes", "مكعبات / Cubes", PanelContentType.GAME_CUBES)
            "game_island" -> openOwnGamePanel("game-island", "The Island", PanelContentType.GAME_ISLAND)
            "mirror_screen" -> requestMirrorPanel()
            "remote_pc" -> showRemotePcPairingDialog()
            else -> showExternalAppsDialog()
        }
    }

    private fun openOwnGamePanel(id: String, title: String, type: PanelContentType) {
        val added = tryAddPanel(id, title, type, "", 62f) ?: return
        syncPanelsToRenderer()
        openFocusedOverlay(added.id)
        panelBottomBar.visibility = View.GONE
        val gameView = when (type) {
            PanelContentType.GAME_BACKROOMS -> OwnGamePanelFactory.createBackroomsView(this, backroomsGame)
            PanelContentType.GAME_CUBES -> OwnGamePanelFactory.createCubesView(this, cubesGame) { unlocked ->
                getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putInt("cubes_unlocked", unlocked).apply()
            }
            PanelContentType.GAME_ISLAND -> OwnGamePanelFactory.createIslandView(this, islandGame)
            else -> View(this)
        }
        attachToPanelSlot(gameView)
    }

    private fun requestMirrorPanel() {
        val added = tryAddPanel("mirror-panel", "Mirror (Shared Screen)", PanelContentType.MIRROR, "", 56f, isSharedScreen = true) ?: return
        syncPanelsToRenderer()
        openFocusedOverlay(added.id)
        panelBottomBar.visibility = View.GONE
        val ctrl = mirrorController ?: MirrorSessionController(
            context = this,
            onFrame = { bmp ->
                runOnUiThread { mirrorImageView?.setImageBitmap(bmp) }
            },
            onStopped = { reason ->
                runOnUiThread {
                    statusText.text = reason
                    if (activeOverlayPanelId == "mirror-panel") {
                        focusedPanelContainer.visibility = View.GONE
                        activeOverlayPanelId = null
                    }
                    sceneGraph.removePanel("mirror-panel")
                    glView.spatialRenderer.removePanelTexture("mirror-panel")
                    syncPanelsToRenderer()
                }
            },
        ).also { mirrorController = it }
        mirrorConsentLauncher.launch(ctrl.createConsentIntent())
    }

    private fun startMirrorSession(resultCode: Int, data: Intent) {
        val img = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        mirrorImageView = img
        val wrapper = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val note = TextView(this).apply {
            text = if (MirrorTapAccessibilityService.tapThroughEnabled) {
                "SHARED SCREEN • Optional single-tap accessibility active (tap-through only)"
            } else {
                "SHARED SCREEN • Watch-only mirror (MediaProjection). Optional tap-through is OFF."
            }
            setTextColor(0xFFFFE082.toInt())
            textSize = 11f
            setPadding(8, 4, 8, 4)
        }
        wrapper.addView(note)
        wrapper.addView(img, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        attachToPanelSlot(wrapper)
        mirrorController?.startForegroundAndProjection(resultCode, data)
    }

    private fun showRemotePcPairingDialog() {
        val input = EditText(this).apply {
            hint = "Paste QR JSON or host:port:token (e.g. 192.168.1.42:48291:token)"
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.remote_pc_title)
            .setMessage("Run tools/pc-host/pc_host.py on your PC on the same LAN, then paste its QR JSON or manual host:port:token code.")
            .setView(input)
            .setPositiveButton("Connect") { _, _ ->
                val info = RemotePcPairingInfo.parseQrOrManual(input.text.toString())
                if (info == null) {
                    Toast.makeText(this, "Invalid pairing payload. Use QR JSON or host:port:token.", Toast.LENGTH_SHORT).show()
                } else {
                    connectRemotePc(info)
                }
            }
            .setNeutralButton(R.string.external_apps_button) { _, _ ->
                showExternalAppsDialog()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun connectRemotePc(info: RemotePcPairingInfo) {
        val added = tryAddPanel("remote-pc", "PC Screen (Shared Screen)", PanelContentType.REMOTE_PC, info.streamUrl(), 72f, isSharedScreen = true) ?: return
        syncPanelsToRenderer()
        openFocusedOverlay(added.id)
        panelBottomBar.visibility = View.GONE
        val img = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        remotePcImageView = img
        val statusLbl = TextView(this).apply {
            text = "SHARED SCREEN • Connecting to LAN host ${info.host}:${info.port}..."
            setTextColor(0xFF90CAF9.toInt())
            textSize = 12f
            setPadding(8, 6, 8, 6)
        }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(statusLbl)
        box.addView(img, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        attachToPanelSlot(box)

        val client = remotePcClient ?: RemotePcClient(
            scope = lifecycleScope,
            onFrame = { bmp -> runOnUiThread { remotePcImageView?.setImageBitmap(bmp) } },
            onState = { st ->
                runOnUiThread {
                    when (st) {
                        is RemotePcState.Connected -> statusLbl.text = "SHARED SCREEN • Connected to ${st.host} (first frame ${st.firstFrameMs} ms)"
                        is RemotePcState.Unreachable -> {
                            statusLbl.text = "Host ${st.host} unreachable (${st.reason}). Check LAN IP and retry."
                            panelNoticeBar.visibility = View.VISIBLE
                            panelNoticeText.text = "PC host unreachable on LAN (${st.reason})."
                        }
                        is RemotePcState.Connecting -> statusLbl.text = "SHARED SCREEN • Connecting to ${st.host}..."
                        RemotePcState.Disconnected -> statusLbl.text = "SHARED SCREEN • Disconnected"
                    }
                }
            },
        ).also { remotePcClient = it }
        client.connect(info)
    }

    private fun showExternalAppsDialog() {
        val specs = listOf(ExternalAppLauncher.ZALITH_LAUNCHER_2, ExternalAppLauncher.WINLATOR)
        val labels = specs.map { "${it.displayName} (Launch by Intent + Mirror Only)" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.external_apps_button)
            .setItems(labels) { _, idx ->
                val spec = specs[idx]
                AlertDialog.Builder(this)
                    .setTitle(spec.displayName)
                    .setMessage(spec.honestNotice)
                    .setPositiveButton("Launch App") { _, _ ->
                        val intent = ExternalAppLauncher.findLaunchIntent(this, spec)
                        if (intent != null) {
                            startActivity(intent)
                        } else {
                            Toast.makeText(this, "${spec.displayName} is not installed on this device.", Toast.LENGTH_LONG).show()
                        }
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
            .show()
    }

    private fun spawnOrFocusWebPanel(
        id: String,
        title: String,
        url: String,
        widthDeg: Float = 48f,
        showKeyboard: Boolean = false,
    ) {
        val added = tryAddPanel(id, title, PanelContentType.WEB, url, widthDeg) ?: return
        syncPanelsToRenderer()
        openFocusedOverlay(added.id)
        val controller = webControllers.getOrPut(added.id) {
            WebPanelController(this, BuildConfig.VERSION_NAME) { status ->
                runOnUiThread {
                    if (activeOverlayPanelId == added.id) {
                        webUrlInput.setText(status.currentUrl)
                        if (status.errorMessage != null) {
                            panelNoticeBar.visibility = View.VISIBLE
                            panelNoticeText.text = status.errorMessage
                        } else {
                            panelNoticeBar.visibility = View.GONE
                        }
                    }
                }
            }.also { it.loadUrl(url) }
        }
        attachToPanelSlot(controller.webView)
        panelBottomBar.visibility = View.VISIBLE
        webUrlInput.setText(url)
        onScreenKeyboard.visibility = if (showKeyboard) View.VISIBLE else View.GONE
    }

    private fun spawnOrFocusGalleryPanel() {
        val id = "gallery-panel"
        val added = tryAddPanel(id, "Gallery Video", PanelContentType.GALLERY, "", 56f) ?: return
        syncPanelsToRenderer()
        openFocusedOverlay(added.id)
        panelBottomBar.visibility = View.GONE
        val existingMedia = mediaControllers[id]
        if (existingMedia != null && existingMedia.currentState().sourceUri.isNotBlank()) {
            attachToPanelSlot(existingMedia.createPlayerView(this))
            updatePlayPauseGlyph(existingMedia.currentState().isPlaying)
        } else {
            showGalleryEmptyState()
        }
    }

    private fun showGalleryEmptyState() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }
        val msg = TextView(this).apply {
            text = getString(R.string.gallery_empty_prompt)
            setTextColor(0xFFD8E6F5.toInt())
            textSize = 15f
            gravity = Gravity.CENTER
        }
        val pickBtn = Button(this).apply {
            text = getString(R.string.choose_video_button)
            setOnClickListener {
                pickVideoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            }
        }
        box.addView(msg)
        box.addView(pickBtn)
        attachToPanelSlot(box)
    }

    private fun openMediaInPanel(panelId: String, uri: Uri) {
        val controller = mediaControllers.getOrPut(panelId) {
            MediaPanelController(this) { state ->
                runOnUiThread {
                    sceneGraph.updatePanelState(panelId, isPlaying = state.isPlaying, sourceUri = state.sourceUri)
                    ambientAudio.setDucking(state.isPlaying)
                    if (activeOverlayPanelId == panelId) {
                        updatePlayPauseGlyph(state.isPlaying)
                        toolbarSpeed.text = "x${state.speed}"
                    }
                }
            }
        }
        controller.loadUri(uri)
        attachToPanelSlot(controller.createPlayerView(this))
    }

    private fun wirePanelChrome() {
        toolbarRewind.setOnClickListener {
            activeOverlayPanelId?.let { mediaControllers[it]?.seekRelativeMs(-10_000L) }
        }
        toolbarPlayPause.setOnClickListener {
            val id = activeOverlayPanelId ?: return@setOnClickListener
            val media = mediaControllers[id]
            if (media != null) {
                media.togglePlayPause()
            } else {
                val p = sceneGraph.getPanel(id) ?: return@setOnClickListener
                val next = !p.isPlaying
                sceneGraph.updatePanelState(id, isPlaying = next)
                updatePlayPauseGlyph(next)
            }
        }
        toolbarForward.setOnClickListener {
            activeOverlayPanelId?.let { mediaControllers[it]?.seekRelativeMs(10_000L) }
        }
        toolbarSpeed.setOnClickListener {
            activeOverlayPanelId?.let { id ->
                val speed = mediaControllers[id]?.cycleSpeed() ?: 1.0f
                toolbarSpeed.text = "x$speed"
            }
        }
        toolbarVolume.setOnClickListener {
            activeOverlayPanelId?.let { id ->
                val muted = mediaControllers[id]?.toggleMute() ?: false
                toolbarVolume.text = if (muted) "🔇" else "🔊"
            }
        }
        toolbarShrink.setOnClickListener {
            activeOverlayPanelId?.let { id ->
                val p = sceneGraph.getPanel(id) ?: return@setOnClickListener
                sceneGraph.resizePanel(id, p.widthDeg - 10f)
                syncPanelsToRenderer()
            }
        }
        toolbarExpand.setOnClickListener {
            activeOverlayPanelId?.let { id ->
                val media = mediaControllers[id]
                val expanded = media?.toggleExpandForwardView() ?: false
                val p = sceneGraph.getPanel(id) ?: return@setOnClickListener
                sceneGraph.resizePanel(id, if (expanded) 84f else p.widthDeg + 10f)
                val lp = focusedPanelContainer.layoutParams as FrameLayout.LayoutParams
                val margin = if (expanded) 8 else 56
                lp.setMargins(margin, 44, margin, 44)
                focusedPanelContainer.layoutParams = lp
                syncPanelsToRenderer()
            }
        }
        toolbarCloseRedX.setOnClickListener {
            val id = activeOverlayPanelId ?: return@setOnClickListener
            closePanel(id)
        }

        webBackBtn.setOnClickListener { activeOverlayPanelId?.let { webControllers[it]?.goBack() } }
        webForwardBtn.setOnClickListener { activeOverlayPanelId?.let { webControllers[it]?.goForward() } }
        webPhoneBtn.setOnClickListener { activeOverlayPanelId?.let { webControllers[it]?.openInExternalBrowser() } }
        panelOpenExternalBtn.setOnClickListener { activeOverlayPanelId?.let { webControllers[it]?.openInExternalBrowser() } }
        webGoBtn.setOnClickListener {
            val url = webUrlInput.text?.toString().orEmpty()
            activeOverlayPanelId?.let { webControllers[it]?.loadUrl(url) }
            onScreenKeyboard.visibility = View.GONE
        }
        webKeyboardBtn.setOnClickListener {
            onScreenKeyboard.visibility = if (onScreenKeyboard.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
    }

    private fun wireKeyboard() {
        onScreenKeyboard.onKeyInput = { ch ->
            webUrlInput.append(ch)
        }
        onScreenKeyboard.onBackspace = {
            val txt = webUrlInput.text?.toString().orEmpty()
            if (txt.isNotEmpty()) {
                webUrlInput.setText(txt.dropLast(1))
                webUrlInput.setSelection(webUrlInput.text.length)
            }
        }
        onScreenKeyboard.onEnter = {
            webGoBtn.performClick()
        }
        onScreenKeyboard.onClose = {
            onScreenKeyboard.visibility = View.GONE
        }
    }

    private fun configureSpeechCapability() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        }
        val available = packageManager.queryIntentActivities(intent, 0).isNotEmpty()
        if (!available) {
            webMicBtn.isEnabled = false
            webMicBtn.alpha = 0.4f
            webMicBtn.contentDescription = getString(R.string.speech_unavailable_notice)
        } else {
            webMicBtn.setOnClickListener {
                runCatching { speechRecognizerLauncher.launch(intent) }
                    .onFailure {
                        Toast.makeText(this, R.string.speech_unavailable_notice, Toast.LENGTH_SHORT).show()
                    }
            }
        }
    }

    private fun showStereoAndComfortMenu() {
        val stereoOn = glView.spatialRenderer.stereoEnabled
        val horizonOn = headPoseSensor.horizonLockEnabled
        val options = arrayOf(
            if (stereoOn) "Switch to Flat Single-View Mode (escape hatch)" else "Enable Split-Screen VR MODE (uncalibrated=${!activeViewerProfile.calibrated})",
            "Horizon Lock: ${if (horizonOn) "ON" else "OFF"}",
            "Run 6-Step Viewer Setup Wizard",
            "External Launchers (Zalith 2 / Winlator — Intent Only)",
            "Recenter Forward View",
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.comfort_dialog_title)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> setStereoMode(!stereoOn)
                    1 -> {
                        val next = !horizonOn
                        headPoseSensor.horizonLockEnabled = next
                        glView.spatialRenderer.horizonLockEnabled = next
                    }
                    2 -> viewerWizardLauncher.launch(Intent(this, ViewerSetupWizardActivity::class.java))
                    3 -> showExternalAppsDialog()
                    4 -> recenterButton.performClick()
                }
            }
            .show()
    }

    private fun setStereoMode(enabled: Boolean) {
        glView.spatialRenderer.stereoEnabled = enabled
        glView.spatialRenderer.viewerProfile = activeViewerProfile
        updateMonoscopicChipVisibility()
        if (!enabled) {
            statusText.text = getString(R.string.stereo_flat_escape_notice)
        } else {
            val calNote = if (activeViewerProfile.calibrated) activeViewerProfile.name else "uncalibrated neutral profile"
            statusText.text = "VR MODE active ($calNote) • Monoscopic passthrough"
        }
    }

    private fun updateMonoscopicChipVisibility() {
        val show = glView.spatialRenderer.stereoEnabled && currentEnvironment.usesCamera
        monoscopicChip.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun restoreViewerProfile() {
        val prefs = getSharedPreferences(ViewerSetupWizardActivity.PREFS_VIEWER, Context.MODE_PRIVATE)
        val json = prefs.getString(ViewerSetupWizardActivity.KEY_ACTIVE_PROFILE, null)
        val saved = if (!json.isNullOrBlank()) {
            runCatching { ViewerProfilePersistence.deserialize(json).firstOrNull() }.getOrNull()
        } else {
            null
        }
        activeViewerProfile = saved ?: ViewerProfile.NEUTRAL_UNCALIBRATED
        glView.spatialRenderer.viewerProfile = activeViewerProfile
        // Section 8.6: Never enable stereo silently on first launch.
        glView.spatialRenderer.stereoEnabled = false
    }

    private fun applyViewerProfile(profile: ViewerProfile) {
        activeViewerProfile = profile
        glView.spatialRenderer.viewerProfile = profile
        if (!profile.canUseCameraPassthroughAndHands()) {
            setHandTrackingEnabled(false)
            if (currentEnvironment.usesCamera) {
                selectEnvironment(EnvironmentScene.DARK_CINEMA)
            }
            showStatusNotice(getString(R.string.viewer_camera_blocked_notice))
        }
        updateMonoscopicChipVisibility()
    }

    private fun showEnvironmentPicker() {
        val scenes = EnvironmentScene.entries
        val labels = scenes.map { "${it.arabicLabel} — ${it.englishLabel}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.environments_button)
            .setItems(labels) { _, which ->
                selectEnvironment(scenes[which])
            }
            .setNeutralButton(
                if (ambientAudio.enabled) "Audio: ON" else "Audio: OFF",
            ) { _, _ ->
                ambientAudio.enabled = !ambientAudio.enabled
                if (ambientAudio.enabled) {
                    ambientAudio.startForScene(currentEnvironment)
                } else {
                    ambientAudio.stop()
                }
            }
            .show()
    }

    private fun selectEnvironment(scene: EnvironmentScene) {
        currentEnvironment = scene
        if (scene.usesCamera) {
            glView.spatialRenderer.panoramaBackgroundEnabled = false
            ambientAudio.stop()
            checkAndStartCamera()
        } else {
            if (!handTrackingRequested) {
                cameraSource.stop()
            }
            glView.spatialRenderer.cameraBackgroundEnabled = false
            val bmp = ProceduralPanoramaGenerator.generate(scene)
            glView.spatialRenderer.updateEnvironmentBitmap(bmp)
            glView.spatialRenderer.panoramaBackgroundEnabled = true
            statusText.text = "${scene.arabicLabel} (${scene.englishLabel})"
            ambientAudio.startForScene(scene)
        }
        updateMonoscopicChipVisibility()
    }

    private fun openFocusedOverlay(panelId: String) {
        val p = sceneGraph.getPanel(panelId) ?: return
        activeOverlayPanelId = panelId
        focusedPanelTitle.text = p.title
        sharedScreenBadge.visibility = if (p.isSharedScreen) View.VISIBLE else View.GONE
        panelNoticeBar.visibility = View.GONE
        updatePlayPauseGlyph(p.isPlaying)
        animateGlassShow(focusedPanelContainer)
    }

    private fun animateGlassShow(view: View) {
        if (view.visibility == View.VISIBLE && view.alpha >= 0.99f) return
        view.animate().cancel()
        view.alpha = 0f
        view.scaleX = 0.94f
        view.scaleY = 0.94f
        view.visibility = View.VISIBLE
        view.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(200L)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun animateGlassHide(view: View) {
        if (view.visibility != View.VISIBLE) return
        view.animate().cancel()
        view.animate()
            .alpha(0f)
            .scaleX(0.95f)
            .scaleY(0.95f)
            .setDuration(160L)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                view.visibility = View.GONE
                view.alpha = 1f
                view.scaleX = 1f
                view.scaleY = 1f
            }
            .start()
    }

    private fun showStatusNotice(message: String) {
        topStatusPill.visibility = View.VISIBLE
        statusText.text = message
    }

    private fun attachToPanelSlot(view: View) {
        (view.parent as? ViewGroup)?.removeView(view)
        focusedPanelContentSlot.removeAllViews()
        focusedPanelContentSlot.addView(
            view,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
    }

    private fun updatePlayPauseGlyph(isPlaying: Boolean) {
        toolbarPlayPause.text = if (isPlaying) "⏸" else "▶"
    }

    private fun closePanel(panelId: String) {
        webControllers.remove(panelId)?.destroy()
        mediaControllers.remove(panelId)?.release()
        if (panelId == "mirror-panel") mirrorController?.stop()
        if (panelId == "remote-pc") remotePcClient?.disconnect()
        sceneGraph.removePanel(panelId)
        glView.spatialRenderer.removePanelTexture(panelId)
        if (activeOverlayPanelId == panelId) {
            activeOverlayPanelId = null
            focusedPanelContentSlot.removeAllViews()
            animateGlassHide(focusedPanelContainer)
            onScreenKeyboard.visibility = View.GONE
        }
        ambientAudio.setDucking(mediaControllers.values.any { it.currentState().isPlaying })
        syncPanelsToRenderer()
    }

    private fun tryAddPanel(
        id: String,
        title: String,
        type: PanelContentType,
        uri: String,
        widthDeg: Float,
        isSharedScreen: Boolean = false,
    ): PanelRecord? {
        return when (
            val res = sceneGraph.addPanel(
                id = id,
                title = title,
                contentType = type,
                sourceUri = uri,
                headPose = glView.spatialRenderer.effectiveHeadPose(),
                widthDeg = widthDeg,
                isSharedScreen = isSharedScreen,
            )
        ) {
            is AddPanelResult.Added -> res.panel
            is AddPanelResult.CapReached -> {
                AlertDialog.Builder(this)
                    .setMessage(res.message)
                    .setPositiveButton(R.string.panel_cap_close_one) { _, _ ->
                        val evicted = sceneGraph.evictLeastRecentlyUsedNonFocused()
                        evicted.evictedPanel?.let { closePanel(it.id) }
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
                null
            }
        }
    }

    private fun stepGazeAndThermal() {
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
            dwellPulseUntilMs = now + 220L
            activatePanel(dwell.activatedTargetId!!)
        }
        glView.spatialRenderer.dwellConfirmPulse = if (now < dwellPulseUntilMs) {
            ((dwellPulseUntilMs - now) / 220f).coerceIn(0f, 1f)
        } else {
            0f
        }

        if (now - lastThermalPollMs >= 2000L) {
            lastThermalPollMs = now
            val level = readThermalLevel()
            val step = thermalGovernor.evaluate(
                thermalLevel = level,
                p95FrameTimeMs = glView.spatialRenderer.lastFrameTimeMs,
                stereoActive = glView.spatialRenderer.stereoEnabled,
                nowMs = now,
            )
            if (step.pauseBackgroundVideoPanels) {
                for ((id, ctrl) in mediaControllers) {
                    if (id != sceneGraph.focusedPanelId) ctrl.pause()
                }
            }
            if (handTracker.isEnabled()) {
                handTracker.setTargetHz(step.handHz)
            }
            if (step.stopHandTracking && handTrackingRequested) {
                handTrackingRequested = false
                handTracker.stop()
                statusText.text = getString(R.string.thermal_severe_hand_stopped)
                AlertDialog.Builder(this)
                    .setMessage(R.string.thermal_severe_hand_stopped)
                    .setPositiveButton(R.string.thermal_reenable_hands) { _, _ ->
                        thermalGovernor.userReenableHandTracking(System.currentTimeMillis(), readThermalLevel())
                        setHandTrackingEnabled(true)
                    }
                    .setNegativeButton(android.R.string.ok, null)
                    .show()
            } else if (step.warnUserHot) {
                statusText.text = getString(R.string.thermal_warning_hot)
            }
        }

        val markers = sceneGraph.computeOffscreenMarkers(pose)
        if (markers.isEmpty()) {
            edgeMarkersText.visibility = View.GONE
        } else {
            edgeMarkersText.visibility = View.VISIBLE
            edgeMarkersText.text = markers.joinToString(" | ") { m ->
                val arrow = when (m.direction) {
                    EdgeMarker.Direction.LEFT -> "◀"
                    EdgeMarker.Direction.RIGHT -> "▶"
                    EdgeMarker.Direction.UP -> "▲"
                    EdgeMarker.Direction.DOWN -> "▼"
                }
                "$arrow ${m.title}"
            }
        }

        val focusedId = sceneGraph.focusedPanelId
        val rel = focusedId?.let { sceneGraph.debugRelativeAngleDeg(it, pose) }
        debugAngleText.text = if (rel != null) {
            String.format(
                Locale.US,
                "Head %.1f°/%.1f° | Δ%.1f° | %d/%d | %s",
                pose.yawDeg,
                pose.pitchDeg,
                rel.first,
                sceneGraph.listPanels().size,
                sceneGraph.maxLivePanels,
                thermalGovernor.currentStep.name,
            )
        } else {
            String.format(Locale.US, "Head %.1f°/%.1f° | %s", pose.yawDeg, pose.pitchDeg, thermalGovernor.currentStep.name)
        }
    }

    private fun readThermalLevel(): ThermalLevel {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return ThermalLevel.UNKNOWN
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return ThermalLevel.UNKNOWN
        return ThermalLevel.fromAndroidCode(pm.currentThermalStatus)
    }

    private fun activatePanel(panelId: String) {
        sceneGraph.focusPanel(panelId)
        val count = (panelTapCounts[panelId] ?: 0) + 1
        panelTapCounts[panelId] = count
        val panel = sceneGraph.getPanel(panelId)
        if (panel != null) {
            when (panel.contentType) {
                PanelContentType.WEB -> spawnOrFocusWebPanel(panel.id, panel.title, panel.sourceUri.ifBlank { "https://example.org" }, panel.widthDeg)
                PanelContentType.GALLERY, PanelContentType.MEDIA -> spawnOrFocusGalleryPanel()
                else -> Unit
            }
        }
        syncPanelsToRenderer()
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
            val bmp = SpatialRenderer.renderTestCardBitmap(
                title = panel.title,
                subtitle = if (panel.isCurved) "${getString(R.string.test_panel_subtitle)} (curved ${panel.widthDeg.toInt()}°)" else getString(R.string.test_panel_subtitle),
                tapCount = panelTapCounts[panel.id] ?: 0,
                isHighlighted = panel.id == sceneGraph.focusedPanelId,
                handleTinted = panel.id == tintedHandlePanelId,
                sharedScreenBadge = panel.isSharedScreen,
                enlargeHint = panel.needsEnlargeHint,
                isPlaying = panel.isPlaying,
            )
            glView.spatialRenderer.updatePanelBitmap(panel.id, bmp)
        }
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

    private fun setHandTrackingEnabled(enabled: Boolean) {
        handTrackingRequested = enabled
        if (!enabled) {
            handTracker.stop()
            handGestureEngine.reset()
            tintedHandlePanelId = null
            latestHandPosture = HandPosture.NONE
            handSkeletonOverlay.updateHand(null, com.roomscreens.spatial.HandGestureFrameOutput(), launcherOverlay.visibility == View.VISIBLE)
            inputArbitrator.clearHand(System.currentTimeMillis())
            if (!currentEnvironment.usesCamera) {
                cameraSource.stop()
            }
            syncPanelsToRenderer()
            return
        }
        if (!hasCameraPermission()) {
            showCameraRationaleAndRequest()
            return
        }
        val started = handTracker.start(handTrackerSettings)
        if (started) {
            handTracker.setTargetHz(thermalGovernor.currentStep.handHz.coerceAtLeast(10))
            startCameraIfReady()
        }
    }

    private fun handleHandLandmarks(points: List<LandmarkPoint>?, timestampMs: Long) {
        val now = if (timestampMs > 0L) timestampMs else System.currentTimeMillis()
        val focused = sceneGraph.focusedPanelId?.let { sceneGraph.getPanel(it) }
        val target = if (points != null && focused != null) {
            val tip = points[8]
            val onHandle = tip.y > 0.72f && tip.x in 0.25f..0.75f
            val onCorner = tip.y > 0.72f && tip.x > 0.75f
            HandInteractionTarget(
                panelId = focused.id,
                onHandleBar = onHandle,
                onCornerBracket = onCorner,
            )
        } else {
            HandInteractionTarget()
        }

        val out = handGestureEngine.update(points, now, target)
        latestHandPosture = out.posture

        runOnUiThread {
            handSkeletonOverlay.updateHand(points, out, launcherOverlay.visibility == View.VISIBLE)
            if (out.handVisible) {
                inputArbitrator.reportHand(System.currentTimeMillis())
            } else if (out.fallBackToGaze) {
                inputArbitrator.clearHand(System.currentTimeMillis())
            }
            if (out.showHandLostChip) {
                Toast.makeText(this, R.string.hand_lost_chip, Toast.LENGTH_SHORT).show()
            }
            if (out.showOutOfFrameHint) {
                Toast.makeText(this, R.string.hand_out_of_frame_hint, Toast.LENGTH_SHORT).show()
            }
            if (out.palmButtonToggledLauncher) {
                if (launcherOverlay.visibility == View.VISIBLE) {
                    animateGlassHide(launcherOverlay)
                } else {
                    launcherOverlay.showEnvironmentsInline(false)
                    animateGlassShow(launcherOverlay)
                }
            }
            val prevTint = tintedHandlePanelId
            tintedHandlePanelId = if (out.handleTinted) out.grabbedPanelId else null
            windowHandleBar.setBackgroundResource(
                if (out.handleTinted) R.drawable.bg_handle_pill_pinched else R.drawable.bg_handle_pill,
            )
            if (out.grabMode == HandGrabMode.HANDLE_MOVE && out.grabbedPanelId != null) {
                val p = sceneGraph.getPanel(out.grabbedPanelId!!)
                if (p != null) {
                    sceneGraph.movePanel(
                        id = p.id,
                        newAzimuthDeg = p.pose.azimuthDeg + out.moveDeltaAzimuthDeg,
                        newElevationDeg = p.pose.elevationDeg + out.moveDeltaElevationDeg,
                        newDistanceM = p.pose.distanceMeters + out.moveDeltaDistanceM,
                    )
                    syncPanelsToRenderer()
                }
            } else if (out.grabMode == HandGrabMode.CORNER_RESIZE && out.grabbedPanelId != null) {
                val p = sceneGraph.getPanel(out.grabbedPanelId!!)
                if (p != null) {
                    sceneGraph.resizePanel(p.id, p.widthDeg + out.resizeDeltaWidthDeg)
                    syncPanelsToRenderer()
                }
            } else if (prevTint != tintedHandlePanelId) {
                syncPanelsToRenderer()
            }
        }
    }

    private fun startCameraIfReady() {
        val st = cameraSurfaceTexture ?: return
        val analyzer: ((androidx.camera.core.ImageProxy) -> Unit)? =
            if (handTrackingRequested && handTracker.isEnabled()) {
                { image -> handTracker.processCameraFrame(image) }
            } else {
                null
            }
        val step = thermalGovernor.currentStep
        cameraSource.start(
            lifecycleOwner = this,
            surfaceTexture = st,
            targetResolution = android.util.Size(step.cameraWidth, step.cameraHeight),
            frameAnalyzer = analyzer,
            onStateChanged = { state ->
                runOnUiThread {
                    when (state) {
                        is CameraState.Active -> {
                            glView.spatialRenderer.cameraBackgroundEnabled = true
                            if (hasRotationSensor) {
                                statusText.text = getString(R.string.status_camera_live)
                                topStatusPill.visibility = View.GONE
                            } else {
                                showStatusNotice(getString(R.string.no_rotation_sensor_banner))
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
        showStatusNotice(message)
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
