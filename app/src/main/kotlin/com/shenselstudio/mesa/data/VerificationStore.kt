package com.shenselstudio.mesa.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue

/**
 * Кэш последних запросов верификации по chatId.
 * Обновляется экраном VerificationRequestScreen.
 */
object VerificationStore {
    private val _requests = mutableStateMapOf<Int, VerificationRequest?>()

    fun get(chatId: Int): VerificationRequest? = _requests[chatId]

    fun update(chatId: Int, request: VerificationRequest?) {
        _requests[chatId] = request
    }

    fun clear() {
        _requests.clear()
    }
}