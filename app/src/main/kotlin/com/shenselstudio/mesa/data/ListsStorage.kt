package com.shenselstudio.mesa.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class UserList(
    val id: String,
    val name: String,
    val itemIds: List<String> = emptyList(),
    val isPreset: Boolean = false,
    val isActive: Boolean = true
)

object ListsStorage {
    private const val PREFS = "mesa_lists"
    private const val KEY_LISTS = "lists_json"

    var lists by mutableStateOf<List<UserList>>(emptyList())
        private set

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_LISTS, null)
        if (raw.isNullOrEmpty()) {
            lists = defaultLists()
            save(context)
            return
        }
        try {
            val arr = JSONArray(raw)
            val result = mutableListOf<UserList>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val itemsArr = obj.optJSONArray("items") ?: JSONArray()
                val items = mutableListOf<String>()
                for (j in 0 until itemsArr.length()) {
                    items.add(itemsArr.getString(j))
                }
                result.add(
                    UserList(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        itemIds = items,
                        isPreset = obj.optBoolean("isPreset", false),
                        isActive = obj.optBoolean("isActive", true)
                    )
                )
            }
            lists = result
        } catch (_: Exception) {
            lists = defaultLists()
            save(context)
        }
    }

    private fun defaultLists(): List<UserList> = listOf(
        UserList(id = "preset_unread", name = "Непрочитанное", isPreset = true),
        UserList(id = "preset_fav", name = "Избранное", isPreset = true),
        UserList(id = "preset_groups", name = "Группы", isPreset = true)
    )

    private fun save(context: Context) {
        val arr = JSONArray()
        lists.forEach { list ->
            val obj = JSONObject()
            obj.put("id", list.id)
            obj.put("name", list.name)
            obj.put("isPreset", list.isPreset)
            obj.put("isActive", list.isActive)
            val itemsArr = JSONArray()
            list.itemIds.forEach { itemsArr.put(it) }
            obj.put("items", itemsArr)
            arr.put(obj)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LISTS, arr.toString())
            .apply()
    }

    fun addCustomList(context: Context, name: String): UserList {
        val newList = UserList(
            id = UUID.randomUUID().toString(),
            name = name.trim()
        )
        lists = lists + newList
        save(context)
        return newList
    }

    fun deleteLists(context: Context, ids: Set<String>) {
        val updated = mutableListOf<UserList>()
        for (list in lists) {
            if (list.id in ids) {
                if (list.isPreset) {
                    updated.add(list.copy(isActive = false))
                }
            } else {
                updated.add(list)
            }
        }
        lists = updated
        save(context)
    }

    fun restorePreset(context: Context, id: String) {
        val updated = mutableListOf<UserList>()
        for (list in lists) {
            if (list.id == id) {
                updated.add(list.copy(isActive = true))
            } else {
                updated.add(list)
            }
        }
        lists = updated
        save(context)
    }

    fun getList(id: String): UserList? = lists.firstOrNull { it.id == id }

    fun activeLists(): List<UserList> = lists.filter { it.isActive }

    fun disabledPresets(): List<UserList> = lists.filter { it.isPreset && !it.isActive }

    // ===== Новые методы для добавления/удаления чатов в список =====

    fun addItemToList(context: Context, listId: String, itemId: String) {
        val updated = mutableListOf<UserList>()
        for (list in lists) {
            if (list.id == listId && !list.itemIds.contains(itemId)) {
                updated.add(list.copy(itemIds = list.itemIds + itemId))
            } else {
                updated.add(list)
            }
        }
        lists = updated
        save(context)
    }

    fun removeItemFromList(context: Context, listId: String, itemId: String) {
        val updated = mutableListOf<UserList>()
        for (list in lists) {
            if (list.id == listId) {
                updated.add(list.copy(itemIds = list.itemIds - itemId))
            } else {
                updated.add(list)
            }
        }
        lists = updated
        save(context)
    }
}