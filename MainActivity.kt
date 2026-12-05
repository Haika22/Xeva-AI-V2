package com.dirga.aifloating

import android.animation.*
import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.graphics.*
import android.graphics.drawable.*
import android.net.Uri
import android.os.*
import android.provider.MediaStore
import android.provider.Settings
import android.text.InputType
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.*
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.*

// =====================================================================
// 9 OTAK AI (semua lewat OpenRouter dengan satu kunci)
// =====================================================================
class AiHttpError(val code: Int, msg: String) : Exception(msg)

class Brain(val key: String, val name: String, val id: String)

object Brains {
    val ALL = listOf(
        Brain("claude", "Claude", "anthropic/claude-sonnet-5.5"),
        Brain("gpt", "GPT", "openai/gpt-6-luna"),
        Brain("gemini", "Gemini", "google/gemini-3.8-flash"),
        Brain("perplexity", "Perplexity", "perplexity/sonar"),
        Brain("kimi", "Kimi", "moonshotai/kimi-k3"),
        Brain("deepseek", "DeepSeek", "deepseek/deepseek-v4.1-flash"),
        Brain("llama", "Llama", "meta-llama/llama-3.3-70b-instruct"),
        Brain("qwen", "Qwen", "qwen/qwen3.8-flash"),
        Brain("glm", "GLM", "z-ai/glm-5.3-flash")
    )

    // urutan otak yang dipercaya untuk menggabungkan jawaban
    val MERGERS = listOf("claude", "gpt", "gemini", "deepseek", "kimi", "glm", "qwen", "llama", "perplexity")
}


// =====================================================================
// TEMA NEO BRUTALISM: border hitam tebal, bayangan keras, warna solid
// =====================================================================
object Ui {
    val INK = Color.parseColor("#111111")
    val CREAM = Color.parseColor("#FFF4D6")
    val YELLOW = Color.parseColor("#FFD93D")
    val PINK = Color.parseColor("#FF8FB8")
    val BLUE = Color.parseColor("#4D96FF")
    val LBLUE = Color.parseColor("#CFE2FF")
    val LPINK = Color.parseColor("#FFD6E6")
    val MINT = Color.parseColor("#7CE3B0")

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    fun heavy(): Typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)

    // kotak berborder tebal + bayangan keras di kanan-bawah
    fun box(ctx: Context, fill: Int, off: Int = 5, stroke: Int = 3): LayerDrawable {
        val o = dp(ctx, off)
        val shadow = GradientDrawable().apply { setColor(INK) }
        val face = GradientDrawable().apply {
            setColor(fill)
            setStroke(dp(ctx, stroke), INK)
        }
        return LayerDrawable(arrayOf<Drawable>(shadow, face)).apply {
            setLayerInset(0, o, o, 0, 0)
            setLayerInset(1, 0, 0, o, o)
        }
    }

    // pasang gaya neo ke view (padding sudah memperhitungkan bayangan)
    fun neo(v: View, fill: Int, off: Int = 5, padH: Int = 14, padV: Int = 10) {
        val c = v.context
        val o = dp(c, off)
        v.background = box(c, fill, off)
        v.setPadding(dp(c, padH), dp(c, padV), dp(c, padH) + o, dp(c, padV) + o)
    }

    // efek tertekan saat disentuh
    fun press(v: View, off: Int = 5) {
        val o = dp(v.context, off).toFloat()
        v.setOnTouchListener { view, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    view.translationX = o
                    view.translationY = o
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.translationX = 0f
                    view.translationY = 0f
                }
            }
            false
        }
    }

    fun btn(ctx: Context, label: String, fill: Int): Button =
        Button(ctx).apply {
            text = label
            isAllCaps = true
            textSize = 14f
            setTextColor(INK)
            typeface = heavy()
            stateListAnimator = null
            neo(this, fill, 5, 14, 12)
            press(this, 5)
        }

    // LayoutParams LinearLayout dengan margin (dalam dp). -1 = match, -2 = wrap
    fun lin(ctx: Context, w: Int = -1, h: Int = -2, l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0) =
        LinearLayout.LayoutParams(w, h).apply { setMargins(dp(ctx, l), dp(ctx, t), dp(ctx, r), dp(ctx, b)) }
}

// =====================================================================
// LOGO XEVI AI (gambar dari pengguna, dibingkai gaya neo brutalism)
// =====================================================================
class LogoView(ctx: Context) : ImageView(ctx) {
    init {
        setImageResource(R.drawable.xevi_logo)
        scaleType = ImageView.ScaleType.FIT_CENTER
        Ui.neo(this, Ui.INK, 5, 3, 3)
    }
}


// =====================================================================
// LAYAR PEMBUKA "XEVI AI"
// =====================================================================
class SplashActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this).apply { setBackgroundColor(Ui.CREAM) }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val logo = LogoView(this).apply { scaleX = 0f; scaleY = 0f }
        box.addView(logo, LinearLayout.LayoutParams(Ui.dp(this, 160), Ui.dp(this, 160)))

        val title = TextView(this).apply {
            text = "XEVI AI"
            textSize = 42f
            typeface = Ui.heavy()
            setTextColor(Ui.INK)
            letterSpacing = 0.05f
            gravity = Gravity.CENTER
            setShadowLayer(1f, Ui.dp(this@SplashActivity, 4).toFloat(), Ui.dp(this@SplashActivity, 4).toFloat(), Ui.PINK)
            alpha = 0f
            translationY = Ui.dp(this@SplashActivity, 30).toFloat()
        }
        box.addView(title, Ui.lin(this, -2, -2, 0, 18, 0, 0))

        val sub = TextView(this).apply {
            text = "ASISTEN AI MENGAMBANG"
            textSize = 12f
            typeface = Ui.heavy()
            setTextColor(Ui.INK)
            gravity = Gravity.CENTER
            alpha = 0f
        }
        Ui.neo(sub, Ui.YELLOW, 4, 12, 6)
        box.addView(sub, Ui.lin(this, -2, -2, 0, 22, 0, 0))

        root.addView(box, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)

        logo.animate().scaleX(1f).scaleY(1f).setDuration(700)
            .setInterpolator(OvershootInterpolator(2f)).start()
        title.animate().alpha(1f).translationY(0f).setStartDelay(350).setDuration(600).start()
        sub.animate().alpha(1f).setStartDelay(700).setDuration(500).start()

        Handler(Looper.getMainLooper()).postDelayed({
            startActivity(Intent(this, MainActivity::class.java))
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
            finish()
        }, 2400)
    }
}


// =====================================================================
// MENU UTAMA: MULAI | INFO | CARA PAKAI | AI APA
// =====================================================================
class MainActivity : Activity() {

    private lateinit var permCard: LinearLayout
    private lateinit var mainCard: LinearLayout
    private lateinit var cardM: FrameLayout
    private lateinit var cardF: FrameLayout
    private lateinit var lblM: TextView
    private lateinit var lblF: TextView
    private var keyInput: EditText? = null
    private val panels = ArrayList<View>()
    private val tabs = ArrayList<Button>()
    private var female = false

    private fun dp(v: Int) = Ui.dp(this, v)

    private fun txt(t: String, size: Float = 14f, heavy: Boolean = false): TextView =
        TextView(this).apply {
            text = t
            textSize = size
            setTextColor(Ui.INK)
            typeface = if (heavy) Ui.heavy() else Typeface.DEFAULT
            setLineSpacing(0f, 1.15f)
        }

    private fun infoCard(title: String, body: String, fill: Int): LinearLayout {
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        Ui.neo(c, fill, 6, 16, 14)
        c.addView(txt(title, 16f, true))
        c.addView(txt(body, 14f).apply { setPadding(0, dp(8), 0, 0) })
        return c
    }

    private fun floatAnim(v: View, delay: Long) {
        v.cameraDistance = 9000f * resources.displayMetrics.density
        ObjectAnimator.ofFloat(v, "translationY", 0f, -dp(8).toFloat()).apply {
            duration = 1600
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            startDelay = delay
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
        ObjectAnimator.ofFloat(v, "rotationY", -18f, 18f).apply {
            duration = 2800
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            startDelay = delay
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun makeCard(isFemale: Boolean): Pair<FrameLayout, TextView> {
        val card = FrameLayout(this)
        val av = AvatarView(this, isFemale)
        card.addView(av, FrameLayout.LayoutParams(-1, -1).apply { setMargins(0, 0, 0, dp(34)) })
        val lbl = TextView(this).apply {
            text = if (isFemale) "CEWEK" else "COWOK"
            textSize = 14f
            typeface = Ui.heavy()
            setTextColor(Ui.INK)
            gravity = Gravity.CENTER
        }
        card.addView(lbl, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { bottomMargin = dp(2) })
        floatAnim(av, if (isFemale) 400L else 0L)
        return Pair(card, lbl)
    }

    private fun select(f: Boolean) {
        female = f
        Ui.neo(cardM, if (!f) Ui.BLUE else Ui.LBLUE, 6, 8, 8)
        Ui.neo(cardF, if (f) Ui.PINK else Ui.LPINK, 6, 8, 8)
        lblM.text = if (!f) "COWOK ✓" else "COWOK"
        lblF.text = if (f) "CEWEK ✓" else "CEWEK"
        cardM.animate().scaleX(if (!f) 1.05f else 0.96f).scaleY(if (!f) 1.05f else 0.96f).setDuration(220).start()
        cardF.animate().scaleX(if (f) 1.05f else 0.96f).scaleY(if (f) 1.05f else 0.96f).setDuration(220).start()
    }

    private fun showTab(i: Int) {
        panels.forEachIndexed { idx, p -> p.visibility = if (idx == i) View.VISIBLE else View.GONE }
        tabs.forEachIndexed { idx, b -> Ui.neo(b, if (idx == i) Ui.YELLOW else Color.WHITE, 4, 12, 8) }
    }

    private fun permissionsOk(): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        return Settings.canDrawOverlays(this) && pm.isIgnoringBatteryOptimizations(packageName)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("cfg", MODE_PRIVATE)
        female = prefs.getBoolean("female", false)

        val root = FrameLayout(this).apply { setBackgroundColor(Ui.CREAM) }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(40), dp(18), dp(28))
        }
        root.addView(ScrollView(this).apply { isFillViewport = true; addView(col) })

        // ---------- header ----------
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(LogoView(this), LinearLayout.LayoutParams(dp(64), dp(64)))
        val ht = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        ht.addView(TextView(this).apply {
            text = "XEVI AI"
            textSize = 30f
            typeface = Ui.heavy()
            setTextColor(Ui.INK)
            setShadowLayer(1f, dp(3).toFloat(), dp(3).toFloat(), Ui.PINK)
        })
        ht.addView(txt("Asisten AI mengambang", 13f))
        head.addView(ht)
        col.addView(head, Ui.lin(this, b = 18))

        // ---------- tab ----------
        val names = listOf("MULAI", "INFO", "CARA PAKAI", "AI APA")
        val tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        names.forEachIndexed { i, n ->
            val b = Button(this).apply {
                text = n
                isAllCaps = true
                textSize = 12f
                setTextColor(Ui.INK)
                typeface = Ui.heavy()
                stateListAnimator = null
                minWidth = 0
                minHeight = 0
                minimumWidth = 0
                minimumHeight = 0
                Ui.press(this, 4)
                setOnClickListener { showTab(i) }
            }
            tabs.add(b)
            tabRow.addView(b, Ui.lin(this, -2, -2, 0, 0, 10, 0))
        }
        col.addView(
            HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                addView(tabRow)
            },
            Ui.lin(this, b = 18)
        )

        val content = FrameLayout(this)
        col.addView(content)

        // ---------- panel 0: MULAI ----------
        val p0 = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        permCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        Ui.neo(permCard, Ui.YELLOW, 6, 16, 16)
        permCard.addView(txt("IZIN LATAR BELAKANG", 17f, true))
        permCard.addView(
            txt(
                "Xevi AI butuh izin tampil di atas aplikasi lain dan boleh berjalan di latar belakang supaya jendelanya tetap muncul.",
                14f
            ).apply { setPadding(0, dp(8), 0, dp(6)) }
        )
        val permBtn = Ui.btn(this, "Izinkan latar belakang", Color.WHITE)
        permBtn.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                )
            } else {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
                )
            }
            if (Build.VERSION.SDK_INT >= 33) {
                requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
            }
        }
        permCard.addView(permBtn, Ui.lin(this, t = 8, r = 6))

        mainCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }

        // kotak kunci API
        val keyBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (BuildConfig.AI_KEY.isNotEmpty()) {
            Ui.neo(keyBox, Ui.MINT, 5, 14, 10)
            keyBox.addView(txt("KUNCI API: TERPASANG ✓", 14f, true))
            keyBox.addView(txt("Kunci sudah ikut di dalam aplikasi, tidak perlu diisi lagi.", 12f))
        } else {
            Ui.neo(keyBox, Color.WHITE, 5, 14, 10)
            keyBox.addView(txt("KUNCI API OPENROUTER", 13f, true))
            val et = EditText(this).apply {
                hint = "sk-or-v1-..."
                setText(prefs.getString("key", ""))
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                setTextColor(Ui.INK)
                textSize = 13f
            }
            keyInput = et
            keyBox.addView(et)
        }
        mainCard.addView(keyBox, Ui.lin(this, b = 20, r = 6))

        mainCard.addView(txt("PILIH AI KAMU", 16f, true), Ui.lin(this, b = 12))

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val m = makeCard(false)
        val f = makeCard(true)
        cardM = m.first
        lblM = m.second
        cardF = f.first
        lblF = f.second
        row.addView(cardM, LinearLayout.LayoutParams(0, dp(210), 1f).apply { setMargins(0, 0, dp(8), 0) })
        row.addView(cardF, LinearLayout.LayoutParams(0, dp(210), 1f).apply { setMargins(dp(8), 0, 0, 0) })
        cardM.setOnClickListener { select(false) }
        cardF.setOnClickListener { select(true) }
        mainCard.addView(row, Ui.lin(this, b = 22))
        select(female)

        val start = Ui.btn(this, "Aktifkan Xevi AI", Ui.YELLOW)
        start.setOnClickListener {
            if (!permissionsOk()) {
                refresh()
                return@setOnClickListener
            }
            val typed = keyInput?.text?.toString()?.trim() ?: ""
            if (BuildConfig.AI_KEY.isEmpty() && typed.isEmpty()) {
                Toast.makeText(this, "Isi kunci API dulu", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val ed = prefs.edit().putBoolean("female", female)
            if (typed.isNotEmpty()) ed.putString("key", typed)
            ed.apply()
            startForegroundService(Intent(this, FloatingService::class.java))
            Toast.makeText(this, "Xevi AI aktif. Cari bubble avatar di layar.", Toast.LENGTH_LONG).show()
        }
        mainCard.addView(start, Ui.lin(this, r = 6))

        val stop = Ui.btn(this, "Matikan Xevi AI", Color.WHITE)
        stop.setOnClickListener { stopService(Intent(this, FloatingService::class.java)) }
        mainCard.addView(stop, Ui.lin(this, t = 14, r = 6))

        p0.addView(permCard, Ui.lin(this, r = 0))
        p0.addView(mainCard)

        // ---------- panel 1: INFO ----------
        val p1 = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        p1.addView(
            infoCard(
                "APA ITU XEVI AI?",
                "Xevi AI adalah asisten AI yang melayang di atas aplikasi lain. Kamu bisa ngobrol dan bertanya tanpa keluar dari aplikasi yang sedang dipakai.",
                Ui.YELLOW
            ),
            Ui.lin(this, b = 18, r = 6)
        )
        p1.addView(
            infoCard(
                "FITUR",
                "• Otak gabungan 9 AI: Claude, GPT, Gemini, Perplexity, Kimi, DeepSeek, Llama, Qwen, GLM\n" +
                    "• Bubble avatar yang bisa digeser\n" +
                    "• Pilihan avatar cowok (biru) atau cewek (pink)\n" +
                    "• Avatar 3D bereaksi ke obrolan (400 animasi)\n" +
                    "• Buka aplikasi lain lewat perintah, contoh /opentiktok\n" +
                    "• Jendela chat bertema luar angkasa dan aurora",
                Color.WHITE
            ),
            Ui.lin(this, r = 6)
        )

        // ---------- panel 2: CARA PAKAI ----------
        val p2 = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        p2.addView(
            infoCard(
                "LANGKAH",
                "1. Buka tab MULAI, tekan IZINKAN LATAR BELAKANG\n" +
                    "2. Pilih avatar cowok atau cewek\n" +
                    "3. Tekan AKTIFKAN XEVI AI\n" +
                    "4. Bubble avatar muncul di layar. Geser ke mana saja\n" +
                    "5. Ketuk bubble untuk membuka jendela chat\n" +
                    "6. Ketik pertanyaan, lalu tekan Kirim\n" +
                    "7. Tombol – untuk mengecilkan, ✕ untuk mematikan",
                Ui.MINT
            ),
            Ui.lin(this, b = 18, r = 6)
        )
        p2.addView(
            infoCard(
                "PERINTAH CEPAT",
                "/opentiktok → buka TikTok\n" +
                    "/openwhatsapp → buka WhatsApp\n" +
                    "/openyoutube → buka YouTube\n" +
                    "/open + nama aplikasi apa saja yang terpasang\n" +
                    "/anim 1 sampai /anim 400 → tes animasi avatar\n" +
                    "/bantuan → daftar perintah",
                Color.WHITE
            ),
            Ui.lin(this, r = 6)
        )

        // ---------- panel 3: AI APA ----------
        val p3 = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val daftar = Brains.ALL.mapIndexed { n, b -> "${n + 1}. ${b.name} — ${b.id}" }.joinToString("\n")
        p3.addView(
            infoCard(
                "9 OTAK AI",
                "Xevi AI memakai ${Brains.ALL.size} otak lewat OpenRouter:\n$daftar",
                Ui.LBLUE
            ),
            Ui.lin(this, b = 18, r = 6)
        )
        p3.addView(
            infoCard(
                "CARA KERJA",
                "Setiap pertanyaan dikirim ke semua otak sekaligus, lalu jawaban terbaiknya digabung jadi satu. Hasilnya lebih lengkap, tapi butuh sekitar 10-30 detik.",
                Ui.YELLOW
            ),
            Ui.lin(this, b = 18, r = 6)
        )
        p3.addView(
            infoCard(
                "CATATAN",
                "• Perlu koneksi internet\n" +
                    "• Otak berbayar butuh saldo di OpenRouter. Kalau saldo kosong atau modelnya penuh, otak itu dilewati dan Xevi memakai otak cadangan gratis (${BuildConfig.AI_MODEL})\n" +
                    "• Animasi avatar dibuat lokal di HP, bukan oleh AI",
                Color.WHITE
            ),
            Ui.lin(this, r = 6)
        )

        for (p in listOf(p0, p1, p2, p3)) {
            panels.add(p)
            content.addView(p)
        }
        showTab(0)
        setContentView(root)
    }

    private fun refresh() {
        val ok = permissionsOk()
        permCard.visibility = if (ok) View.GONE else View.VISIBLE
        mainCard.visibility = if (ok) View.VISIBLE else View.GONE
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }
}


// =====================================================================
// Avatar 3D dengan 10 ekspresi (emotion): -1 = netral
// 0 Senang, 1 Sedih, 2 Marah, 3 Kaget, 4 Cinta, 5 Ngantuk,
// 6 Mikir, 7 Malu, 8 Semangat, 9 Tawa
// =====================================================================
class AvatarView(ctx: Context, private val female: Boolean) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    var emotion: Int = -1

    private fun col(s: String) = Color.parseColor(s)

    private fun lg(top: Float, bottom: Float, a: String, b: String) =
        LinearGradient(0f, top, 0f, bottom, col(a), col(b), Shader.TileMode.CLAMP)

    private fun heart(c: Canvas, x: Float, y: Float, s: Float, color: Int) {
        val path = Path()
        path.moveTo(x, y + 0.8f * s)
        path.cubicTo(x - 1.1f * s, y - 0.1f * s, x - 0.6f * s, y - 0.9f * s, x, y - 0.35f * s)
        path.cubicTo(x + 0.6f * s, y - 0.9f * s, x + 1.1f * s, y - 0.1f * s, x, y + 0.8f * s)
        path.close()
        p.shader = null
        p.style = Paint.Style.FILL
        p.color = color
        c.drawPath(path, p)
    }

    private fun symbol(c: Canvas, t: String, x: Float, y: Float, size: Float, color: Int) {
        p.shader = null
        p.style = Paint.Style.FILL
        p.color = color
        p.textSize = size
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.DEFAULT_BOLD
        c.drawText(t, x, y, p)
    }

    private fun stroke(width: Float, color: Int) {
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = width
        p.strokeCap = Paint.Cap.ROUND
        p.color = color
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        p.style = Paint.Style.FILL

        // bayangan lantai
        p.shader = null
        p.color = Color.argb(70, 0, 0, 0)
        c.drawOval(RectF(w * 0.2f, h * 0.9f, w * 0.8f, h * 0.99f), p)

        // badan
        val body = RectF(w * 0.2f, h * 0.60f, w * 0.8f, h * 0.95f)
        p.shader = if (female) lg(body.top, body.bottom, "#FBCFE8", "#DB2777")
        else lg(body.top, body.bottom, "#93C5FD", "#1D4ED8")
        c.drawRoundRect(body, w * 0.2f, w * 0.2f, p)

        val hr = w * 0.30f
        val hcy = h * 0.38f

        // rambut belakang (panjang untuk wanita)
        if (female) {
            val back = RectF(cx - hr * 1.2f, hcy - hr * 1.15f, cx + hr * 1.2f, hcy + hr * 1.9f)
            p.shader = lg(back.top, back.bottom, "#F472B6", "#9D174D")
            c.drawRoundRect(back, hr, hr, p)
        }

        // kepala dengan highlight radial (efek 3D)
        p.shader = RadialGradient(
            cx - hr * 0.35f, hcy - hr * 0.4f, hr * 1.7f,
            intArrayOf(col("#FFE8D4"), col("#F6BD92"), col("#C98860")),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, hcy, hr, p)

        // rambut atas
        p.shader = if (female) lg(hcy - hr * 1.2f, hcy, "#F9A8D4", "#DB2777")
        else lg(hcy - hr * 1.2f, hcy, "#3B82F6", "#1E3A8A")
        p.style = Paint.Style.FILL
        c.drawArc(
            RectF(cx - hr * 1.08f, hcy - hr * 1.12f, cx + hr * 1.08f, hcy + hr * 0.78f),
            180f, 180f, true, p
        )

        drawFace(c, cx, hcy, hr)
        p.style = Paint.Style.FILL
        p.shader = null
    }

    private fun drawFace(c: Canvas, cx: Float, hcy: Float, hr: Float) {
        val dark = col("#1E1B4B")
        val e = emotion

        for (s in intArrayOf(-1, 1)) {
            val ex = cx + s * hr * 0.40f
            val ey = hcy + hr * 0.12f

            // ---- mata ----
            p.shader = null
            p.style = Paint.Style.FILL
            when (e) {
                0, 9 -> { // mata senyum ^ ^
                    stroke(hr * 0.07f, dark)
                    c.drawArc(
                        RectF(ex - hr * 0.16f, ey - hr * 0.10f, ex + hr * 0.16f, ey + hr * 0.22f),
                        200f, 140f, false, p
                    )
                }
                4 -> heart(c, ex, ey, hr * 0.17f, col("#F43F5E")) // mata hati
                5 -> { // mata tertutup
                    stroke(hr * 0.07f, dark)
                    c.drawLine(ex - hr * 0.15f, ey, ex + hr * 0.15f, ey, p)
                }
                3 -> { // kaget: mata besar
                    p.color = Color.WHITE
                    c.drawCircle(ex, ey, hr * 0.22f, p)
                    p.color = dark
                    c.drawCircle(ex, ey, hr * 0.05f, p)
                }
                8 -> { // semangat: mata berbinar
                    p.color = Color.WHITE
                    c.drawCircle(ex, ey, hr * 0.20f, p)
                    p.color = dark
                    c.drawCircle(ex, ey, hr * 0.12f, p)
                    p.color = Color.WHITE
                    c.drawCircle(ex - hr * 0.04f, ey - hr * 0.05f, hr * 0.045f, p)
                    c.drawCircle(ex + hr * 0.04f, ey + hr * 0.04f, hr * 0.025f, p)
                }
                else -> {
                    var dx = 0f
                    var dy = 0f
                    if (e == 1) dy = hr * 0.04f           // sedih: lihat ke bawah
                    if (e == 6) { dx = hr * 0.04f; dy = -hr * 0.05f } // mikir: lihat ke atas
                    if (e == 7) dx = hr * 0.05f           // malu: lihat ke samping
                    p.color = Color.WHITE
                    c.drawCircle(ex, ey, hr * 0.17f, p)
                    p.color = dark
                    c.drawCircle(ex + dx, ey + dy, hr * 0.09f, p)
                    p.color = Color.WHITE
                    c.drawCircle(ex + dx - hr * 0.03f, ey + dy - hr * 0.04f, hr * 0.03f, p)
                }
            }

            // ---- alis ----
            if (e == 1 || e == 2 || e == 3 || e == 6) {
                val by = ey - hr * 0.30f
                val inner = ex - s * hr * 0.17f
                val outer = ex + s * hr * 0.17f
                stroke(hr * 0.06f, dark)
                when (e) {
                    2 -> c.drawLine(inner, by + hr * 0.09f, outer, by - hr * 0.06f, p)
                    1 -> c.drawLine(inner, by - hr * 0.07f, outer, by + hr * 0.06f, p)
                    3 -> c.drawLine(inner, by - hr * 0.08f, outer, by - hr * 0.08f, p)
                    else -> {
                        val up = if (s == 1) hr * 0.12f else 0f
                        c.drawLine(inner, by - up, outer, by - up, p)
                    }
                }
            }

            // ---- air mata (sedih) ----
            if (e == 1 && s == 1) {
                p.shader = null
                p.style = Paint.Style.FILL
                p.color = col("#60A5FA")
                c.drawOval(RectF(ex - hr * 0.05f, ey + hr * 0.20f, ex + hr * 0.05f, ey + hr * 0.38f), p)
            }

            // ---- pipi ----
            p.shader = null
            p.style = Paint.Style.FILL
            val strong = e == 7 || e == 4 || e == 2
            p.color = Color.argb(if (strong) 150 else 70, 255, 90, 120)
            c.drawCircle(cx + s * hr * 0.55f, hcy + hr * 0.42f, if (strong) hr * 0.16f else hr * 0.12f, p)
        }

        // ---- mulut ----
        when (e) {
            9 -> { // tawa lebar
                p.shader = null
                p.style = Paint.Style.FILL
                p.color = col("#7F1D1D")
                c.drawArc(
                    RectF(cx - hr * 0.28f, hcy + hr * 0.22f, cx + hr * 0.28f, hcy + hr * 0.72f),
                    0f, 180f, true, p
                )
            }
            1 -> { // cemberut
                stroke(hr * 0.07f, col("#9A3412"))
                c.drawArc(
                    RectF(cx - hr * 0.20f, hcy + hr * 0.46f, cx + hr * 0.20f, hcy + hr * 0.80f),
                    200f, 140f, false, p
                )
            }
            2 -> { // marah
                stroke(hr * 0.07f, col("#9A3412"))
                c.drawLine(cx - hr * 0.18f, hcy + hr * 0.52f, cx + hr * 0.18f, hcy + hr * 0.52f, p)
            }
            3 -> { // kaget: mulut O
                p.shader = null
                p.style = Paint.Style.FILL
                p.color = col("#7F1D1D")
                c.drawOval(RectF(cx - hr * 0.09f, hcy + hr * 0.40f, cx + hr * 0.09f, hcy + hr * 0.66f), p)
            }
            5 -> { // ngantuk: mulut kecil
                p.shader = null
                p.style = Paint.Style.FILL
                p.color = col("#9A3412")
                c.drawOval(RectF(cx - hr * 0.06f, hcy + hr * 0.46f, cx + hr * 0.06f, hcy + hr * 0.58f), p)
            }
            6 -> { // mikir: mulut miring
                stroke(hr * 0.06f, col("#9A3412"))
                c.drawLine(cx - hr * 0.12f, hcy + hr * 0.52f, cx + hr * 0.16f, hcy + hr * 0.46f, p)
            }
            0, 8, 4 -> { // senyum lebar
                stroke(hr * 0.08f, col("#9A3412"))
                c.drawArc(
                    RectF(cx - hr * 0.28f, hcy + hr * 0.22f, cx + hr * 0.28f, hcy + hr * 0.66f),
                    20f, 140f, false, p
                )
            }
            else -> { // netral / malu: senyum kecil
                stroke(hr * 0.07f, col("#9A3412"))
                c.drawArc(
                    RectF(cx - hr * 0.22f, hcy + hr * 0.25f, cx + hr * 0.22f, hcy + hr * 0.62f),
                    20f, 140f, false, p
                )
            }
        }

        // ---- simbol di atas kepala ----
        val sx = cx + hr * 0.95f
        val sy = hcy - hr * 0.75f
        when (e) {
            4 -> {
                heart(c, sx, sy, hr * 0.20f, col("#FB7185"))
                heart(c, sx - hr * 0.35f, sy - hr * 0.30f, hr * 0.13f, col("#F43F5E"))
                heart(c, sx + hr * 0.10f, sy - hr * 0.50f, hr * 0.10f, col("#FDA4AF"))
            }
            5 -> {
                symbol(c, "Z", sx, sy, hr * 0.55f, Color.WHITE)
                symbol(c, "z", sx + hr * 0.30f, sy - hr * 0.40f, hr * 0.35f, Color.argb(200, 255, 255, 255))
            }
            6 -> symbol(c, "?", sx, sy, hr * 0.70f, Color.WHITE)
            2 -> symbol(c, "!", sx, sy, hr * 0.70f, col("#EF4444"))
            3 -> symbol(c, "!", sx, sy, hr * 0.70f, col("#FACC15"))
            8 -> {
                symbol(c, "★", sx, sy, hr * 0.50f, col("#FACC15"))
                symbol(c, "★", cx - hr * 1.0f, sy - hr * 0.1f, hr * 0.35f, col("#FDE68A"))
            }
            else -> {}
        }
    }
}


// =====================================================================
// MESIN 400 ANIMASI = 10 ekspresi x 10 gerakan x 4 gaya
// index 0..399 : index = ekspresi*40 + gerakan*4 + gaya
// =====================================================================
object XeviAnim {
    val EMOTIONS = arrayOf(
        "Senang", "Sedih", "Marah", "Kaget", "Cinta",
        "Ngantuk", "Mikir", "Malu", "Semangat", "Tawa"
    )
    val MOTIONS = arrayOf(
        "Lompat", "Goyang", "Putar", "Anggut", "Geleng",
        "Miring", "Membesar", "Getar", "Ayun", "Salto"
    )
    val STYLES = arrayOf("Lembut", "Normal", "Cepat", "Kuat")
    const val TOTAL = 400

    // gerakan yang cocok untuk tiap ekspresi
    private val PREF = arrayOf(
        intArrayOf(0, 1, 8, 6), // Senang
        intArrayOf(3, 5, 8),    // Sedih
        intArrayOf(7, 4, 6, 0), // Marah
        intArrayOf(0, 6, 7),    // Kaget
        intArrayOf(1, 8, 5, 6), // Cinta
        intArrayOf(5, 3, 8),    // Ngantuk
        intArrayOf(5, 3, 4),    // Mikir
        intArrayOf(5, 1, 4, 7), // Malu
        intArrayOf(0, 9, 2, 6), // Semangat
        intArrayOf(1, 0, 7, 9)  // Tawa
    )

    // kata kunci pemicu ekspresi (huruf kecil)
    private val KEYS = arrayOf(
        arrayOf("makasih", "terima kasih", "terimakasih", "thanks", "thank", "mantap", "keren", "bagus",
            "hebat", "sip", "asik", "yeay", "senang", "bahagia", "berhasil", "juara"),
        arrayOf("sedih", "nangis", "menangis", "kecewa", "maaf", "galau", "huhu", "kesepian", "gagal", "kehilangan"),
        arrayOf("marah", "kesal", "benci", "bodoh", "ngeselin", "sebel", "jengkel", "emosi", "bete"),
        arrayOf("wow", "astaga", "serius", "hah", "kok bisa", "ya ampun", "gila", "masa sih", "tidak mungkin"),
        arrayOf("sayang", "cinta", "love", "cantik", "ganteng", "manis", "kangen", "rindu", "baper"),
        arrayOf("ngantuk", "tidur", "capek", "lelah", "selamat malam", "mimpi", "lemes", "begadang"),
        arrayOf("gimana", "bagaimana", "kenapa", "mengapa", "apa itu", "jelaskan", "hitung", "cara",
            "kira-kira", "menurutmu"),
        arrayOf("malu", "uwu", "duh", "grogi", "salting", "tersipu"),
        arrayOf("semangat", "ayo", "gas", "ayo kita", "belajar", "target", "fokus", "pasti bisa"),
        arrayOf("wkwk", "haha", "hehe", "lucu", "ngakak", "lol", "kocak", "xixi")
    )

    // deteksi ekspresi dari teks; -1 kalau tidak ada yang cocok
    fun detect(text: String): Int {
        val t = text.lowercase()
        var best = -1
        var bestScore = 0.0
        for (e in KEYS.indices) {
            var score = 0.0
            for (k in KEYS[e]) if (t.contains(k)) score += 1.0
            if (e == 6 && t.contains("?")) score += 0.5
            if (score > bestScore) {
                bestScore = score
                best = e
            }
        }
        return if (bestScore > 0.0) best else -1
    }

    // pilih satu dari 400 animasi sesuai ekspresi
    fun pick(e: Int): Int {
        val m = PREF[e].random()
        val s = (0..3).random()
        return e * 40 + m * 4 + s
    }

    fun name(i: Int): String {
        val e = i / 40
        val m = (i % 40) / 4
        val s = i % 4
        return "${EMOTIONS[e]} • ${MOTIONS[m]} • ${STYLES[s]}"
    }

    private var gen = 0

    private fun reset(v: View) {
        v.translationX = 0f
        v.translationY = 0f
        v.rotation = 0f
        v.rotationX = 0f
        v.rotationY = 0f
        v.scaleX = 1f
        v.scaleY = 1f
    }

    // stage = pembungkus avatar yang digerakkan; avatar = wajah yang berganti ekspresi
    fun play(stage: View, avatar: AvatarView, index: Int, label: TextView? = null) {
        val i = ((index % TOTAL) + TOTAL) % TOTAL
        val e = i / 40
        val m = (i % 40) / 4
        val s = i % 4

        gen++
        val my = gen
        (stage.tag as? AnimatorSet)?.cancel()
        reset(stage)

        avatar.emotion = e
        avatar.invalidate()
        label?.text = "#${i + 1}  ${name(i)}"

        val d = stage.resources.displayMetrics.density
        val a = floatArrayOf(0.6f, 1f, 1f, 1.6f)[s]
        val base = longArrayOf(700L, 520L, 360L, 480L)[s]
        val cyc = intArrayOf(2, 3, 4, 3)[s]

        fun f(prop: String, dur: Long, vararg v: Float): ObjectAnimator =
            ObjectAnimator.ofFloat(stage, prop, *v).apply {
                duration = dur
                repeatCount = cyc - 1
                interpolator = AccelerateDecelerateInterpolator()
            }

        val list: List<Animator> = when (m) {
            0 -> listOf(
                f("translationY", base, 0f, -34f * d * a, 0f),
                f("scaleY", base, 1f, 1.06f, 1f)
            )
            1 -> listOf(f("translationX", base, 0f, 16f * d * a, -16f * d * a, 0f))
            2 -> listOf(f("rotationY", base * 2, 0f, 360f))
            3 -> listOf(f("rotationX", base, 0f, 22f * a, 0f))
            4 -> listOf(f("rotationY", base, 0f, 28f * a, -28f * a, 0f))
            5 -> listOf(f("rotation", base, 0f, 16f * a, 0f))
            6 -> listOf(
                f("scaleX", base, 1f, 1f + 0.2f * a, 1f),
                f("scaleY", base, 1f, 1f + 0.2f * a, 1f)
            )
            7 -> listOf(
                f("translationX", base / 2, 0f, 6f * d * a, -6f * d * a, 0f).apply {
                    repeatCount = cyc * 3 - 1
                }
            )
            8 -> listOf(f("rotation", base, 0f, 12f * a, -12f * a, 0f))
            else -> listOf(f("rotationX", base * 2, 0f, 360f))
        }

        val set = AnimatorSet()
        set.playTogether(list)
        set.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                reset(stage)
                // setelah selesai, wajah kembali netral (kalau tidak ada animasi baru)
                stage.postDelayed({
                    if (gen == my) {
                        avatar.emotion = -1
                        avatar.invalidate()
                    }
                }, 1200)
            }
        })
        stage.tag = set
        set.start()
    }
}


// =====================================================================
// LATAR JENDELA: luar angkasa + aurora + bintang + meteor (gaya portofolio kelas VB)
// =====================================================================
class SpaceView(ctx: Context, private val a1: Int, private val a2: Int) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dens = ctx.resources.displayMetrics.density
    private val rnd = java.util.Random(7)
    private val sx = FloatArray(45) { rnd.nextFloat() }
    private val sy = FloatArray(45) { rnd.nextFloat() }
    private val sr = FloatArray(45) { 0.6f + rnd.nextFloat() * 1.2f }
    private val ph = FloatArray(45) { rnd.nextFloat() * 6.28f }
    private var bg: LinearGradient? = null

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        bg = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(Color.parseColor("#040A1E"), Color.parseColor("#0A1A4A"), Color.parseColor("#12286B")),
            null, Shader.TileMode.CLAMP
        )
    }

    private fun band(c: Canvas, w: Float, y: Float, bh: Float, color: Int, alpha: Int) {
        val mid = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
        val none = Color.argb(0, Color.red(color), Color.green(color), Color.blue(color))
        p.shader = LinearGradient(
            0f, y - bh / 2, 0f, y + bh / 2,
            intArrayOf(none, mid, none), null, Shader.TileMode.CLAMP
        )
        p.style = Paint.Style.FILL
        c.drawRect(-w * 0.3f, y - bh / 2, w * 1.3f, y + bh / 2, p)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val now = SystemClock.uptimeMillis()
        val t = now / 1000f

        // langit malam
        p.shader = bg
        p.style = Paint.Style.FILL
        c.drawRect(0f, 0f, w, h, p)

        // aurora bergerak pelan
        c.save()
        c.rotate(-10f, w / 2, h / 2)
        band(c, w, h * (0.22f + 0.04f * sin(t * 0.5f)), h * 0.32f, a1, 120)
        band(c, w, h * (0.48f + 0.05f * sin(t * 0.35f + 1f)), h * 0.28f, a2, 85)
        c.restore()

        // bintang berkelip
        p.shader = null
        p.style = Paint.Style.FILL
        for (i in sx.indices) {
            val a = (150 + 100 * sin(t * 1.5f + ph[i])).toInt().coerceIn(40, 255)
            p.color = Color.argb(a, 255, 255, 255)
            c.drawCircle(sx[i] * w, sy[i] * h, sr[i] * dens, p)
        }

        // meteor lewat setiap 5 detik
        val cyc = (now % 5000L) / 5000f
        if (cyc < 0.25f) {
            val k = cyc / 0.25f
            val x0 = w * (1.05f - 0.6f * k)
            val y0 = h * (-0.05f + 0.5f * k)
            val x1 = x0 + w * 0.22f
            val y1 = y0 - h * 0.12f
            p.shader = LinearGradient(x0, y0, x1, y1, Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2.5f * dens
            p.strokeCap = Paint.Cap.ROUND
            c.drawLine(x1, y1, x0, y0, p)
            p.shader = null
            p.style = Paint.Style.FILL
            p.color = Color.WHITE
            c.drawCircle(x0, y0, 3f * dens, p)
        }

        // garis tepi bercahaya
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f * dens
        p.color = Color.argb(200, Color.red(a1), Color.green(a1), Color.blue(a1))
        val r = 18f * dens
        c.drawRoundRect(RectF(1f, 1f, w - 1f, h - 1f), r, r, p)

        postInvalidateDelayed(40)
    }
}


// =====================================================================
// SERVICE JENDELA MENGAMBANG: bubble + chat + avatar 3D + 9 otak AI
// =====================================================================
class FloatingService : Service() {

    private lateinit var wm: WindowManager
    private var bubble: View? = null
    private var panel: FrameLayout? = null
    private lateinit var chat: TextView
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var stage: FrameLayout
    private lateinit var bigAvatar: AvatarView
    private lateinit var animLabel: TextView
    private lateinit var subtitle: TextView

    private val history = JSONArray()
    private val ui = Handler(Looper.getMainLooper())
    @Volatile private var busy = false
    private var female = false

    // warna aksen: cowok biru, cewek pink
    private val accent get() = if (female) Color.parseColor("#F472B6") else Color.parseColor("#60A5FA")
    private val accent2 get() = if (female) Color.parseColor("#E879F9") else Color.parseColor("#22D3EE")
    private val you get() = Color.parseColor("#93C5FD")

    private val ALIAS = mapOf(
        "tiktok" to "com.zhiliaoapp.musically",
        "tiktoklite" to "com.zhiliaoapp.musically.go",
        "whatsapp" to "com.whatsapp", "wa" to "com.whatsapp",
        "youtube" to "com.google.android.youtube", "yt" to "com.google.android.youtube",
        "instagram" to "com.instagram.android", "ig" to "com.instagram.android",
        "facebook" to "com.facebook.katana", "fb" to "com.facebook.katana",
        "telegram" to "org.telegram.messenger",
        "chrome" to "com.android.chrome",
        "gmail" to "com.google.android.gm",
        "maps" to "com.google.android.apps.maps",
        "spotify" to "com.spotify.music",
        "playstore" to "com.android.vending",
        "freefire" to "com.dts.freefireth", "ff" to "com.dts.freefireth",
        "freefiremax" to "com.dts.freefiremax", "ffmax" to "com.dts.freefiremax",
        "mlbb" to "com.mobile.legends", "mobilelegends" to "com.mobile.legends",
        "discord" to "com.discord",
        "capcut" to "com.lemon.lvoverseas",
        "alightmotion" to "com.alightcreative.motion",
        "github" to "com.github.android",
        "twitter" to "com.twitter.android", "x" to "com.twitter.android",
        "pinterest" to "com.pinterest",
        "shopee" to "com.shopee.id",
        "gojek" to "com.gojek.app"
    )

    private val HELP =
        "Perintah:\n" +
            "/opentiktok → buka TikTok\n" +
            "/openwhatsapp, /openyoutube, /openinstagram, /openfreefire\n" +
            "/open + nama aplikasi apa saja yang terpasang\n" +
            "/anim 1 sampai /anim 400 → tes animasi\n" +
            "/bantuan → daftar ini"

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        if (bubble == null) {
            val prefs = getSharedPreferences("cfg", MODE_PRIVATE)
            female = prefs.getBoolean("female", false)
            wm = getSystemService(WINDOW_SERVICE) as WindowManager
            buildPanel()
            buildBubble()
        }
        return START_STICKY
    }

    private fun startAsForeground() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel("xevi_ai", "Xevi AI", NotificationManager.IMPORTANCE_LOW)
        )
        val n = Notification.Builder(this, "xevi_ai")
            .setContentTitle("Xevi AI aktif")
            .setContentText("Ketuk bubble untuk mulai chat")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    private fun dp(v: Int) = Ui.dp(this, v)

    // ---------------- Bubble (bisa digeser) ----------------
    private fun buildBubble() {
        val lp = WindowManager.LayoutParams(
            dp(62), dp(62),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(10)
            y = dp(200)
        }
        val c1 = if (female) Color.parseColor("#F9A8D4") else Color.parseColor("#60A5FA")
        val c2 = if (female) Color.parseColor("#DB2777") else Color.parseColor("#1D4ED8")
        val b = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2)).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(2), Color.WHITE)
            }
            setPadding(dp(6), dp(6), dp(6), dp(6))
            addView(AvatarView(this@FloatingService, female), FrameLayout.LayoutParams(-1, -1))
        }
        var sx = 0
        var sy = 0
        var tx = 0f
        var ty = 0f
        var moved = false
        b.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY; moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - tx).toInt()
                    val dy = (e.rawY - ty).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    lp.x = sx + dx
                    lp.y = sy + dy
                    wm.updateViewLayout(v, lp)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) showPanel(true)
                    true
                }
                else -> false
            }
        }
        bubble = b
        wm.addView(b, lp)
    }

    // ---------------- Jendela chat bertema luar angkasa ----------------
    private fun glass(label: String): TextView = TextView(this).apply {
        text = label
        textSize = 16f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        setPadding(dp(14), dp(6), dp(14), dp(6))
        background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(Color.argb(45, 255, 255, 255))
            setStroke(dp(1), Color.argb(90, 255, 255, 255))
        }
    }

    private fun buildPanel() {
        val w = (resources.displayMetrics.widthPixels * 0.92).toInt()
        val lp = WindowManager.LayoutParams(
            w, dp(530),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(30)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        }

        val win = FrameLayout(this).apply {
            visibility = View.GONE
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(18).toFloat())
                }
            }
            clipToOutline = true
        }
        win.addView(SpaceView(this, accent, accent2), FrameLayout.LayoutParams(-1, -1))

        val p = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titles.addView(TextView(this).apply {
            text = "Xevi AI"
            setTextColor(Color.WHITE)
            textSize = 19f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        })
        subtitle = TextView(this).apply {
            text = "OpenRouter • ${Brains.ALL.size} otak AI"
            setTextColor(Color.argb(190, 191, 219, 254))
            textSize = 10f
        }
        titles.addView(subtitle)
        header.addView(titles)
        header.addView(glass("–").apply { setOnClickListener { showPanel(false) } })
        header.addView(glass("✕").apply { setOnClickListener { stopSelf() } }, Ui.lin(this, -2, -2, 8, 0, 0, 0))

        // Panggung avatar 3D
        val stageBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        stage = FrameLayout(this)
        bigAvatar = AvatarView(this, female)
        stage.addView(bigAvatar, FrameLayout.LayoutParams(-1, -1))
        val cam = 9000f * resources.displayMetrics.density
        stage.cameraDistance = cam
        bigAvatar.cameraDistance = cam
        stageBox.addView(stage, LinearLayout.LayoutParams(dp(120), dp(120)))
        animLabel = TextView(this).apply {
            text = "Ketik /bantuan untuk daftar perintah"
            setTextColor(Color.argb(210, 255, 255, 255))
            textSize = 11f
            gravity = Gravity.CENTER
        }
        stageBox.addView(animLabel)

        // animasi diam: melayang + berputar pelan
        ObjectAnimator.ofFloat(bigAvatar, "translationY", 0f, -dp(5).toFloat()).apply {
            duration = 1800
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
        ObjectAnimator.ofFloat(bigAvatar, "rotationY", -12f, 12f).apply {
            duration = 3200
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }

        // Area chat
        chat = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 14f
            setTextIsSelectable(true)
            setPadding(dp(4), dp(6), dp(4), dp(6))
        }
        scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            addView(chat)
        }

        // Input
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        input = EditText(this).apply {
            hint = "Tulis pesan atau /bantuan"
            setHintTextColor(Color.argb(150, 255, 255, 255))
            setTextColor(Color.WHITE)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            maxLines = 3
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.argb(50, 255, 255, 255))
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val sendBtn = TextView(this).apply {
            text = "Kirim"
            textSize = 15f
            setTextColor(Color.parseColor("#0A1A4A"))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(accent)
            }
            setOnClickListener {
                val t = input.text.toString().trim()
                if (t.isNotEmpty() && !busy) {
                    input.setText("")
                    submit(t)
                }
            }
        }
        row.addView(input)
        row.addView(sendBtn, Ui.lin(this, -2, -2, 8, 0, 0, 0))

        p.addView(header)
        p.addView(stageBox)
        p.addView(scroll)
        p.addView(row)
        win.addView(p, FrameLayout.LayoutParams(-1, -1))

        panel = win
        wm.addView(win, lp)

        addLine(
            "Xevi",
            "Halo! Aku Xevi, otakku gabungan ${Brains.ALL.size} AI. Tanya apa saja, atau ketik /bantuan untuk perintah cepat seperti /opentiktok.",
            accent
        )
    }

    private fun showPanel(show: Boolean) {
        panel?.visibility = if (show) View.VISIBLE else View.GONE
        bubble?.visibility = if (show) View.GONE else View.VISIBLE
    }

    private fun addLine(who: String, msg: String, whoColor: Int) {
        val sb = SpannableStringBuilder()
        val s = sb.length
        sb.append(who).append(": ")
        sb.setSpan(ForegroundColorSpan(whoColor), s, sb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.setSpan(StyleSpan(Typeface.BOLD), s, sb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.append(msg).append("\n\n")
        chat.append(sb)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun addNote(msg: String) {
        val sb = SpannableStringBuilder()
        sb.append(msg).append("\n\n")
        sb.setSpan(ForegroundColorSpan(Color.argb(170, 191, 219, 254)), 0, sb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.setSpan(RelativeSizeSpan(0.85f), 0, sb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        chat.append(sb)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    // ---------------- Perintah ----------------
    private fun submit(text: String) {
        val low = text.lowercase()
        when {
            low.startsWith("/anim") -> handleAnim(text)
            low.startsWith("/open") -> handleOpen(text)
            low == "/bantuan" || low == "/help" -> {
                addLine("Kamu", text, you)
                addLine("Xevi", HELP, accent)
            }
            else -> send(text)
        }
    }

    private fun handleAnim(text: String) {
        addLine("Kamu", text, you)
        val n = text.lowercase().removePrefix("/anim").trim().toIntOrNull()
        val idx = if (n != null) (n - 1).coerceIn(0, XeviAnim.TOTAL - 1)
        else (0 until XeviAnim.TOTAL).random()
        XeviAnim.play(stage, bigAvatar, idx, animLabel)
        addLine("Xevi", "Animasi #${idx + 1} (${XeviAnim.name(idx)})", accent)
    }

    private fun resolvePackage(key: String): String? {
        val alias = ALIAS[key]
        if (alias != null && packageManager.getLaunchIntentForPackage(alias) != null) return alias

        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(main, 0)
        fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        val exact = apps.firstOrNull { norm(it.loadLabel(packageManager).toString()) == key }
        val part = apps.firstOrNull { norm(it.loadLabel(packageManager).toString()).contains(key) }
        return (exact ?: part)?.activityInfo?.packageName
    }

    private fun handleOpen(text: String) {
        addLine("Kamu", text, you)
        val key = text.lowercase().removePrefix("/open").filter { it.isLetterOrDigit() }
        if (key.isEmpty()) {
            addLine("Xevi", HELP, accent)
            return
        }
        try {
            val intent: Intent? = when (key) {
                "pengaturan", "settings" -> Intent(Settings.ACTION_SETTINGS)
                "kamera", "camera" -> Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                else -> resolvePackage(key)?.let { packageManager.getLaunchIntentForPackage(it) }
            }
            if (intent == null) {
                addLine("Xevi", "Aplikasi \"$key\" tidak ketemu. Pastikan sudah terpasang, atau coba nama lain.", accent)
                XeviAnim.play(stage, bigAvatar, XeviAnim.pick(1), animLabel)
                return
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            addLine("Xevi", "Membuka $key ...", accent)
            XeviAnim.play(stage, bigAvatar, XeviAnim.pick(8), animLabel)
            showPanel(false)
        } catch (e: Exception) {
            addLine("Xevi", "Gagal membuka: ${e.message}", accent)
        }
    }

    // ---------------- Kirim pesan ke otak AI ----------------
    private fun send(text: String) {
        busy = true
        addLine("Kamu", text, you)
        history.put(JSONObject().put("role", "user").put("content", text))
        val key = BuildConfig.AI_KEY.ifEmpty {
            getSharedPreferences("cfg", MODE_PRIVATE).getString("key", "") ?: ""
        }

        // reaksi avatar ke pesan ("makasih ya" -> senang); kalau tidak ada, avatar berpikir
        val userEmotion = XeviAnim.detect(text).let { if (it < 0) 6 else it }
        XeviAnim.play(stage, bigAvatar, XeviAnim.pick(userEmotion), animLabel)

        animLabel.text = "⏳ Memanggil ${Brains.ALL.size} otak..."

        Thread {
            var err: String? = null
            var note = ""
            val answer: String? = try {
                val r = askAll(key)
                note = r.second
                r.first
            } catch (e: Exception) {
                err = e.message ?: "Gagal terhubung"
                null
            }
            ui.post {
                if (answer != null) {
                    history.put(JSONObject().put("role", "assistant").put("content", answer))
                    addLine("Xevi", answer, accent)
                    if (note.isNotEmpty()) addNote("🧠 $note")
                    val re = XeviAnim.detect(answer)
                    val idx = if (re >= 0) XeviAnim.pick(re) else 12
                    XeviAnim.play(stage, bigAvatar, idx, animLabel)
                } else {
                    history.remove(history.length() - 1)
                    addLine("Xevi", "⚠ $err", Color.parseColor("#FCA5A5"))
                    XeviAnim.play(stage, bigAvatar, XeviAnim.pick(1), animLabel)
                }
                busy = false
            }
        }.start()
    }

    private fun systemPrompt(): String =
        "Kamu bernama Xevi, asisten AI ${if (female) "perempuan" else "laki-laki"} yang ramah " +
            "di jendela mengambang Android. Jawab singkat, jelas, dan dalam bahasa pengguna."

    private fun buildMsgs(): JSONArray {
        val msgs = JSONArray()
        msgs.put(JSONObject().put("role", "system").put("content", systemPrompt()))
        for (i in 0 until history.length()) msgs.put(history.get(i))
        return msgs
    }

    // kalau semua otak gagal (saldo habis, model penuh), pakai otak cadangan gratis
    private fun fallback(key: String, from: String): Pair<String, String> =
        Pair(
            callModel(BuildConfig.AI_MODEL, key, buildMsgs(), 1024, 90000),
            "Otak $from sedang tidak bisa, dialihkan ke otak cadangan gratis."
        )

    // semua otak ditanya bersamaan, lalu jawabannya digabung jadi satu
    private fun askAll(key: String): Pair<String, String> {
        val msgs = buildMsgs()
        val total = Brains.ALL.size
        val pool = Executors.newFixedThreadPool(total)
        val results: List<Pair<Brain, String>> = try {
            val tasks = Brains.ALL.map { b ->
                Callable<Pair<Brain, String>?> {
                    try {
                        Pair(b, callModel(b.id, key, msgs, 450, 45000))
                    } catch (e: Exception) {
                        null
                    }
                }
            }
            pool.invokeAll(tasks).mapNotNull { f ->
                try { f.get() } catch (e: Exception) { null }
            }
        } finally {
            pool.shutdown()
        }

        if (results.isEmpty()) return fallback(key, "gabungan")
        if (results.size == 1) {
            return Pair(results[0].second, "Hanya 1 dari $total otak yang menjawab (${results[0].first.name}).")
        }

        // pilih otak penggabung: urutan kepercayaan, yang tadi berhasil menjawab
        val merger = Brains.MERGERS.firstNotNullOfOrNull { k -> results.firstOrNull { it.first.key == k }?.first }
            ?: results[0].first

        val lastUser = (history.get(history.length() - 1) as JSONObject).optString("content")
        val sb = StringBuilder()
        sb.append("Pertanyaan pengguna:\n").append(lastUser).append("\n\nJawaban dari beberapa AI:\n")
        results.forEachIndexed { i, r ->
            sb.append("\n[Jawaban ${i + 1}]\n").append(r.second.take(1500)).append("\n")
        }
        sb.append(
            "\nTugasmu: gabungkan jawaban-jawaban di atas menjadi SATU jawaban terbaik yang akurat, jelas, " +
                "dan singkat, dalam bahasa pengguna. Jika ada perbedaan, pilih yang paling masuk akal dan buang " +
                "yang salah. Jangan menyebut nomor jawaban atau nama AI."
        )
        val synth = JSONArray()
        synth.put(JSONObject().put("role", "system").put("content", systemPrompt()))
        synth.put(JSONObject().put("role", "user").put("content", sb.toString()))

        val merged = try {
            callModel(merger.id, key, synth, 800, 60000)
        } catch (e: Exception) {
            results[0].second
        }
        return Pair(merged, "${results.size} dari $total otak ikut menjawab")
    }

    private fun friendly(code: Int, body: String): String = when (code) {
        401, 403 -> "Kunci API ditolak (HTTP $code). Periksa kunci OpenRouter."
        402 -> "Kredit OpenRouter tidak cukup (HTTP 402)."
        404 -> "Model tidak ditemukan (HTTP 404)."
        429 -> "Terlalu banyak permintaan (HTTP 429). Tunggu sebentar lalu coba lagi."
        else -> "Gagal (HTTP $code): ${body.take(160)}"
    }

    private fun callModel(model: String, key: String, msgs: JSONArray, maxTokens: Int, readMs: Int): String {
        if (key.isEmpty()) throw AiHttpError(401, "Kunci API belum terpasang.")

        val c = URL("https://openrouter.ai/api/v1/chat/completions").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.connectTimeout = 15000
        c.readTimeout = readMs
        c.setRequestProperty("Authorization", "Bearer $key")
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("X-Title", "Xevi AI")

        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", maxTokens)
            .put("messages", msgs)
        c.outputStream.use { it.write(body.toString().toByteArray()) }

        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        val txt = stream?.bufferedReader()?.readText() ?: ""
        if (code !in 200..299) throw AiHttpError(code, friendly(code, txt))

        val j = JSONObject(txt)
        if (j.has("error")) throw AiHttpError(500, friendly(500, j.optString("error")))
        val choices = j.optJSONArray("choices") ?: throw AiHttpError(500, "Jawaban kosong dari AI")
        val content = choices.getJSONObject(0).optJSONObject("message")?.optString("content", "") ?: ""
        if (content.isBlank()) throw AiHttpError(500, "Jawaban kosong, coba kirim lagi.")
        return content.trim()
    }

    override fun onDestroy() {
        bubble?.let { wm.removeView(it) }
        panel?.let { wm.removeView(it) }
        bubble = null
        panel = null
        super.onDestroy()
    }
}
