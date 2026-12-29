package com.okumayazma.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.clickable
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.Normalizer

private val Ink = Color(0xFF153936)
private val Paper = Color(0xFFF3F8FF)
private val Accent = Color(0xFF006D65)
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
        val initial = Progress.restore(content.lessons) { progress.getInt(it, 0) }
        setContent {
            MaterialTheme(colorScheme = Palette) {
                Surface(Modifier.fillMaxSize()) {
                    School(
                        content, audio,
                        initial,
                        { state ->
                            val editor = progress.edit()
                            state.fields().forEach { (key, value) -> editor.putInt(key, value) }
                            editor.apply()
                        },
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

@Composable
private fun School(
    content: LessonContent,
    audio: LessonAudio,
    initial: Progress,
    saveProgress: (Progress) -> Unit,
    microphoneAllowed: () -> Boolean,
) {
    var progressState by remember { mutableStateOf(initial) }
    val completed = progressState.completed
    val checkpoint = progressState.step
    fun persist(value: Progress) {
        if (value == progressState) return
        progressState = value
        saveProgress(value)
    }
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    var reviewing by rememberSaveable { mutableStateOf(false) }
    val lesson = content.lessons.getOrNull(selected)
    val steps = remember(lesson) { lesson?.plan() ?: listOf(Step.Done) }
    val step = steps[stepIndex.coerceIn(steps.indices)]
    val allDone = completed == content.lessons.size
    val prompt = when {
        reviewing -> "review"
        lesson == null -> if (allDone) "finished" else if (completed > 0 || checkpoint > 0) "resume" else "home"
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
        if (stepIndex !in 0 until steps.lastIndex || steps[stepIndex] != step) return
        persist(progressState.advance(selected, stepIndex, steps))
        stepIndex++
    }

    BackHandler(lesson != null || reviewing) {
        if (lesson == null || stepIndex == 0 || step == Step.Done) home()
        else {
            audio.pause()
            stepIndex--
        }
    }
    fun instruction() {
        val words = when (step) {
            Step.Upper -> "Bu büyük ${lesson?.name}. Sesi dinlemek için harfe dokun."
            Step.Lower -> "Bu küçük ${lesson?.name}. Sesi dinlemek için harfe dokun."
            Step.FindUpper, Step.FindLower -> "Yukarıdaki harfin aynısına dokun."
            Step.DrawUpper, Step.DrawLower -> "Önce kalemi izle. Sonra sarı noktayı parmağınla takip et."
            Step.RepeatUpper, Step.RepeatLower -> "Şimdi sen yaz. Sarı noktadan başla."
            Step.Together -> "Aynı harfin büyüğü ve küçüğü. İkisine de dokun."
            Step.Pair -> "Bu harfin küçüğünü bul."
            Step.Reverse -> "Bu harfin büyüğünü bul."
            else -> null
        }
        if (lesson != null && words != null && audio.explain(words)) return
        playPrompt(prompt)
    }
    LaunchedEffect(lesson?.index, step, reviewing) { instruction() }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (lesson != null || reviewing) {
                Control("⌂", "Ana ekran", ::home)
            } else {
                Text("Sadiye’nin Patileri", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Control("♪", "Yönergeyi dinle") { instruction() }
        }
        if (lesson != null) {
            val progress by animateFloatAsState(
                stepIndex.toFloat() / steps.lastIndex, tween(420), label = "Ders ilerlemesi"
            )
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(12.dp).clip(CircleShape),
                trackColor = Palette.secondaryContainer,
            )
        }
        val scroll = key(selected, reviewing, step) { rememberScrollState() }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(vertical = 24.dp),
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
                    var greeting by remember { mutableIntStateOf(0) }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                            .background(Color.White).clickable(onClickLabel = "Selamlamayı dinle") {
                                greeting++
                                playPrompt("greeting")
                            }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        key(greeting) { Pop { Cats(126) } }
                        Column(Modifier.weight(1f)) {
                            Text("Merhaba Sadiye!", fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
                            Text("♪  Maya ve Linda", color = Accent, fontSize = 16.sp)
                        }
                    }
                    Journey(content.lessons, completed, checkpoint, ::open) { reviewing = true }
                }
                else -> key(lesson.index, step) {
                    val title = step.title
                    Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                    when (step) {
                        Step.Upper, Step.Lower -> {
                            val symbol = if (step == Step.Upper) lesson.upper else lesson.letter
                            var listened by rememberSaveable { mutableStateOf(false) }
                            fun hear() {
                                audio.play(lesson.recording("sound"), if (lesson.soundInWord) lesson.word else lesson.letter)
                                listened = true
                            }
                            LetterModel(symbol, Modifier.size(190.dp).background(Color.White, RoundedCornerShape(28.dp))
                                .clickable(onClickLabel = "Dinle") { hear() })
                            MainButton("♪", if (lesson.soundInWord) "Kelimedeki sesi dinle" else "Harf sesini dinle") {
                                hear()
                            }
                            MainButton("♪", "Harf adını dinle", filled = false) {
                                audio.play(lesson.recording("name"), lesson.name)
                                listened = true
                            }
                            NextButton(::next, listened)
                        }
                        Step.Together -> {
                            var heard by rememberSaveable { mutableIntStateOf(0) }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                listOf(lesson.upper, lesson.letter).forEachIndexed { index, letter ->
                                    val bit = 1 shl index
                                    val touched = heard and bit != 0
                                    Column(
                                        Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                                            .background(if (touched) Color(0xFFB3F3D4) else Color.White)
                                            .clickable {
                                                heard = heard or bit
                                                audio.play(lesson.recording("sound"), lesson.letter)
                                            }.padding(vertical = 12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(if (index == 0) "Büyük" else "Küçük", fontSize = 20.sp)
                                        LetterModel(letter, Modifier.fillMaxWidth().height(168.dp))
                                        Text(if (touched) "✓" else "♪", fontSize = 28.sp, color = Accent)
                                    }
                                }
                            }
                            NextButton(::next, heard == 3)
                        }
                        Step.FindUpper, Step.FindLower, Step.Pair, Step.Reverse ->
                            MatchLetter(lesson, step, content.lessons, ::playPrompt, ::next)
                        Step.DrawUpper, Step.DrawLower, Step.RepeatUpper, Step.RepeatLower ->
                            Writing(
                                if (step == Step.DrawUpper || step == Step.RepeatUpper) lesson.upper else lesson.letter,
                                step == Step.RepeatUpper || step == Step.RepeatLower,
                                progressState.takeIf { selected == completed && stepIndex == checkpoint },
                                { part, point -> persist(progressState.trace(lesson.index, steps.indexOf(step), part, point)) },
                                { playPrompt("correct") }, ::next,
                            )
                        Step.Picture -> {
                            MainButton("♪", "Kelimeyi dinle") {
                                audio.play(lesson.recording("word"), lesson.word)
                            }
                            PictureChoices(lesson, ::playPrompt, ::next)
                        }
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
                                audio.play(lesson.recording("sentence"), lesson.sentence)
                            }
                            OrderedChoices(lesson.sentence.trimEnd('.').split(' '), ::playPrompt, ::next)
                        }
                        Step.Done -> {
                            Pop {
                                Cats(220)
                            }
                            Text("Harikasın Sadiye!", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Text("$completed / ${content.lessons.size} ders tamamlandı", fontSize = 20.sp)
                            Text("★ ${completed * 10} puan", color = Accent, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                            MainButton("↻", "Aynı dersi tekrarla", filled = false) { open(selected) }
                            if (selected + 1 < content.lessons.size && selected + 1 <= completed) {
                                MainButton("→", "Sonraki ders") { open(selected + 1) }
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
    val items = lesson.pictures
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
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = when {
                        selection != index -> Color.White
                        index == 0 -> Color(0xFFB3F3D4)
                        else -> Color(0xFFFFDEBD)
                    },
                    contentColor = Ink,
                ),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.weight(1f).heightIn(min = 96.dp)
                    .border(2.dp, if (selection == index) Ink else Palette.secondaryContainer, RoundedCornerShape(22.dp)),
                contentPadding = PaddingValues(4.dp),
            ) {
                Picture(items[index])
            }
        }
    }
    if (selection >= 0) key(selection) { Feedback(selection == 0, lesson.word) }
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
private fun OrderedChoices(parts: List<String>, prompt: (String) -> Unit, next: () -> Unit) {
    val shuffled = remember {
        parts.indices.shuffled().let { if (it == parts.indices.toList()) it.reversed() else it }
    }
    var retry by remember { mutableStateOf(false) }
    var used by rememberSaveable { mutableStateOf(intArrayOf()) }
    val count = used.size
    Text(
        parts.take(count).joinToString(" ").ifBlank { "·  ·  ·" },
        style = MaterialTheme.typography.headlineMedium,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        shuffled.forEach { index ->
            FilledTonalButton(
                onClick = {
                    if (index !in used && parts.getOrNull(used.size) == parts[index]) {
                        retry = false
                        used += index
                        if (used.size == parts.size) prompt("correct")
                    } else {
                        retry = true
                        prompt("retry")
                    }
                },
                enabled = index !in used,
                modifier = Modifier.weight(1f).heightIn(min = 64.dp),
                contentPadding = PaddingValues(4.dp),
            ) {
                Text(parts[index], fontSize = 17.sp)
            }
        }
    }
    if (retry || count == parts.size) Feedback(!retry)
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

@Composable
private fun Pop(content: @Composable () -> Unit) {
    val size = remember { Animatable(0.72f) }
    LaunchedEffect(Unit) {
        size.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 380f))
    }
    Box(Modifier.scale(size.value)) { content() }
}

@Composable
private fun Feedback(correct: Boolean, word: String = "") {
    Pop {
        Text(
            if (correct) "✓  Doğru Sadiye!  $word" else "↻  Birlikte tekrar deneyelim",
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                .background(if (correct) Color(0xFFB3F3D4) else Color(0xFFFFDEBD), CircleShape)
                .padding(horizontal = 24.dp, vertical = 12.dp),
            color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun Journey(lessons: List<Lesson>, completed: Int, checkpoint: Int, open: (Int) -> Unit, review: () -> Unit) {
    val current = lessons.getOrNull(completed)
    val gold = Color(0xFFFFD466)
    Column(
        Modifier.fillMaxWidth().background(Color(0xFF253B71), RoundedCornerShape(28.dp)).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("$completed / ${lessons.size} ders", color = Color.White, fontSize = 18.sp)
            Text("★ ${completed * 10} puan", color = gold, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(
            progress = { (completed + checkpoint.toFloat() / (current?.plan()?.lastIndex ?: 1)) / lessons.size },
            modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
            color = gold, trackColor = Color(0xFF526799),
        )
        if (current == null) {
            Text("🏆  Tüm dersler tamamlandı", color = Color.White, fontSize = 22.sp)
        } else {
            val plan = current.plan()
            Text("Ders ${completed + 1}  •  Adım ${checkpoint + 1} / ${plan.lastIndex}",
                color = Color.White, fontSize = 18.sp)
            if (checkpoint > 0) Text(plan[checkpoint].title, color = gold, fontSize = 18.sp)
            Pop {
                Text(
                    if (current.letter.isEmpty()) current.pictures.first() else "${current.upper} ${current.letter}",
                    fontSize = 64.sp, lineHeight = 80.sp, color = Color.White, fontWeight = FontWeight.Bold,
                )
            }
            Button(
                onClick = { open(completed) },
                colors = ButtonDefaults.buttonColors(containerColor = gold, contentColor = Ink),
                modifier = Modifier.fillMaxWidth().heightIn(min = 62.dp),
            ) {
                Text(if (completed == 0 && checkpoint == 0) "▶  Başla" else "▶  Devam et",
                    fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (completed > 0) {
        MainButton("↻", "Dersleri tekrar et", filled = current == null, onClick = review)
    }
    Text("Ders yolum", fontSize = 22.sp, fontWeight = FontWeight.Bold)
    val start = (completed - 1).coerceIn(0, (lessons.size - 5).coerceAtLeast(0))
    val path = lessons.drop(start).take(5)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        path.forEachIndexed { position, item ->
            val active = item.index == completed
            val done = item.index < completed
            val shift = listOf(0, 42, 0, -42, 0)[position]
            val label = item.upper.ifEmpty { item.pictures.first() }
            val tone = when {
                active -> gold
                done -> Accent
                else -> Color(0xFFDFE7F4)
            }
            Button(
                onClick = { open(item.index) }, enabled = done || active,
                modifier = Modifier.offset(x = shift.dp).size(width = 112.dp, height = 64.dp)
                    .semantics { contentDescription = "${item.index + 1}. ders, ${item.name.ifEmpty { item.word }}" },
                colors = ButtonDefaults.buttonColors(
                    containerColor = tone, contentColor = if (done) Color.White else Ink,
                    disabledContainerColor = tone, disabledContentColor = Color(0xFF52617A),
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
                contentPadding = PaddingValues(4.dp),
            ) {
                Text(when {
                    done -> "✓ $label"
                    active -> "▶ $label"
                    else -> label
                }, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            if (position < path.lastIndex) {
                Box(Modifier.offset(x = (if (position < 2) 21 else -21).dp)
                    .size(7.dp, 14.dp).background(if (done) Accent else Color(0xFFC2CEE2)))
            }
        }
    }
}

@Composable
private fun Cats(width: Int) {
    Image(
        painterResource(R.drawable.maya_linda),
        contentDescription = "Maya ve pati kaldıran Linda",
        modifier = Modifier.width(width.dp).aspectRatio(1.2f),
    )
}

@Composable
private fun MatchLetter(lesson: Lesson, step: Step, lessons: List<Lesson>, prompt: (String) -> Unit, next: () -> Unit) {
    val example = if (step == Step.FindUpper || step == Step.Pair) lesson.upper else lesson.letter
    val upper = step == Step.FindUpper || step == Step.Reverse
    val pair = step == Step.Pair || step == Step.Reverse
    fun symbol(item: Lesson) = if (upper) item.upper else item.letter
    val target = symbol(lesson)
    val choices = rememberSaveable {
        val others = lessons.filter { it.letter.isNotEmpty() && it != lesson }
        val pool = others.take(lesson.index).takeLast(6).ifEmpty { others.take(4) }
        (pool.shuffled().take(if (pair) 2 else 1).map(::symbol) + target).shuffled().toTypedArray()
    }
    var picked by rememberSaveable { mutableStateOf("") }
    val correct = picked == target
    val reveal = pair && picked.isNotEmpty() && !correct
    Row(horizontalArrangement = Arrangement.Center) {
        LetterModel(example, Modifier.size(128.dp))
        if (pair && (correct || reveal)) LetterModel(target, Modifier.size(128.dp))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        choices.forEach { item ->
            val tint = when {
                picked != item -> Color.White
                correct -> Color(0xFFB3F3D4)
                else -> Color(0xFFFFDEBD)
            }
            LetterModel(item, Modifier.weight(1f).height(120.dp).clip(RoundedCornerShape(20.dp))
                .background(tint).clickable(enabled = !correct) {
                    picked = item
                    prompt(if (item == target) "correct" else "retry")
                })
        }
    }
    if (picked.isNotEmpty()) Feedback(correct)
    NextButton(next, correct)
}
