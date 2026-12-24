package nl.nyrox.daily

import android.app.Activity
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.provider.MediaStore
import android.widget.*
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("daily", MODE_PRIVATE) }
    private lateinit var status: TextView

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setPadding(48, 48, 48, 48)
        }
        fun button(label: String, run: () -> Unit) =
            box.addView(Button(this).apply { text = label; setOnClickListener { run() } })
        fun field(hintText: String, key: String) = EditText(this).apply {
            hint = hintText; setText(prefs.getString(key, "")); setSingleLine(); box.addView(this)
        }
        status = TextView(this).apply { textSize = 18f }
        box.addView(status)
        button("Take selfie") { capture() }
        val url = field("Server, e.g. 100.x.y.z:8000", "url")
        val key = field("Tailscale auth key (first time only)", "authkey")
        val user = field("Username", "user")
        val pass = field("Password", "pass")
        pass.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        button("Log in and upload") {
            prefs.edit().putString("url", url.text.toString().trim())
                .putString("authkey", key.text.toString().trim())
                .putString("user", user.text.toString().trim().lowercase())
                .putString("pass", pass.text.toString()).apply()
            Upload.enqueue(this); refresh()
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
        button("Download last year's wrapped") { download(LocalDate.now().year - 1) }
        button("Download this year's wrapped") { download(LocalDate.now().year) }
        button("Set reminder time") {
            TimePickerDialog(this, { _, h, m ->
                prefs.edit().putInt("hour", h).putInt("minute", m).apply()
                Reminder.schedule(this); refresh()
            }, prefs.getInt("hour", 19), prefs.getInt("minute", 0), true).show()
        }
        setContentView(ScrollView(this).apply { addView(box) })
        if (android.os.Build.VERSION.SDK_INT >= 33)
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        Reminder.schedule(this)
        Upload.enqueue(this)
    }

    private fun download(year: Int) {
        kotlin.concurrent.thread {
            val server = try { Tail.base(this) } catch (e: Exception) { null }
            runOnUiThread {
                if (server == null) Toast.makeText(this, "Can't connect", Toast.LENGTH_LONG).show()
                else startDownload(server, year)
            }
        }
    }

    private fun startDownload(server: String, year: Int) {
        val request = android.app.DownloadManager.Request(android.net.Uri.parse("$server/wrapped/$year"))
            .addRequestHeader("Authorization", Upload.auth(prefs))
            .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, "wrapped-$year.mp4")
        if (android.os.Build.VERSION.SDK_INT < 29)
            requestPermissions(arrayOf(android.Manifest.permission.WRITE_EXTERNAL_STORAGE), 3)
        getSystemService(android.app.DownloadManager::class.java).enqueue(request)
        Toast.makeText(this, "Downloading (fails if it isn't made yet)", Toast.LENGTH_LONG).show()
    }

    override fun onResume() { super.onResume(); refresh() }

    private fun refresh() {
        val done = prefs.getString("last", "") == LocalDate.now().toString()
        val waiting = Upload.pending(this).listFiles()?.size ?: 0
        status.text = (if (done) "Today is done ✓" else "Nothing yet today") +
            "\nWaiting to upload: $waiting" +
            "\nReminder: %02d:%02d".format(prefs.getInt("hour", 19), prefs.getInt("minute", 0))
    }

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
            prefs.edit().putString("last", LocalDate.now().toString()).apply()
            Upload.enqueue(this)
        } else file.delete()
        refresh()
    }
}
