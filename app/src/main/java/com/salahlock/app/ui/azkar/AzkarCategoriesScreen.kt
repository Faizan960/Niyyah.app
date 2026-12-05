package com.salahlock.app.ui.azkar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.salahlock.app.theme.EmeraldPrimary
import com.salahlock.app.theme.MutedSage
import com.salahlock.app.ui.components.libraryCardColor
import com.salahlock.app.ui.components.pressScale
import com.salahlock.app.ui.knowledge.KnowledgeViewModel

/**
 * BM-011 — Azkar categories, relocated out of the retired Knowledge tab into a
 * dedicated deep screen (reached from the Home menu). Reuses [KnowledgeViewModel]
 * for the real category list; tapping a tile opens the existing azkar reader.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AzkarCategoriesScreen(
    viewModel: KnowledgeViewModel = viewModel(),
    onOpenCategory: (String) -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 100.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp)),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(
                        "Adhkar",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        fontSize = 32.sp,
                        lineHeight = 38.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Find peace in remembrance",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }
            itemsIndexed(state.azkarCategories, key = { _, category -> category }) { index, category ->
                AzkarCategoryTile(
                    category = category,
                    featured = index < 2,
                    onClick = { onOpenCategory(category) },
                )
            }
        }
    }
}

@Composable
private fun AzkarCategoryTile(category: String, featured: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction)
            .defaultMinSize(minHeight = if (featured) 164.dp else 132.dp)
            .clip(RoundedCornerShape(if (featured) 28.dp else 22.dp))
            .background(if (featured) MaterialTheme.colorScheme.primaryContainer else libraryCardColor())
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline,
                RoundedCornerShape(if (featured) 28.dp else 22.dp),
            )
            .clickable(interaction, indication = null, onClick = onClick)
            .padding(17.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(azkarEmoji(category), fontSize = 26.sp)
        }
        Column {
            Text(
                category,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
            )
            Text(
                if (featured) "Begin remembrance  →" else "Open adhkar",
                style = MaterialTheme.typography.labelSmall,
                color = if (featured) MaterialTheme.colorScheme.primary else MutedSage,
            )
        }
    }
}

private fun azkarEmoji(category: String): String {
    val c = category.lowercase()
    return when {
        "morning" in c -> "🌅"
        "evening" in c -> "🌇"
        "sleep" in c || "night" in c -> "🌙"
        "wake" in c -> "⏰"
        "prayer" in c || "salah" in c -> "🕌"
        "food" in c || "eat" in c -> "🍽️"
        "travel" in c -> "🧳"
        "wudu" in c -> "💧"
        "mosque" in c -> "🕋"
        "anxiety" in c -> "🤲"
        else -> "📿"
    }
}
