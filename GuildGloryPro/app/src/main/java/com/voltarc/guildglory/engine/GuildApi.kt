package com.voltarc.guildglory.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object GuildApi {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun guildGlory(clanId: String): Int = withContext(Dispatchers.IO) {
        val urls = listOf(
            "https://freefireinfo-api.vercel.app/guild?guild_id=$clanId",
            "https://ff-api.vercel.app/guild?uid=$clanId",
            "https://api.freefireinfo.xyz/guild?guild_id=$clanId"
        )
        for (u in urls) {
            try {
                client.newCall(Request.Builder().url(u).get().build()).execute().use { r ->
                    if (r.isSuccessful) {
                        val s = r.body?.string().orEmpty()
                        Regex("(?i)\"glory\"\\s*:\\s*(\\d+)").find(s)
                            ?.groupValues?.get(1)?.toIntOrNull()?.let { return@withContext it }
                    }
                }
            } catch (_: Exception) {}
        }
        0
    }

    suspend fun changeNickname(uid: String, jwt: String, nickname: String): Boolean =
        withContext(Dispatchers.IO) {
            val urls = listOf(
                "https://freefireinfo-api.vercel.app/change-name?uid=$uid&name=$nickname&jwt=$jwt",
                "https://ff-api.vercel.app/update-name?uid=$uid&nickname=$nickname&jwt=$jwt"
            )
            for (u in urls) {
                try {
                    client.newCall(Request.Builder().url(u).get().build()).execute().use { r ->
                        if (r.isSuccessful) return@withContext true
                    }
                } catch (_: Exception) {}
            }
            false
        }
}
