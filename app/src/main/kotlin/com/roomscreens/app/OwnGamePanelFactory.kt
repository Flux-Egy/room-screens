package com.roomscreens.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.roomscreens.games.BackroomsGame
import com.roomscreens.games.CubesPuzzleGame
import com.roomscreens.games.IslandDefenseGame

/**
 * Interactive panel views for the three own games styled after the reference videos:
 *  - Backrooms (05.mp4 00:03-00:41): yellow lobby + ceiling tiles + black wall instruction boards +
 *    blue pedestal button + locker pill + bottom-centre frosted pill + white stamina bar.
 *  - Cubes / مكعبات (05.mp4 00:42-00:59): floating translucent level grid (18 numbered + 2 locks),
 *    transparent room-overlay playfield, wireframe cube, colored 3D blocks, white ghost preview,
 *    top instruction pill, and bottom frosted glass toolbar + circular X button.
 *  - The Island / الجزيرة (06.mp4 00:23-00:38): floating voxel island over transparent room view,
 *    top day-progress pill ("اليوم n"), floating build menu ("شنو تبني هنا؟"), bottom pill bar.
 */
object OwnGamePanelFactory {

    fun createBackroomsView(context: Context, game: BackroomsGame): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(52, 46, 22))
        }

        val canvasView = object : View(context) {
            private val wallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(186, 166, 92) }
            private val wallTrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(122, 108, 56) }
            private val ceilingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(164, 152, 118) }
            private val lightTilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(248, 246, 224) }
            private val boardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 16, 16, 18) }
            private val boardTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
                textAlign = Paint.Align.CENTER
            }
            private val pedestalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(32, 34, 38) }
            private val blueBtnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(38, 128, 242) }
            private val lockerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(88, 62, 38) }
            private val sofaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(66, 70, 78) }
            private val mazeCellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(174, 154, 78) }
            private val playerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 238, 128) }
            private val pursuerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(220, 44, 44) }
            private val exitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(76, 175, 80) }
            private val hudPillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(190, 32, 32, 36) }
            private val hudPillStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = Color.argb(100, 255, 255, 255)
            }
            private val hudTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 20f
                textAlign = Paint.Align.CENTER
            }

            override fun onDraw(canvas: Canvas) {
                val w = width.toFloat()
                val h = height.toFloat()
                if (w <= 0f || h <= 0f) return

                if (game.phase == BackroomsGame.Phase.LOBBY) {
                    // Ceiling & yellow lobby walls
                    canvas.drawRect(0f, 0f, w, h * 0.25f, ceilingPaint)
                    canvas.drawRect(w * 0.34f, h * 0.06f, w * 0.66f, h * 0.14f, lightTilePaint)
                    canvas.drawRect(0f, h * 0.25f, w, h * 0.78f, wallPaint)
                    canvas.drawRect(0f, h * 0.78f, w, h, wallTrimPaint)

                    // Left in-world black instruction board
                    val b1 = RectF(w * 0.05f, h * 0.30f, w * 0.31f, h * 0.62f)
                    canvas.drawRoundRect(b1, 14f, 14f, boardPaint)
                    canvas.drawText("الهروب من الظل", b1.centerX(), b1.top + 34f, boardTextPaint)
                    canvas.drawText("اضغط زر البدء الأزرق", b1.centerX(), b1.top + 66f, boardTextPaint)

                    // Right in-world black instruction board
                    val b2 = RectF(w * 0.69f, h * 0.30f, w * 0.95f, h * 0.62f)
                    canvas.drawRoundRect(b2, 14f, 14f, boardPaint)
                    canvas.drawText("آخر مرة", b2.centerX(), b2.top + 34f, boardTextPaint)
                    canvas.drawText("اجمع ٣ أضواء واهرب", b2.centerX(), b2.top + 66f, boardTextPaint)

                    // Sofa & Locker hints matching 05.mp4 00:06-00:08
                    canvas.drawRoundRect(RectF(w * 0.08f, h * 0.68f, w * 0.24f, h * 0.80f), 8f, 8f, sofaPaint)
                    canvas.drawRoundRect(RectF(w * 0.76f, h * 0.48f, w * 0.90f, h * 0.82f), 8f, 8f, lockerPaint)
                    val lockerPill = RectF(w * 0.72f, h * 0.40f, w * 0.94f, h * 0.46f)
                    canvas.drawRoundRect(lockerPill, 16f, 16f, hudPillBg)
                    canvas.drawText("جرّب تختفي بالخزانة", lockerPill.centerX(), lockerPill.centerY() + 6f, boardTextPaint)

                    // Pedestal + Blue Start Button in centre
                    canvas.drawRect(w * 0.45f, h * 0.56f, w * 0.55f, h * 0.82f, pedestalPaint)
                    canvas.drawOval(RectF(w * 0.455f, h * 0.52f, w * 0.545f, h * 0.58f), blueBtnPaint)
                } else {
                    canvas.drawColor(Color.rgb(66, 58, 28))
                    val cols = 7
                    val rows = 6
                    val gridTop = h * 0.16f
                    val gridH = h * 0.66f
                    val cw = (w * 0.72f) / cols
                    val ox = w * 0.14f
                    val ch = gridH / rows
                    for (x in 0 until cols) {
                        for (y in 0 until rows) {
                            canvas.drawRect(ox + x * cw + 2, gridTop + y * ch + 2, ox + (x + 1) * cw - 2, gridTop + (y + 1) * ch - 2, mazeCellPaint)
                        }
                    }
                    fun drawCell(gx: Int, gy: Int, p: Paint) {
                        canvas.drawCircle(ox + (gx + 0.5f) * cw, gridTop + (gy + 0.5f) * ch, minOf(cw, ch) * 0.30f, p)
                    }
                    drawCell(game.lockerPos.x, game.lockerPos.y, lockerPaint)
                    for (l in game.remainingLights()) drawCell(l.x, l.y, orbPaint)
                    if (game.exitOpen) drawCell(game.exitPos.x, game.exitPos.y, exitPaint)
                    drawCell(game.pursuerPos.x, game.pursuerPos.y, pursuerPaint)
                    drawCell(game.playerPos.x, game.playerPos.y, playerPaint)

                    // Top-centre frosted instruction pill (05.mp4 00:20)
                    val topPill = RectF(w * 0.20f, 12f, w * 0.80f, 52f)
                    canvas.drawRoundRect(topPill, 20f, 20f, hudPillBg)
                    canvas.drawRoundRect(topPill, 20f, 20f, hudPillStroke)
                    canvas.drawText("اجمع ثلاث أضواء، وبعدين دوّر على باب الخروج", topPill.centerX(), topPill.centerY() + 7f, hudTextPaint)
                }

                // In-world bottom-centre frosted HUD pill + white stamina bar (05.mp4 00:03-00:35)
                val bottomText = if (game.phase == BackroomsGame.Phase.MAZE) {
                    "${game.lightCounterText()}  •  ${if (game.hidingInLocker) "مختبئ" else if (game.exitOpen) "الباب انفتح" else "تحرّك"}"
                } else {
                    game.primaryHudPill()
                }
                val botPill = RectF(w * 0.28f, h - 62f, w * 0.72f, h - 22f)
                canvas.drawRoundRect(botPill, 20f, 20f, hudPillBg)
                canvas.drawRoundRect(botPill, 20f, 20f, hudPillStroke)
                canvas.drawText(bottomText, botPill.centerX(), botPill.centerY() + 7f, hudTextPaint)

                // Thin bottom-centre white stamina progress bar (05.mp4 00:34)
                val barW = w * 0.22f
                val barLeft = (w - barW) / 2f
                canvas.drawRoundRect(RectF(barLeft, h - 14f, barLeft + barW, h - 8f), 4f, 4f, hudPillBg)
                canvas.drawRoundRect(
                    RectF(barLeft, h - 14f, barLeft + barW * (game.stamina / 100f), h - 8f),
                    4f,
                    4f,
                    playerPaint,
                )
            }
        }

        val controls = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(165, 24, 24, 28))
            setPadding(4, 2, 4, 2)
        }
        fun btn(label: String, action: () -> Unit) = Button(context).apply {
            text = label
            isAllCaps = false
            textSize = 11f
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_frosted_pill)
            setOnClickListener { action(); canvasView.invalidate() }
        }
        controls.addView(btn("◀") { game.move(-1, 0) })
        controls.addView(btn("▲") { game.move(0, -1) })
        controls.addView(btn("▼") { game.move(0, 1) })
        controls.addView(btn("▶") { game.move(1, 0) })
        controls.addView(btn("X / تفاعل") { game.pressConfirmX() })
        controls.addView(btn("إعادة") { game.reset() })

        root.addView(canvasView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(controls)
        return root
    }

    fun createCubesView(context: Context, game: CubesPuzzleGame, onProgressSaved: (Int) -> Unit): View {
        var showingLevelGrid = false
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
        }
        val topInstruction = TextView(context).apply {
            text = "شيل قطعة وحطها بالرقعة. دوّرها بـ L1 و R1"
            setTextColor(Color.WHITE)
            textSize = 12f
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_frosted_pill)
            setPadding(20, 6, 20, 6)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = 6
            }
        }
        val boardView = object : View(context) {
            private val gridFramePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(200, 255, 255, 255)
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            private val gridDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(140, 255, 255, 255) }
            private val placedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(74, 152, 232) }
            private val leftPiecePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(92, 164, 96) }
            private val rightPiecePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(208, 92, 82) }
            private val ghostFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(120, 255, 255, 255) }
            private val ghostStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            private val levelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(190, 48, 48, 54) }
            private val levelCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(170, 96, 96, 104) }
            private val levelActivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(245, 255, 255, 255) }
            private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
                textAlign = Paint.Align.CENTER
            }

            override fun onDraw(canvas: Canvas) {
                val w = width.toFloat()
                val h = height.toFloat()
                if (w <= 0f || h <= 0f) return

                if (showingLevelGrid) {
                    val box = RectF(w * 0.14f, h * 0.06f, w * 0.86f, h * 0.94f)
                    canvas.drawRoundRect(box, 28f, 28f, levelBgPaint)
                    canvas.drawRoundRect(box, 28f, 28f, gridFramePaint)
                    canvas.drawText(game.gridTitle(), box.centerX(), box.top + 34f, labelPaint)
                    val labels = game.levelGridLabels()
                    val cols = 5
                    val rows = 4
                    val cw = (box.width() - 60f) / cols
                    val ch = (box.height() - 64f) / rows
                    for (i in labels.indices) {
                        val r = i / cols
                        val c = (cols - 1) - (i % cols) // RTL 1..20
                        val cx = box.left + 30f + (c + 0.5f) * cw
                        val cy = box.top + 52f + (r + 0.5f) * ch
                        val rad = minOf(cw, ch) * 0.34f
                        val isCur = (i + 1) == game.currentLevel
                        canvas.drawCircle(cx, cy, rad, if (isCur) levelActivePaint else levelCirclePaint)
                        labelPaint.color = if (isCur) Color.rgb(24, 24, 28) else Color.WHITE
                        canvas.drawText(labels[i], cx, cy + 6f, labelPaint)
                    }
                    labelPaint.color = Color.WHITE
                    return
                }

                // Floating green & coral-red side pieces matching 05.mp4 00:44
                canvas.drawRect(w * 0.06f, h * 0.45f, w * 0.14f, h * 0.72f, leftPiecePaint)
                canvas.drawRect(w * 0.84f, h * 0.46f, w * 0.93f, h * 0.64f, rightPiecePaint)

                // Transparent wireframe grid box in centre
                val size = minOf(w, h) * 0.68f
                val ox = (w - size) / 2f
                val oy = (h - size) / 2f
                val cell = size / game.gridWidth
                canvas.drawRect(ox, oy, ox + size, oy + size, gridFramePaint)
                val snap = game.snapshot()
                for (x in 0 until game.gridWidth) {
                    for (y in 0 until game.gridHeight) {
                        val l = ox + x * cell
                        val t = oy + y * cell
                        canvas.drawCircle(l + cell * 0.5f, t + cell * 0.5f, 3f, gridDotPaint)
                        if (CubesPuzzleGame.Cell(x, y) in snap.placed) {
                            canvas.drawRect(l + 3, t + 3, l + cell - 3, t + cell - 3, placedPaint)
                        }
                    }
                }
                for (g in game.ghostPreviewCells()) {
                    if (g.x in 0 until game.gridWidth && g.y in 0 until game.gridHeight) {
                        val l = ox + g.x * cell
                        val t = oy + g.y * cell
                        canvas.drawRect(l + 4, t + 4, l + cell - 4, t + cell - 4, ghostFillPaint)
                        canvas.drawRect(l + 4, t + 4, l + cell - 4, t + cell - 4, ghostStrokePaint)
                    }
                }
            }
        }

        val levelChip = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 11f
            setPadding(10, 0, 10, 0)
        }
        fun refresh() {
            levelChip.text = game.levelTitle()
            boardView.invalidate()
        }

        val toolbar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_frosted_pill)
            setPadding(10, 4, 10, 4)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = 6
            }
        }
        fun btn(label: String, action: () -> Unit) = Button(context).apply {
            text = label
            isAllCaps = false
            textSize = 11f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(8, 2, 8, 2)
            minWidth = 34
            setOnClickListener {
                action()
                onProgressSaved(game.unlockedLevel)
                refresh()
            }
        }
        toolbar.addView(btn("⊞") { showingLevelGrid = !showingLevelGrid })
        toolbar.addView(btn("⇄") { game.swapPiece() })
        toolbar.addView(btn("💡") { game.requestHint(System.currentTimeMillis()) })
        toolbar.addView(btn("↶") { game.undo() })
        toolbar.addView(btn("↷") { game.redo() })
        toolbar.addView(btn("⇆") { game.mirrorPiece() })
        toolbar.addView(btn("↻") { game.rotatePiece(true) })
        toolbar.addView(btn("◀") { game.moveCursor(-1, 0) })
        toolbar.addView(btn("▶") { game.moveCursor(1, 0) })
        toolbar.addView(btn("▲") { game.moveCursor(0, -1) })
        toolbar.addView(btn("▼") { game.moveCursor(0, 1) })
        toolbar.addView(btn("✓") {
            game.placePiece()
            if (game.isLevelComplete() && game.currentLevel < game.totalLevels) {
                game.startLevel(game.currentLevel + 1)
            }
        })
        toolbar.addView(levelChip)

        root.addView(topInstruction)
        root.addView(boardView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(toolbar)
        refresh()
        return root
    }

    fun createIslandView(context: Context, game: IslandDefenseGame): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
        }
        val dayPill = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 12f
            setBackgroundResource(R.drawable.bg_frosted_pill)
            setPadding(18, 5, 18, 5)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = 6
            }
        }
        val buildHeading = TextView(context).apply {
            text = "${game.buildMenuTitle()}  •  برج دفاع | جدار | منارة ضوء | فخ"
            setTextColor(Color.WHITE)
            textSize = 11f
            setBackgroundResource(R.drawable.bg_frosted_pill)
            setPadding(16, 4, 16, 4)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = 4
            }
        }
        val islandCanvas = object : View(context) {
            private val earthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(104, 72, 48) }
            private val grassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(74, 152, 68) }
            private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 224, 120) }
            private val bldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(220, 228, 236) }
            private val enemyGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(138, 102, 255) }
            override fun onDraw(canvas: Canvas) {
                val cx = width / 2f
                val cy = height / 2f
                if (game.timeOfDay == IslandDefenseGame.TimeOfDay.NIGHT) {
                    canvas.drawColor(Color.argb(140, 8, 10, 18))
                }
                // Floating voxel island platform over live room
                canvas.drawOval(cx - 170f, cy - 58f, cx + 170f, cy + 78f, earthPaint)
                canvas.drawOval(cx - 170f, cy - 72f, cx + 170f, cy + 62f, grassPaint)
                canvas.drawRect(cx - 20f, cy - 26f, cx + 20f, cy + 14f, corePaint)
                game.listBuildings().forEachIndexed { i, _ ->
                    val bx = cx - 110f + i * 44f
                    canvas.drawRect(bx - 10f, cy - 16f, bx + 10f, cy + 4f, bldPaint)
                }
                game.listEnemies().forEachIndexed { i, e ->
                    val ex = cx + 24f + e.distanceToCore * 32f
                    val ey = cy - 34f + (i % 3) * 30f
                    canvas.drawCircle(ex, ey, 12f, enemyGlowPaint)
                }
            }
        }
        fun refresh() {
            dayPill.text = "☀ ${game.dayHudText()} | Core: ${game.coreHp} | Gold: ${game.gold}"
            islandCanvas.invalidate()
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_frosted_pill)
            setPadding(8, 3, 8, 3)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = 6
            }
        }
        fun btn(label: String, action: () -> Unit) = Button(context).apply {
            text = label
            isAllCaps = false
            textSize = 11f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { action(); refresh() }
        }
        IslandDefenseGame.BuildingType.entries.forEach { bType ->
            row.addView(btn("${bType.arabicName} (${bType.cost})") {
                val nextSlot = (0..5).firstOrNull { slot -> game.listBuildings().none { it.slotIndex == slot } }
                if (nextSlot != null) game.buildAtSlot(nextSlot, bType)
            })
        }
        row.addView(btn("الجزيرة / التالي") {
            when (game.timeOfDay) {
                IslandDefenseGame.TimeOfDay.DAY -> game.startNightWave()
                IslandDefenseGame.TimeOfDay.NIGHT -> game.stepNightTick()
                IslandDefenseGame.TimeOfDay.GAME_OVER -> game.reset()
            }
        })

        root.addView(dayPill)
        root.addView(buildHeading)
        root.addView(islandCanvas, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(row)
        refresh()
        return root
    }
}
