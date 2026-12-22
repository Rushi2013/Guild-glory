package com.voltarc.guildglory.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SavedBot(
    val uid: String, val password: String, val guildId: String,
    var nickname: String = "", var level: Int = 1,
    var totalGlory: Int = 0, var matches: Int = 0,
    var lastMatchTime: Long = 0L, var isActive: Boolean = false
)

class BotStore(context: Context) {
    private val file = File(context.filesDir, "bots.json")
    private val prefs = context.getSharedPreferences("gg", Context.MODE_PRIVATE)

    @Synchronized
    fun load(): MutableList<SavedBot> {
        val list = mutableListOf<SavedBot>()
        try {
            if (file.exists()) {
                val arr = JSONArray(file.readText())
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list += SavedBot(
                        uid = o.getString("uid"),
                        password = o.getString("password"),
                        guildId = o.optString("guildId"),
                        nickname = o.optString("nickname"),
                        level = o.optInt("level", 1),
                        totalGlory = o.optInt("totalGlory", 0),
                        matches = o.optInt("matches", 0),
                        lastMatchTime = o.optLong("lastMatchTime", 0),
                        isActive = o.optBoolean("isActive", false)
                    )
                }
            }
        } catch (_: Exception) {}
        return list
    }

    @Synchronized
    fun save(list: List<SavedBot>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("uid", it.uid).put("password", it.password)
                    .put("guildId", it.guildId).put("nickname", it.nickname)
                    .put("level", it.level).put("totalGlory", it.totalGlory)
                    .put("matches", it.matches).put("lastMatchTime", it.lastMatchTime)
                    .put("isActive", it.isActive)
            )
        }
        file.writeText(arr.toString())
    }

    @Synchronized
    fun addOrUpdate(bot: SavedBot) {
        val list = load()
        val idx = list.indexOfFirst { it.uid == bot.uid }
        if (idx >= 0) list[idx] = bot else list += bot
        save(list)
    }

    fun saveGuild(id: String) = prefs.edit().putString("guild", id).apply()
    fun lastGuild(): String = prefs.getString("guild", "") ?: ""

    fun saveAuto(auto: Boolean) = prefs.edit().putBoolean("auto", auto).apply()
    fun lastAuto(): Boolean = prefs.getBoolean("auto", true)
}
