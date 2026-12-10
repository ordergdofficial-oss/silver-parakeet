package com.example.sicnorp

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Карточка контакта: позвонить, написать, заблокировать и настроить внешний вид. */
class ContactActivity : Activity() {

    private lateinit var number: String
    private var name = ""
    private var emoji: String? = null
    private var color: Int? = null

    private lateinit var avatar: TextView
    private lateinit var nickField: EditText
    private lateinit var emojiBox: LinearLayout
    private lateinit var colorBox: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Space.init(this)
        window.statusBarColor = Space.BG_TOP
        window.navigationBarColor = Space.BG_TOP
        number = intent.getStringExtra("number")?.trim() ?: ""
        if (number.isEmpty()) { finish(); return }
        name = intent.getStringExtra("name")?.takeIf { it.isNotBlank() } ?: number

        val saved = Custom.get(this, number)
        emoji = saved?.emoji
        color = saved?.color

        // --- шапка
        avatar = TextView(this)
        avatar.textSize = 44f
        avatar.gravity = Gravity.CENTER
        avatar.typeface = Typeface.DEFAULT_BOLD

        val nameTv = TextView(this)
        nameTv.text = name
        nameTv.textSize = 26f
        nameTv.typeface = Typeface.DEFAULT_BOLD
        nameTv.setTextColor(Color.WHITE)
        nameTv.gravity = Gravity.CENTER
        val numTv = TextView(this)
        numTv.text = number
        numTv.textSize = 16f
        numTv.setTextColor(Space.TEXT_DIM)
        numTv.gravity = Gravity.CENTER

        // --- действия
        val actions = LinearLayout(this)
        actions.orientation = LinearLayout.HORIZONTAL
        actions.gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
        actions.addView(
            Space.funButton(this, "📞", "Позвонить", Space.GREEN, Space.GREEN_DARK,
                sizeDp = 64, radiusDp = 24, icon = R.drawable.ic_call) { dialNumber(this, number) }
        )
        actions.addView(
            Space.funButton(this, "💬", "Сообщение", Space.PURPLE, Space.PURPLE_DARK,
                sizeDp = 64, radiusDp = 24, icon = R.drawable.ic_sms) {
                startActivity(
                    Intent(this, SmsActivity::class.java).putExtra("number", number).putExtra("name", name)
                )
            }
        )
        actions.addView(
            Space.funButton(this, "🚫", "Блок", Space.ORANGE, Space.ORANGE_DARK,
                sizeDp = 64, radiusDp = 24, icon = R.drawable.ic_block) {
                if (Blocklist.add(this, number)) {
                    Toast.makeText(this, "🚫 $number заблокирован", Toast.LENGTH_LONG).show()
                }
            }
        )

        // --- оформление
        nickField = Space.field(this, "Псевдоним (вместо имени)", false)
        nickField.setText(saved?.nick ?: "")
        nickField.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) { updatePreview() }
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
        })

        emojiBox = LinearLayout(this)
        emojiBox.orientation = LinearLayout.VERTICAL
        colorBox = LinearLayout(this)
        colorBox.orientation = LinearLayout.HORIZONTAL
        colorBox.gravity = Gravity.CENTER

        val saveBtn = Space.funPill(this, "Сохранить оформление", Space.GREEN, Space.GREEN_DARK) {
            val nick = nickField.text.toString().trim().ifEmpty { null }
            if (emoji == null && color == null && nick == null) {
                Custom.clear(this, number)
            } else {
                Custom.save(this, number, CustomInfo(emoji, color, nick))
            }
            Toast.makeText(this, "Сохранено", Toast.LENGTH_SHORT).show()
            finish()
        }
        val resetBtn = Space.funPill(this, "Сбросить", Space.GREY, Space.GREY_DARK, Color.WHITE) {
            emoji = null
            color = null
            nickField.setText("")
            Custom.clear(this, number)
            buildPickers()
            updatePreview()
        }

        fun gap(top: Int) = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(top) }
        fun title(text: String) = TextView(this).apply {
            this.text = Space.t(text)
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Space.GREEN)
        }

        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(24), dp(20), dp(28))
        box.addView(avatar, LinearLayout.LayoutParams(dp(104), dp(104)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        box.addView(nameTv, gap(12))
        box.addView(numTv, gap(2))
        box.addView(actions, gap(22))
        box.addView(title("🎨 Оформление контакта"), gap(30))
        box.addView(emojiBox, gap(10))
        box.addView(colorBox, gap(12))
        box.addView(nickField, gap(14))
        box.addView(saveBtn, gap(18))
        box.addView(resetBtn, gap(10))

        val systemUri = systemContactUri()
        if (systemUri != null) {
            val open = Space.funPill(
                this, "Открыть в системных контактах", Space.PURPLE, Space.PURPLE_DARK, Color.WHITE
            ) {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, systemUri))
                } catch (e: Exception) {
                    Toast.makeText(this, "Не удалось открыть контакт", Toast.LENGTH_LONG).show()
                }
            }
            box.addView(open, gap(10))
        }

        val scroll = ScrollView(this)
        scroll.addView(box)
        val frame = FrameLayout(this)
        frame.addView(StarfieldView(this), FrameLayout.LayoutParams(MATCH, MATCH))
        frame.addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(frame)

        buildPickers()
        updatePreview()
    }

    private fun updatePreview() {
        val nick = nickField.text.toString().trim()
        val label = if (nick.isNotEmpty()) nick else name
        val initial = label.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "👤"
        avatar.text = emoji ?: initial
        val c = color ?: Avatar.palette[Math.abs(number.hashCode()) % Avatar.palette.size]
        val bg = GradientDrawable()
        bg.shape = GradientDrawable.OVAL
        bg.setColor(c)
        avatar.background = bg
        avatar.setTextColor(Color.WHITE)
    }

    /** Сетка значков и ряд цветов. */
    private fun buildPickers() {
        emojiBox.removeAllViews()
        val options = Avatar.emojis + "✖"   // последний — «без значка», останется первая буква
        var row: LinearLayout? = null
        for ((i, e) in options.withIndex()) {
            if (i % 6 == 0) {
                row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = Gravity.CENTER_HORIZONTAL
                emojiBox.addView(row, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(6) })
            }
            val selected = if (e == "✖") emoji == null else emoji == e
            val cell = TextView(this)
            cell.text = if (e == "✖") "Аа" else e
            cell.textSize = if (e == "✖") 16f else 22f
            cell.typeface = Typeface.DEFAULT_BOLD
            cell.setTextColor(Color.WHITE)
            cell.gravity = Gravity.CENTER
            cell.background = Space.rounded(
                if (selected) Space.GREEN else Space.FIELD, dp(14).toFloat(), Space.INK, dp(2)
            )
            if (selected) cell.setTextColor(Space.INK)
            cell.setOnClickListener {
                emoji = if (e == "✖") null else e
                buildPickers()
                updatePreview()
            }
            row?.addView(cell, LinearLayout.LayoutParams(dp(46), dp(46)).apply { setMargins(dp(4), 0, dp(4), 0) })
        }

        colorBox.removeAllViews()
        for (c in Avatar.palette) {
            val dot = View(this)
            val d = GradientDrawable()
            d.shape = GradientDrawable.OVAL
            d.setColor(c)
            if (color == c) d.setStroke(dp(4), Color.WHITE)
            dot.background = d
            dot.setOnClickListener {
                color = c
                buildPickers()
                updatePreview()
            }
            colorBox.addView(dot, LinearLayout.LayoutParams(dp(40), dp(40)).apply { setMargins(dp(6), 0, dp(6), 0) })
        }
    }

    private fun systemContactUri(): Uri? {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        return try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup._ID, ContactsContract.PhoneLookup.LOOKUP_KEY),
                null, null, null
            )?.use { c ->
                if (c.moveToFirst()) ContactsContract.Contacts.getLookupUri(c.getLong(0), c.getString(1)) else null
            }
        } catch (e: Exception) {
            null
        }
    }
}
