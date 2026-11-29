package com.shenselstudio.mesa.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

data class CommunityMember(
    val userId: Int,
    val role: String,
    val username: String,
    val phone: String,
    val avatarUrl: String?
)

data class Community(
    val id: Int,
    val kind: String,
    val title: String,
    val description: String,
    val avatarUrl: String?,
    val visibility: String,
    val writePermission: String,
    val verified: Boolean,
    val createdBy: Int,
    val myRole: String,
    val membersCount: Int,
    val lastText: String? = null,
    val lastTime: String? = null,
    val members: List<CommunityMember> = emptyList(),
    val membersVisible: Boolean = true,
    val writerIds: List<Int> = emptyList()
)

object CommunityStore {
    private const val PREFS = "mesa_community_cache_v1"
    private const val KEY_LIST = "list_json"
    private const val KEY_DETAILS = "details_json"
    private var appContext: Context? = null

    var communities by mutableStateOf<List<Community>>(emptyList())
        private set

    private var detailsCache by mutableStateOf<Map<Int, Community>>(emptyMap())

    fun init(context: Context) {
        appContext = context.applicationContext
        loadFromDisk()
    }

    private fun loadFromDisk() {
        val ctx = appContext ?: return
        try {
            val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val listRaw = prefs.getString(KEY_LIST, null)
            if (listRaw != null) {
                val arr = JSONArray(listRaw)
                val list = ArrayList<Community>(arr.length())
                for (i in 0 until arr.length()) list.add(fromJson(arr.getJSONObject(i), withMembers = false))
                communities = list
            }
            val detailsRaw = prefs.getString(KEY_DETAILS, null)
            if (detailsRaw != null) {
                val obj = JSONObject(detailsRaw)
                val map = mutableMapOf<Int, Community>()
                obj.keys().forEach { key ->
                    val id = key.toIntOrNull() ?: return@forEach
                    map[id] = fromJson(obj.getJSONObject(key), withMembers = true)
                }
                detailsCache = map
            }
        } catch (_: Exception) {}
    }

    private fun saveToDisk() {
        val ctx = appContext ?: return
        try {
            val arr = JSONArray()
            communities.forEach { arr.put(toJson(it, withMembers = false)) }
            val details = JSONObject()
            detailsCache.forEach { (id, c) -> details.put(id.toString(), toJson(c, withMembers = true)) }
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_LIST, arr.toString())
                .putString(KEY_DETAILS, details.toString())
                .apply()
        } catch (_: Exception) {}
    }

    fun updateList(list: List<Community>) {
        communities = list
        saveToDisk()
    }

    fun updateDetails(community: Community) {
        detailsCache = detailsCache + (community.id to community)
        // Обновляем также в списке, если есть
        val idx = communities.indexOfFirst { it.id == community.id }
        if (idx >= 0) {
            val updated = communities.toMutableList()
            updated[idx] = updated[idx].copy(
                title = community.title,
                description = community.description,
                avatarUrl = community.avatarUrl,
                verified = community.verified,
                myRole = community.myRole,
                membersCount = community.membersCount,
                visibility = community.visibility,
                writePermission = community.writePermission
            )
            communities = updated
        }
        saveToDisk()
    }

    fun getDetail(id: Int): Community? = detailsCache[id]

    fun clear() {
        communities = emptyList()
        detailsCache = emptyMap()
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.clear()?.apply()
    }

    private fun toJson(c: Community, withMembers: Boolean) = JSONObject().apply {
        put("id", c.id); put("kind", c.kind); put("title", c.title)
        put("description", c.description)
        put("avatarUrl", c.avatarUrl ?: JSONObject.NULL)
        put("visibility", c.visibility); put("writePermission", c.writePermission)
        put("verified", c.verified); put("createdBy", c.createdBy)
        put("myRole", c.myRole); put("membersCount", c.membersCount)
        put("lastText", c.lastText ?: JSONObject.NULL)
        put("lastTime", c.lastTime ?: JSONObject.NULL)
        put("membersVisible", c.membersVisible)
        put("writerIds", JSONArray().apply { c.writerIds.forEach { put(it) } })
        if (withMembers) {
            val marr = JSONArray()
            c.members.forEach { m ->
                marr.put(JSONObject().apply {
                    put("userId", m.userId); put("role", m.role)
                    put("username", m.username); put("phone", m.phone)
                    put("avatarUrl", m.avatarUrl ?: JSONObject.NULL)
                })
            }
            put("members", marr)
        }
    }

    private fun fromJson(o: JSONObject, withMembers: Boolean): Community {
        val members = mutableListOf<CommunityMember>()
        if (withMembers) {
            val marr = o.optJSONArray("members")
            if (marr != null) for (i in 0 until marr.length()) {
                val m = marr.getJSONObject(i)
                members.add(
                    CommunityMember(
                        userId = m.optInt("userId"),
                        role = m.optString("role"),
                        username = m.optString("username"),
                        phone = m.optString("phone"),
                        avatarUrl = m.optString("avatarUrl").takeIf { it.isNotEmpty() && it != "null" }
                    )
                )
            }
        }
        val writers = mutableListOf<Int>()
        o.optJSONArray("writerIds")?.let { for (i in 0 until it.length()) writers.add(it.getInt(i)) }
        return Community(
            id = o.optInt("id"),
            kind = o.optString("kind", "group"),
            title = o.optString("title"),
            description = o.optString("description"),
            avatarUrl = o.optString("avatarUrl").takeIf { it.isNotEmpty() && it != "null" },
            visibility = o.optString("visibility", "open"),
            writePermission = o.optString("writePermission", "all"),
            verified = o.optBoolean("verified"),
            createdBy = o.optInt("createdBy"),
            myRole = o.optString("myRole", "member"),
            membersCount = o.optInt("membersCount"),
            lastText = o.optString("lastText").takeIf { it.isNotEmpty() && it != "null" },
            lastTime = o.optString("lastTime").takeIf { it.isNotEmpty() && it != "null" },
            members = members,
            membersVisible = o.optBoolean("membersVisible", true),
            writerIds = writers
        )
    }
}