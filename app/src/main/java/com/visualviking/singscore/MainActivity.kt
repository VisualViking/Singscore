package com.visualviking.singscore

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Paint as AndroidPaint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.max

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
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp),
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
                "Score Builder" -> ScoreBuilderScreen()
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
                    Text(String.format(Locale.US, "Microphone level: %.2f%% (RMS %.4f)", inputLevel * 100.0, inputLevel), color = TextMuted, fontSize = 12.sp)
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
private fun ScoreBuilderScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val storage = remember { SongScoreStorage(context) }
    var title by rememberSaveable { mutableStateOf("") }
    var key by rememberSaveable { mutableStateOf("C") }
    var timeSignature by rememberSaveable { mutableStateOf("4/4") }
    var noteEntry by rememberSaveable { mutableStateOf("") }
    var savedSongs by remember { mutableStateOf(storage.load()) }
    var message by remember { mutableStateOf("Enter notes using letters A–G.") }

    val notes = NoteEntryParser.parse(noteEntry)
    val invalid = NoteEntryParser.invalidTokens(noteEntry)

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Score Builder", color = TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
        Panel {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Song title") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ChoiceField("Key", key, listOf("C", "G", "D", "A", "E", "B", "F♯", "C♯", "F", "B♭", "E♭", "A♭", "D♭"), { key = it }, Modifier.weight(1f))
                    ChoiceField("Time", timeSignature, listOf("4/4", "3/4", "2/4", "6/8"), { timeSignature = it }, Modifier.weight(1f))
                }
                Text("Notes", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Text(
                    "Use uppercase for the higher octave and lowercase for the lower octave. Add # or b for accidentals. Separate notes with spaces or press Enter for a new line.",
                    color = TextMuted,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = noteEntry,
                    onValueChange = { noteEntry = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    maxLines = 8,
                    placeholder = { Text("Example: C D E F\ng a b C#") }
                )
                Text("Score preview  •  ${notes.size} notes", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                if (notes.isNotEmpty()) {
                    ScoreStaffPreview(notes, key, timeSignature)
                } else {
                    Text("Your notes will appear on the staff here.", color = TextMuted, fontSize = 12.sp)
                }
                if (invalid.isNotEmpty()) {
                    Text("Unrecognized entries: ${invalid.joinToString(", ")}", color = Color(0xFFFF8585), fontSize = 12.sp)
                }
                Text(message, color = TextMuted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            if (title.isBlank()) message = "Please enter a song title."
                            else if (notes.isEmpty()) message = "Enter at least one valid note before saving."
                            else if (invalid.isNotEmpty()) message = "Correct or remove the unrecognized entries first."
                            else {
                                storage.save(SongScore(title = title.trim(), key = key, timeSignature = timeSignature, noteEntry = noteEntry))
                                savedSongs = storage.load()
                                message = "Saved: ${title.trim()}"
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Save song") }
                    Button(
                        onClick = {
                            title = ""
                            key = "C"
                            timeSignature = "4/4"
                            noteEntry = ""
                            message = "Score cleared."
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = PanelBackground)
                    ) { Text("Clear") }
                }
            }
        }
        Panel {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Saved on this phone", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                if (savedSongs.isEmpty()) {
                    Text("No saved songs yet.", color = TextMuted, fontSize = 12.sp)
                } else {
                    savedSongs.forEach { song ->
                        Text("${song.title}  •  ${song.key}  •  ${song.notes.size} notes", color = TextMuted, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoiceField(
    label: String,
    selected: String,
    options: List<String>,
    onSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = modifier) {
        Text(label, color = TextMuted, fontSize = 12.sp)
        Button(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = PanelBackground)
        ) { Text(selected) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onSelected(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun ScoreStaffPreview(notes: List<ScoreNote>, key: String, timeSignature: String) {
    val canvasWidth = max(380, notes.size * 46 + 105)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Key: $key     Time: $timeSignature", color = TextMuted, fontSize = 11.sp)
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Canvas(modifier = Modifier.width(canvasWidth.dp).height(154.dp)) {
                val scale = size.width / canvasWidth.toFloat()
                val left = 10f * scale
                val right = size.width - 10f * scale
                val staffTop = 30f * scale
                val spacing = 20f * scale
                val linePaint = AndroidPaint().apply {
                    color = android.graphics.Color.LTGRAY
                    strokeWidth = 1.4f * scale
                    isAntiAlias = true
                }
                for (line in 0..4) {
                    val y = staffTop + line * spacing
                    drawContext.canvas.nativeCanvas.drawLine(left, y, right, y, linePaint)
                }
                val textPaint = AndroidPaint().apply {
                    color = android.graphics.Color.WHITE
                    textSize = 29f * scale
                    isAntiAlias = true
                }
                drawContext.canvas.nativeCanvas.drawText("𝄞", 15f * scale, 87f * scale, textPaint)
                val timePaint = AndroidPaint().apply {
                    color = android.graphics.Color.WHITE
                    textSize = 14f * scale
                    isAntiAlias = true
                }
                drawContext.canvas.nativeCanvas.drawText(timeSignature.substringBefore("/"), 48f * scale, 61f * scale, timePaint)
                drawContext.canvas.nativeCanvas.drawText(timeSignature.substringAfter("/"), 48f * scale, 78f * scale, timePaint)

                val notePaint = AndroidPaint().apply {
                    color = android.graphics.Color.WHITE
                    style = AndroidPaint.Style.FILL
                    isAntiAlias = true
                }
                val stemPaint = AndroidPaint().apply {
                    color = android.graphics.Color.WHITE
                    strokeWidth = 1.8f * scale
                    isAntiAlias = true
                }
                val accidentalPaint = AndroidPaint().apply {
                    color = android.graphics.Color.WHITE
                    textSize = 20f * scale
                    isAntiAlias = true
                }

                notes.forEachIndexed { index, note ->
                    val naturalStep = when (note.letter.uppercaseChar()) {
                        'C' -> 0
                        'D' -> 1
                        'E' -> 2
                        'F' -> 3
                        'G' -> 4
                        'A' -> 5
                        else -> 6
                    } + if (note.upperOctave) 7 else 0
                    val y = (130f - naturalStep * 10f) * scale
                    val x = (83f + index * 46f) * scale

                    if (y > 110f * scale || y < 30f * scale) {
                        val ledgerPaint = AndroidPaint().apply {
                            color = android.graphics.Color.LTGRAY
                            strokeWidth = 1.2f * scale
                        }
                        if (y > 110f * scale) {
                            var ledger = 130f * scale
                            while (ledger <= y + 1f) {
                                drawContext.canvas.nativeCanvas.drawLine(x - 9f * scale, ledger, x + 9f * scale, ledger, ledgerPaint)
                                ledger += 20f * scale
                            }
                        } else {
                            var ledger = 10f * scale
                            while (ledger >= y - 1f) {
                                drawContext.canvas.nativeCanvas.drawLine(x - 9f * scale, ledger, x + 9f * scale, ledger, ledgerPaint)
                                ledger -= 20f * scale
                            }
                        }
                    }
                    drawContext.canvas.nativeCanvas.drawOval(x - 7f * scale, y - 4.8f * scale, x + 7f * scale, y + 4.8f * scale, notePaint)
                    drawContext.canvas.nativeCanvas.drawLine(x + 6f * scale, y, x + 6f * scale, y - 34f * scale, stemPaint)
                    val accidental = when (note.accidental) {
                        1 -> "♯"
                        -1 -> "♭"
                        else -> ""
                    }
                    if (accidental.isNotEmpty()) {
                        drawContext.canvas.nativeCanvas.drawText(accidental, x - 21f * scale, y + 6f * scale, accidentalPaint)
                    }
                }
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
