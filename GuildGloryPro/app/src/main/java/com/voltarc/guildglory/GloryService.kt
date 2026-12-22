package com.voltarc.guildglory

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.voltarc.guildglory.engine.GloryEngine
import com.voltarc.guildglory.engine.GloryEngineHolder
import com.voltarc.guildglory.engine.UiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class GloryService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var engine: GloryEngine
    private var collecting = false

    override fun onCreate() {
        super.onCreate()
        engine = GloryEngineHolder.get(this)
        val ch = NotificationChannel("gg", "Guild Glory", NotificationManager.IMPORTANCE_LOW)
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, notification(engine.state.value))
        if (!collecting) {
            collecting = true
            scope.launch {
                engine.state.collect { s ->
                    (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                        .notify(1, notification(s))
                }
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        startService(Intent(applicationContext, GloryService::class.java))
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(s: UiState): Notification =
        NotificationCompat.Builder(this, "gg")
            .setContentTitle("Guild Glory Pro")
            .setContentText("🟢 ${s.online}/${s.total} online | 🏆 ${s.totalGlory} glory | ⚔️ ${s.completed} matches | ⏱ ${s.elapsedMinutes}m")
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setOngoing(true)
            .build()
}
