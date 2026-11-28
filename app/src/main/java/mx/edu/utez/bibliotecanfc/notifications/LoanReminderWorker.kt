package mx.edu.utez.bibliotecanfc.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import mx.edu.utez.bibliotecanfc.data.AppSettingsStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LoanReminderWorker(
    context: Context,
    parameters: WorkerParameters
) : Worker(context, parameters) {

    override fun doWork(): Result {
        if (!AppSettingsStore(applicationContext).areLoanNotificationsEnabled()) return Result.success()
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()
        if (!NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()) return Result.success()

        val kind = inputData.getString(KEY_KIND) ?: return Result.failure()
        val title = inputData.getString(KEY_BOOK_TITLE)?.takeIf { it.isNotBlank() } ?: "el libro"
        val dueAt = inputData.getLong(KEY_DUE_AT, 0L)
        val dueDate = if (dueAt > 0L) {
            SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(dueAt))
        } else {
            "la fecha indicada"
        }

        ensureNotificationChannel()
        val (notificationTitle, message) = if (kind == KIND_BEFORE_DUE) {
            "Tu préstamo vence pronto" to "Recuerda devolver «$title» a más tardar el $dueDate."
        } else {
            "Tienes un préstamo vencido" to "La fecha de devolución de «$title» fue el $dueDate."
        }
        val notificationId = notificationId(inputData.getLong(KEY_LOAN_ID, 0L), kind)
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(notificationTitle)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .build()

        return try {
            NotificationManagerCompat.from(applicationContext).notify(notificationId, notification)
            Result.success()
        } catch (_: SecurityException) {
            Result.success()
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Avisos de préstamos", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Recordatorios de fechas de devolución de libros."
                }
            )
        }
    }

    companion object {
        const val TAG = "libronfc_loan_reminders"
        const val KIND_BEFORE_DUE = "before_due"
        const val KIND_OVERDUE = "overdue"
        const val KEY_LOAN_ID = "loan_id"
        const val KEY_DUE_AT = "due_at_millis"
        const val KEY_BOOK_TITLE = "book_title"
        const val KEY_KIND = "reminder_kind"
        private const val CHANNEL_ID = "loan_due_reminders"

        fun notificationId(loanId: Long, kind: String): Int = loanId.hashCode() * 31 + kind.hashCode()
    }
}
