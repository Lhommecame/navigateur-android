package com.lhommecame.browserlc

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

object Hue {
    // Rotation de teinte : permet d'adapter les images violettes à la couleur du thème
    fun matrix(deg: Float): ColorMatrix {
        val a = Math.toRadians(deg.toDouble())
        val c = Math.cos(a).toFloat()
        val s = Math.sin(a).toFloat()
        val lr = 0.213f
        val lg = 0.715f
        val lb = 0.072f
        return ColorMatrix(
            floatArrayOf(
                lr + c * (1 - lr) - s * lr, lg - c * lg - s * lg, lb - c * lb + s * (1 - lb), 0f, 0f,
                lr - c * lr + s * 0.143f, lg + c * (1 - lg) + s * 0.140f, lb - c * lb - s * 0.283f, 0f, 0f,
                lr - c * lr - s * (1 - lr), lg - c * lg + s * lg, lb + c * (1 - lb) + s * lb, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }
}

/** Bannière d'accueil animée : zoom lent, halo qui respire, courbes lumineuses et particules. */
class HeroView(
    context: Context,
    private val base: Bitmap,
    private val glow: Bitmap,
    private val glowBox: RectF,
    hueDeg: Float,
    private val accent: Int
) : View(context) {

    private val density = resources.displayMetrics.density
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val dst = RectF()
    private val gdst = RectF()
    private var phase = 0f
    private val count = 26
    private val px = FloatArray(count)
    private val py = FloatArray(count)
    private val ps = FloatArray(count)
    private val pk = IntArray(count)
    private val po = FloatArray(count)
    private val animator = ValueAnimator.ofFloat(0f, 1f)

    init {
        val filter = ColorMatrixColorFilter(Hue.matrix(hueDeg))
        bmpPaint.colorFilter = filter
        glowPaint.colorFilter = filter
        glowPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        wavePaint.style = Paint.Style.STROKE
        wavePaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        val rnd = Random(7)
        for (i in 0 until count) {
            px[i] = rnd.nextFloat()
            py[i] = rnd.nextFloat()
            ps[i] = 0.8f + rnd.nextFloat() * 1.8f
            pk[i] = 1 + rnd.nextInt(3)
            po[i] = rnd.nextFloat()
        }
        dotPaint.color = blend(accent, 0xFFFFFFFF.toInt(), 0.55f)
        animator.duration = 12000
        animator.repeatCount = ValueAnimator.INFINITE
        animator.interpolator = LinearInterpolator()
        animator.addUpdateListener {
            phase = it.animatedValue as Float
            if (isShown) invalidate()
        }
    }

    private fun blend(a: Int, b: Int, f: Float): Int {
        val r = ((a shr 16 and 0xFF) * (1 - f) + (b shr 16 and 0xFF) * f).toInt()
        val g = ((a shr 8 and 0xFF) * (1 - f) + (b shr 8 and 0xFF) * f).toInt()
        val bl = ((a and 0xFF) * (1 - f) + (b and 0xFF) * f).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }

    fun startAnim() {
        if (!animator.isStarted) animator.start() else if (animator.isPaused) animator.resume()
    }

    fun pauseAnim() {
        if (animator.isRunning) animator.pause()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startAnim()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = (w.toFloat() * base.height / base.width).toInt()
        setMeasuredDimension(w, h)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val c0 = accent and 0x00FFFFFF
        val shader = LinearGradient(
            0f, 0f, w.toFloat(), 0f,
            intArrayOf(c0, accent, accent, c0),
            floatArrayOf(0f, 0.3f, 0.7f, 1f),
            Shader.TileMode.CLAMP
        )
        wavePaint.shader = shader
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val k = w / base.width
        val twoPi = (2.0 * PI).toFloat()

        // Image de fond : zoom lent + halo central qui respire
        val zoom = 1.035f + 0.025f * sin(twoPi * phase * 2f)
        canvas.save()
        canvas.scale(zoom, zoom, w / 2f, h / 2f)
        dst.set(0f, 0f, w, h)
        canvas.drawBitmap(base, null, dst, bmpPaint)
        val pulse = 0.5f + 0.5f * sin(twoPi * phase * 4f)
        glowPaint.alpha = (255 * (0.10f + 0.55f * pulse)).toInt()
        gdst.set(glowBox.left * k, glowBox.top * k, glowBox.right * k, glowBox.bottom * k)
        canvas.drawBitmap(glow, null, gdst, glowPaint)
        canvas.restore()

        // Courbes lumineuses qui ondulent
        for (i in 0 until 3) {
            val baseY = h * (0.70f + 0.09f * i)
            val amp = h * (0.045f + 0.012f * i)
            val freq = 1.2f + 0.35f * i
            val dir = if (i % 2 == 0) 1f else -1f
            val mult = (1 + i % 2).toFloat()
            path.reset()
            var x = 0f
            while (x <= w) {
                val y = baseY + amp * sin(twoPi * (x / w * freq + dir * phase * mult))
                if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                x += 12f
            }
            wavePaint.strokeWidth = 6f * density
            wavePaint.alpha = 38
            canvas.drawPath(path, wavePaint)
            wavePaint.strokeWidth = 1.5f * density
            wavePaint.alpha = 170
            canvas.drawPath(path, wavePaint)
        }

        // Particules lumineuses qui montent doucement
        for (i in 0 until count) {
            val spd = pk[i].toFloat()
            var y = py[i] - phase * spd
            y -= floor(y)
            val x = px[i] + 0.03f * sin(twoPi * (phase * spd + po[i]))
            val tw = 0.5f + 0.5f * sin(twoPi * (phase * (2 + i % 3) + po[i]))
            dotPaint.alpha = (60 + 160 * tw).toInt()
            canvas.drawCircle(x * w, y * h, ps[i] * density, dotPaint)
        }
    }
}

/** Fond animé du mode privé : rubans lumineux qui ondulent lentement. */
class WavesView(context: Context, private val accent: Int) : View(context) {

    private val density = resources.displayMetrics.density
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val midPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thinPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private var phase = 0f
    private val animator = ValueAnimator.ofFloat(0f, 1f)

    // centre vertical, amplitude, fréquence, sens, vitesse
    private val ribbons = arrayOf(
        floatArrayOf(0.17f, 0.05f, 0.9f, 1f, 1f),
        floatArrayOf(0.24f, 0.04f, 1.3f, -1f, 1f),
        floatArrayOf(0.74f, 0.07f, 0.8f, 1f, 1f),
        floatArrayOf(0.82f, 0.06f, 1.1f, -1f, 2f),
        floatArrayOf(0.90f, 0.045f, 1.5f, 1f, 1f)
    )

    init {
        for (p in arrayOf(glowPaint, midPaint, thinPaint)) p.style = Paint.Style.STROKE
        glowPaint.strokeWidth = 18f * density
        midPaint.strokeWidth = 5f * density
        thinPaint.strokeWidth = 1.6f * density
        glowPaint.alpha = 26
        midPaint.alpha = 70
        thinPaint.alpha = 220
        animator.duration = 16000
        animator.repeatCount = ValueAnimator.INFINITE
        animator.interpolator = LinearInterpolator()
        animator.addUpdateListener {
            phase = it.animatedValue as Float
            if (isShown) invalidate()
        }
    }

    fun startAnim() {
        if (!animator.isStarted) animator.start() else if (animator.isPaused) animator.resume()
    }

    fun pauseAnim() {
        if (animator.isRunning) animator.pause()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startAnim()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val c0 = accent and 0x00FFFFFF
        val shader = LinearGradient(
            0f, 0f, w.toFloat(), 0f,
            intArrayOf(c0, accent, accent, c0),
            floatArrayOf(0f, 0.25f, 0.75f, 1f),
            Shader.TileMode.CLAMP
        )
        glowPaint.shader = shader
        midPaint.shader = shader
        thinPaint.shader = shader
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val twoPi = (2.0 * PI).toFloat()
        for (r in ribbons) {
            val baseY = h * r[0]
            val amp = h * r[1]
            path.reset()
            var x = 0f
            while (x <= w) {
                val y = baseY + amp * sin(twoPi * (x / w * r[2] + r[3] * phase * r[4])) +
                    r[3] * (x / w - 0.5f) * h * 0.05f
                if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                x += 10f
            }
            canvas.drawPath(path, glowPaint)
            canvas.drawPath(path, midPaint)
            canvas.drawPath(path, thinPaint)
        }
    }
}

/** Barre qui détecte un balayage vers le haut (ouvre le menu du bas). */
class SwipeUpLayout(context: Context) : LinearLayout(context) {
    var onSwipeUp: (() -> Unit)? = null
    private var startY = 0f
    private var fired = false
    private val threshold = 28f * resources.displayMetrics.density

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startY = ev.y
                fired = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!fired && startY - ev.y > threshold) {
                    fired = true
                    onSwipeUp?.invoke()
                    return true
                }
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean = true
}
