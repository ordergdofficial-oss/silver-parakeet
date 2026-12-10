package com.example.sicnorp

import android.content.ContentProviderOperation
import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.BlockedNumberContract
import android.provider.ContactsContract
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import org.json.JSONArray
import android.widget.TextView
import org.json.JSONObject

object Prefs {
    fun sp(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences("bobofon", Context.MODE_PRIVATE)

    /** Куда сохранять новые контакты: true — на SIM, false — в телефон. */
    fun useSim(ctx: Context): Boolean = sp(ctx).getBoolean("store_sim", false)

    fun setUseSim(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean("store_sim", v).apply()
    }

    /** true — космическая тема, false — обычная. */
    fun spaceTheme(ctx: Context): Boolean = sp(ctx).getBoolean("theme_space", true)

    fun setSpaceTheme(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean("theme_space", v).apply()
    }

    /** С какой SIM звонить: пусто — спрашивать каждый раз, иначе ключ аккаунта (см. SimInfo.key). */
    fun simPref(ctx: Context): String = sp(ctx).getString("sim_pref", "") ?: ""

    fun setSimPref(ctx: Context, key: String) {
        sp(ctx).edit().putString("sim_pref", key).apply()
    }
}

class SimAcc(val handle: PhoneAccountHandle, val label: String)

object SimInfo {
    fun key(h: PhoneAccountHandle): String = h.componentName.flattenToString() + "|" + h.id

    /** SIM-карты, с которых можно звонить. Пусто, если нет разрешения «Телефон» или SIM одна. */
    fun accounts(ctx: Context): List<SimAcc> {
        return try {
            val tm = ctx.getSystemService(TelecomManager::class.java)
            val res = ArrayList<SimAcc>()
            for (h in tm.callCapablePhoneAccounts) {
                val acc = tm.getPhoneAccount(h)
                if (acc != null && !acc.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION)) continue
                val name = acc?.label?.toString()?.trim().orEmpty()
                val n = res.size + 1
                res.add(SimAcc(h, if (name.isEmpty() || name == "SIM $n") "SIM $n" else "SIM $n · $name"))
            }
            res
        } catch (e: Exception) {
            emptyList()
        }
    }
}

class CustomInfo(val emoji: String?, val color: Int?, val nick: String?)

/** Оформление контактов: свой значок, цвет и псевдоним. Хранится в приложении, ключ — номер. */
object Custom {
    private const val KEY = "custom"

    private fun key(number: String): String {
        val d = number.filter { it.isDigit() }
        return if (d.isEmpty()) number else d.takeLast(9)
    }

    private fun all(ctx: Context): JSONObject =
        try {
            JSONObject(Prefs.sp(ctx).getString(KEY, "{}"))
        } catch (e: Exception) {
            JSONObject()
        }

    fun get(ctx: Context, number: String): CustomInfo? {
        if (number.isBlank()) return null
        val o = all(ctx).optJSONObject(key(number)) ?: return null
        val emoji = o.optString("e", "").ifEmpty { null }
        val color = if (o.has("c")) o.optInt("c") else null
        val nick = o.optString("n", "").ifEmpty { null }
        if (emoji == null && color == null && nick == null) return null
        return CustomInfo(emoji, color, nick)
    }

    fun save(ctx: Context, number: String, info: CustomInfo) {
        val a = all(ctx)
        val o = JSONObject()
        if (info.emoji != null) o.put("e", info.emoji)
        if (info.color != null) o.put("c", info.color)
        if (info.nick != null) o.put("n", info.nick)
        a.put(key(number), o)
        Prefs.sp(ctx).edit().putString(KEY, a.toString()).apply()
    }

    fun clear(ctx: Context, number: String) {
        val a = all(ctx)
        a.remove(key(number))
        Prefs.sp(ctx).edit().putString(KEY, a.toString()).apply()
    }
}

object Avatar {
    val palette = intArrayOf(
        Color.parseColor("#8A4DFF"),
        Color.parseColor("#2FA8FF"),
        Color.parseColor("#FF6B3D"),
        Color.parseColor("#1FB84A"),
        Color.parseColor("#FF4FA3"),
        Color.parseColor("#E0A100")
    )

    val emojis = listOf(
        "👽", "🛸", "🚀", "🌍", "🪐", "⭐", "☄️", "🌙",
        "🤖", "😎", "🐱", "🦊", "🐼", "🎧", "❤️", "🔥"
    )

    /** Рисует кружок-аватар: свой значок и цвет, а если не заданы — первая буква имени. */
    fun bind(ctx: Context, tv: TextView, title: String, number: String) {
        val c = Custom.get(ctx, number)
        val initial = title.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "👤"
        tv.text = c?.emoji ?: initial
        val color = c?.color ?: palette[Math.abs(number.hashCode()) % palette.size]
        val bg = GradientDrawable()
        bg.shape = GradientDrawable.OVAL
        bg.setColor(color)
        tv.background = bg
        tv.setTextColor(Color.WHITE)
    }
}

/**
 * Чёрный список. Номера хранятся в приложении (CallService сбрасывает такие звонки сам), а если
 * Бобофон назначен звонилкой по умолчанию, то дополнительно дублируются в системный список блокировки.
 */
object Blocklist {
    private const val KEY = "blocked"

    fun list(ctx: Context): List<String> =
        (Prefs.sp(ctx).getStringSet(KEY, emptySet<String>()) ?: emptySet<String>()).toList().sorted()

    fun isBlocked(ctx: Context, number: String): Boolean {
        if (number.isBlank()) return false
        return list(ctx).any { PhoneNumberUtils.compare(ctx, it, number) }
    }

    fun add(ctx: Context, number: String): Boolean {
        val n = number.trim()
        if (n.isEmpty()) return false
        val set = HashSet(Prefs.sp(ctx).getStringSet(KEY, emptySet<String>()) ?: emptySet<String>())
        set.add(n)
        Prefs.sp(ctx).edit().putStringSet(KEY, set).apply()
        try {
            if (BlockedNumberContract.canCurrentUserBlockNumbers(ctx)) {
                val v = ContentValues()
                v.put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, n)
                ctx.contentResolver.insert(BlockedNumberContract.BlockedNumbers.CONTENT_URI, v)
            }
        } catch (e: Exception) {
            // системный список недоступен — остаётся список приложения
        }
        return true
    }

    fun remove(ctx: Context, number: String) {
        val set = HashSet(Prefs.sp(ctx).getStringSet(KEY, emptySet<String>()) ?: emptySet<String>())
        set.remove(number)
        Prefs.sp(ctx).edit().putStringSet(KEY, set).apply()
        try {
            if (BlockedNumberContract.canCurrentUserBlockNumbers(ctx)) {
                BlockedNumberContract.unblock(ctx, number)
            }
        } catch (e: Exception) {
            // ignore
        }
    }
}

object ContactsStore {
    /** Возвращает (успех, сообщение для пользователя). */
    fun add(ctx: Context, name: String, number: String, toSim: Boolean): Pair<Boolean, String> {
        if (toSim) {
            if (addSim(ctx, name, number)) return Pair(true, "💳 Контакт сохранён на SIM")
            return if (addPhone(ctx, name, number)) {
                Pair(true, "SIM не пустила приложение — сохранил в телефон 📱")
            } else {
                Pair(false, "Не удалось сохранить контакт")
            }
        }
        return if (addPhone(ctx, name, number)) {
            Pair(true, "📱 Контакт сохранён в телефон")
        } else {
            Pair(false, "Не удалось сохранить контакт")
        }
    }

    private fun addPhone(ctx: Context, name: String, number: String): Boolean {
        return try {
            val ops = ArrayList<ContentProviderOperation>()
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                    .build()
            )
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name)
                    .build()
            )
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, number)
                    .withValue(
                        ContactsContract.CommonDataKinds.Phone.TYPE,
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    )
                    .build()
            )
            ctx.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Запись на SIM через системный провайдер. На части телефонов он закрыт для приложений. */
    private fun addSim(ctx: Context, name: String, number: String): Boolean {
        return try {
            val v = ContentValues()
            v.put("tag", name)
            v.put("number", number)
            ctx.contentResolver.insert(Uri.parse("content://icc/adn"), v) != null
        } catch (e: Exception) {
            false
        }
    }
}

class SmsMsg(val body: String, val time: Long, val mine: Boolean)

/**
 * Отправленные из приложения SMS. Андроид не записывает в системную базу сообщения от программ,
 * которые не назначены SMS-приложением по умолчанию, поэтому историю «исходящих» храним сами.
 */
object SmsStore {
    private const val KEY = "sms_out"

    private fun all(ctx: Context): JSONArray =
        try {
            JSONArray(Prefs.sp(ctx).getString(KEY, "[]"))
        } catch (e: Exception) {
            JSONArray()
        }

    fun add(ctx: Context, number: String, body: String) {
        val arr = all(ctx)
        arr.put(
            JSONObject().put("a", number).put("t", System.currentTimeMillis()).put("b", body)
        )
        val out = JSONArray()
        val start = maxOf(0, arr.length() - 500)
        for (i in start until arr.length()) out.put(arr.get(i))
        Prefs.sp(ctx).edit().putString(KEY, out.toString()).apply()
    }

    fun forNumber(ctx: Context, number: String): List<SmsMsg> {
        val arr = all(ctx)
        val res = ArrayList<SmsMsg>()
        for (i in 0 until arr.length()) {
            try {
                val o = arr.getJSONObject(i)
                if (PhoneNumberUtils.compare(ctx, o.getString("a"), number)) {
                    res.add(SmsMsg(o.getString("b"), o.getLong("t"), true))
                }
            } catch (e: Exception) {
                // битая запись — пропускаем
            }
        }
        return res
    }
}
