package com.roomscreens.app

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.Gravity
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.roomscreens.environments.EnvironmentScene

data class LauncherItem(
    val id: String,
    val label: String,
    val iconGlyph: String,
    val page: Int,
)

/**
 * Reference Spatial Home Launcher (03.mp4 00:05-00:10, 00:32-00:37; 05.mp4 00:00-00:02; F-08, R-17).
 * Transparent container floating directly over the live room view:
 *  - Top frosted pill with circular List (≡), Environments (⛰), and Apps Grid (⊞) toggles
 *  - Floating circular translucent-glass icons (neutral original glyphs, no third-party logos)
 *  - Inline circular Environments picker matching 03.mp4 00:32-00:37
 *  - Bottom two frosted pills in Arabic RTL order: "رتّب قدامي" and "خروج"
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
    private lateinit var pageIndicator: TextView
    private lateinit var btnListMode: Button
    private lateinit var btnEnvMode: Button
    private lateinit var btnAppsMode: Button

    val items: List<LauncherItem> = listOf(
        // Page 1: Services (neutral original glyphs, no third-party brand logos per Addendum Section 8)
        LauncherItem("youtube", "فيديو", "▶", 0),
        LauncherItem("instagram", "صور", "◎", 0),
        LauncherItem("tiktok", "مقاطع", "♪", 0),
        LauncherItem("browser", "المتصفح", "🌐", 0),
        LauncherItem("gallery", "المعرض", "🖼", 0),
        LauncherItem("open_url", "رابط", "🔗", 0),
        // Page 2: Own games, remote PC, mirror, and web game portals
        LauncherItem("game_backrooms", "الغرف الخلفية", "🚪", 1),
        LauncherItem("game_cubes", "مكعبات", "🧊", 1),
        LauncherItem("game_island", "الجزيرة", "🏰", 1),
        LauncherItem("remote_pc", "شاشة الحاسوب", "💻", 1),
        LauncherItem("mirror_screen", "مشاركة الشاشة", "📱", 1),
        LauncherItem("roblox_web", "بوابة ألعاب ١", "🕹", 1),
        LauncherItem("crazygames_web", "بوابة ألعاب ٢", "🎮", 1),
    )

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setBackgroundColor(Color.TRANSPARENT)
        setPadding(16, 10, 16, 10)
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
            setPadding(10, 5, 10, 5)
        }
        btnListMode = makeTopCircleToggle("≡") {
            environmentsMode = false
            listMode = !listMode
            renderGrid()
        }
        btnEnvMode = makeTopCircleToggle("⛰") {
            environmentsMode = !environmentsMode
            currentPage = 0
            renderGrid()
        }
        btnAppsMode = makeTopCircleToggle("⊞") {
            environmentsMode = false
            listMode = false
            renderGrid()
        }
        topPill.addView(btnListMode)
        topPill.addView(btnEnvMode)
        topPill.addView(btnAppsMode)
        addView(topPill)

        val midRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 8)
        }
        midRow.addView(makePageChevron("‹") { switchPage(-1) })
        gridContainer = GridLayout(context).apply {
            layoutDirection = LAYOUT_DIRECTION_RTL
        }
        midRow.addView(gridContainer)
        midRow.addView(makePageChevron("›") { switchPage(1) })
        addView(midRow)

        pageIndicator = TextView(context).apply {
            setTextColor(Color.argb(210, 255, 255, 255))
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 8)
        }
        addView(pageIndicator)

        val bottomRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_RTL
        }
        val arrangeBtn = Button(context).apply {
            text = "⌖  رتّب قدامي"
            isAllCaps = false
            textSize = 12f
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_frosted_pill)
            setPadding(22, 6, 22, 6)
            setOnClickListener { onArrangeInFront?.invoke() }
        }
        val exitBtn = Button(context).apply {
            text = "✕  خروج"
            isAllCaps = false
            textSize = 12f
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_frosted_pill)
            setPadding(22, 6, 22, 6)
            setOnClickListener { onExitLauncher?.invoke() }
        }
        val lp = LayoutParams(LayoutParams.WRAP_CONTENT, 38).apply {
            setMargins(8, 2, 8, 2)
        }
        bottomRow.addView(arrangeBtn, lp)
        bottomRow.addView(exitBtn, lp)
        addView(bottomRow)
    }

    private fun renderGrid() {
        updateTopToggleHighlights()
        gridContainer.removeAllViews()

        if (environmentsMode) {
            val allScenes = EnvironmentScene.entries
            val pageScenes = if (currentPage == 0) allScenes.take(6) else allScenes.drop(6)
            gridContainer.columnCount = 3
            pageIndicator.text = if (currentPage == 0) "● ○" else "○ ●"
            for (scene in pageScenes) {
                val glyph = when (scene) {
                    EnvironmentScene.YOUR_ROOM -> "📷"
                    EnvironmentScene.DARK_CINEMA -> "🎬"
                    EnvironmentScene.BEACH -> "🏖"
                    EnvironmentScene.LAKE -> "🏞"
                    EnvironmentScene.STARRY_NIGHT -> "✨"
                    EnvironmentScene.LUXURY_LOUNGE -> "🛋"
                    EnvironmentScene.NIGHT_FOREST_CAMPFIRE -> "🔥"
                    EnvironmentScene.DESERT -> "🏜"
                    EnvironmentScene.SNOW -> "❄"
                    EnvironmentScene.DAY_FOREST -> "🌲"
                }
                addCircularTile(glyph, scene.arabicLabel, active = false) {
                    onEnvironmentSelected?.invoke(scene) ?: onOpenEnvironments?.invoke()
                }
            }
            return
        }

        val pageItems = items.filter { it.page == currentPage }
        gridContainer.columnCount = if (listMode) 1 else 4
        pageIndicator.text = if (currentPage == 0) "● ○" else "○ ●"

        for (item in pageItems) {
            if (listMode) {
                val btn = Button(context).apply {
                    text = "${item.iconGlyph}   ${item.label}"
                    isAllCaps = false
                    setTextColor(Color.WHITE)
                    setBackgroundResource(R.drawable.bg_frosted_pill)
                    textSize = 13f
                    setPadding(24, 10, 24, 10)
                    setOnClickListener { onItemSelected?.invoke(item) }
                }
                val glp = GridLayout.LayoutParams().apply {
                    setMargins(6, 5, 6, 5)
                    width = 320
                    height = LayoutParams.WRAP_CONTENT
                }
                gridContainer.addView(btn, glp)
            } else {
                addCircularTile(item.iconGlyph, item.label, active = false) {
                    onItemSelected?.invoke(item)
                }
            }
        }
    }

    private fun addCircularTile(glyph: String, label: String, active: Boolean, onClick: () -> Unit) {
        val tile = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            setPadding(8, 6, 8, 6)
            setOnClickListener { onClick() }
        }
        val circle = Button(context).apply {
            text = glyph
            textSize = 22f
            isAllCaps = false
            setTextColor(if (active) Color.rgb(24, 24, 28) else Color.WHITE)
            setBackgroundResource(if (active) R.drawable.bg_circle_active else R.drawable.bg_circle_glass)
            setOnClickListener { onClick() }
        }
        val lbl = TextView(context).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 11f
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(0, 4, 0, 0)
        }
        tile.addView(circle, LayoutParams(112, 112))
        tile.addView(lbl, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        val glp = GridLayout.LayoutParams().apply {
            setMargins(8, 4, 8, 4)
        }
        gridContainer.addView(tile, glp)
    }

    private fun updateTopToggleHighlights() {
        fun style(btn: Button, active: Boolean) {
            btn.setBackgroundResource(if (active) R.drawable.bg_circle_active else R.drawable.bg_circle_glass)
            btn.setTextColor(if (active) Color.rgb(24, 24, 28) else Color.WHITE)
        }
        style(btnListMode, !environmentsMode && listMode)
        style(btnEnvMode, environmentsMode)
        style(btnAppsMode, !environmentsMode && !listMode)
    }

    private fun makeTopCircleToggle(glyph: String, onClick: () -> Unit): Button =
        Button(context).apply {
            text = glyph
            isAllCaps = false
            textSize = 14f
            setPadding(0, 0, 0, 0)
            val lp = LayoutParams(64, 64).apply { setMargins(6, 2, 6, 2) }
            layoutParams = lp
            setOnClickListener { onClick() }
        }

    private fun makePageChevron(glyph: String, onClick: () -> Unit): Button =
        Button(context).apply {
            text = glyph
            isAllCaps = false
            textSize = 18f
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_circle_glass)
            setPadding(0, 0, 0, 0)
            val lp = LayoutParams(64, 64).apply { setMargins(8, 0, 8, 0) }
            layoutParams = lp
            setOnClickListener { onClick() }
        }
}
