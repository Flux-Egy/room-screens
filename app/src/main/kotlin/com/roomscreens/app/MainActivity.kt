package com.roomscreens.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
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
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
import com.roomscreens.environments.EnvironmentAssetLoader
import com.roomscreens.environments.EnvironmentScene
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
import com.roomscreens.spatial.DebugOverlayPolicy
import com.roomscreens.spatial.EdgeMarker
import com.roomscreens.spatial.HandGestureEngine
import com.roomscreens.spatial.HandGrabMode
import com.roomscreens.spatial.HandInteractionTarget
import com.roomscreens.spatial.HandPosture
import com.roomscreens.spatial.InputArbitrator
import com.roomscreens.spatial.LandmarkPoint
import com.roomscreens.spatial.LayoutPersistence
import com.roomscreens.spatial.PanelContentType
import com.roomscreens.spatial.PanelRecord
import com.roomscreens.spatial.RayPanelIntersection
import com.roomscreens.spatial.SceneGraph
import com.roomscreens.spatial.SphericalPose
import com.roomscreens.spatial.ViewerProfile
import com.roomscreens.spatial.ViewerProfilePersistence
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var liveContentHost: FrameLayout
    private lateinit var cameraDirectSurfaceView: SurfaceView
    private lateinit var glView: SpatialGlSurfaceView
    private lateinit var handSkeletonOverlay: HandSkeletonOverlayView
    private lateinit var topStatusPill: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var cameraActionButton: Button
    private lateinit var launcherButton: ImageButton
    private lateinit var environmentsButton: ImageButton
    private lateinit var handsButton: ImageButton
    private lateinit var recenterButton: ImageButton
    private lateinit var moreButton: ImageButton
    private lateinit var bottomQuestDockContainer: View
    private lateinit var dockVideoBtn: ImageButton
    private lateinit var dockBrowserBtn: ImageButton
    private lateinit var dockPhotosBtn: ImageButton
    private lateinit var dockCubesBtn: ImageButton
    private lateinit var dockVideoDot: View
    private lateinit var dockBrowserDot: View
    private lateinit var dockPhotosDot: View
    private lateinit var dockCubesDot: View
    private lateinit var moreMenuOverlay: FrameLayout
    private lateinit var moreMenuCloseBtn: ImageButton
    private lateinit var moreVrButton: LinearLayout
    private lateinit var moreControlsGuideButton: LinearLayout
    private lateinit var moreCapabilityButton: LinearLayout
    private lateinit var moreWizardButton: LinearLayout
    private lateinit var touchDebugSection: LinearLayout
    private lateinit var debugMultitaskBtn: LinearLayout
    private lateinit var debugCinemaBtn: LinearLayout
    private lateinit var debugGamesBtn: LinearLayout
    private lateinit var debugStereoBtn: LinearLayout
    private lateinit var debugReadoutBtn: LinearLayout
    private lateinit var debugReadoutLabel: TextView
    private lateinit var debugGuideBtn: LinearLayout
    private lateinit var controlsGuideOverlay: FrameLayout
    private lateinit var controlsGuideDismissBtn: TextView
    private lateinit var monoscopicChip: TextView
    private lateinit var edgeMarkersText: TextView
    private lateinit var debugAngleText: TextView
    private lateinit var launcherOverlay: LauncherOverlayView
    private lateinit var onScreenKeyboard: OnScreenKeyboardView

    private lateinit var focusedPanelContainer: LinearLayout
    private lateinit var windowHandleBar: View
    private lateinit var focusedPanelTitle: TextView
    private lateinit var sharedScreenBadge: TextView
    private lateinit var toolbarRewind: ImageButton
    private lateinit var toolbarPlayPause: ImageButton
    private lateinit var toolbarForward: ImageButton
    private lateinit var toolbarSpeed: Button
    private lateinit var toolbarVolume: ImageButton
    private lateinit var toolbarShrink: ImageButton
    private lateinit var toolbarExpand: ImageButton
    private lateinit var toolbarCloseRedX: ImageButton
    private lateinit var panelNoticeBar: LinearLayout
    private lateinit var panelNoticeText: TextView
    private lateinit var panelOpenExternalBtn: Button
    private lateinit var focusedPanelContentSlot: FrameLayout
    private lateinit var panelBottomBar: LinearLayout
    private lateinit var webBackBtn: ImageButton
    private lateinit var webForwardBtn: ImageButton
    private lateinit var webPhoneBtn: ImageButton
    private lateinit var webMicBtn: ImageButton
    private lateinit var webUrlInput: EditText
    private lateinit var webKeyboardBtn: ImageButton
    private lateinit var webGoBtn: ImageButton

    private lateinit var cameraSource: CameraPassthroughSource
    private lateinit var headPoseSensor: HeadPoseSensor
    private lateinit var handTracker: MediaPipeHandTracker
    private lateinit var liveHostManager: LivePanelHostManager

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
    private var wasPinchingContent = false
    private var activeHandContentPanelId: String? = null
    private var wasLauncherPinching = false
    @Volatile private var latestHandPosture: HandPosture = HandPosture.NONE
    @Volatile private var tintedHandlePanelId: String? = null

    private val webControllers = mutableMapOf<String, WebPanelController>()
    private val mediaControllers = mutableMapOf<String, MediaPanelController>()
    private val panelTapCounts = mutableMapOf<String, Int>()
    private val uiHandler = Handler(Looper.getMainLooper())

    private var directCameraSurface: Surface? = null
    private var cameraSurfaceTexture: SurfaceTexture? = null
    private var cameraPermissionDeniedPermanently = false
    private var hasRotationSensor = false
    private var currentEnvironment: EnvironmentScene = EnvironmentScene.YOUR_ROOM
    private var environmentLoadJob: Job? = null
    private var activeViewerProfile: ViewerProfile = ViewerProfile.NEUTRAL_UNCALIBRATED
    private var activeOverlayPanelId: String? = null
    private var debugOverlaysEnabled: Boolean = false
    private var initialPoseCentered: Boolean = false
    private var panelSeq = 1
    private var lastThermalPollMs = 0L
    private var dwellPulseUntilMs = 0L
    private var lastCameraPreviewSize: android.util.Size? = null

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
        val panelId = activeOverlayPanelId ?: sceneGraph.focusedPanelId ?: "gallery-panel"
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
            (sceneGraph.focusedPanelId ?: activeOverlayPanelId)?.let { id ->
                webControllers[id]?.loadUrl(spoken)
            }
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
            showStatusNotice(getString(R.string.mirror_consent_denied))
            closePanel("mirror-panel")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        bindViews()

        debugOverlaysEnabled = if (BuildConfig.DEBUG) {
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_DEBUG_OVERLAYS, false)
        } else {
            false
        }
        debugAngleText.visibility = View.GONE
        topStatusPill.visibility = View.GONE

        cameraSource = CameraPassthroughSource(this)
        headPoseSensor = HeadPoseSensor(this).apply {
            displayRotation = currentDisplayRotation()
        }
        handTracker = MediaPipeHandTracker(
            context = this,
            onLandmarks = { pts, ts -> handleHandLandmarks(pts, ts) },
            onStatusChanged = { status ->
                runOnUiThread {
                    if (status is HandTrackerStatus.Failed) {
                        handTrackingRequested = false
                        updateHandsButtonVisual()
                        showStatusNotice(getString(R.string.hand_settings_title) + ": تعذّر تشغيل نموذج تتبع اليد.")
                    } else if (status is HandTrackerStatus.Active) {
                        updateHandsButtonVisual()
                    }
                }
            },
        )
        liveHostManager = LivePanelHostManager(liveContentHost, glView.spatialRenderer)

        setupDirectCameraSurfaceHolder()
        restoreOrSeedPanels()
        restoreViewerProfile()
        cubesGame.restoreUnlockedLevel(getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt("cubes_unlocked", 1))
        wireHudAndLauncher()
        wireGlSurfaceCallbacks()
        wirePanelChrome()
        wireKeyboard()
        configureSpeechCapability()
        updateHandsButtonVisual()

        glView.onCameraSurfaceCreated = { st ->
            cameraSurfaceTexture = st
            runOnUiThread {
                if (currentEnvironment.usesCamera) checkAndStartCamera()
            }
        }

        handleDebugLaunchIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDebugLaunchIntent(intent)
    }

    private fun setupDirectCameraSurfaceHolder() {
        cameraDirectSurfaceView.holder.addCallback(
            object : SurfaceHolder.Callback {
                override fun surfaceCreated(holder: SurfaceHolder) {
                    directCameraSurface = holder.surface
                    if (currentEnvironment.usesCamera && !glView.spatialRenderer.stereoEnabled) {
                        checkAndStartCamera()
                    }
                }

                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                    directCameraSurface = holder.surface
                }

                override fun surfaceDestroyed(holder: SurfaceHolder) {
                    directCameraSurface = null
                    cameraSource.stop()
                    glView.spatialRenderer.directCameraSurfaceActive = false
                }
            },
        )
    }

    private fun wireGlSurfaceCallbacks() {
        glView.onPanelTapped = { panelId, _, _ ->
            if (launcherOverlay.visibility != View.VISIBLE &&
                controlsGuideOverlay.visibility != View.VISIBLE &&
                moreMenuOverlay.visibility != View.VISIBLE
            ) {
                inputArbitrator.reportTouch(System.currentTimeMillis())
                if (liveHostManager.hasPanel(panelId)) {
                    sceneGraph.focusPanel(panelId)
                    liveHostManager.focusedPanelId = panelId
                    syncPanelsToRenderer()
                } else {
                    activatePanel(panelId)
                }
            }
        }
        glView.onPanelContentTouch = { panelId, action, u, v ->
            if (launcherOverlay.visibility != View.VISIBLE &&
                controlsGuideOverlay.visibility != View.VISIBLE &&
                moreMenuOverlay.visibility != View.VISIBLE
            ) {
                inputArbitrator.reportTouch(System.currentTimeMillis())
                if (action == MotionEvent.ACTION_DOWN) {
                    sceneGraph.focusPanel(panelId)
                    liveHostManager.focusedPanelId = panelId
                }
                liveHostManager.dispatchTouch(panelId, action, u, v)
            }
        }
        glView.onPanelChromeClick = { panelId, slotIndex ->
            inputArbitrator.reportTouch(System.currentTimeMillis())
            handlePanelChromeSlot(panelId, slotIndex)
        }
        glView.onPanelHandleDrag = { panelId, dAzDeg, dElDeg, finished ->
            inputArbitrator.reportTouch(System.currentTimeMillis())
            tintedHandlePanelId = if (finished) null else panelId
            glView.spatialRenderer.tintedHandlePanelId = tintedHandlePanelId
            if (!finished) {
                sceneGraph.getPanel(panelId)?.let { p ->
                    sceneGraph.movePanel(
                        id = panelId,
                        newAzimuthDeg = p.pose.azimuthDeg + dAzDeg,
                        newElevationDeg = p.pose.elevationDeg + dElDeg,
                    )
                }
            }
            syncPanelsToRenderer()
        }
        glView.onPanelCornerResize = { panelId, dWidthDeg, dAspect, finished ->
            inputArbitrator.reportTouch(System.currentTimeMillis())
            sceneGraph.getPanel(panelId)?.let { p ->
                sceneGraph.resizePanelWithAspect(
                    id = panelId,
                    newWidthDeg = p.widthDeg + dWidthDeg,
                    newAspectRatio = p.aspectRatio + dAspect,
                )
            }
            if (finished) {
                sceneGraph.getPanel(panelId)?.let { updated ->
                    liveHostManager.updatePanelAspectIfNeeded(panelId, updated.aspectRatio)
                }
            }
            syncPanelsToRenderer()
        }
        glView.onPanelPinchResize = { panelId, dWidthDeg, finished ->
            inputArbitrator.reportTouch(System.currentTimeMillis())
            if (!finished) {
                sceneGraph.getPanel(panelId)?.let { p ->
                    val nextWidth = (p.widthDeg + dWidthDeg).coerceIn(22f, 92f)
                    val targetAspect = if (nextWidth >= 60f) {
                        (p.aspectRatio + (dWidthDeg * 0.012f)).coerceIn(0.85f, 16f / 9f)
                    } else {
                        p.aspectRatio
                    }
                    sceneGraph.resizePanelWithAspect(panelId, nextWidth, targetAspect)
                }
            } else {
                sceneGraph.getPanel(panelId)?.let { updated ->
                    liveHostManager.updatePanelAspectIfNeeded(panelId, updated.aspectRatio)
                }
            }
            syncPanelsToRenderer()
        }
    }

    private fun handlePanelChromeSlot(panelId: String, slotIndex: Int) {
        sceneGraph.focusPanel(panelId)
        liveHostManager.focusedPanelId = panelId
        val panel = sceneGraph.getPanel(panelId) ?: return
        when (slotIndex) {
            0 -> {
                webControllers[panelId]?.goBack() ?: mediaControllers[panelId]?.seekRelativeMs(-10_000L)
            }
            1 -> {
                val media = mediaControllers[panelId]
                if (media != null) {
                    media.togglePlayPause()
                } else {
                    sceneGraph.updatePanelState(panelId, isPlaying = !panel.isPlaying)
                }
                syncPanelsToRenderer()
            }
            2 -> {
                webControllers[panelId]?.goForward() ?: mediaControllers[panelId]?.seekRelativeMs(10_000L)
            }
            3 -> {
                if (panel.contentType == PanelContentType.WEB) {
                    webControllers[panelId]?.openInExternalBrowser()
                } else {
                    mediaControllers[panelId]?.toggleMute()
                }
            }
            4 -> {
                val isWide = panel.widthDeg >= 60f
                val targetW = if (isWide) 40f else 76f
                val targetAspect = if (isWide) 0.88f else 16f / 9f
                sceneGraph.resizePanelWithAspect(panelId, targetW, targetAspect)
                liveHostManager.updatePanelAspectIfNeeded(panelId, targetAspect)
                syncPanelsToRenderer()
            }
            5 -> closePanel(panelId)
        }
    }

    private fun handleWebSpecialAction(panelId: String, action: String) {
        runOnUiThread {
            when (action) {
                "gallery" -> spawnOrFocusGalleryPanel()
                "cinema" -> {
                    sceneGraph.focusPanel(panelId)
                    sceneGraph.resizePanelWithAspect(panelId, 76f, 16f / 9f)
                    liveHostManager.focusedPanelId = panelId
                    liveHostManager.updatePanelAspectIfNeeded(panelId, 16f / 9f)
                    syncPanelsToRenderer()
                }
                "media_prev" -> {
                    mediaControllers[panelId]?.seekRelativeMs(-10_000L)
                        ?: webControllers[panelId]?.goBack()
                }
                "media_play" -> {
                    val media = mediaControllers[panelId]
                    if (media != null) {
                        media.togglePlayPause()
                    } else {
                        sceneGraph.getPanel(panelId)?.let { p ->
                            sceneGraph.updatePanelState(panelId, isPlaying = !p.isPlaying)
                        }
                        syncPanelsToRenderer()
                    }
                }
                "media_next" -> {
                    mediaControllers[panelId]?.seekRelativeMs(10_000L)
                        ?: webControllers[panelId]?.goForward()
                }
                "media_mute" -> {
                    mediaControllers[panelId]?.toggleMute()
                }
            }
        }
    }

    private fun recenterHeadAndTouchLook() {
        headPoseSensor.recenterZero()
        glView.spatialRenderer.touchLook.reset()
    }

    private fun handleDebugLaunchIntent(launchIntent: Intent?) {
        if (!BuildConfig.DEBUG || launchIntent == null) return
        when (launchIntent.getStringExtra("debug_orientation")) {
            "portrait" -> requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            "landscape" -> requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        val action = launchIntent.getStringExtra("debug_open") ?: return
        uiHandler.post {
            when (action) {
                "multitask" -> {
                    recenterHeadAndTouchLook()
                    setupQuestMultitaskShowcase()
                }
                "curved_cinema" -> {
                    recenterHeadAndTouchLook()
                    setupCurvedCinemaShowcase()
                }
                "env_beach" -> {
                    recenterHeadAndTouchLook()
                    selectEnvironment(EnvironmentScene.BEACH)
                    setupQuestMultitaskShowcase()
                }
                "env_starry_night" -> {
                    recenterHeadAndTouchLook()
                    selectEnvironment(EnvironmentScene.STARRY_NIGHT)
                    setupQuestMultitaskShowcase()
                }
                "env_luxury_lounge" -> {
                    recenterHeadAndTouchLook()
                    selectEnvironment(EnvironmentScene.LUXURY_LOUNGE)
                    setupQuestMultitaskShowcase()
                }
                "env_dark_cinema" -> {
                    recenterHeadAndTouchLook()
                    selectEnvironment(EnvironmentScene.DARK_CINEMA)
                    setupCurvedCinemaShowcase()
                }
                "env_lake" -> {
                    recenterHeadAndTouchLook()
                    selectEnvironment(EnvironmentScene.LAKE)
                    setupQuestMultitaskShowcase()
                }
                "env_campfire" -> {
                    recenterHeadAndTouchLook()
                    selectEnvironment(EnvironmentScene.NIGHT_FOREST_CAMPFIRE)
                    setupQuestMultitaskShowcase()
                }
                "env_desert" -> {
                    recenterHeadAndTouchLook()
                    selectEnvironment(EnvironmentScene.DESERT)
                    setupQuestMultitaskShowcase()
                }
                "env_snow" -> {
                    recenterHeadAndTouchLook()
                    selectEnvironment(EnvironmentScene.SNOW)
                    setupQuestMultitaskShowcase()
                }
                "env_day_forest" -> {
                    recenterHeadAndTouchLook()
                    selectEnvironment(EnvironmentScene.DAY_FOREST)
                    setupQuestMultitaskShowcase()
                }
                "hands_on" -> {
                    recenterHeadAndTouchLook()
                    setupQuestMultitaskShowcase()
                    setHandTrackingEnabled(true)
                }
                "launcher" -> openLauncher(showEnvironments = false)
                "environments" -> openLauncher(showEnvironments = true)
                "touch_debug" -> {
                    setupQuestMultitaskShowcase()
                    openMoreMenu()
                }
                "web_panel" -> {
                    closeAllOverlays()
                    spawnLiveWebWindow(
                        id = "yt",
                        title = "متصفح الويب",
                        url = "https://roomscreens.local/browser",
                        rawHtml = SpatialPagesHtml.browserHomeHtml(),
                        widthDeg = 52f,
                        aspectRatio = 16f / 10f,
                        openInlineOverlay = true,
                    )
                    webUrlInput.setText("https://duckduckgo.com")
                }
                "game_cubes" -> {
                    closeAllOverlays()
                    openOwnGamePanel("game-cubes", "مكعبات", PanelContentType.GAME_CUBES, inWorld3D = false)
                }
                "game_backrooms" -> {
                    closeAllOverlays()
                    openOwnGamePanel("game-backrooms", "الغرف الخلفية", PanelContentType.GAME_BACKROOMS, inWorld3D = true)
                }
                "game_island" -> {
                    closeAllOverlays()
                    openOwnGamePanel("game-island", "الجزيرة", PanelContentType.GAME_ISLAND, inWorld3D = true)
                }
                "capability" -> uiHandler.postDelayed({ openCapabilityReport() }, 1800L)
                "controls_guide" -> {
                    setupQuestMultitaskShowcase()
                    openControlsGuide()
                }
                "debug_on" -> setDebugOverlaysEnabled(true)
                "debug_off" -> setDebugOverlaysEnabled(false)
            }
        }
    }

    private fun setupQuestMultitaskShowcase() {
        closeAllOverlays()
        recenterHeadAndTouchLook()
        focusedPanelContainer.visibility = View.GONE
        glView.spatialRenderer.suppressPanelsForFocusedOverlay = false
        clearExistingShowcasePanels()

        val pose = glView.spatialRenderer.effectiveHeadPose()
        // Left floating 3D Media/Video Hub window
        spawnLiveWebWindow(
            id = "quest-video",
            title = "مقاطع الفيديو",
            url = "https://roomscreens.local/video",
            rawHtml = SpatialPagesHtml.videoHubHtml(),
            widthDeg = 32f,
            aspectRatio = 0.85f,
            azimuthOffset = -35f,
            elevationDeg = pose.pitchDeg,
            openInlineOverlay = false,
        )
        // Center floating 3D Dark-Glass Browser window
        spawnLiveWebWindow(
            id = "quest-browser",
            title = "متصفح الويب",
            url = "https://roomscreens.local/browser",
            rawHtml = SpatialPagesHtml.browserHomeHtml(),
            widthDeg = 34f,
            aspectRatio = 0.90f,
            azimuthOffset = 0f,
            elevationDeg = pose.pitchDeg,
            openInlineOverlay = false,
        )
        // Right floating 3D Live Cubes Game window
        openOwnGamePanel(
            id = "game-cubes",
            title = "مكعبات",
            type = PanelContentType.GAME_CUBES,
            inWorld3D = true,
            azimuthOffset = 35f,
            widthDeg = 32f,
            aspectRatio = 0.90f,
        )
        sceneGraph.focusPanel("quest-browser")
        liveHostManager.focusedPanelId = "quest-browser"
        syncPanelsToRenderer()
    }

    private fun setupCurvedCinemaShowcase() {
        closeAllOverlays()
        recenterHeadAndTouchLook()
        focusedPanelContainer.visibility = View.GONE
        glView.spatialRenderer.suppressPanelsForFocusedOverlay = false
        clearExistingShowcasePanels()

        spawnLiveWebWindow(
            id = "quest-cinema",
            title = "عرض سينمائي منحنٍ",
            url = "https://roomscreens.local/cinema",
            rawHtml = SpatialPagesHtml.curvedCinemaHtml(),
            widthDeg = 76f,
            aspectRatio = 16f / 9f,
            azimuthOffset = 0f,
            elevationDeg = glView.spatialRenderer.effectiveHeadPose().pitchDeg,
            openInlineOverlay = false,
        )
        syncPanelsToRenderer()
    }

    private fun clearExistingShowcasePanels() {
        sceneGraph.listPanels().forEach { p ->
            liveHostManager.detachPanel(p.id)
            webControllers.remove(p.id)?.destroy()
            mediaControllers.remove(p.id)?.release()
            sceneGraph.removePanel(p.id)
            glView.spatialRenderer.removePanelTexture(p.id)
        }
    }

    private fun isDebugOverlayActive(): Boolean =
        DebugOverlayPolicy.shouldShowDebugOverlays(BuildConfig.DEBUG, debugOverlaysEnabled)

    private fun setDebugOverlaysEnabled(enabled: Boolean) {
        if (!BuildConfig.DEBUG) return
        debugOverlaysEnabled = enabled
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_DEBUG_OVERLAYS, enabled).apply()
        if (!enabled) debugAngleText.visibility = View.GONE
        syncPanelsToRenderer()
    }

    override fun onResume() {
        super.onResume()
        glView.onResume()
        liveHostManager.start()
        headPoseSensor.displayRotation = currentDisplayRotation()
        hasRotationSensor = headPoseSensor.start { pose ->
            glView.spatialRenderer.sensorHeadPose = pose
            if (!initialPoseCentered) {
                initialPoseCentered = true
                runOnUiThread {
                    headPoseSensor.recenterZero()
                    sceneGraph.recenter(glView.spatialRenderer.effectiveHeadPose())
                    syncPanelsToRenderer()
                }
            }
        }
        if (!hasRotationSensor) {
            showStatusNotice(getString(R.string.no_rotation_sensor_banner))
        }
        if (currentEnvironment.usesCamera && hasCameraPermission()) {
            startCameraIfReady()
        }
        uiHandler.post(gazeLoop)
    }

    override fun onPause() {
        uiHandler.removeCallbacks(gazeLoop)
        liveHostManager.stop()
        persistPanels()
        headPoseSensor.stop()
        cameraSource.stop()
        handTracker.stop()
        ambientAudio.stop()
        glView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        environmentLoadJob?.cancel()
        liveHostManager.clearAll()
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
                if (launcherOverlay.visibility == View.VISIBLE) {
                    closeLauncher(restoreFocusedPanel = true)
                } else {
                    openLauncher(showEnvironments = false)
                }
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
                } else if (launcherOverlay.visibility != View.VISIBLE) {
                    sceneGraph.focusedPanelId?.let { activatePanel(it) }
                }
            }
            GamepadAction.BACK -> {
                if (moreMenuOverlay.visibility == View.VISIBLE) {
                    closeMoreMenu()
                } else if (launcherOverlay.visibility == View.VISIBLE) {
                    closeLauncher(restoreFocusedPanel = true)
                } else if (controlsGuideOverlay.visibility == View.VISIBLE) {
                    closeControlsGuide()
                } else if (focusedPanelContainer.visibility == View.VISIBLE) {
                    animateGlassHide(focusedPanelContainer)
                    activeOverlayPanelId = null
                    glView.spatialRenderer.suppressPanelsForFocusedOverlay = false
                    updateBottomDockVisibility(forceShow = true)
                }
            }
            GamepadAction.DPAD_LEFT -> if (activeOverlayPanelId == "game-backrooms") backroomsGame.move(-1, 0) else glView.spatialRenderer.touchLook.onDrag(40f, 0f)
            GamepadAction.DPAD_RIGHT -> if (activeOverlayPanelId == "game-backrooms") backroomsGame.move(1, 0) else glView.spatialRenderer.touchLook.onDrag(-40f, 0f)
            GamepadAction.DPAD_UP -> if (activeOverlayPanelId == "game-backrooms") backroomsGame.move(0, -1) else glView.spatialRenderer.touchLook.onDrag(0f, 30f)
            GamepadAction.DPAD_DOWN -> if (activeOverlayPanelId == "game-backrooms") backroomsGame.move(0, 1) else glView.spatialRenderer.touchLook.onDrag(0f, -30f)
        }
    }

    private fun bindViews() {
        liveContentHost = findViewById(R.id.liveContentHost)
        cameraDirectSurfaceView = findViewById(R.id.cameraDirectSurfaceView)
        glView = findViewById(R.id.spatialGlView)
        handSkeletonOverlay = findViewById(R.id.handSkeletonOverlay)
        topStatusPill = findViewById(R.id.topStatusPill)
        statusText = findViewById(R.id.statusText)
        cameraActionButton = findViewById(R.id.cameraActionButton)
        launcherButton = findViewById(R.id.launcherButton)
        environmentsButton = findViewById(R.id.environmentsButton)
        handsButton = findViewById(R.id.handsButton)
        recenterButton = findViewById(R.id.recenterButton)
        moreButton = findViewById(R.id.moreButton)
        bottomQuestDockContainer = findViewById(R.id.bottomQuestDockContainer)
        dockVideoBtn = findViewById(R.id.dockVideoBtn)
        dockBrowserBtn = findViewById(R.id.dockBrowserBtn)
        dockPhotosBtn = findViewById(R.id.dockPhotosBtn)
        dockCubesBtn = findViewById(R.id.dockCubesBtn)
        dockVideoDot = findViewById(R.id.dockVideoDot)
        dockBrowserDot = findViewById(R.id.dockBrowserDot)
        dockPhotosDot = findViewById(R.id.dockPhotosDot)
        dockCubesDot = findViewById(R.id.dockCubesDot)
        moreMenuOverlay = findViewById(R.id.moreMenuOverlay)
        moreMenuCloseBtn = findViewById(R.id.moreMenuCloseBtn)
        moreVrButton = findViewById(R.id.moreVrButton)
        moreControlsGuideButton = findViewById(R.id.moreControlsGuideButton)
        moreCapabilityButton = findViewById(R.id.moreCapabilityButton)
        moreWizardButton = findViewById(R.id.moreWizardButton)
        touchDebugSection = findViewById(R.id.touchDebugSection)
        debugMultitaskBtn = findViewById(R.id.debugMultitaskBtn)
        debugCinemaBtn = findViewById(R.id.debugCinemaBtn)
        debugGamesBtn = findViewById(R.id.debugGamesBtn)
        debugStereoBtn = findViewById(R.id.debugStereoBtn)
        debugReadoutBtn = findViewById(R.id.debugReadoutBtn)
        debugReadoutLabel = findViewById(R.id.debugReadoutLabel)
        debugGuideBtn = findViewById(R.id.debugGuideBtn)
        controlsGuideOverlay = findViewById(R.id.controlsGuideOverlay)
        controlsGuideDismissBtn = findViewById(R.id.controlsGuideDismissBtn)
        monoscopicChip = findViewById(R.id.monoscopicChip)

        touchDebugSection.visibility = if (BuildConfig.DEBUG) View.VISIBLE else View.GONE

        styleDockBadge(dockVideoBtn, dockVideoDot, Color.rgb(255, 75, 75), Color.rgb(198, 40, 40))
        styleDockBadge(dockBrowserBtn, dockBrowserDot, Color.rgb(66, 165, 245), Color.rgb(21, 101, 192))
        styleDockBadge(dockPhotosBtn, dockPhotosDot, Color.rgb(255, 107, 107), Color.rgb(156, 39, 176))
        styleDockBadge(dockCubesBtn, dockCubesDot, Color.rgb(38, 198, 218), Color.rgb(0, 137, 123))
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

    private fun styleDockBadge(btn: ImageButton, dot: View, startColor: Int, endColor: Int) {
        btn.background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            intArrayOf(startColor, endColor),
        ).apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setStroke(dp(1), Color.argb(105, 255, 255, 255))
        }
        dot.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(Color.WHITE)
        }
    }

    private fun updateDockIndicators() {
        val ids = sceneGraph.listPanels().map { it.id }.toSet()
        dockVideoDot.visibility = if (ids.any { it == "quest-video" || it == "yt" }) View.VISIBLE else View.INVISIBLE
        dockBrowserDot.visibility = if (ids.any { it == "quest-browser" || it.startsWith("web-") }) View.VISIBLE else View.INVISIBLE
        dockPhotosDot.visibility = if (ids.any { it == "ig" || it == "gallery-panel" }) View.VISIBLE else View.INVISIBLE
        dockCubesDot.visibility = if (ids.contains("game-cubes")) View.VISIBLE else View.INVISIBLE
    }

    private fun updateBottomDockVisibility(forceShow: Boolean = false) {
        if (forceShow) {
            bottomQuestDockContainer.visibility = View.VISIBLE
            return
        }
        val anyOverlayOpen = launcherOverlay.visibility == View.VISIBLE ||
            controlsGuideOverlay.visibility == View.VISIBLE ||
            moreMenuOverlay.visibility == View.VISIBLE ||
            focusedPanelContainer.visibility == View.VISIBLE
        bottomQuestDockContainer.visibility = if (anyOverlayOpen) View.GONE else View.VISIBLE
    }

    private fun hideViewImmediately(view: View) {
        view.animate().cancel()
        view.visibility = View.GONE
        view.alpha = 1f
        view.scaleX = 1f
        view.scaleY = 1f
    }

    private fun closeAllOverlays() {
        hideViewImmediately(launcherOverlay)
        hideViewImmediately(controlsGuideOverlay)
        hideViewImmediately(moreMenuOverlay)
        launcherOverlay.setHoveredItemId(null)
        glView.spatialRenderer.suppressPanelsForLauncher = false
        updateBottomDockVisibility()
    }

    private fun updateDebugReadoutLabel() {
        if (!BuildConfig.DEBUG) return
        val state = if (debugOverlaysEnabled) "مفعّلة" else "متوقفة"
        debugReadoutLabel.text = "${getString(R.string.debug_toggle_readout)} ($state)"
    }

    private fun openMoreMenu() {
        hideViewImmediately(launcherOverlay)
        hideViewImmediately(controlsGuideOverlay)
        topStatusPill.visibility = View.GONE
        glView.spatialRenderer.suppressPanelsForLauncher = false
        updateDebugReadoutLabel()
        bottomQuestDockContainer.visibility = View.GONE
        animateGlassShow(moreMenuOverlay)
    }

    private fun closeMoreMenu() {
        animateGlassHide(moreMenuOverlay) {
            updateBottomDockVisibility()
        }
    }

    private fun openControlsGuide() {
        hideViewImmediately(launcherOverlay)
        hideViewImmediately(moreMenuOverlay)
        topStatusPill.visibility = View.GONE
        glView.spatialRenderer.suppressPanelsForLauncher = false
        bottomQuestDockContainer.visibility = View.GONE
        animateGlassShow(controlsGuideOverlay)
    }

    private fun closeControlsGuide() {
        animateGlassHide(controlsGuideOverlay) {
            updateBottomDockVisibility()
        }
    }

    private fun openLauncher(showEnvironments: Boolean) {
        hideViewImmediately(controlsGuideOverlay)
        hideViewImmediately(moreMenuOverlay)
        topStatusPill.visibility = View.GONE
        glView.spatialRenderer.suppressPanelsForLauncher = true
        glView.spatialRenderer.suppressPanelsForFocusedOverlay = false
        hideViewImmediately(focusedPanelContainer)
        bottomQuestDockContainer.visibility = View.GONE
        onScreenKeyboard.visibility = View.GONE
        edgeMarkersText.visibility = View.GONE
        launcherOverlay.activeEnvironment = currentEnvironment
        launcherOverlay.showEnvironmentsInline(showEnvironments)
        animateGlassShow(launcherOverlay)
    }

    private fun closeLauncher(restoreFocusedPanel: Boolean = true) {
        launcherOverlay.setHoveredItemId(null)
        glView.spatialRenderer.suppressPanelsForLauncher = false
        val restore = restoreFocusedPanel && activeOverlayPanelId != null
        glView.spatialRenderer.suppressPanelsForFocusedOverlay = restore
        animateGlassHide(launcherOverlay) {
            if (restore) {
                bottomQuestDockContainer.visibility = View.GONE
                animateGlassShow(focusedPanelContainer)
            } else {
                updateBottomDockVisibility()
            }
        }
    }

    private fun openCapabilityReport() {
        val lat = cameraSource.latencyStats()
        val latSummary = if (lat != null) {
            "الوسيط ${"%.1f".format(lat.p50Ms)} مللي ثانية (٩٥٪: ${"%.1f".format(lat.p95Ms)} مللي ثانية، ${lat.sampleCount} عينة)"
        } else {
            "unmeasured"
        }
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
            putExtra("camera_latency_summary", latSummary)
        }
        startActivity(intent)
    }

    private fun showThreeGamesPickerDialog() {
        val labels = arrayOf("الغرف الخلفية", "مكعبات", "الجزيرة")
        AlertDialog.Builder(this)
            .setTitle(R.string.debug_preset_games)
            .setItems(labels) { _, which ->
                when (which) {
                    0 -> openOwnGamePanel("game-backrooms", "الغرف الخلفية", PanelContentType.GAME_BACKROOMS, inWorld3D = true, widthDeg = 46f, aspectRatio = 1.25f)
                    1 -> openOwnGamePanel("game-cubes", "مكعبات", PanelContentType.GAME_CUBES, inWorld3D = true, widthDeg = 42f, aspectRatio = 0.90f)
                    2 -> openOwnGamePanel("game-island", "الجزيرة", PanelContentType.GAME_ISLAND, inWorld3D = true, widthDeg = 46f, aspectRatio = 1.25f)
                }
            }
            .show()
    }

    private fun updateHandsButtonVisual() {
        val active = handTrackingRequested && handTracker.isEnabled()
        handsButton.setBackgroundResource(if (active) R.drawable.bg_circle_active else R.drawable.bg_icon_slot_ripple)
        handsButton.setColorFilter(if (active) Color.rgb(24, 24, 28) else Color.WHITE)
    }

    private fun wireHudAndLauncher() {
        launcherButton.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            if (launcherOverlay.visibility == View.VISIBLE) {
                closeLauncher(restoreFocusedPanel = true)
            } else {
                openLauncher(showEnvironments = false)
            }
        }
        environmentsButton.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            openLauncher(showEnvironments = true)
        }
        // Single tap toggles hand tracking ON/OFF directly; long press opens advanced settings
        handsButton.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            setHandTrackingEnabled(!handTrackingRequested)
        }
        handsButton.setOnLongClickListener {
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
            true
        }
        recenterButton.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            headPoseSensor.recenterZero()
            glView.spatialRenderer.touchLook.reset()
            sceneGraph.recenter(glView.spatialRenderer.effectiveHeadPose())
            syncPanelsToRenderer()
        }
        recenterButton.setOnLongClickListener {
            if (BuildConfig.DEBUG) {
                inputArbitrator.reportTouch(System.currentTimeMillis())
                openMoreMenu()
                true
            } else {
                false
            }
        }
        moreButton.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            if (moreMenuOverlay.visibility == View.VISIBLE) {
                closeMoreMenu()
            } else {
                openMoreMenu()
            }
        }
        moreMenuOverlay.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            closeMoreMenu()
        }
        moreMenuCloseBtn.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            closeMoreMenu()
        }
        moreVrButton.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            closeMoreMenu()
            showStereoAndComfortMenu()
        }
        moreControlsGuideButton.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            openControlsGuide()
        }
        moreCapabilityButton.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            closeMoreMenu()
            openCapabilityReport()
        }
        moreWizardButton.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            closeMoreMenu()
            viewerWizardLauncher.launch(Intent(this, ViewerSetupWizardActivity::class.java))
        }
        debugMultitaskBtn.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            setupQuestMultitaskShowcase()
        }
        debugCinemaBtn.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            setupCurvedCinemaShowcase()
        }
        debugGamesBtn.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            closeMoreMenu()
            showThreeGamesPickerDialog()
        }
        debugStereoBtn.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            closeMoreMenu()
            setStereoMode(!glView.spatialRenderer.stereoEnabled)
        }
        debugReadoutBtn.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            setDebugOverlaysEnabled(!debugOverlaysEnabled)
            updateDebugReadoutLabel()
        }
        debugGuideBtn.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            openControlsGuide()
        }
        controlsGuideDismissBtn.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            closeControlsGuide()
        }
        controlsGuideOverlay.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            closeControlsGuide()
        }
        dockVideoBtn.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            closeAllOverlays()
            val existing = sceneGraph.getPanel("quest-video") ?: sceneGraph.getPanel("yt")
            if (existing != null) {
                val pose = glView.spatialRenderer.effectiveHeadPose()
                sceneGraph.movePanel(existing.id, pose.yawDeg, pose.pitchDeg)
                sceneGraph.focusPanel(existing.id)
                liveHostManager.focusedPanelId = existing.id
                syncPanelsToRenderer()
            } else {
                spawnLiveWebWindow(
                    id = "quest-video",
                    title = getString(R.string.dock_video),
                    url = "https://roomscreens.local/video",
                    rawHtml = SpatialPagesHtml.videoHubHtml(),
                    widthDeg = 38f,
                    aspectRatio = 0.85f,
                )
            }
        }
        dockBrowserBtn.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            closeAllOverlays()
            val existing = sceneGraph.getPanel("quest-browser")
            if (existing != null) {
                val pose = glView.spatialRenderer.effectiveHeadPose()
                sceneGraph.movePanel(existing.id, pose.yawDeg, pose.pitchDeg)
                sceneGraph.focusPanel(existing.id)
                liveHostManager.focusedPanelId = existing.id
                syncPanelsToRenderer()
            } else {
                spawnLiveWebWindow(
                    id = "quest-browser",
                    title = getString(R.string.dock_browser),
                    url = "https://roomscreens.local/browser",
                    rawHtml = SpatialPagesHtml.browserHomeHtml(),
                    widthDeg = 40f,
                    aspectRatio = 0.90f,
                )
            }
        }
        dockPhotosBtn.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            closeAllOverlays()
            val existing = sceneGraph.getPanel("ig")
            if (existing != null) {
                val pose = glView.spatialRenderer.effectiveHeadPose()
                sceneGraph.movePanel(existing.id, pose.yawDeg, pose.pitchDeg)
                sceneGraph.focusPanel(existing.id)
                liveHostManager.focusedPanelId = existing.id
                syncPanelsToRenderer()
            } else {
                spawnLiveWebWindow("ig", getString(R.string.dock_photos), "https://www.instagram.com", widthDeg = 38f, aspectRatio = 0.85f)
            }
        }
        dockCubesBtn.setOnClickListener {
            inputArbitrator.reportTouch(System.currentTimeMillis())
            closeAllOverlays()
            val existing = sceneGraph.getPanel("game-cubes")
            if (existing != null) {
                val pose = glView.spatialRenderer.effectiveHeadPose()
                sceneGraph.movePanel(existing.id, pose.yawDeg, pose.pitchDeg)
                sceneGraph.focusPanel(existing.id)
                liveHostManager.focusedPanelId = existing.id
                syncPanelsToRenderer()
            } else {
                openOwnGamePanel("game-cubes", getString(R.string.dock_cubes), PanelContentType.GAME_CUBES, inWorld3D = true, widthDeg = 38f, aspectRatio = 0.90f)
            }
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
            closeLauncher(restoreFocusedPanel = false)
        }
        launcherOverlay.onEnvironmentSelected = { scene ->
            closeLauncher(restoreFocusedPanel = false)
            selectEnvironment(scene)
        }
        launcherOverlay.onOpenEnvironments = {
            closeLauncher(restoreFocusedPanel = false)
            showEnvironmentPicker()
        }
        launcherOverlay.onExitLauncher = {
            closeLauncher(restoreFocusedPanel = true)
        }
        launcherOverlay.onItemSelected = { item ->
            closeLauncher(restoreFocusedPanel = false)
            handleLauncherItem(item)
        }
    }

    private fun handleLauncherItem(item: LauncherItem) {
        when (item.id) {
            "youtube" -> spawnLiveWebWindow("yt", "مقاطع الفيديو", "https://m.youtube.com", widthDeg = 46f, aspectRatio = 0.85f)
            "instagram" -> spawnLiveWebWindow("ig", "الصور", "https://www.instagram.com", widthDeg = 40f, aspectRatio = 0.85f)
            "tiktok" -> spawnLiveWebWindow("tt", "المقاطع القصيرة", "https://www.tiktok.com", widthDeg = 40f, aspectRatio = 0.85f)
            "browser" -> spawnLiveWebWindow(
                "web-${panelSeq++}",
                "متصفح الويب",
                "https://roomscreens.local/browser",
                widthDeg = 44f,
                aspectRatio = 0.90f,
                rawHtml = SpatialPagesHtml.browserHomeHtml(),
            )
            "open_url" -> spawnLiveWebWindow("url-${panelSeq++}", "صفحة ويب", "https://duckduckgo.com", widthDeg = 52f, aspectRatio = 16f / 10f, openInlineOverlay = true, showKeyboard = true)
            "roblox_web" -> spawnLiveWebWindow("roblox", "بوابة الألعاب ١", "https://www.roblox.com", widthDeg = 50f, aspectRatio = 16f / 10f)
            "crazygames_web" -> spawnLiveWebWindow("crazygames", "بوابة الألعاب ٢", "https://www.crazygames.com", widthDeg = 50f, aspectRatio = 16f / 10f)
            "gallery" -> spawnOrFocusGalleryPanel()
            "game_backrooms" -> openOwnGamePanel("game-backrooms", "الغرف الخلفية", PanelContentType.GAME_BACKROOMS, inWorld3D = true)
            "game_cubes" -> openOwnGamePanel("game-cubes", "مكعبات", PanelContentType.GAME_CUBES, inWorld3D = true)
            "game_island" -> openOwnGamePanel("game-island", "الجزيرة", PanelContentType.GAME_ISLAND, inWorld3D = true)
            "mirror_screen" -> requestMirrorPanel()
            "remote_pc" -> showRemotePcPairingDialog()
            else -> showExternalAppsDialog()
        }
    }

    private fun spawnLiveWebWindow(
        id: String,
        title: String,
        url: String,
        widthDeg: Float = 44f,
        aspectRatio: Float = 0.90f,
        azimuthOffset: Float? = null,
        elevationDeg: Float? = null,
        openInlineOverlay: Boolean = false,
        showKeyboard: Boolean = false,
        rawHtml: String? = null,
    ) {
        val added = tryAddPanel(id, title, PanelContentType.WEB, url, widthDeg, aspectRatio = aspectRatio) ?: return
        if (azimuthOffset != null) {
            val curPose = glView.spatialRenderer.effectiveHeadPose()
            sceneGraph.movePanel(added.id, curPose.yawDeg + azimuthOffset, elevationDeg ?: curPose.pitchDeg)
        }
        val controller = webControllers.getOrPut(added.id) {
            WebPanelController(
                context = this,
                versionName = BuildConfig.VERSION_NAME,
                onStatusChanged = { status ->
                    runOnUiThread {
                        if (activeOverlayPanelId == added.id) {
                            webUrlInput.setText(status.currentUrl)
                            if (status.errorMessage != null) {
                                panelNoticeBar.visibility = View.VISIBLE
                                panelNoticeText.text = "هذه اللوحة تعرض صفحة عبر المتصفح المدمج وقد لا تدعم هذا الموقع."
                            } else {
                                panelNoticeBar.visibility = View.GONE
                            }
                        }
                    }
                },
                onSpecialAction = { action -> handleWebSpecialAction(added.id, action) },
            ).also { c ->
                if (rawHtml != null) c.loadHtml(rawHtml, url) else c.loadUrl(url)
            }
        }

        if (openInlineOverlay) {
            openFocusedOverlay(added.id)
            attachToPanelSlot(controller.webView)
            panelBottomBar.visibility = View.VISIBLE
            webUrlInput.setText(url)
            onScreenKeyboard.visibility = if (showKeyboard) View.VISIBLE else View.GONE
        } else {
            focusedPanelContainer.visibility = View.GONE
            glView.spatialRenderer.suppressPanelsForFocusedOverlay = false
            liveHostManager.focusedPanelId = added.id
            liveHostManager.attachPanelView(added.id, controller.webView, aspectRatio)
        }
        syncPanelsToRenderer()
    }

    private fun createSpatialPanelContext(): Context {
        val config = android.content.res.Configuration(resources.configuration)
        config.densityDpi = 240
        return android.view.ContextThemeWrapper(createConfigurationContext(config), theme)
    }

    private fun openOwnGamePanel(
        id: String,
        title: String,
        type: PanelContentType,
        inWorld3D: Boolean = true,
        azimuthOffset: Float? = null,
        widthDeg: Float = 44f,
        aspectRatio: Float = 1.25f,
    ) {
        val added = tryAddPanel(id, title, type, "", widthDeg, aspectRatio = aspectRatio) ?: return
        if (azimuthOffset != null) {
            val curPose = glView.spatialRenderer.effectiveHeadPose()
            sceneGraph.movePanel(added.id, curPose.yawDeg + azimuthOffset, curPose.pitchDeg)
        }
        val viewCtx = if (inWorld3D) createSpatialPanelContext() else this
        val gameView = when (type) {
            PanelContentType.GAME_BACKROOMS -> OwnGamePanelFactory.createBackroomsView(viewCtx, backroomsGame)
            PanelContentType.GAME_CUBES -> OwnGamePanelFactory.createCubesView(viewCtx, cubesGame) { unlocked ->
                getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putInt("cubes_unlocked", unlocked).apply()
            }
            PanelContentType.GAME_ISLAND -> OwnGamePanelFactory.createIslandView(viewCtx, islandGame)
            else -> View(viewCtx)
        }
        if (inWorld3D) {
            focusedPanelContainer.visibility = View.GONE
            glView.spatialRenderer.suppressPanelsForFocusedOverlay = false
            liveHostManager.focusedPanelId = added.id
            liveHostManager.attachPanelView(added.id, gameView, aspectRatio = aspectRatio)
        } else {
            openFocusedOverlay(added.id)
            panelBottomBar.visibility = View.GONE
            attachToPanelSlot(gameView)
        }
        syncPanelsToRenderer()
    }

    private fun requestMirrorPanel() {
        val added = tryAddPanel("mirror-panel", "مرآة الشاشة", PanelContentType.MIRROR, "", 56f, isSharedScreen = true) ?: return
        syncPanelsToRenderer()
        openFocusedOverlay(added.id)
        panelBottomBar.visibility = View.GONE
        val ctrl = mirrorController ?: MirrorSessionController(
            context = this,
            onFrame = { bmp ->
                runOnUiThread {
                    mirrorImageView?.setImageBitmap(bmp)
                    glView.spatialRenderer.updatePanelBitmap("mirror-panel", bmp)
                }
            },
            onStopped = {
                runOnUiThread {
                    showStatusNotice("انتهت جلسة مشاركة الشاشة.")
                    if (activeOverlayPanelId == "mirror-panel") {
                        focusedPanelContainer.visibility = View.GONE
                        activeOverlayPanelId = null
                        glView.spatialRenderer.suppressPanelsForFocusedOverlay = false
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
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val note = TextView(this).apply {
            text = if (MirrorTapAccessibilityService.tapThroughEnabled) {
                "شاشة مشتركة • النقر الاختياري لشاشة البث مفعّل"
            } else {
                "شاشة مشتركة • عرض للمشاهدة فقط، والنقر الاختياري متوقف"
            }
            setTextColor(0xFFFFE082.toInt())
            textSize = 14f
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        wrapper.addView(note)
        wrapper.addView(img, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        attachToPanelSlot(wrapper)
        mirrorController?.startForegroundAndProjection(resultCode, data)
    }

    private fun showRemotePcPairingDialog() {
        val input = EditText(this).apply {
            hint = "أدخل رمز الإقران أو العنوان:المنفذ:الرمز"
            textSize = 14f
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.remote_pc_title)
            .setMessage("شغّل برنامج المضيف على حاسوبك ضمن الشبكة المحلية نفسها، ثم أدخل بيانات رمز الاستجابة أو العنوان.")
            .setView(input)
            .setPositiveButton("اتصال") { _, _ ->
                val info = RemotePcPairingInfo.parseQrOrManual(input.text.toString())
                if (info == null) {
                    Toast.makeText(this, "بيانات الإقران غير صالحة.", Toast.LENGTH_SHORT).show()
                } else {
                    connectRemotePc(info)
                }
            }
            .setNeutralButton(R.string.external_apps_button) { _, _ ->
                showExternalAppsDialog()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun connectRemotePc(info: RemotePcPairingInfo) {
        val added = tryAddPanel("remote-pc", "شاشة الحاسوب", PanelContentType.REMOTE_PC, info.streamUrl(), 72f, isSharedScreen = true) ?: return
        syncPanelsToRenderer()
        openFocusedOverlay(added.id)
        panelBottomBar.visibility = View.GONE
        val img = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        remotePcImageView = img
        val statusLbl = TextView(this).apply {
            text = "شاشة مشتركة • جارٍ الاتصال بالمضيف ${info.host}:${info.port}"
            setTextColor(0xFF90CAF9.toInt())
            textSize = 14f
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        box.addView(statusLbl)
        box.addView(img, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        attachToPanelSlot(box)

        val client = remotePcClient ?: RemotePcClient(
            scope = lifecycleScope,
            onFrame = { bmp ->
                runOnUiThread {
                    remotePcImageView?.setImageBitmap(bmp)
                    glView.spatialRenderer.updatePanelBitmap("remote-pc", bmp)
                }
            },
            onState = { st ->
                runOnUiThread {
                    when (st) {
                        is RemotePcState.Connected -> statusLbl.text = "شاشة مشتركة • متصل بالمضيف ${st.host} (أول إطار خلال ${st.firstFrameMs} مللي ثانية)"
                        is RemotePcState.Unreachable -> {
                            statusLbl.text = "تعذّر الوصول إلى المضيف ${st.host}. تحقّق من عنوان الشبكة المحلية."
                            panelNoticeBar.visibility = View.VISIBLE
                            panelNoticeText.text = "تعذّر الوصول إلى الحاسوب المضيف على الشبكة المحلية."
                        }
                        is RemotePcState.Connecting -> statusLbl.text = "شاشة مشتركة • جارٍ الاتصال بالمضيف ${st.host}"
                        RemotePcState.Disconnected -> statusLbl.text = "شاشة مشتركة • تم قطع الاتصال"
                    }
                }
            },
        ).also { remotePcClient = it }
        client.connect(info)
    }

    private fun showExternalAppsDialog() {
        val specs = listOf(ExternalAppLauncher.ZALITH_LAUNCHER_2, ExternalAppLauncher.WINLATOR)
        val labels = arrayOf(
            "مشغّل ألعاب خارجي ١ (تشغيل ومشاركة شاشة فقط)",
            "مشغّل برامج خارجي ٢ (تشغيل ومشاركة شاشة فقط)",
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.external_apps_button)
            .setItems(labels) { _, idx ->
                val spec = specs[idx]
                AlertDialog.Builder(this)
                    .setTitle(labels[idx])
                    .setMessage("تطبيق منفصل يثبّته المستخدم؛ يمكن فتحه وعرضه عبر مشاركة الشاشة فقط، ولا يضمن هذا التطبيق الأداء أو التوافق.")
                    .setPositiveButton("فتح التطبيق") { _, _ ->
                        val intent = ExternalAppLauncher.findLaunchIntent(this, spec)
                        if (intent != null) {
                            startActivity(intent)
                        } else {
                            Toast.makeText(this, "التطبيق غير مثبّت على هذا الجهاز.", Toast.LENGTH_LONG).show()
                        }
                    }
                    .setNegativeButton("إلغاء", null)
                    .show()
            }
            .show()
    }

    private fun spawnOrFocusGalleryPanel() {
        val id = "gallery-panel"
        val added = tryAddPanel(id, "معرض الفيديو", PanelContentType.GALLERY, "", 56f) ?: return
        syncPanelsToRenderer()
        val existingMedia = mediaControllers[id]
        if (existingMedia != null && existingMedia.currentState().sourceUri.isNotBlank()) {
            glView.spatialRenderer.requestLiveSurface(id, 1280, 720) { surf ->
                runOnUiThread { existingMedia.attachVideoSurface(surf) }
            }
            focusedPanelContainer.visibility = View.GONE
            glView.spatialRenderer.suppressPanelsForFocusedOverlay = false
        } else {
            openFocusedOverlay(added.id)
            panelBottomBar.visibility = View.GONE
            showGalleryEmptyState()
        }
    }

    private fun showGalleryEmptyState() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        val msg = TextView(this).apply {
            text = getString(R.string.gallery_empty_prompt)
            setTextColor(0xFFD8E6F5.toInt())
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(16))
        }
        val pickBtn = Button(this).apply {
            text = getString(R.string.choose_video_button)
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_frosted_pill)
            setPadding(dp(20), dp(8), dp(20), dp(8))
            setOnClickListener {
                pickVideoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            }
        }
        box.addView(msg)
        box.addView(pickBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)))
        attachToPanelSlot(box)
    }

    private fun openMediaInPanel(panelId: String, uri: Uri) {
        val controller = mediaControllers.getOrPut(panelId) {
            MediaPanelController(this) { state ->
                runOnUiThread {
                    sceneGraph.updatePanelState(panelId, isPlaying = state.isPlaying, sourceUri = state.sourceUri)
                    ambientAudio.setDucking(state.isPlaying)
                    syncPanelsToRenderer()
                    if (activeOverlayPanelId == panelId) {
                        updatePlayPauseIcon(state.isPlaying)
                        toolbarSpeed.text = formatSpeedArabic(state.speed)
                    }
                }
            }
        }
        controller.loadUri(uri)
        focusedPanelContainer.visibility = View.GONE
        activeOverlayPanelId = null
        glView.spatialRenderer.suppressPanelsForFocusedOverlay = false
        glView.spatialRenderer.requestLiveSurface(panelId, 1280, 720) { surf ->
            runOnUiThread { controller.attachVideoSurface(surf) }
        }
    }

    private fun formatSpeedArabic(speed: Float): String = when {
        speed < 1.25f -> "1×"
        speed < 1.75f -> "1.5×"
        else -> "2×"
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
                updatePlayPauseIcon(next)
            }
        }
        toolbarForward.setOnClickListener {
            activeOverlayPanelId?.let { mediaControllers[it]?.seekRelativeMs(10_000L) }
        }
        toolbarSpeed.setOnClickListener {
            activeOverlayPanelId?.let { id ->
                val speed = mediaControllers[id]?.cycleSpeed() ?: 1.0f
                toolbarSpeed.text = formatSpeedArabic(speed)
            }
        }
        toolbarVolume.setOnClickListener {
            activeOverlayPanelId?.let { id ->
                val muted = mediaControllers[id]?.toggleMute() ?: false
                toolbarVolume.setImageResource(if (muted) R.drawable.ic_volume_off else R.drawable.ic_volume_on)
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
                val margin = dp(if (expanded) 8 else 48)
                lp.setMargins(margin, dp(64), margin, dp(16))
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
            (activeOverlayPanelId ?: sceneGraph.focusedPanelId)?.let { webControllers[it]?.loadUrl(url) }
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
        val itemsList = mutableListOf(
            if (stereoOn) "العودة إلى العرض المسطّح المفرد" else "تفعيل العرض المجسّم المزدوج",
            "تثبيت الأفق: ${if (horizonOn) "مفعّل" else "متوقف"}",
            "تشغيل معالج إعداد النظارة",
            "فتح تطبيقات الألعاب الخارجية",
            "إعادة توسيط مجال الرؤية",
        )
        if (BuildConfig.DEBUG) {
            itemsList.add("بيانات التصحيح الرقمية: ${if (debugOverlaysEnabled) "مفعّلة" else "متوقفة"}")
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.comfort_dialog_title)
            .setItems(itemsList.toTypedArray()) { _, which ->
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
                    5 -> if (BuildConfig.DEBUG) setDebugOverlaysEnabled(!debugOverlaysEnabled)
                }
            }
            .show()
    }

    private fun setStereoMode(enabled: Boolean) {
        requestedOrientation = if (enabled) {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        }
        glView.spatialRenderer.stereoEnabled = enabled
        glView.spatialRenderer.viewerProfile = activeViewerProfile
        updateMonoscopicChipVisibility()
        if (!enabled) {
            cameraDirectSurfaceView.visibility = if (currentEnvironment.usesCamera) View.VISIBLE else View.GONE
            if (currentEnvironment.usesCamera && hasCameraPermission()) {
                startCameraIfReady()
            }
            showStatusNotice(getString(R.string.stereo_flat_escape_notice))
        } else {
            glView.spatialRenderer.directCameraSurfaceActive = false
            cameraDirectSurfaceView.visibility = View.GONE
            if (currentEnvironment.usesCamera && hasCameraPermission()) {
                startCameraIfReady()
            }
            topStatusPill.visibility = View.GONE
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
        val labels = scenes.map { it.arabicLabel }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.environments_button)
            .setItems(labels) { _, which ->
                selectEnvironment(scenes[which])
            }
            .setNeutralButton(
                if (ambientAudio.enabled) "الصوت المحيط: مفعّل" else "الصوت المحيط: متوقف",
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
        launcherOverlay.activeEnvironment = scene
        environmentLoadJob?.cancel()
        if (scene.usesCamera) {
            glView.spatialRenderer.panoramaBackgroundEnabled = false
            ambientAudio.stop()
            cameraDirectSurfaceView.visibility = if (glView.spatialRenderer.stereoEnabled) View.GONE else View.VISIBLE
            checkAndStartCamera()
        } else {
            if (!handTrackingRequested) {
                cameraSource.stop()
            }
            cameraDirectSurfaceView.visibility = View.GONE
            glView.spatialRenderer.directCameraSurfaceActive = false
            glView.spatialRenderer.cameraBackgroundEnabled = false
            topStatusPill.visibility = View.GONE
            ambientAudio.startForScene(scene)
            environmentLoadJob = lifecycleScope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    EnvironmentAssetLoader.loadPanoramaBitmap(this@MainActivity, scene)
                }
                if (currentEnvironment == scene) {
                    glView.spatialRenderer.updateEnvironmentBitmap(bmp)
                    glView.spatialRenderer.panoramaBackgroundEnabled = true
                }
            }
        }
        updateMonoscopicChipVisibility()
    }

    private fun openFocusedOverlay(panelId: String) {
        val p = sceneGraph.getPanel(panelId) ?: return
        activeOverlayPanelId = panelId
        focusedPanelTitle.text = p.title
        sharedScreenBadge.visibility = if (p.isSharedScreen) View.VISIBLE else View.GONE
        panelNoticeBar.visibility = View.GONE
        glView.spatialRenderer.suppressPanelsForFocusedOverlay = true
        edgeMarkersText.visibility = View.GONE
        bottomQuestDockContainer.visibility = View.GONE
        updatePlayPauseIcon(p.isPlaying)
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

    private fun animateGlassHide(view: View, onHidden: (() -> Unit)? = null) {
        if (view.visibility != View.VISIBLE) {
            onHidden?.invoke()
            return
        }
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
                onHidden?.invoke()
            }
            .start()
    }

    private fun showStatusNotice(message: String) {
        val overlayOpen = launcherOverlay.visibility == View.VISIBLE ||
            controlsGuideOverlay.visibility == View.VISIBLE ||
            moreMenuOverlay.visibility == View.VISIBLE
        if (overlayOpen) {
            topStatusPill.visibility = View.GONE
            return
        }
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

    private fun updatePlayPauseIcon(isPlaying: Boolean) {
        toolbarPlayPause.setImageResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
    }

    private fun closePanel(panelId: String) {
        liveHostManager.detachPanel(panelId)
        webControllers.remove(panelId)?.destroy()
        mediaControllers.remove(panelId)?.release()
        if (panelId == "mirror-panel") mirrorController?.stop()
        if (panelId == "remote-pc") remotePcClient?.disconnect()
        sceneGraph.removePanel(panelId)
        glView.spatialRenderer.removePanelTexture(panelId)
        if (activeOverlayPanelId == panelId) {
            activeOverlayPanelId = null
            glView.spatialRenderer.suppressPanelsForFocusedOverlay = false
            focusedPanelContentSlot.removeAllViews()
            animateGlassHide(focusedPanelContainer)
            onScreenKeyboard.visibility = View.GONE
            bottomQuestDockContainer.visibility = View.VISIBLE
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
        aspectRatio: Float = 16f / 9f,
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
                aspectRatio = aspectRatio,
                isSharedScreen = isSharedScreen,
            )
        ) {
            is AddPanelResult.Added -> res.panel
            is AddPanelResult.CapReached -> {
                AlertDialog.Builder(this)
                    .setMessage("تم بلوغ الحد الأقصى للوحات النشطة لتوفير الذاكرة والحفاظ على الحرارة.")
                    .setPositiveButton(R.string.panel_cap_close_one) { _, _ ->
                        val evicted = sceneGraph.evictLeastRecentlyUsedNonFocused()
                        evicted.evictedPanel?.let { closePanel(it.id) }
                    }
                    .setNegativeButton("إلغاء", null)
                    .show()
                null
            }
        }
    }

    private fun stepGazeAndThermal() {
        val now = System.currentTimeMillis()
        val pose = glView.spatialRenderer.effectiveHeadPose()
        val arb = inputArbitrator.evaluate(now)
        val launcherVisible = launcherOverlay.visibility == View.VISIBLE
        glView.spatialRenderer.showCentreCursor = arb.showCentreCursor

        val overlayOpen = launcherVisible ||
            focusedPanelContainer.visibility == View.VISIBLE ||
            moreMenuOverlay.visibility == View.VISIBLE ||
            controlsGuideOverlay.visibility == View.VISIBLE
        val dwellEnabled = glView.spatialRenderer.stereoEnabled || glView.spatialRenderer.showHandheldReticle
        if (!overlayOpen && dwellEnabled) {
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
        } else {
            glView.spatialRenderer.highlightedPanelId = null
            glView.spatialRenderer.cursorHighlighted = false
            glView.spatialRenderer.dwellProgress = 0f
            glView.spatialRenderer.dwellConfirmPulse = 0f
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
                updateHandsButtonVisual()
                showStatusNotice(getString(R.string.thermal_severe_hand_stopped))
                AlertDialog.Builder(this)
                    .setMessage(R.string.thermal_severe_hand_stopped)
                    .setPositiveButton(R.string.thermal_reenable_hands) { _, _ ->
                        thermalGovernor.userReenableHandTracking(System.currentTimeMillis(), readThermalLevel())
                        setHandTrackingEnabled(true)
                    }
                    .setNegativeButton("موافق", null)
                    .show()
            } else if (step.warnUserHot && (handTrackingRequested || level.androidCode >= ThermalLevel.SEVERE.androidCode)) {
                showStatusNotice(getString(R.string.thermal_warning_hot))
            }
        }

        val markers = if (overlayOpen) emptyList() else sceneGraph.computeOffscreenMarkers(
            headPose = pose,
            horizontalFovDeg = glView.spatialRenderer.effectiveHorizontalFovDeg(),
            verticalFovDeg = glView.spatialRenderer.effectiveVerticalFovDeg(),
        )
        if (markers.isEmpty()) {
            edgeMarkersText.visibility = View.GONE
        } else {
            edgeMarkersText.visibility = View.VISIBLE
            edgeMarkersText.text = markers.joinToString(" | ") { m ->
                val dirLabel = when (m.direction) {
                    EdgeMarker.Direction.LEFT -> "يسار:"
                    EdgeMarker.Direction.RIGHT -> "يمين:"
                    EdgeMarker.Direction.UP -> "أعلى:"
                    EdgeMarker.Direction.DOWN -> "أسفل:"
                }
                "$dirLabel ${m.title}"
            }
        }

        if (!isDebugOverlayActive()) {
            debugAngleText.visibility = View.GONE
        } else {
            debugAngleText.visibility = View.VISIBLE
            val focusedId = sceneGraph.focusedPanelId
            val rel = focusedId?.let { sceneGraph.debugRelativeAngleDeg(it, pose) }
            debugAngleText.text = if (rel != null) {
                String.format(
                    Locale.US,
                    "تصحيح %.1f° / %.1f° | فرق %.1f° | %d/%d",
                    pose.yawDeg,
                    pose.pitchDeg,
                    rel.first,
                    sceneGraph.listPanels().size,
                    sceneGraph.maxLivePanels,
                )
            } else {
                String.format(Locale.US, "تصحيح %.1f° / %.1f°", pose.yawDeg, pose.pitchDeg)
            }
        }
    }

    private fun readThermalLevel(): ThermalLevel {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return ThermalLevel.UNKNOWN
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return ThermalLevel.UNKNOWN
        return ThermalLevel.fromAndroidCode(pm.currentThermalStatus)
    }

    private fun activatePanel(panelId: String) {
        sceneGraph.focusPanel(panelId)
        liveHostManager.focusedPanelId = panelId
        val count = (panelTapCounts[panelId] ?: 0) + 1
        panelTapCounts[panelId] = count
        val panel = sceneGraph.getPanel(panelId)
        if (panel != null) {
            when (panel.contentType) {
                PanelContentType.WEB -> spawnLiveWebWindow(panel.id, panel.title, panel.sourceUri.ifBlank { "https://example.org" }, panel.widthDeg, panel.aspectRatio)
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
            for (p in restored) {
                when (p.contentType) {
                    PanelContentType.WEB -> {
                        val html = when (p.sourceUri) {
                            "https://roomscreens.local/video" -> SpatialPagesHtml.videoHubHtml()
                            "https://roomscreens.local/browser" -> SpatialPagesHtml.browserHomeHtml()
                            "https://roomscreens.local/cinema" -> SpatialPagesHtml.curvedCinemaHtml()
                            else -> null
                        }
                        spawnLiveWebWindow(
                            p.id,
                            p.title,
                            p.sourceUri.ifBlank { "https://example.org" },
                            p.widthDeg,
                            p.aspectRatio,
                            rawHtml = html,
                        )
                    }
                    PanelContentType.GAME_BACKROOMS, PanelContentType.GAME_CUBES, PanelContentType.GAME_ISLAND ->
                        openOwnGamePanel(p.id, p.title, p.contentType, inWorld3D = true, widthDeg = p.widthDeg, aspectRatio = p.aspectRatio)
                    else -> Unit
                }
            }
            syncPanelsToRenderer()
        } else {
            // Launch directly into live multi-window spatial workspace on first start
            setupQuestMultitaskShowcase()
        }
    }

    private fun persistPanels() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LAYOUT_JSON, LayoutPersistence.serialize(sceneGraph.listPanels())).apply()
    }

    private fun syncPanelsToRenderer() {
        val list = sceneGraph.listPanels()
        val showDebug = isDebugOverlayActive()
        glView.spatialRenderer.activePanels = list
        updateDockIndicators()
        for (panel in list) {
            val subtitle = if (showDebug && panel.isCurved) {
                "${getString(R.string.test_panel_subtitle)} (انحناء ${panel.widthDeg.toInt()}°)"
            } else {
                getString(R.string.test_panel_subtitle)
            }
            val bmp = SpatialRenderer.renderTestCardBitmap(
                title = panel.title,
                subtitle = subtitle,
                tapCount = panelTapCounts[panel.id] ?: 0,
                isHighlighted = panel.id == sceneGraph.focusedPanelId,
                handleTinted = panel.id == tintedHandlePanelId,
                sharedScreenBadge = panel.isSharedScreen,
                enlargeHint = panel.needsEnlargeHint,
                isPlaying = panel.isPlaying,
                showDebugCounters = showDebug,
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
        updateHandsButtonVisual()
        if (!enabled) {
            handTracker.stop()
            handGestureEngine.reset()
            tintedHandlePanelId = null
            glView.spatialRenderer.tintedHandlePanelId = null
            latestHandPosture = HandPosture.NONE
            handSkeletonOverlay.updateHand(null, com.roomscreens.spatial.HandGestureFrameOutput(), launcherOverlay.visibility == View.VISIBLE)
            inputArbitrator.clearHand(System.currentTimeMillis())
            if (!currentEnvironment.usesCamera) {
                cameraSource.stop()
            } else if (hasCameraPermission()) {
                startCameraIfReady()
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
            updateHandsButtonVisual()
            startCameraIfReady()
        } else {
            handTrackingRequested = false
            updateHandsButtonVisual()
        }
    }

    private fun handleHandLandmarks(points: List<LandmarkPoint>?, timestampMs: Long) {
        val now = if (timestampMs > 0L) timestampMs else System.currentTimeMillis()
        val launcherVisible = launcherOverlay.visibility == View.VISIBLE
        val pointerNormX = if (points != null && points.size >= 21) points[8].x else 0.5f
        val pointerNormY = if (points != null && points.size >= 21) points[8].y else 0.5f

        val glHit: RayPanelIntersection.PanelChromeHit? = if (!launcherVisible && points != null && points.size >= 21) {
            glView.spatialRenderer.hitTestNormalizedWithChrome(pointerNormX, pointerNormY)
        } else {
            null
        }
        val launcherHoverItem = if (launcherVisible && points != null && points.size >= 21) {
            launcherOverlay.hitTestItemAtScreenPoint(pointerNormX * glView.width, pointerNormY * glView.height)
        } else {
            null
        }

        val target = when {
            launcherHoverItem != null -> HandInteractionTarget(launcherIconId = launcherHoverItem.id)
            glHit != null -> HandInteractionTarget(
                panelId = glHit.panelId,
                onHandleBar = glHit.zone == RayPanelIntersection.PanelHitZone.HANDLE_BAR,
                onCornerBracket = glHit.zone == RayPanelIntersection.PanelHitZone.CORNER_RESIZE,
                toolbarControlId = if (glHit.zone == RayPanelIntersection.PanelHitZone.CHROME_BAR) {
                    "${glHit.panelId}:${glHit.chromeSlotIndex}"
                } else {
                    null
                },
            )
            else -> HandInteractionTarget()
        }

        val out = handGestureEngine.update(points, now, target)
        latestHandPosture = out.posture

        runOnUiThread {
            handSkeletonOverlay.updateHand(points, out, launcherOverlay.visibility == View.VISIBLE)
            launcherOverlay.setHoveredItemId(launcherHoverItem?.id)
            if (out.handVisible) {
                inputArbitrator.reportHand(System.currentTimeMillis())
                glView.spatialRenderer.highlightedPanelId = glHit?.panelId ?: sceneGraph.focusedPanelId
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
                    closeLauncher(restoreFocusedPanel = true)
                } else {
                    openLauncher(showEnvironments = false)
                }
            }

            // G-04: Point dwell on launcher icon, OR instant pinch on hovered launcher icon
            val pinchOpenLauncher = launcherHoverItem != null && out.isPinching && !wasLauncherPinching
            wasLauncherPinching = launcherVisible && out.isPinching
            val openIconId = out.openedLauncherIconId ?: if (pinchOpenLauncher) launcherHoverItem?.id else null
            if (openIconId != null) {
                launcherOverlay.items.firstOrNull { it.id == openIconId }?.let { item ->
                    closeLauncher(restoreFocusedPanel = false)
                    handleLauncherItem(item)
                }
            }

            // G-02: Pinch on 3D panel's bottom chrome pill control
            out.activatedToolbarControlId?.let { token ->
                val parts = token.split(":")
                val pid = parts.getOrNull(0)
                val slot = parts.getOrNull(1)?.toIntOrNull()
                if (pid != null && slot != null) {
                    handlePanelChromeSlot(pid, slot)
                }
            }

            val prevTint = tintedHandlePanelId
            tintedHandlePanelId = if (out.handleTinted) out.grabbedPanelId else null
            glView.spatialRenderer.tintedHandlePanelId = tintedHandlePanelId
            windowHandleBar.setBackgroundResource(
                if (out.handleTinted) R.drawable.bg_handle_pill_pinched else R.drawable.bg_handle_pill,
            )

            // G-01 / G-05 / G-06: Handle drag or corner resize in 3D space
            if (out.grabMode == HandGrabMode.HANDLE_MOVE && out.grabbedPanelId != null) {
                sceneGraph.getPanel(out.grabbedPanelId!!)?.let { p ->
                    sceneGraph.movePanel(
                        id = p.id,
                        newAzimuthDeg = p.pose.azimuthDeg + out.moveDeltaAzimuthDeg,
                        newElevationDeg = p.pose.elevationDeg + out.moveDeltaElevationDeg,
                        newDistanceM = p.pose.distanceMeters + out.moveDeltaDistanceM,
                    )
                    syncPanelsToRenderer()
                }
            } else if (out.grabMode == HandGrabMode.CORNER_RESIZE && out.grabbedPanelId != null) {
                sceneGraph.getPanel(out.grabbedPanelId!!)?.let { p ->
                    sceneGraph.resizePanelWithAspect(
                        id = p.id,
                        newWidthDeg = p.widthDeg + out.resizeDeltaWidthDeg,
                        newAspectRatio = p.aspectRatio + (out.resizeDeltaWidthDeg / 90f),
                    )
                    syncPanelsToRenderer()
                }
            } else if (prevTint != tintedHandlePanelId) {
                syncPanelsToRenderer()
            }

            // Air-pinch click & drag directly inside any 3D floating panel's content
            val pinchingContentNow = out.isPinching && out.grabMode == HandGrabMode.NONE &&
                glHit?.zone == RayPanelIntersection.PanelHitZone.CONTENT && !launcherVisible
            if (pinchingContentNow && glHit != null) {
                val action = if (!wasPinchingContent) {
                    sceneGraph.focusPanel(glHit.panelId)
                    liveHostManager.focusedPanelId = glHit.panelId
                    activeHandContentPanelId = glHit.panelId
                    MotionEvent.ACTION_DOWN
                } else {
                    MotionEvent.ACTION_MOVE
                }
                liveHostManager.dispatchTouch(glHit.panelId, action, glHit.u, glHit.v)
                wasPinchingContent = true
            } else if (wasPinchingContent) {
                activeHandContentPanelId?.let { pid ->
                    liveHostManager.dispatchTouch(pid, MotionEvent.ACTION_UP, glHit?.u ?: 0.5f, glHit?.v ?: 0.5f)
                }
                wasPinchingContent = false
                activeHandContentPanelId = null
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun currentDisplayRotation(): Int =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            display?.rotation ?: Surface.ROTATION_0
        } else {
            windowManager.defaultDisplay.rotation
        }

    private fun applyCameraSurfaceAspect(bufferSize: android.util.Size?) {
        val sz = bufferSize ?: return
        val parent = cameraDirectSurfaceView.parent as? View ?: return
        val pw = parent.width
        val ph = parent.height
        if (pw <= 0 || ph <= 0) {
            parent.post { applyCameraSurfaceAspect(sz) }
            return
        }
        val rot = currentDisplayRotation()
        val isPortraitDisplay = rot == Surface.ROTATION_0 || rot == Surface.ROTATION_180
        val dispW = if (isPortraitDisplay && sz.width > sz.height) sz.height else if (!isPortraitDisplay && sz.height > sz.width) sz.height else sz.width
        val dispH = if (isPortraitDisplay && sz.width > sz.height) sz.width else if (!isPortraitDisplay && sz.height > sz.width) sz.width else sz.height
        val bufAspect = dispW.toFloat() / dispH.coerceAtLeast(1).toFloat()
        val parentAspect = pw.toFloat() / ph.coerceAtLeast(1).toFloat()
        val targetW: Int
        val targetH: Int
        if (bufAspect > parentAspect) {
            targetH = ph
            targetW = (ph * bufAspect).toInt().coerceAtLeast(pw)
        } else {
            targetW = pw
            targetH = (pw / bufAspect).toInt().coerceAtLeast(ph)
        }
        val curLp = cameraDirectSurfaceView.layoutParams
        if (curLp == null || curLp.width != targetW || curLp.height != targetH) {
            cameraDirectSurfaceView.layoutParams = FrameLayout.LayoutParams(targetW, targetH, android.view.Gravity.CENTER)
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        headPoseSensor.displayRotation = currentDisplayRotation()
        headPoseSensor.recenterZero()
        cameraDirectSurfaceView.post {
            applyCameraSurfaceAspect(lastCameraPreviewSize)
            if (currentEnvironment.usesCamera && hasCameraPermission()) {
                startCameraIfReady()
            }
            syncPanelsToRenderer()
        }
    }

    private fun startCameraIfReady() {
        val analyzer: ((androidx.camera.core.ImageProxy) -> Unit)? =
            if (handTrackingRequested && handTracker.isEnabled()) {
                { image -> handTracker.processCameraFrame(image) }
            } else {
                null
            }
        val step = thermalGovernor.currentStep
        val targetRes = android.util.Size(step.cameraWidth, step.cameraHeight)
        val useDirectSurface = !glView.spatialRenderer.stereoEnabled && currentEnvironment.usesCamera
        val directSurf = directCameraSurface
        val dispRot = currentDisplayRotation()

        val onCameraState: (CameraState) -> Unit = { state ->
            runOnUiThread {
                when (state) {
                    is CameraState.Active -> {
                        if (useDirectSurface) {
                            glView.spatialRenderer.directCameraSurfaceActive = true
                            glView.spatialRenderer.cameraBackgroundEnabled = false
                        } else {
                            glView.spatialRenderer.directCameraSurfaceActive = false
                            glView.spatialRenderer.cameraBackgroundEnabled = true
                        }
                        if (hasRotationSensor) {
                            topStatusPill.visibility = View.GONE
                        } else {
                            showStatusNotice(getString(R.string.no_rotation_sensor_banner))
                        }
                        cameraActionButton.visibility = View.GONE
                    }
                    is CameraState.Unavailable -> {
                        applyCameraFallback(
                            getString(R.string.camera_unavailable_banner),
                            showSettings = false,
                        )
                    }
                    is CameraState.PermissionDenied -> {
                        applyCameraFallback(getString(R.string.camera_denied_banner), showSettings = true)
                    }
                    CameraState.Starting, CameraState.Idle -> Unit
                }
            }
        }

        if (useDirectSurface && directSurf != null && directSurf.isValid) {
            cameraSource.startDirectSurface(
                lifecycleOwner = this,
                displaySurface = directSurf,
                targetResolution = targetRes,
                displayRotation = dispRot,
                frameAnalyzer = analyzer,
                onPreviewResolution = { sz ->
                    lastCameraPreviewSize = sz
                    runOnUiThread { applyCameraSurfaceAspect(sz) }
                },
                onStateChanged = onCameraState,
            )
            return
        }

        val st = cameraSurfaceTexture ?: return
        cameraSource.start(
            lifecycleOwner = this,
            surfaceTexture = st,
            targetResolution = targetRes,
            displayRotation = dispRot,
            frameAnalyzer = analyzer,
            onStateChanged = onCameraState,
        )
    }

    private fun applyCameraFallback(message: String, showSettings: Boolean) {
        glView.spatialRenderer.directCameraSurfaceActive = false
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
        private const val KEY_DEBUG_OVERLAYS = "debug_overlays_enabled"
    }
}
