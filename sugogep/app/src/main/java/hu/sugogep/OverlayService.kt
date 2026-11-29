package hu.sugogep

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

class OverlayService : Service() {

    companion object {
        @Volatile
        var running = false
    }

    private lateinit var wm: WindowManager
    private lateinit var prefs: SharedPreferences
    private var bubble: View? = null
    private var panel: View? = null

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private fun px(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = getSharedPreferences("sugogep", Context.MODE_PRIVATE)
        running = true
        startInForeground()
        if (prefs.getBoolean("bubble", true)) addBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "STOP" -> {
                stopSelf()
                return START_NOT_STICKY
            }
            "TOGGLE_PANEL" -> togglePanel()
            "TOGGLE_BUBBLE" -> toggleBubble()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        closePanel()
        bubble?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
            }
        }
        bubble = null
        super.onDestroy()
    }

    // ---------- előtér-értesítés ----------

    private fun startInForeground() {
        val chId = "sugogep"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(chId, "Súgógép", NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 0,
            Intent(this, OverlayService::class.java).setAction("STOP"),
            PendingIntent.FLAG_IMMUTABLE
        )
        val toggle = PendingIntent.getService(
            this, 1,
            Intent(this, OverlayService::class.java).setAction("TOGGLE_PANEL"),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopAction = Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
            "Leállítás",
            stop
        ).build()
        val n = Notification.Builder(this, chId)
            .setContentTitle("Súgógép fut")
            .setContentText("Koppints ide a panel megnyitásához")
            .setSmallIcon(android.R.drawable.ic_menu_help)
            .setContentIntent(toggle)
            .addAction(stopAction)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    // ---------- lebegő buborék ----------

    private fun addBubble() {
        val size = px(52)
        val tv = TextView(this).apply {
            text = "?"
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E61E6FE8"))
            }
        }
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = 0
        lp.y = px(220)

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false
        tv.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x
                    startY = lp.y
                    touchX = e.rawX
                    touchY = e.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - touchX
                    val dy = e.rawY - touchY
                    if (abs(dx) > px(6) || abs(dy) > px(6)) moved = true
                    if (moved) {
                        lp.x = startX + dx.toInt()
                        lp.y = startY + dy.toInt()
                        wm.updateViewLayout(v, lp)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) togglePanel()
                    true
                }
                else -> false
            }
        }
        wm.addView(tv, lp)
        bubble = tv
    }

    private fun toggleBubble() {
        val b = bubble
        if (b != null) {
            try {
                wm.removeView(b)
            } catch (e: Exception) {
            }
            bubble = null
            prefs.edit().putBoolean("bubble", false).apply()
            toast("Buborék elrejtve. Panel: csempe, oldalgomb vagy értesítés")
        } else {
            addBubble()
            prefs.edit().putBoolean("bubble", true).apply()
        }
    }

    // ---------- panel ----------

    private fun togglePanel() {
        if (panel == null) openPanel() else closePanel()
    }

    private fun openPanel() {
        val dm = resources.displayMetrics
        val lp = WindowManager.LayoutParams(
            (dm.widthPixels * 0.94f).toInt(),
            (dm.heightPixels * 0.46f).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        lp.y = px(40)
        lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        val p = buildPanel()
        wm.addView(p, lp)
        panel = p
    }

    private fun closePanel() {
        panel?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
            }
        }
        panel = null
    }

    private fun buildPanel(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FFFFFFFF"))
                cornerRadius = px(16).toFloat()
                setStroke(px(1), Color.LTGRAY)
            }
            setPadding(px(8), px(8), px(8), px(8))
        }

        val content = FrameLayout(this)

        val names = listOf("Jegyzet", "Levél", "AI", "Védelem", "Súgó")
        val builders: List<() -> View> = listOf(
            { noteView() }, { mailView() }, { aiView() }, { safetyView() }, { helpView() }
        )
        val tabButtons = ArrayList<Button>()

        fun select(i: Int) {
            content.removeAllViews()
            content.addView(builders[i](), FrameLayout.LayoutParams(MATCH, MATCH))
            for (k in tabButtons.indices) tabButtons[k].alpha = if (k == i) 1f else 0.55f
        }

        val tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        names.forEachIndexed { i, n ->
            val b = btn(n) { select(i) }
            b.textSize = 10.5f
            b.setPadding(px(2), 0, px(2), 0)
            b.setSingleLine(true)
            tabButtons.add(b)
            tabRow.addView(b, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        tabRow.addView(
            btn("✕") { closePanel() },
            LinearLayout.LayoutParams(px(48), WRAP)
        )

        root.addView(tabRow, LinearLayout.LayoutParams(MATCH, WRAP))
        root.addView(content, LinearLayout.LayoutParams(MATCH, 0, 1f))
        select(0)
        return root
    }

    // ---------- 1) Jegyzet ----------

    private fun noteView(): View {
        val et = edit("Gyors jegyzet… (automatikusan mentődik)", 6)
        et.setText(prefs.getString("note", ""))
        et.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                prefs.edit().putString("note", s?.toString() ?: "").apply()
            }
        })
        val buttons = row(
            btn("Másolás") { copy(et.text.toString()) },
            btn("Beillesztés") { et.append(paste()) },
            btn("Törlés") { et.setText("") }
        )
        return column(et, buttons)
    }

    // ---------- Levél ----------

    private fun mailView(): View {
        val to = edit("Címzett (e-mail)", 1)
        val subject = edit("Tárgy", 1)
        val body = edit("Levél szövege… (diktáláshoz használd a billentyűzet mikrofon gombját)", 5)
        to.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        subject.inputType = InputType.TYPE_CLASS_TEXT
        to.setText(prefs.getString("mail_to", ""))
        subject.setText(prefs.getString("mail_sub", ""))
        body.setText(prefs.getString("mail_body", ""))
        fun watch(et: EditText, key: String) {
            et.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    prefs.edit().putString(key, s?.toString() ?: "").apply()
                }
            })
        }
        watch(to, "mail_to")
        watch(subject, "mail_sub")
        watch(body, "mail_body")
        val actions = row(
            btn("Küldés…") { sendMail(to.text.toString(), subject.text.toString(), body.text.toString()) },
            btn("Másolás") { copy(body.text.toString()) },
            btn("Törlés") {
                to.setText("")
                subject.setText("")
                body.setText("")
            }
        )
        return column(to, subject, body, actions)
    }

    private fun sendMail(to: String, subject: String, body: String) {
        if (body.isBlank()) {
            toast("Üres a levél")
            return
        }
        val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
        val addrs = to.split(",", ";").map { it.trim() }.filter { it.isNotEmpty() }.toTypedArray()
        if (addrs.isNotEmpty()) i.putExtra(Intent.EXTRA_EMAIL, addrs)
        i.putExtra(Intent.EXTRA_SUBJECT, subject)
        i.putExtra(Intent.EXTRA_TEXT, body)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(i)
            closePanel()
        } catch (e: Exception) {
            toast("Nincs levelező app")
        }
    }

    // ---------- 2) AI-kérdező ----------

    private fun aiView(): View {
        val et = edit("Írd ide a kérdést…", 4)
        val hint = label("A kérdés előre kitöltve nyílik meg a kiválasztott szolgáltatásban.", 12f)
        val ask = row(
            btn("Claude") { openUrl("https://claude.ai/new?q=" + Uri.encode(et.text.toString()), et) },
            btn("Perplexity") { openUrl("https://www.perplexity.ai/search?q=" + Uri.encode(et.text.toString()), et) },
            btn("Google") { openUrl("https://www.google.com/search?q=" + Uri.encode(et.text.toString()), et) }
        )
        val tools = row(
            btn("Beillesztés") { et.append(paste()) },
            btn("Törlés") { et.setText("") }
        )
        return column(et, hint, ask, tools)
    }

    private fun openUrl(url: String, et: EditText) {
        copy(et.text.toString())
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            closePanel()
        } catch (e: Exception) {
            toast("Nem sikerült megnyitni")
        }
    }

    // ---------- 3) Telefonvédelem-ellenőrző ----------

    private fun safetyView(): View {
        val out = label("Nyomd meg az Ellenőrzés gombot.", 13f)
        val run = btn("Ellenőrzés indítása") {
            out.text = "Ellenőrzés fut…"
            Thread {
                val r = try {
                    runChecks()
                } catch (e: Exception) {
                    "Hiba: " + e.message
                }
                Handler(Looper.getMainLooper()).post { out.text = r }
            }.start()
        }
        return column(run, out)
    }

    private fun runChecks(): String {
        val sb = StringBuilder()
        fun ok(t: String) { sb.append("✅ ").append(t).append('\n') }
        fun warn(t: String) { sb.append("⚠️ ").append(t).append('\n') }
        fun info(t: String) { sb.append("ℹ️ ").append(t).append('\n') }

        info("Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")")

        // biztonsági javítás kora
        try {
            val patch = java.time.LocalDate.parse(Build.VERSION.SECURITY_PATCH)
            val days = java.time.temporal.ChronoUnit.DAYS.between(patch, java.time.LocalDate.now())
            if (days > 120) warn("Biztonsági javítás: " + patch + " (" + days + " napos)")
            else ok("Biztonsági javítás: " + patch + " (" + days + " napos)")
        } catch (e: Exception) {
            info("Biztonsági javítás: " + Build.VERSION.SECURITY_PATCH)
        }

        // képernyőzár
        val km = getSystemService(KeyguardManager::class.java)
        if (km != null && km.isDeviceSecure) ok("Képernyőzár be van állítva")
        else warn("Nincs képernyőzár")

        // fejlesztői beállítások, USB-hibakeresés
        val dev = Settings.Global.getInt(contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0)
        val adb = Settings.Global.getInt(contentResolver, Settings.Global.ADB_ENABLED, 0)
        if (dev == 1) warn("Fejlesztői beállítások be vannak kapcsolva") else ok("Fejlesztői beállítások kikapcsolva")
        if (adb == 1) warn("USB-hibakeresés be van kapcsolva") else ok("USB-hibakeresés kikapcsolva")

        // kisegítő szolgáltatások
        val acc = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        if (acc.isNullOrBlank()) {
            ok("Nincs bekapcsolt kisegítő szolgáltatás")
        } else {
            val list = acc.split(":").map { it.substringBefore("/") }.distinct()
            warn("Kisegítő szolgáltatás bekapcsolva (" + list.size + "): " + list.joinToString(", "))
        }

        // eszközrendszergazdák
        val dpm = getSystemService(DevicePolicyManager::class.java)
        val admins = dpm?.activeAdmins
        if (admins.isNullOrEmpty()) {
            ok("Nincs aktív eszközrendszergazda app")
        } else {
            warn("Eszközrendszergazda appok: " + admins.joinToString(", ") { it.packageName })
        }

        // telepített appok
        val pm = packageManager
        @Suppress("DEPRECATION")
        val pkgs = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
        val sensitive = listOf(
            "android.permission.SYSTEM_ALERT_WINDOW" to "Más appok felett rajzolhat",
            "android.permission.READ_SMS" to "SMS-t olvashat",
            "android.permission.REQUEST_INSTALL_PACKAGES" to "Appot telepíthet",
            "android.permission.BIND_ACCESSIBILITY_SERVICE" to "Kisegítő szolgáltatás"
        )
        val hits = HashMap<String, MutableList<String>>()
        val sideloaded = ArrayList<String>()
        val trusted = setOf("com.android.vending", "com.sec.android.app.samsungapps")
        for (pi in pkgs) {
            val ai = pi.applicationInfo ?: continue
            val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            if (isSystem || pi.packageName == packageName) continue
            val name = pm.getApplicationLabel(ai).toString()
            val perms = pi.requestedPermissions ?: emptyArray()
            for ((perm, _) in sensitive) {
                if (perms.contains(perm)) hits.getOrPut(perm) { ArrayList() }.add(name)
            }
            @Suppress("DEPRECATION")
            val installer = pm.getInstallerPackageName(pi.packageName)
            if (installer == null || installer !in trusted) sideloaded.add(name)
        }
        for ((perm, desc) in sensitive) {
            val l = hits[perm]
            if (l != null && l.isNotEmpty()) {
                warn(desc + " (" + l.size + "): " + l.take(8).joinToString(", ") + if (l.size > 8) "…" else "")
            }
        }
        if (sideloaded.isEmpty()) {
            ok("Minden app Play / Galaxy Store forrásból van")
        } else {
            info("Nem bolti forrásból (" + sideloaded.size + "): " + sideloaded.take(10).joinToString(", ") + if (sideloaded.size > 10) "…" else "")
        }
        return sb.toString()
    }

    // ---------- 4) Súgó / gyorsgombok ----------

    private fun helpView(): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        box.addView(btn("Buborék ki/be") { toggleBubble() })
        box.addView(label("Linux-asztal (Termux)", 14f))
        box.addView(row(
            btn("Linux indítás") { startLinux() },
            btn("Linux ablak") { launchApp("com.termux.x11") }
        ))
        box.addView(btn("Linux frissítés") { updateLinux() })
        box.addView(label("Programok indítása (Linux fusson)", 14f))
        box.addView(row(
            btn("Writer") { runLinux("libreoffice --writer", "Writer") },
            btn("Calc") { runLinux("libreoffice --calc", "Calc") }
        ))
        box.addView(row(
            btn("Firefox") { runLinux("firefox", "Firefox") },
            btn("VLC lejátszó") { runLinux("vlc", "VLC") }
        ))
        box.addView(btn("Fájlkezelő") { runLinux("thunar", "Fájlkezelő") })
        box.addView(label("Mentés", 14f))
        box.addView(btn("Mappa mentése a telefonra") { backupLinux() })
        box.addView(label("Linux programok telepítése", 14f))
        box.addView(row(
            btn("VLC") { installLinux("vlc-qt", "VLC") },
            btn("Szövegszerk.") { installLinux("mousepad", "Szövegszerkesztő") }
        ))
        box.addView(row(
            btn("Képnézegető") { installLinux("ristretto", "Képnézegető") },
            btn("PDF-olvasó") { installLinux("evince", "PDF-olvasó") }
        ))
        box.addView(btn("Tömörítő") { installLinux("xarchiver", "Tömörítő") })
        box.addView(label("Gyors beállítások", 14f))
        val settings = listOf(
            "Wi-Fi" to Settings.ACTION_WIFI_SETTINGS,
            "Bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS,
            "Akkumulátor" to Intent.ACTION_POWER_USAGE_SUMMARY,
            "Appok" to Settings.ACTION_APPLICATION_SETTINGS,
            "Kisegítő" to Settings.ACTION_ACCESSIBILITY_SETTINGS,
            "Biztonság" to Settings.ACTION_SECURITY_SETTINGS,
            "Fejlesztői" to Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,
            "Más appok felett" to Settings.ACTION_MANAGE_OVERLAY_PERMISSION
        )
        for (chunk in settings.chunked(3)) {
            box.addView(row(*chunk.map { (n, a) -> btn(n) { openSetting(a) } }.toTypedArray()))
        }

        box.addView(label("Appok indítása", 14f))
        val apps = listOf(
            "Claude" to "com.anthropic.claude",
            "Perplexity" to "ai.perplexity.app.android",
            "Gmail" to "com.google.android.gm",
            "GitHub" to "com.github.android",
            "Chrome" to "com.android.chrome"
        )
        for (chunk in apps.chunked(3)) {
            box.addView(row(*chunk.map { (n, p) -> btn(n) { launchApp(p) } }.toTypedArray()))
        }

        box.addView(label("Gyorsszövegek (soronként egy, koppintásra másolódik)", 14f))
        val snips = edit("pl. e-mail cím, gyakori válasz…", 3)
        snips.setText(prefs.getString("snips", ""))
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun refresh() {
            list.removeAllViews()
            val lines = snips.text.toString().lines().map { it.trim() }.filter { it.isNotEmpty() }
            for (line in lines) {
                list.addView(btn(line.take(40)) { copy(line) })
            }
        }
        box.addView(snips)
        box.addView(btn("Gyorsszövegek mentése") {
            prefs.edit().putString("snips", snips.text.toString()).apply()
            refresh()
            toast("Mentve")
        })
        box.addView(list)
        refresh()

        return ScrollView(this).apply { addView(box) }
    }

    private fun startLinux() {
        try {
            val i = Intent()
            i.setClassName("com.termux", "com.termux.app.RunCommandService")
            i.action = "com.termux.RUN_COMMAND"
            i.putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/home/start-linux.sh")
            i.putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/com.termux/files/home")
            i.putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
            startForegroundService(i)
            closePanel()
        } catch (e: Exception) {
            toast("Termux nem indítható (engedély vagy telepítés?)")
        }
    }

    private fun termuxRun(script: String, okMsg: String) {
        try {
            val i = Intent()
            i.setClassName("com.termux", "com.termux.app.RunCommandService")
            i.action = "com.termux.RUN_COMMAND"
            i.putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
            i.putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c", script))
            i.putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/com.termux/files/home")
            i.putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
            startForegroundService(i)
            toast(okMsg)
        } catch (e: Exception) {
            toast("Termux nem indítható (engedély vagy telepítés?)")
        }
    }

    private fun runLinux(cmd: String, name: String) {
        termuxRun("export DISPLAY=:0; setsid nohup $cmd >/dev/null 2>&1 &", "$name indítása… (a Linux fusson)")
    }

    private fun backupLinux() {
        val script = "d=\$HOME/storage/downloads/Linux-mentes; mkdir -p \"\$d\" || exit 1; " +
            "out=\"\$d/mentes-\$(date +%Y%m%d-%H%M).tar.gz\"; cd \"\$HOME\"; shopt -s nullglob; items=(); " +
            "for f in *; do [ \"\$f\" = storage ] || items+=(\"\$f\"); done; tar -czf \"\$out\" \"\${items[@]}\""
        termuxRun(script, "Mentés elindult: Letöltések / Linux-mentes")
    }

    private fun installLinux(pkg: String, name: String) {
        try {
            val i = Intent()
            i.setClassName("com.termux", "com.termux.app.RunCommandService")
            i.action = "com.termux.RUN_COMMAND"
            i.putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
            i.putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c",
                "export DEBIAN_FRONTEND=noninteractive; apt-get update -y && apt-get install -y -o Dpkg::Options::=--force-confold -o Dpkg::Options::=--force-confdef $pkg"))
            i.putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/com.termux/files/home")
            i.putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
            startForegroundService(i)
            toast("$name telepítése elindult a háttérben")
        } catch (e: Exception) {
            toast("Termux nem indítható (engedély vagy telepítés?)")
        }
    }

    private fun updateLinux() {
        try {
            val i = Intent()
            i.setClassName("com.termux", "com.termux.app.RunCommandService")
            i.action = "com.termux.RUN_COMMAND"
            i.putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
            i.putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c",
                "export DEBIAN_FRONTEND=noninteractive; apt-get update -y && apt-get upgrade -y -o Dpkg::Options::=--force-confold -o Dpkg::Options::=--force-confdef"))
            i.putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/com.termux/files/home")
            i.putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
            startForegroundService(i)
            toast("Frissítés elindult a háttérben")
        } catch (e: Exception) {
            toast("Termux nem indítható (engedély vagy telepítés?)")
        }
    }

    private fun openSetting(action: String) {
        try {
            startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            closePanel()
        } catch (e: Exception) {
            toast("Nem nyitható meg ezen a telefonon")
        }
    }

    private fun launchApp(pkg: String) {
        val i = packageManager.getLaunchIntentForPackage(pkg)
        if (i == null) {
            toast("Nincs telepítve")
            return
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
        closePanel()
    }

    // ---------- segédek ----------

    private fun btn(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 12f
        minimumHeight = px(36)
        setOnClickListener { onClick() }
    }

    private fun label(t: String, size: Float): TextView = TextView(this).apply {
        text = t
        textSize = size
        setTextColor(Color.parseColor("#222222"))
        setPadding(px(4), px(6), px(4), px(2))
    }

    private fun edit(hintText: String, lines: Int): EditText = EditText(this).apply {
        hint = hintText
        setTextColor(Color.BLACK)
        setHintTextColor(Color.GRAY)
        textSize = 14f
        minLines = lines
        gravity = Gravity.TOP or Gravity.START
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
    }

    private fun row(vararg views: View): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        for (v in views) addView(v, LinearLayout.LayoutParams(0, WRAP, 1f))
    }

    private fun column(vararg views: View): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (v in views) box.addView(v, LinearLayout.LayoutParams(MATCH, WRAP))
        return ScrollView(this).apply { addView(box) }
    }

    private fun copy(text: String) {
        val cm = getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("sugogep", text))
        toast("Vágólapra másolva")
    }

    private fun paste(): String {
        return try {
            val cm = getSystemService(ClipboardManager::class.java)
            cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    private fun toast(t: String) {
        Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
    }
}
