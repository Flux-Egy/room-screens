package com.roomscreens.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.GridLayout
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
 *  - Top 48dp frosted pill with 40dp vector toggles (List, Environments, Grid)
 *  - Page tiles using 64dp circular glass icons (28dp vector artwork) and 16sp Modern Standard Arabic labels
 *  - Inline circular Environments picker
 *  - Bottom action pills in MSA RTL: "رتّب أمامي" and "خروج" (minimum 48dp height, generous width)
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
    private lateinit var gridContainer: GridLayout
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
        LauncherItem("roblox_web", "بوابة الألعاب الأولى", R.drawable.ic_gamepad, 1),
        LauncherItem("crazygames_web", "بوابة الألعاب الثانية", R.drawable.ic_gamepad_alt, 1),
    )

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        layoutDirection = LAYOUT_DIRECTION_RTL
        setBackgroundColor(Color.TRANSPARENT)
        setPadding(context.dp(16), context.dp(12), context.dp(16), context.dp(12))
        buildChrome()
        renderGrid()
    }

    fun switchPage(delta: Int) {
        currentPage = (currentPage + delta).coerceIn(0, 1)
        renderGrid()
    }

    fun showEnvironmentsInline(show: Boolean) {
        environmentsMode = show
        currentPage = 0
        renderGrid()
    }

    private fun buildChrome() {
        val topPill = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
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
        addView(topPill, LayoutParams(LayoutParams.WRAP_CONTENT, context.dp(48)))

        val midRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_LTR
            setPadding(0, context.dp(12), 0, context.dp(8))
        }
        midRow.addView(makePageChevron(R.drawable.ic_chevron_left, "الصفحة السابقة") { switchPage(-1) })
        gridContainer = GridLayout(context).apply {
            layoutDirection = LAYOUT_DIRECTION_RTL
        }
        midRow.addView(gridContainer)
        midRow.addView(makePageChevron(R.drawable.ic_chevron_right, "الصفحة التالية") { switchPage(1) })
        addView(midRow)

        dotsContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_LTR
            setPadding(0, 0, 0, context.dp(10))
        }
        addView(dotsContainer)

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
        addView(bottomRow)
    }

    private fun renderGrid() {
        updateTopToggleHighlights()
        updatePageDots()
        gridContainer.removeAllViews()

        if (environmentsMode) {
            val allScenes = EnvironmentScene.entries
            val pageScenes = if (currentPage == 0) allScenes.take(6) else allScenes.drop(6)
            gridContainer.columnCount = 3
            for (scene in pageScenes) {
                addCircularTile(environmentIcon(scene), scene.arabicLabel) {
                    onEnvironmentSelected?.invoke(scene) ?: onOpenEnvironments?.invoke()
                }
            }
            return
        }

        val pageItems = items.filter { it.page == currentPage }
        gridContainer.columnCount = if (listMode) 1 else 4

        for (item in pageItems) {
            if (listMode) {
                val row = LinearLayout(context).apply {
                    orientation = HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutDirection = LAYOUT_DIRECTION_RTL
                    setBackgroundResource(R.drawable.bg_frosted_pill)
                    setPadding(context.dp(16), context.dp(8), context.dp(16), context.dp(8))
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
                row.addView(icon, LayoutParams(context.dp(24), context.dp(24)))
                row.addView(lbl, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
                val glp = GridLayout.LayoutParams().apply {
                    setMargins(context.dp(6), context.dp(4), context.dp(6), context.dp(4))
                    width = context.dp(280)
                    height = context.dp(48)
                }
                gridContainer.addView(row, glp)
            } else {
                addCircularTile(item.iconRes, item.label) {
                    onItemSelected?.invoke(item)
                }
            }
        }
    }

    private fun addCircularTile(@DrawableRes iconRes: Int, label: String, onClick: () -> Unit) {
        val tile = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(context.dp(4), context.dp(4), context.dp(4), context.dp(4))
            setOnClickListener { onClick() }
        }
        val circle = ImageButton(context).apply {
            setImageResource(iconRes)
            setColorFilter(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(context.dp(18), context.dp(18), context.dp(18), context.dp(18))
            setBackgroundResource(R.drawable.bg_circle_glass)
            contentDescription = label
            setOnClickListener { onClick() }
        }
        val lbl = TextView(context).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            maxLines = 2
            setPadding(0, context.dp(6), 0, 0)
        }
        tile.addView(circle, LayoutParams(context.dp(64), context.dp(64)))
        tile.addView(lbl, LayoutParams(context.dp(112), LayoutParams.WRAP_CONTENT))
        val glp = GridLayout.LayoutParams().apply {
            setMargins(context.dp(6), context.dp(4), context.dp(6), context.dp(6))
        }
        gridContainer.addView(tile, glp)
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
            minimumWidth = context.dp(152)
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
        pill.addView(lbl, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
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
