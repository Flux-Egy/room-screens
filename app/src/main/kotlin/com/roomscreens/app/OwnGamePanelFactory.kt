package com.roomscreens.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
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
import kotlin.math.hypot

/**
 * Interactive dark-glass spatial panel views for the three built-in games in Modern Standard Arabic.
 * Designed for comfortable touch controls in both 3D offscreen panels and fullscreen focus view
 * with crisp contrast and zero Unicode/emoji glyphs.
 */
object OwnGamePanelFactory {

    private val SURFACE_DARK = Color.rgb(20, 23, 32)
    private val CARD_DARK = Color.rgb(28, 33, 46)

    private fun makeGlassBackground(context: Context, fillColor: Int, strokeColor: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = context.dpF(radiusDp)
            setColor(fillColor)
            setStroke(context.dp(1), strokeColor)
        }

    private fun makeUnifiedIconButton(
        context: Context,
        @DrawableRes iconRes: Int,
        description: String,
        tintColor: Int = Color.WHITE,
        accentFill: Int? = null,
        onClick: () -> Unit,
    ): ImageButton = ImageButton(context).apply {
        setImageResource(iconRes)
        setColorFilter(tintColor)
        scaleType = ImageView.ScaleType.FIT_CENTER
        contentDescription = description
        if (accentFill != null) {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentFill)
                setStroke(context.dp(1), Color.argb(120, 255, 255, 255))
            }
        } else {
            setBackgroundResource(R.drawable.bg_icon_slot_ripple)
        }
        setPadding(context.dp(9), context.dp(9), context.dp(9), context.dp(9))
        layoutParams = LinearLayout.LayoutParams(context.dp(40), context.dp(40)).apply {
            setMargins(context.dp(3), 0, context.dp(3), 0)
        }
        setOnClickListener { onClick() }
    }

    private fun makeUnifiedPillContainer(context: Context): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = makeGlassBackground(context, Color.argb(215, 26, 31, 44), Color.argb(65, 255, 255, 255), 999)
        setPadding(context.dp(8), context.dp(4), context.dp(8), context.dp(4))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            context.dp(46),
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = context.dp(6)
        }
    }

    private fun toMsaBackroomsHud(game: BackroomsGame): String = when (game.phase) {
        BackroomsGame.Phase.LOBBY -> if (game.playerPos == game.blueButtonPos) {
            "اضغط زر التفاعل للبدء"
        } else {
            "انتقل إلى الزر الأزرق"
        }
        BackroomsGame.Phase.MAZE -> if (game.hidingInLocker) {
            "الأضواء: ${game.collectedLights} من ٣  •  مختبئ"
        } else if (game.exitOpen) {
            "الأضواء: ${game.collectedLights} من ٣  •  باب الخروج مفتوح"
        } else {
            "الأضواء: ${game.collectedLights} من ٣  •  ابحث عن الأضواء"
        }
        BackroomsGame.Phase.ESCAPED -> "تم الهروب بنجاح"
        BackroomsGame.Phase.CAUGHT -> "أمسك بك الملاحق — اضغط للإعادة"
    }

    fun createBackroomsView(context: Context, game: BackroomsGame): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(SURFACE_DARK)
            setPadding(context.dp(8), context.dp(8), context.dp(8), context.dp(6))
        }

        val canvasView = object : View(context) {
            private val wallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(186, 166, 92) }
            private val wallTrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(112, 98, 52) }
            private val ceilingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(154, 142, 108) }
            private val lightTilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(248, 246, 224) }
            private val boardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(230, 18, 22, 30) }
            private val boardTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = context.dpF(13)
                textAlign = Paint.Align.CENTER
            }
            private val pedestalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(32, 36, 46) }
            private val blueBtnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(41, 182, 246) }
            private val lockerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(92, 66, 42) }
            private val sofaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(66, 72, 84) }
            private val mazeCellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(174, 154, 78) }
            private val playerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 238, 128) }
            private val pursuerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(229, 57, 53) }
            private val exitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(102, 187, 106) }
            private val hudPillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(215, 20, 24, 34) }
            private val hudPillStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = context.dpF(1)
                color = Color.argb(95, 255, 255, 255)
            }
            private val hudTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = context.dpF(15)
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

                    val b1 = RectF(w * 0.04f, h * 0.28f, w * 0.36f, h * 0.60f)
                    canvas.drawRoundRect(b1, context.dpF(12), context.dpF(12), boardPaint)
                    canvas.drawText("الهروب من الممرات", b1.centerX(), b1.top + context.dpF(26), boardTextPaint)
                    canvas.drawText("اضغط زر البدء الأزرق", b1.centerX(), b1.top + context.dpF(50), boardTextPaint)

                    val b2 = RectF(w * 0.64f, h * 0.28f, w * 0.96f, h * 0.60f)
                    canvas.drawRoundRect(b2, context.dpF(12), context.dpF(12), boardPaint)
                    canvas.drawText("هدف المرحلة", b2.centerX(), b2.top + context.dpF(26), boardTextPaint)
                    canvas.drawText("اجمع ٣ أضواء للخروج", b2.centerX(), b2.top + context.dpF(50), boardTextPaint)

                    canvas.drawRoundRect(RectF(w * 0.08f, h * 0.68f, w * 0.24f, h * 0.80f), 8f, 8f, sofaPaint)
                    canvas.drawRoundRect(RectF(w * 0.76f, h * 0.50f, w * 0.90f, h * 0.82f), 8f, 8f, lockerPaint)

                    canvas.drawRect(w * 0.45f, h * 0.56f, w * 0.55f, h * 0.82f, pedestalPaint)
                    canvas.drawOval(RectF(w * 0.455f, h * 0.52f, w * 0.545f, h * 0.58f), blueBtnPaint)
                } else {
                    canvas.drawColor(Color.rgb(52, 46, 26))
                    val cols = 7
                    val rows = 6
                    val gridTop = h * 0.16f
                    val gridH = h * 0.64f
                    val cw = (w * 0.76f) / cols
                    val ox = w * 0.12f
                    val ch = gridH / rows
                    for (x in 0 until cols) {
                        for (y in 0 until rows) {
                            canvas.drawRoundRect(
                                RectF(ox + x * cw + 3, gridTop + y * ch + 3, ox + (x + 1) * cw - 3, gridTop + (y + 1) * ch - 3),
                                6f,
                                6f,
                                mazeCellPaint,
                            )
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

                    val topPill = RectF(w * 0.10f, context.dpF(8), w * 0.90f, context.dpF(44))
                    canvas.drawRoundRect(topPill, context.dpF(18), context.dpF(18), hudPillBg)
                    canvas.drawRoundRect(topPill, context.dpF(18), context.dpF(18), hudPillStroke)
                    canvas.drawText("اجمع ٣ أضواء ثم اتجه لباب الخروج", topPill.centerX(), topPill.centerY() + context.dpF(5), hudTextPaint)
                }

                val botPill = RectF(w * 0.12f, h - context.dpF(58), w * 0.88f, h - context.dpF(18))
                canvas.drawRoundRect(botPill, context.dpF(20), context.dpF(20), hudPillBg)
                canvas.drawRoundRect(botPill, context.dpF(20), context.dpF(20), hudPillStroke)
                canvas.drawText(toMsaBackroomsHud(game), botPill.centerX(), botPill.centerY() + context.dpF(5), hudTextPaint)

                val barW = w * 0.28f
                val barLeft = (w - barW) / 2f
                val barTop = h - context.dpF(10)
                val barBot = h - context.dpF(4)
                canvas.drawRoundRect(RectF(barLeft, barTop, barLeft + barW, barBot), 4f, 4f, hudPillBg)
                canvas.drawRoundRect(
                    RectF(barLeft, barTop, barLeft + barW * (game.stamina / 100f), barBot),
                    4f,
                    4f,
                    blueBtnPaint,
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
                textSize = 15f
                setTextColor(Color.WHITE)
                background = makeGlassBackground(context, Color.rgb(30, 136, 229), Color.argb(110, 255, 255, 255), 999)
                setPadding(context.dp(14), 0, context.dp(14), 0)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, context.dp(38)).apply {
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

    @SuppressLint("ClickableViewAccessibility")
    fun createCubesView(context: Context, game: CubesPuzzleGame, onProgressSaved: (Int) -> Unit): View {
        var showingLevelGrid = false
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(SURFACE_DARK)
            setPadding(context.dp(12), context.dp(10), context.dp(12), context.dp(8))
        }

        // Sleek dark-glass header bar
        val headerBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = makeGlassBackground(context, Color.argb(200, 28, 34, 48), Color.argb(55, 255, 255, 255), 999)
            setPadding(context.dp(14), context.dp(6), context.dp(14), context.dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                bottomMargin = context.dp(6)
            }
        }
        val titleIcon = ImageView(context).apply {
            setImageResource(R.drawable.ic_cube)
            setColorFilter(Color.rgb(79, 195, 247))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        val titleText = TextView(context).apply {
            text = "مكعبات"
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(context.dp(8), 0, context.dp(8), 0)
            paint.isFakeBoldText = true
        }
        val spacer = View(context)
        val levelChip = TextView(context).apply {
            setTextColor(Color.rgb(158, 226, 255))
            textSize = 14f
            background = makeGlassBackground(context, Color.argb(70, 38, 198, 218), Color.argb(100, 79, 195, 247), 999)
            setPadding(context.dp(12), context.dp(3), context.dp(12), context.dp(3))
        }
        headerBar.addView(titleIcon, LinearLayout.LayoutParams(context.dp(20), context.dp(20)))
        headerBar.addView(titleText)
        headerBar.addView(spacer, LinearLayout.LayoutParams(0, 1, 1f))
        headerBar.addView(levelChip)

        val lockDrawable = ContextCompat.getDrawable(context, R.drawable.ic_lock)?.mutate()

        lateinit var refreshUi: () -> Unit

        val boardView = object : View(context) {
            private var lastGridOx = 0f
            private var lastGridOy = 0f
            private var lastCellSize = 1f
            private var lastBox = RectF()

            private val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CARD_DARK }
            private val cardStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(75, 255, 255, 255)
                style = Paint.Style.STROKE
                strokeWidth = context.dpF(1)
            }
            private val cellSlotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(38, 46, 66) }
            private val cellDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(90, 176, 196, 224) }
            private val placedBasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(2, 136, 209) }
            private val placedTopPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(79, 195, 247) }
            private val placedSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(90, 255, 255, 255) }
            private val leftPiecePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(67, 160, 71) }
            private val rightPiecePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(239, 83, 80) }
            private val ghostFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(110, 128, 216, 255) }
            private val ghostStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(128, 216, 255)
                style = Paint.Style.STROKE
                strokeWidth = context.dpF(2)
            }
            private val levelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 24, 29, 42) }
            private val levelCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(46, 54, 74) }
            private val levelActivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(79, 195, 247) }
            private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = context.dpF(15)
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }
            private val subLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(162, 176, 198)
                textSize = context.dpF(12)
                textAlign = Paint.Align.CENTER
            }

            private fun draw3DCubeCell(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, base: Paint, top: Paint) {
                val rad = context.dpF(6)
                val bevel = context.dpF(3)
                canvas.drawRoundRect(RectF(l, t, r, b), rad, rad, base)
                canvas.drawRoundRect(RectF(l, t, r, b - bevel), rad, rad, top)
                canvas.drawRoundRect(RectF(l + bevel, t + bevel * 0.7f, r - bevel, t + bevel * 1.9f), rad * 0.5f, rad * 0.5f, placedSheenPaint)
            }

            override fun onDraw(canvas: Canvas) {
                val w = width.toFloat()
                val h = height.toFloat()
                if (w <= 0f || h <= 0f) return

                if (showingLevelGrid) {
                    lastBox = RectF(w * 0.06f, h * 0.04f, w * 0.94f, h * 0.96f)
                    canvas.drawRoundRect(lastBox, context.dpF(18), context.dpF(18), levelBgPaint)
                    canvas.drawRoundRect(lastBox, context.dpF(18), context.dpF(18), cardStrokePaint)
                    canvas.drawText(game.gridTitle(), lastBox.centerX(), lastBox.top + context.dpF(28), labelPaint)
                    val cols = 5
                    val rows = 4
                    val cw = (lastBox.width() - context.dpF(28)) / cols
                    val ch = (lastBox.height() - context.dpF(48)) / rows
                    for (i in 0 until game.totalLevels) {
                        val lvl = i + 1
                        val r = i / cols
                        val c = (cols - 1) - (i % cols)
                        val cx = lastBox.left + context.dpF(14) + (c + 0.5f) * cw
                        val cy = lastBox.top + context.dpF(42) + (r + 0.5f) * ch
                        val rad = minOf(cw, ch) * 0.36f
                        val isCur = lvl == game.currentLevel
                        canvas.drawCircle(cx, cy, rad, if (isCur) levelActivePaint else levelCirclePaint)
                        if (lvl > game.unlockedLevel && lvl > 18) {
                            lockDrawable?.let { ld ->
                                val hr = (rad * 0.48f).toInt()
                                ld.setTint(Color.rgb(180, 192, 212))
                                ld.setBounds((cx - hr).toInt(), (cy - hr).toInt(), (cx + hr).toInt(), (cy + hr).toInt())
                                ld.draw(canvas)
                            }
                        } else {
                            labelPaint.color = if (isCur) Color.rgb(18, 22, 32) else Color.WHITE
                            canvas.drawText(lvl.toString(), cx, cy + context.dpF(5), labelPaint)
                        }
                    }
                    labelPaint.color = Color.WHITE
                    return
                }

                // Elevated dark-glass puzzle board container
                val boardPad = context.dpF(12)
                val maxGrid = minOf(w * 0.72f, h * 0.82f)
                val ox = (w - maxGrid) / 2f
                val oy = (h - maxGrid) / 2f
                val cell = maxGrid / game.gridWidth
                lastGridOx = ox
                lastGridOy = oy
                lastCellSize = cell

                val boardCard = RectF(ox - boardPad, oy - boardPad, ox + maxGrid + boardPad, oy + maxGrid + boardPad)
                cardFillPaint.shader = LinearGradient(
                    boardCard.left,
                    boardCard.top,
                    boardCard.right,
                    boardCard.bottom,
                    Color.rgb(32, 39, 56),
                    Color.rgb(22, 27, 40),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRoundRect(boardCard, context.dpF(18), context.dpF(18), cardFillPaint)
                canvas.drawRoundRect(boardCard, context.dpF(18), context.dpF(18), cardStrokePaint)

                // Decorative side piece previews if horizontal space allows
                if (ox > context.dpF(44)) {
                    val trayW = minOf(context.dpF(24), (ox - boardPad) * 0.52f)
                    val leftX = (ox - boardPad - trayW) / 2f
                    draw3DCubeCell(canvas, leftX, h * 0.36f, leftX + trayW, h * 0.64f, leftPiecePaint, leftPiecePaint)
                    val rightX = ox + maxGrid + boardPad + (w - (ox + maxGrid + boardPad) - trayW) / 2f
                    draw3DCubeCell(canvas, rightX, h * 0.40f, rightX + trayW, h * 0.60f, rightPiecePaint, rightPiecePaint)
                }

                val snap = game.snapshot()
                val gap = context.dpF(3)
                for (x in 0 until game.gridWidth) {
                    for (y in 0 until game.gridHeight) {
                        val l = ox + x * cell + gap
                        val t = oy + y * cell + gap
                        val r = ox + (x + 1) * cell - gap
                        val b = oy + (y + 1) * cell - gap
                        canvas.drawRoundRect(RectF(l, t, r, b), context.dpF(6), context.dpF(6), cellSlotPaint)
                        canvas.drawCircle((l + r) * 0.5f, (t + b) * 0.5f, context.dpF(2), cellDotPaint)
                        if (CubesPuzzleGame.Cell(x, y) in snap.placed) {
                            draw3DCubeCell(canvas, l, t, r, b, placedBasePaint, placedTopPaint)
                        }
                    }
                }
                for (g in game.ghostPreviewCells()) {
                    if (g.x in 0 until game.gridWidth && g.y in 0 until game.gridHeight) {
                        val l = ox + g.x * cell + gap
                        val t = oy + g.y * cell + gap
                        val r = ox + (g.x + 1) * cell - gap
                        val b = oy + (g.y + 1) * cell - gap
                        val rect = RectF(l, t, r, b)
                        canvas.drawRoundRect(rect, context.dpF(6), context.dpF(6), ghostFillPaint)
                        canvas.drawRoundRect(rect, context.dpF(6), context.dpF(6), ghostStrokePaint)
                    }
                }
                if (oy > context.dpF(24)) {
                    canvas.drawText("المس أي مربع للتحريك أو التثبيت", w * 0.5f, oy - boardPad - context.dpF(6), subLabelPaint)
                }
            }

            override fun onTouchEvent(event: MotionEvent): Boolean {
                if (event.action != MotionEvent.ACTION_UP) return true
                if (showingLevelGrid) {
                    val cols = 5
                    val rows = 4
                    val cw = (lastBox.width() - context.dpF(28)) / cols
                    val ch = (lastBox.height() - context.dpF(48)) / rows
                    for (i in 0 until game.totalLevels) {
                        val lvl = i + 1
                        val r = i / cols
                        val c = (cols - 1) - (i % cols)
                        val cx = lastBox.left + context.dpF(14) + (c + 0.5f) * cw
                        val cy = lastBox.top + context.dpF(42) + (r + 0.5f) * ch
                        if (hypot((event.x - cx).toDouble(), (event.y - cy).toDouble()) <= minOf(cw, ch) * 0.46) {
                            if (lvl <= game.unlockedLevel || lvl <= 18) {
                                game.startLevel(lvl)
                                showingLevelGrid = false
                                onProgressSaved(game.unlockedLevel)
                                refreshUi()
                            }
                            return true
                        }
                    }
                    return true
                }

                val gx = ((event.x - lastGridOx) / lastCellSize).toInt()
                val gy = ((event.y - lastGridOy) / lastCellSize).toInt()
                if (gx in 0 until game.gridWidth && gy in 0 until game.gridHeight) {
                    val snap = game.snapshot()
                    if (snap.cursorX == gx && snap.cursorY == gy) {
                        game.placePiece()
                        if (game.isLevelComplete() && game.currentLevel < game.totalLevels) {
                            game.startLevel(game.currentLevel + 1)
                        }
                    } else {
                        game.moveCursor(gx - snap.cursorX, gy - snap.cursorY)
                    }
                    onProgressSaved(game.unlockedLevel)
                    refreshUi()
                }
                return true
            }
        }

        refreshUi = {
            levelChip.text = game.levelTitle()
            boardView.invalidate()
        }

        fun act(action: () -> Unit) {
            action()
            onProgressSaved(game.unlockedLevel)
            refreshUi()
        }

        // Row 1: Primary movement + rotate + place (6 ergonomic buttons — zero clipping!)
        val primaryBar = makeUnifiedPillContainer(context).apply {
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }
        primaryBar.addView(makeUnifiedIconButton(context, R.drawable.ic_arrow_back, "تحريك يسار") { act { game.moveCursor(-1, 0) } })
        primaryBar.addView(makeUnifiedIconButton(context, R.drawable.ic_arrow_up, "تحريك أعلى") { act { game.moveCursor(0, -1) } })
        primaryBar.addView(makeUnifiedIconButton(context, R.drawable.ic_arrow_down, "تحريك أسفل") { act { game.moveCursor(0, 1) } })
        primaryBar.addView(makeUnifiedIconButton(context, R.drawable.ic_arrow_forward, "تحريك يمين") { act { game.moveCursor(1, 0) } })
        primaryBar.addView(makeUnifiedIconButton(context, R.drawable.ic_rotate, "تدوير القطعة") { act { game.rotatePiece(true) } })
        primaryBar.addView(
            makeUnifiedIconButton(
                context,
                R.drawable.ic_check,
                "تثبيت القطعة",
                tintColor = Color.rgb(16, 22, 32),
                accentFill = Color.rgb(79, 195, 247),
            ) {
                act {
                    game.placePiece()
                    if (game.isLevelComplete() && game.currentLevel < game.totalLevels) {
                        game.startLevel(game.currentLevel + 1)
                    }
                }
            },
        )

        // Row 2: Secondary puzzle tools (6 buttons)
        val toolsBar = makeUnifiedPillContainer(context)
        toolsBar.addView(makeUnifiedIconButton(context, R.drawable.ic_apps_grid, "شبكة المراحل") { act { showingLevelGrid = !showingLevelGrid } })
        toolsBar.addView(makeUnifiedIconButton(context, R.drawable.ic_swap, "تبديل القطعة") { act { game.swapPiece() } })
        toolsBar.addView(makeUnifiedIconButton(context, R.drawable.ic_mirror_flip, "عكس القطعة") { act { game.mirrorPiece() } })
        toolsBar.addView(makeUnifiedIconButton(context, R.drawable.ic_undo, "تراجع") { act { game.undo() } })
        toolsBar.addView(makeUnifiedIconButton(context, R.drawable.ic_redo, "إعادة") { act { game.redo() } })
        toolsBar.addView(makeUnifiedIconButton(context, R.drawable.ic_hint, "تلميح", tintColor = Color.rgb(255, 213, 79)) { act { game.requestHint(System.currentTimeMillis()) } })

        root.addView(headerBar)
        root.addView(boardView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(primaryBar)
        root.addView(toolsBar)
        refreshUi()
        return root
    }

    fun createIslandView(context: Context, game: IslandDefenseGame): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(SURFACE_DARK)
            setPadding(context.dp(10), context.dp(8), context.dp(10), context.dp(8))
        }
        val dayPill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = makeGlassBackground(context, Color.argb(215, 28, 34, 48), Color.argb(65, 255, 255, 255), 999)
            setPadding(context.dp(16), context.dp(7), context.dp(16), context.dp(7))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = context.dp(4)
            }
        }
        val dayIcon = ImageView(context).apply {
            setImageResource(R.drawable.ic_sun)
            setColorFilter(Color.rgb(255, 213, 79))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        val dayText = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 15f
            setPadding(context.dp(8), 0, context.dp(8), 0)
        }
        dayPill.addView(dayIcon, LinearLayout.LayoutParams(context.dp(20), context.dp(20)))
        dayPill.addView(dayText)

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
                    canvas.drawColor(Color.argb(150, 8, 12, 24))
                }
                val rx = minOf(width * 0.40f, context.dpF(120))
                val ry = rx * 0.40f
                canvas.drawOval(cx - rx, cy - ry + context.dpF(10), cx + rx, cy + ry + context.dpF(10), earthPaint)
                canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, grassPaint)
                val cHalf = context.dpF(14)
                canvas.drawRoundRect(RectF(cx - cHalf, cy - cHalf, cx + cHalf, cy + cHalf), 6f, 6f, corePaint)
                game.listBuildings().forEachIndexed { i, _ ->
                    val bx = cx - rx * 0.65f + i * context.dpF(26)
                    canvas.drawRoundRect(RectF(bx - context.dpF(7), cy - context.dpF(10), bx + context.dpF(7), cy + context.dpF(4)), 4f, 4f, bldPaint)
                }
                game.listEnemies().forEachIndexed { i, e ->
                    val ex = cx + context.dpF(16) + e.distanceToCore * context.dpF(16)
                    val ey = cy - context.dpF(20) + (i % 3) * context.dpF(18)
                    canvas.drawCircle(ex, ey, context.dpF(8), enemyGlowPaint)
                }
            }
        }
        fun refresh() {
            dayText.text = "${game.dayHudText()}  •  القلب: ${game.coreHp}  •  الذهب: ${game.gold}"
            dayIcon.setImageResource(
                if (game.timeOfDay == IslandDefenseGame.TimeOfDay.NIGHT) R.drawable.ic_stars else R.drawable.ic_sun,
            )
            islandCanvas.invalidate()
        }

        fun pillBtn(label: String, accent: Boolean = false, action: () -> Unit) = Button(context).apply {
            text = label
            isAllCaps = false
            textSize = 14f
            setTextColor(if (accent) Color.rgb(16, 22, 32) else Color.WHITE)
            background = if (accent) {
                makeGlassBackground(context, Color.rgb(79, 195, 247), Color.WHITE, 999)
            } else {
                makeGlassBackground(context, Color.argb(190, 34, 42, 60), Color.argb(70, 255, 255, 255), 999)
            }
            setPadding(context.dp(12), 0, context.dp(12), 0)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, context.dp(38)).apply {
                setMargins(context.dp(4), context.dp(2), context.dp(4), context.dp(2))
            }
            setOnClickListener { action(); refresh() }
        }

        val buildRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        IslandDefenseGame.BuildingType.entries.forEach { bType ->
            buildRow.addView(pillBtn("${bType.arabicName} (${bType.cost})") {
                val nextSlot = (0..5).firstOrNull { slot -> game.listBuildings().none { it.slotIndex == slot } }
                if (nextSlot != null) game.buildAtSlot(nextSlot, bType)
            })
        }

        val phaseRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, context.dp(6), 0, 0)
        }
        phaseRow.addView(pillBtn("المرحلة التالية", accent = true) {
            when (game.timeOfDay) {
                IslandDefenseGame.TimeOfDay.DAY -> game.startNightWave()
                IslandDefenseGame.TimeOfDay.NIGHT -> game.stepNightTick()
                IslandDefenseGame.TimeOfDay.GAME_OVER -> game.reset()
            }
        })

        root.addView(dayPill)
        root.addView(islandCanvas, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(buildRow)
        root.addView(phaseRow)
        refresh()
        return root
    }
}
