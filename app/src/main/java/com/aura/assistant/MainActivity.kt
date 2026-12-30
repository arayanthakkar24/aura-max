package com.aura.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.mutableIntStateOf
import androidx.core.content.ContextCompat
import com.aura.assistant.assistant.RoleAssistantHelper
import com.aura.assistant.overlay.FloatingOrbService
import com.aura.assistant.ui.AuraApp
import com.aura.assistant.ui.AuraViewModel
import com.aura.assistant.ui.theme.AuraTheme
import com.aura.assistant.voice.WakeWordService

class MainActivity : ComponentActivity() {
    private val vm: AuraViewModel by viewModels()
    private val initialTab = mutableIntStateOf(0)
    private var pendingWakeStart = false

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            if (pendingWakeStart) {
                pendingWakeStart = false
                WakeWordService.start(this)
            } else {
                vm.startVoiceInput()
            }
        } else {
            pendingWakeStart = false
        }
    }

    private val assistantRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
        }
        handleIncomingIntent(intent)

        setContent {
            AuraTheme {
                AuraApp(
                    vm = vm,
                    initialTab = initialTab.intValue,
                    onRequestMic = { requestMicThenVoice(forWakeWord = false) },
                    onRequestAssistantRole = {
                        assistantRoleLauncher.launch(RoleAssistantHelper.requestIntent(this))
                    },
                    onRequestMicForWakeWord = { requestMicThenVoice(forWakeWord = true) },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_ASSIST,
            FloatingOrbService.ACTION_OPEN_VOICE,
            WakeWordService.ACTION_WAKE_TRIGGER,
            -> {
                initialTab.intValue = 0
                requestMicThenVoice(forWakeWord = false)
            }
            FloatingOrbService.ACTION_OPEN_TASKS -> initialTab.intValue = 2
        }
    }

    private fun requestMicThenVoice(forWakeWord: Boolean) {
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            if (forWakeWord) WakeWordService.start(this) else vm.startVoiceInput()
        } else {
            pendingWakeStart = forWakeWord
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}
