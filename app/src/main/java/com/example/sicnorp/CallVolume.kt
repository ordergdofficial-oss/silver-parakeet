package com.example.sicnorp

import android.content.Context
import android.media.AudioManager
import kotlin.math.roundToInt

/**
 * Громкость разговора 0–100 % — это штатная громкость потока вызова. Выше системного максимума
 * приложение звук поднять не может: разговор по сотовой сети идёт через модем в обход программных
 * эффектов, поэтому усиление «выше 100 %» в обычной программе не работает.
 */
object CallVolume {
    /** -1 — ещё не трогали, берём громкость из системы. */
    private var percent = -1

    fun current(ctx: Context): Int {
        if (percent >= 0) return percent
        val am = ctx.getSystemService(AudioManager::class.java) ?: return 100
        val max = am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL).coerceAtLeast(1)
        return am.getStreamVolume(AudioManager.STREAM_VOICE_CALL) * 100 / max
    }

    fun set(ctx: Context, p: Int) {
        val pc = p.coerceIn(0, 100)
        percent = pc
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL).coerceAtLeast(1)
        val idx = (pc * max / 100f).roundToInt().coerceIn(if (pc > 0) 1 else 0, max)
        try {
            am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, idx, 0)
        } catch (e: Exception) {
            // нет права менять громкость
        }
    }

    /** Вызывается, когда звонок закончился. */
    fun reset() {
        percent = -1
    }
}
