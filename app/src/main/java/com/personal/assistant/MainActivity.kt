package com.personal.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.personal.assistant.update.AppUpdater
import com.personal.assistant.voice.CommandEngine
import com.personal.assistant.voice.SpeakerVerifier
import com.personal.assistant.voice.VoiceAssistantService
import com.personal.assistant.voice.VoiceProfile
import com.personal.assistant.voice.VoiceRepository
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = androidx.compose.material3.darkColorScheme()) {
                NovaApp()
            }
        }
    }
}

@Composable
fun NovaApp() {
    val context = LocalContext.current
    val repo = remember { VoiceRepository(context) }
    val verifier = remember { SpeakerVerifier(repo) }
    val commandEngine = remember { CommandEngine(context) }
    var selectedTab by remember { mutableIntStateOf(0) }

    val permissions = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }.toTypedArray()

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {}

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Mic, contentDescription = "Assistant") },
                    label = { Text("Assistant") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.RecordVoiceOver, contentDescription = "Voices") },
                    label = { Text("Voices") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                    label = { Text("Settings") }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0D111C))
                .padding(padding)
                .padding(16.dp)
        ) {
            when (selectedTab) {
                0 -> AssistantTab(
                    onRequestPermissions = { permLauncher.launch(permissions) },
                    commandEngine = commandEngine
                )
                1 -> VoicesTab(
                    repo = repo,
                    verifier = verifier,
                    onRequestPermissions = { permLauncher.launch(permissions) }
                )
                2 -> SettingsTab(repo = repo)
            }
        }
    }
}

@Composable
fun AssistantTab(onRequestPermissions: () -> Unit, commandEngine: CommandEngine) {
    val context = LocalContext.current
    var serviceRunning by remember { mutableStateOf(VoiceAssistantService.isRunning) }
    var testCommand by remember { mutableStateOf("samayam ethra aayi") }
    var testResult by remember { mutableStateOf("") }

    Text("Nova Personal Assistant", style = MaterialTheme.typography.headlineMedium, color = Color.White)
    Spacer(modifier = Modifier.height(6.dp))
    Text("100% Offline • Speaker-Locked • Lockscreen Ready", color = Color(0xFF94A3B8))
    Spacer(modifier = Modifier.height(16.dp))

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = if (serviceRunning) "Status: Active (Background + Lockscreen)" else "Status: Stopped",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text("Last event: ${VoiceAssistantService.lastStatus}")
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {
                    val hasMic = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!hasMic) {
                        onRequestPermissions()
                        return@Button
                    }
                    val intent = Intent(context, VoiceAssistantService::class.java).apply {
                        action = VoiceAssistantService.ACTION_START
                    }
                    ContextCompat.startForegroundService(context, intent)
                    serviceRunning = true
                }) {
                    Text("Start Assistant")
                }
                OutlinedButton(onClick = {
                    val intent = Intent(context, VoiceAssistantService::class.java).apply {
                        action = VoiceAssistantService.ACTION_STOP
                    }
                    context.startService(intent)
                    serviceRunning = false
                }) {
                    Text("Stop")
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Quick Command Test", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = testCommand,
                onValueChange = { testCommand = it },
                label = { Text("Try: time / battery / torch on / youtube / alarm") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = { testResult = commandEngine.execute(testCommand, "Owner") }) {
                Text("Run Command")
            }
            if (testResult.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(testResult, color = Color(0xFF60A5FA))
            }
        }
    }
}

@Composable
fun VoicesTab(
    repo: VoiceRepository,
    verifier: SpeakerVerifier,
    onRequestPermissions: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var profiles by remember { mutableStateOf(repo.getProfiles()) }
    var newName by remember { mutableStateOf("") }
    var isOwner by remember { mutableStateOf(profiles.isEmpty()) }
    var status by remember { mutableStateOf("Enroll your voice so only authorized voices unlock commands.") }
    var enrolling by remember { mutableStateOf(false) }

    Text("Voice Profiles", style = MaterialTheme.typography.headlineMedium, color = Color.White)
    Spacer(modifier = Modifier.height(8.dp))
    Text(status, color = Color(0xFF94A3B8))
    Spacer(modifier = Modifier.height(12.dp))

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("Voice Name (e.g., Owner, Amma)") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Mark as Owner", modifier = Modifier.weight(1f))
                Switch(checked = isOwner, onCheckedChange = { isOwner = it })
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                enabled = !enrolling && newName.isNotBlank(),
                onClick = {
                    val hasMic = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!hasMic) {
                        onRequestPermissions()
                        return@Button
                    }
                    enrolling = true
                    scope.launch {
                        val samples = mutableListOf<FloatArray>()
                        for (i in 1..3) {
                            status = "Recording sample $i/3... speak clearly for 3 seconds."
                            val pcm = verifier.recordSample(3000L)
                            samples.add(verifier.extractEmbedding(pcm))
                        }
                        val profile = VoiceProfile(
                            id = UUID.randomUUID().toString(),
                            name = newName.trim(),
                            isOwner = isOwner,
                            embedding = verifier.averageEmbeddings(samples)
                        )
                        repo.saveProfile(profile)
                        profiles = repo.getProfiles()
                        newName = ""
                        isOwner = false
                        status = "Saved '${profile.name}' voiceprint offline!"
                        enrolling = false
                    }
                }
            ) {
                Text(if (enrolling) "Recording..." else "Record & Add Voice (3 samples)")
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(profiles, key = { it.id }) { profile ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile.name, style = MaterialTheme.typography.titleMedium)
                        Text(if (profile.isOwner) "Primary Owner" else "Authorized Guest")
                    }
                    IconButton(onClick = {
                        repo.deleteProfile(profile.id)
                        profiles = repo.getProfiles()
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete")
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsTab(repo: VoiceRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var wakeWord by remember { mutableStateOf(repo.wakeWord) }
    var threshold by remember { mutableFloatStateOf(repo.threshold) }
    var autoStart by remember { mutableStateOf(repo.autoStartOnBoot) }
    var updateUrl by remember { mutableStateOf(repo.updateUrl) }
    var updateMessage by remember { mutableStateOf("") }

    Text("Settings", style = MaterialTheme.typography.headlineMedium, color = Color.White)
    Spacer(modifier = Modifier.height(12.dp))

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = wakeWord,
                onValueChange = {
                    wakeWord = it
                    repo.wakeWord = it
                },
                label = { Text("Wake Word") },
                modifier = Modifier.fillMaxWidth()
            )
            Text("Voice Match Strictness: ${(threshold * 100).toInt()}%")
            Slider(
                value = threshold,
                onValueChange = {
                    threshold = it
                    repo.threshold = it
                },
                valueRange = 0.45f..0.95f
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Auto-start on phone boot", modifier = Modifier.weight(1f))
                Switch(checked = autoStart, onCheckedChange = {
                    autoStart = it
                    repo.autoStartOnBoot = it
                })
            }
            OutlinedButton(onClick = {
                val pm = context.getSystemService(PowerManager::class.java)
                if (!pm.isIgnoringBatteryOptimizations(context.packageName)) {
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    context.startActivity(intent)
                }
            }) {
                Text("Disable Battery Optimization (Recommended)")
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Auto-Updates (GitHub Releases JSON)", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = updateUrl,
                onValueChange = {
                    updateUrl = it
                    repo.updateUrl = it
                },
                label = { Text("Update JSON URL") },
                modifier = Modifier.fillMaxWidth()
            )
            Button(onClick = {
                scope.launch {
                    updateMessage = "Checking..."
                    val res = AppUpdater.checkForUpdate(updateUrl, 1)
                    res.onSuccess { info ->
                        if (info == null) {
                            updateMessage = "You are on the latest version (1.0.0)."
                        } else {
                            updateMessage = "Found v${info.versionName} — downloading..."
                            AppUpdater.downloadAndInstall(context, info.apkUrl)
                        }
                    }.onFailure {
                        updateMessage = "Could not check update: ${it.message}"
                    }
                }
            }) {
                Text("Check for Updates")
            }
            if (updateMessage.isNotBlank()) {
                Text(updateMessage, color = Color(0xFF60A5FA))
            }
        }
    }
}
