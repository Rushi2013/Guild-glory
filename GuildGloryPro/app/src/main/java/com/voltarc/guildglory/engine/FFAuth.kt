package com.voltarc.guildglory.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

    // Create a brand-new guest account via JSON OAuth (this is what fixes 0 accounts)
    suspend fun createGuest(): GuestCred? = withContext(Dispatchers.IO) {
        val uid = (1000000000L..9999999999L).random().toString()
        val password = UUID.randomUUID().toString().replace("-", "").take(12)

        val json = oauthToken(uid, password) ?: return@withContext null
        val realUid = json.optString("uid").ifEmpty { uid }
        val realPass = json.optString("password").ifEmpty { password }
        if (realUid.isNotEmpty() && realPass.isNotEmpty()) GuestCred(realUid, realPass) else null
    }

    private fun oauthToken(uid: String, password: String): JSONObject? {
        val payload = JSONObject().apply {
            put("client_id", GloryConfig.CLIENT_ID)
            put("client_secret", GloryConfig.CLIENT_SECRET)
            put("client_type", 2)
            put("password", password)
            put("response_type", "token")
            put("uid", uid.toLongOrNull() ?: 0L)
        }.toString().toRequestBody("application/json; charset=utf-8".toMediaType())

        val urls = listOf(GloryConfig.OAUTH_URL, GloryConfig.OAUTH_FALLBACK_URL)
        for (url in urls) {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "GarenaMSDK/4.0.19P10(I2404 ;Android 15;en;US;)")
                .header("Accept", "application/json")
                .header("Content-Type", "application/json; charset=utf-8")
                .post(payload)
                .build()
            try {
                client.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) return@use
                    val root = JSONObject(r.body?.string().orEmpty())
                    val data = root.optJSONObject("data") ?: root
                    if (data.has("error")) return@use
                    val token = data.optString("access_token")
                    if (token.isNotEmpty() && token != "0") {
                        // keep original uid/password for later
                        data.put("uid", uid)
                        data.put("password", password)
                        return data
                    }
                }
            } catch (_: Exception) {}
        }
        return null
    }

    suspend fun createSession(uid: String, password: String): AuthSession? = withContext(Dispatchers.IO) {
        val json = oauthToken(uid, password) ?: return@withContext null
        val token = json.optString("access_token")
        val openId = json.optString("open_id")
        if (token.isEmpty() || openId.isEmpty()) return@withContext null
        val auth = GuestAuth(token, openId)
        val lr = majorLogin(GloryConfig.LOGIN_HOST_IND, auth) ?: return@withContext null
        val ld = getLoginData(lr.baseUrl, auth, lr) ?: return@withContext null
        AuthSession(auth, lr, ld)
    }

    // MajorLogin using protobuf LoginReq fields
    private fun majorLogin(baseUrl: String, auth: GuestAuth): LoginResult? {
        val loginReq = mapOf(
            1 to auth.openId,
            2 to "4",
            3 to auth.accessToken,
            4 to "4"
        )
        val plain = FFProto.encode(loginReq)
        val encrypted = FFCrypto.encryptWithKeyIv(plain, GloryConfig.MAIN_KEY, GloryConfig.MAIN_IV)
        val body = encrypted.toRequestBody("application/octet-stream".toMediaType())

        val req = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/MajorLogin")
            .header("User-Agent", "Dalvik/2.1.0 (Linux; U; Android 15; I2404 Build/AP3A.240905.015.A2_V000L1)")
            .header("X-GA", "v1 1")
            .header("X-Unity-Version", "2018.4.11f1")
            .header("ReleaseVersion", GloryConfig.RELEASE_VERSION)
            .post(body)
            .build()

        return try {
            client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return null
                val bytes = r.body?.bytes() ?: return null
                val m = FFProto.decode(bytes, rawFields = setOf(22, 23))
                val accountId = (m[1] as? Long) ?: return null
                val token = (m[8] as? String) ?: (m[3] as? String) ?: return null
                val lockRegion = (m[5] as? String).orEmpty().ifEmpty { "IND" }
                val serverUrl = (m[10] as? String)?.ifEmpty { baseUrl } ?: baseUrl
                val loginTime = (m[21] as? Long)?.toInt() ?: 0
                val key = (m[22] as? ByteArray) ?: GloryConfig.MAIN_KEY
                val iv = (m[23] as? ByteArray) ?: GloryConfig.MAIN_IV
                LoginResult(accountId, lockRegion, token, serverUrl, loginTime, key, iv)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun getLoginData(baseUrl: String, auth: GuestAuth, lr: LoginResult): LoginData? {
        val body = FFCrypto.encryptWithKeyIv(
            FFProto.encode(mapOf(1 to auth.openId, 2 to "4", 3 to auth.accessToken)),
            lr.key, lr.iv
        ).toRequestBody("application/octet-stream".toMediaType())

        val req = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/GetLoginData")
            .header("Authorization", "Bearer ${lr.loginToken}")
            .header("User-Agent", "Dalvik/2.1.0 (Linux; U; Android 12; SM-G998B Build/SP1A.210812.016)")
            .header("X-GA", "v1 1")
            .header("ReleaseVersion", GloryConfig.RELEASE_VERSION)
            .post(body)
            .build()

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
        } catch (_: Exception) {
            null
        }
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
