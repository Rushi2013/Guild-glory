package com.voltarc.guildglory.engine

import com.voltarc.guildglory.data.SavedBot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

class BotSession(
    val bot: SavedBot,
    private val scope: CoroutineScope,
    private val teamCode: Int,
    private val leader: Boolean,
    private val teamGate: AtomicBoolean,
    private val onEvent: (BotSession, String) -> Unit
) {
    @Volatile var online: Boolean = false
    @Volatile var completed: Int = 0

    private var running = true
    private var chatSocket: Socket? = null
    private var onlineSocket: Socket? = null
    private var gen: PacketGen? = null
    private var authPacket: ByteArray? = null
    private var chatAddr: ServerAddress? = null
    private var onlineAddr: ServerAddress? = null
    private var guildCode: String? = null

    fun start() { scope.launch { mainLoop() } }

    fun stop() {
        running = false
        closeQuietly(chatSocket)
        closeQuietly(onlineSocket)
        online = false
    }

    private suspend fun mainLoop() {
        while (running) {
            try {
                val session = FFAuth.createSession(bot.uid, bot.password) ?: error("auth failed")
                val lr = session.loginResult
                val ld = session.loginData
                val regionCode = ld.regionMap[ld.lockRegion.uppercase()] ?: 0
                gen = PacketGen(
                    lr.accountId, regionCode, ld.lockRegion,
                    ld.clientVersion, ld.nickname, lr.key, lr.iv
                )
                authPacket = FFAuth.buildAuthPacket(session)
                chatAddr = ld.chat
                onlineAddr = ld.online
                guildCode = ld.guildCode

                connectChat()
                connectOnline()
                online = true
                onEvent(this, "online")

                scope.launch { activityLoop() }

                while (running) {
                    delay(4000)
                    if (chatSocket == null || onlineSocket == null) {
                        online = false
                        break
                    }
                }
            } catch (e: Exception) {
                online = false
                onEvent(this, "err:${e.message}")
                delay(6000)
            }
            closeQuietly(chatSocket)
            closeQuietly(onlineSocket)
            online = false
        }
    }

    private fun connectChat() {
        val addr = chatAddr ?: error("no chat addr")
        val s = Socket()
        s.tcpNoDelay = true
        s.connect(InetSocketAddress(addr.ip, addr.port), 15000)
        val out = s.getOutputStream()
        out.write(authPacket)
        val g = gen!!

        // Guild join packet (IND)
        if (bot.guildId.isNotBlank()) {
            val gid = bot.guildId.toLongOrNull()
            if (gid != null) out.write(g.joinChannel(gid, guildCode, 1))
        }
        // Lobby channel
        out.write(g.joinChannel(null, null, 5))
        out.flush()
        chatSocket = s
        scope.launch { readLoop(s, "chat") }
    }

    private fun connectOnline() {
        val addr = onlineAddr ?: error("no online addr")
        val s = Socket()
        s.tcpNoDelay = true
        s.connect(InetSocketAddress(addr.ip, addr.port), 15000)
        s.getOutputStream().write(authPacket)
        s.getOutputStream().flush()
        onlineSocket = s
        scope.launch { readLoop(s, "online") }
    }

    private fun readLoop(s: Socket, tag: String) {
        try {
            val buf = ByteArray(4096)
            while (running) {
                val n = s.getInputStream().read(buf)
                if (n < 0) break
                val data = buf.copyOf(n)
                if (tag == "online" && data.size > 5 &&
                    data[0].toInt() == 0x05 && data[1].toInt() == 0x00
                ) {
                    handle0500(data)
                }
            }
        } catch (_: Exception) {
        } finally {
            if (tag == "chat") chatSocket = null else onlineSocket = null
            online = false
            closeQuietly(s)
        }
    }

    private fun handle0500(data: ByteArray) {
        try {
            val parsed = FFProto.decode(data.copyOfRange(5, data.size))
            val f4 = (parsed[4] as? Long)?.toInt()
            val glory = (parsed[6] as? Long)?.toInt()
            if (glory != null && glory > 0) onEvent(this, "glory:$glory")
            if (f4 in listOf(3, 6, 8, 44, 56)) onEvent(this, "invite")
        } catch (_: Exception) {}
    }

    private suspend fun activityLoop() {
        while (running && online) {
            delay(300_000) // 5 min cycle
            val g = gen ?: continue
            val s = chatSocket ?: continue
            try {
                val out = s.getOutputStream()
                if (leader) {
                    out.write(g.openSquad(teamCode)); out.flush()
                    delay(1200)
                    teamGate.set(true)
                } else {
                    var wait = 0
                    while (!teamGate.get() && running && wait < 60_000) {
                        delay(500); wait += 500
                    }
                }
                out.write(g.joinSquad(teamCode.toString())); out.flush()
                delay(1200)
                out.write(g.joinChannel(null, null, 5)); out.flush()
                completed++
                onEvent(this, "cycle")
                teamGate.set(false)
            } catch (_: Exception) {}
        }
    }

    private fun closeQuietly(s: Socket?) {
        try { s?.close() } catch (_: Exception) {}
    }
}
