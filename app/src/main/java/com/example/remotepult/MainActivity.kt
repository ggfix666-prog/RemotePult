package com.example.remotepult

import android.os.Bundle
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Цвета (Черно-оранжевая тема)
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

// Структура для наших кнопок
data class ControlButton(val emoji: String, val title: String)

@Composable
fun PultScreen() {
    var statusText by remember { mutableStateOf("Статус: Ожидание") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // ВЕРХНЯЯ ПАНЕЛЬ (Заголовок)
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
                Text(text = "🟢 ", fontSize = 14.sp)
                Text(text = "online", color = TextGray, fontSize = 14.sp)
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        Text(text = statusText, color = AccentOrange, fontSize = 14.sp)
        Spacer(modifier = Modifier.height(16.dp))

        // СЕТКА С КНОПКАМИ
        LazyVerticalGrid(
            columns = GridCells.Fixed(3), // 3 колонки
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Секция 1
            item(span = { GridItemSpan(3) }) { SectionTitle("СИСТЕМА И СВЯЗЬ") }
            
            val systemButtons = listOf(
                ControlButton("🔦", "Фонарь"),
                ControlButton("📳", "Вибро"),
                ControlButton("📶", "WiFi"),
                ControlButton("🔋", "Батарея"),
                ControlButton("🔇", "Без звука"),
                ControlButton("📱", "Инфо")
            )
            items(systemButtons) { button -> 
                CardButton(button) { statusText = "Нажато: ${button.title}" }
            }

            // Секция 2
            item(span = { GridItemSpan(3) }) { SectionTitle("КАМЕРА И ЛОКАЦИЯ") }
            
            val cameraButtons = listOf(
                ControlButton("📸", "Фото"),
                ControlButton("🤳", "Селфи"),
                ControlButton("📍", "GPS"),
                ControlButton("🎥", "Видео")
            )
            items(cameraButtons) { button -> 
                CardButton(button) { statusText = "Нажато: ${button.title}" }
            }
        }
    }
}

// Заголовок секции (СИСТЕМА, КАМЕРА и т.д.)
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

// Сама квадратная кнопка с эмодзи
@Composable
fun CardButton(button: ControlButton, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .aspectRatio(1f) // Делает кнопку квадратной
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
