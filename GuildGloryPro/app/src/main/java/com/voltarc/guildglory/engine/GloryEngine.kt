package com.voltarc.guildglory.engine

import android.content.Context
import com.voltarc.guildglory.data.BotStore
import com.voltarc.guildglory.data.SavedBot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

data class BotStat(
    val uid: String, val nickname: String, val level: Int,
    val guildName: String, val matches: Int, val glory: Int, val online: Boolean
)

data class UiState(
    val region: String = "IND",
    val guildId: String = "",
    val guildAuto: Boolean = true,
    val total: Int = 0,
    val online: Int = 0,
    val completed: Int = 0,
    val groups: Int = 0,
    val totalGlory: Int = 0,
    val elapsedMinutes: Int = 0,
    val running: Boolean = false,
    val status: String = "idle",
    val bots: List<BotStat> = emptyList()
) {
    val progress: Float get() = if (total > 0) online.toFloat() / total else 0f
    val progressLabel: String get() = if (running) "live" else "idle"
}

class GloryEngine(context: Context) {
    private val store = BotStore(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val events = _events.asSharedFlow()

    private val sessions = mutableListOf<BotSession>()
    private val gates = ConcurrentHashMap<Int, AtomicBoolean>()
    private var pollJob: Job? = null
    private var tickJob: Job? = null
    private var lastGlory = 0
    private var startTime = 0L

    init {
        val g = store.lastGuild()
        val auto = store.lastAuto()
        val bots = store.load().filter { it.guildId == g }
        _state.update {
            it.copy(
                guildId = g, guildAuto = auto, total = bots.size,
                bots = bots.map { b -> toStat(b, false) }
            )
        }
    }

    fun setGuild(id: String) {
        store.saveGuild(id)
        val bots = store.load().filter { it.guildId == id }
        _state.update {
            it.copy(guildId = id, total = bots.size, bots = bots.map { b -> toStat(b, false) })
        }
    }

    fun setGuildAuto(auto: Boolean) {
        store.saveAuto(auto)
        _state.update { it.copy(guildAuto = auto) }
    }

    fun generateAccounts(count: Int) {
        val guild = _state.value.guildId
        if (guild.isBlank()) { emit("Guild ID daalo pehle"); return }
        scope.launch {
            _state.update { it.copy(status = "generating") }
            var made = 0
            repeat(count) { i ->
                try {
                    val cred = FFAuth.createGuest() ?: return@repeat
                    val sess = FFAuth.createSession(cred.uid, cred.password) ?: return@repeat
                    val nick = makeBotName(store.load().size + i)
                    runCatching {
                        GuildApi.changeNickname(cred.uid, sess.loginResult.loginToken, nick)
                    }
                    val bot = SavedBot(
                        uid = cred.uid, password = cred.password, guildId = guild,
                        nickname = nick, level = 1
                    )
                    store.addOrUpdate(bot)
                    made++
                    emit("Bot ready: $nick (${cred.uid})")
                } catch (e: Exception) {
                    emit("Generate fail: ${e.message}")
                }
                delay(1500)
                val bots = store.load().filter { it.guildId == guild }
                _state.update { it.copy(total = bots.size, bots = bots.map { b -> toStat(b, false) }) }
            }
            _state.update { it.copy(status = "idle") }
            emit("$made accounts ban gaye")
        }
    }

    fun startEngine() {
        val guild = _state.value.guildId
        val bots = store.load().filter { it.guildId == guild }
        if (bots.isEmpty()) { emit("Pehle accounts generate karo"); return }
        if (_state.value.running) return
        sessions.forEach { it.stop() }
        sessions.clear()
        gates.clear()

        startTime = System.currentTimeMillis()
        _state.update {
            it.copy(
                running = true, total = bots.size, status = "starting",
                completed = 0, groups = (bots.size + 3) / 4
            )
        }

        bots.forEachIndexed { idx, b ->
            val teamIdx = idx / 4
            val teamCode = 100000 + teamIdx * 1000 + 123
            val gate = gates.getOrPut(teamIdx) { AtomicBoolean(false) }
            val sess = BotSession(b, scope, teamCode, idx % 4 == 0, gate) { s, ev ->
                onBotEvent(s, ev)
            }
            sessions += sess
            sess.start()
        }

        pollJob?.cancel()
        pollJob = scope.launch { pollGlory(guild) }
        tickJob?.cancel()
        tickJob = scope.launch { tickElapsed() }
    }

    fun stopEngine() {
        sessions.forEach { it.stop() }
        sessions.clear()
        pollJob?.cancel()
        tickJob?.cancel()
        _state.update {
            it.copy(running = false, online = 0, status = "idle")
        }
        emit("Engine stopped — bots saved")
    }

    private fun onBotEvent(s: BotSession, event: String) {
        val online = sessions.count { it.online }
        val completed = sessions.sumOf { it.completed }
        val groups = if (sessions.isNotEmpty()) (sessions.size + 3) / 4 else 0
        val bots = sessions.map { toStat(it.bot, it.online) }

        if (event.startsWith("glory:")) {
            val newGlory = event.removePrefix("glory:").toIntOrNull() ?: 0
            _state.update { it.copy(totalGlory = maxOf(newGlory, it.totalGlory)) }
        }
        if (event == "cycle") {
            s.bot.matches = s.completed
            s.bot.lastMatchTime = System.currentTimeMillis()
            store.addOrUpdate(s.bot)
        }

        _state.update {
            it.copy(online = online, completed = completed, groups = groups,
                status = "running", bots = bots)
        }
        if (event == "online") emit("Bot online: ${s.bot.nickname}")
        if (event == "cycle") emit("Match cycle done: ${s.bot.nickname}")
    }

    private suspend fun pollGlory(guild: String) {
        while (true) {
            try {
                val g = GuildApi.guildGlory(guild)
                if (g > 0) {
                    val delta = g - lastGlory
                    if (delta > 0) distributeGlory(delta)
                    lastGlory = g
                    _state.update { it.copy(totalGlory = maxOf(g, it.totalGlory)) }
                }
            } catch (_: Exception) {}
            delay(30_000)
        }
    }

    private fun distributeGlory(delta: Int) {
        val onlineSessions = sessions.filter { it.online }
        if (onlineSessions.isEmpty()) return
        val share = delta / onlineSessions.size
        if (share <= 0) return
        onlineSessions.forEach { s ->
            s.bot.totalGlory += share
            s.bot.matches = s.completed
            s.bot.lastMatchTime = System.currentTimeMillis()
            store.addOrUpdate(s.bot)
        }
        _state.update { it.copy(bots = sessions.map { s -> toStat(s.bot, s.online) }) }
    }

    private suspend fun tickElapsed() {
        while (true) {
            val mins = ((System.currentTimeMillis() - startTime) / 60_000).toInt()
            _state.update { it.copy(elapsedMinutes = mins) }
            delay(60_000)
        }
    }

    private fun toStat(b: SavedBot, online: Boolean) = BotStat(
        b.uid, b.nickname.ifEmpty { "ＲＵＳＨＩ${b.uid.takeLast(3)}" },
        b.level, b.guildId.ifEmpty { "—" }, b.matches, b.totalGlory, online
    )

    private fun makeBotName(index: Int): String {
        val sup = mapOf(
            '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
            '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹'
        )
        val num = (100 + index).toString()
        return "ＲＵＳＨＩ" + num.map { sup[it] ?: it }.joinToString("")
    }

    private fun emit(msg: String) { scope.launch { _events.emit(msg) } }
}

object GloryEngineHolder {
    @Volatile private var inst: GloryEngine? = null
    fun get(context: Context): GloryEngine =
        inst ?: synchronized(this) {
            inst ?: GloryEngine(context.applicationContext).also { inst = it }
        }
}
