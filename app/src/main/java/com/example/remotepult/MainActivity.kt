package com.example.remotepult

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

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
    var tab by remember { mutableStateOf("system") } // system | spy | music
    var statusText by remember { mutableStateOf("Готов к работе") }

    // Диалог результата
    var dialogTitle by remember { mutableStateOf("") }
    var dialogText by remember { mutableStateOf("") }
    var showTextDialog by remember { mutableStateOf(false) }

    // Просмотр фото
    var photoFile by remember { mutableStateOf<File?>(null) }
    var showPhotoDialog by remember { mutableStateOf(false) }

    // Музыка
    var tracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var currentIndex by remember { mutableStateOf(-1) }
    var currentTitle by remember { mutableStateOf("") }
    var isPlaying by remember { mutableStateOf(false) }
    var volume by remember { mutableStateOf(50) }
    var loadingMusic by remember { mutableStateOf(false) }

    var localPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    fun baseUrl(): String {
        val b = if (agentUrl.startsWith("http")) agentUrl else "http://$agentUrl"
        return b.trimEnd('/')
    }

    fun callAgent(path: String, onJson: (JSONObject?) -> Unit) {
        if (agentUrl.isEmpty()) {
            statusText = "Сначала введи адрес Агента в настройках ⚙️"
            showSettings = true
            return
        }
        httpGetJson("${baseUrl()}$path", onJson)
    }

    fun downloadAndShowPhoto() {
        statusText = "⏳ Скачиваю фото..."
        val mainHandler = Handler(Looper.getMainLooper())
        Thread {
            try {
                val url = URL("${baseUrl()}/file?type=photo")
                val conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 20000
                if (conn.responseCode == 200) {
                    val file = File(context.cacheDir, "remote_photo.jpg")
                    conn.inputStream.use { input -> file.outputStream().use { input.copyTo(it) } }
                    conn.disconnect()
                    mainHandler.post {
                        photoFile = file
                        showPhotoDialog = true
                        statusText = "📸 Фото получено"
                    }
                } else {
                    mainHandler.post { statusText = "❌ Не удалось скачать фото (код ${conn.responseCode})" }
                }
            } catch (e: Exception) {
                mainHandler.post { statusText = "❌ Ошибка скачивания фото: ${e.message}" }
            }
        }.start()
    }

    fun downloadAndPlayAudio() {
        statusText = "⏳ Скачиваю запись..."
        val mainHandler = Handler(Looper.getMainLooper())
        Thread {
            try {
                val url = URL("${baseUrl()}/file?type=audio")
                val conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 30000
                if (conn.responseCode == 200) {
                    val file = File(context.cacheDir, "remote_audio.m4a")
                    conn.inputStream.use { input -> file.outputStream().use { input.copyTo(it) } }
                    conn.disconnect()
                    mainHandler.post {
                        try {
                            localPlayer?.release()
                            localPlayer = MediaPlayer().apply {
                                setDataSource(file.absolutePath)
                                prepare()
                                start()
                            }
                            statusText = "🎧 Запись воспроизводится..."
                        } catch (e: Exception) {
                            statusText = "❌ Ошибка плеера: ${e.message}"
                        }
                    }
                } else {
                    mainHandler.post { statusText = "❌ Не удалось скачать запись" }
                }
            } catch (e: Exception) {
                mainHandler.post { statusText = "❌ Ошибка скачивания записи: ${e.message}" }
            }
        }.start()
    }

    fun showTextResult(title: String, text: String) {
        dialogTitle = title
        dialogText = text
        showTextDialog = true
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
                        list.add(Track(o.optLong("id"), o.optString("title", "Без названия"), o.optString("artist", ""), o.optLong("duration")))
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
        if (tab == "music" && agentUrl.isNotEmpty()) refreshTracks()
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        // ШАПКА
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("A51 Control", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (agentUrl.isNotEmpty()) "🟢 online" else "🔴 offline", color = TextGray, fontSize = 13.sp)
                Spacer(modifier = Modifier.width(10.dp))
                Text("⚙️", fontSize = 22.sp, modifier = Modifier.clickable { showSettings = true })
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(statusText, color = AccentOrange, fontSize = 13.sp)
        Spacer(modifier = Modifier.height(8.dp))

        // ВКЛАДКИ
        Row(
            modifier = Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(18.dp)).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TabPill("⚙️ Система", tab == "system", Modifier.weight(1f)) { tab = "system" }
            TabPill("🕵️ Шпион", tab == "spy", Modifier.weight(1f)) { tab = "spy" }
            TabPill("🎵 Музыка", tab == "music", Modifier.weight(1f)) { tab = "music" }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (tab) {
            "system" -> SystemTab(
                onAction = { path ->
                    statusText = "Отправка..."
                    callAgent(path) { json ->
                        if (json == null) statusText = "❌ Нет связи с Агентом"
                        else if (!json.optBoolean("ok", false)) statusText = "❌ " + json.optString("msg", "Ошибка")
                        else {
                            when {
                                path.startsWith("/photo") || path.startsWith("/burst") -> downloadAndShowPhoto()
                                path == "/gps" -> {
                                    val link = json.optString("link")
                                    statusText = "📍 ${json.optString("address")}\n${json.optDouble("lat")}, ${json.optDouble("lon")}\n$link"
                                }
                                path == "/battery" -> statusText = "🔋 Батарея Агента: ${json.optInt("battery")}%"
                                path == "/ping" -> statusText = "✅ ${json.optString("model")} • Android ${json.optString("android")} • 🔋${json.optInt("battery")}%"
                                else -> statusText = json.optString("msg", "✅ Готово")
                            }
                        }
                    }
                }
            )
            "spy" -> SpyTab(
                onSms = {
                    callAgent("/sms") { json ->
                        if (json == null || !json.optBoolean("ok")) { showTextResult("SMS", json?.optString("msg") ?: "Ошибка"); return@callAgent }
                        val arr = json.optJSONArray("items")
                        val sb = StringBuilder()
                        if (arr != null) for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            sb.append("📩 ${o.optString("from")} (${o.optString("date")})\n${o.optString("text")}\n\n")
                        }
                        showTextResult("Последние 5 SMS", sb.toString().ifEmpty { "Нет SMS" })
                    }
                },
                onCalls = {
                    callAgent("/calls") { json ->
                        if (json == null || !json.optBoolean("ok")) { showTextResult("Звонки", json?.optString("msg") ?: "Ошибка"); return@callAgent }
                        val arr = json.optJSONArray("items")
                        val sb = StringBuilder()
                        if (arr != null) for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            sb.append("${o.optString("type")} ${o.optString("name")}\n${o.optString("number")} • ${o.optString("date")}\n\n")
                        }
                        showTextResult("Последние 10 звонков", sb.toString().ifEmpty { "Нет звонков" })
                    }
                },
                onContacts = {
                    callAgent("/contacts") { json ->
                        if (json == null || !json.optBoolean("ok")) { showTextResult("Контакты", json?.optString("msg") ?: "Ошибка"); return@callAgent }
                        val arr = json.optJSONArray("items")
                        val sb = StringBuilder()
                        if (arr != null) for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            sb.append("👤 ${o.optString("name")}\n${o.optString("number")}\n\n")
                        }
                        showTextResult("Контакты", sb.toString().ifEmpty { "Нет контактов" })
                    }
                },
                onClipboard = {
                    callAgent("/clipboard") { json ->
                        if (json == null || !json.optBoolean("ok")) showTextResult("Буфер", json?.optString("msg") ?: "Ошибка")
                        else showTextResult("Буфер обмена", json.optString("text", "(пусто)"))
                    }
                },
                onWifiInfo = {
                    callAgent("/wifi_info") { json ->
                        if (json == null || !json.optBoolean("ok")) showTextResult("WiFi", json?.optString("msg") ?: "Ошибка")
                        else {
                            val text = "Сеть (SSID): ${json.optString("ssid")}\n" +
                                    "IP: ${json.optString("ip")}\n" +
                                    "MAC: ${json.optString("mac")}\n" +
                                    "Скорость: ${json.optInt("speed")} Mbps\n" +
                                    "RSSI: ${json.optInt("rssi")} dBm\n\n" +
                                    json.optString("note")
                            showTextResult("WiFi (текущая сеть)", text)
                        }
                    }
                },
                onWifiScan = {
                    callAgent("/wifi_scan") { json ->
                        if (json == null || !json.optBoolean("ok")) { showTextResult("Скан сетей", json?.optString("msg") ?: "Ошибка"); return@callAgent }
                        val arr = json.optJSONArray("items")
                        val sb = StringBuilder()
                        if (arr != null) for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            val cap = o.optString("cap")
                            val lock = if (cap.contains("WPA")) "🔒" else "🔓"
                            sb.append("$lock ${o.optString("ssid")} (${o.optInt("level")} dBm)\n${o.optString("bssid")}\n\n")
                        }
                        showTextResult("Сети вокруг", sb.toString().ifEmpty { "Сетей не найдено. Включи GPS и разреши геолокацию." })
                    }
                },
                onRecord = { sec ->
                    statusText = "🎙 Запись $sec сек..."
                    callAgent("/record?seconds=$sec") { json ->
                        if (json == null || !json.optBoolean("ok")) statusText = "❌ " + (json?.optString("msg") ?: "Ошибка записи")
                        else downloadAndPlayAudio()
                    }
                },
                onToast = { text ->
                    callAgent("/toast?text=${URLEncoder.encode(text, "UTF-8")}") { json ->
                        statusText = json?.optString("msg") ?: "❌ Ошибка"
                    }
                },
                onNotify = { text ->
                    callAgent("/notify?text=${URLEncoder.encode(text, "UTF-8")}") { json ->
                        statusText = json?.optString("msg") ?: "❌ Ошибка"
                    }
                }
            )
            else -> MusicTab(
                tracks = tracks, currentIndex = currentIndex, currentTitle = currentTitle,
                isPlaying = isPlaying, volume = volume, loading = loadingMusic,
                onRefresh = { refreshTracks() },
                onPlayTrack = { track ->
                    statusText = "▶ Включаю: ${track.title}"
                    callAgent("/play?id=${track.id}") { json ->
                        if (json != null && json.optBoolean("ok")) {
                            currentIndex = json.optInt("currentIndex", -1)
                            currentTitle = json.optString("currentTitle", "")
                            isPlaying = json.optBoolean("isPlaying", false)
                            volume = json.optInt("volume", 50)
                            statusText = if (isPlaying) "▶ Играет: $currentTitle" else "⏸ Пауза"
                        } else statusText = "❌ Не удалось включить трек"
                    }
                },
                onToggle = {
                    callAgent("/toggle") { json ->
                        if (json != null && json.optBoolean("ok")) {
                            currentIndex = json.optInt("currentIndex", -1)
                            currentTitle = json.optString("currentTitle", "")
                            isPlaying = json.optBoolean("isPlaying", false)
                            volume = json.optInt("volume", 50)
                            statusText = if (isPlaying) "▶ Играет: $currentTitle" else "⏸ Пауза"
                        }
                    }
                },
                onNext = {
                    callAgent("/next") { json ->
                        if (json != null && json.optBoolean("ok")) {
                            currentIndex = json.optInt("currentIndex", -1)
                            currentTitle = json.optString("currentTitle", "")
                            isPlaying = json.optBoolean("isPlaying", false)
                            volume = json.optInt("volume", 50)
                            statusText = "⏭ Следующий: $currentTitle"
                        }
                    }
                },
                onPrev = {
                    callAgent("/prev") { json ->
                        if (json != null && json.optBoolean("ok")) {
                            currentIndex = json.optInt("currentIndex", -1)
                            currentTitle = json.optString("currentTitle", "")
                            isPlaying = json.optBoolean("isPlaying", false)
                            volume = json.optInt("volume", 50)
                            statusText = "⏮ Предыдущий: $currentTitle"
                        }
                    }
                },
                onVolumeChange = { volume = it },
                onVolumeCommit = { v ->
                    callAgent("/volume?level=$v") { json ->
                        if (json != null && json.optBoolean("ok")) {
                            volume = json.optInt("volume", v)
                            statusText = "🔊 Громкость: $volume%"
                        }
                    }
                }
            )
        }
    }

    // Настройки
    if (showSettings) {
        var editUrl by remember { mutableStateOf(agentUrl) }
        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = CardBg,
            title = { Text("Настройки подключения", color = Color.White) },
            text = {
                Column {
                    Text("Например: http://100.64.13.38:8080", color = TextGray, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(editUrl, { editUrl = it }, label = { Text("Адрес Агента (IP:8080)") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    agentUrl = editUrl.trim()
                    prefs.edit().putString("agent_url", agentUrl).apply()
                    showSettings = false
                    statusText = "Адрес сохранён ✅"
                }) { Text("СОХРАНИТЬ", color = AccentOrange) }
            },
            dismissButton = { TextButton(onClick = { showSettings = false }) { Text("Закрыть", color = TextGray) } }
        )
    }

    // Текстовый результат
    if (showTextDialog) {
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            containerColor = CardBg,
            title = { Text(dialogTitle, color = Color.White) },
            text = {
                Box(modifier = Modifier.heightIn(max = 450.dp).verticalScroll(rememberScrollState())) {
                    Text(dialogText, color = Color.White, fontSize = 14.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showTextDialog = false }) { Text("Закрыть", color = AccentOrange) } }
        )
    }

    // Фото
    if (showPhotoDialog && photoFile != null) {
        val bmp = remember(photoFile) { BitmapFactory.decodeFile(photoFile!!.absolutePath) }
        AlertDialog(
            onDismissRequest = { showPhotoDialog = false },
            containerColor = CardBg,
            title = { Text("Фото с устройства", color = Color.White) },
            text = {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Photo",
                        modifier = Modifier.fillMaxWidth().height(350.dp),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Text("Не удалось декодировать изображение", color = Color.White)
                }
            },
            confirmButton = { TextButton(onClick = { showPhotoDialog = false }) { Text("Закрыть", color = AccentOrange) } }
        )
    }
}

@Composable
fun TabPill(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier.background(if (selected) AccentOrange else Color.Transparent, RoundedCornerShape(14.dp))
            .clickable { onClick() }.padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (selected) Color.White else TextGray, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, fontSize = 13.sp)
    }
}

@Composable
fun SystemTab(onAction: (String) -> Unit) {
    LazyVerticalGrid(columns = GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        item(span = { GridItemSpan(3) }) { SectionTitle("СВЕТ И СВЯЗЬ") }
        val b1 = listOf(
            ControlButton("🔦", "Фонарь", "/torch"),
            ControlButton("🌑", "Выкл", "/mute"),
            ControlButton("📳", "Вибро", "/vibrate")
        )
        items(b1) { CardButton(it) { onAction(it.path) } }

        item(span = { GridItemSpan(3) }) { SectionTitle("КАМЕРА И ЛОКАЦИЯ") }
        val b2 = listOf(
            ControlButton("📸", "Фото", "/photo?lens=back"),
            ControlButton("🤳", "Селфи", "/photo?lens=front"),
            ControlButton("📍", "GPS", "/gps")
        )
        items(b2) { CardButton(it) { onAction(it.path) } }

        item(span = { GridItemSpan(3) }) { SectionTitle("СЕРИИ ФОТО / ВИДЕО") }
        val b3 = listOf(
            ControlButton("📷", "Burst x5", "/burst?lens=back"),
            ControlButton("🤳", "Селфи x5", "/burst?lens=front"),
            ControlButton("🎙", "Аудио 10с", "/record?seconds=10"),
            ControlButton("🎥", "Видео 10с", "/record?seconds=10")
        )
        items(b3) { CardButton(it) { onAction(it.path) } }

        item(span = { GridItemSpan(3) }) { SectionTitle("ИНФО И УПРАВЛЕНИЕ") }
        val b4 = listOf(
            ControlButton("🔋", "Батарея", "/battery"),
            ControlButton("📱", "Инфо", "/ping"),
            ControlButton("📋", "Буфер", "/clipboard"),
            ControlButton("💡", "Свет+", "/brightness?delta=20"),
            ControlButton("🌙", "Свет-", "/brightness?delta=-20"),
            ControlButton("🔇", "Без звука", "/mute")
        )
        items(b4) { CardButton(it) { onAction(it.path) } }

        item(span = { GridItemSpan(3) }) { SectionTitle("ГРОМКОСТЬ") }
        val b5 = listOf(
            ControlButton("🔉", "20%", "/volume?level=20"),
            ControlButton("🔊", "50%", "/volume?level=50"),
            ControlButton("📢", "100%", "/volume?level=100")
        )
        items(b5) { CardButton(it) { onAction(it.path) } }
    }
}

@Composable
fun SpyTab(
    onSms: () -> Unit,
    onCalls: () -> Unit,
    onContacts: () -> Unit,
    onClipboard: () -> Unit,
    onWifiInfo: () -> Unit,
    onWifiScan: () -> Unit,
    onRecord: (Int) -> Unit,
    onToast: (String) -> Unit,
    onNotify: (String) -> Unit
) {
    var toastText by remember { mutableStateOf("") }
    var notifyText by remember { mutableStateOf("") }

    LazyVerticalGrid(columns = GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        item(span = { GridItemSpan(3) }) { SectionTitle("ДАННЫЕ") }
        item { SpyCard("✉️", "SMS", onSms) }
        item { SpyCard("📞", "Звонки", onCalls) }
        item { SpyCard("👥", "Контакты", onContacts) }

        item(span = { GridItemSpan(3) }) { SectionTitle("ЗАПИСЬ И СЕТЬ") }
        item { SpyCard("🎙", "Запись 10с") { onRecord(10) } }
        item { SpyCard("🎙", "Запись 30с") { onRecord(30) } }
        item { SpyCard("📶", "WiFi", onWifiInfo) }
        item { SpyCard("📡", "Скан сетей", onWifiScan) }

        item(span = { GridItemSpan(3) }) { SectionTitle("ПОКАЗАТЬ НА ЭКРАНЕ") }
        item(span = { GridItemSpan(3) }) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(toastText, { toastText = it }, placeholder = { Text("Текст всплывашки", color = TextGray) }, modifier = Modifier.weight(1f), singleLine = true)
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier.size(48.dp).background(AccentOrange, RoundedCornerShape(14.dp)).clickable { if (toastText.isNotBlank()) onToast(toastText) },
                    contentAlignment = Alignment.Center
                ) { Text("🎈", fontSize = 22.sp) }
            }
        }
        item(span = { GridItemSpan(3) }) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(notifyText, { notifyText = it }, placeholder = { Text("Текст уведомления", color = TextGray) }, modifier = Modifier.weight(1f), singleLine = true)
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier.size(48.dp).background(AccentOrange, RoundedCornerShape(14.dp)).clickable { if (notifyText.isNotBlank()) onNotify(notifyText) },
                    contentAlignment = Alignment.Center
                ) { Text("🔔", fontSize = 22.sp) }
            }
        }
    }
}

@Composable
fun SpyCard(emoji: String, title: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.aspectRatio(1f).background(CardBg, RoundedCornerShape(20.dp)).clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(emoji, fontSize = 30.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(title, color = Color.White, fontSize = 13.sp)
        }
    }
}

@Composable
fun MusicTab(
    tracks: List<Track>, currentIndex: Int, currentTitle: String, isPlaying: Boolean, volume: Int, loading: Boolean,
    onRefresh: () -> Unit, onPlayTrack: (Track) -> Unit, onToggle: () -> Unit, onNext: () -> Unit, onPrev: () -> Unit,
    onVolumeChange: (Int) -> Unit, onVolumeCommit: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(if (tracks.isEmpty()) "Треки не загружены" else "Треков: ${tracks.size}", color = TextGray, fontSize = 13.sp)
            TextButton(onClick = onRefresh) { Text(if (loading) "⏳ Загрузка..." else "🔄 Обновить", color = AccentOrange) }
        }
        LazyColumn(modifier = Modifier.weight(1f)) {
            items(tracks) { track ->
                val isCurrent = track.id == tracks.getOrNull(currentIndex)?.id
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        .background(if (isCurrent) AccentOrange.copy(alpha = 0.25f) else CardBg, RoundedCornerShape(12.dp))
                        .clickable { onPlayTrack(track) }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isCurrent && isPlaying) "▶️" else "🎵", fontSize = 18.sp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(track.title, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (track.artist.isNotBlank() && track.artist != "<unknown>") {
                            Text(track.artist, color = TextGray, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Text(formatDuration(track.durationMs), color = TextGray, fontSize = 13.sp)
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Column(modifier = Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(16.dp)).padding(12.dp)) {
            Text(if (currentTitle.isNotEmpty()) currentTitle else "Ничего не играет", color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                PlayerButton("⏮", onClick = onPrev)
                PlayerButton(if (isPlaying) "⏸" else "▶️", onClick = onToggle, large = true)
                PlayerButton("⏭", onClick = onNext)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("🔉", fontSize = 16.sp)
                Slider(value = volume.toFloat(), onValueChange = { onVolumeChange(it.toInt()) }, onValueChangeFinished = { onVolumeCommit(volume) }, valueRange = 0f..100f, modifier = Modifier.weight(1f))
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
        modifier = Modifier.size(if (large) 56.dp else 44.dp).background(Color(0xFF2A2A2A), RoundedCornerShape(50)).clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { Text(text, fontSize = if (large) 22.sp else 18.sp) }
}

fun formatDuration(ms: Long): String {
    val totalSec = ms / 1000
    return "%02d:%02d".format(totalSec / 60, totalSec % 60)
}

fun httpGetJson(urlString: String, onResult: (JSONObject?) -> Unit) {
    val mainHandler = Handler(Looper.getMainLooper())
    Thread {
        try {
            val url = URL(urlString)
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 10000
            conn.readTimeout = 40000
            if (conn.responseCode == 200) {
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(text)
                mainHandler.post { onResult(json) }
            } else mainHandler.post { onResult(null) }
            conn.disconnect()
        } catch (_: Exception) {
            mainHandler.post { onResult(null) }
        }
    }.start()
}

@Composable
fun SectionTitle(title: String) {
    Text(title, color = TextGray, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
}

@Composable
fun CardButton(button: ControlButton, onClick: () -> Unit) {
    Box(
        modifier = Modifier.aspectRatio(1f).background(CardBg, RoundedCornerShape(20.dp)).clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(button.emoji, fontSize = 30.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(button.title, color = Color.White, fontSize = 12.sp)
        }
    }
}
