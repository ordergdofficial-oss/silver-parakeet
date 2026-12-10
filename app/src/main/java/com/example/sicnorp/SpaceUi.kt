package com.example.sicnorp

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import java.util.Random
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

/**
 * Оформление приложения. Две темы: космическая (по умолчанию) и обычная — тёмная и плоская,
 * как в первой версии Бобофона. Цвета и формы кнопок переключаются вызовом [init].
 */
object Space {
    /** true — космическая тема, false — обычная. */
    var isSpace = true

    var BG_TOP = Color.parseColor("#0B0620")
    var BG_BOTTOM = Color.parseColor("#2A1066")
    var GREEN = Color.parseColor("#5CE65C")
    var GREEN_DARK = Color.parseColor("#1E8F3A")
    var PURPLE = Color.parseColor("#8A4DFF")
    var PURPLE_DARK = Color.parseColor("#3B1A8C")
    var ORANGE = Color.parseColor("#FF6B3D")
    var ORANGE_DARK = Color.parseColor("#B02E10")
    var GREY = Color.parseColor("#5B4B8A")
    var GREY_DARK = Color.parseColor("#2E2358")
    var INK = Color.parseColor("#120A2E")
    var TEXT_DIM = Color.parseColor("#B9AEEB")
    var CARD = Color.parseColor("#CC1C1046")
    var CARD_PRESSED = Color.parseColor("#CC3A2490")
    var CARD_STROKE = Color.parseColor("#665CE65C")
    var FIELD = Color.parseColor("#661C1046")
    var BAR = Color.parseColor("#B30B0620")
    var DIALOG = Color.parseColor("#F2160B3A")

    /** Подхватывает выбранную в настройках тему. Вызывать в начале каждого экрана. */
    fun init(ctx: Context) = setSpace(Prefs.spaceTheme(ctx))

    fun setSpace(on: Boolean) {
        isSpace = on
        if (on) {
            BG_TOP = Color.parseColor("#0B0620")
            BG_BOTTOM = Color.parseColor("#2A1066")
            GREEN = Color.parseColor("#5CE65C")
            GREEN_DARK = Color.parseColor("#1E8F3A")
            PURPLE = Color.parseColor("#8A4DFF")
            PURPLE_DARK = Color.parseColor("#3B1A8C")
            ORANGE = Color.parseColor("#FF6B3D")
            ORANGE_DARK = Color.parseColor("#B02E10")
            GREY = Color.parseColor("#5B4B8A")
            GREY_DARK = Color.parseColor("#2E2358")
            INK = Color.parseColor("#120A2E")
            TEXT_DIM = Color.parseColor("#B9AEEB")
            CARD = Color.parseColor("#CC1C1046")
            CARD_PRESSED = Color.parseColor("#CC3A2490")
            CARD_STROKE = Color.parseColor("#665CE65C")
            FIELD = Color.parseColor("#661C1046")
            BAR = Color.parseColor("#B30B0620")
            DIALOG = Color.parseColor("#F2160B3A")
        } else {
            // цвета первой версии: фон #262626, кружки Decline / Accept / Sicnorp
            BG_TOP = Color.parseColor("#262626")
            BG_BOTTOM = Color.parseColor("#262626")
            GREEN = Color.parseColor("#1FDB54")
            GREEN_DARK = GREEN
            PURPLE = Color.parseColor("#4A1FE0")
            PURPLE_DARK = PURPLE
            ORANGE = Color.parseColor("#E5501A")
            ORANGE_DARK = ORANGE
            GREY = Color.parseColor("#555555")
            GREY_DARK = GREY
            INK = Color.parseColor("#111111")
            TEXT_DIM = Color.parseColor("#AAAAAA")
            CARD = Color.parseColor("#333333")
            CARD_PRESSED = Color.parseColor("#444444")
            CARD_STROKE = Color.TRANSPARENT
            FIELD = Color.parseColor("#3A3A3A")
            BAR = Color.parseColor("#1A1A1A")
            DIALOG = Color.parseColor("#2E2E2E")
        }
    }

    private val EMOJI = Regex("[\\p{So}\\uFE0F\\u200D]")

    /** В обычной теме убирает эмодзи из надписи. */
    fun t(s: String): String {
        if (isSpace) return s
        return s.replace(EMOJI, "")
            .replace(Regex("[ \\t]{2,}"), " ")
            .lines().joinToString("\n") { it.trim() }.trim()
    }

    /** Надпись для космической или обычной темы. */
    fun pick(space: String, classic: String): String = if (isSpace) space else classic

    fun rounded(fill: Int, radiusPx: Float, strokeColor: Int = INK, strokePx: Int = 0): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.cornerRadius = radiusPx
        d.setColor(fill)
        if (strokePx > 0 && isSpace) d.setStroke(strokePx, strokeColor)
        return d
    }

    /** Космос: толстая кнопка с контуром и «бортиком». Обычная тема: плоская заливка. */
    fun chunky(ctx: Context, face: Int, lip: Int, radiusDp: Int): Drawable {
        val r = ctx.dp(radiusDp).toFloat()
        if (!isSpace) return rounded(face, r)
        val s = ctx.dp(3)
        val layers = arrayOf<Drawable>(rounded(lip, r, INK, s), rounded(face, r, INK, s))
        val ld = LayerDrawable(layers)
        ld.setLayerInset(1, 0, 0, 0, ctx.dp(6))
        return ld
    }

    fun card(ctx: Context, fill: Int = CARD, radiusDp: Int = 20): Drawable =
        rounded(fill, ctx.dp(radiusDp).toFloat(), CARD_STROKE, ctx.dp(2))

    fun cardWithPress(ctx: Context): Drawable {
        val sl = StateListDrawable()
        sl.addState(intArrayOf(android.R.attr.state_pressed), card(ctx, CARD_PRESSED))
        sl.addState(intArrayOf(), card(ctx))
        return sl
    }

    /** Лёгкая «пружинка» при нажатии. Клик при этом не перехватывается. */
    fun pressable(v: View) {
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    view.animate().cancel()
                    view.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(220)
                        .setInterpolator(OvershootInterpolator(3f)).start()
                }
            }
            false
        }
    }

    /**
     * Круглая кнопка с подписью. colWidthDp = 0 — колонка делит ширину поровну.
     * В обычной теме — плоский круг с белой иконкой (icon), как в первой версии; в космосе — эмодзи.
     */
    fun funButton(
        ctx: Context,
        emoji: String,
        label: String,
        face: Int,
        lip: Int,
        sizeDp: Int = 80,
        radiusDp: Int = 30,
        tilt: Float = 0f,
        colWidthDp: Int = 0,
        icon: Int = 0,
        flip: Boolean = false,
        onClick: () -> Unit
    ): View {
        val col = LinearLayout(ctx)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER_HORIZONTAL
        col.layoutParams = if (colWidthDp > 0) {
            LinearLayout.LayoutParams(ctx.dp(colWidthDp), WRAP)
        } else {
            LinearLayout.LayoutParams(0, WRAP, 1f)
        }

        val btn: View
        if (isSpace) {
            val tv = TextView(ctx)
            tv.text = emoji
            tv.textSize = sizeDp * 0.4f
            tv.gravity = Gravity.CENTER
            tv.setPadding(0, 0, 0, ctx.dp(6))
            tv.background = chunky(ctx, face, lip, radiusDp)
            tv.rotation = tilt
            btn = tv
        } else {
            val circle = GradientDrawable()
            circle.shape = GradientDrawable.OVAL
            circle.setColor(face)
            val fl = FrameLayout(ctx)
            fl.background = circle
            if (icon != 0) {
                val iv = ImageView(ctx)
                iv.setImageResource(icon)
                if (flip) iv.scaleX = -1f
                val pad = ctx.dp(sizeDp) / 4
                iv.setPadding(pad, pad, pad, pad)
                fl.addView(iv, FrameLayout.LayoutParams(MATCH, MATCH))
            } else {
                val tv = TextView(ctx)
                tv.text = emoji
                tv.textSize = sizeDp * 0.35f
                tv.setTextColor(Color.WHITE)
                tv.gravity = Gravity.CENTER
                fl.addView(tv, FrameLayout.LayoutParams(MATCH, MATCH))
            }
            btn = fl
        }
        btn.layoutParams = LinearLayout.LayoutParams(ctx.dp(sizeDp), ctx.dp(sizeDp))
        btn.setOnClickListener { onClick() }
        pressable(btn)

        val tv = TextView(ctx)
        tv.text = t(label)
        tv.textSize = if (!isSpace) 15f else if (sizeDp >= 70) 13f else 11f
        tv.typeface = Typeface.DEFAULT_BOLD
        tv.setTextColor(Color.WHITE)
        tv.gravity = Gravity.CENTER
        tv.maxLines = 2
        if (isSpace) tv.setShadowLayer(4f, 0f, 2f, INK)
        tv.setPadding(0, ctx.dp(8), 0, 0)

        col.addView(btn)
        col.addView(tv)
        return col
    }

    /** Широкая кнопка-«таблетка». */
    fun funPill(
        ctx: Context,
        text: String,
        face: Int,
        lip: Int,
        textColor: Int = INK,
        onClick: () -> Unit
    ): TextView {
        val tv = TextView(ctx)
        tv.text = t(text)
        tv.textSize = 17f
        tv.typeface = Typeface.DEFAULT_BOLD
        tv.setTextColor(textColor)
        tv.gravity = Gravity.CENTER
        tv.setPadding(ctx.dp(20), ctx.dp(14), ctx.dp(20), ctx.dp(if (isSpace) 20 else 14))
        tv.background = chunky(ctx, face, lip, if (isSpace) 26 else 14)
        tv.setOnClickListener { onClick() }
        pressable(tv)
        return tv
    }

    /** Поле ввода. */
    fun field(ctx: Context, hint: String, phone: Boolean): EditText {
        val e = EditText(ctx)
        e.hint = hint
        e.inputType = if (phone) {
            InputType.TYPE_CLASS_PHONE
        } else {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        e.textSize = 18f
        e.setTextColor(Color.WHITE)
        e.setHintTextColor(TEXT_DIM)
        e.setPadding(ctx.dp(16), ctx.dp(12), ctx.dp(16), ctx.dp(12))
        e.background = rounded(FIELD, ctx.dp(if (isSpace) 22 else 12).toFloat(), GREEN, ctx.dp(2))
        return e
    }

    /** Компактная версия кнопки-«таблетки» — для пар кнопок в одну строку. */
    fun compact(ctx: Context, tv: TextView) {
        tv.textSize = 15f
        tv.setPadding(ctx.dp(8), ctx.dp(12), ctx.dp(8), ctx.dp(if (isSpace) 18 else 12))
    }

    /** Кнопка-переключатель: выбранная — зелёная, остальные — серые. */
    fun setToggle(ctx: Context, tv: TextView, selected: Boolean) {
        compact(ctx, tv)
        tv.background = chunky(
            ctx,
            if (selected) GREEN else GREY,
            if (selected) GREEN_DARK else GREY_DARK,
            if (isSpace) 22 else 14
        )
        tv.setTextColor(if (selected) INK else Color.WHITE)
    }

    /** Окошко. */
    fun dialog(ctx: Context, title: String, body: View): Dialog {
        val d = Dialog(ctx)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val card = LinearLayout(ctx)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(ctx.dp(18), ctx.dp(16), ctx.dp(18), ctx.dp(18))
        card.background = rounded(DIALOG, ctx.dp(if (isSpace) 28 else 16).toFloat(), GREEN, ctx.dp(2))

        val tt = TextView(ctx)
        tt.text = t(title)
        tt.textSize = 20f
        tt.typeface = Typeface.DEFAULT_BOLD
        tt.setTextColor(Color.WHITE)
        tt.gravity = Gravity.CENTER
        tt.maxLines = 2
        tt.setPadding(0, 0, 0, ctx.dp(10))
        card.addView(tt)

        val sv = ScrollView(ctx)
        sv.addView(body)
        card.addView(sv)

        d.setContentView(card)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setLayout((ctx.resources.displayMetrics.widthPixels * 0.9f).toInt(), WRAP)
        return d
    }

    /** Меню из больших кнопок. */
    fun showMenu(ctx: Context, title: String, items: List<MenuItem>) {
        val body = LinearLayout(ctx)
        body.orientation = LinearLayout.VERTICAL
        val ref = arrayOfNulls<Dialog>(1)
        for (item in items) {
            val pill = funPill(ctx, item.text, item.face, item.lip, item.textColor) {
                ref[0]?.dismiss()
                item.action()
            }
            val lp = LinearLayout.LayoutParams(MATCH, WRAP)
            lp.topMargin = ctx.dp(10)
            body.addView(pill, lp)
        }
        val d = dialog(ctx, title, body)
        ref[0] = d
        d.show()
    }

    /** Полоска громкости разговора 0–100 %. */
    fun volumeBar(ctx: Context, initial: Int, onChange: (Int) -> Unit): View {
        val box = LinearLayout(ctx)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(ctx.dp(20), 0, ctx.dp(20), 0)

        val label = TextView(ctx)
        label.textSize = 15f
        label.typeface = Typeface.DEFAULT_BOLD
        label.setTextColor(Color.WHITE)
        label.gravity = Gravity.CENTER
        if (isSpace) label.setShadowLayer(4f, 0f, 2f, INK)

        val track = rounded(Color.parseColor("#44FFFFFF"), ctx.dp(10).toFloat(), INK, ctx.dp(2))
        track.setSize(-1, ctx.dp(16))
        val fillShape = rounded(GREEN, ctx.dp(10).toFloat())
        fillShape.setSize(-1, ctx.dp(16))
        val fill = ClipDrawable(fillShape, Gravity.START, ClipDrawable.HORIZONTAL)
        val layers = LayerDrawable(arrayOf<Drawable>(track, fill))
        layers.setId(0, android.R.id.background)
        layers.setId(1, android.R.id.progress)

        val thumb = rounded(if (isSpace) GREEN else Color.WHITE, ctx.dp(20).toFloat(), INK, ctx.dp(3))
        thumb.shape = GradientDrawable.OVAL
        thumb.setSize(ctx.dp(34), ctx.dp(34))

        val bar = SeekBar(ctx)
        bar.max = 100
        bar.progressDrawable = layers
        bar.thumb = thumb
        bar.splitTrack = false
        bar.setPadding(ctx.dp(16), ctx.dp(10), ctx.dp(16), ctx.dp(10))

        fun paint(p: Int) {
            label.text = t("🔊 Громкость: $p%")
        }

        bar.progress = initial.coerceIn(0, 100)
        paint(bar.progress)
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                paint(progress)
                if (fromUser) onChange(progress)
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        box.addView(label)
        box.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))
        return box
    }
}

class MenuItem(
    val text: String,
    val face: Int,
    val lip: Int,
    val textColor: Int = Space.INK,
    val action: () -> Unit
)

/** Фон: звёздное небо с мерцанием и планетой с кольцом. */
class StarfieldView(ctx: Context) : View(ctx) {
    private val count = 90
    private val rnd = Random(7)
    private val sx = FloatArray(count) { rnd.nextFloat() }
    private val sy = FloatArray(count) { rnd.nextFloat() }
    private val sr = FloatArray(count) { 0.6f + rnd.nextFloat() * 1.8f }
    private val sp = FloatArray(count) { rnd.nextFloat() * 6.28f }
    private val green = BooleanArray(count) { rnd.nextInt(6) == 0 }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = RectF()
    private var bg: LinearGradient? = null
    private var phase = 0f

    private val ringColor = Color.parseColor("#AA9B7BFF")
    private val planetColor = Color.parseColor("#FF7B3FE4")
    private val glowColor = Color.parseColor("#55FFFFFF")

    private val anim = ValueAnimator.ofFloat(0f, (2 * PI).toFloat())

    init {
        anim.duration = 3500
        anim.repeatCount = ValueAnimator.INFINITE
        anim.interpolator = LinearInterpolator()
        anim.addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (Space.isSpace) anim.start()
    }

    override fun onDetachedFromWindow() {
        anim.cancel()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        bg = LinearGradient(0f, 0f, 0f, h.toFloat(), Space.BG_TOP, Space.BG_BOTTOM, Shader.TileMode.CLAMP)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val density = resources.displayMetrics.density

        if (!Space.isSpace) {
            // обычная тема: просто ровный тёмный фон
            paint.style = Paint.Style.FILL
            paint.shader = null
            paint.color = Space.BG_TOP
            c.drawRect(0f, 0f, w, h, paint)
            return
        }

        paint.style = Paint.Style.FILL
        paint.shader = bg
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // планета с кольцом
        val pr = min(w, h) * 0.10f
        val px = w * 0.84f
        val py = h * 0.13f
        c.save()
        c.rotate(-20f, px, py)
        ring.set(px - pr * 1.9f, py - pr * 0.55f, px + pr * 1.9f, py + pr * 0.55f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = pr * 0.18f
        paint.color = ringColor
        c.drawOval(ring, paint)
        paint.style = Paint.Style.FILL
        paint.color = planetColor
        c.drawCircle(px, py, pr, paint)
        paint.color = glowColor
        c.drawCircle(px - pr * 0.3f, py - pr * 0.3f, pr * 0.45f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = pr * 0.18f
        paint.color = ringColor
        c.drawArc(ring, 0f, 180f, false, paint)
        c.restore()

        // звёзды
        paint.style = Paint.Style.FILL
        for (i in 0 until count) {
            val a = (0.55f + 0.45f * sin(phase + sp[i])).coerceIn(0f, 1f)
            paint.color = if (green[i]) Space.GREEN else Color.WHITE
            paint.alpha = (a * 255).toInt()
            c.drawCircle(sx[i] * w, sy[i] * h, sr[i] * density, paint)
        }
        paint.alpha = 255
    }
}

/** НЛО с зелёным пришельцем в кабине. Покачивается вверх-вниз. */
class UfoView(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val path = Path()
    private var blink = 0f

    private val beam = LinearGradient(
        0f, 98f, 0f, 138f,
        Color.parseColor("#885CE65C"), Color.parseColor("#005CE65C"), Shader.TileMode.CLAMP
    )
    private val hull = LinearGradient(
        0f, 72f, 0f, 106f,
        Color.parseColor("#D9D2FF"), Color.parseColor("#7466C8"), Shader.TileMode.CLAMP
    )
    private val glass = Color.parseColor("#4DBDF3FF")
    private val glassEdge = Color.parseColor("#99FFFFFF")
    private val lamp = Color.parseColor("#FFE14D")
    private val belly = Color.parseColor("#5B4FA8")

    private val blinkAnim = ValueAnimator.ofFloat(0f, 1f)
    private var bob: ObjectAnimator? = null

    init {
        blinkAnim.duration = 700
        blinkAnim.repeatCount = ValueAnimator.INFINITE
        blinkAnim.repeatMode = ValueAnimator.REVERSE
        blinkAnim.addUpdateListener {
            blink = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        blinkAnim.start()
        val d = context.dp(6).toFloat()
        val a = ObjectAnimator.ofFloat(this, View.TRANSLATION_Y, -d, d)
        a.duration = 1500
        a.repeatCount = ValueAnimator.INFINITE
        a.repeatMode = ValueAnimator.REVERSE
        a.start()
        bob = a
    }

    override fun onDetachedFromWindow() {
        blinkAnim.cancel()
        bob?.cancel()
        bob = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        val sc = min(width / 200f, height / 140f)
        c.save()
        c.translate((width - 200f * sc) / 2f, (height - 140f * sc) / 2f)
        c.scale(sc, sc)

        // луч
        path.reset()
        path.moveTo(70f, 98f)
        path.lineTo(130f, 98f)
        path.lineTo(178f, 138f)
        path.lineTo(22f, 138f)
        path.close()
        p.style = Paint.Style.FILL
        p.shader = beam
        c.drawPath(path, p)
        p.shader = null

        // пришелец
        rect.set(82f, 30f, 118f, 76f)
        p.color = Space.GREEN
        c.drawOval(rect, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2.5f
        p.color = Space.GREEN_DARK
        c.drawOval(rect, p)

        p.style = Paint.Style.FILL
        p.color = Space.INK
        c.save()
        c.rotate(-28f, 91f, 54f)
        rect.set(84f, 44f, 98f, 64f)
        c.drawOval(rect, p)
        c.restore()
        c.save()
        c.rotate(28f, 109f, 54f)
        rect.set(102f, 44f, 116f, 64f)
        c.drawOval(rect, p)
        c.restore()
        p.color = Color.WHITE
        c.drawCircle(89f, 49f, 2.2f, p)
        c.drawCircle(107f, 49f, 2.2f, p)

        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        p.color = Space.INK
        rect.set(93f, 59f, 107f, 70f)
        c.drawArc(rect, 20f, 140f, false, p)

        // стеклянный купол
        rect.set(64f, 20f, 136f, 92f)
        p.style = Paint.Style.FILL
        p.color = glass
        c.drawOval(rect, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2.5f
        p.color = glassEdge
        c.drawOval(rect, p)

        // нижний бугор и корпус
        rect.set(78f, 100f, 122f, 114f)
        p.style = Paint.Style.FILL
        p.color = belly
        c.drawOval(rect, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f
        p.color = Space.INK
        c.drawOval(rect, p)

        rect.set(28f, 72f, 172f, 106f)
        p.style = Paint.Style.FILL
        p.shader = hull
        c.drawOval(rect, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f
        p.color = Space.INK
        c.drawOval(rect, p)

        // мигающие огоньки
        p.style = Paint.Style.FILL
        val xs = floatArrayOf(52f, 76f, 100f, 124f, 148f)
        for (i in xs.indices) {
            val k = if (i % 2 == 0) blink else 1f - blink
            p.color = if (i % 2 == 0) lamp else Space.GREEN
            p.alpha = (255 * (0.4f + 0.6f * k)).toInt()
            c.drawCircle(xs[i], 90f, 5.5f, p)
        }
        p.alpha = 255

        c.restore()
    }
}
