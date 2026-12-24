package nl.nyrox.daily

import android.content.Context
import java.io.File

object Tail {
    fun base(c: Context): String {
        val p = c.getSharedPreferences("daily", Context.MODE_PRIVATE)
        val dir = File(c.filesDir, "tailscale").apply { mkdirs() }
        val target = p.getString("url", "")!!.removePrefix("http://").trimEnd('/')
        val host = "daily-" + p.getString("user", "")!!.replace('_', '-')
        return "http://" + tsbridge.Tsbridge.start(dir.path, p.getString("authkey", ""), host, target)
    }
}
