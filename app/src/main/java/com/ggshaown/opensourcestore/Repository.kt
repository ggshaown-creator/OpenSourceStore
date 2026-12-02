package com.ggshaown.opensourcestore

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ProjectApi {
    private fun encode(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun json(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 12_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "OpenSourceStore/1.0")
            val status = connection.responseCode
            if (status == 403 || status == 429) error("软件源请求受限，请稍后再试（HTTP " + status + "）")
            if (status == 404) error("项目或正式版本不存在（HTTP 404）")
            if (status !in 200..299) error("软件源返回 HTTP " + status)
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally { connection.disconnect() }
    }
    private fun github(j: JSONObject) = Project("GitHub", j.getString("full_name"), j.getString("name"), j.optString("description", "").let { if (it == "null") "" else it }, j.getString("html_url"))
    private fun gitlab(j: JSONObject) = Project("GitLab", j.getString("path_with_namespace"), j.getString("name"), j.optString("description", "").let { if (it == "null") "" else it }, j.getString("web_url"))
    private fun list(a: JSONArray, f: (JSONObject) -> Project) = (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let(f) }
    suspend fun search(source: String, query: String): List<Project> = withContext(Dispatchers.IO) {
        require(query.isNotBlank()) { "请输入关键词" }
        when (source) {
            "GitHub" -> list(JSONObject(json("https://api.github.com/search/repositories?q=" + encode(query) + "&sort=stars&per_page=30")).getJSONArray("items"), ::github)
            "GitLab" -> list(JSONArray(json("https://gitlab.com/api/v4/projects?search=" + encode(query) + "&simple=true&visibility=public&order_by=star_count&sort=desc&per_page=30")), ::gitlab)
            else -> error("该来源暂未提供站内搜索")
        }
    }
    suspend fun importUrl(raw: String): Project = withContext(Dispatchers.IO) {
        val u = URI(raw.trim())
        require(u.scheme == "https" && u.userInfo == null) { "请输入 HTTPS 仓库地址" }
        val parts = u.path.trim('/').split('/').filter { it.isNotBlank() }
        require(parts.size >= 2 && parts.all { it.matches(Regex("[A-Za-z0-9_.-]+")) }) { "请输入仓库主页地址" }
        when (u.host?.lowercase()) {
            "github.com" -> github(JSONObject(json("https://api.github.com/repos/" + parts.take(2).joinToString("/").removeSuffix(".git"))))
            "gitlab.com" -> gitlab(JSONObject(json("https://gitlab.com/api/v4/projects/" + encode(parts.takeWhile { it != "-" }.joinToString("/").removeSuffix(".git")))))
            else -> error("暂支持 github.com 与 gitlab.com 仓库")
        }
    }
    suspend fun latest(p: Project): Release = withContext(Dispatchers.IO) {
        when (p.source) {
            "GitHub" -> {
                require(p.key.matches(Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")))
                val j = JSONObject(json("https://api.github.com/repos/" + p.key + "/releases/latest"))
                val arr = j.optJSONArray("assets") ?: JSONArray()
                val assets = (0 until arr.length()).mapNotNull { i ->
                    val a = arr.getJSONObject(i)
                    val name = a.optString("name")
                    val url = a.optString("browser_download_url")
                    if (name.endsWith(".apk", true) && url.startsWith("https://")) Asset(name, url, a.optLong("size")) else null
                }
                Release(j.getString("tag_name"), j.optString("body"), j.getString("html_url"), assets)
            }
            "GitLab" -> {
                val arr = JSONArray(json("https://gitlab.com/api/v4/projects/" + encode(p.key) + "/releases?per_page=10"))
                val j = (0 until arr.length()).map { arr.getJSONObject(it) }.firstOrNull { !it.optBoolean("upcoming_release") } ?: error("暂无已发布版本")
                val links = j.optJSONObject("assets")?.optJSONArray("links") ?: JSONArray()
                val assets = (0 until links.length()).mapNotNull { i ->
                    val a = links.getJSONObject(i)
                    val name = a.optString("name")
                    val url = a.optString("direct_asset_url").ifBlank { a.optString("url") }
                    if (name.endsWith(".apk", true) && url.startsWith("https://")) Asset(name, url) else null
                }
                Release(j.getString("tag_name"), j.optString("description"), j.optJSONObject("_links")?.optString("self").orEmpty().ifBlank { p.url + "/-/releases" }, assets)
            }
            else -> error("暂不支持版本查询")
        }
    }
}
class LocalStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("store_v1", Context.MODE_PRIVATE)
    fun tracked(): List<Tracked> = runCatching {
        val arr = JSONArray(prefs.getString("tracked", "[]"))
        (0 until arr.length()).map { Tracked.from(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList())
    fun save(items: List<Tracked>) {
        prefs.edit().putString("tracked", JSONArray(items.map { it.json() }).toString()).apply()
    }
    fun customSources(): List<String> = runCatching {
        val a = JSONArray(prefs.getString("sources", "[]")); (0 until a.length()).map { a.getString(it) }
    }.getOrDefault(emptyList())
    fun saveSources(values: List<String>) { prefs.edit().putString("sources", JSONArray(values).toString()).apply() }
    fun theme() = prefs.getString("theme", "系统") ?: "系统"
    fun setTheme(value: String) { prefs.edit().putString("theme", value).apply() }
    fun daily() = prefs.getBoolean("daily", false)
    fun setDaily(value: Boolean) { prefs.edit().putBoolean("daily", value).apply() }
    fun lastNotified(id: String) = prefs.getString("notified:" + id, "")
    fun markNotified(id: String, tag: String) { prefs.edit().putString("notified:" + id, tag).apply() }
}
