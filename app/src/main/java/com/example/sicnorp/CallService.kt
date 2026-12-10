package com.example.sicnorp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService

object CallHolder {
    var call: Call? = null
    var service: CallService? = null

    /** true, пока полноэкранное окно звонка видно на экране. */
    var activityVisible = false

    /** Подписчики на смену маршрута звука (экран звонка и всплывающее окно). */
    val audioListeners = mutableSetOf<() -> Unit>()

    private var nameFor: Call? = null
    private var nameValue: String? = null

    fun contactName(ctx: Context, call: Call): String? {
        if (nameFor !== call) {
            nameFor = call
            nameValue = call.details.handle?.schemeSpecificPart?.let { num ->
                Custom.get(ctx, num)?.nick ?: lookupName(ctx, num)
            }
        }
        return nameValue
    }

    fun clearName() {
        nameFor = null
        nameValue = null
    }
}

class CallService : InCallService() {

    private val handler = Handler(Looper.getMainLooper())

    /**
     * Входящий звонок: если спустя полторы секунды окно звонка на весь экран не открылось
     * (телефон разблокирован и вы пользуетесь им) — показываем всплывающее окно сверху.
     * Во время самого разговора всплывающего окна нет.
     */
    private val overlayCheck = Runnable {
        val c = CallHolder.call
        if (c != null && c.state == Call.STATE_RINGING && !CallHolder.activityVisible) CallOverlay.show(this)
    }

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) = updateOngoing(call)
        override fun onDetailsChanged(call: Call, details: Call.Details) = updateOngoing(call)
    }

    /**
     * Во время разговора и набора — тихое уведомление. Нажатие на него открывает звонок на весь
     * экран, а если ничего не трогать, приложение просто остаётся на фоне и не мешает.
     */
    private fun updateOngoing(call: Call) {
        val st = call.state
        if (st == Call.STATE_RINGING) return
        val nm = getSystemService(NotificationManager::class.java)
        nm.cancel(1)
        if (st == Call.STATE_DISCONNECTED || st == Call.STATE_DISCONNECTING) {
            nm.cancel(2)
            return
        }
        nm.createNotificationChannel(
            NotificationChannel("ongoing", "Текущий звонок", NotificationManager.IMPORTANCE_LOW)
        )
        val intent = Intent(this, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = PendingIntent.getActivity(
            this, 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val number = call.details.handle?.schemeSpecificPart
        val title = CallHolder.contactName(this, call) ?: number ?: "Скрытый номер"
        val status = CallActions.statusText(call)
        val b = Notification.Builder(this, "ongoing")
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle(title)
            .setContentText(if (status.isEmpty()) "Открыть на весь экран" else "$status · открыть на весь экран")
            .setCategory(Notification.CATEGORY_CALL)
            .setContentIntent(pi)
            .setOngoing(true)
        val connected = call.details.connectTimeMillis
        if (st == Call.STATE_ACTIVE && connected > 0) {
            b.setUsesChronometer(true)
            b.setWhen(connected)
        }
        nm.notify(2, b.build())
    }

    override fun onCreate() {
        super.onCreate()
        CallHolder.service = this
    }

    override fun onDestroy() {
        handler.removeCallbacks(overlayCheck)
        CallOverlay.hide()
        CallHolder.service = null
        super.onDestroy()
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        CallHolder.audioListeners.toList().forEach { it() }
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)

        // номер в чёрном списке — молча сбрасываем и не показываем никакого окна
        val incoming = call.details.handle?.schemeSpecificPart
        if (call.state == Call.STATE_RINGING && incoming != null && Blocklist.isBlocked(this, incoming)) {
            call.reject(false, null)
            return
        }

        CallHolder.call = call
        val intent = Intent(this, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        if (call.state == Call.STATE_RINGING) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel("calls", "Звонки", NotificationManager.IMPORTANCE_HIGH)
            )
            val pi = PendingIntent.getActivity(
                this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val n = Notification.Builder(this, "calls")
                .setSmallIcon(android.R.drawable.sym_action_call)
                .setContentTitle("Входящий звонок")
                .setContentText(call.details.handle?.schemeSpecificPart ?: "Скрытый номер")
                .setCategory(Notification.CATEGORY_CALL)
                .setFullScreenIntent(pi, true)
                .setContentIntent(pi)
                .setOngoing(true)
                .build()
            nm.notify(1, n)
        } else {
            try {
                startActivity(intent)
            } catch (e: Exception) {
                // система не дала открыть окно — ниже покажем всплывающее
            }
        }

        call.registerCallback(callCallback)
        updateOngoing(call)

        handler.removeCallbacks(overlayCheck)
        if (call.state == Call.STATE_RINGING) handler.postDelayed(overlayCheck, 1500)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        call.unregisterCallback(callCallback)
        if (CallHolder.call == call) CallHolder.call = null
        CallHolder.clearName()
        CallVolume.reset()
        handler.removeCallbacks(overlayCheck)
        CallOverlay.hide()
        val nm = getSystemService(NotificationManager::class.java)
        nm.cancel(1)
        nm.cancel(2)
    }
}
