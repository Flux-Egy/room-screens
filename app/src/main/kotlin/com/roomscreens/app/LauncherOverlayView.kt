package com.roomscreens.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import com.roomscreens.environments.EnvironmentScene

data class LauncherItem(
    val id: String,
    val label: String,
    @DrawableRes val iconRes: Int,
    val page: Int,
)

/**
 * Spatial Home Launcher floating over the camera view on one unified 4dp/8dp grid:
 *  - Top 48dp frosted pill with 40dp vector toggles (Grid, Environments, List)
 *  - Deterministic RTL row layout (no GridLayout wrap_content clipping bugs)
 *  - 56dp circular glass icons (28dp vector artwork) and 16sp Modern Standard Arabic labels
 *  - Bottom action pills in MSA RTL: "رتّب أمامي" and "خروج"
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
        setPadding(context.dp(20), context.dp(16), context.dp(20), context.dp(16))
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
                circle.background = makeTileBadgeDrawable(item.id, null)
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
            setPadding(context.dp(8), context.dp(4), context.dp(8), context.dp(4))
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
            LayoutParams(LayoutParams.WRAP_CONTENT, context.dp(48)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = context.dp(8)
            },
        )

        val midRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_LTR
        }
        midRow.addView(makePageChevron(R.drawable.ic_chevron_left, "الصفحة السابقة") { switchPage(-1) })
        rowsContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        midRow.addView(rowsContainer, wrapParams())
        midRow.addView(makePageChevron(R.drawable.ic_chevron_right, "الصفحة التالية") { switchPage(1) })
        addView(midRow, wrapParams())

        dotsContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_LTR
            setPadding(0, context.dp(6), 0, context.dp(8))
        }
        addView(dotsContainer, wrapParams())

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
        val btnLp = LayoutParams(LayoutParams.WRAP_CONTENT, context.dp(48)).apply {
            setMargins(context.dp(8), 0, context.dp(8), 0)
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
            for (chunk in pageScenes.chunked(envCols)) {
                val row = LinearLayout(context).apply {
                    orientation = HORIZONTAL
                    gravity = Gravity.CENTER
                    layoutDirection = LAYOUT_DIRECTION_RTL
                }
                for (scene in chunk) {
                    row.addView(
                        buildCircularTile(environmentIcon(scene), scene.arabicLabel) {
                            onEnvironmentSelected?.invoke(scene) ?: onOpenEnvironments?.invoke()
                        },
                        wrapParams(),
                    )
                }
                rowsContainer.addView(row, wrapParams())
            }
            return
        }

        val pageItems = items.filter { it.page == currentPage }
        if (listMode) {
            val rowWidthDp = if (isPortrait) 260 else 300
            for (item in pageItems) {
                val row = LinearLayout(context).apply {
                    orientation = HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutDirection = LAYOUT_DIRECTION_RTL
                    setBackgroundResource(R.drawable.bg_frosted_pill)
                    setPadding(context.dp(16), context.dp(6), context.dp(16), context.dp(6))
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
                    setPadding(context.dp(12), 0, context.dp(12), 0)
                }
                row.addView(icon, LayoutParams(context.dp(22), context.dp(22)))
                row.addView(lbl, wrapParams())
                rowsContainer.addView(
                    row,
                    LayoutParams(context.dp(rowWidthDp), context.dp(44)).apply {
                        setMargins(0, context.dp(3), 0, context.dp(3))
                        gravity = Gravity.CENTER_HORIZONTAL
                    },
                )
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
                    buildCircularTile(item.iconRes, item.label, item = item, scene = null) {
                        onItemSelected?.invoke(item)
                    },
                    wrapParams(),
                )
            }
            rowsContainer.addView(row, wrapParams())
        }
    }

    private fun makeTileBadgeDrawable(itemId: String?, scene: EnvironmentScene?): GradientDrawable {
        val colors = when {
            scene != null -> intArrayOf(Color.rgb(38, 62, 82), Color.rgb(22, 34, 48))
            itemId == "youtube" -> intArrayOf(Color.rgb(255, 75, 75), Color.rgb(198, 40, 40))
            itemId == "instagram" -> intArrayOf(Color.rgb(255, 107, 107), Color.rgb(156, 39, 176))
            itemId == "tiktok" -> intArrayOf(Color.rgb(0, 184, 212), Color.rgb(57, 73, 171))
            itemId == "browser" -> intArrayOf(Color.rgb(66, 165, 245), Color.rgb(21, 101, 192))
            itemId == "gallery" -> intArrayOf(Color.rgb(171, 71, 188), Color.rgb(94, 53, 177))
            itemId == "open_url" -> intArrayOf(Color.rgb(38, 166, 154), Color.rgb(0, 105, 92))
            itemId == "game_cubes" -> intArrayOf(Color.rgb(38, 198, 218), Color.rgb(0, 137, 123))
            itemId == "game_backrooms" -> intArrayOf(Color.rgb(255, 167, 38), Color.rgb(230, 81, 0))
            itemId == "game_island" -> intArrayOf(Color.rgb(102, 187, 106), Color.rgb(46, 125, 50))
            itemId == "remote_pc" || itemId == "mirror_screen" -> intArrayOf(Color.rgb(92, 107, 192), Color.rgb(40, 53, 147))
            else -> intArrayOf(Color.rgb(126, 87, 194), Color.rgb(69, 39, 160))
        }
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            shape = GradientDrawable.OVAL
            setStroke(context.dp(1), Color.argb(95, 255, 255, 255))
        }
    }

    private fun buildCircularTile(
        @DrawableRes iconRes: Int,
        label: String,
        item: LauncherItem? = null,
        scene: EnvironmentScene? = null,
        onClick: () -> Unit,
    ): LinearLayout {
        val active = item != null && item.id == hoveredItemId
        val tile = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(context.dp(8), context.dp(4), context.dp(8), context.dp(6))
            setOnClickListener { onClick() }
        }
        val circle = ImageButton(context).apply {
            setImageResource(iconRes)
            setColorFilter(if (active) Color.rgb(24, 24, 28) else Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(context.dp(15), context.dp(15), context.dp(15), context.dp(15))
            if (active) {
                setBackgroundResource(R.drawable.bg_circle_active)
            } else {
                background = makeTileBadgeDrawable(item?.id, scene)
            }
            contentDescription = label
            setOnClickListener { onClick() }
        }
        if (item != null) {
            renderedTileCircles[item] = circle
        }
        val lbl = TextView(context).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(0, context.dp(4), 0, 0)
        }
        val labelWidthDp = if (resources.configuration.screenWidthDp < 600) 118 else 124
        tile.addView(circle, LayoutParams(context.dp(58), context.dp(58)).apply { gravity = Gravity.CENTER_HORIZONTAL })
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
            minimumWidth = context.dp(148)
            setBackgroundResource(R.drawable.bg_frosted_pill)
            setPadding(context.dp(18), context.dp(8), context.dp(18), context.dp(8))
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
            setPadding(context.dp(8), 0, context.dp(8), 0)
        }
        pill.addView(icon, LayoutParams(context.dp(20), context.dp(20)))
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
            val size = context.dp(if (active) 10 else 8)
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
            setPadding(context.dp(10), context.dp(10), context.dp(10), context.dp(10))
            val lp = LayoutParams(context.dp(40), context.dp(40)).apply {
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
            setPadding(context.dp(12), context.dp(12), context.dp(12), context.dp(12))
            val lp = LayoutParams(context.dp(48), context.dp(48)).apply {
                setMargins(context.dp(8), 0, context.dp(8), 0)
            }
            layoutParams = lp
            setOnClickListener { onClick() }
        }

    @DrawableRes
    private fun environmentIcon(scene: EnvironmentScene): Int = when (scene) {
        EnvironmentScene.YOUR_ROOM -> R.drawable.ic_camera
        EnvironmentScene.DARK_CINEMA -> R.drawable.ic_cinema
        EnvironmentScene.BEACH -> R.drawable.ic_beach
        EnvironmentScene.LAKE -> R.drawable.ic_lake
        EnvironmentScene.STARRY_NIGHT -> R.drawable.ic_stars
        EnvironmentScene.LUXURY_LOUNGE -> R.drawable.ic_lounge
        EnvironmentScene.NIGHT_FOREST_CAMPFIRE -> R.drawable.ic_campfire
        EnvironmentScene.DESERT -> R.drawable.ic_desert
        EnvironmentScene.SNOW -> R.drawable.ic_snow
        EnvironmentScene.DAY_FOREST -> R.drawable.ic_forest
    }
}
