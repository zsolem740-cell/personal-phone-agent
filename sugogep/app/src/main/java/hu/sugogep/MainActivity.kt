package hu.sugogep

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
        }

        root.addView(TextView(this).apply {
            text = "Súgógép"
            textSize = 26f
            setTextColor(Color.BLACK)
        })
        root.addView(TextView(this).apply {
            text = "Lebegő buborék más appok felett: jegyzet, AI-kérdező, telefonvédelem-ellenőrző, súgó."
            textSize = 14f
            setTextColor(Color.DKGRAY)
            setPadding(0, pad / 2, 0, pad)
        })

        status = TextView(this).apply {
            textSize = 15f
            setTextColor(Color.BLACK)
            setPadding(0, 0, 0, pad)
        }
        root.addView(status)

        root.addView(button("1. Engedély megadása (más appok felett)") {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        })
        root.addView(button("2. Súgógép indítása") { startOverlay() })
        root.addView(button("Buborék ki/be") {
            val p = getSharedPreferences("sugogep", MODE_PRIVATE)
            if (OverlayService.running) {
                startService(Intent(this, OverlayService::class.java).setAction("TOGGLE_BUBBLE"))
            } else {
                val now = !p.getBoolean("bubble", true)
                p.edit().putBoolean("bubble", now).apply()
                toast(if (now) "Buborék: be" else "Buborék: ki (indításkor sem jelenik meg)")
            }
        })
        root.addView(button("Leállítás") {
            stopService(Intent(this, OverlayService::class.java))
            toast("Leállítva")
        })

        root.addView(TextView(this).apply {
            text = "Panel előhívása buborék nélkül:\n" +
                "• Csempe: húzd le az értesítési sávot, szerkesztés (ceruza), húzd be a Súgógép csempét.\n" +
                "• Oldalgomb: Beállítások, Speciális funkciók, Oldalgomb, Dupla nyomás, Alkalmazás megnyitása, Súgógép panel.\n" +
                "• Értesítés: koppints a Súgógép fut értesítésre."
            textSize = 13f
            setTextColor(Color.DKGRAY)
            setPadding(0, pad, 0, 0)
        })

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        val ok = Settings.canDrawOverlays(this)
        status.text = if (ok) "Engedély: rendben ✅" else "Engedély: még hiányzik ⚠️ (1. gomb)"
    }

    private fun startOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            toast("Előbb add meg az engedélyt (1. gomb)")
            return
        }
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        startForegroundService(Intent(this, OverlayService::class.java))
        toast("Elindult. Keresd a lebegő ? buborékot.")
        moveTaskToBack(true)
    }

    private fun button(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        setOnClickListener { onClick() }
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
}
