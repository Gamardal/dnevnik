package ru.dnevnikplus.app.data

import android.content.Context
import org.json.JSONObject
import ru.dnevnikplus.app.model.AuthSession
import ru.dnevnikplus.app.model.RegionSystemId

object SessionStorage {
    private const val PREFS = "dnevnik_session_prefs"
    private const val KEY = "session_json"

    fun save(context: Context, session: AuthSession) {
        val obj = JSONObject().apply {
            put("systemId", session.systemId.name)
            put("regionName", session.regionName)
            put("serverUrl", session.serverUrl ?: "")
            put("accessToken", session.accessToken ?: "")
            put("cookies", session.cookies ?: "")
            put("studentName", session.studentName)
            put("schoolName", session.schoolName)
            put("className", session.className)
            put("isDemo", session.isDemo)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, obj.toString())
            .apply()
    }

    fun load(context: Context): AuthSession? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            AuthSession(
                systemId = RegionSystemId.valueOf(obj.getString("systemId")),
                regionName = obj.getString("regionName"),
                serverUrl = obj.optString("serverUrl").takeIf { it.isNotBlank() },
                accessToken = obj.optString("accessToken").takeIf { it.isNotBlank() },
                cookies = obj.optString("cookies").takeIf { it.isNotBlank() },
                studentName = obj.getString("studentName"),
                schoolName = obj.getString("schoolName"),
                className = obj.getString("className"),
                isDemo = obj.optBoolean("isDemo", false),
            )
        }.getOrNull()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY)
            .apply()
    }
}
