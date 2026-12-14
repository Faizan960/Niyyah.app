package com.salahlock.app.ui.onboarding

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs

private val Forest = Color(0xFF0B1D16)
private val Ivory = Color(0xFFF4F0E6)
private val Sage = Color(0xFF9BAE98)
private val Stone = Color(0xFFD8D2C4)
private data class Chapter(val name: String, val title: String, val body: String)
private val chapters = listOf(
    Chapter("THE INTENTION", "Begin with intention.", "Every meaningful journey begins with a sincere Niyyah."),
    Chapter("THE RHYTHM", "Five prayers. One purpose.", "Find your daily rhythm through Salah, prayer times and Jamaat."),
    Chapter("THE FOCUS", "Disconnect to reconnect.", "Leave distractions behind. Make space for Salah with Salah Lock."),
    Chapter("THE KNOWLEDGE", "A little closer, every day.", "Discover Quran, Hadith and wisdom that stays with you."),
    Chapter("THE REFLECTION", "Progress, not perfection.", "Reflect on your journey, one prayer at a time."),
    Chapter("THE BEGINNING", "Your journey begins.", "A more intentional everyday life starts here.")
)

@Composable
internal fun ImmersiveIntroduction(onNext: () -> Unit) {
    val pager = rememberPagerState(pageCount = { chapters.size })
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val reduceMotion = remember(context) { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    fun goTo(page: Int) { scope.launch { if (reduceMotion) pager.scrollToPage(page) else pager.animateScrollToPage(page) } }
    BackHandler(enabled = pager.currentPage > 0) { goTo((pager.currentPage - 1).coerceAtLeast(0)) }
    Column(Modifier.fillMaxSize().background(Forest).windowInsetsPadding(WindowInsets.systemBars).padding(horizontal = 24.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("niyyah.", color = Ivory, fontFamily = FontFamily.Serif, fontSize = 25.sp)
            TextButton(onClick = onNext) { Text("Skip", color = Ivory) }
        }
        VerticalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
            val chapter = chapters[page]
            val offset = if (reduceMotion) 0f else (pager.currentPage - page + pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val fontScale = LocalDensity.current.fontScale
                val stageHeight = maxHeight * if (fontScale > 1.3f) 0.30f else 0.48f
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState(), enabled = fontScale > 1.3f || maxHeight < 440.dp), verticalArrangement = Arrangement.Center) {
                    MeshStage(page, offset, Modifier.fillMaxWidth().height(stageHeight).graphicsLayer { alpha = 1f - abs(offset) * .35f; scaleX = 1f - abs(offset) * .08f; scaleY = scaleX })
                    Spacer(Modifier.height(16.dp))
                    Text("0${page + 1} / ${chapter.name}", color = Sage, fontSize = 11.sp, letterSpacing = 2.sp)
                    Spacer(Modifier.height(12.dp))
                    Text(chapter.title, color = Ivory, fontFamily = FontFamily.Serif, fontSize = if (maxHeight < 440.dp) 28.sp else 36.sp, lineHeight = if (maxHeight < 440.dp) 32.sp else 40.sp)
                    Spacer(Modifier.height(12.dp))
                    Text(chapter.body, color = Sage, fontSize = 16.sp, lineHeight = 23.sp)
                    if (page == 5) Text("بسم الله الرحمن الرحيم", color = Ivory, fontFamily = FontFamily.Serif, fontSize = 22.sp, modifier = Modifier.padding(top = 12.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(chapters.size) { index ->
                Box(Modifier.weight(1f).height(3.dp).background(if (index <= pager.currentPage) Ivory else Sage.copy(alpha = .25f), RoundedCornerShape(2.dp)))
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (pager.currentPage > 0) TextButton(onClick = { goTo((pager.currentPage - 1).coerceAtLeast(0)) }) { Text("Back", color = Ivory) }
            Button(onClick = {
                if (pager.currentPage == chapters.lastIndex) onNext()
                else goTo((pager.currentPage + 1).coerceAtMost(chapters.lastIndex))
            }, modifier = Modifier.weight(1f).heightIn(min = 52.dp), colors = ButtonDefaults.buttonColors(containerColor = Ivory, contentColor = Forest)) {
                Text(if (pager.currentPage == chapters.lastIndex) "Begin my journey" else "Continue")
            }
        }
    }
}

