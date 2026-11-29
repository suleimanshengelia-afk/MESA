package com.shenselstudio.mesa.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class CallType { INCOMING, OUTGOING, MISSED }

data class CallRecord(
    val id: String,
    val contactName: String,
    val phoneNumber: String,
    val timestamp: Long,
    val type: CallType
)

data class FavoriteItem(
    val id: String,
    val name: String,
    val isCommunity: Boolean
)

object MesaStore {
    // ---- Данные ----
    var favorites by mutableStateOf<List<FavoriteItem>>(emptyList())
    var calls by mutableStateOf<List<CallRecord>>(emptyList())
    var unreadChats by mutableStateOf<Set<String>>(emptySet())

    /**
     * Частота общения с контактами.
     * Ключ — имя контакта, значение — количество взаимодействий.
     */
    var contactFrequency by mutableStateOf<Map<String, Int>>(emptyMap())

    /**
     * Заглушка: телефоны, зарегистрированные в MESA.
     */
    var registeredMesaPhones by mutableStateOf<Set<String>>(emptySet())

    // ---- Действия ----

    fun markAllRead() {
        unreadChats = emptySet()
    }

    fun isFavorite(id: String): Boolean = favorites.any { it.id == id }

    fun toggleFavorite(item: FavoriteItem) {
        favorites = if (isFavorite(item.id)) {
            favorites.filterNot { it.id == item.id }
        } else {
            favorites + item
        }
    }

    fun removeFavorite(id: String) {
        favorites = favorites.filterNot { it.id == id }
    }

    fun addCall(call: CallRecord) {
        calls = listOf(call) + calls
    }

    fun mostContactedContacts(): List<Pair<String, Int>> =
        contactFrequency.entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }

    fun isRegisteredInMesa(phoneNumber: String): Boolean =
        registeredMesaPhones.contains(phoneNumber)
}