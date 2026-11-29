package com.shenselstudio.mesa.data

data class VerificationDocument(
    val id: Int,
    val fileName: String,
    val fileUrl: String,
    val fileSize: Long,
    val mimeType: String
)

data class VerificationRequest(
    val id: Int,
    val chatId: Int,
    val userId: Int,
    val contact: String,
    val message: String,
    /** "pending" | "approved" | "rejected" */
    val status: String,
    val adminComment: String?,
    val createdAt: String,
    val documents: List<VerificationDocument> = emptyList()
) {
    fun statusLabel(): String = when (status) {
        "pending" -> "На рассмотрении"
        "approved" -> "Одобрено"
        "rejected" -> "Отклонено"
        else -> "Неизвестно"
    }
}