package com.example.sicnorp

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.telecom.Call
import android.telecom.CallAudioState
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class CallActivity : Activity() {

    private lateinit var call: Call
    private lateinit var info: LinearLayout
    private lateinit var controls: LinearLayout
    private lateinit var volumeBox: View
    private lateinit var topView: View

    private val callback = object : Call.Callback() {
        override fun onStateChanged(c: Call, state: Int) = render()
        override fun onDetailsChanged(c: Call, details: Call.Details) = render()
    }
    private val audioCb: () -> Unit = { runOnUiThread { render() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Space.init(this)
        window.statusBarColor = Space.BG_TOP
        window.navigationBarColor = Space.BG_TOP
        call = CallHolder.call ?: run { finish(); return }

        info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val infoLp = LinearLayout.LayoutParams(MATCH, WRAP)
        infoLp.topMargin = dp(8)
        infoLp.bottomMargin = dp(36)

        volumeBox = Space.volumeBar(this, CallVolume.current(this)) { CallVolume.set(this, it) }
        val volumeLp = LinearLayout.LayoutParams(MATCH, WRAP)
        volumeLp.topMargin = dp(24)

        // космос: НЛО с пришельцем; обычная тема: круглая аватарка контакта
        val topLp: LinearLayout.LayoutParams
        if (Space.isSpace) {
            topView = UfoView(this)
            topLp = LinearLayout.LayoutParams(dp(200), dp(140))
        } else {
            val av = TextView(this)
            av.textSize = 40f
            av.gravity = Gravity.CENTER
            av.typeface = Typeface.DEFAULT_BOLD
            topView = av
            topLp = LinearLayout.LayoutParams(dp(96), dp(96))
            topLp.bottomMargin = dp(8)
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(24), dp(12), dp(24))
            addView(topView, topLp)
            addView(info, infoLp)
            addView(controls, LinearLayout.LayoutParams(MATCH, WRAP))
            addView(volumeBox, volumeLp)
        }
        val scroller = ScrollView(this).apply {
            isFillViewport = true
            addView(column, FrameLayout.LayoutParams(MATCH, WRAP))
        }

        val frame = FrameLayout(this).apply {
            addView(StarfieldView(this@CallActivity), FrameLayout.LayoutParams(MATCH, MATCH))
            addView(scroller, FrameLayout.LayoutParams(MATCH, MATCH))
        }
        setContentView(frame)

        call.registerCallback(callback)
        CallHolder.audioListeners.add(audioCb)
        render()
    }

    override fun onStart() {
        super.onStart()
        CallHolder.activityVisible = true
        CallOverlay.hide()
    }

    override fun onStop() {
        CallHolder.activityVisible = false
        // свернули окно, пока звонок ещё входящий — покажем всплывающее окно сверху (во время разговора его нет)
        if (!isFinishing) CallOverlay.show(applicationContext)
        super.onStop()
    }

    override fun onDestroy() {
        CallHolder.audioListeners.remove(audioCb)
        if (::call.isInitialized) call.unregisterCallback(callback)
        super.onDestroy()
    }

    private fun render() {
        if (call.state == Call.STATE_DISCONNECTED) { finish(); return }
        info.removeAllViews()
        controls.removeAllViews()

        val number = call.details.handle?.schemeSpecificPart
        val name = CallHolder.contactName(this, call)
        val active = call.state == Call.STATE_ACTIVE
        (topView as? TextView)?.let { Avatar.bind(this, it, name ?: number ?: "?", number ?: "") }
        volumeBox.visibility = if (call.state == Call.STATE_RINGING) View.GONE else View.VISIBLE

        info.addView(label(name ?: number ?: "Скрытый номер", 28f, Color.WHITE, 0, true))
        if (name != null && number != null) info.addView(label(number, 16f, Space.TEXT_DIM, 4, false))
        info.addView(label(CallActions.statusText(call), 16f, if (active) Space.GREEN else Space.TEXT_DIM, 6, false))

        if (call.state == Call.STATE_RINGING) {
            // три кнопки в ряд: Decline / Accept / Sicnorp
            controls.addView(row(
                Space.funButton(this, "🙅", Space.pick("Отбой", "Decline"), Space.ORANGE, Space.ORANGE_DARK,
                    tilt = -4f, icon = R.drawable.ic_call_end) {
                    CallActions.decline(call)
                },
                Space.funButton(this, "👽", Space.pick("Принять", "Accept"), Space.GREEN, Space.GREEN_DARK,
                    tilt = 3f, icon = R.drawable.ic_call) {
                    CallActions.answer(call)
                },
                Space.funButton(this, "🛸", "Sicnorp", Space.PURPLE, Space.PURPLE_DARK,
                    tilt = -3f, icon = R.drawable.ic_call, flip = true) {
                    CallActions.sicnorp(this, call)
                }
            ))
        } else {
            val st = CallHolder.service?.callAudioState
            val muted = st?.isMuted == true
            val route = st?.route ?: 0
            val speaker = route == CallAudioState.ROUTE_SPEAKER
            val ear = route == CallAudioState.ROUTE_EARPIECE || route == CallAudioState.ROUTE_WIRED_HEADSET

            // включённая кнопка: в космосе зелёная, в обычной теме — синяя, как в первой версии
            val onFace = if (Space.isSpace) Space.GREEN else Space.PURPLE
            val onLip = if (Space.isSpace) Space.GREEN_DARK else Space.PURPLE_DARK

            controls.addView(row(
                Space.funButton(
                    this, if (muted) "🔇" else "🎤", if (muted) "Без звука" else "Микрофон",
                    if (muted) Space.PURPLE else Space.GREY, if (muted) Space.PURPLE_DARK else Space.GREY_DARK,
                    tilt = -3f, icon = R.drawable.ic_mic
                ) { CallActions.toggleMute() },
                Space.funButton(
                    this, "📢", "Громкая",
                    if (speaker) onFace else Space.GREY, if (speaker) onLip else Space.GREY_DARK,
                    tilt = 2f, icon = R.drawable.ic_volume_up
                ) { CallActions.speaker() },
                Space.funButton(
                    this, "📞", "Верхний динамик",
                    if (ear) onFace else Space.GREY, if (ear) onLip else Space.GREY_DARK,
                    tilt = -2f, icon = R.drawable.ic_call
                ) { CallActions.earpiece() }
            ))

            val endRow = row(
                Space.funButton(this, "☄️", "Завершить", Space.ORANGE, Space.ORANGE_DARK, sizeDp = 88, radiusDp = 34,
                    icon = R.drawable.ic_call_end) {
                    CallActions.hangup(call)
                }
            )
            controls.addView(endRow, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(28) })
        }
    }

    private fun row(vararg views: View): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
        views.forEach { r.addView(it) }
        return r
    }

    private fun label(t: String, size: Float, color: Int, topDp: Int, bold: Boolean): TextView {
        val tv = TextView(this)
        tv.text = t
        tv.textSize = size
        tv.setTextColor(color)
        tv.gravity = Gravity.CENTER
        tv.setPadding(0, dp(topDp), 0, 0)
        if (bold) tv.typeface = Typeface.DEFAULT_BOLD
        tv.setShadowLayer(6f, 0f, 2f, Space.INK)
        return tv
    }
}
