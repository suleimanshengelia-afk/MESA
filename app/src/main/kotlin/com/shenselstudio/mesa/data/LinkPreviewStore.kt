package com.shenselstudio.mesa.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.shenselstudio.mesa.utils.UrlUtils
import org.json.JSONObject

data class LinkPreview(
    val url: String,
    val title: String,
    val description: String,
    val imageUrl: String?,
    val siteName: String?
)

object LinkPreviewStore {
    private const val PREFS = "mesa_link_previews"
    private const val KEY = "previews_json"

    private var appContext: Context? = null
    private val loading = mutableSetOf<String>()

    var previews by mutableStateOf<Map<String, LinkPreview>>(emptyMap())
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
        load()
    }

    private fun load() {
        val ctx = appContext ?: return
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return
        try {
            val root = JSONObject(raw)
            val map = mutableMapOf<String, LinkPreview>()
            root.keys().forEach { url ->
                val o = root.getJSONObject(url)
                map[url] = LinkPreview(
                    url = url,
                    title = o.optString("title"),
                    description = o.optString("description"),
                    imageUrl = o.optString("imageUrl").takeIf { it.isNotEmpty() },
                    siteName = o.optString("siteName").takeIf { it.isNotEmpty() }
                )
            }
            previews = map
        } catch (_: Exception) {}
    }

    private fun save() {
        val ctx = appContext ?: return
        try {
            val root = JSONObject()
            previews.forEach { (url, p) ->
                val o = JSONObject()
                o.put("title", p.title)
                o.put("description", p.description)
                o.put("imageUrl", p.imageUrl ?: "")
                o.put("siteName", p.siteName ?: "")
                root.put(url, o)
            }
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY, root.toString()).apply()
        } catch (_: Exception) {}
    }

    fun get(url: String): LinkPreview? = previews[UrlUtils.normalize(url)]

    fun isFetching(url: String): Boolean = UrlUtils.normalize(url) in loading

    suspend fun fetch(context: Context, url: String): LinkPreview? {
        val normalized = UrlUtils.normalize(url)
        previews[normalized]?.let { return it }
        if (normalized in loading) return null
        loading.add(normalized)
        try {
            val result = ApiClient.getLinkPreview(normalized)
            if (result.success && result.data != null) {
                val p = result.data.optJSONObject("preview") ?: return null
                val preview = LinkPreview(
                    url = normalized,
                    title = p.optString("title"),
                    description = p.optString("description"),
                    imageUrl = p.optString("image_url").takeIf { it.isNotEmpty() },
                    siteName = p.optString("site_name").takeIf { it.isNotEmpty() }
                )
                if (preview.title.isNotEmpty()) {
                    previews = previews + (normalized to preview)
                    save()
                    return preview
                }
            }
        } finally {
            loading.remove(normalized)
        }
        return null
    }

    fun clear(context: Context) {
        previews = emptyMap()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}