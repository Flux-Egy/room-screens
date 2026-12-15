package com.roomscreens.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import com.roomscreens.environments.EnvironmentAssetLoader
import com.roomscreens.environments.EnvironmentScene
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

data class LauncherItem(
    val id: String,
    val label: String,
    @DrawableRes val iconRes: Int,
    val page: Int,
)

/**
 * Spatial Home Launcher & 360 Environment Photo-Card Picker floating over the scene:
 *  - Top frosted glass pill with vector mode toggles (Apps Grid, Environments, List)
 *  - Responsive RTL grid calibrated for both portrait (393x853dp) and landscape (853x393dp)
 *  - Real CC0 photo-card thumbnails with dark bottom scrim & active scene highlight
 *  - Compact pagination row (< dots >) below the grid to prevent horizontal clipping in portrait
 *  - Bottom action pills in Modern Standard Arabic: "رتّب أمامي" and "خروج"
 */
class LauncherOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    var onItemSelected: ((LauncherItem) -> Unit)? = null
    var onEnvironmentSelected: ((EnvironmentScene) -> Unit)? = null
    var onArrangeInFront: (() -> Unit)? = null
    var onOpenEnvironments: (() -> Unit)? = null
    var onExitLauncher: (() -> Unit)? = null
    var thumbnailLoader: ((EnvironmentScene) -> Bitmap?)? = null

    var activeEnvironment: EnvironmentScene = EnvironmentScene.YOUR_ROOM
        set(value) {
            field = value
            if (environmentsMode) renderGrid()
        }

    private var currentPage = 0
    private var listMode = false
    private var environmentsMode = false
    private var hoveredItemId: String? = null
    private val renderedTileCircles = LinkedHashMap<LauncherItem, ImageButton>()
    private lateinit var rowsContainer: LinearLayout
    private lateinit var dotsContainer: LinearLayout
    private lateinit var btnListMode: ImageButton
    private lateinit var btnEnvMode: ImageButton
    private lateinit var btnAppsMode: ImageButton
    private val mainHandler = Handler(Looper.getMainLooper())

    val items: List<LauncherItem> = listOf(
        // Page 1: Media, web services, gallery
        LauncherItem("youtube", "مقاطع الفيديو", R.drawable.ic_video, 0),
        LauncherItem("instagram", "الصور", R.drawable.ic_photos, 0),
        LauncherItem("tiktok", "المقاطع القصيرة", R.drawable.ic_clips, 0),
        LauncherItem("browser", "متصفح الويب", R.drawable.ic_browser, 0),
        LauncherItem("gallery", "المعرض", R.drawable.ic_gallery, 0),
        LauncherItem("open_url", "رابط مخصص", R.drawable.ic_link, 0),
        // Page 2: Own games, remote PC, screen share, game portals
        LauncherItem("game_backrooms", "الغرف الخلفية", R.drawable.ic_door, 1),
        LauncherItem("game_cubes", "مكعبات", R.drawable.ic_cube, 1),
        LauncherItem("game_island", "الجزيرة", R.drawable.ic_castle, 1),
        LauncherItem("remote_pc", "شاشة الحاسوب", R.drawable.ic_desktop, 1),
        LauncherItem("mirror_screen", "مشاركة الشاشة", R.drawable.ic_screen_share, 1),
        LauncherItem("roblox_web", "بوابة الألعاب ١", R.drawable.ic_gamepad, 1),
        LauncherItem("crazygames_web", "بوابة الألعاب ٢", R.drawable.ic_gamepad_alt, 1),
    )

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        layoutDirection = LAYOUT_DIRECTION_RTL
        setBackgroundResource(R.drawable.bg_quest_glass_panel)
        setPadding(context.dp(16), context.dp(12), context.dp(16), context.dp(12))
        buildChrome()
        renderGrid()
    }

    fun switchPage(delta: Int) {
        currentPage = (currentPage + delta).coerceIn(0, 1)
        renderGrid()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration?) {
        super.onConfigurationChanged(newConfig)
        renderGrid()
    }

    fun showEnvironmentsInline(show: Boolean) {
        environmentsMode = show
        currentPage = 0
        renderGrid()
    }

    fun hitTestItemAtScreenPoint(screenX: Float, screenY: Float): LauncherItem? {
        if (visibility != View.VISIBLE || environmentsMode) return null
        val loc = IntArray(2)
        for ((item, circle) in renderedTileCircles) {
            if (!circle.isShown) continue
            circle.getLocationOnScreen(loc)
            val l = loc[0].toFloat() - context.dpF(8)
            val t = loc[1].toFloat() - context.dpF(8)
            val r = loc[0].toFloat() + circle.width + context.dpF(8)
            val b = loc[1].toFloat() + circle.height + context.dpF(24)
            if (screenX in l..r && screenY in t..b) {
                return item
            }
        }
        return null
    }

    fun setHoveredItemId(id: String?) {
        if (hoveredItemId == id) return
        hoveredItemId = id
        for ((item, circle) in renderedTileCircles) {
            val active = item.id == id
            if (active) {
                circle.setBackgroundResource(R.drawable.bg_circle_active)
                circle.setColorFilter(Color.rgb(24, 24, 28))
            } else {
                circle.background = makeTileBadgeDrawable(item.id)
                circle.setColorFilter(Color.WHITE)
            }
        }
    }

    private fun wrapParams(): LayoutParams =
        LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        }

    private fun buildChrome() {
        val topPill = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            setBackgroundResource(R.drawable.bg_frosted_pill)
            setPadding(context.dp(6), context.dp(3), context.dp(6), context.dp(3))
        }
        btnAppsMode = makeTopCircleToggle(R.drawable.ic_apps_grid, "شبكة التطبيقات") {
            environmentsMode = false
            listMode = false
            renderGrid()
        }
        btnEnvMode = makeTopCircleToggle(R.drawable.ic_environments, "البيئات") {
            environmentsMode = !environmentsMode
            currentPage = 0
            renderGrid()
        }
        btnListMode = makeTopCircleToggle(R.drawable.ic_list, "قائمة التطبيقات") {
            environmentsMode = false
            listMode = !listMode
            renderGrid()
        }
        topPill.addView(btnAppsMode)
        topPill.addView(btnEnvMode)
        topPill.addView(btnListMode)
        addView(
            topPill,
            LayoutParams(LayoutParams.WRAP_CONTENT, context.dp(42)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = context.dp(8)
            },
        )

        rowsContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        addView(rowsContainer, wrapParams())

        // Compact pagination bar (<  • •  >) keeps full width for grid/photo cards in portrait
        val paginationRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_LTR
            setPadding(0, context.dp(6), 0, context.dp(8))
        }
        paginationRow.addView(makePageChevron(R.drawable.ic_chevron_left, "الصفحة السابقة") { switchPage(-1) })
        dotsContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_LTR
            setPadding(context.dp(10), 0, context.dp(10), 0)
        }
        paginationRow.addView(dotsContainer, wrapParams())
        paginationRow.addView(makePageChevron(R.drawable.ic_chevron_right, "الصفحة التالية") { switchPage(1) })
        addView(paginationRow, wrapParams())

        val bottomRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_RTL
        }
        val arrangeBtn = makeActionPillButton(
            text = context.getString(R.string.arrange_in_front_button),
            iconRes = R.drawable.ic_recenter,
            onClick = { onArrangeInFront?.invoke() },
        )
        val exitBtn = makeActionPillButton(
            text = context.getString(R.string.exit_button),
            iconRes = R.drawable.ic_close,
            onClick = { onExitLauncher?.invoke() },
        )
        val btnLp = LayoutParams(LayoutParams.WRAP_CONTENT, context.dp(42)).apply {
            setMargins(context.dp(6), 0, context.dp(6), 0)
        }
        bottomRow.addView(arrangeBtn, btnLp)
        bottomRow.addView(exitBtn, btnLp)
        addView(bottomRow, wrapParams())
    }

    private fun renderGrid() {
        updateTopToggleHighlights()
        updatePageDots()
        rowsContainer.removeAllViews()
        renderedTileCircles.clear()
        val isPortrait = resources.configuration.screenWidthDp < 600

        if (environmentsMode) {
            val allScenes = EnvironmentScene.entries
            val pageScenes = if (currentPage == 0) allScenes.take(6) else allScenes.drop(6)
            val envCols = if (isPortrait) 2 else 3
            val cardWidthDp = if (isPortrait) 152 else 166
            val cardHeightDp = if (isPortrait) 92 else 88
            for (chunk in pageScenes.chunked(envCols)) {
                val row = LinearLayout(context).apply {
                    orientation = HORIZONTAL
                    gravity = Gravity.CENTER
                    layoutDirection = LAYOUT_DIRECTION_RTL
                }
                for (scene in chunk) {
                    row.addView(
                        buildEnvironmentPhotoCard(scene, cardWidthDp, cardHeightDp) {
                            activeEnvironment = scene
                            onEnvironmentSelected?.invoke(scene) ?: onOpenEnvironments?.invoke()
                        },
                        LayoutParams(context.dp(cardWidthDp), context.dp(cardHeightDp)).apply {
                            setMargins(context.dp(5), context.dp(4), context.dp(5), context.dp(4))
                        },
                    )
                }
                rowsContainer.addView(row, wrapParams())
            }
            return
        }

        val pageItems = items.filter { it.page == currentPage }
        if (listMode) {
            val listCols = if (isPortrait) 1 else 2
            val rowWidthDp = if (isPortrait) 296 else 248
            for (chunk in pageItems.chunked(listCols)) {
                val outerRow = LinearLayout(context).apply {
                    orientation = HORIZONTAL
                    gravity = Gravity.CENTER
                    layoutDirection = LAYOUT_DIRECTION_RTL
                }
                for (item in chunk) {
                    val row = LinearLayout(context).apply {
                        orientation = HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        layoutDirection = LAYOUT_DIRECTION_RTL
                        setBackgroundResource(R.drawable.bg_frosted_pill)
                        setPadding(context.dp(14), context.dp(4), context.dp(14), context.dp(4))
                        isClickable = true
                        isFocusable = true
                        setOnClickListener { onItemSelected?.invoke(item) }
                    }
                    val icon = ImageView(context).apply {
                        setImageResource(item.iconRes)
                        setColorFilter(Color.WHITE)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                    val lbl = TextView(context).apply {
                        text = item.label
                        setTextColor(Color.WHITE)
                        textSize = 16f
                        maxLines = 1
                        setPadding(context.dp(10), 0, context.dp(10), 0)
                    }
                    row.addView(icon, LayoutParams(context.dp(20), context.dp(20)))
                    row.addView(lbl, wrapParams())
                    outerRow.addView(
                        row,
                        LayoutParams(context.dp(rowWidthDp), context.dp(40)).apply {
                            setMargins(context.dp(4), context.dp(3), context.dp(4), context.dp(3))
                        },
                    )
                }
                rowsContainer.addView(outerRow, wrapParams())
            }
            return
        }

        val appCols = if (isPortrait) 2 else 4
        for (chunk in pageItems.chunked(appCols)) {
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER
                layoutDirection = LAYOUT_DIRECTION_RTL
            }
            for (item in chunk) {
                row.addView(
                    buildCircularTile(item, isPortrait) {
                        onItemSelected?.invoke(item)
                    },
                    wrapParams(),
                )
            }
            rowsContainer.addView(row, wrapParams())
        }
    }

    private fun buildEnvironmentPhotoCard(
        scene: EnvironmentScene,
        widthDp: Int,
        heightDp: Int,
        onClick: () -> Unit,
    ): FrameLayout {
        val isSelected = scene == activeEnvironment
        val cornerPx = context.dpF(16)
        val card = FrameLayout(context).apply {
            isClickable = true
            isFocusable = true
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, cornerPx)
                }
            }
            setOnClickListener { onClick() }
        }

        if (scene.usesCamera) {
            // Live real-room camera glass card ("غرفتك الحقيقية")
            val glassBg = View(context).apply {
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(Color.rgb(24, 52, 74), Color.rgb(16, 26, 42)),
                )
            }
            card.addView(
                glassBg,
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
            )

            val contentCol = LinearLayout(context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER
                layoutDirection = LAYOUT_DIRECTION_RTL
                setPadding(context.dp(10), context.dp(8), context.dp(10), context.dp(8))
            }
            val camIcon = ImageView(context).apply {
                setImageResource(R.drawable.ic_camera)
                setColorFilter(Color.rgb(128, 216, 255))
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            val title = TextView(context).apply {
                text = context.getString(R.string.env_real_room_title)
                setTextColor(Color.WHITE)
                textSize = 15f
                paint.isFakeBoldText = true
                gravity = Gravity.CENTER
                maxLines = 1
                setPadding(0, context.dp(4), 0, 0)
            }
            val sub = TextView(context).apply {
                text = context.getString(R.string.env_real_room_subtitle)
                setTextColor(Color.rgb(176, 224, 248))
                textSize = 14f
                gravity = Gravity.CENTER
                maxLines = 1
            }
            contentCol.addView(camIcon, LayoutParams(context.dp(24), context.dp(24)))
            contentCol.addView(title, wrapParams())
            contentCol.addView(sub, wrapParams())
            card.addView(
                contentCol,
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
            )
        } else {
            // Photorealistic CC0 360 environment thumbnail card
            val photoView = ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(Color.rgb(22, 28, 42))
                contentDescription = scene.arabicLabel
                tag = scene
            }
            card.addView(
                photoView,
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
            )

            val cached = thumbnailCache[scene]
            if (cached != null && !cached.isRecycled) {
                photoView.setImageBitmap(cached)
            } else {
                val appCtx = context.applicationContext ?: context
                val loader = thumbnailLoader ?: { targetScene ->
                    EnvironmentAssetLoader.loadThumbnailBitmap(appCtx, targetScene)
                }
                thumbnailExecutor.execute {
                    val bmp = runCatching { loader(scene) }.getOrNull()
                    if (bmp != null) {
                        thumbnailCache[scene] = bmp
                        mainHandler.post {
                            if (photoView.tag == scene) {
                                photoView.setImageBitmap(bmp)
                            }
                        }
                    }
                }
            }

            // Crisp dark bottom gradient scrim for high-contrast Arabic scene title
            val scrim = View(context).apply {
                setBackgroundResource(R.drawable.bg_env_scrim)
            }
            card.addView(
                scrim,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    context.dp((heightDp * 0.62f).toInt()),
                    Gravity.BOTTOM,
                ),
            )

            val title = TextView(context).apply {
                text = scene.arabicLabel
                setTextColor(Color.WHITE)
                textSize = 15f
                paint.isFakeBoldText = true
                maxLines = 1
                gravity = Gravity.START or Gravity.BOTTOM
                setShadowLayer(4f, 0f, 1.5f, Color.argb(200, 0, 0, 0))
                setPadding(context.dp(10), context.dp(4), context.dp(10), context.dp(7))
            }
            card.addView(
                title,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM,
                ),
            )
        }

        // Foreground glass border (luminous cyan highlight on active scene)
        val borderOverlay = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = cornerPx
                setColor(Color.TRANSPARENT)
                setStroke(
                    context.dp(if (isSelected) 2 else 1),
                    if (isSelected) Color.rgb(79, 195, 247) else Color.argb(72, 255, 255, 255),
                )
            }
        }
        card.addView(
            borderOverlay,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
        )
        return card
    }

    private fun makeTileBadgeDrawable(itemId: String): GradientDrawable {
        val colors = when (itemId) {
            "youtube" -> intArrayOf(Color.rgb(255, 75, 75), Color.rgb(198, 40, 40))
            "instagram" -> intArrayOf(Color.rgb(255, 107, 107), Color.rgb(156, 39, 176))
            "tiktok" -> intArrayOf(Color.rgb(0, 184, 212), Color.rgb(57, 73, 171))
            "browser" -> intArrayOf(Color.rgb(66, 165, 245), Color.rgb(21, 101, 192))
            "gallery" -> intArrayOf(Color.rgb(171, 71, 188), Color.rgb(94, 53, 177))
            "open_url" -> intArrayOf(Color.rgb(38, 166, 154), Color.rgb(0, 105, 92))
            "game_cubes" -> intArrayOf(Color.rgb(38, 198, 218), Color.rgb(0, 137, 123))
            "game_backrooms" -> intArrayOf(Color.rgb(255, 167, 38), Color.rgb(230, 81, 0))
            "game_island" -> intArrayOf(Color.rgb(102, 187, 106), Color.rgb(46, 125, 50))
            "remote_pc", "mirror_screen" -> intArrayOf(Color.rgb(92, 107, 192), Color.rgb(40, 53, 147))
            else -> intArrayOf(Color.rgb(126, 87, 194), Color.rgb(69, 39, 160))
        }
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            shape = GradientDrawable.OVAL
            setStroke(context.dp(1), Color.argb(95, 255, 255, 255))
        }
    }

    private fun buildCircularTile(
        item: LauncherItem,
        isPortrait: Boolean,
        onClick: () -> Unit,
    ): LinearLayout {
        val active = item.id == hoveredItemId
        val circleSizeDp = if (isPortrait) 54 else 52
        val tile = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(context.dp(6), context.dp(4), context.dp(6), context.dp(4))
            setOnClickListener { onClick() }
        }
        val circle = ImageButton(context).apply {
            setImageResource(item.iconRes)
            setColorFilter(if (active) Color.rgb(24, 24, 28) else Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(context.dp(13), context.dp(13), context.dp(13), context.dp(13))
            if (active) {
                setBackgroundResource(R.drawable.bg_circle_active)
            } else {
                background = makeTileBadgeDrawable(item.id)
            }
            contentDescription = item.label
            setOnClickListener { onClick() }
        }
        renderedTileCircles[item] = circle
        val lbl = TextView(context).apply {
            text = item.label
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(0, context.dp(4), 0, 0)
        }
        val labelWidthDp = if (isPortrait) 142 else 122
        tile.addView(circle, LayoutParams(context.dp(circleSizeDp), context.dp(circleSizeDp)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        tile.addView(lbl, LayoutParams(context.dp(labelWidthDp), LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER_HORIZONTAL })
        return tile
    }

    private fun makeActionPillButton(
        text: String,
        @DrawableRes iconRes: Int,
        onClick: () -> Unit,
    ): LinearLayout {
        val pill = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_RTL
            minimumWidth = context.dp(132)
            setBackgroundResource(R.drawable.bg_frosted_pill)
            setPadding(context.dp(16), context.dp(6), context.dp(16), context.dp(6))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
        val icon = ImageView(context).apply {
            setImageResource(iconRes)
            setColorFilter(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        val lbl = TextView(context).apply {
            this.text = text
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(context.dp(6), 0, context.dp(6), 0)
        }
        pill.addView(icon, LayoutParams(context.dp(18), context.dp(18)))
        pill.addView(lbl, wrapParams())
        return pill
    }

    private fun updatePageDots() {
        dotsContainer.removeAllViews()
        for (idx in 0..1) {
            val active = idx == currentPage
            val dot = View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (active) Color.WHITE else Color.argb(110, 255, 255, 255))
                }
            }
            val size = context.dp(if (active) 9 else 7)
            val lp = LayoutParams(size, size).apply {
                setMargins(context.dp(5), 0, context.dp(5), 0)
                gravity = Gravity.CENTER_VERTICAL
            }
            dotsContainer.addView(dot, lp)
        }
    }

    private fun updateTopToggleHighlights() {
        fun style(btn: ImageButton, active: Boolean) {
            btn.setBackgroundResource(if (active) R.drawable.bg_circle_active else R.drawable.bg_circle_glass)
            btn.setColorFilter(if (active) Color.rgb(24, 24, 28) else Color.WHITE)
        }
        style(btnListMode, !environmentsMode && listMode)
        style(btnEnvMode, environmentsMode)
        style(btnAppsMode, !environmentsMode && !listMode)
    }

    private fun makeTopCircleToggle(@DrawableRes iconRes: Int, description: String, onClick: () -> Unit): ImageButton =
        ImageButton(context).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = description
            setPadding(context.dp(8), context.dp(8), context.dp(8), context.dp(8))
            val lp = LayoutParams(context.dp(36), context.dp(36)).apply {
                setMargins(context.dp(2), 0, context.dp(2), 0)
            }
            layoutParams = lp
            setOnClickListener { onClick() }
        }

    private fun makePageChevron(@DrawableRes iconRes: Int, description: String, onClick: () -> Unit): ImageButton =
        ImageButton(context).apply {
            setImageResource(iconRes)
            setColorFilter(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = description
            setBackgroundResource(R.drawable.bg_circle_glass)
            setPadding(context.dp(8), context.dp(8), context.dp(8), context.dp(8))
            val lp = LayoutParams(context.dp(34), context.dp(34)).apply {
                setMargins(context.dp(4), 0, context.dp(4), 0)
            }
            layoutParams = lp
            setOnClickListener { onClick() }
        }

    companion object {
        private val thumbnailCache = ConcurrentHashMap<EnvironmentScene, Bitmap>()
        private val thumbnailExecutor = Executors.newFixedThreadPool(2)
    }
}
