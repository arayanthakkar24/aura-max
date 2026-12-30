package com.aura.assistant.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.assistant.ai.ProviderKind
import com.aura.assistant.assistant.RoleAssistantHelper
import com.aura.assistant.automation.CommandRunner
import com.aura.assistant.automation.PilotService
import com.aura.assistant.core.AuraIdentity
import com.aura.assistant.notifications.AuraNotificationListener
import com.aura.assistant.overlay.FloatingOrbService
import com.aura.assistant.ui.AuraViewModel
import com.aura.assistant.ui.components.GlassCard
import com.aura.assistant.ui.components.StatusPill
import com.aura.assistant.ui.theme.AuraColors
import com.aura.assistant.voice.WakeWordService

@Composable
fun SettingsScreen(
    vm: AuraViewModel,
    onRequestAssistantRole: () -> Unit,
    onRequestMicForWakeWord: () -> Unit,
) {
    val context = LocalContext.current
    val updateAvailable by vm.availableUpdate.collectAsState()
    val updateStatus by vm.updateStatus.collectAsState()

    var selectedProvider by remember { mutableStateOf(vm.prefs.selectedProviderId) }
    var voiceLang by remember { mutableStateOf(vm.prefs.voiceLanguage) }
    var voiceMale by remember { mutableStateOf(vm.prefs.voiceMale) }
    var voiceRate by remember { mutableFloatStateOf(vm.prefs.voiceRate) }
    var autoSpeak by remember { mutableStateOf(vm.prefs.autoSpeakReplies) }
    var wakeEnabled by remember { mutableStateOf(WakeWordService.isRunning) }
    var orbEnabled by remember { mutableStateOf(FloatingOrbService.isRunning) }
    var ollamaUrl by remember { mutableStateOf(vm.prefs.ollamaBaseUrl) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Settings", color = AuraColors.CyanGlow, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text("Aura v${AuraIdentity.VERSION_TAG} • ${AuraIdentity.PACKAGE_ID}", color = AuraColors.MutedText, fontSize = 11.sp)
        }

        // Default Assistant, Overlay & Permissions
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("System Integration & Permissions", color = AuraColors.IceText, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                PermissionRow(
                    title = "Default Assistant (ROLE_ASSISTANT)",
                    status = if (RoleAssistantHelper.isDefaultAssistant(context)) "Active" else "Not Set",
                    actionLabel = "Set",
                    onClick = onRequestAssistantRole,
                )
                PermissionRow(
                    title = "Screen Assist (Accessibility)",
                    status = if (PilotService.on != null) "Ready" else "Off",
                    actionLabel = "Open",
                    onClick = { CommandRunner.openSettingsPage(context, "accessibility") },
                )
                PermissionRow(
                    title = "Notification Intelligence",
                    status = if (AuraNotificationListener.isConnected) "Active" else "Off",
                    actionLabel = "Open",
                    onClick = { CommandRunner.openSettingsPage(context, "notifications") },
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Floating Electric-Blue Orb", color = AuraColors.IceText, fontSize = 13.sp)
                    Switch(
                        checked = orbEnabled,
                        onCheckedChange = { enable ->
                            if (enable && !Settings.canDrawOverlays(context)) {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}"),
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            } else {
                                orbEnabled = enable
                                vm.prefs.orbEnabled = enable
                                if (enable) FloatingOrbService.start(context) else FloatingOrbService.stop(context)
                            }
                        },
                    )
                }
            }
        }

        // Voice & Wake Word
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Voice & Wake Word", color = AuraColors.IceText, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (lang in listOf("en-IN", "hi-IN", "en-US")) {
                        OutlinedButton(onClick = { voiceLang = lang; vm.prefs.voiceLanguage = lang }) {
                            Text(lang, color = if (voiceLang == lang) AuraColors.CyanGlow else AuraColors.MutedText, fontSize = 12.sp)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Male Voice Preference", color = AuraColors.IceText, fontSize = 13.sp)
                    Switch(checked = voiceMale, onCheckedChange = { voiceMale = it; vm.prefs.voiceMale = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Auto-Speak Replies", color = AuraColors.IceText, fontSize = 13.sp)
                    Switch(checked = autoSpeak, onCheckedChange = { autoSpeak = it; vm.prefs.autoSpeakReplies = it })
                }
                Text("Speech Rate: ${"%.2f".format(voiceRate)}x", color = AuraColors.MutedText, fontSize = 12.sp)
                Slider(
                    value = voiceRate,
                    onValueChange = { voiceRate = it; vm.prefs.voiceRate = it },
                    valueRange = 0.6f..1.6f,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("\"Hey Aura\" Wake Word (Opt-in)", color = AuraColors.IceText, fontSize = 13.sp)
                        Text(
                            "Uses a visible foreground mic service; OEM battery killers may pause it.",
                            color = AuraColors.MutedText,
                            fontSize = 10.sp,
                        )
                    }
                    Switch(
                        checked = wakeEnabled,
                        onCheckedChange = { enable ->
                            wakeEnabled = enable
                            vm.prefs.wakeWordEnabled = enable
                            if (enable) onRequestMicForWakeWord() else WakeWordService.stop(context)
                        },
                    )
                }
            }
        }

        // AI Providers & Keystore Vault
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("AI Providers (Android Keystore Vault)", color = AuraColors.IceText, fontWeight = FontWeight.Medium)
                Text(
                    "Keys are encrypted with AES-256-GCM in Android Keystore and excluded from backups.",
                    color = AuraColors.MutedText,
                    fontSize = 11.sp,
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = ollamaUrl,
                    onValueChange = { ollamaUrl = it; vm.prefs.ollamaBaseUrl = it },
                    label = { Text("Ollama URL (local/LAN)", fontSize = 11.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                for (kind in ProviderKind.entries.filter { it.requiresKey }) {
                    ProviderKeyEditor(
                        kind = kind,
                        currentPreview = vm.vault.maskedPreview(kind.id),
                        initialModel = vm.prefs.getModelOverride(kind.id).ifBlank { kind.defaultModel },
                        isPreferred = selectedProvider == kind.id,
                        onSetPreferred = { selectedProvider = kind.id; vm.prefs.selectedProviderId = kind.id },
                        onSave = { key, model -> vm.saveProviderKey(kind, key, model) },
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        // Updates & Attribution
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Updates (GitHub Releases)", color = AuraColors.IceText, fontWeight = FontWeight.Medium)
                Text("Repo: ${vm.prefs.githubRepo}", color = AuraColors.MutedText, fontSize = 11.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.checkForUpdates() }) { Text("Check Updates") }
                    if (updateAvailable != null) {
                        OutlinedButton(onClick = { vm.installAvailableUpdate() }) {
                            Text("Update ${updateAvailable!!.tagName}", color = AuraColors.CyanGlow)
                        }
                    }
                }
                if (updateStatus.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(updateStatus, color = AuraColors.CyanGlow, fontSize = 12.sp)
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Privacy & Open-Source Attribution", color = AuraColors.IceText, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Aura (com.aura.assistant) — Apache-2.0. Includes adapted components from OpenUltron (Apache-2.0), OpenJarvis (Apache-2.0, Stanford Hazy Research), OpenPhoneUse (MIT), and Vikas Kashyap (PR #83). Zero analytics or telemetry.",
                    color = AuraColors.MutedText,
                    fontSize = 11.sp,
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(title: String, status: String, actionLabel: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, color = AuraColors.IceText, fontSize = 12.sp, modifier = Modifier.weight(1f))
        StatusPill(status, if (status == "Active" || status == "Ready") AuraColors.Success else AuraColors.Warning)
        Spacer(Modifier.padding(4.dp))
        OutlinedButton(onClick = onClick) { Text(actionLabel, fontSize = 11.sp) }
    }
}

@Composable
private fun ProviderKeyEditor(
    kind: ProviderKind,
    currentPreview: String,
    initialModel: String,
    isPreferred: Boolean,
    onSetPreferred: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var keyDraft by remember { mutableStateOf("") }
    var modelDraft by remember { mutableStateOf(initialModel) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${kind.displayName} ($currentPreview)", color = AuraColors.IceText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            OutlinedButton(onClick = onSetPreferred) {
                Text(if (isPreferred) "Preferred" else "Use First", fontSize = 10.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = keyDraft,
                onValueChange = { keyDraft = it },
                placeholder = { Text("Paste API key", fontSize = 11.sp) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = modelDraft,
                onValueChange = { modelDraft = it },
                placeholder = { Text("Model", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = { onSave(keyDraft, modelDraft); keyDraft = "" }) { Text("Save", fontSize = 11.sp) }
        }
    }
}
