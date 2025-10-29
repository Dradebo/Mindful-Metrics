package com.ash.mindfulmetrics.ui.onboarding

import android.os.Environment
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ash.mindfulmetrics.data.model.TrackedFolder
import com.ash.mindfulmetrics.ui.theme.MindfulPrimary
import com.ash.mindfulmetrics.viewmodel.OnboardingViewModel
import java.io.File

data class PhotoFolder(
    val path: String,
    val displayName: String,
    val fileCount: Int
)

@Composable
fun FolderSelectionScreen(
    onNext: () -> Unit,
    onboardingViewModel: OnboardingViewModel = viewModel()
) {
    var photoFolders by remember { mutableStateOf<List<PhotoFolder>>(emptyList()) }
    var selectedFolders by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isLoading by remember { mutableStateOf(true) }

    // Scan for photo folders comprehensively
    LaunchedEffect(Unit) {
        val folders = mutableListOf<PhotoFolder>()

        fun scanDirectory(directory: File, maxDepth: Int = 2, currentDepth: Int = 0) {
            if (currentDepth > maxDepth || !directory.exists() || !directory.isDirectory) return

            try {
                val imageFiles = directory.listFiles { file ->
                    file.isFile && file.name.lowercase().let {
                        it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".png") ||
                        it.endsWith(".gif") || it.endsWith(".bmp") || it.endsWith(".webp") ||
                        it.endsWith(".heic") || it.endsWith(".heif")
                    }
                }?.size ?: 0

                if (imageFiles > 0) {
                    folders.add(
                        PhotoFolder(
                            path = directory.absolutePath,
                            displayName = if (currentDepth == 0) directory.name else "${directory.parentFile?.name}/${directory.name}",
                            fileCount = imageFiles
                        )
                    )
                }

                // Recursively scan subdirectories
                directory.listFiles { file -> file.isDirectory }?.forEach { subDir ->
                    scanDirectory(subDir, maxDepth, currentDepth + 1)
                }
            } catch (e: SecurityException) {
                // Skip directories we don't have permission to access
            }
        }

        // Scan major directories
        val rootDirs = listOf(
            File(Environment.getExternalStorageDirectory(), "DCIM"),
            File(Environment.getExternalStorageDirectory(), "Pictures"),
            File(Environment.getExternalStorageDirectory(), "Download"),
            File(Environment.getExternalStorageDirectory(), "Downloads"),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM)
        ).filterNotNull()

        rootDirs.forEach { dir ->
            scanDirectory(dir)
        }

        // Remove duplicates and sort by file count
        photoFolders = folders.distinctBy { it.path }.sortedByDescending { it.fileCount }

        // Pre-select folders with significant image counts (more than 5 images)
        selectedFolders = folders.filter { it.fileCount > 5 }.map { it.path }.toSet()

        isLoading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Text(
            text = "Select Photo Folders",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Choose which folders to monitor for new photos. We'll track your daily image collection patterns and provide insights.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "${selectedFolders.size} folders selected",
            style = MaterialTheme.typography.bodyMedium,
            color = MindfulPrimary,
            fontWeight = FontWeight.Medium
        )

        Spacer(modifier = Modifier.height(24.dp))

        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (photoFolders.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "No photos",
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No Photo Folders Found",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "We couldn't find any folders with photos. You can skip this step and add folders later in settings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(photoFolders) { folder ->
                    FolderSelectionCard(
                        folder = folder,
                        isSelected = selectedFolders.contains(folder.path),
                        onToggle = {
                            selectedFolders = if (selectedFolders.contains(folder.path)) {
                                selectedFolders - folder.path
                            } else {
                                selectedFolders + folder.path
                            }
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            OutlinedButton(
                onClick = { /* Handle back */ },
                modifier = Modifier.weight(1f)
            ) {
                Text("Back")
            }

            Spacer(modifier = Modifier.width(12.dp))

            Button(
                onClick = {
                    // Save selected folders
                    selectedFolders.forEach { folderPath ->
                        val folder = photoFolders.find { it.path == folderPath }
                        folder?.let {
                            onboardingViewModel.addTrackedFolder(
                                TrackedFolder(
                                    folderPath = it.path,
                                    displayName = it.displayName
                                )
                            )
                        }
                    }
                    onboardingViewModel.completeOnboarding()
                    onNext()
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Complete Setup")
            }
        }
    }
}

@Composable
private fun FolderSelectionCard(
    folder: PhotoFolder,
    isSelected: Boolean,
    onToggle: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() },
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MindfulPrimary.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface
        ),
        border = if (isSelected) {
            androidx.compose.foundation.BorderStroke(2.dp, MindfulPrimary)
        } else null
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = folder.displayName,
                modifier = Modifier.size(48.dp),
                tint = MindfulPrimary
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "${folder.fileCount} images • ${folder.path}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = MindfulPrimary
                )
            )
        }
    }
}