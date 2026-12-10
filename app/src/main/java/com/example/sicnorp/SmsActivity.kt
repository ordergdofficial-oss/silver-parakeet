package com.example.sicnorp

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.provider.Telephony
import android.telephony.PhoneNumberUtils
import android.telephony.SmsManager
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Переписка с одним номером: читаем SMS из системы и отправляем новые. */
class SmsActivity : Activity() {

    private lateinit var number: String
    private lateinit var list: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Space.init(this)
        window.statusBarColor = Space.BG_TOP
        window.navigationBarColor = Space.BG_TOP
        number = intent.getStringExtra("number")?.trim() ?: ""
        if (number.isEmpty()) { finish(); return }
        val name = intent.getStringExtra("name")?.takeIf { it.isNotBlank() } ?: number

        val title = TextView(this)
        title.text = Space.t("💬 $name")
        title.textSize = 22f
        title.typeface = Typeface.DEFAULT_BOLD
        title.setTextColor(Color.WHITE)
        title.maxLines = 1
        val sub = TextView(this)
        sub.text = number
        sub.textSize = 14f
        sub.setTextColor(Space.TEXT_DIM)
        val header = LinearLayout(this)
        header.orientation = LinearLayout.VERTICAL
        header.setPadding(dp(18), dp(14), dp(18), dp(10))
        header.setBackgroundColor(Space.BAR)
        header.addView(title)
        header.addView(sub)

        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        list.setPadding(dp(12), dp(8), dp(12), dp(8))
        scroll = ScrollView(this)
        scroll.addView(list)

        input = EditText(this)
        input.hint = "Сообщение"
        input.textSize = 17f
        input.setTextColor(Color.WHITE)
        input.setHintTextColor(Space.TEXT_DIM)
        input.inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        input.maxLines = 4
        input.setPadding(dp(16), dp(10), dp(16), dp(10))
        input.background = Space.rounded(Space.FIELD, dp(22).toFloat(), Space.GREEN, dp(2))

        val sendBtn = Space.funButton(
            this, Space.pick("🚀", "➤"), "", Space.GREEN, Space.GREEN_DARK,
            sizeDp = 52, radiusDp = 20, colWidthDp = 60
        ) { send() }

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(10), dp(8), dp(6), dp(8))
        bar.setBackgroundColor(Space.BAR)
        bar.addView(input, LinearLayout.LayoutParams(0, WRAP, 1f))
        bar.addView(sendBtn)

        val column = LinearLayout(this)
        column.orientation = LinearLayout.VERTICAL
        column.addView(header)
        column.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        column.addView(bar)

        val frame = FrameLayout(this)
        frame.addView(StarfieldView(this), FrameLayout.LayoutParams(MATCH, MATCH))
        frame.addView(column, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(frame)

        if (!hasPerm(Manifest.permission.READ_SMS) || !hasPerm(Manifest.permission.SEND_SMS)) {
            requestPermissions(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS), 5)
        }
        load()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        load()
    }

    private fun hasPerm(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun digits(s: String) = s.filter { it.isDigit() }

    private fun load() {
        Thread {
            val msgs = ArrayList<SmsMsg>()
            if (hasPerm(Manifest.permission.READ_SMS)) {
                try {
                    val key = digits(number).takeLast(9)
                    if (key.isNotEmpty()) {
                        contentResolver.query(
                            Telephony.Sms.CONTENT_URI,
                            arrayOf("address", "body", "date", "type"),
                            "address LIKE ?", arrayOf("%$key"), "date ASC"
                        )?.use { c ->
                            while (c.moveToNext()) {
                                val addr = c.getString(0) ?: continue
                                if (!PhoneNumberUtils.compare(this, addr, number)) continue
                                val type = c.getInt(3)
                                if (type == 3) continue // черновик
                                msgs.add(SmsMsg(c.getString(1) ?: "", c.getLong(2), type != 1))
                            }
                        }
                    }
                } catch (e: Exception) {
                    // нет доступа к SMS
                }
            }
            // свои отправленные; если система сама их записала — не дублируем
            for (m in SmsStore.forNumber(this, number)) {
                val dup = msgs.any { it.mine && it.body == m.body && Math.abs(it.time - m.time) < 120_000 }
                if (!dup) msgs.add(m)
            }
            msgs.sortBy { it.time }
            runOnUiThread { render(msgs) }
        }.start()
    }

    private fun render(msgs: List<SmsMsg>) {
        list.removeAllViews()
        val fmt = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())
        val maxW = (resources.displayMetrics.widthPixels * 0.78f).toInt()

        if (msgs.isEmpty()) {
            val empty = TextView(this)
            empty.text = Space.t("Сообщений пока нет 👽") + "\nНапишите первое!"
            empty.textSize = 16f
            empty.gravity = Gravity.CENTER
            empty.setTextColor(Space.TEXT_DIM)
            empty.setPadding(0, dp(40), 0, 0)
            list.addView(empty)
        }

        for (m in msgs) {
            val bubble = TextView(this)
            bubble.text = m.body
            bubble.textSize = 16f
            bubble.maxWidth = maxW
            bubble.setPadding(dp(14), dp(10), dp(14), dp(10))
            bubble.setTextColor(if (m.mine) Space.INK else Color.WHITE)
            bubble.background = Space.rounded(
                if (m.mine) Space.GREEN else if (Space.isSpace) Color.parseColor("#FF3B2A8F") else Color.parseColor("#FF3A3A3A"),
                dp(20).toFloat(), Space.INK, dp(2)
            )
            val time = TextView(this)
            time.text = fmt.format(Date(m.time))
            time.textSize = 10f
            time.setTextColor(Space.TEXT_DIM)
            time.setPadding(dp(6), dp(2), dp(6), 0)

            val item = LinearLayout(this)
            item.orientation = LinearLayout.VERTICAL
            item.gravity = if (m.mine) Gravity.END else Gravity.START
            item.addView(bubble)
            item.addView(time)
            val lp = LinearLayout.LayoutParams(MATCH, WRAP)
            lp.topMargin = dp(6)
            list.addView(item, lp)
        }
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    @Suppress("DEPRECATION")
    private fun smsManager(): SmsManager =
        if (Build.VERSION.SDK_INT >= 31) getSystemService(SmsManager::class.java) else SmsManager.getDefault()

    private fun send() {
        val text = input.text.toString().trim()
        if (text.isEmpty()) return
        if (!hasPerm(Manifest.permission.SEND_SMS)) {
            requestPermissions(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS), 5)
            Toast.makeText(this, "Разрешите отправку SMS и нажмите ещё раз", Toast.LENGTH_LONG).show()
            return
        }
        try {
            val sm = smsManager()
            val parts = sm.divideMessage(text)
            if (parts.size > 1) {
                sm.sendMultipartTextMessage(number, null, parts, null, null)
            } else {
                sm.sendTextMessage(number, null, text, null, null)
            }
            SmsStore.add(this, number, text)
            input.setText("")
            load()
        } catch (e: Exception) {
            Toast.makeText(this, "Не удалось отправить: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
