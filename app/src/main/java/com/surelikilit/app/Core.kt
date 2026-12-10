package com.surelikilit.app

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import org.json.JSONObject
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Sabitler ve küçük yardımcılar. */
object K {
    const val YT = "com.google.android.youtube"
    const val YTK = "com.google.android.apps.youtube.kids"

    /** Tarayıcı paketi -> adres çubuğu görünüm kimliği (en iyi çaba). */
    val BROWSERS = mapOf(
        "com.android.chrome" to "com.android.chrome:id/url_bar",
        "com.sec.android.app.sbrowser" to "com.sec.android.app.sbrowser:id/location_bar_edit_text",
        "org.mozilla.firefox" to "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
        "com.microsoft.emmx" to "com.microsoft.emmx:id/url_bar"
    )

    fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    fun nowHm(): String = SimpleDateFormat("HH:mm", Locale.US).format(Date())

    /** Pazartesi = 0 ... Pazar = 6 */
    fun dayIdx(): Int = (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 5) % 7

    fun hash(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    fun mins(t: String): Int {
        val p = t.split(":")
        return (p.getOrNull(0)?.trim()?.toIntOrNull() ?: 0) * 60 + (p.getOrNull(1)?.trim()?.toIntOrNull() ?: 0)
    }

    fun inRange(now: String, from: String, to: String): Boolean {
        val n = mins(now)
        val a = mins(from)
        val b = mins(to)
        return if (a <= b) n in a until b else (n >= a || n < b)
    }

    fun fmtMin(totalMin: Long): String {
        val m = if (totalMin < 0) 0 else totalMin
        return if (m >= 60) "${m / 60} sa ${(m % 60).toString().padStart(2, '0')} dk" else "$m dk"
    }
}

/** Ebeveynin belirlediği kurallar. Firestore'da families/{kod} belgesinde durur. */
data class Config(
    val childName: String = "Çocuk",
    val limits: List<Long> = listOf(45, 45, 45, 45, 45, 90, 90),
    val shortsLimit: Long = 10,
    val bedOn: Boolean = true,
    val bedFrom: String = "20:30",
    val bedTo: String = "07:00",
    val schoolOn: Boolean = true,
    val schoolFrom: String = "08:30",
    val schoolTo: String = "15:00",
    val locked: Boolean = false,
    val extraMin: Long = 0,
    val extraDate: String = "",
    val kidsOnly: Boolean = false,
    val pinHash: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "childName" to childName, "limits" to limits, "shortsLimit" to shortsLimit,
        "bedOn" to bedOn, "bedFrom" to bedFrom, "bedTo" to bedTo,
        "schoolOn" to schoolOn, "schoolFrom" to schoolFrom, "schoolTo" to schoolTo,
        "locked" to locked, "extraMin" to extraMin, "extraDate" to extraDate,
        "kidsOnly" to kidsOnly, "pinHash" to pinHash
    )

    fun toJson(): String {
        val m = HashMap(toMap())
        m["limits"] = limits.joinToString(",")
        return JSONObject(m as Map<*, *>).toString()
    }

    /** Bugünkü toplam hak (dakika), ek süre dahil. */
    fun todayLimitMin(): Long = limits[K.dayIdx()] + (if (extraDate == K.today()) extraMin else 0L)

    companion object {
        fun from(get: (String) -> Any?): Config {
            val d = Config()
            val lv = get("limits")
            val lim: List<Long> = when (lv) {
                is List<*> -> lv.mapNotNull { (it as? Number)?.toLong() }
                is String -> lv.split(",").mapNotNull { it.trim().toLongOrNull() }
                else -> emptyList()
            }
            return Config(
                childName = (get("childName") as? String) ?: d.childName,
                limits = if (lim.size == 7) lim else d.limits,
                shortsLimit = (get("shortsLimit") as? Number)?.toLong() ?: d.shortsLimit,
                bedOn = (get("bedOn") as? Boolean) ?: d.bedOn,
                bedFrom = (get("bedFrom") as? String) ?: d.bedFrom,
                bedTo = (get("bedTo") as? String) ?: d.bedTo,
                schoolOn = (get("schoolOn") as? Boolean) ?: d.schoolOn,
                schoolFrom = (get("schoolFrom") as? String) ?: d.schoolFrom,
                schoolTo = (get("schoolTo") as? String) ?: d.schoolTo,
                locked = (get("locked") as? Boolean) ?: d.locked,
                extraMin = (get("extraMin") as? Number)?.toLong() ?: d.extraMin,
                extraDate = (get("extraDate") as? String) ?: d.extraDate,
                kidsOnly = (get("kidsOnly") as? Boolean) ?: d.kidsOnly,
                pinHash = (get("pinHash") as? String) ?: d.pinHash
            )
        }

        fun fromJson(s: String?): Config {
            if (s.isNullOrEmpty()) return Config()
            return try {
                val j = JSONObject(s)
                from { k -> if (j.has(k)) j.get(k) else null }
            } catch (e: Exception) {
                Config()
            }
        }
    }
}

/** Telefonda saklanan yerel durum. Çocuk telefonunda süre sayacı burada durur (internet kesilse de çalışır). */
class Store(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("sk", Context.MODE_PRIVATE)

    var role: String?
        get() = p.getString("role", null)
        set(v) { p.edit().putString("role", v).apply() }
    var code: String?
        get() = p.getString("code", null)
        set(v) { p.edit().putString("code", v).apply() }
    var usedSec: Long
        get() = p.getLong("usedSec", 0)
        set(v) { p.edit().putLong("usedSec", v).apply() }
    var shortsSec: Long
        get() = p.getLong("shortsSec", 0)
        set(v) { p.edit().putLong("shortsSec", v).apply() }
    var usageDate: String
        get() = p.getString("usageDate", "") ?: ""
        set(v) { p.edit().putString("usageDate", v).apply() }
    var dbg: String
        get() = p.getString("dbg", "") ?: ""
        set(v) { p.edit().putString("dbg", v).apply() }
    var overrideUntil: Long
        get() = p.getLong("overrideUntil", 0)
        set(v) { p.edit().putLong("overrideUntil", v).apply() }

    fun config(): Config = Config.fromJson(p.getString("cfg", null))
    fun saveConfig(c: Config) { p.edit().putString("cfg", c.toJson()).apply() }

    /** Önceki günlerin özeti: "tarih,kullanılanSn,shortsSn" satırları, en yeni sonda. */
    var hist: String
        get() = p.getString("hist", "") ?: ""
        set(v) { p.edit().putString("hist", v).apply() }

    fun rollover() {
        if (usageDate != K.today()) {
            if (usageDate.isNotEmpty()) {
                val lines = (hist.split("\n").filter { it.isNotBlank() } + "$usageDate,$usedSec,$shortsSec").takeLast(6)
                hist = lines.joinToString("\n")
            }
            usedSec = 0
            shortsSec = 0
            usageDate = K.today()
        }
    }

    fun clearAll() { p.edit().clear().apply() }
}

class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Koruma kapanırsa uygulama silinebilir. Ebeveyn paneli çocuk telefonunu bir süre göremezse uyarı gösterir."
}
