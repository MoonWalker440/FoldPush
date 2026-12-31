package com.krish.pushhub

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.krish.pushhub.data.CiOutcome
import com.krish.pushhub.data.GitHubApi
import com.krish.pushhub.data.Notification
import com.krish.pushhub.data.SettingsStore
import com.krish.pushhub.data.TokenStore
import com.krish.pushhub.data.isOlderThan
import com.krish.pushhub.data.parseCiTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Background polling for notifications and the home-screen widget. */
object Notifier {
    const val CHANNEL = "foldpush_activity"
    private const val WORK = "foldpush-poll"

    /** Starts or stops the 15-minute check, depending on whether notifications or a widget need it. */
    fun schedule(context: Context) {
        val settings = SettingsStore(context).load()
        val manager = AppWidgetManager.getInstance(context)
        val widgets = manager.getAppWidgetIds(ComponentName(context, FoldPushWidget::class.java)).isNotEmpty()
        val work = WorkManager.getInstance(context)
        if (settings.bgNotifications || widgets) {
            val request = PeriodicWorkRequestBuilder<PollWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
        } else {
            work.cancelUniqueWork(WORK)
        }
    }

    fun pollNow(context: Context) {
        WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<PollWorker>().build())
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL, "Builds and activity", NotificationManager.IMPORTANCE_DEFAULT)
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** The round picture shown on a build notification: green tick, red cross or grey dash. */
    fun statusBitmap(outcome: CiOutcome): Bitmap {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when (outcome) {
                CiOutcome.SUCCESS -> Color.parseColor("#2DA44E")
                CiOutcome.FAILED -> Color.parseColor("#CF222E")
                else -> Color.parseColor("#6E7781")
            }
        }
        c.drawCircle(size / 2f, size / 2f, size / 2f, fill)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            strokeWidth = 12f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            style = Paint.Style.STROKE
        }
        val path = android.graphics.Path()
        when (outcome) {
            CiOutcome.SUCCESS -> {
                path.moveTo(36f, 66f); path.lineTo(56f, 86f); path.lineTo(94f, 44f)
            }
            CiOutcome.FAILED -> {
                path.moveTo(44f, 44f); path.lineTo(84f, 84f)
                path.moveTo(84f, 44f); path.lineTo(44f, 84f)
            }
            else -> {
                path.moveTo(40f, 64f); path.lineTo(88f, 64f)
            }
        }
        c.drawPath(path, stroke)
        return bmp
    }
}

/** Checks GitHub every 15 minutes: refreshes the widget and, if enabled, posts new notifications. */
class PollWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val ctx = applicationContext
        val settings = SettingsStore(ctx).load()
        val account = TokenStore(ctx).active ?: return@withContext Result.success()
        val api = GitHubApi().also { it.token = account.token }
        try {
            val unread = api.listNotifications(false).filter { !it.isOlderThan(settings.ignoreOlderDays) }
            val latestCi = runCatching {
                api.listNotifications(true).firstOrNull { it.type == "CheckSuite" }
            }.getOrNull()
            WidgetData.save(ctx, unread.size, latestCi)
            FoldPushWidget.refresh(ctx)
            if (settings.bgNotifications) notifyNew(ctx, api, unread)
            Result.success()
        } catch (e: Exception) {
            // Bad token or no network: try again at the next scheduled run.
            Result.success()
        }
    }

    private fun notifyNew(ctx: Context, api: GitHubApi, unread: List<Notification>) {
        val prefs = ctx.getSharedPreferences("foldpush_poll", Context.MODE_PRIVATE)
        val last = prefs.getString("last", "").orEmpty()
        val newest = unread.maxOfOrNull { it.updatedAt }.orEmpty()
        // First run only records where we are, so enabling this doesn't dump every old notification at once.
        val fresh = if (last.isEmpty()) emptyList() else unread.filter { it.updatedAt > last }.sortedBy { it.updatedAt }
        if (newest > last) prefs.edit().putString("last", newest).apply()
        if (fresh.isEmpty() || !Notifier.canPost(ctx)) return
        Notifier.ensureChannel(ctx)
        val manager = NotificationManagerCompat.from(ctx)
        for (n in fresh.takeLast(6)) {
            val built = build(ctx, api, n)
            try {
                manager.notify(n.id.hashCode(), built)
            } catch (e: SecurityException) {
                return
            }
        }
    }

    private fun build(ctx: Context, api: GitHubApi, n: Notification): android.app.Notification {
        var title = n.title
        var text = n.repo
        var body = n.repo
        var icon: Bitmap? = null
        var url = "https://github.com/${n.repo}"
        var rerunId: Long? = null

        if (n.type == "CheckSuite") {
            val ci = parseCiTitle(n.title)
            icon = Notifier.statusBitmap(ci.outcome)
            val project = n.repo.substringAfter('/')
            title = when (ci.outcome) {
                CiOutcome.SUCCESS -> "Build succeeded · $project"
                CiOutcome.FAILED -> "Build failed · $project"
                CiOutcome.CANCELLED -> "Build cancelled · $project"
                CiOutcome.OTHER -> n.title
            }
            val suite = n.subjectUrl.substringAfterLast('/').toLongOrNull()
            val run = suite?.let { runCatching { api.findRunByCheckSuite(n.repo, it) }.getOrNull() }
            val file = run?.path?.substringAfterLast('/').orEmpty()
            val branch = ci.branch.ifEmpty { run?.branch.orEmpty() }
            text = listOf(file.ifEmpty { ci.workflow }, branch).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { n.repo }
            body = text
            if (run != null) {
                url = "https://github.com/${n.repo}/actions/runs/${run.id}"
                if (ci.outcome == CiOutcome.FAILED) {
                    rerunId = run.id
                    val jobs = runCatching { api.listJobs(n.repo, run.id) }.getOrNull().orEmpty()
                    val job = jobs.firstOrNull { it.conclusion == "failure" }
                    val step = job?.steps?.firstOrNull { it.conclusion == "failure" }
                    if (job != null) {
                        body = "$text\nFailed in job \"${job.name}\"" + (step?.let { " at step \"${it.name}\"" } ?: "")
                    }
                }
            } else {
                url = "https://github.com/${n.repo}/actions"
            }
        } else {
            val number = n.number
            if (number != null) {
                url = "https://github.com/${n.repo}/${if (n.type == "PullRequest") "pull" else "issues"}/$number"
                text = "${n.repo} #$number"
            }
            body = text
        }

        val open = Intent(ctx, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .setData(Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            ctx, n.id.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(ctx, Notifier.CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setLargeIcon(icon)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setGroup("foldpush")
        if (rerunId != null) {
            val rerun = Intent(ctx, RerunReceiver::class.java)
                .putExtra("repo", n.repo).putExtra("runId", rerunId).putExtra("notifId", n.id.hashCode())
            val rerunPending = PendingIntent.getBroadcast(
                ctx, n.id.hashCode() xor 0x5f3759df, rerun, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.addAction(0, "Re-run failed jobs", rerunPending)
        }
        return builder.build()
    }
}

/** Handles the "Re-run failed jobs" button on a failed-build notification. */
class RerunReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val repo = intent.getStringExtra("repo") ?: return
        val runId = intent.getLongExtra("runId", 0L)
        if (runId == 0L || !repo.matches(Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+"))) return
        val notifId = intent.getIntExtra("notifId", 0)
        val account = TokenStore(context).active ?: return
        val pending = goAsync()
        Thread {
            try {
                val api = GitHubApi().also { it.token = account.token }
                api.rerunRun(repo, runId, true)
                NotificationManagerCompat.from(context).cancel(notifId)
            } catch (e: Exception) {
                // Leave the notification so the user can retry from the app.
            } finally {
                pending.finish()
            }
        }.start()
    }
}

/** What the widget shows, written by the poller. */
object WidgetData {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("foldpush_widget", Context.MODE_PRIVATE)

    fun save(ctx: Context, unread: Int, latestCi: Notification?) {
        val info = latestCi?.let { parseCiTitle(it.title) }
        val line = when {
            latestCi == null || info == null -> "No recent builds"
            else -> {
                val state = when (info.outcome) {
                    CiOutcome.SUCCESS -> "✓ Build passed"
                    CiOutcome.FAILED -> "✗ Build failed"
                    CiOutcome.CANCELLED -> "– Build cancelled"
                    CiOutcome.OTHER -> "Build update"
                }
                state + " · " + latestCi.repo.substringAfter('/')
            }
        }
        val ok = when (info?.outcome) {
            CiOutcome.SUCCESS -> 1
            CiOutcome.FAILED -> 2
            else -> 0
        }
        prefs(ctx).edit().putInt("unread", unread).putString("build", line).putInt("ok", ok).apply()
    }

    fun unread(ctx: Context): Int = prefs(ctx).getInt("unread", -1)
    fun build(ctx: Context): String = prefs(ctx).getString("build", "Open FoldPush to sync").orEmpty()
    fun ok(ctx: Context): Int = prefs(ctx).getInt("ok", 0)
}

/** Home-screen widget: unread count and the state of your latest build. */
class FoldPushWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, views(context)) }
    }

    override fun onEnabled(context: Context) {
        Notifier.schedule(context)
        Notifier.pollNow(context)
    }

    override fun onDisabled(context: Context) {
        Notifier.schedule(context)
    }

    companion object {
        fun views(context: Context): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.widget_foldpush)
            val unread = WidgetData.unread(context)
            v.setTextViewText(R.id.w_unread, if (unread < 0) "–" else if (unread == 0) "All caught up" else "$unread unread")
            v.setTextViewText(R.id.w_build, WidgetData.build(context))
            v.setTextColor(
                R.id.w_build,
                when (WidgetData.ok(context)) {
                    1 -> Color.parseColor("#3FB950")
                    2 -> Color.parseColor("#FF7B72")
                    else -> Color.parseColor("#9DA7B3")
                },
            )
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            v.setOnClickPendingIntent(R.id.w_root, open)
            return v
        }

        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, FoldPushWidget::class.java))
            ids.forEach { manager.updateAppWidget(it, views(context)) }
        }
    }
}
