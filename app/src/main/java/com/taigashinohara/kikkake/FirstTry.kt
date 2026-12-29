package com.taigashinohara.kikkake

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

internal const val TRY_SECONDS = 10

// 音量が変わった合図。公開定数はないが、値は音量の設定から読み直す
private const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"

private fun Context.mediaMuted() =
    getSystemService(AudioManager::class.java)?.getStreamVolume(AudioManager.STREAM_MUSIC) == 0

// 1回ぶんの玉の動き。当たった時と、動き終わった時を待つ
private class MarbleRun { val hit = CompletableDeferred<Unit>(); val finished = CompletableDeferred<Unit>() }

internal enum class TryPhase { CHOOSE, WAITING, ROLLING, RESULT }
internal enum class TryResult { WORKED, STOPPED, FAILED }

internal data class TryOutcome(val result: TryResult, val title: String, val detail: String)

// 結果の文。端末が動いた時だけ「できた」と言い、門で止まった時と動作に失敗した時は分けて伝える
internal fun tryOutcome(cause: String, action: ActionType, gated: Boolean, passed: Boolean, failure: String?): TryOutcome {
    val effect = if (action == ActionType.SPEAK) "スマホが話しました。" else "スマホがふるえました。"
    return when {
        !passed -> TryOutcome(TryResult.STOPPED, "門で止まりました",
            "いまは充電していません。挿すと通れます。")
        failure != null -> TryOutcome(TryResult.FAILED, "きっかけは届きました", failure)
        gated -> TryOutcome(TryResult.WORKED, "門を通りました", "充電中なので、$effect")
        else -> TryOutcome(TryResult.WORKED, "できた！", "${cause}ので、$effect")
    }
}

// 最初の「できた」。本人が仕掛けたきっかけで、この端末を実際に1回だけ動かす。
// 保存・履歴・権限には触れず、画面を離れたら取りやめる。
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun FirstTry(onNext: (() -> Unit)? = null) {
    val context = LocalContext.current
    var cable by rememberSaveable { mutableStateOf(false) }
    var voice by rememberSaveable { mutableStateOf(false) }
    var gate by rememberSaveable { mutableStateOf(false) }
    var plugged by remember { mutableStateOf(Engine.isCharging(context)) }
    var muted by remember { mutableStateOf(context.mediaMuted()) }
    var waitForPlug by remember { mutableStateOf(true) }
    var phase by remember { mutableStateOf(TryPhase.CHOOSE) }
    // 仕掛ける前に抜き差しした。何も起きない理由をその場で伝える
    var early by remember { mutableStateOf(false) }
    var left by remember { mutableIntStateOf(TRY_SECONDS) }
    var stopped by remember { mutableStateOf(false) }
    var pulse by remember { mutableLongStateOf(0L) }
    var marble by remember { mutableStateOf<MarbleRun?>(null) }
    var stage by remember { mutableIntStateOf(-1) }
    var outcome by remember { mutableStateOf<TryOutcome?>(null) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == VOLUME_CHANGED) muted = context.mediaMuted()
                else {
                    plugged = intent.action == Intent.ACTION_POWER_CONNECTED
                    if (cable && phase == TryPhase.CHOOSE) early = true
                }
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED); addAction(VOLUME_CHANGED)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) { plugged = Engine.isCharging(context); muted = context.mediaMuted() }
            if (event == Lifecycle.Event.ON_PAUSE && (phase == TryPhase.WAITING || phase == TryPhase.ROLLING)) phase = TryPhase.CHOOSE
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val active = phase == TryPhase.WAITING || phase == TryPhase.ROLLING
    // 待っている間は、始めた時のきっかけ（挿す／抜く）を保つ。見ている最中に言葉を入れ替えない
    val plugIn = if (phase == TryPhase.CHOOSE) !plugged else waitForPlug
    val trigger = when {
        !cable -> TriggerType.TIME
        plugIn -> TriggerType.CHARGING_START
        else -> TriggerType.CHARGING_DONE
    }
    val action = if (voice) ActionType.SPEAK else ActionType.VIBRATE
    val actions = remember(action) { listOf(ActionItem(action)) }

    // 小さい画面や大きい文字では、押したボタンの上に装置が隠れる。動くところを必ず見せる
    val machine = remember { BringIntoViewRequester() }
    LaunchedEffect(active) { if (active) machine.bringIntoView() }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        val speaker = if (voice) TryVoice(context) else null
        try {
            if (cable) snapshotFlow { plugged }.first { it == waitForPlug }
            else for (second in TRY_SECONDS downTo 1) { left = second; delay(1_000) }
            val passed = !gate || Engine.isCharging(context)
            stopped = !passed
            phase = TryPhase.ROLLING
            val rolling = MarbleRun()
            marble = rolling
            pulse++
            // 玉が装置に当たる瞬間に、端末も動かす
            rolling.hit.await()
            val cause = if (!cable) "${TRY_SECONDS}秒たった" else if (waitForPlug) "ケーブルを挿した" else "ケーブルを抜いた"
            val failure = when {
                !passed -> null
                speaker != null -> speaker.say("${cause}よ")
                Engine.vibrate(context) -> null
                else -> "この端末では振動を出せません。「声で話す」でも試せます。"
            }
            rolling.finished.await()
            outcome = tryOutcome(cause, action, gate, passed, failure)
            phase = TryPhase.RESULT
        } finally { speaker?.close() }
    }
    fun start() {
        waitForPlug = !plugged
        left = TRY_SECONDS
        stopped = false
        early = false
        phase = TryPhase.WAITING
    }

    Column(Modifier.fillMaxWidth().panel(20, Palette.CardWhite)) {
        Box(Modifier.bringIntoViewRequester(machine)) {
            Karakuri(trigger, "00:10", actions, if (gate) ConstraintType.CHARGING else ConstraintType.NONE,
                height = 150, run = pulse, preview = true, blocked = stopped,
                onImpact = { marble?.hit?.complete(Unit) }, onFinish = { marble?.finished?.complete(Unit) }, onStage = { stage = it })
        }
        // 選ぶ時は下の選択肢が同じ役をする。仕掛けた後は、絵の下に言葉を残して玉と一緒に光らせる
        if (phase != TryPhase.CHOOSE) FlowStrip(
            FlowWord(if (!cable) "${TRY_SECONDS}秒たったら" else if (plugIn) "ケーブルを挿したら" else "ケーブルを抜いたら", trigger.part),
            if (gate) FlowWord(ConstraintType.CHARGING.label, Part.PLUG) else null,
            listOf(FlowWord(if (voice) "声で話す" else "ふるえる", action.part)),
            stage, Modifier.padding(horizontal = 16.dp).padding(top = 12.dp))
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (phase) {
                TryPhase.CHOOSE -> {
                    Text("1つ仕掛けてみよう", color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Text("スマホが1回だけ動きます。保存も許可も不要です。", color = Palette.InkSoft, fontSize = 14.sp, lineHeight = 21.sp)
                    TryChoices("きっかけ") {
                        Chip("${TRY_SECONDS}秒たったら", !cable, Palette.Pine, onClick = { cable = false; early = false }, horizontal = 12.dp, fontSize = 14.sp, part = Part.CLOCK)
                        Chip(if (plugged) "ケーブルを抜いたら" else "ケーブルを挿したら", cable, Palette.Pine,
                            onClick = { cable = true; gate = false }, horizontal = 12.dp, fontSize = 14.sp, part = if (plugged) Part.UNPLUG else Part.PLUG)
                    }
                    TryChoices("やること") {
                        Chip("ふるえる", !voice, Palette.Amber, onClick = { voice = false }, horizontal = 12.dp, fontSize = 14.sp, part = Part.VIBRATE)
                        Chip("声で話す", voice, Palette.Amber, onClick = { voice = true }, horizontal = 12.dp, fontSize = 14.sp, part = Part.VOICE)
                    }
                    if (voice && muted) Text("メディア音量が0です。上げると聞こえます。", color = Palette.Brick,
                        fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 21.sp)
                    if (early) Text("先に「仕掛ける」を押してください。", color = Palette.Brick,
                        fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 21.sp,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    PrimaryButton("仕掛ける", Modifier.fillMaxWidth()) { start() }
                }
                TryPhase.WAITING, TryPhase.ROLLING -> {
                    Text(when {
                        phase == TryPhase.ROLLING -> "きた！"
                        cable -> if (waitForPlug) "ケーブルを挿してみて" else "ケーブルを抜いてみて"
                        else -> "あと${left}秒"
                    }, color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 36.sp)
                    Text(when {
                        gate -> "充電中なら門が開きます。"
                        cable -> "仕掛けは待っています。"
                        else -> "もう触らなくて大丈夫。"
                    }, color = Palette.InkSoft, fontSize = 15.sp, lineHeight = 23.sp)
                    TextButton(onClick = { phase = TryPhase.CHOOSE }, enabled = phase == TryPhase.WAITING) {
                        Text("やめる", color = Palette.Link, fontWeight = FontWeight.Bold)
                    }
                }
                TryPhase.RESULT -> outcome?.let { result ->
                    Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(result.title, color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 36.sp)
                        Text(result.detail, color = Palette.Ink, fontSize = 16.sp, lineHeight = 24.sp)
                        if (result.result == TryResult.WORKED && !voice) Text("感じなかったら、端末の振動設定を確認してください。",
                            color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 20.sp)
                    }
                    if (result.result == TryResult.WORKED && onNext != null) {
                        PrimaryButton("夜の着信音にも使ってみる", Modifier.fillMaxWidth(), onClick = onNext)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (result.result != TryResult.FAILED && !gate) TextButton(onClick = { cable = false; gate = true; start() }) {
                            Text("「充電中だけ」の門をつける", color = Palette.Link, fontWeight = FontWeight.Bold)
                        } else TextButton(onClick = { start() }) {
                            Text("もう一度", color = Palette.Link, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { gate = false; phase = TryPhase.CHOOSE }) {
                            Text("選び直す", color = Palette.Link, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TryChoices(label: String, content: @Composable () -> Unit) {
    Column {
        Text(label, color = Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
    }
}

// 画面を離れた時に途中で止められる、見本専用の声。本番の読み上げとは別に持つ
private class TryVoice(private val context: Context) {
    private val ready = CompletableDeferred<Boolean>()
    private val tts = TextToSpeech(context.applicationContext) { ready.complete(it == TextToSpeech.SUCCESS) }

    // 話し終えたら null、話せなければ理由
    suspend fun say(text: String): String? {
        if (context.mediaMuted()) return "メディア音量が0なので聞こえません。音量を上げると試せます。"
        val unavailable = "この端末では声を出せませんでした。「ふるえる」でも試せます。"
        if (withTimeoutOrNull(3_000) { ready.await() } != true) return unavailable
        tts.language = Locale.JAPAN
        val done = CompletableDeferred<Boolean>()
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { done.complete(true) }
            @Deprecated("Deprecated in Java") override fun onError(utteranceId: String?) { done.complete(false) }
            override fun onError(utteranceId: String?, errorCode: Int) { done.complete(false) }
        })
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "kikkake-try") != TextToSpeech.SUCCESS) return unavailable
        return if (withTimeoutOrNull(15_000) { done.await() } == true) null else unavailable
    }

    fun close() { runCatching { tts.stop(); tts.shutdown() } }
}
