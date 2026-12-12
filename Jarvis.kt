package com.openjarvis.android

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.io.File
import java.util.Date

object Jarvis {
    // Local-first: on-device model if present, else Ollama on your LAN (edit the IP/model).
    fun engine(ctx: Context): Engine {
        val f = File(ctx.filesDir, "model.task")
        return if (f.exists()) OnDeviceEngine(ctx, f.path) else OllamaEngine("http://192.168.1.10:11434", "llama3.2")
    }
    fun tools(ctx: Context): List<Tool> = listOf(TimeTool(), CalendarTool(ctx))

    suspend fun digest(ctx: Context): String {
        val cal = CalendarTool(ctx).run("")
        return engine(ctx).generate(
            "Write a short, friendly spoken morning briefing. Now: ${Date()}.\nCalendar:\n$cal")
    }
}

/** Scheduled agent: daily morning digest delivered as a notification. */
class DigestWorker(private val ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val text = try { Jarvis.digest(ctx) } catch (e: Exception) { return Result.retry() }
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("digest", "Digest", NotificationManager.IMPORTANCE_DEFAULT))
        nm.notify(1, NotificationCompat.Builder(ctx, "digest").setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Morning digest").setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).build())
        return Result.success()
    }
}
