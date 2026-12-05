package com.salahlock.app.ui.blacklist

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.salahlock.app.data.model.AppCategory
import com.salahlock.app.data.model.BlockProfile
import com.salahlock.app.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBlacklistScreen(
    onNavigateBack: (() -> Unit)? = null,
    viewModel: BlacklistViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    var showOptionsMenu by remember { mutableStateOf(false) }
    var showCustomizeSheet by remember { mutableStateOf(false) }
    var showAllowAllDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (state.isMultiSelectMode) {
                        Text("${state.selectedPackages.size} selected", fontWeight = FontWeight.Bold)
                    } else {
                        Text("Lock Apps", fontWeight = FontWeight.Bold)
                    }
                },
                navigationIcon = {
                    // Tab mode (onNavigateBack == null) shows no back arrow, except to
                    // exit multi-select. Deep-screen mode shows a normal back arrow.
                    if (state.isMultiSelectMode || onNavigateBack != null) {
                        IconButton(onClick = {
                            if (state.isMultiSelectMode) viewModel.exitMultiSelect() else onNavigateBack?.invoke()
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    if (state.isMultiSelectMode) {
                        IconButton(onClick = { viewModel.selectAll() }) {
                            Icon(Icons.Default.SelectAll, contentDescription = "Select All")
                        }
                        IconButton(onClick = { viewModel.blockSelected() }) {
                            Icon(Icons.Default.Lock, contentDescription = "Block Selected", tint = EmeraldPrimary)
                        }
                        IconButton(onClick = { viewModel.unblockSelected() }) {
                            Icon(Icons.Default.LockOpen, contentDescription = "Unblock Selected")
                        }
                    } else {
                        IconButton(onClick = { showCustomizeSheet = true }) {
                            Icon(Icons.Outlined.Tune, contentDescription = "Customize list")
                        }
                        Box {
                            IconButton(onClick = { showOptionsMenu = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More options")
                            }
                            DropdownMenu(expanded = showOptionsMenu, onDismissRequest = { showOptionsMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Select apps") },
                                    leadingIcon = { Icon(Icons.Default.Checklist, contentDescription = null) },
                                    onClick = { showOptionsMenu = false; viewModel.enterMultiSelect() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Lock all apps") },
                                    leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                                    onClick = { showOptionsMenu = false; viewModel.blockAll() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Allow all apps", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Outlined.LockOpen, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = { showOptionsMenu = false; showAllowAllDialog = true },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                placeholder = { Text("Search apps") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EmeraldPrimary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                ),
            )

            if (state.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = EmeraldPrimary)
                        Spacer(Modifier.height(12.dp))
                        Text("Loading apps…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                return@Scaffold
            }

            LazyColumn(
                contentPadding = PaddingValues(bottom = 120.dp),
            ) {
                item {
                    ProtectionStatusCard(
                        isPaused = state.isPaused,
                        pauseUntilMs = state.pauseUntilMs,
                        nowMs = state.nowMs,
                        blockedCount = state.blockedCount,
                        totalCount = state.totalCount,
                        onPause = viewModel::pauseForMinutes,
                        onResume = viewModel::resumePause,
                    )
                }
                item {
                    StatusFilterRow(selected = state.statusFilter, onSelect = viewModel::setStatusFilter)
                }
                item {
                    Text(
                        text = "${state.filteredItems.size} ${if (state.filteredItems.size == 1) "app" else "apps"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
                if (state.filteredItems.isEmpty()) {
                    item { EmptyAppsState(hasSearch = state.searchQuery.isNotBlank()) }
                } else {
                    items(state.filteredItems, key = { it.entity.packageName }) { item ->
                        AppListRow(
                            item = item,
                            isSelected = state.selectedPackages.contains(item.entity.packageName),
                            isMultiSelect = state.isMultiSelectMode,
                            onToggle = { viewModel.toggle(item) },
                            onSelect = { viewModel.toggleSelection(item.entity.packageName) },
                            onLongPress = {
                                viewModel.enterMultiSelect()
                                viewModel.toggleSelection(item.entity.packageName)
                            },
                        )
                    }
                }
            }
        }
    }

    if (showCustomizeSheet) {
        CustomizeAppsSheet(
            state = state,
            onDismiss = { showCustomizeSheet = false },
            onProfile = viewModel::applyProfile,
            onCategory = viewModel::setCategory,
            onSort = viewModel::setSortOrder,
        )
    }

    if (showAllowAllDialog) {
        AlertDialog(
            onDismissRequest = { showAllowAllDialog = false },
            icon = { Icon(Icons.Outlined.LockOpen, contentDescription = null) },
            title = { Text("Allow every app?") },
            text = { Text("No selected app will be locked during prayer until you choose apps again.") },
            confirmButton = {
                TextButton(onClick = { showAllowAllDialog = false; viewModel.unblockAll() }) {
                    Text("Allow all", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showAllowAllDialog = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ProtectionStatusCard(
    isPaused: Boolean,
    pauseUntilMs: Long,
    nowMs: Long,
    blockedCount: Int,
    totalCount: Int,
    onPause: (Int) -> Unit,
    onResume: () -> Unit,
) {
    var showPauseMenu by remember { mutableStateOf(false) }
    val remainingMinutes = ((pauseUntilMs - nowMs).coerceAtLeast(0L) + 59_999L) / 60_000L
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isPaused) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(0.dp),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (isPaused) Icons.Outlined.PauseCircle else Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = if (isPaused) MaterialTheme.colorScheme.tertiary else EmeraldPrimary,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (isPaused) "Protection paused" else "Protection active",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        if (isPaused) "Resumes in $remainingMinutes min" else "$blockedCount of $totalCount apps will be locked",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box {
                    TextButton(onClick = { if (isPaused) onResume() else showPauseMenu = true }) {
                        Text(if (isPaused) "Resume" else "Pause")
                    }
                    DropdownMenu(expanded = showPauseMenu, onDismissRequest = { showPauseMenu = false }) {
                        listOf(15 to "15 minutes", 30 to "30 minutes", 60 to "1 hour").forEach { (minutes, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = { showPauseMenu = false; onPause(minutes) },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            LinearProgressIndicator(
                progress = { if (totalCount == 0) 0f else blockedCount.toFloat() / totalCount },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                color = if (isPaused) MaterialTheme.colorScheme.tertiary else EmeraldPrimary,
                trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                drawStopIndicator = {},
            )
        }
    }
}

@Composable
private fun StatusFilterRow(
    selected: AppStatusFilter,
    onSelect: (AppStatusFilter) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AppStatusFilter.entries.forEach { filter ->
            FilterChip(
                selected = selected == filter,
                onClick = { onSelect(filter) },
                label = { Text(filter.displayName, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
                modifier = Modifier.weight(1f),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = EmeraldPrimary,
                    selectedLabelColor = Color.White,
                ),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomizeAppsSheet(
    state: BlacklistUiState,
    onDismiss: () -> Unit,
    onProfile: (BlockProfile) -> Unit,
    onCategory: (AppCategory?) -> Unit,
    onSort: (AppSortOrder) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp),
        ) {
            Text(
                "Customize list",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Text(
                "Apply a preset, category, or sorting preference.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            Text("PRESET", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 8.dp))
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BlockProfile.entries) { profile ->
                    FilterChip(
                        selected = state.activeProfile == profile,
                        onClick = { onProfile(profile) },
                        label = { Text(profile.displayName) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = EmeraldPrimary, selectedLabelColor = Color.White),
                    )
                }
            }
            Text("CATEGORY", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 8.dp))
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = state.selectedCategory == null,
                        onClick = { onCategory(null) },
                        label = { Text("All") },
                    )
                }
                items(state.availableCategories) { category ->
                    FilterChip(
                        selected = state.selectedCategory == category,
                        onClick = { onCategory(category) },
                        label = { Text(category.displayName) },
                    )
                }
            }
            Text("SORT BY", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 4.dp))
            AppSortOrder.entries.forEach { order ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onSort(order) }.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = state.sortOrder == order, onClick = { onSort(order) })
                    Spacer(Modifier.width(12.dp))
                    Text(order.displayName, style = MaterialTheme.typography.bodyLarge)
                }
            }
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text("Done")
            }
        }
    }
}

@Composable
private fun EmptyAppsState(hasSearch: Boolean) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.SearchOff, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Text(if (hasSearch) "No apps found" else "No apps in this view", style = MaterialTheme.typography.titleMedium)
        Text(
            if (hasSearch) "Try another app name or clear your filters." else "Choose a different filter to see more apps.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

// ── App List Row ──────────────────────────────────────────────────────────────
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppListRow(
    item: UiAppItem,
    isSelected: Boolean,
    isMultiSelect: Boolean,
    onToggle: () -> Unit,
    onSelect: () -> Unit,
    onLongPress: () -> Unit,
) {
    val isBlocked = item.entity.isBlocked
    val bgColor = when {
        isSelected -> EmeraldPrimary.copy(alpha = 0.12f)
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .combinedClickable(
                onClick = { if (isMultiSelect) onSelect() else onToggle() },
                onLongClick = onLongPress,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Checkbox (multi-select) or App Icon
        if (isMultiSelect) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onSelect() },
                colors = CheckboxDefaults.colors(checkedColor = EmeraldPrimary),
            )
        } else {
            AppIconComposable(
                drawable = item.icon,
                label = item.entity.appLabel,
                isBlocked = isBlocked,
            )
        }

        // App name + category
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.entity.appLabel,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.category.displayName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Toggle
        Box(
            modifier = Modifier
                .clickable(onClick = onToggle)
                .clearAndSetSemantics {
                contentDescription = "${item.entity.appLabel} lock setting"
                stateDescription = if (isBlocked) "Locked" else "Allowed"
                    role = Role.Switch
                    onClick(label = "Toggle lock") {
                        onToggle()
                        true
                    }
                },
        ) {
            Switch(
                checked = isBlocked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = EmeraldPrimary,
                    uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            )
        }
    }

    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
        thickness = 0.5.dp,
    )
}

// ── App Icon ──────────────────────────────────────────────────────────────────
@Composable
private fun AppIconComposable(drawable: Drawable?, label: String, isBlocked: Boolean) {
    var bitmap by remember(drawable) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(drawable) {
        if (drawable != null) {
            withContext(Dispatchers.IO) {
                try {
                    val w = drawable.intrinsicWidth.coerceAtLeast(1)
                    val h = drawable.intrinsicHeight.coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    drawable.setBounds(0, 0, canvas.width, canvas.height)
                    drawable.draw(canvas)
                    bitmap = bmp.asImageBitmap()
                } catch (_: Exception) {}
            }
        }
    }

    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            androidx.compose.foundation.Image(
                bitmap = bitmap!!,
                contentDescription = label,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // Fallback: initial letter
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (isBlocked) EmeraldPrimary else MaterialTheme.colorScheme.surfaceVariant,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isBlocked) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
