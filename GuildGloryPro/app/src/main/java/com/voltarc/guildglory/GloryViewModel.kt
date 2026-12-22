package com.voltarc.guildglory

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.voltarc.guildglory.engine.GloryEngine
import com.voltarc.guildglory.engine.GloryEngineHolder
import com.voltarc.guildglory.engine.UiState
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

class GloryViewModel(app: Application) : AndroidViewModel(app) {
    private val engine: GloryEngine = GloryEngineHolder.get(app)
    val state: StateFlow<UiState> = engine.state
    val events: SharedFlow<String> = engine.events

    fun setGuild(id: String) = engine.setGuild(id)
    fun setAuto(auto: Boolean) = engine.setGuildAuto(auto)
    fun generate(count: Int) = engine.generateAccounts(count)
    fun start() = engine.startEngine()
    fun stop() = engine.stopEngine()
}
