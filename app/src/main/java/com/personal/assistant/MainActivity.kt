package com.personal.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.personal.assistant.update.AppUpdater
import com.personal.assistant.voice.CommandEngine
import com.personal.assistant.voice.OnlineBrain
import com.personal.assistant.voice.SpeakerVerifier
import com.personal.assistant.voice.VoiceAssistantService
import com.personal.assistant.voice.VoiceProfile
import com.personal.assistant.voice.VoiceRepository
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

private val ObsidianBg = Color(0xFF060812)
private val GlassSurface = Color(0x14FFFFFF)
private val GlassBorder = Color(0x26FFFFFF)
private val NovaViolet = Color(0xFF7C3AED)
private val NovaCyan = Color(0xFF38BDF8)
private val NovaPink = Color(0xFFEC4899)
private val MutedText = Color(0xFF94A3B8)

private data class ChatMessage(val fromUser: Boolean, val text: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = NovaViolet,
                    secondary = NovaCyan,
                    background = ObsidianBg,
                    surface = Color(0xFF0F1426)
                )
            ) {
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

    val tts = remember {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale("ml", "IN")
                engine?.setSpeechRate(1.0f)
            }
        }
        engine
    }
    DisposableEffect(Unit) {
        onDispose { tts?.shutdown() }
    }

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
        containerColor = ObsidianBg,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF0A0E1C), tonalElevation = 0.dp) {
                val navColors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.White,
                    selectedTextColor = NovaCyan,
                    indicatorColor = NovaViolet.copy(alpha = 0.35f),
                    unselectedIconColor = MutedText,
                    unselectedTextColor = MutedText
                )
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    colors = navColors,
                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = "Nova") },
                    label = { Text("Nova") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    colors = navColors,
                    icon = { Icon(Icons.Default.RecordVoiceOver, contentDescription = "Voices") },
                    label = { Text("Voices") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    colors = navColors,
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                    label = { Text("Settings") }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF0C1024), ObsidianBg, Color(0xFF090614))
                    )
                )
                .padding(padding)
        ) {
            when (selectedTab) {
                0 -> AssistantTab(
                    repo = repo,
                    onRequestPermissions = { permLauncher.launch(permissions) },
                    commandEngine = commandEngine,
                    onSpeak = { text ->
                        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nova_ui_reply")
                    }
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
fun GlassCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = GlassSurface,
        border = BorderStroke(1.dp, GlassBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

private fun isDeviceAction(text: String): Boolean {
    val t = text.lowercase(Locale.getDefault())
    val keywords = listOf(
        "time", "samayam", "date", "thiyathi", "battery", "charge",
        "torch", "flashlight", "flash", "camera", "photo", "selfie",
        "youtube", "whatsapp", "instagram", "maps", "map",
        "wifi", "wi-fi", "bluetooth", "settings", "alarm", "timer"
    )
    return keywords.any { t.contains(it) }
}

@Composable
fun AssistantTab(
    repo: VoiceRepository,
    onRequestPermissions: () -> Unit,
    commandEngine: CommandEngine,
    onSpeak: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val serviceRunning by VoiceAssistantService.isRunningFlow.collectAsState()
    val liveStatus by VoiceAssistantService.statusFlow.collectAsState()
    var inputText by remember { mutableStateOf("") }
    var isThinking by remember { mutableStateOf(false) }

    val messages = remember {
        mutableStateListOf(
            ChatMessage(false, "Hey Bassi! Njan Nova aanu. Orb-il tap cheythu samsarikkoo — offline & online randilum reply tharam.")
        )
    }

    fun sendToAgent(query: String) {
        val clean = query.trim()
      val deviceReply = commandEngine.executeDeviceAction(clean, "ബാസി")
        if (deviceReply != null) {
            messages.add(ChatMessage(false, deviceReply))
            VoiceAssistantService.lastTranscript = clean
            VoiceAssistantService.lastStatus = deviceReply
            onSpeak(deviceReply)
            return
        }

        // Hybrid Mode: Try Online Gemini AI first when key is saved, fallback to offline
        val apiKey = repo.geminiApiKey
        if (apiKey.isNotBlank()) {
            isThinking = true
            VoiceAssistantService.lastStatus = "Thinking (Online AI)..."
            scope.launch {
                val aiReply = OnlineBrain.askGemini(clean, apiKey)
                val finalReply = aiReply ?: commandEngine.execute(clean, "Bassi")
                isThinking = false
                messages.add(ChatMessage(false, finalReply))
                VoiceAssistantService.lastTranscript = clean
                VoiceAssistantService.lastStatus = if (aiReply != null) "Online AI replied" else "Offline reply"
                onSpeak(finalReply)
            }
        } else {
            val reply = commandEngine.execute(clean, "Bassi")
            messages.add(ChatMessage(false, reply))
            VoiceAssistantService.lastTranscript = clean
            VoiceAssistantService.lastStatus = reply
            onSpeak(reply)
        }
    }

    val voicePromptLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val heard = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull().orEmpty()
            if (heard.isNotBlank()) {
                sendToAgent(heard)
            }
        }
    }

    fun launchVoice() {
        val hasMic = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            onRequestPermissions()
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
          putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ml-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ml-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Talk to Nova...")
        }
        try {
            voicePromptLauncher.launch(intent)
        } catch (e: Exception) {
            messages.add(ChatMessage(false, "Voice input unavailable: ${e.message}"))
        }
    }

    val transition = rememberInfiniteTransition(label = "novaOrb")
    val pulse by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isThinking || serviceRunning) 900 else 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("NOVA", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.sp)
                Text(
                    if (repo.geminiApiKey.isNotBlank()) "Hybrid AI (Online + Offline)" else "Offline Voice Agent",
                    color = MutedText,
                    fontSize = 12.sp
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = if (serviceRunning) Color(0xFF10B981).copy(alpha = 0.18f) else GlassSurface,
                border = BorderStroke(1.dp, if (serviceRunning) Color(0xFF10B981) else GlassBorder),
                modifier = Modifier.clickable {
                    val hasMic = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!hasMic) {
                        onRequestPermissions()
                        return@clickable
                    }
                    val intent = Intent(context, VoiceAssistantService::class.java).apply {
                        action = if (serviceRunning) VoiceAssistantService.ACTION_STOP else VoiceAssistantService.ACTION_START
                    }
                    if (serviceRunning) context.startService(intent)
                    else ContextCompat.startForegroundService(context, intent)
                }
            ) {
                Text(
                    text = if (serviceRunning) "● Guard On" else "○ Start Guard",
                    color = if (serviceRunning) Color(0xFF34D399) else Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(148.dp)
                .clickable { launchVoice() }
        ) {
            Box(
                modifier = Modifier
                    .size(142.dp)
                    .scale(pulse)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                NovaViolet.copy(alpha = 0.55f),
                                NovaCyan.copy(alpha = 0.25f),
                                Color.Transparent
                            )
                        ),
                        shape = CircleShape
                    )
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(90.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(NovaCyan, NovaViolet, NovaPink)))
                    .border(1.5.dp, Color.White.copy(alpha = 0.45f), CircleShape)
            ) {
                Icon(Icons.Default.Mic, contentDescription = "Tap to Speak", tint = Color.White, modifier = Modifier.size(38.dp))
            }
        }
        Text(text = liveStatus, color = NovaCyan, fontSize = 12.sp, maxLines = 1)

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Sugamano", "Battery", "Time", "Torch On", "Open YouTube", "Joke").forEach { chip ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = GlassSurface,
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.clickable { sendToAgent(chip) }
                ) {
                    Text(chip, color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        shape = RoundedCornerShape(
                            topStart = 18.dp, topEnd = 18.dp,
                            bottomStart = if (msg.fromUser) 18.dp else 4.dp,
                            bottomEnd = if (msg.fromUser) 4.dp else 18.dp
                        ),
                        color = if (msg.fromUser) NovaViolet.copy(alpha = 0.85f) else GlassSurface,
                        border = BorderStroke(1.dp, if (msg.fromUser) NovaViolet else GlassBorder),
                        modifier = Modifier.widthIn(max = 280.dp)
                    ) {
                        Text(msg.text, color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Ask Nova anything...", color = MutedText) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NovaCyan,
                    unfocusedBorderColor = GlassBorder,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = {
                    if (inputText.isNotBlank()) {
                        sendToAgent(inputText)
                        inputText = ""
                    } else {
                        launchVoice()
                    }
                },
                modifier = Modifier
                    .size(48.dp)
                    .background(Brush.linearGradient(listOf(NovaCyan, NovaViolet)), CircleShape)
            ) {
                Icon(
                    if (inputText.isNotBlank()) Icons.Default.Send else Icons.Default.Mic,
                    contentDescription = "Send",
                    tint = Color.White
                )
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

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Voice Profiles", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(modifier = Modifier.height(6.dp))
        Text(status, color = MutedText, fontSize = 13.sp)
        Spacer(modifier = Modifier.height(14.dp))

        GlassCard {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("Voice Name (e.g., Bassi, Amma)") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Mark as Owner", color = Color.White, modifier = Modifier.weight(1f))
                Switch(checked = isOwner, onCheckedChange = { isOwner = it })
            }
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                enabled = !enrolling && newName.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = NovaViolet),
                modifier = Modifier.fillMaxWidth(),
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

        Spacer(modifier = Modifier.height(16.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(profiles, key = { it.id }) { profile ->
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (profile.isOwner) "Primary Owner" else "Authorized Guest",
                                color = NovaCyan,
                                fontSize = 12.sp
                            )
                        }
                        IconButton(onClick = {
                            repo.deleteProfile(profile.id)
                            profiles = repo.getProfiles()
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = NovaPink)
                        }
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
    var geminiKey by remember { mutableStateOf(repo.geminiApiKey) }
    var updateMessage by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Settings", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)

        GlassCard {
            OutlinedTextField(
                value = wakeWord,
                onValueChange = {
                    wakeWord = it
                    repo.wakeWord = it
                },
                label = { Text("Wake Word (default: hey bassi)") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text("Voice Match Strictness: ${(threshold * 100).toInt()}%", color = Color.White)
            Slider(
                value = threshold,
                onValueChange = {
                    threshold = it
                    repo.threshold = it
                },
                valueRange = 0.45f..0.95f,
                colors = SliderDefaults.colors(thumbColor = NovaCyan, activeTrackColor = NovaViolet)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Auto-start on phone boot", color = Color.White, modifier = Modifier.weight(1f))
                Switch(checked = autoStart, onCheckedChange = {
                    autoStart = it
                    repo.autoStartOnBoot = it
                })
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val pm = context.getSystemService(PowerManager::class.java)
                    if (!pm.isIgnoringBatteryOptimizations(context.packageName)) {
                        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        context.startActivity(intent)
                    }
                }
            ) {
                Text("Disable Battery Optimization", color = NovaCyan)
            }
        }

        GlassCard {
            Text("Online AI (Optional Gemini Key)", color = Color.White, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(6.dp))
            Text("Net ON aayal Gemini reply tharum; net OFF aayal offline mode auto-fallback.", color = MutedText, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = geminiKey,
                onValueChange = {
                    geminiKey = it
                    repo.geminiApiKey = it
                },
                label = { Text("Gemini API Key") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        GlassCard {
            Text("Auto-Updates (One-Tap)", color = Color.White, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = updateUrl,
                onValueChange = {
                    updateUrl = it
                    repo.updateUrl = it
                },
                label = { Text("Update JSON URL") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = NovaViolet),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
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
                }
            ) {
                Text("Check for Updates")
            }
            if (updateMessage.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(updateMessage, color = NovaCyan, fontSize = 13.sp)
            }
        }
    }
}
