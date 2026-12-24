package nl.nyrox.daily

import android.app.Activity
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.provider.MediaStore
import android.widget.*
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("daily", MODE_PRIVATE) }
    private var inSettings = false

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun shape(color: String, radius: Int) = GradientDrawable().apply {
        setColor(Color.parseColor(color)); cornerRadius = dp(radius).toFloat()
    }

    private fun LinearLayout.label(value: String, size: Float, color: String = "#FFFFFF") =
        TextView(context).also {
            it.text = value; it.textSize = size; it.setTextColor(Color.parseColor(color))
            it.gravity = Gravity.CENTER
            addView(it, LinearLayout.LayoutParams(-1, -2))
        }

    private fun LinearLayout.action(value: String, color: String, run: () -> Unit) =
        Button(context).also {
            it.text = value; it.isAllCaps = false; it.textSize = 17f
            it.setTextColor(Color.WHITE); it.background = shape(color, 28); it.stateListAnimator = null
            it.setOnClickListener { run() }
            addView(it, LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(12) })
        }

    private fun LinearLayout.field(hintText: String, key: String, secret: Boolean = false) =
        EditText(context).also {
            it.hint = hintText; it.setText(prefs.getString(key, "")); it.setSingleLine()
            if (secret) it.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            it.setTextColor(Color.WHITE); it.setHintTextColor(Color.GRAY)
            it.background = shape("#1C1C23", 14); it.setPadding(dp(16), dp(14), dp(16), dp(14))
            addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        }

    private fun screen(fill: LinearLayout.() -> Unit) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(24), dp(24), dp(24)); fill()
        }
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; isFillViewport = true; addView(box) })
    }

    private fun home() {
        inSettings = false
        screen {
            val today = LocalDate.now()
            val days = prefs.getStringSet("days", emptySet())!!
            val done = today.toString() in days
            var day = if (done) today else today.minusDays(1)
            var streak = 0
            while (day.toString() in days) { streak++; day = day.minusDays(1) }
            label("Daily", 30f)
            label(today.format(DateTimeFormatter.ofPattern("EEEE d MMMM")), 15f, "#9A9AA5")
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; background = shape("#1C1C23", 24)
                setPadding(dp(16), dp(28), dp(16), dp(24))
                label(streak.toString(), 64f, "#FF6B5E")
                label("day streak", 16f, "#9A9AA5")
                val week = LinearLayout(context).apply { gravity = Gravity.CENTER }
                for (i in 6 downTo 0) {
                    val d = today.minusDays(i.toLong())
                    week.addView(TextView(context).apply {
                        text = d.dayOfWeek.name.take(1); gravity = Gravity.CENTER; setTextColor(Color.WHITE)
                        background = shape(if (d.toString() in days) "#FF6B5E" else "#2C2C36", 18)
                    }, LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginStart = dp(3); marginEnd = dp(3) })
                }
                addView(week, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(20) })
            }
            addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24); bottomMargin = dp(12) })
            val waiting = Upload.pending(context).listFiles()?.size ?: 0
            label(if (waiting > 0) "$waiting waiting to upload" else "Nothing waiting to upload", 14f, "#9A9AA5")
            addView(Space(context), LinearLayout.LayoutParams(-1, 0, 1f))
            action(if (done) "Take another selfie" else "Take today's selfie", "#FF6B5E") { capture() }
            action("Settings", "#2C2C36") { settings() }
        }
    }

    private fun settings() {
        inSettings = true
        screen {
            label("Settings", 26f)
            val url = field("Server, e.g. 100.x.y.z:8000", "url")
            val user = field("Username", "user")
            val pass = field("Password", "pass", true)
            val key = field("Tailscale auth key (first time only)", "authkey", true)
            val who = prefs.getString("user", "")!!
            if (who.isNotEmpty()) label("Logged in as $who", 14f, "#9A9AA5")
            action("Send waiting photos (${Upload.pending(context).listFiles()?.size ?: 0})", "#2C2C36") {
                Toast.makeText(context, "Sending…", Toast.LENGTH_SHORT).show()
                kotlin.concurrent.thread {
                    val result = Upload.send(applicationContext)
                    runOnUiThread {
                        Toast.makeText(context, result, Toast.LENGTH_LONG).show()
                        if (inSettings) settings()
                    }
                }
            }
            if (who.isNotEmpty()) {
                label("Change password", 18f)
                val first = field("New password (8+ characters)", "new1", true)
                val second = field("Repeat new password", "new2", true)
                action("Change password", "#2C2C36") {
                    val new = first.text.toString()
                    if (new.length < 8 || new != second.text.toString())
                        Toast.makeText(context, "Use 8+ characters and type it the same twice", Toast.LENGTH_LONG).show()
                    else changePassword(new)
                }
                label("Account", 18f)
            }
            action("Log in and upload", "#FF6B5E") {
                prefs.edit().putString("url", url.text.toString().trim())
                    .putString("user", user.text.toString().trim().lowercase())
                    .putString("pass", pass.text.toString())
                    .putString("authkey", key.text.toString().trim()).apply()
                Upload.enqueue(context); login()
            }
            action("Reminder at %02d:%02d".format(prefs.getInt("hour", 19), prefs.getInt("minute", 0)), "#2C2C36") {
                TimePickerDialog(context, { _, h, m ->
                    prefs.edit().putInt("hour", h).putInt("minute", m).apply()
                    Reminder.schedule(context); settings()
                }, prefs.getInt("hour", 19), prefs.getInt("minute", 0), true).show()
            }
            action("Download last year's wrapped", "#2C2C36") { download(LocalDate.now().year - 1) }
            label("Custom time lapse", 18f)
            val from = chosen("from", LocalDate.now().withDayOfYear(1))
            val to = chosen("to", LocalDate.now())
            action("From: $from", "#2C2C36") { pick("from", from) }
            action("To: $to", "#2C2C36") { pick("to", to) }
            action("Make and download", "#FF6B5E") { makeTimelapse(from, to) }
            action("Back", "#2C2C36") { home() }
        }
    }

    private fun chosen(key: String, fallback: LocalDate) =
        prefs.getString(key, null)?.let { LocalDate.parse(it) } ?: fallback

    private fun pick(key: String, current: LocalDate) {
        android.app.DatePickerDialog(this, { _, y, m, d ->
            prefs.edit().putString(key, LocalDate.of(y, m + 1, d).toString()).apply()
            settings()
        }, current.year, current.monthValue - 1, current.dayOfMonth).show()
    }

    private fun makeTimelapse(from: LocalDate, to: LocalDate) {
        fun say(text: String) = runOnUiThread { Toast.makeText(this, text, Toast.LENGTH_LONG).show() }
        if (from.isAfter(to)) { say("\"From\" is after \"To\""); return }
        say("Making your time lapse, keep the app open")
        kotlin.concurrent.thread {
            try {
                val server = Tail.base(this)
                val c = java.net.URL("$server/timelapse/$from/$to").openConnection() as java.net.HttpURLConnection
                c.requestMethod = "POST"
                c.readTimeout = 600000
                c.setRequestProperty("Authorization", Upload.auth(prefs))
                when (c.responseCode) {
                    200 -> runOnUiThread { startDownload("$server/timelapse/$from/$to", "timelapse-${from}_$to.mp4") }
                    404 -> say("No uploaded photos in that period")
                    else -> say("Server error ${c.responseCode}")
                }
            } catch (e: Exception) { say("Failed: " + e.message) }
        }
    }

    private fun changePassword(new: String) {
        kotlin.concurrent.thread {
            var changed = false
            val message = try {
                val c = java.net.URL(Tail.base(this) + "/password").openConnection() as java.net.HttpURLConnection
                c.requestMethod = "POST"
                c.connectTimeout = 15000
                c.readTimeout = 30000
                c.doOutput = true
                c.setRequestProperty("Authorization", Upload.auth(prefs))
                c.outputStream.use { it.write(new.toByteArray()) }
                when (c.responseCode) {
                    200 -> { prefs.edit().putString("pass", new).apply(); changed = true; "Password changed" }
                    401 -> "Your current login is wrong, log in again first"
                    else -> "Server error ${c.responseCode}"
                }
            } catch (e: Exception) { "Not confirmed, can't reach the server" }
            runOnUiThread {
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                if (changed && inSettings) settings()
            }
        }
    }

    private fun login() {
        kotlin.concurrent.thread {
            val message = try {
                val c = java.net.URL(Tail.base(this) + "/me").openConnection() as java.net.HttpURLConnection
                c.connectTimeout = 10000
                c.setRequestProperty("Authorization", Upload.auth(prefs))
                if (c.responseCode == 200) "Logged in" else "Wrong username or password"
            } catch (e: Exception) { "Can't connect: " + e.message }
            runOnUiThread { Toast.makeText(this, message, Toast.LENGTH_LONG).show() }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (inSettings) home() else super.onBackPressed() }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (prefs.getString("user", "")!!.isEmpty()) settings() else home()
        if (android.os.Build.VERSION.SDK_INT >= 33)
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        Reminder.schedule(this)
    }

    private fun download(year: Int) {
        kotlin.concurrent.thread {
            val server = try { Tail.base(this) } catch (e: Exception) { null }
            runOnUiThread {
                if (server == null) Toast.makeText(this, "Can't connect", Toast.LENGTH_LONG).show()
                else startDownload("$server/wrapped/$year", "wrapped-$year.mp4")
            }
        }
    }

    private fun startDownload(address: String, fileName: String) {
        val request = android.app.DownloadManager.Request(android.net.Uri.parse(address))
            .addRequestHeader("Authorization", Upload.auth(prefs))
            .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, fileName)
        if (android.os.Build.VERSION.SDK_INT < 29)
            requestPermissions(arrayOf(android.Manifest.permission.WRITE_EXTERNAL_STORAGE), 3)
        getSystemService(android.app.DownloadManager::class.java).enqueue(request)
        Toast.makeText(this, "Downloading (fails if it isn't made yet)", Toast.LENGTH_LONG).show()
    }

    override fun onResume() { super.onResume(); if (!inSettings) home() }

    private fun capture() {
        val name = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss")) + ".jpg"
        val file = File(filesDir, "capture/$name").apply { parentFile!!.mkdirs() }
        prefs.edit().putString("current", name).apply()
        val uri = FileProvider.getUriForFile(this, "nl.nyrox.daily.files", file)
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, uri)
            .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .putExtra("android.intent.extras.CAMERA_FACING", 1)
            .putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
        intent.clipData = android.content.ClipData.newRawUri("", uri)
        startActivityForResult(intent, 2)
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        val name = prefs.getString("current", null) ?: return
        val file = File(filesDir, "capture/$name")
        if (result == RESULT_OK && file.length() > 0) {
            file.renameTo(File(Upload.pending(this), name).apply { parentFile!!.mkdirs() })
            val day = LocalDate.now().toString()
            val days = prefs.getStringSet("days", emptySet())!! + day
            prefs.edit().putString("last", day).putStringSet("days", days).apply()
            Upload.enqueue(this)
        } else file.delete()
        home()
    }
}
