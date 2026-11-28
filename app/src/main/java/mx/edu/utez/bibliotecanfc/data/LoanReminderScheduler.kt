package mx.edu.utez.bibliotecanfc.data

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import mx.edu.utez.bibliotecanfc.notifications.LoanReminderWorker
import java.util.concurrent.TimeUnit

/** Programa recordatorios locales. WorkManager los conserva al cerrar la app o reiniciar el teléfono. */
class LoanReminderScheduler(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val workManager = WorkManager.getInstance(appContext)

    fun syncActiveLoans(loans: List<LoanSummary>) {
        val activeLoans = loans.filter { it.isActive && it.id > 0 && it.dueAtMillis > 0 }
        val previousDueDates = preferences.getStringSet(KEY_TRACKED_LOANS, emptySet()).orEmpty()
            .mapNotNull { entry ->
                val parts = entry.split(":", limit = 2)
                if (parts.size == 2) parts[0].toLongOrNull()?.let { id -> id to parts[1].toLongOrNull() } else null
            }
            .mapNotNull { (id, dueAt) -> dueAt?.let { id to it } }
            .toMap()
        val currentDueDates = activeLoans.associate { it.id to it.dueAtMillis }

        (previousDueDates.keys - currentDueDates.keys).forEach(::cancelLoan)

        activeLoans.forEach { loan ->
            val previousDueAt = previousDueDates[loan.id]
            if (previousDueAt != null && previousDueAt != loan.dueAtMillis) cancelLoan(loan.id)
            if (previousDueAt != loan.dueAtMillis) scheduleLoan(loan)
        }
        val storedEntries = currentDueDates.map { (id, dueAt) -> "$id:$dueAt" }.toSet()
        preferences.edit().putStringSet(KEY_TRACKED_LOANS, storedEntries).apply()
    }

    fun cancelAll() {
        val tracked = preferences.getStringSet(KEY_TRACKED_LOANS, emptySet()).orEmpty().toSet()
        tracked.forEach { entry -> entry.substringBefore(":").toLongOrNull()?.let(::cancelLoan) }
        preferences.edit().remove(KEY_TRACKED_LOANS).apply()
    }

    private fun scheduleLoan(loan: LoanSummary) {
        val now = System.currentTimeMillis()
        val beforeAt = loan.dueAtMillis - TimeUnit.DAYS.toMillis(1)
        if (beforeAt > now) {
            enqueue(loan, LoanReminderWorker.KIND_BEFORE_DUE, beforeAt - now)
        } else {
            workManager.cancelUniqueWork(workName(loan.id, LoanReminderWorker.KIND_BEFORE_DUE))
        }

        enqueue(
            loan = loan,
            kind = LoanReminderWorker.KIND_OVERDUE,
            delayMillis = (loan.dueAtMillis - now).coerceAtLeast(0L)
        )
    }

    private fun enqueue(loan: LoanSummary, kind: String, delayMillis: Long) {
        val input = Data.Builder()
            .putLong(LoanReminderWorker.KEY_LOAN_ID, loan.id)
            .putLong(LoanReminderWorker.KEY_DUE_AT, loan.dueAtMillis)
            .putString(LoanReminderWorker.KEY_BOOK_TITLE, loan.bookTitle)
            .putString(LoanReminderWorker.KEY_KIND, kind)
            .build()
        val request = OneTimeWorkRequest.Builder(LoanReminderWorker::class.java)
            .setInputData(input)
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .addTag(LoanReminderWorker.TAG)
            .build()
        workManager.enqueueUniqueWork(
            workName(loan.id, kind),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    private fun cancelLoan(loanId: Long) {
        workManager.cancelUniqueWork(workName(loanId, LoanReminderWorker.KIND_BEFORE_DUE))
        workManager.cancelUniqueWork(workName(loanId, LoanReminderWorker.KIND_OVERDUE))
        val notifications = NotificationManagerCompat.from(appContext)
        notifications.cancel(LoanReminderWorker.notificationId(loanId, LoanReminderWorker.KIND_BEFORE_DUE))
        notifications.cancel(LoanReminderWorker.notificationId(loanId, LoanReminderWorker.KIND_OVERDUE))
    }

    private fun workName(loanId: Long, kind: String): String = "libronfc_loan_${loanId}_$kind"

    private companion object {
        const val PREFERENCES_NAME = "libronfc_reminder_tracking"
        const val KEY_TRACKED_LOANS = "tracked_loan_ids"
    }
}
