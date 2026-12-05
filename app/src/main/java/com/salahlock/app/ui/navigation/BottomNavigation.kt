package com.salahlock.app.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.salahlock.app.theme.MotionTokens
import kotlin.math.roundToInt

sealed class Screen(val route: String, val title: String, val icon: ImageVector) {
    object Home : Screen("home", "Home", Icons.Outlined.Home)
    object Prayers : Screen("prayers", "Prayers", Icons.AutoMirrored.Outlined.List)
    object Qibla : Screen("qibla", "Qibla", Icons.Outlined.Explore)
    object LockApps : Screen("lock_apps", "Lock Apps", Icons.Outlined.Lock)
    object Quran : Screen("quran", "Quran", Icons.AutoMirrored.Outlined.MenuBook)
    object Hadith : Screen("hadith", "Hadith", Icons.Outlined.LocalLibrary)
    object Profile : Screen("profile", "Profile", Icons.Outlined.Person)
    object Blacklist : Screen("blacklist", "Blacklist", Icons.AutoMirrored.Outlined.List)
}

val BottomNavItems = listOf(
    Screen.Home,
    Screen.LockApps,
    Screen.Quran,
    Screen.Hadith,
)

/** Figma Direction B: an icon-only floating pill with a gliding emerald underline. */
@Composable
fun FloatingBottomNavigationBar(
    pagePosition: Float,
    onTabSelected: (Int) -> Unit,
) {
    val density = LocalDensity.current
    val activeColor = MaterialTheme.colorScheme.secondary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
            .height(66.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 17.dp, vertical = 9.dp),
        ) {
            val itemWidthPx = constraints.maxWidth / BottomNavItems.size.toFloat()
            val indicatorWidthPx = with(density) { 20.dp.toPx() }
            val indicatorX = (
                itemWidthPx * pagePosition.coerceIn(0f, BottomNavItems.lastIndex.toFloat()) +
                    (itemWidthPx - indicatorWidthPx) / 2f
                ).roundToInt()

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .selectableGroup(),
            ) {
                BottomNavItems.forEachIndexed { index, screen ->
                    val selected = pagePosition.roundToInt() == index
                    val iconColor by animateColorAsState(
                        targetValue = if (selected) activeColor else inactiveColor,
                        animationSpec = tween(
                            durationMillis = MotionTokens.NavSelection,
                            easing = MotionTokens.EmphasisEasing,
                        ),
                        label = "${screen.route}_nav_color",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .selectable(
                                selected = selected,
                                onClick = { onTabSelected(index) },
                                role = Role.Tab,
                            )
                            .semantics {
                                contentDescription = screen.title
                                role = Role.Tab
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = screen.icon,
                            contentDescription = null,
                            tint = iconColor,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .offset { IntOffset(indicatorX, with(density) { 40.dp.roundToPx() }) }
                    .size(width = 20.dp, height = 4.dp)
                    .clip(CircleShape),
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = CircleShape,
                    color = activeColor,
                ) {}
            }
        }
    }
}
