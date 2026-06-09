package com.cursor.agents

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class ProjectStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getAll(): List<Project> {
        val json = prefs.getString(KEY_PROJECTS, "[]") ?: "[]"
        val array = JSONArray(json)
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                add(
                    Project(
                        id = obj.getString("id"),
                        title = obj.getString("title"),
                        url = obj.getString("url"),
                        lastVisited = obj.getLong("lastVisited")
                    )
                )
            }
        }.sortedByDescending { it.lastVisited }
    }

    fun save(project: Project) {
        val projects = getAll().filter { it.id != project.id }.toMutableList()
        projects.add(0, project)
        val trimmed = projects.take(MAX_PROJECTS)
        val array = JSONArray()
        trimmed.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_PROJECTS, array.toString()).apply()
    }

    private fun Project.toJson(): JSONObject {
        return JSONObject().apply {
            put("id", id)
            put("title", title)
            put("url", url)
            put("lastVisited", lastVisited)
        }
    }

    companion object {
        private const val PREFS_NAME = "cursor_agents_projects"
        private const val KEY_PROJECTS = "projects"
        private const val MAX_PROJECTS = 50
    }
}
