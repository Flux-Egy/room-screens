package com.roomscreens.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import com.roomscreens.games.BackroomsGame
import com.roomscreens.games.CubesPuzzleGame
import com.roomscreens.games.IslandDefenseGame

/**
 * Interactive panel views for the three own games in Modern Standard Arabic
 * with unified 48dp frosted pill bars and 20dp vector icons (zero Unicode glyph shortcuts).
 */
object OwnGamePanelFactory {

    private fun makeUnifiedIconButton(
        context: Context,
        @DrawableRes iconRes: Int,
        description: String,
        tintColor: Int = Color.WHITE,
        onClick: () -> Unit,
    ): ImageButton = ImageButton(context).apply {
        setImageResource(iconRes)
        setColorFilter(tintColor)
        scaleType = ImageView.ScaleType.FIT_CENTER
        contentDescription = description
        setBackgroundResource(R.drawable.bg_icon_slot_ripple)
        setPadding(context.dp(10), context.dp(10), context.dp(10), context.dp(10))
        layoutParams = LinearLayout.LayoutParams(context.dp(40), context.dp(40)).apply {
            setMargins(context.dp(2), 0, context.dp(2), 0)
        }
        setOnClickListener { onClick() }
    }

    private fun makeUnifiedPillContainer(context: Context): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundResource(R.drawable.bg_frosted_pill)
        setPadding(context.dp(8), context.dp(4), context.dp(8), context.dp(4))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            context.dp(48),
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = context.dp(4)
        }
    }

    private fun toMsaBackroomsHud(game: BackroomsGame): String = when (game.phase) {
        BackroomsGame.Phase.LOBBY -> if (game.playerPos == game.blueButtonPos) {
            "اضغط زر التأكيد للبدء"
        } else {
            "انتقل إلى الزر الأزرق"
        }
        BackroomsGame.Phase.MAZE -> if (game.hidingInLocker) {
            "الأضواء: ${game.collectedLights} من ٣  •  مختبئ"
        } else if (game.exitOpen) {
            "الأضواء: ${game.collectedLights} من ٣  •  تم فتح باب الخروج"
        } else {
            "الأضواء: ${game.collectedLights} من ٣  •  ابحث عن الأضواء الثلاثة"
        }
        BackroomsGame.Phase.ESCAPED -> "تم الهروب بنجاح"
        BackroomsGame.Phase.CAUGHT -> "أمسك بك الملاحق — اضغط للإعادة"
    }

    fun createBackroomsView(context: Context, game: BackroomsGame): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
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
                textSize = context.dpF(14)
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
            private val hudPillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(200, 32, 32, 36) }
            private val hudPillStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = context.dpF(1)
                color = Color.argb(100, 255, 255, 255)
            }
            private val hudTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = context.dpF(16)
                textAlign = Paint.Align.CENTER
            }

            override fun onDraw(canvas: Canvas) {
                val w = width.toFloat()
                val h = height.toFloat()
                if (w <= 0f || h <= 0f) return

                if (game.phase == BackroomsGame.Phase.LOBBY) {
                    canvas.drawRect(0f, 0f, w, h * 0.25f, ceilingPaint)
                    canvas.drawRect(w * 0.34f, h * 0.06f, w * 0.66f, h * 0.14f, lightTilePaint)
                    canvas.drawRect(0f, h * 0.25f, w, h * 0.78f, wallPaint)
                    canvas.drawRect(0f, h * 0.78f, w, h, wallTrimPaint)

                    val b1 = RectF(w * 0.04f, h * 0.28f, w * 0.34f, h * 0.62f)
                    canvas.drawRoundRect(b1, context.dpF(12), context.dpF(12), boardPaint)
                    canvas.drawText("الهروب من الممرات", b1.centerX(), b1.top + context.dpF(28), boardTextPaint)
                    canvas.drawText("اضغط زر البدء الأزرق", b1.centerX(), b1.top + context.dpF(54), boardTextPaint)

                    val b2 = RectF(w * 0.66f, h * 0.28f, w * 0.96f, h * 0.62f)
                    canvas.drawRoundRect(b2, context.dpF(12), context.dpF(12), boardPaint)
                    canvas.drawText("هدف المرحلة", b2.centerX(), b2.top + context.dpF(28), boardTextPaint)
                    canvas.drawText("اجمع ٣ أضواء ثم اخرج", b2.centerX(), b2.top + context.dpF(54), boardTextPaint)

                    canvas.drawRoundRect(RectF(w * 0.08f, h * 0.68f, w * 0.24f, h * 0.80f), 8f, 8f, sofaPaint)
                    canvas.drawRoundRect(RectF(w * 0.76f, h * 0.48f, w * 0.90f, h * 0.82f), 8f, 8f, lockerPaint)
                    val lockerPill = RectF(w * 0.68f, h * 0.38f, w * 0.96f, h * 0.46f)
                    canvas.drawRoundRect(lockerPill, context.dpF(16), context.dpF(16), hudPillBg)
                    canvas.drawText("يمكنك الاختباء بالخزانة", lockerPill.centerX(), lockerPill.centerY() + context.dpF(5), boardTextPaint)

                    canvas.drawRect(w * 0.45f, h * 0.56f, w * 0.55f, h * 0.82f, pedestalPaint)
                    canvas.drawOval(RectF(w * 0.455f, h * 0.52f, w * 0.545f, h * 0.58f), blueBtnPaint)
                } else {
                    canvas.drawColor(Color.rgb(66, 58, 28))
                    val cols = 7
                    val rows = 6
                    val gridTop = h * 0.16f
                    val gridH = h * 0.64f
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

                    val topPill = RectF(w * 0.16f, context.dpF(8), w * 0.84f, context.dpF(48))
                    canvas.drawRoundRect(topPill, context.dpF(20), context.dpF(20), hudPillBg)
                    canvas.drawRoundRect(topPill, context.dpF(20), context.dpF(20), hudPillStroke)
                    canvas.drawText("اجمع ثلاثة أضواء ثم ابحث عن باب الخروج", topPill.centerX(), topPill.centerY() + context.dpF(6), hudTextPaint)
                }

                val botPill = RectF(w * 0.22f, h - context.dpF(62), w * 0.78f, h - context.dpF(20))
                canvas.drawRoundRect(botPill, context.dpF(21), context.dpF(21), hudPillBg)
                canvas.drawRoundRect(botPill, context.dpF(21), context.dpF(21), hudPillStroke)
                canvas.drawText(toMsaBackroomsHud(game), botPill.centerX(), botPill.centerY() + context.dpF(6), hudTextPaint)

                val barW = w * 0.24f
                val barLeft = (w - barW) / 2f
                val barTop = h - context.dpF(12)
                val barBot = h - context.dpF(6)
                canvas.drawRoundRect(RectF(barLeft, barTop, barLeft + barW, barBot), 4f, 4f, hudPillBg)
                canvas.drawRoundRect(
                    RectF(barLeft, barTop, barLeft + barW * (game.stamina / 100f), barBot),
                    4f,
                    4f,
                    playerPaint,
                )
            }
        }

        val controls = makeUnifiedPillContainer(context)
        controls.layoutDirection = View.LAYOUT_DIRECTION_LTR
        controls.addView(makeUnifiedIconButton(context, R.drawable.ic_arrow_back, "يسار") { game.move(-1, 0); canvasView.invalidate() })
        controls.addView(makeUnifiedIconButton(context, R.drawable.ic_arrow_up, "أعلى") { game.move(0, -1); canvasView.invalidate() })
        controls.addView(makeUnifiedIconButton(context, R.drawable.ic_arrow_down, "أسفل") { game.move(0, 1); canvasView.invalidate() })
        controls.addView(makeUnifiedIconButton(context, R.drawable.ic_arrow_forward, "يمين") { game.move(1, 0); canvasView.invalidate() })
        controls.addView(
            Button(context).apply {
                text = "تفاعل"
                isAllCaps = false
                textSize = 16f
                setTextColor(Color.WHITE)
                setBackgroundResource(R.drawable.bg_frosted_pill)
                setPadding(context.dp(14), 0, context.dp(14), 0)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, context.dp(40)).apply {
                    setMargins(context.dp(4), 0, context.dp(4), 0)
                }
                setOnClickListener { game.pressConfirmX(); canvasView.invalidate() }
            },
        )
        controls.addView(makeUnifiedIconButton(context, R.drawable.ic_refresh, "إعادة البدء") { game.reset(); canvasView.invalidate() })

        root.addView(canvasView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(controls)
        return root
    }

    fun createCubesView(context: Context, game: CubesPuzzleGame, onProgressSaved: (Int) -> Unit): View {
        var showingLevelGrid = false
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(Color.TRANSPARENT)
        }
        val topInstruction = TextView(context).apply {
            text = "اختر قطعة وضعها في الشبكة، ودوّرها بأزرار التدوير"
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_frosted_pill)
            setPadding(context.dp(20), context.dp(8), context.dp(20), context.dp(8))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = context.dp(8)
            }
        }
        val lockDrawable = ContextCompat.getDrawable(context, R.drawable.ic_lock)?.mutate()

        val boardView = object : View(context) {
            private val gridFramePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(200, 255, 255, 255)
                style = Paint.Style.STROKE
                strokeWidth = context.dpF(2)
            }
            private val gridDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(140, 255, 255, 255) }
            private val placedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(74, 152, 232) }
            private val leftPiecePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(92, 164, 96) }
            private val rightPiecePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(208, 92, 82) }
            private val ghostFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(120, 255, 255, 255) }
            private val ghostStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = context.dpF(2)
            }
            private val levelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(200, 40, 40, 46) }
            private val levelCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(170, 96, 96, 104) }
            private val levelActivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(245, 255, 255, 255) }
            private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = context.dpF(16)
                textAlign = Paint.Align.CENTER
            }

            override fun onDraw(canvas: Canvas) {
                val w = width.toFloat()
                val h = height.toFloat()
                if (w <= 0f || h <= 0f) return

                if (showingLevelGrid) {
                    val box = RectF(w * 0.14f, h * 0.04f, w * 0.86f, h * 0.96f)
                    canvas.drawRoundRect(box, context.dpF(20), context.dpF(20), levelBgPaint)
                    canvas.drawRoundRect(box, context.dpF(20), context.dpF(20), gridFramePaint)
                    canvas.drawText(game.gridTitle(), box.centerX(), box.top + context.dpF(30), labelPaint)
                    val cols = 5
                    val rows = 4
                    val cw = (box.width() - context.dpF(40)) / cols
                    val ch = (box.height() - context.dpF(52)) / rows
                    for (i in 0 until game.totalLevels) {
                        val lvl = i + 1
                        val r = i / cols
                        val c = (cols - 1) - (i % cols)
                        val cx = box.left + context.dpF(20) + (c + 0.5f) * cw
                        val cy = box.top + context.dpF(44) + (r + 0.5f) * ch
                        val rad = minOf(cw, ch) * 0.34f
                        val isCur = lvl == game.currentLevel
                        canvas.drawCircle(cx, cy, rad, if (isCur) levelActivePaint else levelCirclePaint)
                        if (lvl > game.unlockedLevel && lvl > 18) {
                            lockDrawable?.let { ld ->
                                val hr = (rad * 0.48f).toInt()
                                ld.setTint(Color.WHITE)
                                ld.setBounds((cx - hr).toInt(), (cy - hr).toInt(), (cx + hr).toInt(), (cy + hr).toInt())
                                ld.draw(canvas)
                            }
                        } else {
                            labelPaint.color = if (isCur) Color.rgb(24, 24, 28) else Color.WHITE
                            canvas.drawText(lvl.toString(), cx, cy + context.dpF(6), labelPaint)
                        }
                    }
                    labelPaint.color = Color.WHITE
                    return
                }

                canvas.drawRect(w * 0.06f, h * 0.45f, w * 0.14f, h * 0.72f, leftPiecePaint)
                canvas.drawRect(w * 0.84f, h * 0.46f, w * 0.93f, h * 0.64f, rightPiecePaint)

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
                        canvas.drawCircle(l + cell * 0.5f, t + cell * 0.5f, context.dpF(2), gridDotPaint)
                        if (CubesPuzzleGame.Cell(x, y) in snap.placed) {
                            canvas.drawRect(l + 4, t + 4, l + cell - 4, t + cell - 4, placedPaint)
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
            textSize = 16f
            setPadding(context.dp(12), 0, context.dp(12), 0)
        }
        fun refresh() {
            levelChip.text = game.levelTitle()
            boardView.invalidate()
        }

        val toolbar = makeUnifiedPillContainer(context)
        fun act(action: () -> Unit) {
            action()
            onProgressSaved(game.unlockedLevel)
            refresh()
        }
        toolbar.addView(makeUnifiedIconButton(context, R.drawable.ic_apps_grid, "شبكة المراحل") { act { showingLevelGrid = !showingLevelGrid } })
        toolbar.addView(makeUnifiedIconButton(context, R.drawable.ic_swap, "تبديل القطعة") { act { game.swapPiece() } })
        toolbar.addView(makeUnifiedIconButton(context, R.drawable.ic_hint, "تلميح") { act { game.requestHint(System.currentTimeMillis()) } })
        toolbar.addView(makeUnifiedIconButton(context, R.drawable.ic_undo, "تراجع") { act { game.undo() } })
        toolbar.addView(makeUnifiedIconButton(context, R.drawable.ic_redo, "إعادة") { act { game.redo() } })
        toolbar.addView(makeUnifiedIconButton(context, R.drawable.ic_mirror_flip, "عكس القطعة") { act { game.mirrorPiece() } })
        toolbar.addView(makeUnifiedIconButton(context, R.drawable.ic_rotate, "تدوير القطعة") { act { game.rotatePiece(true) } })
        toolbar.addView(makeUnifiedIconButton(context, R.drawable.ic_arrow_back, "تحريك يسار") { act { game.moveCursor(-1, 0) } })
        toolbar.addView(makeUnifiedIconButton(context, R.drawable.ic_arrow_forward, "تحريك يمين") { act { game.moveCursor(1, 0) } })
        toolbar.addView(makeUnifiedIconButton(context, R.drawable.ic_arrow_up, "تحريك أعلى") { act { game.moveCursor(0, -1) } })
        toolbar.addView(makeUnifiedIconButton(context, R.drawable.ic_arrow_down, "تحريك أسفل") { act { game.moveCursor(0, 1) } })
        toolbar.addView(makeUnifiedIconButton(context, R.drawable.ic_check, "تثبيت القطعة") {
            act {
                game.placePiece()
                if (game.isLevelComplete() && game.currentLevel < game.totalLevels) {
                    game.startLevel(game.currentLevel + 1)
                }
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
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(Color.TRANSPARENT)
        }
        val dayPill = LinearLayout(context).apply {
            orientation = HORIZONTAL_GRAVITY_CENTER
            setBackgroundResource(R.drawable.bg_frosted_pill)
            setPadding(context.dp(18), context.dp(8), context.dp(18), context.dp(8))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = context.dp(8)
            }
        }
        val dayIcon = ImageView(context).apply {
            setImageResource(R.drawable.ic_sun)
            setColorFilter(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        val dayText = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(context.dp(8), 0, context.dp(8), 0)
        }
        dayPill.addView(dayIcon, LinearLayout.LayoutParams(context.dp(20), context.dp(20)))
        dayPill.addView(dayText)

        val buildHeading = TextView(context).apply {
            text = "ماذا تبني هنا؟  •  برج دفاع | جدار | منارة ضوء | فخ"
            setTextColor(Color.WHITE)
            textSize = 14f
            setBackgroundResource(R.drawable.bg_frosted_pill)
            setPadding(context.dp(18), context.dp(6), context.dp(18), context.dp(6))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = context.dp(6)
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
                val rx = context.dpF(110)
                val ry = context.dpF(42)
                canvas.drawOval(cx - rx, cy - ry + context.dpF(10), cx + rx, cy + ry + context.dpF(10), earthPaint)
                canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, grassPaint)
                val cHalf = context.dpF(14)
                canvas.drawRect(cx - cHalf, cy - cHalf, cx + cHalf, cy + cHalf, corePaint)
                game.listBuildings().forEachIndexed { i, _ ->
                    val bx = cx - context.dpF(70) + i * context.dpF(28)
                    canvas.drawRect(bx - context.dpF(7), cy - context.dpF(10), bx + context.dpF(7), cy + context.dpF(4), bldPaint)
                }
                game.listEnemies().forEachIndexed { i, e ->
                    val ex = cx + context.dpF(16) + e.distanceToCore * context.dpF(18)
                    val ey = cy - context.dpF(20) + (i % 3) * context.dpF(18)
                    canvas.drawCircle(ex, ey, context.dpF(8), enemyGlowPaint)
                }
            }
        }
        fun refresh() {
            dayText.text = "${game.dayHudText()} | صحة القلب: ${game.coreHp} | الذهب: ${game.gold}"
            dayIcon.setImageResource(
                if (game.timeOfDay == IslandDefenseGame.TimeOfDay.NIGHT) R.drawable.ic_stars else R.drawable.ic_sun,
            )
            islandCanvas.invalidate()
        }
        val row = makeUnifiedPillContainer(context)
        fun btn(label: String, action: () -> Unit) = Button(context).apply {
            text = label
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(context.dp(12), 0, context.dp(12), 0)
            setOnClickListener { action(); refresh() }
        }
        IslandDefenseGame.BuildingType.entries.forEach { bType ->
            row.addView(btn("${bType.arabicName} (${bType.cost})") {
                val nextSlot = (0..5).firstOrNull { slot -> game.listBuildings().none { it.slotIndex == slot } }
                if (nextSlot != null) game.buildAtSlot(nextSlot, bType)
            })
        }
        row.addView(btn("المرحلة التالية") {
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

    private const val HORIZONTAL_GRAVITY_CENTER = LinearLayout.HORIZONTAL
}
