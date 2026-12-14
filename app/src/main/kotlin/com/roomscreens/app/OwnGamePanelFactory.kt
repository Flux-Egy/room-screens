package com.roomscreens.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.roomscreens.games.BackroomsGame
import com.roomscreens.games.CubesPuzzleGame
import com.roomscreens.games.IslandDefenseGame

/**
 * Interactive panel views for the three own games (sections 11.1 to 11.3, R-31 to R-33).
 * Every game responds to touch buttons, gaze dwell, and Bluetooth HID gamepad actions.
 */
object OwnGamePanelFactory {

    fun createBackroomsView(context: Context, game: BackroomsGame): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(66, 58, 26))
            setPadding(12, 8, 12, 8)
        }
        val hud = TextView(context).apply {
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.argb(200, 18, 26, 40))
            setPadding(12, 8, 12, 8)
            textSize = 14f
        }
        val counter = TextView(context).apply {
            setTextColor(Color.rgb(255, 224, 130))
            textSize = 13f
            setPadding(8, 4, 8, 4)
        }
        val canvasView = object : View(context) {
            private val wallPaint = Paint().apply { color = Color.rgb(196, 174, 86) }
            private val playerPaint = Paint().apply { color = Color.CYAN }
            private val lightPaint = Paint().apply { color = Color.YELLOW }
            private val blueBtnPaint = Paint().apply { color = Color.rgb(33, 150, 243) }
            private val lockerPaint = Paint().apply { color = Color.rgb(120, 130, 145) }
            private val pursuerPaint = Paint().apply { color = Color.RED }
            private val exitPaint = Paint().apply { color = Color.GREEN }

            override fun onDraw(canvas: Canvas) {
                canvas.drawColor(Color.rgb(88, 78, 34))
                val cols = 7
                val rows = 6
                val cw = width / cols.toFloat()
                val ch = height / rows.toFloat()
                for (x in 0 until cols) {
                    for (y in 0 until rows) {
                        canvas.drawRect(x * cw + 2, y * ch + 2, (x + 1) * cw - 2, (y + 1) * ch - 2, wallPaint)
                    }
                }
                fun drawCell(gx: Int, gy: Int, p: Paint) {
                    canvas.drawCircle((gx + 0.5f) * cw, (gy + 0.5f) * ch, minOf(cw, ch) * 0.32f, p)
                }
                drawCell(game.blueButtonPos.x, game.blueButtonPos.y, blueBtnPaint)
                drawCell(game.lockerPos.x, game.lockerPos.y, lockerPaint)
                if (game.phase == BackroomsGame.Phase.MAZE) {
                    for (l in game.remainingLights()) drawCell(l.x, l.y, lightPaint)
                    if (game.exitOpen) drawCell(game.exitPos.x, game.exitPos.y, exitPaint)
                    drawCell(game.pursuerPos.x, game.pursuerPos.y, pursuerPaint)
                }
                drawCell(game.playerPos.x, game.playerPos.y, playerPaint)
            }
        }
        fun refresh() {
            hud.text = game.primaryHudPill()
            counter.text = "${game.lightCounterText()}  |  Stamina: ${game.stamina}%  |  Locker: ${if (game.hidingInLocker) "HIDDEN" else "open"}"
            canvasView.invalidate()
        }
        val controls = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun btn(label: String, action: () -> Unit) = Button(context).apply {
            text = label
            isAllCaps = false
            setOnClickListener { action(); refresh() }
        }
        controls.addView(btn("◀") { game.move(-1, 0) })
        controls.addView(btn("▲") { game.move(0, -1) })
        controls.addView(btn("▼") { game.move(0, 1) })
        controls.addView(btn("▶") { game.move(1, 0) })
        controls.addView(btn("X / تفاعل") { game.pressConfirmX() })
        controls.addView(btn("إعادة") { game.reset() })

        root.addView(hud)
        root.addView(counter)
        root.addView(canvasView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(controls)
        refresh()
        return root
    }

    fun createCubesView(context: Context, game: CubesPuzzleGame, onProgressSaved: (Int) -> Unit): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(16, 26, 44))
            setPadding(12, 8, 12, 8)
        }
        val header = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 15f
        }
        val boardView = object : View(context) {
            private val gridPaint = Paint().apply {
                color = Color.argb(140, 180, 210, 240)
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            private val placedPaint = Paint().apply { color = Color.rgb(66, 165, 245) }
            private val ghostPaint = Paint().apply {
                color = Color.argb(180, 255, 255, 255)
            }
            override fun onDraw(canvas: Canvas) {
                canvas.drawColor(Color.rgb(12, 20, 34))
                val size = minOf(width, height) * 0.85f
                val ox = (width - size) / 2f
                val oy = (height - size) / 2f
                val cell = size / game.gridWidth
                val snap = game.snapshot()
                for (x in 0 until game.gridWidth) {
                    for (y in 0 until game.gridHeight) {
                        val l = ox + x * cell
                        val t = oy + y * cell
                        if (CubesPuzzleGame.Cell(x, y) in snap.placed) {
                            canvas.drawRect(l + 3, t + 3, l + cell - 3, t + cell - 3, placedPaint)
                        }
                        canvas.drawRect(l, t, l + cell, t + cell, gridPaint)
                    }
                }
                for (g in game.ghostPreviewCells()) {
                    if (g.x in 0 until game.gridWidth && g.y in 0 until game.gridHeight) {
                        val l = ox + g.x * cell
                        val t = oy + g.y * cell
                        canvas.drawRect(l + 6, t + 6, l + cell - 6, t + cell - 6, ghostPaint)
                    }
                }
            }
        }
        fun refresh() {
            header.text = "${game.gridTitle()} — ${game.levelTitle()} (Unlocked: ${game.unlockedLevel}/${game.totalLevels}) • L1/R1 Rotate"
            boardView.invalidate()
        }
        val toolbar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun btn(label: String, action: () -> Unit) = Button(context).apply {
            text = label
            isAllCaps = false
            textSize = 11f
            setOnClickListener {
                action()
                onProgressSaved(game.unlockedLevel)
                refresh()
            }
        }
        toolbar.addView(btn("◀") { game.moveCursor(-1, 0) })
        toolbar.addView(btn("▶") { game.moveCursor(1, 0) })
        toolbar.addView(btn("▲") { game.moveCursor(0, -1) })
        toolbar.addView(btn("▼") { game.moveCursor(0, 1) })
        toolbar.addView(btn("Place") {
            game.placePiece()
            if (game.isLevelComplete() && game.currentLevel < game.totalLevels) {
                game.startLevel(game.currentLevel + 1)
            }
        })
        toolbar.addView(btn("Rotate") { game.rotatePiece(true) })
        toolbar.addView(btn("Mirror") { game.mirrorPiece() })
        toolbar.addView(btn("Swap") { game.swapPiece() })
        toolbar.addView(btn("Undo") { game.undo() })
        toolbar.addView(btn("Redo") { game.redo() })
        toolbar.addView(btn("Hint") { game.requestHint(System.currentTimeMillis()) })

        root.addView(header)
        root.addView(boardView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(toolbar)
        refresh()
        return root
    }

    fun createIslandView(context: Context, game: IslandDefenseGame): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(14, 30, 48))
            setPadding(12, 8, 12, 8)
        }
        val hud = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 15f
        }
        val buildHeading = TextView(context).apply {
            text = game.buildMenuTitle()
            setTextColor(Color.rgb(255, 224, 130))
            textSize = 13f
        }
        val islandCanvas = object : View(context) {
            private val islandPaint = Paint().apply { color = Color.rgb(56, 142, 60) }
            private val corePaint = Paint().apply { color = Color.rgb(255, 213, 79) }
            private val bldPaint = Paint().apply { color = Color.rgb(144, 202, 249) }
            private val enemyPaint = Paint().apply { color = Color.rgb(255, 82, 82) }
            override fun onDraw(canvas: Canvas) {
                canvas.drawColor(if (game.timeOfDay == IslandDefenseGame.TimeOfDay.NIGHT) Color.rgb(6, 10, 26) else Color.rgb(34, 88, 146))
                val cx = width / 2f
                val cy = height / 2f
                canvas.drawOval(cx - 180f, cy - 80f, cx + 180f, cy + 80f, islandPaint)
                canvas.drawRect(cx - 24f, cy - 24f, cx + 24f, cy + 24f, corePaint)
                game.listBuildings().forEachIndexed { i, _ ->
                    val bx = cx - 120f + i * 48f
                    canvas.drawRect(bx - 12f, cy - 12f, bx + 12f, cy + 12f, bldPaint)
                }
                game.listEnemies().forEachIndexed { i, e ->
                    val ex = cx + 30f + e.distanceToCore * 35f
                    val ey = cy - 40f + (i % 3) * 35f
                    canvas.drawCircle(ex, ey, 14f, enemyPaint)
                }
            }
        }
        fun refresh() {
            hud.text = "${game.dayHudText()} | ${game.timeOfDay.name} | Core HP: ${game.coreHp} | Gold: ${game.gold} | Buildings: ${game.listBuildings().size} | Enemies: ${game.listEnemies().size}"
            islandCanvas.invalidate()
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun btn(label: String, action: () -> Unit) = Button(context).apply {
            text = label
            isAllCaps = false
            textSize = 11f
            setOnClickListener { action(); refresh() }
        }
        IslandDefenseGame.BuildingType.entries.forEach { bType ->
            row.addView(btn("${bType.arabicName} (${bType.cost})") {
                val nextSlot = (0..5).firstOrNull { slot -> game.listBuildings().none { it.slotIndex == slot } }
                if (nextSlot != null) game.buildAtSlot(nextSlot, bType)
            })
        }
        row.addView(btn("Night / Step") {
            if (game.timeOfDay == IslandDefenseGame.TimeOfDay.DAY) {
                game.startNightWave()
            } else if (game.timeOfDay == IslandDefenseGame.TimeOfDay.NIGHT) {
                game.stepNightTick()
            } else {
                game.reset()
            }
        })

        root.addView(hud)
        root.addView(buildHeading)
        root.addView(islandCanvas, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(row)
        refresh()
        return root
    }
}
