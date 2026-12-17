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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
                    PultScreen()
                }
            }
        }
    }
}

data class ControlButton(val emoji: String, val title: String, val command: String)

@Composable
fun PultScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("pult_prefs", Context.MODE_PRIVATE) }

    var token by remember { mutableStateOf(prefs.getString("token", "") ?: "") }
    var chatId by remember { mutableStateOf(prefs.getString("chat_id", "") ?: "") }
    var showSettings by remember { mutableStateOf(token.isEmpty() || chatId.isEmpty()) }
    var statusText by remember { mutableStateOf("Статус: Готов к работе") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // ВЕРХНЯЯ ПАНЕЛЬ
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "A51 Control",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = if (token.isNotEmpty() && chatId.isNotEmpty()) "🟢 " else "🔴 ", fontSize = 14.sp)
                Text(
                    text = if (token.isNotEmpty() && chatId.isNotEmpty()) "ready" else "no config",
                    color = TextGray,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "⚙️",
                    fontSize = 22.sp,
                    modifier = Modifier.clickable { showSettings = true }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(text = statusText, color = AccentOrange, fontSize = 14.sp)
        Spacer(modifier = Modifier.height(12.dp))

        // СЕТКА КНОПОК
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
                ControlButton("📶", "WiFi", "/wifi"),
                ControlButton("🔋", "Батарея", "/battery"),
                ControlButton("🔇", "Без звука", "/mute"),
                ControlButton("📱", "Инфо", "/ping")
            )
            items(systemButtons) { button ->
                CardButton(button) {
                    if (token.isEmpty() || chatId.isEmpty()) {
                        showSettings = true
                        statusText = "Сначала введи Токен и Chat ID в настройках ⚙️"
                    } else {
                        statusText = "Отправка: ${button.title}..."
                        sendTelegramCommand(context, token, chatId, button.command) { result ->
                            statusText = result
                        }
                    }
                }
            }

            item(span = { GridItemSpan(3) }) { SectionTitle("КАМЕРА И ЛОКАЦИЯ") }

            val cameraButtons = listOf(
                ControlButton("📸", "Фото", "/photo"),
                ControlButton("🤳", "Селфи", "/selfie"),
                ControlButton("📍", "GPS", "/gps"),
                ControlButton("🎥", "Видео", "/video")
            )
            items(cameraButtons) { button ->
                CardButton(button) {
                    if (token.isEmpty() || chatId.isEmpty()) {
                        showSettings = true
                        statusText = "Сначала введи Токен и Chat ID в настройках ⚙️"
                    } else {
                        statusText = "Отправка: ${button.title}..."
                        sendTelegramCommand(context, token, chatId, button.command) { result ->
                            statusText = result
                        }
                    }
                }
            }
        }
    }

    // ОКНО НАСТРОЕК
    if (showSettings) {
        var editToken by remember { mutableStateOf(token) }
        var editChatId by remember { mutableStateOf(chatId) }

        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = CardBg,
            title = { Text("Настройки пульта", color = Color.White) },
            text = {
                Column {
                    OutlinedTextField(
                        value = editToken,
                        onValueChange = { editToken = it },
                        label = { Text("Токен бота") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editChatId,
                        onValueChange = { editChatId = it },
                        label = { Text("Chat ID (6678107119)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    token = editToken.trim()
                    chatId = editChatId.trim()
                    prefs.edit().putString("token", token).putString("chat_id", chatId).apply()
                    showSettings = false
                    statusText = "Настройки сохранены ✅"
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

fun sendTelegramCommand(
    context: Context,
    token: String,
    chatId: String,
    command: String,
    onResult: (String) -> Unit
) {
    val mainHandler = Handler(Looper.getMainLooper())
    Thread {
        try {
            val encoded = URLEncoder.encode(command, "UTF-8")
            val url = URL("https://api.telegram.org/bot$token/sendMessage?chat_id=$chatId&text=$encoded")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 15000
            conn.readTimeout = 15000

            val code = conn.responseCode
            conn.disconnect()

            mainHandler.post {
                if (code == 200) {
                    onResult("✅ Отправлено: $command")
                } else {
                    onResult("❌ Ошибка Telegram (код $code). Проверь токен и Chat ID")
                }
            }
        } catch (e: Exception) {
            mainHandler.post {
                onResult("❌ Нет сети или ошибка: ${e.message}")
            }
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
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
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
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = button.title, color = Color.White, fontSize = 14.sp)
        }
    }
}
