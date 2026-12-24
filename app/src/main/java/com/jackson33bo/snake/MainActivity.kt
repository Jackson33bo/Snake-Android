package com.jackson33bo.snake

import android.app.Activity
import android.content.Context
import android.graphics.*
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.random.Random

class MainActivity : Activity() {
    private lateinit var gameView: GameView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        gameView = GameView(this)
        setContentView(gameView)
    }

    override fun onPause() {
        super.onPause()
        if (::gameView.isInitialized) gameView.pauseFromLifecycle()
    }
}

class GameView(context: Context) : View(context) {
    private enum class State { START, PLAYING, PAUSED, GAME_OVER }
    private enum class Dir { UP, DOWN, LEFT, RIGHT }

    private val handler = Handler(Looper.getMainLooper())
    private val prefs = context.getSharedPreferences("snake_prefs", Context.MODE_PRIVATE)

    private var state = State.START
    private var dir = Dir.RIGHT
    private var nextDir = Dir.RIGHT
    private var snake = ArrayDeque<Point>()
    private var food = Point(5, 5)
    private var score = 0
    private var highScore = prefs.getInt("high_score", 0)
    private var cell = 40f
    private var originX = 0f
    private var originY = 0f
    private var cols = 20
    private var rows = 20
    private var tickMs = 180L

    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L

    private val bgPaint = Paint().apply { color = Color.parseColor("#0B0F14") }
    private val gridPaint = Paint().apply { color = Color.parseColor("#16202A"); style = Paint.Style.STROKE; strokeWidth = 2f }
    private val snakePaint = Paint().apply { color = Color.parseColor("#39FF88") }
    private val snakeHeadPaint = Paint().apply { color = Color.parseColor("#7CFFB2") }
    private val snakeGlow = Paint().apply { color = Color.parseColor("#39FF88"); maskFilter = BlurMaskFilter(18f, BlurMaskFilter.Blur.NORMAL) }
    private val foodPaint = Paint().apply { color = Color.parseColor("#FF3B5C") }
    private val foodGlow = Paint().apply { color = Color.parseColor("#FF3B5C"); maskFilter = BlurMaskFilter(20f, BlurMaskFilter.Blur.NORMAL) }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER }
    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#9ADFB5"); textAlign = Paint.Align.CENTER }
    private val panelPaint = Paint().apply { color = Color.parseColor("#CC111821") }
    private val btnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1B2A22"); style = Paint.Style.FILL }
    private val btnStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#39FF88"); style = Paint.Style.STROKE; strokeWidth = 3f }
    private val btnText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E8FFF1"); textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
    private val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E8FFF1"); textAlign = Paint.Align.LEFT; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
    private val scoreRight = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#7CFFB2"); textAlign = Paint.Align.RIGHT; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }

    private val loop = object : Runnable {
        override fun run() {
            if (state == State.PLAYING) {
                update()
                invalidate()
                handler.postDelayed(this, tickMs)
            }
        }
    }

    init { setLayerType(LAYER_TYPE_SOFTWARE, null) }

    private fun resetGame() {
        dir = Dir.RIGHT
        nextDir = Dir.RIGHT
        snake.clear()
        val startX = (cols / 2).coerceAtLeast(3)
        val startY = (rows / 2).coerceAtLeast(3)
        snake.add(Point(startX, startY))
        snake.add(Point(startX - 1, startY))
        snake.add(Point(startX - 2, startY))
        score = 0
        tickMs = 180L
        spawnFood()
    }

    private fun spawnFood() {
        var p: Point
        var tries = 0
        do {
            p = Point(Random.nextInt(cols.coerceAtLeast(1)), Random.nextInt(rows.coerceAtLeast(1)))
            tries++
        } while (tries < 500 && snake.any { it.x == p.x && it.y == p.y })
        food = p
    }

    private fun startGame() {
        ensureBoard()
        resetGame()
        state = State.PLAYING
        handler.removeCallbacks(loop)
        handler.postDelayed(loop, tickMs)
        invalidate()
    }

    fun pauseFromLifecycle() {
        if (state == State.PLAYING) {
            state = State.PAUSED
            handler.removeCallbacks(loop)
            invalidate()
        }
    }

    private fun togglePause() {
        if (state == State.PLAYING) {
            state = State.PAUSED
            handler.removeCallbacks(loop)
        } else if (state == State.PAUSED) {
            state = State.PLAYING
            handler.removeCallbacks(loop)
            handler.postDelayed(loop, tickMs)
        }
        invalidate()
    }

    private fun ensureBoard() {
        val topHud = dp(90f)
        val bottomPad = dp(190f)
        val boardW = width.toFloat() - dp(24f)
        val boardH = height.toFloat() - topHud - bottomPad
        val size = minOf(boardW, boardH)
        cell = (size / 20f).coerceAtLeast(dp(12f))
        cols = (boardW / cell).toInt().coerceAtLeast(12)
        rows = (boardH / cell).toInt().coerceAtLeast(12)
        val actualW = cols * cell
        val actualH = rows * cell
        originX = (width - actualW) / 2f
        originY = topHud + (boardH - actualH) / 2f
    }

    private fun update() {
        dir = nextDir
        val head = snake.firstOrNull() ?: return
        val nh = Point(head.x, head.y)
        when (dir) {
            Dir.UP -> nh.y--
            Dir.DOWN -> nh.y++
            Dir.LEFT -> nh.x--
            Dir.RIGHT -> nh.x++
        }
        if (nh.x < 0 || nh.y < 0 || nh.x >= cols || nh.y >= rows) { gameOver(); return }
        if (snake.any { it.x == nh.x && it.y == nh.y }) { gameOver(); return }
        snake.addFirst(nh)
        if (nh.x == food.x && nh.y == food.y) {
            score += 10
            if (score > highScore) {
                highScore = score
                prefs.edit().putInt("high_score", highScore).apply()
            }
            if (tickMs > 70L) tickMs -= 4L
            spawnFood()
        } else {
            snake.removeLast()
        }
    }

    private fun gameOver() {
        state = State.GAME_OVER
        handler.removeCallbacks(loop)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        ensureBoard()

        drawHud(canvas)
        drawBoard(canvas)
        if (snake.isEmpty() && state == State.START) {
            // preview snake
            val sx = cols / 2
            val sy = rows / 2
            snake = ArrayDeque(listOf(Point(sx, sy), Point(sx - 1, sy), Point(sx - 2, sy)))
            spawnFood()
        }
        drawSnake(canvas)
        drawFood(canvas)
        drawControls(canvas)

        when (state) {
            State.START -> drawOverlay(canvas, "SNAKE", "Clásico, rápido y neón", "TOCAR PARA JUGAR")
            State.PAUSED -> drawOverlay(canvas, "PAUSA", "Respira y vuelve al juego", "TOCAR PARA CONTINUAR")
            State.GAME_OVER -> drawOverlay(canvas, "GAME OVER", "Puntuación: $score  ·  Récord: $highScore", "TOCAR PARA REINTENTAR")
            State.PLAYING -> {}
        }
    }

    private fun drawHud(canvas: Canvas) {
        scorePaint.textSize = dp(22f)
        scoreRight.textSize = dp(18f)
        canvas.drawText("SCORE $score", dp(16f), dp(40f), scorePaint)
        canvas.drawText("BEST $highScore", width - dp(16f), dp(40f), scoreRight)
        val hint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#6FAE89"); textAlign = Paint.Align.LEFT; textSize = dp(12f) }
        canvas.drawText("Desliza o usa los botones", dp(16f), dp(62f), hint)
        val r = RectF(width - dp(86f), dp(48f), width - dp(16f), dp(78f))
        drawButton(canvas, r, if (state == State.PLAYING) "PAUSA" else "PLAY", dp(12f))
    }

    private fun drawBoard(canvas: Canvas) {
        val boardRect = RectF(originX, originY, originX + cols * cell, originY + rows * cell)
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#39FF88"); style = Paint.Style.STROKE; strokeWidth = dp(2f) }
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#224433"); style = Paint.Style.STROKE; strokeWidth = dp(8f); maskFilter = BlurMaskFilter(12f, BlurMaskFilter.Blur.NORMAL) }
        canvas.drawRoundRect(boardRect, dp(10f), dp(10f), glow)
        canvas.drawRoundRect(boardRect, dp(10f), dp(10f), border)
        for (i in 0..cols) {
            val x = originX + i * cell
            canvas.drawLine(x, originY, x, originY + rows * cell, gridPaint)
        }
        for (j in 0..rows) {
            val y = originY + j * cell
            canvas.drawLine(originX, y, originX + cols * cell, y, gridPaint)
        }
    }

    private fun drawSnake(canvas: Canvas) {
        snake.forEachIndexed { index, p ->
            val left = originX + p.x * cell + cell * 0.08f
            val top = originY + p.y * cell + cell * 0.08f
            val right = left + cell * 0.84f
            val bottom = top + cell * 0.84f
            val rect = RectF(left, top, right, bottom)
            if (index == 0) {
                canvas.drawRoundRect(rect, cell * 0.25f, cell * 0.25f, snakeGlow)
                canvas.drawRoundRect(rect, cell * 0.25f, cell * 0.25f, snakeHeadPaint)
                val eyePaint = Paint().apply { color = Color.parseColor("#0B0F14") }
                val cx = (left + right) / 2
                val cy = (top + bottom) / 2
                val e = cell * 0.08f
                when (dir) {
                    Dir.RIGHT -> { canvas.drawCircle(cx + cell*0.12f, cy - cell*0.12f, e, eyePaint); canvas.drawCircle(cx + cell*0.12f, cy + cell*0.12f, e, eyePaint) }
                    Dir.LEFT -> { canvas.drawCircle(cx - cell*0.12f, cy - cell*0.12f, e, eyePaint); canvas.drawCircle(cx - cell*0.12f, cy + cell*0.12f, e, eyePaint) }
                    Dir.UP -> { canvas.drawCircle(cx - cell*0.12f, cy - cell*0.12f, e, eyePaint); canvas.drawCircle(cx + cell*0.12f, cy - cell*0.12f, e, eyePaint) }
                    Dir.DOWN -> { canvas.drawCircle(cx - cell*0.12f, cy + cell*0.12f, e, eyePaint); canvas.drawCircle(cx + cell*0.12f, cy + cell*0.12f, e, eyePaint) }
                }
            } else {
                val alpha = (220 - index * 3).coerceIn(90, 220)
                snakePaint.alpha = alpha
                canvas.drawRoundRect(rect, cell * 0.22f, cell * 0.22f, snakePaint)
            }
        }
        snakePaint.alpha = 255
    }

    private fun drawFood(canvas: Canvas) {
        val cx = originX + food.x * cell + cell / 2f
        val cy = originY + food.y * cell + cell / 2f
        val r = cell * 0.32f
        canvas.drawCircle(cx, cy, r * 1.4f, foodGlow)
        canvas.drawCircle(cx, cy, r, foodPaint)
        val leaf = Paint().apply { color = Color.parseColor("#7CFFB2") }
        canvas.drawCircle(cx + r*0.35f, cy - r*0.75f, r*0.25f, leaf)
    }

    private fun drawControls(canvas: Canvas) {
        val baseY = height - dp(150f)
        val size = dp(62f)
        val gap = dp(10f)
        val cx = width / 2f
        drawButton(canvas, RectF(cx - size/2, baseY, cx + size/2, baseY + size), "▲", dp(24f))
        drawButton(canvas, RectF(cx - size/2, baseY + size + gap + size + gap, cx + size/2, baseY + size + gap + size + gap + size), "▼", dp(24f))
        drawButton(canvas, RectF(cx - size - gap - size/2, baseY + size + gap, cx - size - gap + size/2, baseY + size + gap + size), "◀", dp(22f))
        drawButton(canvas, RectF(cx + gap + size/2, baseY + size + gap, cx + gap + size/2 + size, baseY + size + gap + size), "▶", dp(22f))
    }

    private fun drawButton(canvas: Canvas, r: RectF, label: String, textSize: Float) {
        canvas.drawRoundRect(r, dp(16f), dp(16f), btnPaint)
        canvas.drawRoundRect(r, dp(16f), dp(16f), btnStroke)
        btnText.textSize = textSize
        val fm = btnText.fontMetrics
        val ty = r.centerY() - (fm.ascent + fm.descent) / 2
        canvas.drawText(label, r.centerX(), ty, btnText)
    }

    private fun drawOverlay(canvas: Canvas, title: String, subtitle: String, cta: String) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), panelPaint)
        textPaint.textSize = dp(44f)
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textPaint.color = Color.parseColor("#7CFFB2")
        canvas.drawText(title, width / 2f, height * 0.38f, textPaint)

        subTextPaint.textSize = dp(16f)
        subTextPaint.color = Color.parseColor("#CFEFDA")
        canvas.drawText(subtitle, width / 2f, height * 0.38f + dp(40f), subTextPaint)

        val btn = RectF(width*0.18f, height*0.50f, width*0.82f, height*0.50f + dp(58f))
        val glow = Paint().apply { color = Color.parseColor("#2A6B4A"); maskFilter = BlurMaskFilter(16f, BlurMaskFilter.Blur.NORMAL) }
        canvas.drawRoundRect(btn, dp(18f), dp(18f), glow)
        drawButton(canvas, btn, cta, dp(16f))

        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#88BFA0"); textAlign = Paint.Align.CENTER; textSize = dp(13f) }
        canvas.drawText("Récord: $highScore", width/2f, height*0.50f + dp(95f), small)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.action) {
            MotionEvent.ACTION_DOWN -> { downX = x; downY = y; downTime = System.currentTimeMillis(); return true }
            MotionEvent.ACTION_UP -> {
                val dx = x - downX
                val dy = y - downY
                val dt = System.currentTimeMillis() - downTime

                val pauseRect = RectF(width - dp(86f), dp(48f), width - dp(16f), dp(78f))
                if (pauseRect.contains(x, y)) { if (state == State.PLAYING || state == State.PAUSED) togglePause(); return true }

                val baseY = height - dp(150f)
                val size = dp(62f)
                val gap = dp(10f)
                val cx = width / 2f
                val up = RectF(cx - size/2, baseY, cx + size/2, baseY + size)
                val down = RectF(cx - size/2, baseY + size + gap + size + gap, cx + size/2, baseY + size + gap + size + gap + size)
                val left = RectF(cx - size - gap - size/2, baseY + size + gap, cx - size - gap + size/2, baseY + size + gap + size)
                val right = RectF(cx + gap + size/2, baseY + size + gap, cx + gap + size/2 + size, baseY + size + gap + size)

                if (state == State.PLAYING) {
                    when {
                        up.contains(x,y) -> setDir(Dir.UP)
                        down.contains(x,y) -> setDir(Dir.DOWN)
                        left.contains(x,y) -> setDir(Dir.LEFT)
                        right.contains(x,y) -> setDir(Dir.RIGHT)
                        abs(dx) > abs(dy) && abs(dx) > dp(30f) -> if (dx > 0) setDir(Dir.RIGHT) else setDir(Dir.LEFT)
                        abs(dy) > abs(dx) && abs(dy) > dp(30f) -> if (dy > 0) setDir(Dir.DOWN) else setDir(Dir.UP)
                    }
                }

                if (dt < 800) {
                    when (state) {
                        State.START -> { if (abs(dx) < dp(20f) && abs(dy) < dp(20f)) startGame() }
                        State.PAUSED -> { if (abs(dx) < dp(20f) && abs(dy) < dp(20f)) togglePause() }
                        State.GAME_OVER -> { if (abs(dx) < dp(20f) && abs(dy) < dp(20f)) startGame() }
                        State.PLAYING -> {}
                    }
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun setDir(newDir: Dir) {
        val opposite = (dir == Dir.UP && newDir == Dir.DOWN) ||
                (dir == Dir.DOWN && newDir == Dir.UP) ||
                (dir == Dir.LEFT && newDir == Dir.RIGHT) ||
                (dir == Dir.RIGHT && newDir == Dir.LEFT)
        if (!opposite) nextDir = newDir
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
}
