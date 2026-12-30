package com.aura.assistant.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.assistant.memory.MemoryCategory
import com.aura.assistant.ui.AuraViewModel
import com.aura.assistant.ui.components.GlassCard
import com.aura.assistant.ui.theme.AuraColors

@Composable
fun MemoryScreen(vm: AuraViewModel) {
    val context = LocalContext.current
    val memories by vm.memories.collectAsState()
    var enabled by remember { mutableStateOf(vm.prefs.memoryEnabled) }
    var search by remember { mutableStateOf("") }
    var newText by remember { mutableStateOf("") }
    var selectedCat by remember { mutableStateOf<MemoryCategory?>(null) }
    var note by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Memory Dashboard", color = AuraColors.CyanGlow, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Local SQLite + FTS4 memory injects user-controlled context into prompts. It does not retrain the base AI model.",
            color = AuraColors.MutedText,
            fontSize = 11.sp,
        )

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Enable Persistent Memory", color = AuraColors.IceText, fontSize = 14.sp)
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        vm.prefs.memoryEnabled = it
                    },
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    val json = vm.exportMemoriesJson()
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Aura Memories", json))
                    note = "Exported ${memories.size} memories as JSON to clipboard."
                }) { Text("Export JSON", color = AuraColors.CyanGlow) }
                TextButton(onClick = {
                    vm.clearAllMemories()
                    note = "All memories cleared."
                }) { Text("Clear All", color = AuraColors.Error) }
            }
            if (note.isNotBlank()) Text(note, color = AuraColors.CyanGlow, fontSize = 11.sp)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = newText,
                onValueChange = { newText = it },
                placeholder = { Text("Add a preference, fact, or correction…", fontSize = 12.sp) },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            Button(onClick = {
                if (newText.isNotBlank()) {
                    vm.addMemory(selectedCat ?: MemoryCategory.PREFERENCE, newText)
                    newText = ""
                }
            }) { Text("Save") }
        }

        OutlinedTextField(
            value = search,
            onValueChange = {
                search = it
                vm.refreshMemories(query = it, category = selectedCat)
            },
            placeholder = { Text("Search memories…", fontSize = 12.sp) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = selectedCat == null,
                onClick = { selectedCat = null; vm.refreshMemories(search, null) },
                label = { Text("All", fontSize = 11.sp) },
            )
            for (cat in listOf(MemoryCategory.PREFERENCE, MemoryCategory.FACT, MemoryCategory.CORRECTION)) {
                FilterChip(
                    selected = selectedCat == cat,
                    onClick = { selectedCat = cat; vm.refreshMemories(search, cat) },
                    label = { Text(cat.label.substringBefore(" "), fontSize = 11.sp) },
                )
            }
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(memories, key = { it.id }) { m ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.category.label, color = AuraColors.CyanGlow, fontSize = 10.sp)
                            Text(m.content, color = AuraColors.IceText, fontSize = 13.sp)
                        }
                        IconButton(onClick = { vm.deleteMemory(m.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = AuraColors.MutedText)
                        }
                    }
                }
            }
        }
    }
}
