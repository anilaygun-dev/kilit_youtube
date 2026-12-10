package com.surelikilit.app

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * Koruma servisi.
 * - Hangi uygulamanın açık olduğunu izler (YouTube ve tarayıcıda youtube.com).
 * - Açık kaldığı süreyi sayar (5 sn adımlarla).
 * - Süre/uyku/okul/kilit kuralı çiğnenirse YouTube'un üstüne kilit ekranı koyar.
 */
class GuardService : AccessibilityService() {

    private lateinit var st: Store
    private val h = Handler(Looper.getMainLooper())
    private var curPkg = ""
    private var ev = 0
    private var tk = 0
    private var lastEv = ""
    private var overlay: View? = null
    private var warned5 = false
    private var warned1 = false

    private val tick = object : Runnable {
        override fun run() {
            try { onTick() } catch (e: Exception) { /* servis çökmesin */ }
            h.postDelayed(this, 5000)
        }
    }

    override fun onServiceConnected() {
        st = Store(this)
        h.post(tick)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        removeOverlay()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e == null || e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val p = e.packageName?.toString() ?: return
        ev++
        lastEv = p
        if (p == "com.android.systemui" || p == packageName || p.contains("inputmethod") || p.contains("keyboard")) return
        curPkg = p
        if (overlay != null && !isWatched(p)) removeOverlay()
        if (isWatched(p)) evaluate()
    }

    private fun isWatched(p: String) = p == K.YT || K.BROWSERS.containsKey(p)

    private fun isYoutubeNow(): Boolean {
        if (curPkg == K.YT) return true
        val urlId = K.BROWSERS[curPkg] ?: return false
        val root = rootInActiveWindow ?: return false
        val nodes = root.findAccessibilityNodeInfosByViewId(urlId)
        for (n in nodes) {
            val t = n.text?.toString()?.lowercase() ?: continue
            if (t.contains("youtube.com") || t.contains("youtu.be")) return true
        }
        return false
    }

    private fun isShortsNow(): Boolean {
        if (curPkg != K.YT) return false
        val root = rootInActiveWindow ?: return false
        val ids = listOf(
            "com.google.android.youtube:id/reel_recycler",
            "com.google.android.youtube:id/reel_player_page_container",
            "com.google.android.youtube:id/reel_watch_fragment_root"
        )
        for (id in ids) {
            if (root.findAccessibilityNodeInfosByViewId(id).isNotEmpty()) return true
        }
        return false
    }

    private fun remainingSec(c: Config): Long = c.todayLimitMin() * 60 - st.usedSec

    /** Kilit gerekçesi (başlık, mesaj) veya null. */
    private fun lockReason(): Pair<String, String>? {
        val c = st.config()
        if (System.currentTimeMillis() < st.overrideUntil) return null
        if (c.locked) return "Kilitli" to "YouTube şu an ebeveyn tarafından kilitlendi."
        if (c.bedOn && K.inRange(K.nowHm(), c.bedFrom, c.bedTo)) return "Uyku vakti" to "YouTube ${c.bedTo} saatinde açılır."
        if (c.schoolOn && K.dayIdx() < 5 && K.inRange(K.nowHm(), c.schoolFrom, c.schoolTo))
            return "Okul saati" to "YouTube ${c.schoolTo} saatinde açılır."
        if (c.kidsOnly) return "Sadece YouTube Kids" to "Bu uygulama kapalı. YouTube Kids'i kullan."
        if (remainingSec(c) <= 0) return "Süre doldu" to "Bugünkü ${K.fmtMin(c.todayLimitMin())} bitti. Yarın görüşürüz."
        if (isShortsNow() && (c.shortsLimit == 0L || st.shortsSec >= c.shortsLimit * 60))
            return "Shorts kapalı" to "Bugünkü Shorts süren bitti. Normal videolara bakabilirsin."
        return null
    }

    private fun evaluate() {
        if (!::st.isInitialized || overlay != null) return
        st.rollover()
        if (!isYoutubeNow()) return
        val r = lockReason() ?: return
        showOverlay(r.first, r.second)
    }

    private fun onTick() {
        if (!::st.isInitialized) return
        st.rollover()
        val interactive = (getSystemService(POWER_SERVICE) as PowerManager).isInteractive
        // Olay kaçsa bile ön plandaki uygulamayı pencereden doğrudan oku.
        val rp = try { rootInActiveWindow?.packageName?.toString() } catch (e: Exception) { null }
        if (rp != null && rp != packageName && rp != "com.android.systemui" && !rp.contains("inputmethod") && !rp.contains("keyboard")) curPkg = rp
        tk++
        st.dbg = "olay=$ev, tik=$tk, son olay=$lastEv, ön plan=$curPkg, ekran=${if (interactive) "açık" else "kapalı"}, YouTube=${if (isYoutubeNow()) "evet" else "hayır"}"
        if (overlay != null && !isWatched(curPkg)) removeOverlay()

        if (interactive && overlay == null && isWatched(curPkg) && isYoutubeNow()) {
            st.usedSec = st.usedSec + 5
            if (isShortsNow()) st.shortsSec = st.shortsSec + 5
            warn()
            evaluate()
        }
    }

    private fun warn() {
        val c = st.config()
        val rem = remainingSec(c)
        if (rem > 300) { warned5 = false; warned1 = false }
        if (rem in 61..300 && !warned5) { warned5 = true; toast("5 dakikadan az kaldı") }
        if (rem in 1..60 && !warned1) { warned1 = true; toast("1 dakika kaldı!") }
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_LONG).show()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun showOverlay(title: String, msg: String) {
        if (overlay != null) return
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0B3A45"))
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        fun tv(t: String, size: Float, bold: Boolean = false) = TextView(this).apply {
            text = t; textSize = size; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(8), 0, dp(8))
        }
        root.addView(tv(title, 32f, true))
        root.addView(tv(msg, 18f))
        val pin = EditText(this).apply {
            hint = "Ebeveyn şifresi"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#88FFFFFF"))
            gravity = Gravity.CENTER
        }
        val err = tv("", 14f)
        val open = Button(this).apply {
            text = "Ebeveyn şifresiyle 15 dk aç"
            setOnClickListener {
                val c = st.config()
                if (c.pinHash.isNotEmpty() && K.hash(pin.text.toString().trim()) == c.pinHash) {
                    st.overrideUntil = System.currentTimeMillis() + 15 * 60_000L
                    removeOverlay()
                } else {
                    err.text = "Şifre yanlış."
                }
            }
        }
        val ok = Button(this).apply {
            text = "Tamam"
            setOnClickListener { removeOverlay(); performGlobalAction(GLOBAL_ACTION_HOME) }
        }
        root.addView(pin, LinearLayout.LayoutParams(dp(220), ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(err)
        root.addView(open)
        root.addView(ok)

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.OPAQUE
        )
        try {
            wm.addView(root, lp)
            overlay = root
        } catch (e: Exception) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    private fun removeOverlay() {
        val v = overlay ?: return
        try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(v) } catch (e: Exception) { }
        overlay = null
    }
}
