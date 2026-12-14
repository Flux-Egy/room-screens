package com.roomscreens.app

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.Gravity
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView

data class LauncherItem(
    val id: String,
    val label: String,
    val iconGlyph: String,
    val page: Int,
)

/**
 * Spatial Home Launcher (section 6.2 & 6.3, F-08, R-17).
 * Two pages of active service & game tiles, top pill (list view, environments, layout),
 * and the two labelled buttons: "رتّب قدامي" (arrange in front of me) and "خروج" (exit).
 */
class LauncherOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    var onItemSelected: ((LauncherItem) -> Unit)? = null
    var onArrangeInFront: (() -> Unit)? = null
    var onOpenEnvironments: (() -> Unit)? = null
    var onExitLauncher: (() -> Unit)? = null

    private var currentPage = 0
    private var listMode = false
    private lateinit var gridContainer: GridLayout
    private lateinit var pageIndicator: TextView

    val items: List<LauncherItem> = listOf(
        // Page 1: Services
        LauncherItem("youtube", "YouTube", "▶", 0),
        LauncherItem("instagram", "Instagram", "◎", 0),
        LauncherItem("tiktok", "TikTok", "♪", 0),
        LauncherItem("browser", "Browser", "🌐", 0),
        LauncherItem("gallery", "Gallery", "🎞", 0),
        LauncherItem("open_url", "Open URL", "🔗", 0),
        // Page 2: Own games, remote PC, mirror, and browser game landing pages
        LauncherItem("game_backrooms", "Backrooms", "🚪", 1),
        LauncherItem("game_cubes", "مكعبات / Cubes", "🧊", 1),
        LauncherItem("game_island", "The Island", "🏰", 1),
        LauncherItem("remote_pc", "PC Screen", "💻", 1),
        LauncherItem("mirror_screen", "Mirror Screen", "📱", 1),
        LauncherItem("roblox_web", "Roblox (Web)", "🕹", 1),
        LauncherItem("crazygames_web", "CrazyGames (Web)", "🎮", 1),
    )

    init {
        orientation = VERTICAL
        setBackgroundColor(Color.argb(232, 13, 21, 36))
        setPadding(20, 16, 20, 16)
        buildChrome()
        renderPage()
    }

    fun switchPage(delta: Int) {
        currentPage = (currentPage + delta).coerceIn(0, 1)
        renderPage()
    }

    private fun buildChrome() {
        val topPill = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.argb(200, 26, 38, 60))
            setPadding(12, 8, 12, 8)
        }
        topPill.addView(makePillButton("List/Grid") {
            listMode = !listMode
            renderPage()
        })
        topPill.addView(makePillButton("Environments") {
            onOpenEnvironments?.invoke()
        })
        topPill.addView(makePillButton("◀") { switchPage(-1) })
        pageIndicator = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(12, 0, 12, 0)
        }
        topPill.addView(pageIndicator)
        topPill.addView(makePillButton("▶") { switchPage(1) })
        addView(topPill)

        gridContainer = GridLayout(context).apply {
            setPadding(0, 14, 0, 14)
        }
        addView(gridContainer)

        val bottomRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
        }
        val arrangeBtn = Button(context).apply {
            text = "رتّب قدامي"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(34, 96, 152))
            setOnClickListener { onArrangeInFront?.invoke() }
        }
        val exitBtn = Button(context).apply {
            text = "خروج"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(148, 42, 48))
            setOnClickListener { onExitLauncher?.invoke() }
        }
        val lp = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            setMargins(10, 4, 10, 4)
        }
        bottomRow.addView(arrangeBtn, lp)
        bottomRow.addView(exitBtn, lp)
        addView(bottomRow)
    }

    private fun renderPage() {
        gridContainer.removeAllViews()
        val pageItems = items.filter { it.page == currentPage }
        gridContainer.columnCount = if (listMode) 1 else 3
        pageIndicator.text = "Page ${currentPage + 1} / 2"

        for (item in pageItems) {
            val btn = Button(context).apply {
                text = "${item.iconGlyph}  ${item.label}"
                isAllCaps = false
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.rgb(28, 44, 70))
                textSize = 13f
                setPadding(16, 16, 16, 16)
                setOnClickListener { onItemSelected?.invoke(item) }
            }
            val glp = GridLayout.LayoutParams().apply {
                setMargins(8, 8, 8, 8)
                width = if (listMode) LayoutParams.MATCH_PARENT else 220
                height = LayoutParams.WRAP_CONTENT
            }
            gridContainer.addView(btn, glp)
        }
    }

    private fun makePillButton(label: String, onClick: () -> Unit): Button =
        Button(context).apply {
            text = label
            isAllCaps = false
            textSize = 12f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(40, 58, 88))
            val lp = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                setMargins(6, 0, 6, 0)
            }
            layoutParams = lp
            setOnClickListener { onClick() }
        }
}
