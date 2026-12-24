package nl.nyrox.daily

import android.content.Context
import androidx.work.*
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

class Upload(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("daily", Context.MODE_PRIVATE)
        if (prefs.getString("url", "")!!.isEmpty()) return Result.success()
        val server = try { Tail.base(applicationContext) } catch (e: Exception) { return Result.retry() }
        var failed = false
        File(applicationContext.filesDir, "pending/u_").listFiles().orEmpty().forEach {
            it.renameTo(File(pending(applicationContext), it.name))
        }
        for (file in pending(applicationContext).listFiles().orEmpty()) {
            try {
                val c = URL("$server/upload/${file.name}").openConnection() as HttpURLConnection
                c.requestMethod = "PUT"
                c.connectTimeout = 15000
                c.readTimeout = 60000
                c.doOutput = true
                c.setRequestProperty("Authorization", auth(prefs))
                c.setFixedLengthStreamingMode(file.length())
                c.outputStream.use { out -> file.inputStream().use { it.copyTo(out) } }
                if (c.responseCode == 200) file.delete() else failed = true
                c.disconnect()
            } catch (e: Exception) {
                failed = true
            }
        }
        return if (failed) Result.retry() else Result.success()
    }

    companion object {
        fun auth(p: android.content.SharedPreferences) = "Basic " + android.util.Base64.encodeToString(
            "${p.getString("user", "")}:${p.getString("pass", "")}".toByteArray(), android.util.Base64.NO_WRAP)

        fun pending(c: Context): File {
            val user = c.getSharedPreferences("daily", Context.MODE_PRIVATE).getString("user", "")!!
            return File(c.filesDir, "pending/u_$user").apply { mkdirs() }
        }

        fun enqueue(context: Context) {
            val work = OneTimeWorkRequestBuilder<Upload>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork("upload", ExistingWorkPolicy.APPEND_OR_REPLACE, work)
        }
    }
}
