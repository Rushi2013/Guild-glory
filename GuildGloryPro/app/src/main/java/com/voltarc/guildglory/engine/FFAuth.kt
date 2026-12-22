package com.voltarc.guildglory.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

data class GuestCred(val uid: String, val password: String)
data class GuestAuth(val accessToken: String, val openId: String)
data class LoginResult(
    val accountId: Long, val server: String, val loginToken: String,
    val baseUrl: String, val loginTime: Int, val key: ByteArray, val iv: ByteArray
)
data class ServerAddress(val ip: String, val port: Int)
data class LoginData(
    val nickname: String, val clientVersion: String, val lockRegion: String,
    val guildId: String?, val guildCode: String?,
    val chat: ServerAddress, val online: ServerAddress, val regionMap: Map<String, Int>
)
data class AuthSession(
    val auth: GuestAuth, val loginResult: LoginResult, val loginData: LoginData
)

object FFAuth {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun createGuest(): GuestCred? = withContext(Dispatchers.IO) {
        guestToken("", "").let { j ->
            val uid = j?.optString("uid").orEmpty().ifEmpty { j?.optString("open_id").orEmpty() }
            val pass = j?.optString("password").orEmpty()
            if (uid.isNotEmpty() && pass.isNotEmpty()) return@withContext GuestCred(uid, pass)
        }
        val randUid = (1000000000L..9999999999L).random().toString()
        val randPass = UUID.randomUUID().toString().replace("-", "").take(12)
        guestToken(randUid, randPass)?.let { j ->
            val uid = j.optString("uid").ifEmpty { randUid }
            val pass = j.optString("password").ifEmpty { randPass }
            GuestCred(uid, pass)
        }
    }

    private fun guestToken(uid: String, password: String): JSONObject? {
        val form = FormBody.Builder()
            .add("uid", uid).add("password", password)
            .add("response_type", "token").add("client_type", "2")
            .add("client_id", "100067").add("client_secret", GloryConfig.CLIENT_SECRET)
            .build()
        val urls = listOf(
            "https://auth.garena.com/oauth/guest/token/grant",
            "https://100067.connect.garena.com/oauth/guest/token/grant"
        )
        for (url in urls) {
            val req = Request.Builder().url(url)
                .header("User-Agent", "Mozilla/5.0 (Android 9; Mobile; rv:91.0) Gecko/91.0 Firefox/91.0")
                .post(form).build()
            try {
                client.newCall(req).execute().use { r ->
                    if (r.isSuccessful) {
                        val j = JSONObject(r.body?.string().orEmpty())
                        if (j.optString("access_token").isNotEmpty()) return j
                    }
                }
            } catch (_: Exception) {}
        }
        return null
    }

    suspend fun createSession(uid: String, password: String): AuthSession? = withContext(Dispatchers.IO) {
        val j = guestToken(uid, password) ?: return@withContext null
        val token = j.optString("access_token")
        val openId = j.optString("open_id")
        if (token.isEmpty() || openId.isEmpty()) return@withContext null
        val auth = GuestAuth(token, openId)
        val base = GloryConfig.LOGIN_HOST_IND
        val lr = majorLogin(base, auth) ?: return@withContext null
        val ld = getLoginData(lr.baseUrl, auth, lr) ?: return@withContext null
        AuthSession(auth, lr, ld)
    }

    private fun deviceFields(auth: GuestAuth, accessToken: String): MutableMap<Int, Any?> =
        mutableMapOf(
            3 to "2026-12-22 10:00:00", 4 to "free fire", 5 to 1,
            7 to GloryConfig.CLIENT_VERSION,
            8 to "Android OS 12 / API-31 (SP1A.210812.016/V13.0.8.0.SJHCNXM)",
            9 to "Handheld", 11 to "WIFI", 12 to 1666, 13 to 750, 14 to "440",
            15 to "ARM64 FP ASIMD AES | 2600 | 8", 16 to 5479,
            17 to "Mali-G57 MC5", 18 to "OpenGL ES 3.2",
            19 to "Google|" + UUID.randomUUID(), 20 to "127.0.0.1",
            21 to "en", 22 to auth.openId, 23 to "4", 24 to "Handheld",
            25 to "SM-G998B", 29 to accessToken, 30 to 1, 42 to "WIFI",
            57 to "7428b253defc164018c604a1ebbfebdf",
            60 to 48520, 61 to 28119, 62 to 4498, 64 to 28263, 65 to 48520,
            66 to 28263, 73 to 2, 76 to 1, 78 to 3, 79 to 2, 81 to "64",
            83 to "2019120270", 86 to "OpenGLES2", 87 to 255, 88 to 4,
            90 to "Dia Chi", 91 to "22", 92 to 4275, 93 to "android",
            95 to 111207, 96 to "{\"cur_rate\":null,\"support_etc2\":false}",
            97 to 1, 98 to 1, 99 to "4", 100 to "4"
        )

    private fun majorLogin(baseUrl: String, auth: GuestAuth): LoginResult? {
        val body = FFCrypto.encrypt(FFProto.encode(deviceFields(auth, auth.accessToken)))
            .toRequestBody("application/x-www-form-urlencoded".toMediaType())
        val req = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/MajorLogin")
            .header("User-Agent", "UnityPlayer/2022.3.47f1(UnityWebRequest/1.0,libcurl/8.5.0- DEV)")
            .header("X-GA", "v1 1")
            .header("X-Unity-Version", "2022.3.47f1")
            .header("ReleaseVersion", GloryConfig.RELEASE_VERSION)
            .post(body).build()
        return try {
            client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return null
                val m = FFProto.decode(r.body?.bytes() ?: return null, rawFields = setOf(22, 23))
                val accountId = (m[1] as? Long) ?: return null
                val server = (m[3] as? String).orEmpty()
                val token = (m[8] as? String) ?: return null
                val base = (m[10] as? String)?.ifEmpty { baseUrl } ?: baseUrl
                val loginTime = (m[21] as? Long)?.toInt() ?: 0
                val key = (m[22] as? ByteArray) ?: FFCrypto.KEY
                val iv = (m[23] as? ByteArray) ?: FFCrypto.IV
                LoginResult(accountId, server, token, base, loginTime, key, iv)
            }
        } catch (_: Exception) { null }
    }

    private fun getLoginData(baseUrl: String, auth: GuestAuth, lr: LoginResult): LoginData? {
        val body = FFCrypto.encryptWithKeyIv(
            FFProto.encode(deviceFields(auth, auth.accessToken)), lr.key, lr.iv
        ).toRequestBody("application/x-www-form-urlencoded".toMediaType())
        val req = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/GetLoginData")
            .header("Authorization", "Bearer ${lr.loginToken}")
            .header("User-Agent", "UnityPlayer/2022.3.47f1(UnityWebRequest/1.0,libcurl/8.5.0- DEV)")
            .header("X-GA", "v1 1")
            .header("ReleaseVersion", GloryConfig.RELEASE_VERSION)
            .post(body).build()
        return try {
            client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return null
                val m = FFProto.decode(r.body?.bytes() ?: return null)
                val chat = parseAddr(m[32] as? String ?: "")
                val online = parseAddr(m[14] as? String ?: "")
                val regionMap = (m[19] as? List<*>)?.mapNotNull { e ->
                    val mm = e as? Map<*, *> ?: return@mapNotNull null
                    val code = (mm[1] as? Long)?.toInt() ?: return@mapNotNull null
                    val reg = (mm[2] as? String) ?: return@mapNotNull null
                    reg.uppercase() to code
                }?.toMap() ?: emptyMap()
                LoginData(
                    nickname = (m[4] as? String) ?: "Bot",
                    clientVersion = GloryConfig.CLIENT_VERSION,
                    lockRegion = lr.server.ifEmpty { "IND" },
                    guildId = (m[20] as? Long)?.toString(),
                    guildCode = (m[55] as? String),
                    chat = chat, online = online, regionMap = regionMap
                )
            }
        } catch (_: Exception) { null }
    }

    private fun parseAddr(s: String): ServerAddress {
        val i = s.lastIndexOf(':')
        return if (i > 0) ServerAddress(s.substring(0, i), s.substring(i + 1).toIntOrNull() ?: 0)
        else ServerAddress(s, 0)
    }

    fun buildAuthPacket(s: AuthSession): ByteArray {
        val lr = s.loginResult
        val ld = s.loginData
        val eid = lr.accountId.toString(16)
        val encrypts = FFCrypto.encryptWithKeyIv(lr.loginToken.toByteArray(), lr.key, lr.iv).toHex()
        val lengths = (encrypts.length / 2).toString(16)
        val header = "0".repeat(maxOf(0, 16 - eid.length))
        val esid = ld.regionMap[ld.lockRegion.uppercase()] ?: 0
        val raw = String.format("%02d%02X", 1, esid) +
            header + eid + lr.loginTime.toString(16).uppercase() +
            "00000" + lengths + encrypts
        return raw.hexToBytes()
    }
}
