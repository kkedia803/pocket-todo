package io.github.kkedia803.pockettodo.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.kkedia803.pockettodo.R
import io.github.kkedia803.pockettodo.data.Priority
import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskLists
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.data.TaskStatus
import io.github.kkedia803.pockettodo.ui.MainActivity
import io.github.kkedia803.pockettodo.ui.TaskEditorActivity
import kotlinx.coroutines.launch
import java.time.LocalDate

object Notifier {
    const val CHANNEL_REMINDERS = "reminders"
    const val CHANNEL_DAILY = "daily"

    private const val ID_MORNING = 1
    private const val ID_EVENING = 2
    fun taskNotificationId(taskId: Long): Int = 1000 + (taskId % 1_000_000).toInt()

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, "Task reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "When a task is due soon or still not done at its due time"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_DAILY, "Daily plan & check-in", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Morning plan and evening check-in"
            }
        )
    }

    fun canPost(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun post(context: Context, event: ReminderEvent, tasks: List<Task>) {
        if (!canPost(context)) return
        createChannels(context)
        val notification = when (event.kind) {
            EventKind.MORNING -> morning(context, tasks)
            EventKind.EVENING -> evening(context, tasks)
            else -> {
                val task = tasks.firstOrNull { it.id == event.taskId } ?: return
                if (task.status != TaskStatus.ACTIVE) return
                taskReminder(context, task, event.kind)
            }
        } ?: return
        val id = when (event.kind) {
            EventKind.MORNING -> ID_MORNING
            EventKind.EVENING -> ID_EVENING
            else -> taskNotificationId(event.taskId!!)
        }
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the call.
        }
    }

    private fun taskReminder(context: Context, task: Task, kind: EventKind): android.app.Notification {
        val use24 = DateFormat.is24HourFormat(context)
        val now = System.currentTimeMillis()
        val due = task.dueAtMillis()
        val timeText = task.dueMinutes?.let { TaskLists.timeLabel(it, use24) }
        val overdue = due != null && due <= now + 60_000L
        val header: String
        val body: String
        if (overdue) {
            header = "Still not done"
            body = "Was due at $timeText"
        } else {
            val mins = due?.let { ((it - now) / 60_000L).toInt() } ?: 0
            header = if (kind == EventKind.SNOOZE) "Reminder" else "Due soon"
            body = if (timeText != null) "Due at $timeText · ${TaskLists.inLabel(mins)}" else "Snoozed reminder"
        }
        val priorityText = when (task.priority) {
            Priority.HIGH -> " · High priority"
            Priority.MEDIUM -> " · Medium priority"
            else -> ""
        }
        val snoozeMinutes = if (overdue) 60 else 15
        val nid = taskNotificationId(task.id)

        return NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_todo)
            .setColor(ContextCompat.getColor(context, R.color.brand))
            .setSubText(header)
            .setContentTitle(task.title)
            .setContentText(body + priorityText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                (body + priorityText) + if (task.notes.isNotBlank()) "\n" + task.notes else ""
            ))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setWhen(due ?: now)
            .setShowWhen(true)
            .setAutoCancel(true)
            .setContentIntent(openTask(context, task.id))
            .addAction(0, "Mark done", action(context, NotificationActionReceiver.ACTION_DONE, task.id, nid))
            .addAction(0, if (overdue) "Snooze 1 h" else "Snooze 15 min",
                action(context, NotificationActionReceiver.ACTION_SNOOZE, task.id, nid, snoozeMinutes))
            .addAction(0, "Tomorrow", action(context, NotificationActionReceiver.ACTION_TOMORROW, task.id, nid))
            .build()
    }

    private fun morning(context: Context, tasks: List<Task>): android.app.Notification? {
        val today = LocalDate.now()
        val open = TaskLists.openToday(tasks, today)
        if (open.isEmpty()) return null
        val carried = open.count { it.rolloverCount > 0 }
        val title = "${open.size} task" + (if (open.size == 1) "" else "s") + " today" +
            if (carried > 0) " · $carried carried over" else ""
        val use24 = DateFormat.is24HourFormat(context)
        val firstTimed = open.filter { it.dueMinutes != null }.minByOrNull { it.dueMinutes!! }
        val text = if (firstTimed != null) "First due: ${firstTimed.title} at ${TaskLists.timeLabel(firstTimed.dueMinutes!!, use24)}"
        else "Top: ${open.first().title}"
        val list = open.take(6).joinToString("\n") { "• " + it.title }
        return NotificationCompat.Builder(context, CHANNEL_DAILY)
            .setSmallIcon(R.drawable.ic_stat_todo)
            .setColor(ContextCompat.getColor(context, R.color.brand))
            .setSubText("Morning plan")
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$text\n\n$list"))
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .addAction(0, "Plan my day", openApp(context))
            .build()
    }

    private fun evening(context: Context, tasks: List<Task>): android.app.Notification? {
        val open = TaskLists.openToday(tasks, LocalDate.now())
        if (open.isEmpty()) return null
        val title = "${open.size} task" + (if (open.size == 1) "" else "s") + " still open"
        val text = "Finish them, or they roll over to tomorrow at midnight."
        return NotificationCompat.Builder(context, CHANNEL_DAILY)
            .setSmallIcon(R.drawable.ic_stat_todo)
            .setColor(ContextCompat.getColor(context, R.color.brand))
            .setSubText("Evening check-in")
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text + "\n\n" + open.take(6).joinToString("\n") { "• " + it.title }))
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .addAction(0, "Review", openApp(context))
            .addAction(0, "Move all to tomorrow", action(context, NotificationActionReceiver.ACTION_MOVE_ALL, -1, ID_EVENING))
            .build()
    }

    private fun openTask(context: Context, taskId: Long): PendingIntent = PendingIntent.getActivity(
        context, taskNotificationId(taskId),
        Intent(context, TaskEditorActivity::class.java)
            .setData(Uri.parse("pockettodo://task/$taskId"))
            .putExtra(TaskEditorActivity.EXTRA_TASK_ID, taskId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(context: Context, action: String, taskId: Long, notificationId: Int, minutes: Int = 0): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            // Unique per task + action.
            notificationId * 8 + action.hashCode().and(7),
            Intent(context, NotificationActionReceiver::class.java)
                .setAction(action)
                .setData(Uri.parse("pockettodo://notif/$action/$taskId"))
                .putExtra(NotificationActionReceiver.EXTRA_TASK_ID, taskId)
                .putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
                .putExtra(NotificationActionReceiver.EXTRA_MINUTES, minutes),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}

/** Buttons on notifications: Mark done, Snooze, Tomorrow, Move all to tomorrow. */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1)
        val nid = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)
        val minutes = intent.getIntExtra(EXTRA_MINUTES, 15)
        NotificationManagerCompat.from(context).cancel(nid)
        val pending = goAsync()
        ReminderScheduler.scope.launch {
            try {
                val repo = TaskRepository.get(context)
                when (intent.action) {
                    ACTION_DONE -> repo.markDone(taskId)
                    ACTION_SNOOZE -> repo.snooze(taskId, minutes)
                    ACTION_TOMORROW -> repo.deferToTomorrow(taskId)
                    ACTION_MOVE_ALL -> repo.moveAllOpenToTomorrow()
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_DONE = "io.github.kkedia803.pockettodo.notif.DONE"
        const val ACTION_SNOOZE = "io.github.kkedia803.pockettodo.notif.SNOOZE"
        const val ACTION_TOMORROW = "io.github.kkedia803.pockettodo.notif.TOMORROW"
        const val ACTION_MOVE_ALL = "io.github.kkedia803.pockettodo.notif.MOVE_ALL"
        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val EXTRA_MINUTES = "minutes"
    }
}
