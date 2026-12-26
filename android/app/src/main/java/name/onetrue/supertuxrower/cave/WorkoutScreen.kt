package name.onetrue.supertuxrower.cave

import android.content.Context
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.roundToInt
import name.onetrue.supertuxrower.DebugCommands
import name.onetrue.supertuxrower.NAV
import name.onetrue.supertuxrower.cave.CaveGame
import name.onetrue.supertuxrower.cave.Cue
import name.onetrue.supertuxrower.cave.CueGate
import name.onetrue.supertuxrower.model.Piece
import name.onetrue.supertuxrower.model.describe
import name.onetrue.supertuxrower.model.formatClock
import name.onetrue.supertuxrower.model.targetName
import name.onetrue.supertuxrower.sensor.Rower
import name.onetrue.supertuxrower.sensor.SimRowerSource
import name.onetrue.supertuxrower.steer
import name.onetrue.supertuxrower.ui.Deep
import name.onetrue.supertuxrower.ui.GameBar
import name.onetrue.supertuxrower.ui.Ice
import name.onetrue.supertuxrower.ui.Ink
import name.onetrue.supertuxrower.ui.InkMuted
import name.onetrue.supertuxrower.ui.Label
import name.onetrue.supertuxrower.ui.PanelColor
import name.onetrue.supertuxrower.ui.SettingsPanel
import name.onetrue.supertuxrower.ui.Swatch
import name.onetrue.supertuxrower.ui.WorkoutStrip
import name.onetrue.supertuxrower.ui.color
import name.onetrue.supertuxrower.ui.numbers
import name.onetrue.supertuxrower.workout.Phase
import name.onetrue.supertuxrower.workout.WorkoutRunner
import name.onetrue.supertuxrower.workout.WorkoutView

@Composable
fun WorkoutScreen(
    runner: WorkoutRunner,
    rower: Rower,
    sim: SimRowerSource?,
    onSaveSettings: (smoothing: Double, battery: Double) -> Unit,
    onDone: () -> Unit,
) {
    var view by remember { mutableStateOf(runner.view()) }
    // Read only in the scene's drawing and the score, so a frame doesn't recompose the whole screen.
    val frame = remember { mutableLongStateOf(0L) }
    val game = remember { CaveGame() }
    val context = LocalContext.current
    val audio = remember { GameAudio(context) }
    DisposableEffect(audio) { onDispose { audio.release() } }
    val settings = remember { context.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    var volume by remember { mutableStateOf(settings.getFloat("volume", 0.7f)) }
    var muted by remember { mutableStateOf(settings.getBoolean("muted", false)) }
    LaunchedEffect(volume, muted) {
        audio.volume = if (muted) 0f else volume
        settings.edit().putFloat("volume", volume).putBoolean("muted", muted).apply()
    }
    // Settings change this workout's judging; saving keeps them on the profile too.
    var smoothing by remember { mutableStateOf(runner.effort.window) }
    var battery by remember { mutableStateOf(runner.effort.capacity) }
    var saved by remember { mutableStateOf(true) }
    var settingsOpen by remember { mutableStateOf(false) }
    val gate = remember { CueGate() }
    var paused by remember { mutableStateOf(false) }
    // Coming out of a pause counts down first, still frozen, so you can get back on the handle.
    var resumeIn by remember { mutableStateOf<Double?>(null) }
    var grace by remember { mutableStateOf(0.0) }
    // After the last piece Tux swims out of the cave; then a card, then the stats.
    var finished by remember { mutableStateOf(0.0) }
    var leaving by remember { mutableStateOf(false) }
    // Leaving fades to the stats rather than cutting.
    var fade by remember { mutableStateOf(0f) }
    fun resume() {
        settingsOpen = false
        if (paused && resumeIn == null) resumeIn = RESUME_COUNTDOWN
    }
    fun pause() {
        paused = true
        resumeIn = null
    }
    LaunchedEffect(runner) {
        DebugCommands.commands.collect {
            when (it.lowercase()) {
                "pause" -> pause()
                "resume" -> resume()
                "skip" -> runner.skip()
                "end" -> runner.finish()
                "mute" -> muted = true
                "unmute" -> muted = false
                "settings" -> { settingsOpen = true; pause() }
                else -> when {
                    it.startsWith("volume ") -> it.substringAfter(' ').toFloatOrNull()?.let { v -> volume = (v / 100).coerceIn(0f, 1f); muted = false }
                    it.startsWith("eat ") -> CaveGame.Food.entries.firstOrNull { f -> f.name.equals(it.substringAfter(' '), ignoreCase = true) }?.let(game::treat)
                }
            }
        }
    }
    LaunchedEffect(paused) { Log.i(NAV, if (paused) "Paused" else "Running") }

    LaunchedEffect(runner) {
        var last = 0L
        var sinceView = 0.0
        var logged = ""
        var bonks = 0
        var heardPhase = runner.phase
        var heardIndex = runner.index
        var heardTick = 0
        while (fade < 1f) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0.0 else (now - last) / 1e9
                last = now
                val s = rower.snapshot()
                resumeIn?.let { left ->
                    if (left - dt > 0) {
                        resumeIn = left - dt
                        val tick = ceil(left - dt).toInt()
                        if (tick != ceil(left).toInt()) audio.play(Cue.TICK)
                    } else {
                        resumeIn = null
                        paused = false
                        game.easeIn()
                        audio.play(Cue.GO)
                    }
                }
                runner.paused = paused
                runner.update(dt, s)
                sim?.let { steer(it, runner) }
                // Paused, the world holds still: no swimming, bubbles or animation.
                if (!paused) game.update(dt, runner, s)
                while (game.cues.isNotEmpty()) game.cues.removeFirst().let { (cue, variant) -> audio.play(cue, variant) }
                // A chime as each piece starts and as each rest starts, and ticks counting a rest down.
                if (runner.phase != heardPhase || runner.index != heardIndex) {
                    if (runner.phase == Phase.WORK) audio.play(Cue.PIECE_START)
                    if (runner.phase == Phase.REST) audio.play(Cue.REST_START)
                    heardPhase = runner.phase
                    heardIndex = runner.index
                }
                val restTick = if (view.phase == Phase.REST) view.restSeconds?.let { ceil(it).toInt() } ?: 0 else 0
                if (restTick != heardTick && restTick in 1..3) audio.play(Cue.TICK)
                heardTick = restTick
                audio.ambience(on = !paused, volume = 0.25f + 0.2f * (1 - game.light.toFloat()))
                val step = "${runner.phase} ${runner.index + 1}/${runner.workout.pieces.size} ${runner.piece?.band?.name ?: "free"}"
                if (step != logged) {
                    logged = step
                    Log.i(NAV, "Workout $step")
                }
                if (game.bonks != bonks) {
                    bonks = game.bonks
                    val c = game.sliceAt(game.metres)
                    Log.i(NAV, "Bonk at %.0f m: y %.2f, cave %.2f to %.2f, power %.0f W (%s)".format(
                        game.metres, game.y, c?.floor ?: 0.0, c?.ceiling ?: 0.0, s.smoothWatts, runner.profile.band(s.smoothWatts).name))
                }
                if (leaving) fade = (fade + dt.toFloat() / 0.6f).coerceAtMost(1f)
                frame.longValue++
                // The overlay only needs a few updates a second; the scene redraws every frame.
                // Paused, it holds still too, rather than showing the flywheel spinning down.
                sinceView += dt
                if (sinceView >= 0.1 && !paused) {
                    sinceView = 0.0
                    view = runner.view()
                    grace = if (runner.phase == Phase.WORK) game.holdLeft else 0.0
                    finished = game.finishedFor
                    if (finished > FINISH_TIMEOUT) leaving = true
                }
            }
        }
        onDone()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(Deep)) {
            val waiting = paused && resumeIn == null
            GameBar(
                volume, muted, onVolume = { volume = it; muted = false }, onMute = { muted = !muted },
                paused = waiting, onPause = ::pause, onResume = ::resume,
                onSettings = { settingsOpen = true; pause() },
                onEnd = { Log.i(NAV, "End"); runner.finish() },
                canPause = view.phase != Phase.DONE,
            ) {
                WorkoutStrip(view, simulated = sim != null)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                GameScene(game, { frame.longValue }, runner::meter, Modifier.fillMaxSize()) { cue, key ->
                    // Big creatures are far off, so a little quieter.
                    if (gate.pass(cue, key, game.clock)) audio.play(cue, volume = if (cue in DISTANT) 0.6f else 0.8f)
                }
                Score(
                    game, { frame.longValue },
                    Modifier.align(Alignment.TopCenter).padding(top = 16.dp)
                        .background(Deep.copy(alpha = 0.55f), RoundedCornerShape(12.dp)).padding(horizontal = 20.dp, vertical = 8.dp),
                )
                val cardAt = Modifier.align(Alignment.Center)
                when {
                    resumeIn != null -> GameCard(view.piece?.band?.color(), cardAt) {
                        Label("Get ready")
                        Text("${ceil(resumeIn!!).toInt()}", style = numbers(96, FontWeight.Bold, view.piece?.band?.color() ?: Ink))
                        Text("Take hold of the handle.", color = InkMuted, fontSize = 20.sp)
                    }
                    paused -> {}
                    view.phase == Phase.DONE -> if (finished > 2.5) FinishCard(game, runner, cardAt) { leaving = true }
                    view.phase == Phase.READY -> ReadyCard(view, cardAt)
                    grace > 0 -> GraceCard(view, grace, cardAt)
                }
                if (paused && resumeIn == null && settingsOpen) {
                    Box(Modifier.fillMaxSize().background(Deep.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                        SettingsPanel(
                            smoothing, battery,
                            onSmoothing = { smoothing = it; runner.effort.window = it; saved = false },
                            onBattery = { battery = it; runner.effort.capacity = it; saved = false },
                            saved = saved,
                            onSave = { onSaveSettings(smoothing, battery); saved = true },
                            onClose = { settingsOpen = false; resume() },
                        )
                    }
                } else if (paused && resumeIn == null) {
                    Column(
                        Modifier.fillMaxSize().background(Deep.copy(alpha = 0.6f)).clickable { resume() },
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("Paused", style = MaterialTheme.typography.displayMedium, color = Ink)
                        Spacer(Modifier.height(24.dp))
                        Button(::resume) { Text("Resume", fontSize = 24.sp) }
                    }
                }
            }
        }
        if (fade > 0f) Box(Modifier.fillMaxSize().background(Deep.copy(alpha = fade)))
    }
}

/** Before the first stroke, over the cave: pull to begin, and the first piece. */
@Composable
private fun ReadyCard(v: WorkoutView, modifier: Modifier) {
    GameCard(v.piece?.band?.color(), modifier) {
        Label("Ready")
        Text("Pull to start", style = numbers(52))
        v.piece?.let {
            Spacer(Modifier.height(4.dp))
            Label("Next")
            TargetLine(it)
        }
    }
}

/** The end of the workout: a few highlights while Tux swims up into the light. */
@Composable
private fun FinishCard(game: CaveGame, runner: WorkoutRunner, modifier: Modifier, onContinue: () -> Unit) {
    GameCard(Ice, modifier) {
        Label("Workout complete")
        Text(runner.workout.name, style = numbers(52, FontWeight.Bold))
        Text("${formatClock(runner.elapsed)}  ·  ${runner.distance.roundToInt()} m", style = numbers(28, color = InkMuted))
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Highlight("Fish", "${game.score}")
            Highlight("Golden", "${game.goldCaught}")
            Highlight("Best streak", "${game.bestStreak}")
            Highlight("Bonks", "${game.bonks}")
        }
        Spacer(Modifier.height(6.dp))
        Button(onContinue) { Text("See your stats", fontSize = 20.sp) }
    }
}

@Composable
private fun Highlight(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = numbers(36, FontWeight.Bold))
        Label(label)
    }
}

/** Seconds after the end before moving on to the stats by itself. */
private const val FINISH_TIMEOUT = 30.0

/** The start, or coming back from a pause: Tux is held while you get up to speed. */
@Composable
private fun GraceCard(v: WorkoutView, seconds: Double, modifier: Modifier) {
    GameCard(v.piece?.band?.color(), modifier) {
        Label("Get up to speed")
        Text("${ceil(seconds).toInt()}", style = numbers(72, FontWeight.Bold))
        v.piece?.let { TargetLine(it) }
        Text("Tux holds steady until then.", color = InkMuted, fontSize = 20.sp)
    }
}

/** A card over the cave, edged in [accent] (the band coming up, usually). */
@Composable
private fun GameCard(accent: Color?, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.width(560.dp).background(PanelColor.copy(alpha = 0.88f), RoundedCornerShape(20.dp))
            .border(2.dp, (accent ?: InkMuted).copy(alpha = 0.7f), RoundedCornerShape(20.dp))
            .padding(horizontal = 36.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

private const val RESUME_COUNTDOWN = 3.0

private val DISTANT = setOf(Cue.WHALE_SONG, Cue.ORCA, Cue.BELUGA)

@Composable
private fun Score(game: CaveGame, frame: () -> Long, modifier: Modifier) {
    frame() // The score can change on any frame.
    val combo = if (game.multiplier > 1) "   ·   ×${game.multiplier}" else ""
    Text(
        "Fish ${game.score}   ·   Streak ${game.combo}$combo   ·   Bonks ${game.bonks}   ·   ${game.depth.roundToInt()} m deep",
        modifier, color = Ink, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
    )
}

@Composable
private fun TargetLine(piece: Piece) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Swatch(piece.band)
        Spacer(Modifier.width(12.dp))
        val rate = piece.rate?.let { " · rate ${it.first}–${it.last}" } ?: ""
        Text("${piece.goal.describe()} · ${piece.targetName()}$rate", style = numbers(28))
    }
}

