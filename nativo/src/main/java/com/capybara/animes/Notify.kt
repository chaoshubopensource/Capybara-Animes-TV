package com.capybara.animes

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.*
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Animes seguidos no sininho: confere de tempos em tempos se saiu episódio novo. */
object Follow {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("follow", Context.MODE_PRIVATE)
    fun has(ctx: Context, name: String) = prefs(ctx).contains(name)

    fun set(ctx: Context, a: Anime, on: Boolean) {
        if (!on) return prefs(ctx).edit().remove(a.name).apply()
        prefs(ctx).edit().putString(a.name, JSONObject().put("tmdb", a.tmdb).put("af", a.afId).put("last", "").toString()).apply()
        WorkManager.getInstance(ctx).enqueue(OneTimeWorkRequestBuilder<CheckEpisodes>().build())
    }

    fun schedule(ctx: Context) {
        val work = PeriodicWorkRequestBuilder<CheckEpisodes>(3, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("episodios", ExistingPeriodicWorkPolicy.KEEP, work)
    }

    suspend fun check(ctx: Context) {
        val p = prefs(ctx)
        for ((name, raw) in p.all) {
            val o = runCatching { JSONObject(raw as String) }.getOrNull() ?: continue
            val last = runCatching { Repo.latest(o.optInt("tmdb"), o.optString("af")) }.getOrDefault("")
            if (last.isEmpty() || !p.contains(name)) continue
            val before = o.optString("last")
            p.edit().putString(name, o.put("last", last).toString()).apply()
            if (before.isNotEmpty() && before != last) show(ctx, name, last)
        }
    }

    private fun show(ctx: Context, name: String, episode: String) {
        val manager = NotificationManagerCompat.from(ctx)
        if (!manager.areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= 26) ctx.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("ep", "Episódios novos", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, "ep").setSmallIcon(R.drawable.capy_icon).setContentTitle(name)
            .setContentText("Saiu episódio novo: $episode").setContentIntent(open).setAutoCancel(true).build()
        runCatching { manager.notify(name.hashCode(), n) }
    }
}

class CheckEpisodes(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Follow.check(applicationContext)
        return Result.success()
    }
}
