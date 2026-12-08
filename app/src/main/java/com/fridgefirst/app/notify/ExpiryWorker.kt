package com.fridgefirst.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import com.fridgefirst.app.MainActivity
import com.fridgefirst.app.R
import com.fridgefirst.app.data.AppLanguage
import com.fridgefirst.app.data.FreshStatus
import com.fridgefirst.app.data.Repository
import com.fridgefirst.app.data.Settings
import com.fridgefirst.app.data.suggestRecipes
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class ExpiryWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val state = Repository(applicationContext).load() ?: return Result.success()
        val s = state.settings
        if (!s.notificationsEnabled) return Result.success()
        val remind = s.remindDays
        val expired = state.foods.filter { it.status(remind) == FreshStatus.EXPIRED }
        val expiring = state.foods.filter { it.status(remind) == FreshStatus.EXPIRING }.sortedBy { it.expiryDate }
        if (expired.isEmpty() && expiring.isEmpty()) return Result.success()
        val vi = s.language == AppLanguage.VI
        val title = if (vi) "Thực phẩm sắp hết hạn" else "Food Alerts"
        val names = (expiring + expired).take(4).joinToString(", ") { "${it.emoji} ${it.name}" }
        var text = if (vi) "${expiring.size} sắp hết hạn, ${expired.size} đã hết hạn: $names"
        else "${expiring.size} expiring soon, ${expired.size} expired: $names"
        suggestRecipes(state.foods, remind).firstOrNull { it.urgent > 0 }?.let {
            text += if (vi) "\n💡 Gợi ý: ${it.recipe.emoji} ${it.recipe.vi}" else "\n💡 Try: ${it.recipe.emoji} ${it.recipe.en}"
        }
        ExpiryScheduler.notify(applicationContext, title, text)
        return Result.success()
    }
}

object ExpiryScheduler {
    private const val CHANNEL = "expiry_alerts"
    private const val WORK = "daily_expiry_check"

    /** (Re)schedules the daily reminder at the user's chosen time, or cancels it when turned off. */
    fun sync(context: Context, settings: Settings) {
        val wm = WorkManager.getInstance(context)
        if (!settings.notificationsEnabled) { wm.cancelUniqueWork(WORK); return }
        val now = LocalDateTime.now()
        var next = now.with(LocalTime.of(settings.reminderHour.coerceIn(0, 23), settings.reminderMinute.coerceIn(0, 59)))
        if (!next.isAfter(now)) next = next.plusDays(1)
        val delay = Duration.between(now, next).toMinutes()
        val req = PeriodicWorkRequestBuilder<ExpiryWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(delay, TimeUnit.MINUTES)
            .addTag("h${settings.reminderHour}m${settings.reminderMinute}")
            .build()
        // UPDATE keeps the old schedule's phase; a new time must replace it so the delay is applied.
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, req)
    }

    fun runNow(context: Context) {
        WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<ExpiryWorker>().build())
    }

    fun notify(context: Context, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Expiry alerts", NotificationManager.IMPORTANCE_DEFAULT))
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN, "notifications")
        }
        val pi = PendingIntent.getActivity(context, 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(1001, n) }
    }
}
