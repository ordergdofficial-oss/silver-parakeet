package com.example.sicnorp

import android.Manifest
import android.app.Activity
import android.app.Dialog
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Settings
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

fun placeCall(ctx: Context, number: String, account: PhoneAccountHandle? = null) {
    val n = number.trim()
    if (n.isEmpty()) return
    try {
        val extras = Bundle()
        if (account != null) extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, account)
        ctx.getSystemService(TelecomManager::class.java)
            .placeCall(Uri.fromParts("tel", n, null), extras)
    } catch (e: SecurityException) {
        Toast.makeText(ctx, "Нет разрешения на звонки", Toast.LENGTH_LONG).show()
    }
}

/** Звонок с выбором SIM: если SIM две и выбор не закреплён в настройках — спрашиваем. */
fun dialNumber(ctx: Context, number: String) {
    val n = number.trim()
    if (n.isEmpty()) return
    val sims = SimInfo.accounts(ctx)
    if (sims.size < 2) { placeCall(ctx, n); return }
    val pref = Prefs.simPref(ctx)
    val chosen = sims.firstOrNull { SimInfo.key(it.handle) == pref }
    if (chosen != null) { placeCall(ctx, n, chosen.handle); return }
    val items = sims.map { sim ->
        MenuItem("📞 " + sim.label, Space.GREEN, Space.GREEN_DARK) { placeCall(ctx, n, sim.handle) }
    }
    Space.showMenu(ctx, "С какой SIM звонить?", items)
}

fun lookupName(ctx: Context, number: String): String? {
    if (ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
    return try {
        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)
        )
        ctx.contentResolver.query(
            uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null
        )?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (e: Exception) { null }
}

class Entry(val title: String, val subtitle: String, val number: String, val subColor: Int = Space.TEXT_DIM)

class EntryAdapter(private val ctx: Context) : BaseAdapter() {
    var items: List<Entry> = emptyList()
        set(v) { field = v; notifyDataSetChanged() }

    override fun getCount() = items.size
    override fun getItem(i: Int) = items[i]
    override fun getItemId(i: Int) = i.toLong()

    override fun getView(i: Int, convertView: View?, parent: ViewGroup?): View {
        val v: LinearLayout
        val av: TextView
        val t: TextView
        val s: TextView
        if (convertView is LinearLayout && convertView.childCount == 2) {
            v = convertView
            av = v.getChildAt(0) as TextView
            val col = v.getChildAt(1) as LinearLayout
            t = col.getChildAt(0) as TextView
            s = col.getChildAt(1) as TextView
        } else {
            v = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(ctx.dp(12), ctx.dp(10), ctx.dp(16), ctx.dp(10))
                background = Space.cardWithPress(ctx)
            }
            av = TextView(ctx).apply {
                textSize = 20f
                gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
            t = TextView(ctx).apply { textSize = 18f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE) }
            s = TextView(ctx).apply { textSize = 14f }
            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(ctx.dp(12), 0, 0, 0)
                addView(t)
                addView(s)
            }
            v.addView(av, LinearLayout.LayoutParams(ctx.dp(46), ctx.dp(46)))
            v.addView(col, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        val e = items[i]
        val nick = Custom.get(ctx, e.number)?.nick
        t.text = if (!nick.isNullOrBlank()) nick else e.title
        s.text = e.subtitle
        s.setTextColor(e.subColor)
        Avatar.bind(ctx, av, e.title, e.number)
        return v
    }
}

class MainActivity : Activity() {

    private lateinit var contactsAdapter: EntryAdapter
    private lateinit var historyAdapter: EntryAdapter
    private lateinit var views: List<View>
    private lateinit var tabs: List<TextView>
    private lateinit var roleBtn: TextView
    private lateinit var overlayBtn: TextView
    private lateinit var search: EditText
    private var allContacts: List<Entry> = emptyList()

    private var curTab = 0

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", curTab)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Space.init(this)
        contactsAdapter = EntryAdapter(this)
        historyAdapter = EntryAdapter(this)

        window.statusBarColor = Space.BG_TOP
        window.navigationBarColor = Space.BG_TOP

        val content = FrameLayout(this)
        views = listOf(buildDial(), buildContacts(), buildHistory(), buildSettings())
        views.forEach { content.addView(it) }

        val tabRow = LinearLayout(this).apply {
            setBackgroundColor(Space.BAR)
            setPadding(dp(8), dp(8), dp(8), dp(10))
        }
        val tabNames = if (Space.isSpace) {
            listOf("🛸\nНабор", "👽\nКонтакты", "🌌\nИстория", "⚙️\nНастройки")
        } else {
            listOf("Набор", "Контакты", "История", "Настройки")
        }
        tabs = tabNames.mapIndexed { i, name ->
            TextView(this).apply {
                text = name
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(2), dp(8), dp(2), dp(8))
                layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply { setMargins(dp(3), 0, dp(3), 0) }
                setOnClickListener { showTab(i) }
            }
        }
        tabs.forEach { tabRow.addView(it) }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(content, LinearLayout.LayoutParams(MATCH, 0, 1f))
            addView(tabRow)
        }
        setContentView(FrameLayout(this).apply {
            addView(StarfieldView(this@MainActivity), FrameLayout.LayoutParams(MATCH, MATCH))
            addView(column, FrameLayout.LayoutParams(MATCH, MATCH))
        })
        showTab(savedInstanceState?.getInt("tab") ?: 0)

        requestPermissions(
            arrayOf(
                Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.WRITE_CONTACTS,
                Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.READ_CALL_LOG,
                Manifest.permission.POST_NOTIFICATIONS
            ), 1
        )
    }

    override fun onResume() {
        super.onResume()
        updateButtons()
        refreshSettings()
        contactsAdapter.notifyDataSetChanged()
        historyAdapter.notifyDataSetChanged()
        loadContacts()
        loadHistory()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        refreshSettings()
        loadContacts()
        loadHistory()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        updateButtons()
    }

    private fun showTab(index: Int) {
        curTab = index
        views.forEachIndexed { i, v -> v.visibility = if (i == index) View.VISIBLE else View.GONE }
        tabs.forEachIndexed { i, t ->
            val sel = i == index
            if (Space.isSpace) {
                t.setTextColor(if (sel) Space.INK else Space.TEXT_DIM)
                t.background = Space.rounded(
                    if (sel) Space.GREEN else Color.parseColor("#33FFFFFF"),
                    dp(18).toFloat(), Space.INK, if (sel) dp(2) else 0
                )
            } else {
                // обычная тема, как в первой версии: активная вкладка белая, остальные серые
                t.setTextColor(if (sel) Color.WHITE else Color.parseColor("#888888"))
                t.background = null
                t.textSize = 15f
                t.setPadding(0, dp(14), 0, dp(14))
            }
        }
    }

    // ---------- Клавиатура ----------
    private fun buildDial(): View {
        val number = EditText(this).apply {
            hint = "Номер телефона"
            inputType = InputType.TYPE_CLASS_PHONE
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setHintTextColor(Space.TEXT_DIM)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = Space.rounded(Space.FIELD, dp(26).toFloat(), Space.GREEN, dp(2))
        }
        val callBtn = Space.funPill(this, "🛸 Позвонить", Space.GREEN, Space.GREEN_DARK) {
            dial(number.text.toString())
        }
        val smsBtn = Space.funPill(this, "💬 SMS", Space.PURPLE, Space.PURPLE_DARK, Color.WHITE) {
            openSms(number.text.toString(), "")
        }
        val addBtn = Space.funPill(this, "➕ Контакт", Space.PURPLE, Space.PURPLE_DARK, Color.WHITE) {
            showAddContact(number.text.toString(), "")
        }
        Space.compact(this, smsBtn)
        Space.compact(this, addBtn)
        val pair = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(smsBtn, LinearLayout.LayoutParams(0, WRAP, 1f).apply { rightMargin = dp(6) })
            addView(addBtn, LinearLayout.LayoutParams(0, WRAP, 1f).apply { leftMargin = dp(6) })
        }
        roleBtn = Space.funPill(
            this, "Сделать Бобофон звонилкой по умолчанию", Space.PURPLE, Space.PURPLE_DARK, Color.WHITE
        ) { requestDialerRole() }
        overlayBtn = Space.funPill(
            this, "Разрешить окно звонка поверх экрана", Space.PURPLE, Space.PURPLE_DARK, Color.WHITE
        ) { requestOverlay() }

        fun gap(top: Int) = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(top) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(16), dp(24), dp(16))
            if (Space.isSpace) addView(UfoView(this@MainActivity), LinearLayout.LayoutParams(dp(170), dp(119)))
            addView(number, gap(12))
            addView(callBtn, gap(16))
            addView(pair, gap(12))
            addView(roleBtn, gap(16))
            addView(overlayBtn, gap(12))
        }
        return ScrollView(this).apply {
            isFillViewport = true
            addView(box, FrameLayout.LayoutParams(MATCH, WRAP))
        }
    }

    private fun isDefaultDialer() =
        getSystemService(TelecomManager::class.java).defaultDialerPackage == packageName

    private fun updateButtons() {
        roleBtn.visibility = if (isDefaultDialer()) View.GONE else View.VISIBLE
        overlayBtn.visibility = if (Settings.canDrawOverlays(this)) View.GONE else View.VISIBLE
    }

    /** Разрешение «Поверх других приложений» нужно для всплывающего окна звонка. */
    private fun requestOverlay() {
        startActivityForResult(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")), 3
        )
    }

    private fun requestDialerRole() {
        val intent = if (Build.VERSION.SDK_INT >= 29) {
            getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_DIALER)
        } else {
            Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
                .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName)
        }
        startActivityForResult(intent, 2)
    }

    // ---------- Контакты ----------
    private fun buildContacts(): View {
        search = EditText(this).apply {
            hint = "Поиск"
            setTextColor(Color.WHITE)
            setHintTextColor(Space.TEXT_DIM)
            setPadding(dp(18), dp(14), dp(18), dp(14))
            background = Space.rounded(Space.FIELD, dp(24).toFloat(), Space.GREEN, dp(2))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) = filterContacts()
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        val list = styleList(ListView(this)).apply {
            adapter = contactsAdapter
            setOnItemClickListener { _, _, i, _ -> dial(contactsAdapter.items[i].number) }
            setOnItemLongClickListener { _, _, i, _ ->
                showEntryMenu(contactsAdapter.items[i], false)
                true
            }
        }
        val addContactBtn = Space.funPill(this, Space.pick("➕", "+"), Space.GREEN, Space.GREEN_DARK) { showAddContact("", "") }
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(search, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(addContactBtn, LinearLayout.LayoutParams(WRAP, WRAP).apply { leftMargin = dp(8) })
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(topRow, LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(12), dp(12), dp(12), 0) })
            addView(list, LinearLayout.LayoutParams(MATCH, 0, 1f))
        }
    }

    private fun filterContacts() {
        val q = search.text.toString().trim()
        contactsAdapter.items =
            if (q.isEmpty()) allContacts
            else allContacts.filter { it.title.contains(q, true) || it.number.contains(q) }
    }

    private fun loadContacts() {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return
        Thread {
            val list = ArrayList<Entry>()
            val seen = HashSet<String>()
            try {
                val p = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
                contentResolver.query(
                    p,
                    arrayOf(
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                    ),
                    null, null,
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE LOCALIZED ASC"
                )?.use { c ->
                    while (c.moveToNext()) {
                        val name = c.getString(0) ?: ""
                        val num = c.getString(1) ?: continue
                        if (seen.add(name + num.filter { it.isDigit() })) {
                            list.add(Entry(name.ifBlank { num }, num, num))
                        }
                    }
                }
            } catch (e: Exception) { /* нет доступа */ }
            // контакты, записанные на SIM (если телефон отдаёт их приложениям)
            try {
                var simAdded = false
                contentResolver.query(
                    Uri.parse("content://icc/adn"), arrayOf("name", "number"), null, null, null
                )?.use { c ->
                    while (c.moveToNext()) {
                        val name = c.getString(0) ?: ""
                        val num = c.getString(1) ?: continue
                        if (seen.add(name + num.filter { it.isDigit() })) {
                            list.add(Entry(name.ifBlank { num }, "💳 SIM · $num", num))
                            simAdded = true
                        }
                    }
                }
                if (simAdded) list.sortBy { it.title.lowercase() }
            } catch (e: Exception) { /* SIM недоступна */ }
            runOnUiThread { allContacts = list; filterContacts() }
        }.start()
    }

    // ---------- История ----------
    private fun styleList(lv: ListView): ListView {
        lv.setDivider(ColorDrawable(Color.TRANSPARENT))
        lv.dividerHeight = dp(8)
        lv.setPadding(dp(12), dp(12), dp(12), dp(12))
        lv.clipToPadding = false
        lv.setSelector(ColorDrawable(Color.TRANSPARENT))
        lv.isVerticalScrollBarEnabled = false
        return lv
    }

    private fun buildHistory(): View = styleList(ListView(this)).apply {
        adapter = historyAdapter
        setOnItemClickListener { _, _, i, _ -> dial(historyAdapter.items[i].number) }
        setOnItemLongClickListener { _, _, i, _ ->
            showEntryMenu(historyAdapter.items[i], true)
            true
        }
    }

    private fun loadHistory() {
        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return
        Thread {
            val list = ArrayList<Entry>()
            val fmt = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())
            try {
                contentResolver.query(
                    CallLog.Calls.CONTENT_URI,
                    arrayOf(
                        CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME,
                        CallLog.Calls.TYPE, CallLog.Calls.DATE
                    ),
                    null, null, "${CallLog.Calls.DATE} DESC"
                )?.use { c ->
                    while (c.moveToNext() && list.size < 200) {
                        val num = c.getString(0) ?: ""
                        val name = c.getString(1)
                        val type = c.getInt(2)
                        val date = fmt.format(Date(c.getLong(3)))
                        val (label, color) = when (type) {
                            CallLog.Calls.INCOMING_TYPE -> "↙ Входящий" to Space.TEXT_DIM
                            CallLog.Calls.OUTGOING_TYPE -> "↗ Исходящий" to Space.TEXT_DIM
                            CallLog.Calls.MISSED_TYPE -> "✖ Пропущенный" to 0xFFFF8A7A.toInt()
                            CallLog.Calls.REJECTED_TYPE -> "✖ Отклонённый" to 0xFFFF8A7A.toInt()
                            else -> "Звонок" to Space.TEXT_DIM
                        }
                        val title = when {
                            !name.isNullOrBlank() -> name
                            num.isNotBlank() -> num
                            else -> "Скрытый номер"
                        }
                        list.add(Entry(title, "$label · $date", num, color))
                    }
                }
            } catch (e: Exception) { /* нет доступа */ }
            runOnUiThread { historyAdapter.items = list }
        }.start()
    }

    // ---------- Меню записи, SMS, блокировка ----------
    private fun openSms(number: String, name: String) {
        val n = number.trim()
        if (n.isEmpty()) {
            Toast.makeText(this, "Введите номер", Toast.LENGTH_SHORT).show()
            return
        }
        startActivity(
            Intent(this, SmsActivity::class.java).putExtra("number", n).putExtra("name", name)
        )
    }

    private fun blockNumber(number: String) {
        if (Blocklist.add(this, number)) {
            Toast.makeText(this, "🚫 $number заблокирован", Toast.LENGTH_LONG).show()
            refreshSettings()
        }
    }

    private fun showEntryMenu(e: Entry, fromHistory: Boolean) {
        if (e.number.isBlank()) return
        val items = ArrayList<MenuItem>()
        items.add(MenuItem("📞 Позвонить", Space.GREEN, Space.GREEN_DARK) { dial(e.number) })
        items.add(MenuItem("💬 Написать сообщение", Space.PURPLE, Space.PURPLE_DARK, Color.WHITE) {
            openSms(e.number, e.title)
        })
        items.add(MenuItem("👤 Перейти к контакту", Space.PURPLE, Space.PURPLE_DARK, Color.WHITE) {
            openContact(e)
        })
        if (fromHistory) {
            items.add(MenuItem("➕ Добавить в контакты", Space.GREY, Space.GREY_DARK, Color.WHITE) {
                showAddContact(e.number, "")
            })
        }
        items.add(MenuItem("🚫 Заблокировать", Space.ORANGE, Space.ORANGE_DARK, Color.WHITE) {
            blockNumber(e.number)
        })
        Space.showMenu(this, e.title, items)
    }

    private fun openContact(e: Entry) {
        startActivity(
            Intent(this, ContactActivity::class.java)
                .putExtra("number", e.number)
                .putExtra("name", e.title)
        )
    }

    private fun dial(number: String) = dialNumber(this, number)

    // ---------- Новый контакт ----------
    private fun showAddContact(prefillNumber: String, prefillName: String) {
        val nameField = Space.field(this, "Имя", false)
        nameField.setText(prefillName)
        val numField = Space.field(this, "Номер", true)
        numField.setText(prefillNumber)

        var toSim = Prefs.useSim(this)
        val phoneBtn = Space.funPill(this, "📱 Телефон", Space.GREEN, Space.GREEN_DARK) {}
        val simBtn = Space.funPill(this, "💳 SIM", Space.GREY, Space.GREY_DARK) {}
        fun paint() {
            Space.setToggle(this, phoneBtn, !toSim)
            Space.setToggle(this, simBtn, toSim)
        }
        phoneBtn.setOnClickListener { toSim = false; paint() }
        simBtn.setOnClickListener { toSim = true; paint() }
        paint()

        val cancelBtn = Space.funPill(this, "Отмена", Space.GREY, Space.GREY_DARK, Color.WHITE) {}
        val saveBtn = Space.funPill(this, "Сохранить", Space.GREEN, Space.GREEN_DARK) {}
        Space.compact(this, cancelBtn)
        Space.compact(this, saveBtn)

        fun twoButtons(a: View, b: View) = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(a, LinearLayout.LayoutParams(0, WRAP, 1f).apply { rightMargin = dp(6) })
            addView(b, LinearLayout.LayoutParams(0, WRAP, 1f).apply { leftMargin = dp(6) })
        }
        fun gap(top: Int) = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(top) }

        val hint = TextView(this).apply {
            text = "Куда сохранить:"
            textSize = 14f
            setTextColor(Space.TEXT_DIM)
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(nameField, gap(4))
            addView(numField, gap(10))
            addView(hint, gap(14))
            addView(twoButtons(phoneBtn, simBtn), gap(6))
            addView(twoButtons(cancelBtn, saveBtn), gap(14))
        }
        val d: Dialog = Space.dialog(this, "➕ Новый контакт", body)

        cancelBtn.setOnClickListener { d.dismiss() }
        saveBtn.setOnClickListener {
            val n = numField.text.toString().trim()
            if (n.isEmpty()) {
                Toast.makeText(this, "Введите номер", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (checkSelfPermission(Manifest.permission.WRITE_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(
                    arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS), 1
                )
                Toast.makeText(this, "Разрешите запись контактов и нажмите ещё раз", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val nm = nameField.text.toString().trim().ifEmpty { n }
            val sim = toSim
            Thread {
                val result = ContactsStore.add(this, nm, n, sim)
                runOnUiThread {
                    Toast.makeText(this, result.second, Toast.LENGTH_LONG).show()
                    if (result.first) {
                        d.dismiss()
                        loadContacts()
                    }
                }
            }.start()
        }
        d.show()
    }

    // ---------- Настройки ----------
    private lateinit var storagePhoneBtn: TextView
    private lateinit var storageSimBtn: TextView
    private lateinit var blockedBox: LinearLayout
    private lateinit var themeSpaceBtn: TextView
    private lateinit var themeClassicBtn: TextView
    private lateinit var simBox: LinearLayout

    private fun sectionTitle(text: String) = TextView(this).apply {
        this.text = Space.t(text)
        textSize = 18f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Space.GREEN)
        setShadowLayer(4f, 0f, 2f, Space.INK)
    }

    private fun infoText(text: String) = TextView(this).apply {
        this.text = Space.t(text)
        textSize = 14f
        setTextColor(Space.TEXT_DIM)
    }

    private fun buildSettings(): View {
        fun gap(top: Int) = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(top) }

        // 0. Тема
        themeSpaceBtn = Space.funPill(this, "🛸 Космос", Space.GREEN, Space.GREEN_DARK) { changeTheme(true) }
        themeClassicBtn = Space.funPill(this, "Обычная", Space.GREY, Space.GREY_DARK) { changeTheme(false) }
        val themeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(themeSpaceBtn, LinearLayout.LayoutParams(0, WRAP, 1f).apply { rightMargin = dp(6) })
            addView(themeClassicBtn, LinearLayout.LayoutParams(0, WRAP, 1f).apply { leftMargin = dp(6) })
        }

        // 0.5 SIM для звонков
        simBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // 1. Куда сохранять контакты
        storagePhoneBtn = Space.funPill(this, "📱 Телефон", Space.GREEN, Space.GREEN_DARK) {
            Prefs.setUseSim(this, false)
            refreshSettings()
        }
        storageSimBtn = Space.funPill(this, "💳 SIM", Space.GREY, Space.GREY_DARK) {
            Prefs.setUseSim(this, true)
            refreshSettings()
        }
        val storageRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(storagePhoneBtn, LinearLayout.LayoutParams(0, WRAP, 1f).apply { rightMargin = dp(6) })
            addView(storageSimBtn, LinearLayout.LayoutParams(0, WRAP, 1f).apply { leftMargin = dp(6) })
        }

        // 2. Чёрный список
        val blockField = Space.field(this, "Номер для блокировки", true)
        val blockBtn = Space.funPill(this, Space.pick("🚫", "Блок"), Space.ORANGE, Space.ORANGE_DARK, Color.WHITE) {
            val n = blockField.text.toString().trim()
            if (n.isNotEmpty()) {
                blockNumber(n)
                blockField.setText("")
            }
        }
        val blockRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(blockField, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(blockBtn, LinearLayout.LayoutParams(WRAP, WRAP).apply { leftMargin = dp(8) })
        }
        blockedBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // 3. HD-звонки
        val hdBtn = Space.funPill(this, "Открыть настройки сети", Space.PURPLE, Space.PURPLE_DARK, Color.WHITE) {
            openNetworkSettings()
        }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(24))
            addView(sectionTitle("🎨 Тема"))
            addView(themeRow, gap(10))
            addView(sectionTitle("📶 С какой SIM звонить"), gap(28))
            addView(simBox, gap(10))
            addView(sectionTitle("Новые контакты сохранять:"), gap(28))
            addView(storageRow, gap(10))
            addView(infoText("Запись на SIM работает не на всех телефонах. Если SIM не пустит приложение, контакт сохранится в телефон."), gap(8))
            addView(sectionTitle("🚫 Чёрный список"), gap(28))
            addView(blockRow, gap(10))
            addView(blockedBox, gap(6))
            addView(sectionTitle("📡 HD-звонки"), gap(28))
            addView(infoText("HD-звук (VoLTE / HD Voice) включается оператором и самим телефоном: Настройки → SIM / Мобильная сеть → «HD-вызовы» или VoLTE. Если связь идёт в HD, в окне звонка появится значок HD."), gap(8))
            addView(hdBtn, gap(12))
        }
        return ScrollView(this).apply { addView(box, FrameLayout.LayoutParams(MATCH, WRAP)) }
    }

    private fun changeTheme(space: Boolean) {
        if (Prefs.spaceTheme(this) == space) return
        Prefs.setSpaceTheme(this, space)
        recreate()
    }

    private fun refreshSimChoice() {
        simBox.removeAllViews()
        val sims = SimInfo.accounts(this)
        if (sims.size < 2) {
            simBox.addView(
                infoText(
                    "Найдена одна SIM или нет доступа. Если SIM две, разрешите приложению «Телефон» — " +
                        "тогда здесь появится выбор."
                )
            )
            return
        }
        val pref = Prefs.simPref(this)
        fun addOption(text: String, key: String) {
            val b = Space.funPill(this, text, Space.GREEN, Space.GREEN_DARK) {
                Prefs.setSimPref(this, key)
                refreshSimChoice()
            }
            Space.setToggle(this, b, pref == key)
            simBox.addView(b, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })
        }
        addOption("❓ Спрашивать каждый раз", "")
        for (s in sims) addOption("📞 " + s.label, SimInfo.key(s.handle))
    }

    private fun refreshSettings() {
        Space.setToggle(this, themeSpaceBtn, Space.isSpace)
        Space.setToggle(this, themeClassicBtn, !Space.isSpace)
        refreshSimChoice()
        val sim = Prefs.useSim(this)
        Space.setToggle(this, storagePhoneBtn, !sim)
        Space.setToggle(this, storageSimBtn, sim)

        blockedBox.removeAllViews()
        val blocked = Blocklist.list(this)
        if (blocked.isEmpty()) {
            blockedBox.addView(infoText("Пока никого 👽"))
            return
        }
        for (n in blocked) {
            val num = TextView(this).apply {
                text = n
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
            }
            val unblock = TextView(this).apply {
                text = "Разблокировать"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setPadding(dp(12), dp(8), dp(12), dp(8))
                background = Space.rounded(Space.ORANGE, dp(16).toFloat(), Space.INK, dp(2))
                setOnClickListener {
                    Blocklist.remove(this@MainActivity, n)
                    refreshSettings()
                }
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(10), dp(12), dp(10))
                background = Space.card(this@MainActivity)
                addView(num, LinearLayout.LayoutParams(0, WRAP, 1f))
                addView(unblock)
            }
            blockedBox.addView(row, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })
        }
    }

    private fun openNetworkSettings() {
        try {
            startActivity(Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS))
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
            } catch (e2: Exception) {
                Toast.makeText(this, "Откройте настройки сети вручную", Toast.LENGTH_LONG).show()
            }
        }
    }
}
