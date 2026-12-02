package com.ggshaown.opensourcestore

import org.json.JSONObject

data class Project(val source: String, val key: String, val title: String, val summary: String, val url: String) {
    val id get() = source + ":" + key
    fun json() = JSONObject().put("source", source).put("key", key).put("title", title).put("summary", summary).put("url", url)
    companion object {
        fun from(j: JSONObject) = Project(j.getString("source"), j.getString("key"), j.optString("title"), j.optString("summary"), j.getString("url"))
    }
}
data class Asset(val name: String, val url: String, val bytes: Long = 0)
data class Release(val tag: String, val notes: String, val url: String, val assets: List<Asset>)
data class Tracked(val project: Project, val packageId: String = "") {
    fun json() = JSONObject().put("project", project.json()).put("packageId", packageId)
    companion object { fun from(j: JSONObject) = Tracked(Project.from(j.getJSONObject("project")), j.optString("packageId")) }
}
data class Installed(val packageId: String, val label: String, val versionName: String, val versionCode: Long)
data class UpdateCandidate(val projectId: String, val installed: String, val remote: String)

/** Only comparable numeric release tags; never claim an update from arbitrary tags. */
object Versions {
    private val pattern = Regex("^[vV]?([0-9]+(?:\\.[0-9]+){0,5})$")
    private fun parts(s: String): List<Long>? { return pattern.matchEntire(s.trim())?.groupValues?.get(1)?.split(".")?.map { it.toLongOrNull() ?: return null } }
    fun compare(remote: String, installed: String): Int? {
        val a = parts(remote) ?: return null
        val b = parts(installed) ?: return null
        repeat(maxOf(a.size, b.size)) { i ->
            val c = a.getOrElse(i) { 0L }.compareTo(b.getOrElse(i) { 0L })
            if (c != 0) return c
        }
        return 0
    }
}
