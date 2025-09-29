package com.ash.mindfulmetrics.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ash.mindfulmetrics.data.model.PhotoFolder
import com.ash.mindfulmetrics.data.model.SmsPattern
import com.ash.mindfulmetrics.viewmodel.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBackClick: () -> Unit,
    settingsViewModel: SettingsViewModel = viewModel()
) {
    val smsPatterns by settingsViewModel.smsPatterns.collectAsState()
    val photoFolders by settingsViewModel.photoFolders.collectAsState()
    val showAddPatternDialog by settingsViewModel.showAddPatternDialog.collectAsState()
    val showAddFolderDialog by settingsViewModel.showAddFolderDialog.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // SMS Patterns Section
            item {
                SectionHeader(
                    title = "SMS Spending Patterns",
                    subtitle = "Configure which SMS messages to track for spending",
                    onAddClick = { settingsViewModel.showAddPatternDialog() }
                )
            }

            items(smsPatterns) { pattern ->
                SmsPatternCard(
                    pattern = pattern,
                    onToggle = { settingsViewModel.toggleSmsPatternEnabled(pattern) },
                    onDelete = { settingsViewModel.deleteSmsPattern(pattern) }
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }

            // Photo Folders Section
            item {
                SectionHeader(
                    title = "Photo Folders",
                    subtitle = "Select which folders to monitor for new images",
                    onAddClick = { settingsViewModel.showAddFolderDialog() }
                )
            }

            items(photoFolders) { folder ->
                PhotoFolderCard(
                    folder = folder,
                    onToggle = { settingsViewModel.togglePhotoFolderEnabled(folder) },
                    onDelete = { settingsViewModel.deletePhotoFolder(folder) }
                )
            }
        }
    }

    // Add Pattern Dialog
    if (showAddPatternDialog) {
        AddPatternDialog(
            onDismiss = { settingsViewModel.hideAddPatternDialog() },
            onAdd = { name, pattern, description ->
                settingsViewModel.addSmsPattern(name, pattern, description)
                settingsViewModel.hideAddPatternDialog()
            }
        )
    }

    // Add Folder Dialog
    if (showAddFolderDialog) {
        AddFolderDialog(
            onDismiss = { settingsViewModel.hideAddFolderDialog() },
            onAdd = { path, name ->
                settingsViewModel.addPhotoFolder(path, name)
                settingsViewModel.hideAddFolderDialog()
            }
        )
    }
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String,
    onAddClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FloatingActionButton(
                onClick = onAddClick,
                modifier = Modifier.size(40.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add")
            }
        }
    }
}

@Composable
private fun SmsPatternCard(
    pattern: SmsPattern,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pattern.name,
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (pattern.description.isNotEmpty()) {
                        Text(
                            text = pattern.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = pattern.isEnabled,
                        onCheckedChange = { onToggle() }
                    )
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Text(
                text = "Pattern: ${pattern.pattern}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun PhotoFolderCard(
    folder: PhotoFolder,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.displayName,
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = folder.folderPath,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = folder.isEnabled,
                    onCheckedChange = { onToggle() }
                )
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun AddPatternDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var pattern by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Add SMS Pattern",
                    style = MaterialTheme.typography.titleMedium
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Pattern Name") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = pattern,
                    onValueChange = { pattern = it },
                    label = { Text("Regex Pattern") },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(".*spent.*([\\d,]+\\.\\d{2}).*") }
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    TextButton(
                        onClick = {
                            if (name.isNotEmpty() && pattern.isNotEmpty()) {
                                onAdd(name, pattern, description)
                            }
                        },
                        enabled = name.isNotEmpty() && pattern.isNotEmpty()
                    ) {
                        Text("Add")
                    }
                }
            }
        }
    }
}

@Composable
private fun AddFolderDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String) -> Unit
) {
    var folderPath by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Add Photo Folder",
                    style = MaterialTheme.typography.titleMedium
                )

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name") },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Camera Photos") }
                )

                OutlinedTextField(
                    value = folderPath,
                    onValueChange = { folderPath = it },
                    label = { Text("Folder Path") },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("/Pictures/Camera") }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    TextButton(
                        onClick = {
                            if (displayName.isNotEmpty() && folderPath.isNotEmpty()) {
                                onAdd(folderPath, displayName)
                            }
                        },
                        enabled = displayName.isNotEmpty() && folderPath.isNotEmpty()
                    ) {
                        Text("Add")
                    }
                }
            }
        }
    }
}