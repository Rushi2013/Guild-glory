package com.voltarc.guildglory

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voltarc.guildglory.engine.BotStat
import com.voltarc.guildglory.engine.UiState
import kotlin.math.roundToInt

private val Bg = Color(0xFFF6F6F8)
private val Card = Color(0xFFFFFFFF)
private val Ink = Color(0xFF0B0B0C)
private val Muted = Color(0xFF8B8B93)
private val Green = Color(0xFF19B36B)
private val SoftGreen = Color(0xFFBFEFD2)
private val TrackGreen = Color(0xFFE9F9EF)
private val Blue = Color(0xFF2E6BE6)
private val Purple = Color(0xFF8B5CF6)
private val SoftBlue = Color(0xFFDCE6F7)
private val Pink = Color(0xFFE86A6A)

class MainActivity : ComponentActivity() {
    private val vm: GloryViewModel by viewModels()
    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            MaterialTheme {
                val s by vm.state.collectAsStateWithLifecycle()
                val ctx = LocalContext.current
                LaunchedEffect(Unit) {
                    vm.events.collect { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show() }
                }
                GuildGloryScreen(
                    s = s,
                    onGuild = vm::setGuild,
                    onAuto = vm::setAuto,
                    onGenerate = { n ->
                        ctx.startService(Intent(ctx, GloryService::class.java))
                        vm.generate(n)
                    },
                    onStart = {
                        if (s.guildId.isBlank()) {
                            Toast.makeText(ctx, "Guild ID daalo pehle", Toast.LENGTH_SHORT).show()
                        } else {
                            ctx.startService(Intent(ctx, GloryService::class.java))
                            vm.start()
                        }
                    },
                    onStop = {
                        vm.stop()
                        ctx.stopService(Intent(ctx, GloryService::class.java))
                    },
                    onOverlay = {
                        if (!Settings.canDrawOverlays(ctx)) {
                            ctx.startActivity(
                                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${ctx.packageName}"))
                            )
                            Toast.makeText(ctx, "Overlay permission do, phir dubara dabao", Toast.LENGTH_LONG).show()
                        } else {
                            ctx.startService(Intent(ctx, FloatingOverlayService::class.java))
                            Toast.makeText(ctx, "Floating overlay ON", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun GuildGloryScreen(
    s: UiState, onGuild: (String) -> Unit, onAuto: (Boolean) -> Unit,
    onGenerate: (Int) -> Unit, onStart: () -> Unit, onStop: () -> Unit, onOverlay: () -> Unit
) {
    var showBotDialog by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().background(Bg)
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("PRO MAX  ·  DEVELOP BY SURESH", fontSize = 10.sp,
                letterSpacing = 1.1.sp, color = Muted, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            ReadyPill()
        }
        Spacer(Modifier.height(18.dp))
        Text("Guild Glory", fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
        Spacer(Modifier.height(4.dp))
        Text("Control your guild in one place.", fontSize = 14.sp, color = Muted)

        Spacer(Modifier.height(20.dp))
        EngineCard(s)

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Start", s.total, Blue, Modifier.weight(1f))
            StatCard("Complete", s.completed, Green, Modifier.weight(1f))
            StatCard("Groups", s.groups, Purple, Modifier.weight(1f))
        }

        Spacer(Modifier.height(22.dp))
        Text("Guild Setup", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(10.dp))
        SetupCard(s, onGuild, onAuto)

        Spacer(Modifier.height(16.dp))
        StartEngineButton(s, onStart)

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GenerateButton(onClick = { showBotDialog = true }, modifier = Modifier.weight(1f))
            StopButton(onStop, Modifier.weight(1f))
        }

        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onOverlay,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(20.dp)
        ) {
            Icon(Icons.Rounded.PictureInPictureAlt, null)
            Spacer(Modifier.width(8.dp))
            Text("Floating Overlay ON/OFF")
        }

        if (s.bots.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Text("Bot Profiles", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(10.dp))
            s.bots.forEach { b ->
                ProfileBanner(b)
                Spacer(Modifier.height(10.dp))
            }
        }
        Spacer(Modifier.height(28.dp))
    }

    // Bot count selection dialog (4 / 8 / 16)
    if (showBotDialog) {
        AlertDialog(
            onDismissRequest = { showBotDialog = false },
            title = { Text("Select Bots / Teams") },
            text = {
                Column {
                    listOf(
                        Triple("4 Bots", "1 Team", 4),
                        Triple("8 Bots", "2 Teams", 8),
                        Triple("16 Bots", "4 Teams", 16)
                    ).forEach { (label, sub, count) ->
                        TextButton(
                            onClick = {
                                showBotDialog = false
                                onGenerate(count)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Text(label, fontWeight = FontWeight.Bold)
                                Text(sub, fontSize = 11.sp, color = Muted)
                            }
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }
}

@Composable
private fun ReadyPill() {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Card)
            .border(1.dp, Color(0xFFEDEDF1), RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.CheckCircle, null, tint = Green, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("READY", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Green)
    }
}

@Composable
private fun EngineCard(s: UiState) {
    Card(shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = Card),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Green))
                Spacer(Modifier.width(6.dp))
                Text("ENGINE READY", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Green)
                Spacer(Modifier.weight(1f))
                Text("Server ${s.region}", fontSize = 12.sp, color = Muted)
            }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${s.online}/${s.total}", fontSize = 52.sp,
                        fontWeight = FontWeight.ExtraBold, color = Ink)
                    Text("accounts online", fontSize = 13.sp, color = Muted)
                }
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(96.dp)) {
                    CircularProgressIndicator(
                        progress = { s.progress }, modifier = Modifier.fillMaxSize(),
                        color = SoftGreen, strokeWidth = 10.dp, trackColor = TrackGreen
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${(s.progress * 100).roundToInt()}%",
                            fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink)
                        Text(s.progressLabel, fontSize = 11.sp, color = Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: Int, dot: Color, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Card),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(dot))
                Spacer(Modifier.width(5.dp))
                Text(label, fontSize = 11.sp, color = Muted, maxLines = 1)
            }
            Spacer(Modifier.height(10.dp))
            Text("$value", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Ink)
        }
    }
}

@Composable
private fun SetupCard(s: UiState, onGuild: (String) -> Unit, onAuto: (Boolean) -> Unit) {
    Card(shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Card),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFFE8F1FF)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Groups, null, tint = Blue, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text("Guild ID", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Ink)
                Spacer(Modifier.weight(1f))
                BasicTextField(
                    value = s.guildId, onValueChange = onGuild, singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontSize = 14.sp, color = Ink,
                        textAlign = TextAlign.End),
                    cursorBrush = SolidColor(Blue), modifier = Modifier.width(150.dp),
                    decorationBox = { inner ->
                        if (s.guildId.isEmpty()) Text("Enter guild ID", fontSize = 14.sp,
                            color = Muted, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                        inner()
                    }
                )
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Color(0xFFF0F0F4))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFFE6F8EE)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Dns, null, tint = Green, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text("Auto Join Guild", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Ink)
                Spacer(Modifier.weight(1f))
                Switch(checked = s.guildAuto, onCheckedChange = onAuto)
            }
        }
    }
}

@Composable
private fun StartEngineButton(s: UiState, onStart: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(SoftBlue)
            .clickable { onStart() }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(Color(0xFFCBD9F2)),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PlayArrow, null, tint = Color(0xFF4B5B75), modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Start Engine", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFF5C6B84))
            Text("${s.total} accounts · ${if (s.guildId.isBlank()) "guild not set" else "guild ready"}",
                fontSize = 11.sp, color = Color(0xFF7A889E))
        }
        Icon(Icons.Rounded.ArrowForward, null, tint = Color(0xFF4B5B75), modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun GenerateButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.clip(RoundedCornerShape(24.dp)).background(Card)
        .clickable { onClick() }.padding(horizontal = 12.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center) {
        Icon(Icons.Rounded.AutoAwesome, null, tint = Blue, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Generate Accounts", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Blue)
    }
}

@Composable
private fun StopButton(onStop: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.clip(RoundedCornerShape(24.dp)).background(Card)
        .clickable { onStop() }.padding(horizontal = 12.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(Pink))
        Spacer(Modifier.width(8.dp))
        Text("Stop", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Pink)
    }
}

@Composable
private fun ProfileBanner(b: BotStat) {
    Box(
        Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(18.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF171717), Color(0xFF3A2200), Color(0xFF7A4A00))))
    ) {
        Row(Modifier.fillMaxSize().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFFFD700)), contentAlignment = Alignment.Center) {
                Text("Lv.${b.level}", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(b.nickname, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Spacer(Modifier.width(6.dp))
                    Text(if (b.online) "🟢" else "🔴", fontSize = 12.sp)
                }
                Text("UID: ${b.uid}", color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp)
                Text("Guild: ${b.guildName}", color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("⚔ ${b.matches}", color = Color.White, fontSize = 13.sp)
                Text("🏆 ${b.glory}", color = Color(0xFFFFD700), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
}
