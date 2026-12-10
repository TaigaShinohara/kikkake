package com.taigashinohara.kikkake

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ウィザード1段目の「ことばで作る」。端末AIが使えない端末では何も出さない（クラウドには送らない）。
// 状態が期限内のキャッシュで分かる時はすぐ描く。分からない時は確かめている間も場所を確保し、
// 後から割り込んで下の一覧を押し下げないようにする（使えないと分かったら畳む）
@Composable
fun ShortcutDraftCard(ai: OnDeviceAi, apps: List<AppEntry>?, onDraft: (ShortcutDraft) -> Unit) {
    var status by remember(ai) { mutableStateOf(ai.cachedStatus()) }
    LaunchedEffect(ai) { if (status == null) status = withContext(Dispatchers.IO) { ai.status() } }
    var request by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val current = status
    if (current == OnDeviceStatus.UNAVAILABLE) return

    Box(Modifier.fillMaxWidth().glass(20, Palette.GlassCard).padding(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("ことばで作る", fontWeight = FontWeight.Bold, color = Palette.Ink, fontSize = 16.sp)
            if (current == null) {
                Text("端末AIが使えるか確かめています…", color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
                return@Column
            }
            if (current == OnDeviceStatus.NEEDS_DOWNLOAD) {
                Text("マイセット → カスタマイズの「端末AI」でモデルを準備すると使えます", color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
                return@Column
            }
            OutlinedTextField(
                value = request,
                onValueChange = { request = it.take(ShortcutAi.MAX_REQUEST_CHARS); message = null },
                label = { Text("例：22時にマナーモードにして画面を暗く") },
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), enabled = !busy,
                colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Palette.InputFace, unfocusedContainerColor = Palette.InputFace, focusedBorderColor = Palette.Pink, unfocusedBorderColor = Palette.Line, focusedLabelColor = Palette.InkSoft, unfocusedLabelColor = Palette.InkSoft, focusedTextColor = Palette.Ink, unfocusedTextColor = Palette.Ink)
            )
            message?.let { Text(it, color = Palette.Orange, fontSize = 13.sp, lineHeight = 21.sp) }
            PrimaryButton(if (busy) "組み立て中…" else "下書きを作る", modifier = Modifier.fillMaxWidth(), enabled = !busy && apps != null && request.isNotBlank()) {
                busy = true; message = null
                val asked = request
                val installed = apps.orEmpty()
                scope.launch {
                    val answer = withContext(Dispatchers.IO) { ai.generate(ShortcutAi.prompt(asked)) }
                    busy = false
                    when (val result = answer?.let { ShortcutAi.parse(it, asked, installed) }) {
                        null -> message = "端末AIが答えられませんでした。少し待つか、下から選んでください"
                        DraftResult.Unsupported -> message = "これはまだできません。下から近いものを選んでください"
                        DraftResult.Unreadable -> message = "うまく組み立てられませんでした。言い方を変えてみてください"
                        is DraftResult.Ready -> onDraft(result.draft)
                    }
                }
            }
        }
    }
}
