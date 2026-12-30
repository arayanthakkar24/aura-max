package com.aura.assistant.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.assistant.automation.PilotService
import com.aura.assistant.notifications.AuraNotificationListener
import com.aura.assistant.tasks.TaskStatus
import com.aura.assistant.ui.AuraViewModel
import com.aura.assistant.ui.components.GlassCard
import com.aura.assistant.ui.components.StatusPill
import com.aura.assistant.ui.theme.AuraColors

@Composable
fun TasksScreen(vm: AuraViewModel) {
    val tasks by vm.tasks.collectAsState()
    val notifications by vm.notifications.collectAsState()
    var title by remember { mutableStateOf("") }
    var instruction by remember { mutableStateOf("") }
    var statusNote by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Tasks & Automation", color = AuraColors.CyanGlow, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)

        // Screen Assist & Notification Intelligence summary
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("Screen Intelligence & Notifications", color = AuraColors.IceText, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { statusNote = vm.toggleShowNumbers() }) {
                    Text(if (PilotService.on != null) "Show Numbers" else "Accessibility Off")
                }
                OutlinedButton(onClick = { statusNote = vm.summarizeNotifications() }) {
                    Text("Summarize (${notifications.size})", color = AuraColors.CyanGlow)
                }
            }
            if (statusNote.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(statusNote, color = AuraColors.MutedText, fontSize = 12.sp)
            }
            if (AuraNotificationListener.isConnected && notifications.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Latest: ${notifications.first().appName} — ${notifications.first().title}",
                    color = AuraColors.IceText,
                    fontSize = 11.sp,
                    maxLines = 2,
                )
            }
        }

        // Queue a new WorkManager background task
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("New Background AI Task", color = AuraColors.IceText, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = { Text("Task title", fontSize = 12.sp) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = instruction,
                onValueChange = { instruction = it },
                placeholder = { Text("What should Aura research or draft?", fontSize = 12.sp) },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 2,
            )
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = {
                    if (instruction.isNotBlank()) {
                        vm.createTask(title.ifBlank { "Aura Task" }, instruction)
                        title = ""
                        instruction = ""
                    }
                },
            ) { Text("Queue Task") }
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tasks, key = { it.id }) { task ->
                val pillColor = when (task.status) {
                    TaskStatus.COMPLETED -> AuraColors.Success
                    TaskStatus.RUNNING, TaskStatus.QUEUED -> AuraColors.CyanGlow
                    TaskStatus.INTERRUPTED -> AuraColors.Warning
                    else -> AuraColors.Error
                }
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(task.title, color = AuraColors.IceText, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        StatusPill(task.status.name, pillColor)
                    }
                    if (task.progress in 1..99) {
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(progress = { task.progress / 100f }, modifier = Modifier.fillMaxWidth())
                    }
                    if (task.resultSummary.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(task.resultSummary, color = AuraColors.MutedText, fontSize = 12.sp, maxLines = 4)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (task.status == TaskStatus.INTERRUPTED || task.status == TaskStatus.FAILED) {
                            TextButton(onClick = { vm.resumeTask(task.id) }) { Text("Resume", color = AuraColors.CyanGlow) }
                        }
                        if (task.status == TaskStatus.QUEUED || task.status == TaskStatus.RUNNING) {
                            TextButton(onClick = { vm.cancelTask(task.id) }) { Text("Cancel", color = AuraColors.Warning) }
                        }
                        TextButton(onClick = { vm.deleteTask(task.id) }) { Text("Remove", color = AuraColors.MutedText) }
                    }
                }
            }
        }
    }
}
