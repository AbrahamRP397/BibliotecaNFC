package mx.edu.utez.bibliotecanfc.data

data class LoanSummary(
    val id: Long,
    val copyId: Long,
    val bookId: Long,
    val bookTitle: String,
    val author: String,
    val borrowerId: String,
    val borrowedAtMillis: Long?,
    val dueAtMillis: Long,
    val returnedAtMillis: Long?,
    val returnedBy: String? = null,
    val conditionStatus: String? = null,
    val observations: String? = null
) {
    val isActive: Boolean get() = returnedAtMillis == null
}
