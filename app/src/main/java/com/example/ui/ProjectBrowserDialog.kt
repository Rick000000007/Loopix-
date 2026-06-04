package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.project.ProjectEngine
import com.example.ui.theme.LoopixTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProjectBrowserDialog(
    projectEngine: ProjectEngine,
    onDismiss: () -> Unit,
    onLoadProject: (File) -> Unit
) {
    var projects by remember { mutableStateOf<List<File>>(emptyList()) }
    
    LaunchedEffect(Unit) {
        val allFiles = projectEngine.projectsDir.listFiles()?.toList() ?: emptyList()
        projects = allFiles.filter { it.extension == "lxp" && !it.name.contains(".v") && it.name != "autosave.lxp" }
            .sortedByDescending { it.lastModified() }
    }
    
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Project Browser", color = LoopixTheme.colors.brand) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().height(400.dp)) {
                if (projects.isEmpty()) {
                    Text("No projects found.", color = LoopixTheme.colors.textSecondary)
                } else {
                    LazyColumn {
                        items(projects) { file ->
                            ProjectItem(
                                file = file,
                                onClick = { onLoadProject(file) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = LoopixTheme.colors.textSecondary)
            }
        },
        containerColor = LoopixTheme.colors.surfaceHeader
    )
}

@Composable
fun ProjectItem(file: File, onClick: () -> Unit) {
    val formatter = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault())
    val dateString = formatter.format(Date(file.lastModified()))
    
    var trackCount by remember { mutableStateOf(0) }
    var duration by remember { mutableStateOf(0.0) }
    
    LaunchedEffect(file) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                // Just rudimentary parsing to not load entire gson model if possible, 
                // but since these are small, we can just let Gson do it
                val json = file.readText()
                val temp = com.google.gson.Gson().fromJson(json, com.example.arrangement.DawProject::class.java)
                trackCount = temp.tracks.size
                
                // Approximate duration based on latest clip endBeat
                var maxBeat = 0.0
                temp.tracks.forEach { t ->
                    t.clips.forEach { c ->
                        if (c.endBeat > maxBeat) {
                            maxBeat = c.endBeat
                        }
                    }
                }
                duration = maxBeat
            } catch (e: Exception) {}
        }
    }
    
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(file.nameWithoutExtension, color = LoopixTheme.colors.textPrimary, style = MaterialTheme.typography.titleMedium)
            Text(dateString, color = LoopixTheme.colors.textSecondary, style = MaterialTheme.typography.bodySmall)
        }
        Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
            Text("$trackCount tracks", color = LoopixTheme.colors.brand, style = MaterialTheme.typography.bodySmall)
            Text("${String.format("%.1f", duration)} beats", color = LoopixTheme.colors.textSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}
