package com.ggshaown.opensourcestore

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val context = applicationContext
        val store = LocalStore(context)
        if (!store.daily()) return@withContext Result.success()
        val installed = DeviceTools.installed(context, true).associateBy { it.packageId }
        val found = mutableListOf<Pair<Tracked, Release>>()
        for (t in store.tracked().filter { it.packageId.isNotBlank() }.take(20)) {
            val current = installed[t.packageId] ?: continue
            try {
                val release = ProjectApi.latest(t.project)
                if ((Versions.compare(release.tag, current.versionName) ?: 0) > 0 && store.lastNotified(t.project.id) != release.tag) found.add(t to release)
            } catch (e: CancellationException) { throw e } catch (_: Exception) { /* isolate each source */ }
        }
        if (found.isNotEmpty() && (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("updates", "应用更新候选", NotificationManager.IMPORTANCE_DEFAULT))
            if (nm.areNotificationsEnabled()) {
                val pending = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                nm.notify(1001, NotificationCompat.Builder(context, "updates")
                    .setSmallIcon(R.drawable.ic_notification).setContentTitle("发现 " + found.size + " 个更新候选")
                    .setContentText("打开开源商店检查 APK 包名、版本和签名")
                    .setContentIntent(pending).setAutoCancel(true).build())
                found.forEach { (t, r) -> store.markNotified(t.project.id, r.tag) }
            }
        }
        Result.success()
    }
    companion object {
        fun schedule(context: Context, enabled: Boolean) {
            val manager = WorkManager.getInstance(context)
            if (!enabled) { manager.cancelUniqueWork("daily-updates"); return }
            val request = PeriodicWorkRequestBuilder<UpdateWorker>(24, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            manager.enqueueUniquePeriodicWork("daily-updates", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
