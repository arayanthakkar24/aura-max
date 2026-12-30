package com.aura.assistant.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.assistant.ai.ChatMessage
import com.aura.assistant.ai.ChatRole
import com.aura.assistant.ui.AuraViewModel
import com.aura.assistant.ui.components.AuraOrb
import com.aura.assistant.ui.components.AuraWaveform
import com.aura.assistant.ui.components.GlassCard
import com.aura.assistant.ui.components.StatusPill
import com.aura.assistant.ui.theme.AuraColors
import com.aura.assistant.voice.VoiceState

@Composable
fun HomeScreen(
    vm: AuraViewModel,
    onRequestMic: () -> Unit,
) {
    val messages by vm.messages.collectAsState()
    val voiceState by vm.voiceState.collectAsState()
    val rms by vm.rmsLevel.collectAsState()
    val partial by vm.partialTranscript.collectAsState()
    val voiceStatus by vm.voiceStatus.collectAsState()
    val isGenerating by vm.isGenerating.collectAsState()
    val pending by vm.pendingApproval.collectAsState()
    val banner by vm.statusBanner.collectAsState()

    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    pending?.let { approval ->
        AlertDialog(
            onDismissRequest = { vm.rejectPending() },
            containerColor = AuraColors.Midnight,
            title = { Text("Confirm Aura Action", color = AuraColors.IceText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Tool: ${approval.proposal.tool}", color = AuraColors.CyanGlow, fontWeight = FontWeight.Medium)
                    Text("Params: ${approval.proposal.paramsSummary}", color = AuraColors.IceText, fontSize = 13.sp)
                    Text(approval.reason, color = AuraColors.MutedText, fontSize = 12.sp)
                    Text("Hash: ${approval.proposal.actionHash()}", color = AuraColors.MutedText, fontSize = 11.sp)
                }
            },
            confirmButton = {
                Button(onClick = { vm.approvePending() }) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { vm.rejectPending() }) { Text("Cancel", color = AuraColors.MutedText) }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        // Header bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("AURA", color = AuraColors.CyanGlow, fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Text("Personal Intelligence", color = AuraColors.MutedText, fontSize = 11.sp)
            }
            StatusPill(
                label = when (voiceState) {
                    VoiceState.LISTENING -> "Listening"
                    VoiceState.PROCESSING -> "Thinking"
                    VoiceState.SPEAKING -> "Speaking"
                    VoiceState.INTERRUPTED -> "Interrupted"
                    else -> if (isGenerating) "Responding" else "Ready"
                },
                color = if (voiceState == VoiceState.LISTENING || voiceState == VoiceState.SPEAKING) AuraColors.CyanGlow else AuraColors.ElectricBlue,
            )
        }

        // Central electric-blue Aura core
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AuraOrb(
                state = voiceState,
                rmsLevel = rms,
                size = 136.dp,
                onClick = {
                    if (voiceState == VoiceState.LISTENING || voiceState == VoiceState.SPEAKING || isGenerating) {
                        vm.stopAll()
                    } else {
                        onRequestMic()
                    }
                },
            )
            AuraWaveform(
                active = voiceState == VoiceState.LISTENING || voiceState == VoiceState.SPEAKING,
                level = rms,
                modifier = Modifier
                    .fillMaxWidth(0.65f)
                    .height(26.dp),
            )
            val sub = partial.ifBlank { voiceStatus.ifBlank { "Tap the orb to speak or type below" } }
            Text(sub, color = AuraColors.MutedText, fontSize = 12.sp, maxLines = 2)
        }

        if (banner.isNotBlank()) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                borderColor = AuraColors.CyanGlow.copy(alpha = 0.55f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(banner, color = AuraColors.IceText, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.clearBanner() }) { Text("Dismiss", color = AuraColors.CyanGlow) }
                }
            }
        }

        // Conversation list
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 8.dp),
        ) {
            items(messages, key = { it.id }) { msg ->
                ChatBubble(msg)
            }
        }

        // Input dock
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Ask Aura anything…", color = AuraColors.MutedText, fontSize = 13.sp) },
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AuraColors.CyanGlow,
                        unfocusedBorderColor = AuraColors.GlassBorderSubtle,
                        focusedTextColor = AuraColors.IceText,
                        unfocusedTextColor = AuraColors.IceText,
                    ),
                    shape = RoundedCornerShape(14.dp),
                )
                Spacer(Modifier.width(6.dp))
                if (isGenerating || voiceState == VoiceState.LISTENING || voiceState == VoiceState.SPEAKING) {
                    IconButton(onClick = { vm.stopAll() }) {
                        Icon(Icons.Rounded.Stop, contentDescription = "Stop", tint = AuraColors.Warning, modifier = Modifier.size(26.dp))
                    }
                } else {
                    IconButton(onClick = onRequestMic) {
                        Icon(Icons.Rounded.Mic, contentDescription = "Voice", tint = AuraColors.CyanGlow, modifier = Modifier.size(26.dp))
                    }
                }
                Button(
                    onClick = {
                        if (draft.isNotBlank()) {
                            vm.sendMessage(draft)
                            draft = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AuraColors.ElectricBlue, contentColor = AuraColors.Obsidian),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(msg: ChatMessage) {
    val isUser = msg.role == ChatRole.USER
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(if (isUser) 0.84f else 0.94f),
            borderColor = if (isUser) AuraColors.IndigoAccent.copy(alpha = 0.6f) else AuraColors.GlassBorder,
        ) {
            if (!isUser && !msg.providerUsed.isNullOrBlank()) {
                Text(msg.providerUsed, color = AuraColors.CyanGlow, fontSize = 10.sp)
                Spacer(Modifier.height(2.dp))
            }
            Text(
                text = msg.text.ifBlank { "Thinking…" },
                color = if (isUser) Color(0xFFF0F7FF) else AuraColors.IceText,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        }
    }
}
