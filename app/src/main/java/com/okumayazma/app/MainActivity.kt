package com.okumayazma.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.Normalizer

private val Ink = Color(0xFF153936)
private val Paper = Color(0xFFF8F4E9)
private val Accent = Color(0xFF13685D)
private val Palette = lightColorScheme(
    primary = Accent,
    background = Paper,
    surface = Paper,
    onSurface = Ink,
    secondaryContainer = Color(0xFFD9ECE4),
)

class MainActivity : ComponentActivity() {
    private lateinit var audio: LessonAudio

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = LessonContent(this)
        audio = LessonAudio(applicationContext)
        val progress = getSharedPreferences("progress", MODE_PRIVATE)
        setContent {
            MaterialTheme(colorScheme = Palette) {
                Surface(Modifier.fillMaxSize()) {
                    School(
                        content, audio,
                        progress.getInt("completed", 0).coerceIn(0, content.lessons.size),
                        progress.getInt("step", 0).coerceAtLeast(0),
                        { count, step -> progress.edit().putInt("completed", count).putInt("step", step).apply() },
                        { checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED },
                    )
                }
            }
        }
    }

    override fun onStop() {
        audio.pause()
        super.onStop()
    }

    override fun onDestroy() {
        audio.close()
        super.onDestroy()
    }
}

private enum class Step(val prompt: String, val title: String) {
    Listen("listen", "Dinle"),
    Picture("choose", "Resmi seç"),
    Trace("trace", "Parmağınla yaz"),
    Join("join", "Heceleri birleştir"),
    Speak("speak", "Söyle"),
    Sentence("sentence", "Cümleyi kur"),
    Done("complete", "Ders tamamlandı"),
}

@Composable
private fun School(
    content: LessonContent,
    audio: LessonAudio,
    savedCompleted: Int,
    savedStep: Int,
    saveProgress: (Int, Int) -> Unit,
    microphoneAllowed: () -> Boolean,
) {
    var completed by rememberSaveable { mutableIntStateOf(savedCompleted) }
    var checkpoint by rememberSaveable { mutableIntStateOf(savedStep) }
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    var reviewing by rememberSaveable { mutableStateOf(false) }
    val lesson = content.lessons.getOrNull(selected)
    val steps = remember(lesson) {
        buildList {
            val hasLetter = !lesson?.letter.isNullOrEmpty()
            if (hasLetter) add(Step.Listen)
            add(Step.Picture)
            if (hasLetter) add(Step.Trace)
            if ((lesson?.syllables?.size ?: 0) > 1) add(Step.Join)
            if (lesson?.letter != "ğ") add(Step.Speak)
            if (!lesson?.sentence.isNullOrBlank()) add(Step.Sentence)
            add(Step.Done)
        }
    }
    val step = steps[stepIndex.coerceIn(steps.indices)]
    val allDone = completed == content.lessons.size
    val prompt = when {
        reviewing -> "review"
        lesson == null -> if (allDone) "finished" else if (completed > 0) "resume" else "home"
        step == Step.Picture && lesson.index == 0 -> "choose_letter"
        else -> step.prompt
    }

    fun playPrompt(key: String) = audio.play(key, content.prompts.getValue(key))
    fun home() {
        audio.pause()
        reviewing = false
        stepIndex = 0
        selected = -1
    }
    fun open(index: Int) {
        audio.pause()
        reviewing = false
        stepIndex = if (index == completed) checkpoint else 0
        selected = index
    }
    fun next() {
        audio.pause()
        if (steps.getOrNull(stepIndex + 1) == Step.Done && selected == completed) {
            completed++
            checkpoint = 0
            saveProgress(completed, checkpoint)
        } else if (selected == completed && stepIndex + 1 < steps.size) {
            checkpoint = stepIndex + 1
            saveProgress(completed, checkpoint)
        }
        stepIndex++
    }

    BackHandler(lesson != null || reviewing) {
        if (lesson == null || stepIndex == 0 || step == Step.Done) home()
        else {
            audio.pause()
            stepIndex--
            if (selected == completed) {
                checkpoint = stepIndex
                saveProgress(completed, checkpoint)
            }
        }
    }
    LaunchedEffect(lesson?.index, step, reviewing) { playPrompt(prompt) }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (lesson != null || reviewing) {
                Control("⌂", "Ana ekran", ::home)
            } else {
                Text("Okuma Yazma", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Control("♪", "Yönergeyi dinle") { playPrompt(prompt) }
        }
        if (lesson != null) {
            LinearProgressIndicator(
                progress = { (stepIndex + 1f) / steps.size },
                modifier = Modifier.fillMaxWidth(),
                trackColor = Palette.secondaryContainer,
            )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when {
                reviewing -> {
                    Text("Dersleri tekrar et", style = MaterialTheme.typography.headlineSmall)
                    content.lessons.take(completed).chunked(3).forEach { group ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            group.forEach { item ->
                                Control(item.upper.ifEmpty { item.pictures.first() }, "${item.name.ifEmpty { item.word }} dersi") {
                                    open(item.index)
                                }
                            }
                        }
                    }
                }
                lesson == null -> {
                    val upcoming = content.lessons.getOrNull(completed)
                    val mark = upcoming?.let { it.letter.ifEmpty { it.pictures.first() } } ?: "✓"
                    Text(mark, fontSize = 112.sp, lineHeight = 130.sp)
                    Text(
                        when {
                            allDone -> "Tüm dersler tamamlandı"
                            completed == 0 -> "İlk ders"
                            else -> "Sıradaki ders"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text("$completed / ${content.lessons.size} ders", style = MaterialTheme.typography.bodyLarge)
                    if (!allDone) {
                        MainButton("▶", if (completed == 0) "Başla" else "Devam et") { open(completed) }
                    }
                    if (completed > 0) {
                        MainButton("↻", "Dersleri tekrar et", filled = allDone) { reviewing = true }
                    }
                }
                else -> key(lesson.index, step) {
                    val title = if (step == Step.Picture && lesson.index == 0) "Harfi seç" else step.title
                    Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                    when (step) {
                        Step.Listen -> {
                            Text("${lesson.upper} ${lesson.letter}", fontSize = 82.sp, lineHeight = 100.sp)
                            MainButton("♪", if (lesson.soundInWord) "Kelimedeki sesi dinle" else "Harf sesini dinle") {
                                audio.play(lesson.recording("sound"), if (lesson.soundInWord) lesson.word else lesson.letter)
                            }
                            MainButton("♪", "Harf adını dinle", filled = false) {
                                audio.play(lesson.recording("name"), lesson.name)
                            }
                            NextButton(::next)
                        }
                        Step.Picture -> {
                            val first = lesson.index == 0
                            MainButton("♪", if (first) "Sesi dinle" else "Kelimeyi dinle") {
                                val part = if (first) "sound" else "word"
                                audio.play(lesson.recording(part), lesson.word)
                            }
                            PictureChoices(lesson, ::playPrompt, ::next)
                        }
                        Step.Trace -> TraceLetter(lesson, ::playPrompt, ::next)
                        Step.Join -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                lesson.syllables.forEachIndexed { index, syllable ->
                                    Control("♪ $syllable", "$syllable hecesini dinle") {
                                        audio.play(lesson.recording("syllable_$index"), syllable)
                                    }
                                }
                            }
                            OrderedChoices(lesson.syllables, ::playPrompt, ::next)
                        }
                        Step.Speak -> SpeakWord(lesson, audio, microphoneAllowed, ::playPrompt, ::next)
                        Step.Sentence -> {
                            MainButton("♪", "Cümleyi dinle") {
                                audio.speakText(lesson.sentence, lesson.recording("sentence"))
                            }
                            OrderedChoices(lesson.sentence.trimEnd('.').split(' '), ::playPrompt, ::next)
                        }
                        Step.Done -> {
                            Text("✓", fontSize = 96.sp, lineHeight = 112.sp, color = Accent)
                            if (selected + 1 < content.lessons.size && selected + 1 <= completed) {
                                NextButton({ open(selected + 1) })
                            }
                            MainButton("⌂", "Ana ekran", filled = false, onClick = ::home)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PictureChoices(lesson: Lesson, prompt: (String) -> Unit, next: () -> Unit) {
    val items = if (lesson.index == 0) listOf("e", "○", "△") else lesson.pictures
    val choices = remember { items.indices.shuffled() }
    var selection by rememberSaveable { mutableIntStateOf(-1) }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        choices.forEach { index ->
            FilledTonalButton(
                onClick = {
                    selection = index
                    prompt(if (index == 0) "correct" else "retry")
                },
                modifier = Modifier.weight(1f).heightIn(min = 76.dp),
                contentPadding = PaddingValues(4.dp),
            ) {
                Picture(items[index])
            }
        }
    }
    if (selection >= 0) Text(if (selection == 0) "✓  ${lesson.word}" else "↻ Tekrar dene")
    NextButton(next, enabled = selection == 0)
}

@Composable
private fun Picture(symbol: String) {
    val custom = when (symbol) {
        "♨️" -> R.drawable.picture_iron
        "🔴" -> R.drawable.picture_pomegranate
        "🌾" -> R.drawable.picture_flour
        else -> null
    }
    if (custom != null) {
        val label = when (custom) {
            R.drawable.picture_iron -> "Ütü"
            R.drawable.picture_pomegranate -> "Nar"
            else -> "Un"
        }
        Image(painterResource(custom), contentDescription = label, modifier = Modifier.size(58.dp))
        return
    }
    val assets = LocalContext.current.assets
    val image = remember(symbol, assets) {
        val name = Character.codePointAt(symbol, 0).toString(16)
        runCatching {
            assets.open("pictures/emoji_u$name.png").use(BitmapFactory::decodeStream)?.asImageBitmap()
        }.getOrNull()
    }
    if (image == null) Text(symbol, fontSize = 32.sp)
    else Image(image, contentDescription = symbol, modifier = Modifier.size(58.dp))
}

@Composable
private fun TraceLetter(lesson: Lesson, prompt: (String) -> Unit, next: () -> Unit) {
    val marks = remember { mutableStateListOf<Pair<Offset, Offset>>() }
    var large by rememberSaveable { mutableStateOf(false) }
    var length by remember { mutableFloatStateOf(0f) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Control(lesson.letter, "Küçük harf") { large = false; marks.clear(); length = 0f }
        Control(lesson.upper, "Büyük harf") { large = true; marks.clear(); length = 0f }
        Control("↻", "Çizimi sil") { marks.clear(); length = 0f }
    }
    Box(
        Modifier.fillMaxWidth().height(245.dp)
            .border(2.dp, Palette.secondaryContainer, MaterialTheme.shapes.large),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (large) lesson.upper else lesson.letter,
            fontSize = 164.sp,
            lineHeight = 210.sp,
            color = Accent.copy(alpha = 0.24f),
        )
        Canvas(
            Modifier.matchParentSize().semantics { contentDescription = "Harf çizme alanı" }
                .pointerInput(lesson.index, large) {
                    detectDragGestures { change, delta ->
                        val start = change.position - delta
                        marks.add(start to change.position)
                        length += delta.getDistance() / density
                        change.consume()
                    }
                },
        ) {
            marks.forEach { (from, to) -> drawLine(Accent, from, to, 7.dp.toPx(), StrokeCap.Round) }
        }
    }
    NextButton({ if (length >= 32f) next() else prompt("draw_first") })
}

@Composable
private fun OrderedChoices(parts: List<String>, prompt: (String) -> Unit, next: () -> Unit) {
    val shuffled = remember {
        parts.indices.shuffled().let { if (it == parts.indices.toList()) it.reversed() else it }
    }
    var count by rememberSaveable { mutableIntStateOf(0) }
    Text(
        parts.take(count).joinToString(" ").ifBlank { "·  ·  ·" },
        style = MaterialTheme.typography.headlineMedium,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        shuffled.forEach { index ->
            FilledTonalButton(
                onClick = {
                    if (parts[count] == parts[index]) {
                        count++
                        if (count == parts.size) prompt("correct")
                    } else prompt("retry")
                },
                enabled = index >= count,
                modifier = Modifier.weight(1f).heightIn(min = 64.dp),
                contentPadding = PaddingValues(4.dp),
            ) {
                Text(parts[index], fontSize = 17.sp)
            }
        }
    }
    NextButton(next, enabled = count == parts.size)
}

@Composable
private fun SpeakWord(
    lesson: Lesson,
    audio: LessonAudio,
    microphoneAllowed: () -> Boolean,
    prompt: (String) -> Unit,
    next: () -> Unit,
) {
    var status by remember { mutableStateOf("") }

    fun start() {
        val started = audio.listen { phrases ->
            status = when {
                phrases == null -> "unavailable"
                phrases.any { normalize(it) == normalize(lesson.word) } -> "heard"
                else -> "retry"
            }
            prompt(status)
        }
        status = if (started) "" else "unavailable"
        if (!started) prompt(status)
    }
    val grant = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) start() else {
            status = "unavailable"
            prompt(status)
        }
    }
    DisposableEffect(Unit) { onDispose { audio.stopListening() } }
    Text(lesson.word, style = MaterialTheme.typography.displaySmall)
    MainButton("♪", "Kelimeyi dinle") {
        audio.stopListening()
        status = ""
        audio.play(lesson.recording("word"), lesson.word)
    }
    MainButton(if (audio.listening) "■" else "🎙", if (audio.listening) "Dinlemeyi durdur" else "Mikrofonu aç") {
        if (audio.listening) {
            audio.stopListening()
            status = ""
        } else if (microphoneAllowed()) start()
        else grant.launch(Manifest.permission.RECORD_AUDIO)
    }
    val message = when (if (audio.listening) "listening" else status) {
        "listening" -> "Dinliyorum…"
        "unavailable" -> "Mikrofonla tanıma kullanılamıyor. Ok ile devam et."
        "heard" -> "✓ Kelimeyi duydum."
        "retry" -> "Bir daha dene veya ok ile devam et."
        else -> ""
    }
    if (message.isNotEmpty()) Text(message)
    NextButton(next)
}

private fun normalize(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFC).lowercase(LessonAudio.Turkish)
        .trim().trimEnd('.', '!', '?').trim()

@Composable
private fun Control(symbol: String, label: String, onClick: () -> Unit) {
    FilledTonalButton(
        onClick,
        Modifier.sizeIn(minWidth = 54.dp, minHeight = 52.dp)
            .semantics { contentDescription = label },
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    ) { Text(symbol, fontSize = 23.sp) }
}

@Composable
private fun MainButton(symbol: String, label: String, filled: Boolean = true, onClick: () -> Unit) {
    val size = Modifier.fillMaxWidth().widthIn(max = 460.dp).heightIn(min = 58.dp)
    val caption: @Composable RowScope.() -> Unit = { Text("$symbol   $label", fontSize = 18.sp) }
    if (filled) Button(onClick, size, content = caption)
    else FilledTonalButton(onClick, size, content = caption)
}

@Composable
private fun NextButton(next: () -> Unit, enabled: Boolean = true) {
    Button(
        onClick = next,
        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
        enabled = enabled,
    ) { Text("→   Devam", fontSize = 20.sp) }
}
