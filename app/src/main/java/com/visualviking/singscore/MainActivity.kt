package com.visualviking.singscore

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

private val ScreenBackground = Color(0xFF101318)
private val PanelBackground = Color(0xFF1B2028)
private val AccentBlue = Color(0xFF5B9BFF)
private val AccentGreen = Color(0xFF35C98A)
private val TextPrimary = Color(0xFFF2F4F8)
private val TextMuted = Color(0xFFA6AFBD)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SingScoreTheme {
                SingScoreApp()
            }
        }
    }
}

@Composable
private fun SingScoreTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = AccentBlue,
            secondary = AccentGreen,
            background = ScreenBackground,
            surface = PanelBackground,
            onPrimary = Color.White,
            onBackground = TextPrimary,
            onSurface = TextPrimary
        ),
        content = content
    )
}

@Composable
private fun SingScoreApp() {
    var selectedPage by rememberSaveable { mutableStateOf("Practice") }

    Surface(modifier = Modifier.fillMaxSize(), color = ScreenBackground) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column {
                Text("SingScore", color = TextPrimary, fontSize = 29.sp, fontWeight = FontWeight.Bold)
                Text("Personal singing practice", color = TextMuted, fontSize = 14.sp)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Practice", "Score Builder", "Scan").forEach { page ->
                    Button(
                        onClick = { selectedPage = page },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selectedPage == page) AccentBlue else PanelBackground,
                            contentColor = TextPrimary
                        )
                    ) { Text(page, fontSize = 11.sp, maxLines = 1) }
                }
            }
            when (selectedPage) {
                "Practice" -> PracticeScreen()
                "Score Builder" -> BuilderPlaceholder()
                else -> ScanPlaceholder()
            }
        }
    }
}

@Composable
private fun PracticeScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val source = remember { AudioRecordPitchSource() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var isListening by remember { mutableStateOf(false) }
    var currentNote by remember { mutableStateOf("--") }
    var status by remember { mutableStateOf("Microphone is off") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var confidence by remember { mutableStateOf(0.0) }
    var inputLevel by remember { mutableStateOf(0.0) }

    val startRecording: () -> Unit = {
        errorMessage = null
        currentNote = "--"
        confidence = 0.0
        inputLevel = 0.0
        status = "Listening for a note…"
        isListening = true
        source.start(
            onEstimate = { estimate, stablePitch, _ ->
                mainHandler.post {
                    inputLevel = estimate.rms
                    if (estimate.frequencyHz == null || stablePitch == null) {
                        currentNote = "--"
                        status = "Listening… sing a steady note"
                        confidence = 0.0
                    } else {
                        currentNote = stablePitch.noteName
                        confidence = estimate.confidence
                        status = if (estimate.confidence >= 0.80) "Good signal" else "Finding pitch…"
                    }
                }
            },
            onError = { message ->
                mainHandler.post {
                    isListening = false
                    currentNote = "--"
                    status = "Microphone unavailable"
                    errorMessage = message
                }
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRecording()
        else {
            status = "Microphone permission is required"
            errorMessage = "Allow microphone access in Android's permission prompt to use live pitch detection."
        }
    }

    DisposableEffect(source) {
        onDispose { source.stop() }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Practice", color = TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
        Panel {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("No song selected", color = TextMuted)
                Text(
                    currentNote,
                    color = if (isListening && currentNote != "--") AccentGreen else TextPrimary,
                    fontSize = 64.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(status, color = TextMuted)
                if (isListening) {
                    Text(String.format(java.util.Locale.US, "Microphone level: %.2f%% (RMS %.4f)", inputLevel * 100.0, inputLevel), color = TextMuted, fontSize = 12.sp)
                }
                if (isListening && currentNote != "--") {
                    Text("Signal: " + (confidence * 100).toInt().toString() + "%", color = TextMuted, fontSize = 12.sp)
                }
                if (errorMessage != null) {
                    Text(errorMessage!!, color = Color(0xFFFF8585), fontSize = 13.sp)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED
                    ) startRecording()
                    else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                enabled = !isListening,
                modifier = Modifier.weight(1f)
            ) { Text("Start microphone") }
            Button(
                onClick = {
                    source.stop()
                    isListening = false
                    currentNote = "--"
                    confidence = 0.0
                    status = "Microphone is off"
                    errorMessage = null
                },
                enabled = isListening,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = PanelBackground)
            ) { Text("Stop") }
        }
        Text(
            "Sing a single, sustained note near the phone microphone. Live pitch will appear above.",
            color = TextMuted,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun BuilderPlaceholder() {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Score Builder", color = TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
        Panel {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Create a song score", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Text("Note entry, key and time signatures, score preview, and saving will be added in the next stages.", color = TextMuted)
            }
        }
    }
}

@Composable
private fun ScanPlaceholder() {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Scan", color = TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
        Panel {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Coming later", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Text("This page is intentionally a placeholder. The old experimental scanner will not be restored.", color = TextMuted)
            }
        }
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = PanelBackground) {
        Column(modifier = Modifier.padding(18.dp)) { content() }
    }
}
