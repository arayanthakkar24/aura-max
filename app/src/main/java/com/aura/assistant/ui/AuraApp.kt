package com.aura.assistant.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.aura.assistant.ui.components.AuraBackground
import com.aura.assistant.ui.screens.HomeScreen
import com.aura.assistant.ui.screens.MemoryScreen
import com.aura.assistant.ui.screens.SettingsScreen
import com.aura.assistant.ui.screens.TasksScreen
import com.aura.assistant.ui.theme.AuraColors

@Composable
fun AuraApp(
    vm: AuraViewModel,
    initialTab: Int = 0,
    onRequestMic: () -> Unit,
    onRequestAssistantRole: () -> Unit,
    onRequestMicForWakeWord: () -> Unit,
) {
    var tab by remember(initialTab) { mutableIntStateOf(initialTab) }
    val items = listOf(
        "Aura" to Icons.Rounded.AutoAwesome,
        "Memory" to Icons.Rounded.Memory,
        "Tasks" to Icons.Rounded.TaskAlt,
        "Settings" to Icons.Rounded.Settings,
    )

    AuraBackground {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                NavigationBar(containerColor = AuraColors.Midnight.copy(alpha = 0.94f)) {
                    items.forEachIndexed { index, (label, icon) ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = AuraColors.CyanGlow,
                                selectedTextColor = AuraColors.CyanGlow,
                                unselectedIconColor = AuraColors.MutedText,
                                unselectedTextColor = AuraColors.MutedText,
                                indicatorColor = AuraColors.ElectricBlue.copy(alpha = 0.2f),
                            ),
                        )
                    }
                }
            },
        ) { inner ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner),
            ) {
                when (tab) {
                    0 -> HomeScreen(vm = vm, onRequestMic = onRequestMic)
                    1 -> MemoryScreen(vm = vm)
                    2 -> TasksScreen(vm = vm)
                    else -> SettingsScreen(
                        vm = vm,
                        onRequestAssistantRole = onRequestAssistantRole,
                        onRequestMicForWakeWord = onRequestMicForWakeWord,
                    )
                }
            }
        }
    }
}
