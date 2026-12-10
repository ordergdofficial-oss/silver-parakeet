package com.example.sicnorp

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.VideoProfile
import android.widget.Toast

/** Действия со звонком — общие для экрана звонка и всплывающего окна. */
object CallActions {
    private val handler = Handler(Looper.getMainLooper())

    fun statusText(call: Call): String {
        val base = when (call.state) {
            Call.STATE_RINGING -> "Входящий звонок"
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "Вызов…"
            Call.STATE_ACTIVE -> "Разговор"
            Call.STATE_HOLDING -> "На удержании"
            else -> ""
        }
        // значки, которые сообщает сама связь: HD-звук (VoLTE / HD Voice) и звонок по Wi-Fi
        val tags = ArrayList<String>()
        if (call.details.hasProperty(Call.Details.PROPERTY_HIGH_DEF_AUDIO)) tags.add("HD")
        if (call.details.hasProperty(Call.Details.PROPERTY_WIFI)) tags.add("Wi-Fi")
        if (tags.isEmpty()) return base
        val extra = tags.joinToString(" · ")
        return if (base.isEmpty()) extra else "$base · $extra"
    }

    fun answer(call: Call) = call.answer(VideoProfile.STATE_AUDIO_ONLY)

    fun decline(call: Call) = call.reject(false, null)

    fun hangup(call: Call) = call.disconnect()

    fun toggleMute() {
        val s = CallHolder.service ?: return
        val muted = s.callAudioState?.isMuted == true
        s.setMuted(!muted)
    }

    /** Громкая связь — явно включаем ROUTE_SPEAKER. */
    fun speaker() = setRoute(CallAudioState.ROUTE_SPEAKER)

    /** Верхний (разговорный) динамик — явно ROUTE_EARPIECE, а если его нет, то проводная гарнитура. */
    fun earpiece() {
        val mask = CallHolder.service?.callAudioState?.supportedRouteMask ?: 0
        val target = if ((mask and CallAudioState.ROUTE_EARPIECE) != 0) {
            CallAudioState.ROUTE_EARPIECE
        } else {
            CallAudioState.ROUTE_WIRED_OR_EARPIECE
        }
        setRoute(target)
    }

    /**
     * Переключает маршрут звука. Некоторые прошивки иногда «проглатывают» первое переключение,
     * поэтому через полсекунды проверяем результат и при необходимости повторяем один раз.
     */
    private fun setRoute(target: Int) {
        val s = CallHolder.service ?: return
        s.setAudioRoute(target)
        handler.postDelayed({
            val svc = CallHolder.service ?: return@postDelayed
            val st = svc.callAudioState ?: return@postDelayed
            val call = CallHolder.call
            if (call == null || call.state == Call.STATE_DISCONNECTED) return@postDelayed
            if ((st.route and target) == 0) svc.setAudioRoute(target)
        }, 500)
    }

    /** Сбросить входящий и сразу перезвонить на тот же номер. */
    fun sicnorp(ctx: Context, call: Call) {
        val number = call.details.handle?.schemeSpecificPart
        val account = call.details.accountHandle
        call.reject(false, null)
        if (number.isNullOrBlank()) {
            Toast.makeText(ctx, "Номер скрыт, перезвонить нельзя", Toast.LENGTH_LONG).show()
            return
        }
        val app = ctx.applicationContext
        handler.postDelayed({ placeCall(app, number, account) }, 400)
    }
}
