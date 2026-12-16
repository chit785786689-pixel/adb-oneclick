package com.example.adbclick

import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import rikka.shizuku.Shizuku
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Act(val label: String, val ask: String?, val cmd: (String) -> String)

class MainActivity : Activity() {
    private lateinit var out: TextView
    private lateinit var status: TextView
    private val dl = "/sdcard/Download"

    private val permL = Shizuku.OnRequestPermissionResultListener { _, _ -> runOnUiThread { refresh() } }
    private val binderL = Shizuku.OnBinderReceivedListener { runOnUiThread { refresh() } }
    private val deadL = Shizuku.OnBinderDeadListener { runOnUiThread { refresh() } }

    private fun ts() = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    private fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"
    private fun key(c: Int) = "input keyevent $c"
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    // ခလုတ်တွေ ဒီနေရာမှာ ထပ်ထည့်နိုင်ပါတယ် (adb shell နောက်က command ကိုရေးပါ)
    private val acts = listOf(
        Act("🔋 Battery", null) { "dumpsys battery" },
        Act("ℹ️ Device Info", null) {
            "for k in ro.product.model ro.product.brand ro.build.version.release ro.build.version.sdk; do echo \$k: \$(getprop \$k); done"
        },
        Act("📸 Screenshot", null) {
            val f = "$dl/shot_${ts()}.png"
            "screencap -p $f && echo သိမ်းပြီး: $f"
        },
        Act("🎥 Screen Record 10s", null) {
            val f = "$dl/rec_${ts()}.mp4"
            "screenrecord --time-limit 10 $f; echo သိမ်းပြီး: $f"
        },
        Act("📋 Installed Apps", null) { "pm list packages -3" },
        Act("🗑 App Uninstall", "Package name (ဥပမာ com.example.app)") { "pm uninstall ${q(it)}" },
        Act("🧹 App Data Clear", "Package name") { "pm clear ${q(it)}" },
        Act("🚀 App ဖွင့်မယ်", "Package name") {
            "monkey -p ${q(it)} -c android.intent.category.LAUNCHER 1"
        },
        Act("🏠 Home", null) { key(3) },
        Act("◀️ Back", null) { key(4) },
        Act("▣ Recents", null) { key(187) },
        Act("🔒 Power/Lock", null) { key(26) },
        Act("🔊 Volume +", null) { key(24) },
        Act("🔉 Volume -", null) { key(25) },
        Act("📝 Logcat 200", null) { "logcat -d -t 200" },
        Act("🔄 Reboot", null) { "reboot" },
        Act("🛠 Recovery", null) { "reboot recovery" },
        Act("⚡ Bootloader", null) { "reboot bootloader" },
        Act("⌨️ Custom shell command", "ဥပမာ ls /sdcard  (adb shell မလိုပါ)") { it }
    )

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#111111"))
            setPadding(dp(8), dp(28), dp(8), dp(8))
        }
        status = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 15f
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        root.addView(status)
        root.addView(row(
            btn("🔧 Shizuku ဖွင့်") { openShizuku() },
            btn("🔑 Permission တောင်း") { reqPerm() }
        ))

        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        acts.chunked(2).forEach { pair ->
            grid.addView(row(*pair.map { a -> btn(a.label) { onAct(a) } }.toTypedArray()))
        }
        val sv = ScrollView(this).apply { addView(grid) }
        root.addView(sv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        out = TextView(this).apply {
            setTextColor(Color.GREEN)
            typeface = Typeface.MONOSPACE
            textSize = 12f
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setBackgroundColor(Color.BLACK)
            text = "အဆင်သင့်ပါ"
        }
        val osv = ScrollView(this).apply { addView(out) }
        root.addView(osv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)))

        setContentView(root)

        Shizuku.addBinderReceivedListenerSticky(binderL)
        Shizuku.addBinderDeadListener(deadL)
        Shizuku.addRequestPermissionResultListener(permL)
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(binderL)
        Shizuku.removeBinderDeadListener(deadL)
        Shizuku.removeRequestPermissionResultListener(permL)
        super.onDestroy()
    }

    private fun btn(t: String, click: () -> Unit) = Button(this).apply {
        text = t
        isAllCaps = false
        setOnClickListener { click() }
    }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        views.forEach {
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            lp.setMargins(dp(3), dp(3), dp(3), dp(3))
            addView(it, lp)
        }
    }

    private fun alive() = try { Shizuku.pingBinder() } catch (e: Throwable) { false }
    private fun granted() = try {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (e: Throwable) { false }

    private fun refresh() {
        status.text = when {
            !alive() -> "❌ Shizuku run မနေပါ။ Shizuku app ဖွင့်ပြီး Start လုပ်ပါ"
            !granted() -> "⚠️ Shizuku run နေပါပြီ။ Permission တောင်းပါ"
            else -> "✅ အဆင်သင့်ပါ"
        }
    }

    private fun show(t: String) { out.text = t.takeLast(20000) }

    private fun openShizuku() {
        val i = packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
        if (i != null) startActivity(i)
        else show("Shizuku app မတွေ့ပါ။ Play Store (သို့) GitHub (RikkaApps/Shizuku) ကနေ install လုပ်ပါ")
    }

    private fun reqPerm() {
        when {
            !alive() -> show("Shizuku ကို အရင် Start လုပ်ပါ")
            granted() -> refresh()
            else -> Shizuku.requestPermission(1)
        }
    }

    private fun onAct(a: Act) {
        if (a.ask == null) {
            runShell(a.cmd(""))
            return
        }
        val et = EditText(this).apply { hint = a.ask }
        AlertDialog.Builder(this)
            .setTitle(a.label)
            .setView(et)
            .setPositiveButton("OK") { _, _ ->
                val v = et.text.toString().trim()
                if (v.isNotEmpty()) runShell(a.cmd(v))
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun runShell(cmd: String) {
        if (!alive() || !granted()) {
            show("Shizuku မအဆင်သင့်ပါ။ အပေါ်က ခလုတ်တွေနဲ့ အရင်စီစဉ်ပါ")
            return
        }
        show("$ $cmd\n\nလုပ်နေပါတယ်...")
        Thread {
            val res = try {
                val m = Shizuku::class.java.getDeclaredMethod(
                    "newProcess",
                    Array<String>::class.java,
                    Array<String>::class.java,
                    String::class.java
                )
                m.isAccessible = true
                val p = m.invoke(null, arrayOf("sh", "-c", "$cmd 2>&1"), null, null) as Process
                val t = p.inputStream.bufferedReader().readText()
                p.waitFor()
                t.trim().ifEmpty { "(ပြီးပါပြီ)" }
            } catch (e: Throwable) {
                "Error: ${e.cause ?: e}"
            }
            runOnUiThread { show("$ $cmd\n\n$res") }
        }.start()
    }
}
