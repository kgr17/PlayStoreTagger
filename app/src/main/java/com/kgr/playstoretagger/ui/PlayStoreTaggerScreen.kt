package com.kgr.playstoretagger.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgr.playstoretagger.AppInfo
import com.kgr.playstoretagger.FilterMode
import com.kgr.playstoretagger.PlayStoreTaggerViewModel
import com.kgr.playstoretagger.TagMode
import com.kgr.playstoretagger.TaggerUiState

@Composable
fun PlayStoreTaggerScreen() {
    val context = LocalContext.current
    val vm: PlayStoreTaggerViewModel = viewModel()
    val state by vm.uiState.collectAsState()

    LaunchedEffect(Unit) { vm.load(context) }

    var showConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Play Store Tagger", style = MaterialTheme.typography.headlineMedium)

        when (val s = state) {
            is TaggerUiState.Loading -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("Loading apps…")
                }
            }

            is TaggerUiState.NoRoot -> {
                Text(
                    "Root access not available. Grant root to Play Store Tagger and try again.",
                    color = MaterialTheme.colorScheme.error
                )
            }

            is TaggerUiState.Ready -> {
                // Tag mode selector
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = s.tagMode == TagMode.TAG,
                        onClick = { vm.setTagMode(TagMode.TAG) },
                        label = { Text("Tag as Play Store") }
                    )
                    FilterChip(
                        selected = s.tagMode == TagMode.UNTAG,
                        onClick = { vm.setTagMode(TagMode.UNTAG) },
                        label = { Text("Remove tag") }
                    )
                }

                // Search bar
                OutlinedTextField(
                    value = s.searchQuery,
                    onValueChange = { vm.setSearchQuery(it) },
                    placeholder = { Text("Search") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Filter chips
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = s.filterMode == FilterMode.NON_PLAY,
                        onClick = { vm.setFilterMode(FilterMode.NON_PLAY) },
                        label = { Text("Non-Play") }
                    )
                    FilterChip(
                        selected = s.filterMode == FilterMode.ALL,
                        onClick = { vm.setFilterMode(FilterMode.ALL) },
                        label = { Text("All") }
                    )
                    FilterChip(
                        selected = s.filterMode == FilterMode.SYSTEM,
                        onClick = { vm.setFilterMode(FilterMode.SYSTEM) },
                        label = { Text("System") }
                    )
                }

                val visibleApps = s.apps.filter { app ->
                    val matchesFilter = when (s.filterMode) {
                        FilterMode.ALL -> true
                        FilterMode.NON_PLAY -> app.installerPackage != "com.android.vending"
                        FilterMode.SYSTEM -> app.isSystemApp
                    }
                    val matchesSearch = s.searchQuery.isBlank() ||
                        app.label.contains(s.searchQuery, ignoreCase = true) ||
                        app.packageName.contains(s.searchQuery, ignoreCase = true)
                    matchesFilter && matchesSearch
                }

                // Select all / clear / refresh row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { vm.selectAll(visibleApps) }) { Text("Select all") }
                    TextButton(onClick = { vm.clearSelection() }) { Text("Clear") }
                    TextButton(onClick = { vm.load(context) }) { Text("Refresh") }
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${visibleApps.size} apps",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Action button
                if (!s.isTagging) {
                    Button(
                        onClick = { showConfirm = true },
                        enabled = s.selected.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (s.tagMode == TagMode.TAG)
                                "Tag ${s.selected.size} app(s) as Play Store"
                            else
                                "Remove tag from ${s.selected.size} app(s)"
                        )
                    }
                }

                // Done summary
                if (s.done) {
                    Text(
                        if (s.tagMode == TagMode.TAG)
                            "Done — ${s.doneCount} app(s) tagged as Play Store."
                        else
                            "Done — tag removed from ${s.doneCount} app(s).",
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                // Progress + log
                if (s.isTagging) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Processing ${s.progress}/${s.total}: ${s.currentApp}")
                    }
                }

                if (s.log.isNotEmpty()) {
                    LogPanel(log = s.log)
                }

                // App list
                visibleApps.forEach { app ->
                    AppRow(
                        app = app,
                        selected = app.packageName in s.selected,
                        enabled = !s.isTagging,
                        onClick = { vm.toggleSelection(app.packageName) }
                    )
                }
            }
        }
    }

    // Confirm dialog
    if (showConfirm) {
        val s = state as? TaggerUiState.Ready
        if (s != null) {
            AlertDialog(
                onDismissRequest = { showConfirm = false },
                title = {
                    Text(if (s.tagMode == TagMode.TAG) "Tag apps?" else "Remove tags?")
                },
                text = {
                    Text(
                        if (s.tagMode == TagMode.TAG)
                            "This will reinstall ${s.selected.size} app(s) using pm install -r -i com.android.vending. Apps will briefly disappear and reappear."
                        else
                            "This will reinstall ${s.selected.size} app(s) using pm install -r, clearing their installer record."
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showConfirm = false
                        vm.tagSelected(context)
                    }) { Text("Proceed") }
                },
                dismissButton = {
                    TextButton(onClick = { showConfirm = false }) { Text("Cancel") }
                }
            )
        }
    }
}

@Composable
private fun AppRow(
    app: AppInfo,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = selected,
                onCheckedChange = if (enabled) { _ -> onClick() } else null
            )

            val bitmap = remember(app.packageName) {
                app.icon.toBitmap(40, 40).asImageBitmap()
            }
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.size(40.dp)
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(app.label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Text(
                    app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                SuggestionChip(
                    onClick = {},
                    label = { Text(app.installerLabel, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }
    }
}

@Composable
private fun LogPanel(log: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(400.dp)
                .padding(10.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = log,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
