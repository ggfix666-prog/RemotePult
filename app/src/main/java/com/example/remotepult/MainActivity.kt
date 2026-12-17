package com.example.remotepult

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

val DarkBg = Color(0xFF0F0F0F)
val CardBg = Color(0xFF1E1E1E)
val AccentOrange = Color(0xFFFF6D00)
val TextGray = Color(0xFFAAAAAA)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = DarkBg) {
                    MainScreen()
                }
            }
        }
    }
}

data class ControlButton(val emoji: String, val title: String, val path: String)
data class Track(val id: Long, val title: String, val artist: String, val durationMs: Long)

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("pult_prefs", Context.MODE_PRIVATE) }

    var agentUrl by remember { mutableStateOf(prefs.getString("agent_url", "") ?: "") }
    var showSettings by remember { mutableStateOf(agentUrl.isEmpty()) }
    var tab by remember { mutableStateOf("control") } // control | music
    var statusText by remember { mutableStateOf("Готов к работе") }

    // Состояние плеера
    var tracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var currentIndex by remember { mutableStateOf(-1) }
    var currentTitle by remember { mutableStateOf("") }
    var isPlaying by remember { mutableStateOf(false) }
    var volume by remember { mutableStateOf(50) }
    var loadingMusic by remember { mutableStateOf(false) }

    fun callAgent(path: String, onJson: (JSONObject?) -> Unit) {
        if (agentUrl.isEmpty()) {
            statusText = "Сначала введи адрес Агента в настройках ⚙️"
            showSettings = true
            return
        }
        val base = if (agentUrl.startsWith("http")) agentUrl else "http://$agentUrl"
        val cleanBase = base.trimEnd('/')
        httpGetJson("$cleanBase$path", onJson)
    }

    fun refreshTracks() {
        loadingMusic = true
        callAgent("/tracks") { json ->
            loadingMusic = false
            if (json != null && json.optBoolean("ok")) {
                val arr = json.optJSONArray("tracks")
                val list = mutableListOf<Track>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        list.add(
                            Track(
                                id = o.optLong("id"),
                                title = o.optString("title", "Без названия"),
                                artist = o.optString("artist", ""),
                                durationMs = o.optLong("duration")
                            )
                        )
                    }
                }
                tracks = list
                currentIndex = json.optInt("currentIndex", -1)
                currentTitle = json.optString("currentTitle", "")
                isPlaying = json.optBoolean("isPlaying", false)
                volume = json.optInt("volume", 50)
            } else {
                statusText = "❌ Не удалось загрузить треки с Агента"
            }
        }
    }

    LaunchedEffect(tab, agentUrl) {
        if (tab == "music" && agentUrl.isNotEmpty()) {
            refreshTracks()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        // ШАПКА
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "A51 Control",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = if (agentUrl.isNotEmpty()) "🟢 " else "🔴 ", fontSize = 14.sp)
                Text(
                    text = if (agentUrl.isNotEmpty()) "ready" else "no config",
                    color = TextGray,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "⚙️",
                    fontSize = 22.sp,
                    modifier = Modifier.clickable { showSettings = true }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(text = statusText, color = AccentOrange, fontSize = 13.sp)
        Spacer(modifier = Modifier.height(10.dp))

        // ВКЛАДКИ
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CardBg, RoundedCornerShape(16.dp))
                .padding(4.dp)
        ) {
            TabButton("⚙️ Пульт", tab == "control", Modifier.weight(1f)) { tab = "control" }
            TabButton("🎵 Музыка", tab == "music", Modifier.weight(1f)) {
                tab = "music"
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (tab == "control") {
            ControlTab(
                onAction = { emoji, title, path ->
                    statusText = "Отправка: $title..."
                    callAgent(path) { json ->
                        if (json == null) {
                            statusText = "❌ Нет связи с Агентом"
                        } else if (!json.optBoolean("ok", false)) {
                            statusText = "❌ " + json.optString("msg", "Ошибка")
                        } else {
                            when {
                                path == "/torch" -> statusText = json.optString("msg", "🔦 Готово")
                                path == "/vibrate" -> statusText = json.optString("msg", "📳 Готово")
                                path == "/battery" -> statusText = "🔋 Батарея Агента: ${json.optInt("battery")}%"
                                path == "/ping" -> statusText = "✅ ${json.optString("model")} • Android ${json.optString("android")} • 🔋${json.optInt("battery")}%"
                                path == "/gps" -> {
                                    val addr = json.optString("address", "Адрес неизвестен")
                                    val lat = json.optDouble("lat", 0.0)
                                    val lon = json.optDouble("lon", 0.0)
                                    val acc = json.optInt("accuracy", 0)
                                    val link = json.optString("link", "")
                                    statusText = "📍 $addr\n$lat, $lon (~$acc м)\n$link"
                                }
                                else -> statusText = "✅ Готово"
                            }
                        }
                    }
                }
            )
        } else {
            MusicTab(
                tracks = tracks,
                currentIndex = currentIndex,
                currentTitle = currentTitle,
                isPlaying = isPlaying,
                volume = volume,
                loading = loadingMusic,
                onRefresh = { refreshTracks() },
                onPlayTrack = { track ->
                    statusText = "▶ Включаю: ${track.title}"
                    callAgent("/play?id=${track.id}") { json ->
                        if (json != null && json.optBoolean("ok")) {
                            applyPlayerState(json, tracks) { list, idx, title, playing, vol ->
                                currentIndex = idx
                                currentTitle = title
                                isPlaying = playing
                                volume = vol
                                statusText = if (playing) "▶ Играет: $title" else "⏸ Пауза"
                            }
                        } else {
                            statusText = "❌ Не удалось включить трек"
                        }
                    }
                },
                onToggle = {
                    callAgent("/toggle") { json ->
                        if (json != null && json.optBoolean("ok")) {
                            applyPlayerState(json, tracks) { _, idx, title, playing, vol ->
                                currentIndex = idx
                                currentTitle = title
                                isPlaying = playing
                                volume = vol
                                statusText = if (playing) "▶ Играет: $title" else "⏸ Пауза"
                            }
                        }
                    }
                },
                onNext = {
                    callAgent("/next") { json ->
                        if (json != null && json.optBoolean("ok")) {
                            applyPlayerState(json, tracks) { _, idx, title, playing, vol ->
                                currentIndex = idx
                                currentTitle = title
                                isPlaying = playing
                                volume = vol
                                statusText = "⏭ Следующий: $title"
                            }
                        }
                    }
                },
                onPrev = {
                    callAgent("/prev") { json ->
                        if (json != null && json.optBoolean("ok")) {
                            applyPlayerState(json, tracks) { _, idx, title, playing, vol ->
                                currentIndex = idx
                                currentTitle = title
                                isPlaying = playing
                                volume = vol
                                statusText = "⏮ Предыдущий: $title"
                            }
                        }
                    }
                },
                onVolumeChange = { newVol ->
                    volume = newVol
                },
                onVolumeCommit = { newVol ->
                    callAgent("/volume?level=$newVol") { json ->
                        if (json != null && json.optBoolean("ok")) {
                            volume = json.optInt("volume", newVol)
                            statusText = "🔊 Громкость: $volume%"
                        }
                    }
                }
            )
        }
    }

    // ОКНО НАСТРОЕК
    if (showSettings) {
        var editUrl by remember { mutableStateOf(agentUrl) }

        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = CardBg,
            title = { Text("Настройки подключения", color = Color.White) },
            text = {
                Column {
                    Text(
                        "Введи адрес Агента с портом.\nНапример: http://100.78.45.12:8080",
                        color = TextGray,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = editUrl,
                        onValueChange = { editUrl = it },
                        label = { Text("Адрес Агента (IP:8080)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    agentUrl = editUrl.trim()
                    prefs.edit().putString("agent_url", agentUrl).apply()
                    showSettings = false
                    statusText = "Адрес сохранён ✅"
                    Toast.makeText(context, "Сохранено!", Toast.LENGTH_SHORT).show()
                }) {
                    Text("СОХРАНИТЬ", color = AccentOrange)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSettings = false }) {
                    Text("Закрыть", color = TextGray)
                }
            }
        )
    }
}

fun applyPlayerState(
    json: JSONObject,
    oldTracks: List<Track>,
    onState: (List<Track>, Int, String, Boolean, Int) -> Unit
) {
    onState(
        oldTracks,
        json.optInt("currentIndex", -1),
        json.optString("currentTitle", ""),
        json.optBoolean("isPlaying", false),
        json.optInt("volume", 50)
    )
}

@Composable
fun TabButton(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .background(if (selected) AccentOrange else Color.Transparent, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else TextGray,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            fontSize = 14.sp
        )
    }
}

@Composable
fun ControlTab(onAction: (String, String, String) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(span = { GridItemSpan(3) }) { SectionTitle("СИСТЕМА И СВЯЗЬ") }

        val systemButtons = listOf(
            ControlButton("🔦", "Фонарь", "/torch"),
            ControlButton("📳", "Вибро", "/vibrate"),
            ControlButton("🔋", "Батарея", "/battery"),
            ControlButton("📱", "Инфо", "/ping"),
            ControlButton("📍", "GPS", "/gps")
        )
        items(systemButtons) { button ->
            CardButton(button) { onAction(button.emoji, button.title, button.path) }
        }
    }
}

@Composable
fun MusicTab(
    tracks: List<Track>,
    currentIndex: Int,
    currentTitle: String,
    isPlaying: Boolean,
    volume: Int,
    loading: Boolean,
    onRefresh: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onVolumeChange: (Int) -> Unit,
    onVolumeCommit: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (tracks.isEmpty()) "Треки не загружены" else "Треков: ${tracks.size}",
                color = TextGray,
                fontSize = 13.sp
            )
            TextButton(onClick = onRefresh) {
                Text(if (loading) "⏳ Загрузка..." else "🔄 Обновить", color = AccentOrange)
            }
        }

        // СПИСОК ТРЕКОВ
        LazyColumn(modifier = Modifier.weight(1f)) {
            items(tracks) { track ->
                val isCurrent = track.id == tracks.getOrNull(currentIndex)?.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .background(
                            if (isCurrent) AccentOrange.copy(alpha = 0.25f) else CardBg,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { onPlayTrack(track) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isCurrent && isPlaying) "▶️" else "🎵",
                        fontSize = 18.sp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            color = Color.White,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (track.artist.isNotBlank() && track.artist != "<unknown>") {
                            Text(
                                text = track.artist,
                                color = TextGray,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = formatDuration(track.durationMs),
                        color = TextGray,
                        fontSize = 13.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // НИЖНЯЯ ПАНЕЛЬ ПЛЕЕРА
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(CardBg, RoundedCornerShape(16.dp))
                .padding(12.dp)
        ) {
            Text(
                text = if (currentTitle.isNotEmpty()) currentTitle else "Ничего не играет",
                color = Color.White,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayerButton("⏮", onClick = onPrev)
                PlayerButton(if (isPlaying) "⏸" else "▶️", onClick = onToggle, large = true)
                PlayerButton("⏭", onClick = onNext)
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🔉", fontSize = 16.sp)
                Slider(
                    value = volume.toFloat(),
                    onValueChange = { onVolumeChange(it.toInt()) },
                    onValueChangeFinished = { onVolumeCommit(volume) },
                    valueRange = 0f..100f,
                    modifier = Modifier.weight(1f)
                )
                Text("🔊", fontSize = 16.sp)
                Spacer(modifier = Modifier.width(6.dp))
                Text("$volume%", color = TextGray, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun PlayerButton(text: String, large: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(if (large) 56.dp else 44.dp)
            .background(Color(0xFF2A2A2A), RoundedCornerShape(50))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, fontSize = if (large) 22.sp else 18.sp)
    }
}

fun formatDuration(ms: Long): String {
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return "%02d:%02d".format(min, sec)
}

fun httpGetJson(urlString: String, onResult: (JSONObject?) -> Unit) {
    val mainHandler = Handler(Looper.getMainLooper())
    Thread {
        try {
            val url = URL(urlString)
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 10000
            conn.readTimeout = 20000
            val code = conn.responseCode
            if (code == 200) {
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(text)
                mainHandler.post { onResult(json) }
            } else {
                mainHandler.post { onResult(null) }
            }
            conn.disconnect()
        } catch (_: Exception) {
            mainHandler.post { onResult(null) }
        }
    }.start()
}

@Composable
fun SectionTitle(title: String) {
    Text(
        text = title,
        color = TextGray,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
    )
}

@Composable
fun CardButton(button: ControlButton, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .background(CardBg, RoundedCornerShape(20.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = button.emoji, fontSize = 32.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = button.title, color = Color.White, fontSize = 13.sp)
        }
    }
}
