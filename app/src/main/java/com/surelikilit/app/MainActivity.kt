package com.surelikilit.app

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** Tek telefon sürümü: ayarlar ebeveyn şifresinin arkasında, her şey bu telefonda durur. */
class MainActivity : Activity() {

    private lateinit var st: Store
    private lateinit var root: LinearLayout
    private var unlocked = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        st = Store(this)
        val sv = ScrollView(this)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(32), dp(16), dp(32))
        }
        sv.addView(root)
        setContentView(sv)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onStop() {
        unlocked = false // uygulamadan çıkınca ayarlar tekrar şifre ister
        super.onStop()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun tv(t: String, size: Float = 16f, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(Color.parseColor("#12303B"))
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(6), 0, dp(6))
    }

    private fun btn(t: String, onClick: () -> Unit) = Button(this).apply {
        text = t
        setOnClickListener { onClick() }
    }

    private fun edit(hint: String, value: String = "", number: Boolean = false, pass: Boolean = false) =
        EditText(this).apply {
            this.hint = hint
            setText(value)
            if (number) inputType = InputType.TYPE_CLASS_NUMBER
            if (pass) inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }

    private fun sw(label: String, on: Boolean) = Switch(this).apply {
        text = label; isChecked = on; setPadding(0, dp(8), 0, dp(8))
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_LONG).show()

    private fun render() {
        root.removeAllViews()
        root.addView(tv("Süreli Kilit", 28f, true))
        val c = st.config()
        when {
            c.pinHash.isEmpty() -> setupScreen()
            !unlocked -> gateScreen(c)
            else -> panelScreen(c)
        }
    }

    // 1) İlk kurulum: ad ve şifre
    private fun setupScreen() {
        root.addView(tv("İlk kurulum", 18f, true))
        root.addView(tv("Şifreyi yalnızca ebeveyn bilmeli. Ayarları açmak ve süre dolunca YouTube'u açmak için gerekir.", 14f))
        val name = edit("Çocuğun adı")
        val pin = edit("Ebeveyn şifresi (en az 4 rakam)", number = true, pass = true)
        root.addView(name); root.addView(pin)
        root.addView(btn("Kaydet") {
            val p = pin.text.toString().trim()
            if (p.length < 4) { toast("Şifre en az 4 rakam olmalı"); return@btn }
            st.saveConfig(Config(childName = name.text.toString().trim().ifEmpty { "Çocuk" }, pinHash = K.hash(p)))
            unlocked = true
            render()
        })
    }

    // 2) Şifre kapısı
    private fun gateScreen(c: Config) {
        root.addView(tv("Ayarlar ebeveyn şifresiyle açılır.", 16f))
        val pin = edit("Ebeveyn şifresi", number = true, pass = true)
        root.addView(pin)
        root.addView(btn("Aç") {
            if (K.hash(pin.text.toString().trim()) == c.pinHash) { unlocked = true; render() } else toast("Şifre yanlış")
        })
    }

    // 3) Panel
    private fun panelScreen(c: Config) {
        st.rollover()
        val usedMin = st.usedSec / 60
        val remMin = c.todayLimitMin() - usedMin
        root.addView(tv("${c.childName}, bugün", 18f, true))
        root.addView(tv("Kalan: ${K.fmtMin(remMin)}  (hak ${K.fmtMin(c.todayLimitMin())})\nKullanılan: ${K.fmtMin(usedMin)}  ·  Shorts: ${st.shortsSec / 60}/${c.shortsLimit} dk", 16f))

        val accOn = (Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "")
            .contains("$packageName/")
        val dpm = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = ComponentName(this, AdminReceiver::class.java)
        val adminOn = dpm.isAdminActive(admin)

        root.addView(tv("Koruma servisi: ${if (accOn) "AÇIK" else "KAPALI"}", 16f, true))
        if (!accOn) {
            root.addView(tv("Erişilebilirlik > Yüklü uygulamalar > Süreli Kilit Koruma > Aç. Açılamıyorsa önce Ayarlar > Uygulamalar > Süreli Kilit > ⋮ > Kısıtlanmış ayarlara izin ver.", 14f))
        }
        root.addView(btn("Erişilebilirlik ayarlarını aç") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
        root.addView(tv("Silme koruması: ${if (adminOn) "AÇIK" else "KAPALI"}", 16f, true))
        if (!adminOn) {
            root.addView(btn("Silme korumasını aç") {
                val i = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                i.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Uygulamanın silinmesini zorlaştırır.")
                startActivity(i)
            })
        }

        root.addView(btn(if (c.locked) "YouTube kilidini aç" else "YouTube'u şimdi kilitle") {
            st.saveConfig(c.copy(locked = !c.locked)); render()
        })
        root.addView(btn("+15 dk ek süre") { addExtra(c, 15) })
        root.addView(btn("-15 dk") { addExtra(c, -15) })
        root.addView(btn("Bugünün sayacını sıfırla") { st.usedSec = 0; st.shortsSec = 0; render() })

        root.addView(tv("Günlük limit (dakika)", 16f, true))
        val names = listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")
        val limitEdits = names.mapIndexed { i, n ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(tv(n, 16f).apply { minWidth = dp(56) })
            val e = edit("dk", c.limits[i].toString(), number = true)
            row.addView(e, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            root.addView(row)
            e
        }
        root.addView(tv("Shorts limiti (dk, 0 = kapalı)", 16f, true))
        val shorts = edit("dk", c.shortsLimit.toString(), number = true)
        root.addView(shorts)

        val bed = sw("Uyku vakti", c.bedOn)
        val bedF = edit("Başlangıç (SS:dd)", c.bedFrom)
        val bedT = edit("Bitiş (SS:dd)", c.bedTo)
        root.addView(bed); root.addView(bedF); root.addView(bedT)
        val sch = sw("Okul saati (hafta içi)", c.schoolOn)
        val schF = edit("Başlangıç (SS:dd)", c.schoolFrom)
        val schT = edit("Bitiş (SS:dd)", c.schoolTo)
        root.addView(sch); root.addView(schF); root.addView(schT)
        val kids = sw("Sadece YouTube Kids (normal YouTube kapalı)", c.kidsOnly)
        root.addView(kids)
        val newPin = edit("Yeni şifre (boş bırakırsan değişmez)", number = true, pass = true)
        root.addView(newPin)

        root.addView(btn("Ayarları kaydet") {
            var pinHash = c.pinHash
            val np = newPin.text.toString().trim()
            if (np.isNotEmpty()) {
                if (np.length < 4) { toast("Şifre en az 4 rakam olmalı"); return@btn }
                pinHash = K.hash(np)
            }
            st.saveConfig(
                c.copy(
                    limits = limitEdits.map { (it.text.toString().toLongOrNull() ?: 0L).coerceIn(0L, 600L) },
                    shortsLimit = (shorts.text.toString().toLongOrNull() ?: 0L).coerceIn(0L, 600L),
                    bedOn = bed.isChecked, bedFrom = bedF.text.toString().trim(), bedTo = bedT.text.toString().trim(),
                    schoolOn = sch.isChecked, schoolFrom = schF.text.toString().trim(), schoolTo = schT.text.toString().trim(),
                    kidsOnly = kids.isChecked, pinHash = pinHash
                )
            )
            toast("Kaydedildi")
            render()
        })

        root.addView(tv("Son günler", 16f, true))
        val days = st.hist.split("\n").filter { it.isNotBlank() }.reversed()
        val sb = StringBuilder("Bugün:  $usedMin dk  (Shorts ${st.shortsSec / 60} dk)\n")
        for (l in days) {
            val p = l.split(",")
            if (p.size == 3) sb.append("${p[0]}:  ${(p[1].toLongOrNull() ?: 0L) / 60} dk  (Shorts ${(p[2].toLongOrNull() ?: 0L) / 60} dk)\n")
        }
        root.addView(tv(sb.toString(), 14f))
        root.addView(tv("Teşhis: ${st.dbg}", 12f))
        root.addView(btn("Yenile") { render() })
        root.addView(btn("Ayarları kapat") { unlocked = false; render() })
    }

    private fun addExtra(c: Config, delta: Long) {
        val base = if (c.extraDate == K.today()) c.extraMin else 0L
        st.saveConfig(c.copy(extraMin = (base + delta).coerceAtLeast(0L), extraDate = K.today()))
        render()
    }
}
