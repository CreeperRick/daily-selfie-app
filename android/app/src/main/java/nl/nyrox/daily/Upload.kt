package nl.nyrox.daily

import android.content.Context
import androidx.work.*
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class Upload(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        send(applicationContext) // no timed retries: the next photo or the button tries again
        return Result.success()
    }

    companion object {
        /** Sends every waiting photo and returns a message saying what happened. */
        @Synchronized
        fun send(context: Context): String {
            val prefs = context.getSharedPreferences("daily", Context.MODE_PRIVATE)
            if (prefs.getString("user", "")!!.isEmpty() || prefs.getString("url", "")!!.isEmpty())
                return "Log in first"
            File(context.filesDir, "pending/u_").listFiles().orEmpty().forEach {
                it.renameTo(File(pending(context), it.name))
            }
            val files = pending(context).listFiles().orEmpty().sortedBy { it.name }
            if (files.isEmpty()) return "Nothing to send"
            var sent = 0
            try {
                val server = Tail.base(context)
                for (file in files) {
                    val c = URL("$server/upload/${file.name}").openConnection() as HttpURLConnection
                    c.requestMethod = "PUT"
                    c.connectTimeout = 15000
                    c.readTimeout = 60000
                    c.doOutput = true
                    c.setRequestProperty("Authorization", auth(prefs))
                    c.setFixedLengthStreamingMode(file.length())
                    c.outputStream.use { out -> file.inputStream().use { it.copyTo(out) } }
                    val code = c.responseCode
                    c.disconnect()
                    if (code == 401) return "Server refused your username or password"
                    if (code == 200) { file.delete(); sent++ }
                }
            } catch (e: Exception) {
                return "Sent $sent, ${files.size - sent} still waiting (can't reach the server)"
            }
            return "Sent $sent, ${files.size - sent} still waiting"
        }

        fun auth(p: android.content.SharedPreferences) = "Basic " + android.util.Base64.encodeToString(
            "${p.getString("user", "")}:${p.getString("pass", "")}".toByteArray(), android.util.Base64.NO_WRAP)

        fun pending(c: Context): File {
            val user = c.getSharedPreferences("daily", Context.MODE_PRIVATE).getString("user", "")!!
            return File(c.filesDir, "pending/u_$user").apply { mkdirs() }
        }

        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "send", ExistingWorkPolicy.APPEND_OR_REPLACE, OneTimeWorkRequestBuilder<Upload>().build())
        }
    }
}
