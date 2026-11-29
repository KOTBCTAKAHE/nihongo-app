package com.nihongo.app.ui.screens.games

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nihongo.app.data.tts.Sfx
import com.nihongo.app.domain.exercise.ChoiceExercise
import com.nihongo.app.domain.exercise.ExerciseGenerator
import com.nihongo.app.domain.game.KanjiRarity
import com.nihongo.app.domain.game.Rarity
import com.nihongo.app.domain.model.ItemType
import com.nihongo.app.domain.model.StudyItem
import com.nihongo.app.domain.repository.GameState
import com.nihongo.app.domain.repository.GameStateRepository
import com.nihongo.app.domain.repository.StudyRepository
import com.nihongo.app.ui.components.Confetti
import com.nihongo.app.ui.components.FuriganaText
import com.nihongo.app.ui.components.GameButton
import com.nihongo.app.ui.components.GameColorSets
import com.nihongo.app.ui.components.GameColors
import com.nihongo.app.ui.components.GameOption
import com.nihongo.app.ui.components.GameProgress
import com.nihongo.app.ui.components.LocalSfx
import com.nihongo.app.ui.components.LocalTts
import com.nihongo.app.ui.components.Mascot
import com.nihongo.app.ui.components.MascotSays
import com.nihongo.app.ui.components.Mood
import com.nihongo.app.ui.components.NihongoScaffold
import com.nihongo.app.ui.components.OptionState
import com.nihongo.app.ui.components.SectionCard
import com.nihongo.app.ui.theme.JpFamily
import com.nihongo.app.ui.theme.JpText
import com.nihongo.app.ui.theme.Palette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.random.Random

const val GAME_LIGHTNING = "lightning"
const val GAME_PAIRS = "pairs"
const val GAME_CATCH = "catch"

@HiltViewModel
class GamesViewModel @Inject constructor(
    private val study: StudyRepository,
    gameState: GameStateRepository,
    private val gameStateRepo: GameStateRepository,
) : ViewModel() {
    val state: StateFlow<GameState> = gameState.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GameState())
    val items = MutableStateFlow<List<StudyItem>>(emptyList())
    val album = MutableStateFlow<List<Pair<StudyItem, Double?>>>(emptyList())
    val lastRecord = MutableStateFlow(false)

    init {
        viewModelScope.launch { items.value = study.practiceItems() }
    }

    fun loadAlbum() {
        viewModelScope.launch { album.value = study.kanjiAlbum() }
    }

    fun finishGame(game: String, score: Int, xp: Int, coins: Int, seconds: Long, correct: Int, answered: Int) {
        viewModelScope.launch {
            lastRecord.value = gameStateRepo.recordBest(game, score)
            study.rewardGame(xp, coins, seconds, correct, answered)
        }
    }
}

// ---------------- Хаб ----------------

private data class GameTile(val route: String, val emoji: String, val title: String, val subtitle: String, val colors: GameColors)

@Composable
fun GamesScreen(onOpen: (String) -> Unit, viewModel: GamesViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val tiles = listOf(
        GameTile(GAME_LIGHTNING, "⚡", "Молния", "60 секунд — ответь на максимум вопросов", GameColorSets.Orange),
        GameTile(GAME_PAIRS, "🃏", "Найди пару", "Соедини знак и чтение на скорость", GameColorSets.Purple),
        GameTile(GAME_CATCH, "🌧️", "Поймай слог", "Лови падающие знаки, пока они не упали", GameColorSets.Sky),
        GameTile("album", "🎴", "Альбом кандзи", "Собирай карточки: обычные, редкие, золотые", GameColorSets.Gold),
    )
    NihongoScaffold(title = "Игры") { modifier ->
        Column(
            modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            MascotSays("Отдохни от уроков — поиграем! Игры тренируют то, что ты уже выучил 🎮", Mood.CHEER)
            tiles.forEach { t ->
                val best = state.best[t.route]
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                        .background(Brush.linearGradient(listOf(t.colors.face, t.colors.edge)))
                        .clickable { onOpen(t.route) }
                        .padding(18.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(t.emoji, fontSize = 44.sp)
                        Column(Modifier.weight(1f)) {
                            Text(t.title, style = MaterialTheme.typography.titleLarge, color = t.colors.content)
                            Text(t.subtitle, style = MaterialTheme.typography.bodyMedium, color = t.colors.content.copy(alpha = 0.9f))
                            if (best != null) Text("🏆 Рекорд: $best", style = MaterialTheme.typography.labelLarge, color = t.colors.content)
                        }
                        Text("▶", fontSize = 28.sp, color = t.colors.content)
                    }
                }
            }
        }
    }
}

// ---------------- Молния ----------------

private fun quickQuestion(items: List<StudyItem>, r: Random): ChoiceExercise? {
    if (items.size < 4) return null
    val gen = ExerciseGenerator(r)
    val it = items.random(r)
    return when (it.type) {
        ItemType.KANA -> gen.kanaReading(it, items)
        ItemType.KANJI -> gen.kanjiMeaning(it, items)
        else -> gen.wordRecognition(it, items)?.copy(hint = null)
    }
}

@Composable
fun LightningScreen(onBack: () -> Unit, viewModel: GamesViewModel = hiltViewModel()) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val record by viewModel.lastRecord.collectAsStateWithLifecycle()
    val sfx = LocalSfx.current
    val random = remember { Random(System.nanoTime()) }
    var running by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    var left by remember { mutableIntStateOf(60) }
    var score by remember { mutableIntStateOf(0) }
    var answered by remember { mutableIntStateOf(0) }
    var step by remember { mutableIntStateOf(0) }
    var question by remember { mutableStateOf<ChoiceExercise?>(null) }
    var flash by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        while (left > 0) {
            delay(1000)
            left--
            if (left in 1..5) sfx?.play(Sfx.TICK)
        }
        running = false
        finished = true
        sfx?.play(Sfx.COMPLETE)
        viewModel.finishGame(GAME_LIGHTNING, score, xp = score * 3, coins = score, seconds = 60, correct = score, answered = answered)
    }

    NihongoScaffold(title = "⚡ Молния", onBack = onBack) { modifier ->
        Box(modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when {
                    finished -> GameOver("⚡", score, "верных ответов", record, "+${score * 3} XP · 🪙 +$score",
                        onAgain = { finished = false; left = 60; score = 0; answered = 0; question = quickQuestion(items, random); running = true },
                        onBack = onBack)
                    !running -> StartPanel("Отвечай как можно быстрее! За каждый верный ответ — 3 XP и монетка.", items.size >= 4) {
                        question = quickQuestion(items, random); running = true
                    }
                    else -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("⏱ $left", style = MaterialTheme.typography.headlineSmall, color = if (left <= 10) Palette.Red else MaterialTheme.colorScheme.onSurface)
                            GameProgress(left / 60f, Modifier.weight(1f), color = Palette.Orange)
                            Text("✅ $score", style = MaterialTheme.typography.headlineSmall, color = Palette.Green)
                        }
                        val q = question
                        if (q != null) {
                            key(step) {
                                val pop by animateFloatAsState(if (flash == null) 1f else 1.08f, label = "f")
                                Column(Modifier.fillMaxWidth().graphicsLayer { scaleX = pop; scaleY = pop }, horizontalAlignment = Alignment.CenterHorizontally) {
                                    FuriganaText(q.prompt, style = JpText.display(), center = true, showFurigana = false)
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    q.options.forEachIndexed { i, opt ->
                                        GameOption(OptionState.IDLE, onClick = {
                                            val ok = i == q.correctIndex
                                            answered++
                                            if (ok) { score++; sfx?.play(Sfx.CORRECT) } else sfx?.play(Sfx.WRONG)
                                            flash = ok
                                            question = quickQuestion(items, random)
                                            step++
                                        }, modifier = Modifier.fillMaxWidth()) {
                                            if (q.japaneseOptions) FuriganaText(opt, style = JpText.title(), center = true)
                                            else Text(opt, style = MaterialTheme.typography.titleMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (finished && score > 0) Confetti()
        }
    }
}

// ---------------- Найди пару ----------------

private data class Card(val id: Int, val pair: Int, val text: String, val japanese: Boolean)

@Composable
fun PairsScreen(onBack: () -> Unit, viewModel: GamesViewModel = hiltViewModel()) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val record by viewModel.lastRecord.collectAsStateWithLifecycle()
    val sfx = LocalSfx.current
    val tts = LocalTts.current
    var round by remember { mutableIntStateOf(0) }
    var started by remember { mutableStateOf(false) }
    val cards = remember(round, items) {
        val r = Random(System.nanoTime())
        val chosen = items.distinctBy { it.japanese }.shuffled(r).take(6)
        chosen.flatMapIndexed { i, it ->
            listOf(
                Card(i * 2, i, it.japanese, true),
                Card(i * 2 + 1, i, if (it.type == ItemType.KANA) it.romaji else it.meaning, false),
            )
        }.shuffled(r)
    }
    val matched = remember(round) { mutableStateListOf<Int>() }
    var selected by remember(round) { mutableStateOf<Card?>(null) }
    var wrong by remember(round) { mutableStateOf<Pair<Int, Int>?>(null) }
    var mistakes by remember(round) { mutableIntStateOf(0) }
    var startedAt by remember(round) { mutableLongStateOf(System.currentTimeMillis()) }
    var seconds by remember(round) { mutableIntStateOf(0) }
    val done = cards.isNotEmpty() && matched.size == cards.size
    var finalScore by remember(round) { mutableIntStateOf(0) }

    LaunchedEffect(started, round, done) {
        while (started && !done) { delay(1000); seconds = ((System.currentTimeMillis() - startedAt) / 1000).toInt() }
        if (started && done) {
            finalScore = (1000 - seconds * 10 - mistakes * 25).coerceAtLeast(50)
            sfx?.play(Sfx.COMPLETE)
            viewModel.finishGame(GAME_PAIRS, finalScore, xp = 20, coins = 10, seconds = seconds.toLong(), correct = 6, answered = 6 + mistakes)
        }
    }
    LaunchedEffect(wrong) { if (wrong != null) { delay(600); wrong = null } }

    NihongoScaffold(title = "🃏 Найди пару", onBack = onBack) { modifier ->
        Box(modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when {
                    !started -> StartPanel("Найди 6 пар: знак и его чтение (или слово и перевод). Чем быстрее — тем больше очков!", items.size >= 6) {
                        started = true; startedAt = System.currentTimeMillis()
                    }
                    done -> GameOver("🃏", finalScore, "очков · $seconds с · ошибок: $mistakes", record, "+20 XP · 🪙 +10",
                        onAgain = { round++; started = true }, onBack = onBack)
                    else -> {
                        Row { Text("⏱ $seconds с", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f)); Text("❌ $mistakes", style = MaterialTheme.typography.titleLarge) }
                        LazyVerticalGrid(GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(cards, key = { it.id }) { c ->
                                val isMatched = c.id in matched
                                val isWrong = wrong?.let { c.id == it.first || c.id == it.second } == true
                                val st = when {
                                    isMatched -> OptionState.CORRECT
                                    isWrong -> OptionState.WRONG
                                    selected?.id == c.id -> OptionState.SELECTED
                                    else -> OptionState.IDLE
                                }
                                val alpha by animateFloatAsState(if (isMatched) 0.35f else 1f, label = "m")
                                GameOption(st, onClick = {
                                    if (isMatched || wrong != null) return@GameOption
                                    val s = selected
                                    if (c.japanese) tts?.speak(c.text)
                                    when {
                                        s == null -> { selected = c; sfx?.play(Sfx.TAP) }
                                        s.id == c.id -> selected = null
                                        s.pair == c.pair -> { matched += listOf(s.id, c.id); selected = null; sfx?.play(Sfx.CORRECT) }
                                        else -> { wrong = s.id to c.id; selected = null; mistakes++; sfx?.play(Sfx.WRONG) }
                                    }
                                }, modifier = Modifier.aspectRatio(1f).graphicsLayer { this.alpha = alpha }) {
                                    if (c.japanese) Text(c.text, fontFamily = JpFamily, fontSize = if (c.text.length > 2) 20.sp else 30.sp, textAlign = TextAlign.Center)
                                    else Text(c.text, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, maxLines = 3)
                                }
                            }
                        }
                    }
                }
            }
            if (done) Confetti()
        }
    }
}

// ---------------- Поймай слог ----------------

private data class Drop(val id: Long, val lane: Int, val item: StudyItem, var y: Float)

@Composable
fun CatchScreen(onBack: () -> Unit, viewModel: GamesViewModel = hiltViewModel()) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val record by viewModel.lastRecord.collectAsStateWithLifecycle()
    val sfx = LocalSfx.current
    val pool = remember(items) { items.filter { it.japanese.length <= 3 }.ifEmpty { items } }
    var running by remember { mutableStateOf(false) }
    var over by remember { mutableStateOf(false) }
    var score by remember { mutableIntStateOf(0) }
    var lives by remember { mutableIntStateOf(3) }
    var target by remember { mutableStateOf<StudyItem?>(null) }
    val drops = remember { mutableStateListOf<Drop>() }
    var tick by remember { mutableLongStateOf(0L) }
    val random = remember { Random(System.nanoTime()) }
    var seconds by remember { mutableIntStateOf(0) }

    fun newWave() {
        val t = pool.random(random)
        target = t
        val others = pool.filter { it.id != t.id && it.japanese != t.japanese }.shuffled(random).take(3)
        val wave = (others + t).shuffled(random)
        drops.clear()
        wave.forEachIndexed { lane, it -> drops += Drop(random.nextLong(), lane, it, -0.15f - random.nextFloat() * 0.25f) }
    }

    fun lose() {
        lives--
        sfx?.play(Sfx.WRONG)
        if (lives <= 0) {
            running = false; over = true
            sfx?.play(Sfx.COMPLETE)
            viewModel.finishGame(GAME_CATCH, score, xp = score * 2, coins = score, seconds = seconds.toLong(), correct = score, answered = score + 3)
        } else newWave()
    }

    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = 0L
        var acc = 0f
        while (running) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = (now - last) / 1e9f
                    val speed = 0.16f + score * 0.012f
                    drops.forEach { it.y += dt * speed }
                    acc += dt
                    if (acc >= 1f) { seconds++; acc -= 1f }
                    tick = now
                }
                last = now
            }
            val t = target
            if (t != null && drops.any { it.item.id == t.id && it.y > 1.0f }) lose()
        }
    }

    NihongoScaffold(title = "🌧️ Поймай слог", onBack = onBack) { modifier ->
        Box(modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    over -> GameOver("🌧️", score, "пойманных знаков", record, "+${score * 2} XP · 🪙 +$score",
                        onAgain = { score = 0; lives = 3; seconds = 0; over = false; newWave(); running = true }, onBack = onBack)
                    !running -> StartPanel("Сверху падают знаки. Нажми на тот, что соответствует подсказке, пока он не упал! Ошибка или пропуск — минус жизнь.", pool.size >= 4) {
                        newWave(); running = true
                    }
                    else -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("❤️".repeat(lives) + "🤍".repeat(3 - lives), fontSize = 22.sp, modifier = Modifier.weight(1f))
                            Text("✅ $score", style = MaterialTheme.typography.headlineSmall, color = Palette.Green)
                        }
                        val t = target
                        if (t != null) {
                            Box(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.tertiaryContainer).padding(12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Поймай: «${if (t.type == ItemType.KANA) t.romaji else t.meaning}»", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                            }
                        }
                        BoxWithConstraints(
                            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(20.dp))
                                .background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.surfaceContainer))),
                        ) {
                            val laneW = maxWidth / 4
                            val h = maxHeight
                            @Suppress("UNUSED_EXPRESSION") tick
                            drops.forEach { d ->
                                Box(
                                    Modifier
                                        .offset(x = laneW * d.lane + 6.dp, y = h * d.y.coerceAtLeast(-0.2f))
                                        .size(laneW - 12.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(Color.White)
                                        .border(3.dp, Palette.Sky, RoundedCornerShape(18.dp))
                                        .clickable {
                                            if (!running) return@clickable
                                            if (d.item.id == t?.id) {
                                                score++; sfx?.play(Sfx.CORRECT); newWave()
                                            } else lose()
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(d.item.japanese, fontFamily = JpFamily, fontWeight = FontWeight.Bold,
                                        fontSize = if (d.item.japanese.length > 1) 18.sp else 30.sp, color = Color(0xFF3C3C3C))
                                }
                            }
                        }
                    }
                }
            }
            if (over && score > 0) Confetti()
        }
    }
}

// ---------------- Альбом кандзи ----------------

@Composable
fun KanjiAlbumScreen(onBack: () -> Unit, viewModel: GamesViewModel = hiltViewModel()) {
    val album by viewModel.album.collectAsStateWithLifecycle()
    val tts = LocalTts.current
    LaunchedEffect(Unit) { viewModel.loadAlbum() }
    val rarities = album.map { (_, s) -> KanjiRarity.of(s != null, s ?: 0.0) }
    NihongoScaffold(title = "🎴 Альбом кандзи", onBack = onBack) { modifier ->
        LazyVerticalGrid(
            GridCells.Fixed(4), modifier, contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                SectionCard {
                    Text("Собрано ${rarities.count { it != Rarity.LOCKED }} из ${album.size}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "⚪ Обычная — кандзи изучен · 🔵 Редкая — помните дольше недели · 🟡 Золотая — дольше месяца. " +
                            "Повторяйте карточки, чтобы улучшать коллекцию!",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("⚪ ${rarities.count { it == Rarity.COMMON }}")
                        Text("🔵 ${rarities.count { it == Rarity.RARE }}")
                        Text("🟡 ${rarities.count { it == Rarity.GOLD }}")
                    }
                }
            }
            items(album.size) { i ->
                val (k, s) = album[i]
                val r = rarities[i]
                val (bg, border) = when (r) {
                    Rarity.LOCKED -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.outlineVariant
                    Rarity.COMMON -> MaterialTheme.colorScheme.surfaceContainer to MaterialTheme.colorScheme.outline
                    Rarity.RARE -> MaterialTheme.colorScheme.tertiaryContainer to Palette.Sky
                    Rarity.GOLD -> Color(0xFFFFF3C4) to Palette.Gold
                }
                Column(
                    Modifier.aspectRatio(0.78f).clip(RoundedCornerShape(14.dp)).background(bg)
                        .border(if (r == Rarity.GOLD) 3.dp else 2.dp, border, RoundedCornerShape(14.dp))
                        .clickable(enabled = r != Rarity.LOCKED) { tts?.speak(k.speech) }
                        .padding(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(if (r == Rarity.LOCKED) "？" else k.japanese, fontFamily = JpFamily, fontSize = 30.sp,
                        color = if (r == Rarity.LOCKED) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface)
                    Text(if (r == Rarity.LOCKED) "" else k.meaning, style = MaterialTheme.typography.labelSmall, maxLines = 1, textAlign = TextAlign.Center)
                    if (r == Rarity.GOLD) Text("★", color = Palette.Gold)
                    @Suppress("UNUSED_VARIABLE") val unused = s
                }
            }
        }
    }
}

// ---------------- Общие панели ----------------

@Composable
private fun StartPanel(text: String, enabled: Boolean, onStart: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Mascot(Mood.CHEER, size = 130.dp)
        Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (!enabled) Text("Пройдите пару уроков, чтобы было из чего играть 🙂", style = MaterialTheme.typography.bodySmall)
        GameButton("Старт!", onClick = onStart, enabled = enabled, modifier = Modifier.fillMaxWidth(), colors = GameColorSets.Orange)
    }
}

@Composable
private fun GameOver(emoji: String, score: Int, label: String, record: Boolean, reward: String, onAgain: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Mascot(if (score > 0) Mood.CHEER else Mood.SAD, size = 120.dp)
        Text("$emoji $score", style = MaterialTheme.typography.displayMedium)
        Text(label, style = MaterialTheme.typography.titleMedium)
        if (record) Text("🏆 Новый рекорд!", style = MaterialTheme.typography.titleLarge, color = Palette.Orange)
        Text(reward, style = MaterialTheme.typography.titleMedium, color = Palette.GoldDark)
        GameButton("Ещё раз", onClick = onAgain, modifier = Modifier.fillMaxWidth(), colors = GameColorSets.Orange)
        GameButton("К играм", onClick = onBack, modifier = Modifier.fillMaxWidth(), colors = GameColorSets.Sky)
    }
}
