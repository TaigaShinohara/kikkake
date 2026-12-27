package com.taigashinohara.kikkake

import android.app.AlarmManager
import android.app.AppOpsManager
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.net.Uri
import android.provider.CalendarContract
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.KeyEvent
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.Calendar

object Engine {
    const val CHANNEL_ID = "kikkake"
    const val EXTRA_MACRO_ID = "macro_id"
    const val EXTRA_SCHEDULE = "schedule"
    internal const val EXTRA_SCHEDULED_AT = "scheduled_at"
    const val EXTRA_RESUME = "resume_wait"
    const val EXTRA_RESUME_INDEX = "resume_index"
    internal const val EXTRA_STATE_GENERATION = "state_generation"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "きっかけ", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "自動化の実行お知らせ"
        })
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        return ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    fun hasDndAccess(context: Context): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java)
        return nm.isNotificationPolicyAccessGranted
    }

    fun canWriteSettings(context: Context): Boolean = Settings.System.canWrite(context)

    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasBackgroundLocation(context: Context): Boolean = Build.VERSION.SDK_INT < 29 ||
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasBluetoothPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        return ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    }

    // ペアリング済みの機器（名前, アドレス）。Android 12 以降は「近くのデバイス」の許可が無ければ空。
    // 許可の確認をこの関数の中で明示する（lint MissingPermission の正しい直し方。try/catch だけでは足りない）
    fun bondedBluetoothDevices(context: Context): List<Pair<String, String>> {
        if (Build.VERSION.SDK_INT >= 31 &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) return emptyList()
        return try {
            val adapter = context.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter
            adapter?.bondedDevices?.map { (it.name ?: "機器") to it.address } ?: emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    fun isNotificationListenerEnabled(context: Context): Boolean =
        androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    // 許可の状態を1回だけまとめて読むスナップショット（v2.11.0）。
    // 以前はテンプレ51件ぶん missingPermKeys を回すたびに全チェックを繰り返していた。
    data class PermState(
        val notif: Boolean, val dnd: Boolean, val write: Boolean, val exact: Boolean,
        val usage: Boolean, val location: Boolean, val calendar: Boolean, val bt: Boolean, val notiflisten: Boolean,
        val monitoring: Boolean = true, val locationAlways: Boolean = true,
        // 端末の「位置情報」スイッチ。オフだと Wi-Fi 名（SSID）が伏せられる
        val locationOn: Boolean = true
    )

    fun snapshotPermState(context: Context): PermState = PermState(
        notif = canShowRunNotifications(context),
        dnd = hasDndAccess(context),
        write = canWriteSettings(context),
        exact = canExactAlarm(context),
        usage = hasUsageAccess(context),
        location = hasLocationPermission(context),
        locationAlways = hasBackgroundLocation(context),
        calendar = hasCalendarPermission(context),
        bt = hasBluetoothPermission(context),
        notiflisten = isNotificationListenerEnabled(context),
        monitoring = DeviceMonitorService.running.value,
        locationOn = isLocationOn(context)
    )

    fun isLocationOn(context: Context): Boolean = runCatching {
        androidx.core.location.LocationManagerCompat.isLocationEnabled(context.getSystemService(android.location.LocationManager::class.java))
    }.getOrDefault(true)

    // 今つながっている Wi-Fi の名前。正確な位置情報の許可と位置情報スイッチがないと読めないので null。
    // 画面（前面）から呼ぶ用。getConnectionInfo は API 31 で非推奨だが、前面での1回読みには引き続き使える
    fun currentWifiName(context: Context): String? {
        if (!hasLocationPermission(context)) return null
        return try {
            @Suppress("DEPRECATION")
            Logic.cleanSsid(context.applicationContext.getSystemService(android.net.wifi.WifiManager::class.java)?.connectionInfo?.ssid)
        } catch (_: SecurityException) {
            null
        }
    }

    // 画面から現在地を使うとき用。直近の記録がなければ、いまの位置を1回だけ測る。
    // 裏と同じく低電力の測位と GPS に同時に頼み、20秒で打ち切る（fused だけだと Wi-Fi・基地局で測れない場所で
    // 答えが返らず、押しても何も起きないように見えた）
    suspend fun currentLatLng(context: Context): Pair<Double, Double>? =
        lastKnownLatLng(context) ?: locationProbe(context.applicationContext, LOCATION_PROBE_TIMEOUT_MS)

    const val LOCATION_PROBE_TIMEOUT_MS = 20_000L

    // 裏からでもその場で1回測る。テストでは差し替える
    internal var locationProbe: suspend (Context, Long) -> Pair<Double, Double>? = { context, timeoutMs -> measureLatLngOnce(context, timeoutMs) }

    // 位置を1回だけ測り、時間内に取れなければ null。低電力の測位と GPS に同時に頼み、先に返った方を使う
    // （Logic.probeProviders）。決まった時点と時間切れで、残りの測位の要求は取り消す
    suspend fun measureLatLngOnce(context: Context, timeoutMs: Long): Pair<Double, Double>? {
        if (!hasLocationPermission(context)) return null
        val lm = context.getSystemService(android.location.LocationManager::class.java) ?: return null
        val enabled = runCatching { lm.getProviders(true) }.getOrDefault(emptyList())
        val providers = Logic.probeProviders(enabled)
        if (providers.isEmpty()) return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val signals = providers.map { android.os.CancellationSignal() }
                fun cancelAll() = signals.forEach { runCatching { it.cancel() } }
                cont.invokeOnCancellation { cancelAll() }
                // 結果は別々のスレッドから届くので、最初の1回だけ返す
                val done = java.util.concurrent.atomic.AtomicBoolean(false)
                val pending = java.util.concurrent.atomic.AtomicInteger(providers.size)
                val onResult = { location: android.location.Location? ->
                    if (location != null) {
                        if (done.compareAndSet(false, true)) {
                            cancelAll()
                            cont.resume(location.latitude to location.longitude)
                        }
                    } else if (pending.decrementAndGet() == 0 && done.compareAndSet(false, true)) {
                        cont.resume(null)
                    }
                }
                providers.forEachIndexed { i, provider ->
                    try {
                        androidx.core.location.LocationManagerCompat.getCurrentLocation(
                            lm, provider, signals[i], java.util.concurrent.Executor { it.run() }
                        ) { location: android.location.Location? -> onResult(location) }
                    } catch (_: SecurityException) {
                        onResult(null)
                    } catch (_: IllegalArgumentException) {
                        onResult(null)
                    }
                }
            }
        }
    }

    // 最後に分かっている現在地（GPS→ネットワークの順）。取れなければ null
    fun lastKnownLatLng(context: Context): Pair<Double, Double>? {
        if (!hasLocationPermission(context)) return null
        return try {
            val lm = context.getSystemService(android.location.LocationManager::class.java)
            val loc = lm.getProviders(true)
                .mapNotNull { provider -> runCatching { lm.getLastKnownLocation(provider) }.getOrNull() }
                .filter { android.os.SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos in 0..TimeUnit.MINUTES.toNanos(15) }
                .maxByOrNull { it.elapsedRealtimeNanos }
            if (loc != null) loc.latitude to loc.longitude else null
        } catch (e: Exception) { null }
    }

    fun batteryLevel(context: Context): Int {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return 100
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 100)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        return if (scale > 0) level * 100 / scale else level
    }

    fun isCharging(context: Context): Boolean {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        return plugged != 0
    }

    fun isWifiConnected(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
        } catch (e: Exception) { false }
    }

    // Webリクエスト（GET）。メインスレッドからでも詰まらないよう別スレッドで送る
    private fun sendWebRequest(rawUrl: String): Boolean {
        var ok = false
        val latch = CountDownLatch(1)
        Thread {
            try {
                val url = requireNotNull(webUri(rawUrl)).toString()
                val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                conn.connectTimeout = 5000; conn.readTimeout = 5000
                conn.setRequestProperty("User-Agent", "Kikkake")
                val code = conn.responseCode
                ok = code in 200..399
                conn.disconnect()
            } catch (e: Exception) { ok = false }
            latch.countDown()
        }.start()
        try { latch.await(7, TimeUnit.SECONDS) } catch (e: Exception) { }
        return ok
    }

    private data class AiOutcome(val answer: String?, val note: String?, val needsForeground: Boolean = false)

    // 端末AIの実体。テストではフェイクに差し替える
    internal var onDeviceClient: () -> OnDeviceTextClient = { MlKitOnDeviceClient() }

    // AIに聞く：端末内AI（Gemini Nano、状態機械つき）→ ダメなら APIキーで Gemini API、の順に試す
    private fun askAi(context: Context, prompt: String): AiOutcome {
        val store = StateStore(context)
        // 端末AIのクライアントは AICore への接続を持つので、答えを受け取ったら必ず閉じる
        // （以前は作るだけで閉じず、実行のたびに接続が残っていた）
        var backgroundBlocked = false
        val answer = onDeviceAi(store, onDeviceClient(), stamp = aicoreStamp(context)).use { device ->
            val a = try { kotlinx.coroutines.runBlocking { device.generate(prompt) } } catch (e: Exception) { null }
            backgroundBlocked = device.backgroundBlocked
            a
        }
        if (answer != null) return AiOutcome(answer, null)
        val key = store.aiApiKey
        if (key.isNotBlank()) {
            val api = askApiAi(key, prompt)
            if (api.answer != null) return api
        }
        if (backgroundBlocked) return AiOutcome(null, null, needsForeground = true)
        // 端末AIが「モデルの準備が必要」で止まった時は、準備の場所を案内する
        val note = if (store.onDeviceAiError.contains("未ダウンロード"))
            "端末AIのモデルが未ダウンロードです。設定の「端末AI」で準備できます" else null
        return AiOutcome(null, note)
    }

    // Gemini API（キーが必要）。ホームの「AIに聞く の設定」でキーを入れる
    private fun askApiAi(apiKey: String, prompt: String): AiOutcome {
        var result = AiOutcome(null, null)
        val latch = CountDownLatch(1)
        Thread {
            try {
                val conn = java.net.URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent").openConnection() as java.net.HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 10000; conn.readTimeout = 30000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("x-goog-api-key", apiKey)
                val body = org.json.JSONObject().apply {
                    put("contents", org.json.JSONArray().put(org.json.JSONObject().apply {
                        put("parts", org.json.JSONArray().put(org.json.JSONObject().put("text", prompt)))
                    }))
                }.toString()
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader()?.readText() ?: ""
                if (code in 200..299) {
                    val parsed = org.json.JSONObject(text).optJSONArray("candidates")?.optJSONObject(0)
                        ?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)?.optString("text")?.trim()
                    if (!parsed.isNullOrBlank()) result = AiOutcome(parsed, null)
                }
                conn.disconnect()
            } catch (e: Exception) { }
            latch.countDown()
        }.start()
        try { latch.await(35, TimeUnit.SECONDS) } catch (e: Exception) { }
        return result
    }

    // コマンド実行（上級者向け）：/system/bin/sh で動かし、出力を返す。起動自体に失敗したら null
    private fun runShellCommand(rawCmd: String): String? {
        if (rawCmd.isBlank()) return null
        return try {
            val proc = ProcessBuilder("/system/bin/sh", "-c", rawCmd).redirectErrorStream(true).start()
            val sb = StringBuilder()
            val reader = Thread {
                try {
                    proc.inputStream.reader().use { input ->
                        val buffer = CharArray(512)
                        var count = input.read(buffer)
                        while (count >= 0) {
                            synchronized(sb) { sb.append(buffer, 0, minOf(count, 2_000 - sb.length)) }
                            count = input.read(buffer)
                        }
                    }
                } catch (_: java.io.IOException) { }
            }
            reader.start()
            if (!proc.waitFor(15, TimeUnit.SECONDS)) {
                proc.destroyForcibly(); null
            } else {
                try { reader.join(1000) } catch (e: Exception) { }
                val text = synchronized(sb) { sb.toString().trim() }
                when {
                    proc.exitValue() != 0 -> null
                    text.isNotBlank() -> text.take(1000)
                    else -> "（出力なし）"
                }
            }
        } catch (e: Exception) { null }
    }

    // JavaScript実行（上級者向け）：Rhino の解釈モードで動かし、print と最後の値を返す
    private fun runJavaScript(script: String): String? {
        if (script.isBlank()) return null
        val limit = android.os.SystemClock.elapsedRealtime() + 2_000
        val factory = object : org.mozilla.javascript.ContextFactory() {
            override fun makeContext() = super.makeContext().apply {
                optimizationLevel = -1
                languageVersion = org.mozilla.javascript.Context.VERSION_ES6
                instructionObserverThreshold = 10_000
                setClassShutter { false }
            }

            override fun observeInstructionCount(cx: org.mozilla.javascript.Context, instructionCount: Int) {
                check(android.os.SystemClock.elapsedRealtime() < limit)
            }
        }
        return try {
            factory.call { cx ->
                val scope = cx.initSafeStandardObjects()
                val output = StringBuilder()
                val print = org.mozilla.javascript.Callable { _, _, _, args ->
                    for (arg in args) {
                        if (output.length >= 1_000) break
                        output.append(org.mozilla.javascript.Context.toString(arg).take(1_000 - output.length))
                    }
                    if (output.length < 1_000) output.append('\n')
                    org.mozilla.javascript.Undefined.instance
                }
                org.mozilla.javascript.ScriptableObject.putProperty(scope, "print", print)
                val result = cx.evaluateString(scope, script, "kikkake", 1, null)
                if (result != null && result !== org.mozilla.javascript.Undefined.instance && output.length < 1_000) {
                    output.append(org.mozilla.javascript.Context.toString(result).take(1_000 - output.length))
                }
                output.toString().trim().ifBlank { "（出力なし）" }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun hasCalendarPermission(context: Context): Boolean =
        hasCalendarReadPermission(context) &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun hasCalendarReadPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    // 予定の時刻と、自分以外の参加者が入っているかだけを判定する
    fun readDayEvents(context: Context, dayStart: Long, dayEnd: Long): List<DayEventSpan>? {
        if (!hasCalendarReadPermission(context)) return null
        val resolver = context.contentResolver
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, dayStart)
            ContentUris.appendId(it, dayEnd)
        }.build()
        return try {
            val hasCalendar = resolver.query(
                CalendarContract.Calendars.CONTENT_URI, arrayOf(CalendarContract.Calendars._ID),
                "${CalendarContract.Calendars.VISIBLE} = 1", null, null
            )?.use { it.moveToFirst() } ?: false
            if (!hasCalendar) return null
            val cursor = resolver.query(
                uri,
                arrayOf(
                    CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.EVENT_ID,
                    CalendarContract.Instances.ALL_DAY
                ),
                "${CalendarContract.Calendars.VISIBLE} = 1 AND ${CalendarContract.Instances.STATUS} != ?",
                arrayOf(CalendarContract.Events.STATUS_CANCELED.toString()), null
            ) ?: return null
            // lint（Recycle）が use の中の入れ子の問い合わせを追えないため、明示的に finally で閉じる
            try {
                val attendeeByEvent = mutableMapOf<Long, Boolean>()
                buildList {
                    while (cursor.moveToNext()) {
                        if (cursor.getInt(3) != 0) continue
                        val eventId = cursor.getLong(2)
                        val hasOtherAttendee = attendeeByEvent.getOrPut(eventId) {
                            resolver.query(
                                CalendarContract.Attendees.CONTENT_URI,
                                arrayOf(CalendarContract.Attendees._ID),
                                "${CalendarContract.Attendees.EVENT_ID} = ? AND ${CalendarContract.Attendees.ATTENDEE_RELATIONSHIP} = ? AND ${CalendarContract.Attendees.ATTENDEE_STATUS} != ?",
                                arrayOf(
                                    eventId.toString(),
                                    CalendarContract.Attendees.RELATIONSHIP_ATTENDEE.toString(),
                                    CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED.toString()
                                ), null
                            )?.use { it.moveToFirst() } ?: false
                        }
                        add(DayEventSpan(cursor.getLong(0), cursor.getLong(1), hasOtherAttendee))
                    }
                }
            } finally {
                cursor.close()
            }
        } catch (_: RuntimeException) {
            null
        }
    }

    // 通知を1件出す（現在地・天気のアクション用）。成功したら true
    private fun postNotify(
        context: Context, macro: Macro, text: String, action: PendingIntent? = null,
        copyIndex: Int? = null
    ): Boolean {
        if (!canShowRunNotifications(context)) return false
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_kikkake)
            .setContentTitle(macro.name)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(action)
            .apply { if (copyIndex != null) setTimeoutAfter(CopyRequest.lifetimeMs) }
            .setAutoCancel(true).build()
        return try {
            val tag = if (copyIndex == null) "macro:${macro.id}" else "copy:${macro.id}"
            NotificationManagerCompat.from(context).notify(tag, copyIndex ?: notificationIds.incrementAndGet(), notif)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private val notificationIds = java.util.concurrent.atomic.AtomicInteger((System.currentTimeMillis() % Int.MAX_VALUE).toInt())

    private fun canShowRunNotifications(context: Context): Boolean {
        if (!hasNotificationPermission(context) || !NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        ensureChannel(context)
        return context.getSystemService(NotificationManager::class.java)
            .getNotificationChannel(CHANNEL_ID).importance != NotificationManager.IMPORTANCE_NONE
    }

    // Open-Meteo（キー不要）で今の天気を取る。失敗したら null
    private fun fetchWeather(lat: Double, lng: Double): String? {
        var result: String? = null
        val latch = CountDownLatch(1)
        Thread { result = fetchWeatherSync(lat, lng); latch.countDown() }.start()
        try { latch.await(6, TimeUnit.SECONDS) } catch (e: Exception) { }
        return result
    }

    private fun fetchWeatherSync(lat: Double, lng: Double): String? {
        return try {
            val latitude = "%.2f".format(Locale.ROOT, lat)
            val longitude = "%.2f".format(Locale.ROOT, lng)
            val url = java.net.URL("https://api.open-meteo.com/v1/forecast?latitude=$latitude&longitude=$longitude&current=temperature_2m,weather_code")
            val conn = url.openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 5000; conn.readTimeout = 5000
            val body = conn.inputStream.bufferedReader().readText()
            val cur = org.json.JSONObject(body).getJSONObject("current")
            val temp = cur.getDouble("temperature_2m")
            val code = cur.getInt("weather_code")
            val label = when (code) {
                0 -> "晴れ"; 1 -> "ほぼ晴れ"; 2 -> "くもりがち"; 3 -> "くもり"
                45, 48 -> "霧"; 51, 53, 55 -> "霧雨"; 56, 57 -> "凍る霧雨"
                61 -> "小雨"; 63 -> "雨"; 65 -> "強い雨"; 66, 67 -> "凍る雨"
                71 -> "小雪"; 73 -> "雪"; 75 -> "大雪"; 77 -> "霧雪"
                80 -> "にわか雨"; 81 -> "にわか雨"; 82 -> "激しいにわか雨"
                85, 86 -> "にわか雪"; 95 -> "雷雨"; 96, 99 -> "雷雨（ひょう）"
                else -> "不明"
            }
            "今の天気：$label ${temp}℃"
        } catch (e: Exception) { null }
    }

    fun canExactAlarm(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val am = context.getSystemService(AlarmManager::class.java)
        return am.canScheduleExactAlarms()
    }

    data class ExecResult(val message: String, val status: String)

    private sealed interface StepResult {
        data object Done : StepResult
        data class Unchanged(val note: String) : StepResult
        data class WaitingForTap(val message: String = "通知をタップすると開きます", val copyStamp: String? = null) : StepResult
        data object WaitingForAi : StepResult
        data class Failed(val reason: String) : StepResult
        data class Deferred(val label: String, val seconds: Long) : StepResult
    }

    suspend fun execute(
        context: Context, macro: Macro, startIndex: Int = 0, manual: Boolean = false,
        generation: Long = stateGeneration(context), scheduledAt: Long = 0L
    ): ExecResult {
        return executeInternal(context, macro, manual = manual, startIndex = startIndex, generation = generation, scheduledAt = scheduledAt)
    }

    suspend fun executeTest(context: Context, macro: Macro): ExecResult = executeInternal(context, macro, manual = true, startIndex = 0)

    private suspend fun executeInternal(
        context: Context, macro: Macro, manual: Boolean, startIndex: Int, generation: Long = -1L,
        scheduledAt: Long = 0L, sourceIdentity: String? = null
    ): ExecResult {
        fun recordRun(status: String, reason: String): ExecResult {
            StateStore(context).recordRun(macro.name, status, reason, manual, macro.id)
            return ExecResult(reason, status)
        }
        val cal = Calendar.getInstance()
        val safe = macro.withArrivalLightSafety()
        val watch = (!manual || sourceIdentity != null) && macro.trigger.needsDeviceMonitor
        if (watch && !stateObservationActive(context, generation)) {
            return recordRun("skip", "見守りが停止しています")
        }
        // 長い待ちの続きは、初めの実行で条件を見ている。続きではやり直さない
        if (startIndex == 0 && !manual && !Logic.constraintOk(safe.constraintType, cal.get(Calendar.DAY_OF_WEEK), cal.get(Calendar.HOUR_OF_DAY))) {
            return recordRun("skip", "条件に合わず見送りました（${safe.constraintType.description(safe.constraintParam)}）")
        }
        if (startIndex == 0 && !manual) {
            val matches = when (macro.constraintType) {
                ConstraintType.BATTERY_ABOVE -> batteryLevel(context) >= (macro.constraintParam.toIntOrNull() ?: 50)
                ConstraintType.WIFI_ON -> isWifiConnected(context)
                ConstraintType.CHARGING -> isCharging(context)
                else -> true
            }
            if (!matches) return recordRun("skip", "条件に合わず見送りました（${macro.constraintType.description(macro.constraintParam)}）")
        }

        val date = java.text.SimpleDateFormat("yyyy/MM/dd", Locale.JAPAN).format(cal.time)
        val time = java.text.SimpleDateFormat("HH:mm", Locale.JAPAN).format(cal.time)
        val weekday = listOf("", "日", "月", "火", "水", "木", "金", "土")[cal.get(Calendar.DAY_OF_WEEK)]
        val battery = batteryLevel(context)
        val store = MacroStore(context)
        val identity = if (manual) sourceIdentity else macro.executionIdentity()
        var aiAnswer: String? = if (startIndex > 0) StateStore(context).consumeResumeAi(macro.id) else null
        val feedback = RunFeedback()
        if (startIndex > 0) feedback.resume(context, macro.id)
        val pendingTaps = feedback.pending
        var aiPending = AI_TAP_REASON in pendingTaps || feedback.delayedAiIndex >= 0
        var skippedWait = false
        val failures = feedback.failures
        var deferred: StepResult.Deferred? = null
        try {
            // WorkManager に停止される前に、処理し切れなかった分を履歴に残す
            withTimeout(9 * 60_000L) {
                val expanded = Logic.expandRepeats(safe.actions)
                fun inviteAi(index: Int) {
                    feedback.delayedAiIndex = -1
                    aiPending = postAiTapNotification(context, macro, expanded, index, generation)
                    if (aiPending) pendingTaps += AI_TAP_REASON
                    else failures += "AIに聞く：通知が無効か、表示できませんでした"
                }
                for ((index, raw) in expanded.withIndex()) {
                    if (index < startIndex) continue
                    if (watch && !stateObservationActive(context, generation)) {
                        failures += "見守りが停止したため、続きを中止しました"
                        break
                    }
                    if (identity != null && store.load().none { it.id == macro.id && it.enabled && it.executionIdentity() == identity }) {
                        failures += "自動化の編集または停止を検出しました"
                        break
                    }
                    val delayedAi = feedback.delayedAiIndex
                    if (delayedAi in expanded.indices && index >= Logic.aiTapAfter(expanded, delayedAi)) inviteAi(delayedAi)
                    val isCode = raw.type == ActionType.COMMAND_RUN || raw.type == ActionType.JS_RUN
                    if (!isCode && "{ai}" in raw.param && aiAnswer == null) {
                        // 通知のタップ待ちの回答を使う動作は、タップ後に回答と一緒に実行する
                        if (aiPending) continue
                        failures += "${raw.type.label}：今回のAIの回答がありません"
                        continue
                    }
                    feedback.refreshCopies(context, macro.id)
                    val step = feedback.adjust(raw, last = index == expanded.lastIndex)
                    val item = if (isCode) step else step.copy(
                        param = Logic.expandVars(
                            step.param, date, time, weekday, battery,
                            // URL に入る AI の回答は、空白や & で宛先が変わらないようエンコードする
                            aiAnswer.orEmpty().let { if (raw.type == ActionType.WEB_REQUEST) Uri.encode(it) else it }
                        )
                    )
                    val result = try {
                        runAction(context, macro, item, manual, index, scheduledAt, generation) { aiAnswer = it; aiPending = false }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: SecurityException) {
                        StepResult.Failed("端末の権限を確認してください")
                    } catch (_: Exception) {
                        StepResult.Failed("端末で実行できませんでした")
                    }
                    when (result) {
                        StepResult.Done -> {
                            feedback.done++
                            feedback.recordSuccess(item)
                            // 「今すぐ試す」は待ちで止まらせない。本番の発火では、指定どおり待つ
                            if (manual && item.type == ActionType.WAIT) skippedWait = true
                        }
                        is StepResult.Unchanged -> feedback.unchanged += result.note
                        is StepResult.WaitingForTap -> {
                            pendingTaps += result.message
                            result.copyStamp?.let { feedback.copyStamps += it }
                        }
                        StepResult.WaitingForAi -> {
                            aiAnswer = null
                            if (Logic.aiTapAfter(expanded, index) > index) {
                                feedback.delayedAiIndex = index
                                aiPending = true
                            } else inviteAi(index)
                        }
                        is StepResult.Failed -> failures += "${item.type.label}：${result.reason}"
                        is StepResult.Deferred -> {
                            feedback.save(context, macro.id)
                            scheduleDeferredWait(context, macro, index + 1, result.seconds, manual, aiAnswer, generation, scheduledAt)
                            deferred = result
                            return@withTimeout
                        }
                    }
                }
            }
        } catch (_: TimeoutCancellationException) {
            failures += "自動化が実行時間の上限に達しました"
        }
        deferred?.let { pending ->
            val detail = buildString {
                append("${pending.label}後に続きを実行します")
                if (failures.isNotEmpty()) append("／").append(failures.distinct().joinToString("／"))
            }
            return recordRun("wait", detail)
        }
        feedback.refreshCopies(context, macro.id)
        val done = feedback.done
        if (done > 0 || pendingTaps.isNotEmpty()) {
            val now = System.currentTimeMillis()
            store.update { macros -> macros.map { if (it.id == macro.id && (identity == null || it.executionIdentity() == identity)) {
                it.copy(lastRunAt = maxOf(it.lastRunAt, now))
            } else it } }
        }
        val reason = failures.distinct().joinToString("／")
        fun noted(detail: String): String = when {
            !skippedWait -> detail
            detail.isBlank() -> "試しなので、待ち時間は飛ばしました"
            else -> "試しなので、待ち時間は飛ばしました。$detail"
        }
        return when {
            failures.isNotEmpty() && (done > 0 || pendingTaps.isNotEmpty()) ->
                recordRun("partial", noted((listOf(reason) + pendingTaps).joinToString("／")))
            failures.isNotEmpty() -> recordRun("fail", noted(reason))
            pendingTaps.isNotEmpty() -> recordRun("ready", noted(pendingTaps.joinToString("／")))
            feedback.unchanged.isNotEmpty() -> recordRun(if (done > 0) "ok" else "skip", noted(feedback.unchanged.joinToString("／")))
            done > 0 -> recordRun("ok", if (skippedWait) "試しなので、待ち時間は飛ばしました" else "実行しました ✓")
            else -> recordRun("skip", noted("実行できる動作がありません"))
        }
    }

    private suspend fun runAction(
        context: Context,
        macro: Macro,
        item: ActionItem,
        manual: Boolean,
        index: Int,
        scheduledAt: Long,
        generation: Long,
        onAiAnswer: (String) -> Unit
    ): StepResult = when (item.type) {
        ActionType.NOTIFICATION -> postResult(postNotify(context, macro, item.param.ifBlank { "「${macro.name}」を実行しました" }))
        ActionType.VOLUME_UP, ActionType.VOLUME_DOWN, ActionType.BRIGHTNESS_UP, ActionType.BRIGHTNESS_DOWN,
        ActionType.ROTATE_OFF, ActionType.ROTATE_ON, ActionType.SCREEN_KEEP, ActionType.SILENT, ActionType.SILENT_OFF -> {
            var result: StepResult = StepResult.Done
            val error = SettingUndo(context).change(macro, item, manual, scheduledAt = scheduledAt) {
                result = StepResult.Unchanged(it)
            }
            if (error == null) result else StepResult.Failed(error)
        }
        ActionType.DND_ON, ActionType.DND_OFF -> {
            if (!hasDndAccess(context)) {
                StepResult.Failed("おやすみモードへのアクセスを許可してください")
            } else {
                // 「優先する通知のみ」にする。何を通すかは端末のおやすみモード設定に従い、通常はアラームが鳴る
                // （以前の「通知なし」はアラームまで止め、寝坊につながった）。
                // Android 15 以降（targetSdk 35+）は端末全体ではなく、このアプリの暗黙の自動ルールを ON／OFF する。
                // 解除（ALL）もこのアプリのルールを止めるだけで、利用者や他アプリが入れたおやすみモードは残る
                val on = item.type == ActionType.DND_ON
                StateStore(context).apply {
                    dndSelfSetAt = System.currentTimeMillis()
                    dndSelfSetOn = on
                }
                context.getSystemService(NotificationManager::class.java).setInterruptionFilter(
                    if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL
                )
                StepResult.Done
            }
        }
        ActionType.LAUNCH_APP -> {
            val intent = context.packageManager.getLaunchIntentForPackage(item.param)
            if (intent == null) StepResult.Failed("対象のアプリが見つかりません")
            else openActivity(context, macro, item.type.label, intent, manual)
        }
        ActionType.WIFI_PANEL -> {
            val action = if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIFI_SETTINGS
            openActivity(context, macro, item.type.label, Intent(action), manual)
        }
        ActionType.BT_SETTINGS -> openActivity(context, macro, item.type.label, Intent(Settings.ACTION_BLUETOOTH_SETTINGS), manual)
        ActionType.CAMERA_OPEN -> openActivity(context, macro, item.type.label, Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE), manual)
        ActionType.OPEN_URL, ActionType.VIDEO_PLAY, ActionType.PLAYLIST_PLAY -> {
            val uri = webUri(item.param)
            if (uri == null) StepResult.Failed("URLを設定してください")
            else openActivity(context, macro, item.type.label, Intent(Intent.ACTION_VIEW, uri), manual)
        }
        ActionType.SHARE_TEXT -> {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, item.param.ifBlank { macro.name })
            openActivity(context, macro, item.type.label, Intent.createChooser(send, null), manual)
        }
        ActionType.SMS_COMPOSE -> {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).putExtra("sms_body", item.param)
            openActivity(context, macro, item.type.label, intent, manual)
        }
        ActionType.SPEAK -> if (speakAloud(context, item.param.ifBlank { "「${macro.name}」を実行しました" })) StepResult.Done
            else StepResult.Failed("読み上げが完了しませんでした")
        ActionType.RING -> {
            val tone = RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            if (tone == null) StepResult.Failed("通知音が設定されていません")
            else {
                // 鳴っているあいだ参照を残す。すぐ手放すと、端末によっては音が途中で消える
                synchronized(playingTones) {
                    playingTones.removeAll { !it.isPlaying }
                    playingTones.add(tone)
                }
                tone.play()
                StepResult.Done
            }
        }
        ActionType.MEDIA_PLAY_PAUSE, ActionType.MEDIA_NEXT, ActionType.MUSIC_PLAY -> confirmMediaAction(context, item.type)
        ActionType.VIBRATE -> if (vibrate(context)) StepResult.Done else StepResult.Failed("端末にバイブレーションがありません")
        ActionType.FLASHLIGHT -> {
            val camera = context.getSystemService(CameraManager::class.java)
            val id = camera.cameraIdList.firstOrNull {
                camera.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (id == null) StepResult.Failed("端末にライトがありません")
            else {
                val state = StateStore(context)
                val next = item.param == "on" || !currentTorchOn(camera, id, state.torchOn)
                camera.setTorchMode(id, next)
                state.torchOn = next
                StepResult.Done
            }
        }
        ActionType.WALLPAPER -> {
            val colors = mapOf("黒" to 0xFF212121.toInt(), "白" to 0xFFFAFAFA.toInt(), "ピンク" to 0xFFF8BBD0.toInt(),
                "水色" to 0xFFB3E5FC.toInt(), "紫" to 0xFFE1BEE7.toInt(), "オレンジ" to 0xFFFFE0B2.toInt())
            val manager = android.app.WallpaperManager.getInstance(context)
            val screen = context.resources.displayMetrics
            val (width, height) = SafeSettings.wallpaperSize(
                manager.desiredMinimumWidth, manager.desiredMinimumHeight,
                maxOf(screen.widthPixels, 1), maxOf(screen.heightPixels, 1)
            )
            val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(colors[item.param] ?: 0xFF212121.toInt())
                // 今の壁紙は Android 14 以降の一般アプリでは読めず保存できない（getDrawable は SecurityException）。
                // そのためホーム画面だけを変え、ロック画面は元の壁紙のまま残す。
                // ロック画面がホームと共通の壁紙だった場合、システムが元の画像をロック画面側に残す
                manager.setBitmap(bitmap, null, true, android.app.WallpaperManager.FLAG_SYSTEM)
                StepResult.Done
            } finally {
                bitmap.recycle()
            }
        }
        ActionType.CALENDAR_ADD -> if (item.isMeetingDraft) inviteCalendarReview(context, macro)
            else addCalendarEvent(context, item.param.ifBlank { macro.name })
        ActionType.MEMO_SAVE -> {
            MemoLog.append(context, item.param.ifBlank { macro.name })
            StepResult.Done
        }
        ActionType.CLIPBOARD_COPY -> {
            val text = item.param
            if (text.isBlank()) StepResult.Failed("コピーする文を設定してください")
            else if (Build.VERSION.SDK_INT >= 29 && !manual) {
                val token = java.util.UUID.randomUUID().toString()
                val tap = CopyRequest.create(context, macro, index, text, generation, token)
                if (postNotify(context, macro, CopyRequest.NOTE, tap, copyIndex = index))
                    StepResult.WaitingForTap(CopyRequest.NOTE, "$index:$token")
                else {
                    tap.cancel()
                    StepResult.Failed("通知を許可すると、タップしてコピーできます")
                }
            } else {
                val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("kikkake", text))
                StepResult.Done
            }
        }
        ActionType.LOCATION_NOTIFY, ActionType.WEATHER_NOTIFY -> locationNotification(context, macro, item.type == ActionType.WEATHER_NOTIFY, manual)
        ActionType.WAIT -> {
            val seconds = Logic.waitSeconds(item.param)
            when {
                // 試し実行は「今」確かめるためのもの。5分や20分をその場で待たせない
                manual -> StepResult.Done
                Logic.waitUsesAlarm(item.param) -> StepResult.Deferred(item.param.ifBlank { "30秒" }, seconds)
                else -> {
                    delay(seconds * 1_000)
                    StepResult.Done
                }
            }
        }
        ActionType.WEB_REQUEST -> {
            val raw = item.param.trim()
            when {
                raw.startsWith("http://", ignoreCase = true) -> StepResult.Failed("http ではなく https のURLを指定してください")
                webUri(raw) == null -> StepResult.Failed("送信先URLを設定してください")
                sendWebRequest(raw) -> StepResult.Done
                else -> StepResult.Failed("送信先に接続できないか、応答がエラーでした")
            }
        }
        ActionType.AI_ASK -> {
            when {
                !canShowRunNotifications(context) -> StepResult.Failed("結果を表示する通知を許可してください")
                item.param.isBlank() -> StepResult.Failed("質問を設定してください")
                else -> {
                    val response = askAi(context, item.param)
                    if (response.needsForeground) {
                        // 画面から実行して拒否された場合は、同じ通知を出し直さない
                        if (manual) StepResult.Failed("端末AIはアプリを開いている時だけ使えます。もう一度お試しください")
                        else StepResult.WaitingForAi
                    }
                    else if (response.answer == null) StepResult.Failed(response.note ?: "AIの回答を取得できませんでした")
                    else {
                        onAiAnswer(response.answer)
                        postResult(postNotify(context, macro, response.answer))
                    }
                }
            }
        }
        ActionType.WIDGET_SET -> {
            StateStore(context).widgetText = item.param
            KikkakeWidgetProvider.updateAll(context)
            StepResult.Done
        }
        ActionType.COMMAND_RUN, ActionType.JS_RUN -> {
            if (!canShowRunNotifications(context)) StepResult.Failed("結果を表示する通知を許可してください")
            else {
                val output = if (item.type == ActionType.COMMAND_RUN) runShellCommand(item.param) else runJavaScript(item.param)
                if (output == null) StepResult.Failed("処理がエラーまたは時間切れになりました")
                else postResult(postNotify(context, macro, output))
            }
        }
        ActionType.REPEAT -> StepResult.Failed("繰り返す動作がありません")
    }

    private val playingTones = mutableListOf<android.media.Ringtone>()

    private const val AI_TAP_REASON = "端末AIはアプリを開いている時だけ使えます。通知をタップすると回答します"
    internal const val EXTRA_AI_TAP = "ai_tap_token"
    internal const val EXTRA_AI_INDEX = "ai_tap_index"

    // 裏で拒否された質問を、通知のタップでアプリを開いてから実行できるようにする
    private fun postAiTapNotification(context: Context, macro: Macro, expanded: List<ActionItem>, index: Int, generation: Long): Boolean {
        val token = java.util.UUID.randomUUID().toString()
        val stamp = if (macro.trigger.needsDeviceMonitor) "$generation:" else ""
        StateStore(context).saveAiTap(macro.id, index, token, stamp + macro.executionIdentity())
        val intent = Intent(context, MainActivity::class.java)
            .setData(Uri.parse("kikkake://ai/${macro.id}/$index"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_MACRO_ID, macro.id)
            .putExtra(EXTRA_AI_INDEX, index)
            .putExtra(EXTRA_AI_TAP, token)
        val tap = PendingIntent.getActivity(context, notificationIds.incrementAndGet(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val question = expanded[index].param
        return postNotify(context, macro, "タップして回答を作る（端末AIはアプリを開いている時だけ使えます）\n$question", tap)
    }

    // 通知タップで開いた画面から呼ぶ。対象外の intent は null。通知1件につき1回だけ実行する
    internal data class AiTap(val macro: Macro, val identity: String, val generation: Long)
    internal fun takeAiTap(context: Context, intent: Intent): AiTap? {
        val token = intent.getStringExtra(EXTRA_AI_TAP) ?: return null
        intent.removeExtra(EXTRA_AI_TAP)
        val id = intent.getLongExtra(EXTRA_MACRO_ID, -1L)
        val index = intent.getIntExtra(EXTRA_AI_INDEX, -1)
        val saved = StateStore(context).consumeAiTap(id, index, token) ?: return null
        val identity = saved.substringAfter(':')
        val macro = MacroStore(context).load().find { it.id == id && it.enabled && it.executionIdentity() == identity } ?: return null
        val generation = saved.substringBefore(':').toLongOrNull() ?: -1L
        if (macro.trigger.needsDeviceMonitor && !stateObservationActive(context, generation)) return null
        val actions = Logic.aiStepWithFollowUps(Logic.expandRepeats(macro.actions), index)
        return if (actions.isEmpty()) null else AiTap(macro.copy(actions = actions), identity, generation)
    }

    internal suspend fun executeAiTap(context: Context, tap: AiTap): ExecResult =
        executeInternal(context, tap.macro, manual = true, startIndex = 0,
            generation = tap.generation, sourceIdentity = tap.identity)

    private fun postResult(posted: Boolean): StepResult =
        if (posted) StepResult.Done else StepResult.Failed("通知が無効か、表示できませんでした")

    private fun webUri(input: String): Uri? {
        val value = input.trim()
        if (value.isBlank()) return null
        val uri = Uri.parse(if ("://" in value) value else "https://$value")
        return uri.takeIf { it.scheme == "https" && !it.host.isNullOrBlank() }
    }

    private suspend fun openActivity(context: Context, macro: Macro, label: String, intent: Intent, manual: Boolean): StepResult {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (manual) {
            val opened = withContext(Dispatchers.Main) {
                if ((context as? LifecycleOwner)?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) != true) return@withContext null
                try {
                    context.startActivity(intent)
                    true
                } catch (_: ActivityNotFoundException) {
                    false
                }
            }
            if (opened != null) return if (opened) StepResult.Done else StepResult.Failed("開けるアプリがありません")
        }
        val tap = PendingIntent.getActivity(context, notificationIds.incrementAndGet(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
        return if (postNotify(context, macro, "$label：通知をタップして開く", tap)) StepResult.WaitingForTap()
        else StepResult.Failed("通知を許可すると、通知から開けます")
    }

    // 「会議」という言葉だけでは日時も開催の有無も分からない。書き込みはカレンダーの保存操作に任せる。
    private fun inviteCalendarReview(context: Context, macro: Macro): StepResult {
        val now = System.currentTimeMillis()
        val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, "会議")
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, now)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, now + TimeUnit.HOURS.toMillis(1))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(context.packageManager) == null) {
            return StepResult.Failed("予定を作成できるカレンダーアプリがありません")
        }
        val tap = PendingIntent.getActivity(context, notificationIds.incrementAndGet(), intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
        val message = "未登録です。通知をタップし、仮の日時（通知時点から1時間）と保存先を確認して保存してください"
        return if (postNotify(context, macro, message, tap)) StepResult.WaitingForTap(message)
        else StepResult.Failed("通知を許可すると、カレンダーで日時と保存先を確認できます")
    }

    private fun addCalendarEvent(context: Context, title: String): StepResult {
        if (!hasCalendarPermission(context)) return StepResult.Failed("カレンダーを許可してください")
        val resolver = context.contentResolver
        val id = resolver.query(
            CalendarContract.Calendars.CONTENT_URI, arrayOf(CalendarContract.Calendars._ID),
            "${CalendarContract.Calendars.VISIBLE} = 1 AND ${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?",
            arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString()),
            "${CalendarContract.Calendars.IS_PRIMARY} DESC"
        )?.use { if (it.moveToFirst()) it.getLong(0) else null }
            ?: return StepResult.Failed("書き込めるカレンダーがありません")
        val now = System.currentTimeMillis()
        val values = android.content.ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, id)
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DTSTART, now)
            put(CalendarContract.Events.DTEND, now + 60 * 60_000)
            put(CalendarContract.Events.EVENT_TIMEZONE, java.util.TimeZone.getDefault().id)
        }
        return if (resolver.insert(CalendarContract.Events.CONTENT_URI, values) != null) StepResult.Done
        else StepResult.Failed("予定を追加できませんでした")
    }

    private suspend fun locationNotification(context: Context, macro: Macro, weather: Boolean, manual: Boolean): StepResult {
        if (!canShowRunNotifications(context)) return StepResult.Failed("結果を表示する通知を許可してください")
        if (!hasLocationPermission(context)) return StepResult.Failed("正確な位置情報を許可してください")
        // 15分以内の記録が無ければ、裏からでもその場で1回だけ測る
        val point = lastKnownLatLng(context) ?: locationProbe(context, LOCATION_PROBE_TIMEOUT_MS)
            ?: return StepResult.Failed(
                if (!manual && Build.VERSION.SDK_INT >= 29 && !hasBackgroundLocation(context))
                    "裏から現在地を測るには、位置情報を「常に許可」にしてください"
                else "現在地を取得できませんでした"
            )
        val text = if (weather) {
            fetchWeather(point.first, point.second) ?: return StepResult.Failed("天気情報を取得できませんでした")
        } else {
            // 逆ジオコーディングのために位置情報をサービスへ渡さない
            "現在地：緯度 ${"%.5f".format(point.first)}、経度 ${"%.5f".format(point.second)}"
        }
        return postResult(postNotify(context, macro, text))
    }

    // ライトの実際の状態を読む（コールバック登録直後に現在の状態が通知される仕組みを使う）
    private fun currentTorchOn(cm: CameraManager, cameraId: String, fallback: Boolean): Boolean {
        var result = fallback
        val latch = CountDownLatch(1)
        val cb = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(id: String, enabled: Boolean) {
                if (id == cameraId) { result = enabled; latch.countDown() }
            }
            override fun onTorchModeUnavailable(id: String) { }
        }
        val thread = HandlerThread("kikkake-torch")
        return try {
            thread.start()
            cm.registerTorchCallback(cb, Handler(thread.looper))
            latch.await(400, TimeUnit.MILLISECONDS)
            try { cm.unregisterTorchCallback(cb) } catch (e: Exception) { }
            result
        } catch (e: Exception) { fallback } finally { thread.quitSafely() }
    }

    // 再生ボタンは、実際に音が始まった（または再生中だった）ときだけ成功にする。
    // 送り先が無いのに成功と記録すると、音楽テンプレが動いたように見えて鳴らない。
    private suspend fun confirmMediaAction(context: Context, type: ActionType): StepResult {
        val audio = context.getSystemService(AudioManager::class.java)
        val before = audio.isMusicActive
        if (type == ActionType.MEDIA_NEXT && !before) return StepResult.Failed("再生中の音楽がありません")
        if (type == ActionType.MUSIC_PLAY && before) return StepResult.Done
        val key = when (type) {
            ActionType.MEDIA_NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
            ActionType.MUSIC_PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        if (type == ActionType.MEDIA_NEXT) return StepResult.Done
        // 回数で待つ。端末の時計が進まない検証環境でも、ここで無限に回り続けない
        var active = audio.isMusicActive
        var tries = 0
        while (active == before && tries < 15) {
            delay(100)
            active = audio.isMusicActive
            tries++
        }
        return when (type) {
            ActionType.MUSIC_PLAY -> if (active) StepResult.Done else StepResult.Failed("再生できる音楽アプリがありません")
            ActionType.MEDIA_PLAY_PAUSE -> if (active != before) StepResult.Done else StepResult.Failed("再生できる音楽アプリがありません")
            else -> StepResult.Failed("端末で実行できませんでした")
        }
    }

    // TTSの初期化と発声の完了まで待ち、本当に声が出た時だけ true を返す（UX2-1）
    // 自動化の振動。最初のお試しも、本番と同じ感触にするためここを使う
    internal fun vibrate(context: Context): Boolean {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java).defaultVibrator
            else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)
        if (!vibrator.hasVibrator()) return false
        vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 120, 300), -1))
        return true
    }

    private fun speakAloud(context: Context, text: String): Boolean {
        var tts: TextToSpeech? = null
        return try {
            val initLatch = CountDownLatch(1)
            var initOk = false
            tts = TextToSpeech(context.applicationContext) { status ->
                initOk = status == TextToSpeech.SUCCESS
                initLatch.countDown()
            }
            if (!initLatch.await(3, TimeUnit.SECONDS) || !initOk) { tts.shutdown(); return false }
            val engine = tts
            engine.language = Locale.JAPAN
            val doneLatch = CountDownLatch(1)
            var speakOk = false
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { }
                override fun onDone(utteranceId: String?) { speakOk = true; doneLatch.countDown() }
                @Deprecated("Deprecated in Java") override fun onError(utteranceId: String?) { doneLatch.countDown() }
                override fun onError(utteranceId: String?, errorCode: Int) { doneLatch.countDown() }
            })
            if (engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "kikkake-tts") != TextToSpeech.SUCCESS) { engine.shutdown(); return false }
            // 文字数に合わせて待つ。6秒で切ると、少し長い文が途中で止まり失敗になる
            val waitSeconds = (text.length / 4).coerceIn(15, 90).toLong()
            val finished = doneLatch.await(waitSeconds, TimeUnit.SECONDS)
            val ok = finished && speakOk
            engine.shutdown()
            ok
        } catch (e: Exception) {
            try { tts?.shutdown() } catch (e2: Exception) { }
            false
        }
    }

    // 20分のような長い待ちは、9分の実行枠の中で眠らない。続きはアラームで起こす
    fun scheduleDeferredWait(
        context: Context, macro: Macro, resumeIndex: Int, seconds: Long, manual: Boolean,
        aiAnswer: String?, generation: Long = stateGeneration(context), scheduledAt: Long = 0L
    ) {
        StateStore(context).saveResumeAi(macro.id, aiAnswer)
        val intent = resumeIntent(context, macro.id)
            .putExtra(EXTRA_MACRO_ID, macro.id)
            .putExtra(EXTRA_RESUME, true)
            .putExtra(EXTRA_RESUME_INDEX, resumeIndex)
            .putExtra(EXTRA_STATE_GENERATION, generation)
            .putExtra(EXTRA_SCHEDULED_AT, scheduledAt)
            .putExtra("identity", macro.executionIdentity())
            .putExtra("manual", manual)
        val pending = PendingIntent.getBroadcast(context, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val triggerAt = System.currentTimeMillis() + seconds * 1_000
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        try {
            if (canExactAlarm(context)) alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            else alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
    }

    fun cancelDeferredWait(context: Context, id: Long) {
        val pending = PendingIntent.getBroadcast(
            context, 1, resumeIntent(context, id), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            context.getSystemService(AlarmManager::class.java).cancel(pending)
            pending.cancel()
        }
        StateStore(context).saveResumeAi(id, null)
        RunFeedback.clear(context, id)
    }

    private fun resumeIntent(context: Context, id: Long) =
        Intent(context, AlarmReceiver::class.java).setData(Uri.parse("kikkake://resume/$id"))

    fun scheduleAlarm(context: Context, macro: Macro) {
        if (!macro.enabled || !macro.trigger.isScheduled) return
        val time = nextScheduled(macro, java.time.ZonedDateTime.now()) ?: return
        cancelLegacyAlarm(context, macro.id)
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val intent = alarmIntent(context, macro.id).putExtra(EXTRA_SCHEDULE, macro.scheduleIdentity())
            .putExtra(EXTRA_SCHEDULED_AT, time.toInstant().toEpochMilli())
        val pending = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val triggerAt = time.toInstant().toEpochMilli()
        try {
            if (canExactAlarm(context)) alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            else alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
    }

    private fun nextScheduled(macro: Macro, now: java.time.ZonedDateTime): java.time.ZonedDateTime? = when (macro.trigger) {
        TriggerType.TIME -> Logic.readTime(macro.triggerParam)?.let { time ->
            val days = Logic.timeDaysOf(macro.triggerParam)
            (0L..7L).asSequence().map { now.toLocalDate().plusDays(it).atTime(time).atZone(now.zone) }
                .firstOrNull { it.isAfter(now) && (days == null || (it.dayOfWeek.value % 7 + 1) in days) }
        }
        TriggerType.SUN_EVENT -> nextSunEvent(now, macro.triggerParam)
        else -> null
    }

    // 画面に出す「次に動く時」。曜日や夜だけの条件で見送る回は飛ばす
    internal fun nextRun(macro: Macro, now: java.time.ZonedDateTime = java.time.ZonedDateTime.now()): java.time.ZonedDateTime? =
        generateSequence(nextScheduled(macro, now)) { nextScheduled(macro, it) }.take(8)
            .firstOrNull { Logic.constraintOk(macro.constraintType, it.dayOfWeek.value % 7 + 1, it.hour) }

    private fun nextSunEvent(now: java.time.ZonedDateTime, param: String): java.time.ZonedDateTime? {
        val coordinates = param.substringAfter("@", "").split(",")
        val lat = coordinates.getOrNull(0)?.toDoubleOrNull()?.takeIf { it in -90.0..90.0 } ?: return null
        val lng = coordinates.getOrNull(1)?.toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: return null
        val sunrise = param.substringBefore("@") != "sunset"
        for (advance in 0L..370L) {
            val date = now.toLocalDate().plusDays(advance)
            val zoneOffset = date.atTime(12, 0).atZone(now.zone).offset.totalSeconds / 60
            val minutes = Logic.sunEventMinutes(lat, lng, date.dayOfYear, zoneOffset, sunrise)
            if (minutes < 0) continue
            val target = date.atTime(minutes / 60, minutes % 60).atZone(now.zone)
            if (target.isAfter(now)) return target
        }
        return null
    }

    private fun alarmIntent(context: Context, id: Long) = Intent(context, AlarmReceiver::class.java)
        .setData(Uri.parse("kikkake://alarm/$id"))
        .putExtra(EXTRA_MACRO_ID, id)

    private fun cancelLegacyAlarm(context: Context, id: Long) {
        val alarm = PendingIntent.getBroadcast(context, id.toInt(), Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        if (alarm != null) {
            context.getSystemService(AlarmManager::class.java).cancel(alarm)
            alarm.cancel()
        }
    }

    fun syncAlarm(context: Context, id: Long) {
        CopyRequest.cancel(context, id)
        // 編集やオフで、眠り中の「続き」を起こさない
        cancelDeferredWait(context, id)
        MacroStore(context).update { all ->
            val current = all.find { it.id == id && it.enabled && it.trigger.isScheduled }
            if (current != null) {
                scheduleAlarm(context, current)
            } else {
                cancelLegacyAlarm(context, id)
                val pending = PendingIntent.getBroadcast(context, 0, alarmIntent(context, id),
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
                if (pending != null) {
                    context.getSystemService(AlarmManager::class.java).cancel(pending)
                    pending.cancel()
                }
            }
            all
        }
    }

    fun rescheduleAll(context: Context, force: Boolean = false) {
        val undo = SettingUndo(context)
        undo.reschedule()
        if (!DeviceMonitorService.running.value) undo.finishReading()
        MacroStore(context).update { macros ->
            val state = StateStore(context)
            val mode = if (canExactAlarm(context)) 1 else 0
            if (force || state.alarmMode != mode) {
                macros.filter { it.enabled && it.trigger.isScheduled }.forEach { scheduleAlarm(context, it) }
                state.alarmMode = mode
            }
            macros
        }
        PlaceFences.sync(context, force)
    }

    // 停止と再開をまたぐ予約は、見守りが再度オンでも古い世代として破棄する。
    internal fun stateGeneration(context: Context): Long =
        context.getSharedPreferences("state", Context.MODE_PRIVATE).getLong(EXTRA_STATE_GENERATION, 0L)

    internal fun stateObservationActive(context: Context, generation: Long): Boolean =
        StateStore(context).deviceMonitoringEnabled && generation == stateGeneration(context)

    internal fun resetStateObservation(context: Context) = synchronized(stateEdgesLock) {
        val state = StateStore(context)
        state.stateDnd = -1
        state.statePowerSave = -1
        state.stateAirplane = -1
        context.getSharedPreferences("state", Context.MODE_PRIVATE).edit()
            .putLong(EXTRA_STATE_GENERATION, stateGeneration(context) + 1L).apply()
        if (state.deviceMonitoringEnabled) checkStateEdges(context)
    }

    // 端末状態（集中モード／省電力／機内モード）のエッジ検出。レシーバーと定期チェックの両方から呼ばれる
    fun checkStateEdges(context: Context) = synchronized(stateEdgesLock) {
        val st = StateStore(context)
        if (!st.deviceMonitoringEnabled) return@synchronized
        try {
            val nm = context.getSystemService(NotificationManager::class.java)
            val dndOn = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL && nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
            if (SafeSettings.isSelfCausedDndChange(st.dndSelfSetAt, st.dndSelfSetOn, System.currentTimeMillis(), dndOn)) {
                // 自分の「おやすみモード」動作による変化。状態だけ覚えて、集中モードのきっかけは発火させない
                st.stateDnd = if (dndOn) 1 else 0
            } else {
                fireStateTrigger(context, TriggerType.DND_STATE, st.stateDnd, dndOn) { st.stateDnd = it }
            }
        } catch (e: Exception) { }
        try {
            val pm = context.getSystemService(android.os.PowerManager::class.java)
            fireStateTrigger(context, TriggerType.POWER_SAVE, st.statePowerSave, pm.isPowerSaveMode) { st.statePowerSave = it }
        } catch (e: Exception) { }
        try {
            val airOn = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
            fireStateTrigger(context, TriggerType.AIRPLANE, st.stateAirplane, airOn) { st.stateAirplane = it }
        } catch (e: Exception) { }
    }

    private val stateEdgesLock = Any()

    private fun fireStateTrigger(context: Context, type: TriggerType, prev: Int, nowOn: Boolean, save: (Int) -> Unit) {
        val now = if (nowOn) 1 else 0
        if (prev == now) return
        save(now)
        if (prev == -1) return // 初回観測は発火させず状態だけ覚える
        val want = if (nowOn) "on" else "off"
        MacroStore(context).load().filter { it.enabled && it.trigger == type && (it.triggerParam == want || it.triggerParam.isBlank()) }.forEach { MacroRunWorker.enqueue(context, it) }
    }

    fun enqueueWifi(context: Context, ssid: String?, includeUnfiltered: Boolean) {
        MacroStore(context).load().filter {
            it.enabled && it.trigger == TriggerType.WIFI_CONNECTED &&
                when {
                    it.triggerParam.isBlank() -> !it.needsTargetChoice && includeUnfiltered
                    it.triggerParam == "*" -> includeUnfiltered
                    else -> Logic.wifiNameMatches(it.triggerParam, ssid)
                }
        }.forEach { MacroRunWorker.enqueue(context, it) }
    }

    fun onNfcTag(context: Context, tagId: String) {
        MacroStore(context).load().filter {
            it.enabled && it.trigger == TriggerType.NFC && Logic.nfcMatches(it.triggerParam, tagId)
        }.forEach { MacroRunWorker.enqueue(context, it) }
    }

    fun onBluetoothConnected(context: Context, address: String?) {
        MacroStore(context).load().filter {
            it.enabled && it.trigger == TriggerType.BLUETOOTH && when {
                it.triggerParam.isBlank() -> !it.needsTargetChoice
                else -> it.triggerParam == "*" || it.triggerParam == address
            }
        }.forEach { MacroRunWorker.enqueue(context, it) }
    }

    // 通知が来たら：パラメータ "パッケージ名|キーワード"（キーワード空なら全部）
    fun onNotificationPosted(context: Context, pkg: String, title: String, text: String) {
        if (pkg == context.packageName) return
        MacroStore(context).load().filter { it.enabled && it.trigger == TriggerType.NOTIFICATION_POSTED }.forEach { m ->
            val parts = m.triggerParam.split("|")
            val targetPkg = parts.getOrNull(0) ?: ""
            val keyword = parts.getOrNull(1) ?: ""
            if (targetPkg.isNotBlank() && targetPkg == pkg && (keyword.isBlank() || title.contains(keyword) || text.contains(keyword))) {
                MacroRunWorker.enqueue(context, m)
            }
        }
    }

    fun enqueueTriggered(context: Context, trigger: TriggerType): Int {
        val targets = MacroStore(context).load().filter { it.enabled && it.trigger == trigger }
        targets.forEach { MacroRunWorker.enqueue(context, it) }
        return targets.size
    }

    fun resetLocationObservation(context: Context) {
        StateStore(context).placeState = ""
    }

    private val placeLock = Any()

    // 位置更新（監視サービス）からの確認。ジオフェンスの取りこぼしを拾う役も兼ねる
    fun checkLocations(context: Context, location: android.location.Location) {
        if (!location.hasAccuracy() || location.accuracy > 100f ||
            android.os.SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos > TimeUnit.MINUTES.toNanos(20)) return
        val targets = MacroStore(context).load().filter { it.enabled && it.trigger == TriggerType.LOCATION }
        if (targets.isEmpty()) return
        val fire = mutableListOf<Macro>()
        synchronized(placeLock) {
            val state = StateStore(context)
            val previous = Logic.parsePlaceState(state.placeState)
            val updated = mutableMapOf<String, Boolean>()
            for (macro in targets) {
                val (lat, lng) = Logic.placePoint(macro.triggerParam) ?: continue
                val distance = FloatArray(1)
                android.location.Location.distanceBetween(location.latitude, location.longitude, lat, lng, distance)
                val key = Logic.placeKey(macro.id, macro.triggerParam)
                val before = previous[key]
                val inside = Logic.placeInside(distance[0], location.accuracy, before) ?: continue
                updated[key] = inside
                if (Logic.placeFires(before, inside, macro.triggerParam.startsWith("leave@"))) fire += macro
            }
            state.placeState = Logic.formatPlaceState(updated)
        }
        fire.forEach { MacroRunWorker.enqueue(context, it) }
    }

    // ジオフェンスの出入り。位置更新と同じ内外の記録を更新するので、両方から二重に動くことはない
    fun onPlaceTransition(context: Context, keys: Collection<String>, inside: Boolean): Int {
        val targets = MacroStore(context).load().filter { it.enabled && it.trigger == TriggerType.LOCATION }
        val fire = mutableListOf<Macro>()
        synchronized(placeLock) {
            val state = StateStore(context)
            val places = Logic.parsePlaceState(state.placeState).toMutableMap()
            for (key in keys) {
                val macro = targets.find { Logic.placeKey(it.id, it.triggerParam) == key } ?: continue
                val before = places[key]
                places[key] = inside
                if (Logic.placeFires(before, inside, macro.triggerParam.startsWith("leave@"), confirmedTransition = true)) fire += macro
            }
            state.placeState = Logic.formatPlaceState(places)
        }
        // ジオフェンスの知らせは、裏からの前面サービス開始が認められる場面。遅れないようその場で動かす
        fire.forEach { MacroRunService.start(context, it) }
        return fire.size
    }

    fun checkBattery(context: Context, previous: Int, level: Int) {
        val state = StateStore(context)
        if (level < 99) state.fullChargeLatched = false
        val announceFull = Logic.batteryRisen(previous, level, 100) && !state.fullChargeLatched
        if (announceFull) state.fullChargeLatched = true
        MacroStore(context).load().filter { it.enabled }.forEach { macro ->
            val threshold = macro.triggerParam.removeSuffix("%").trim().toIntOrNull()
            val crossed = when (macro.trigger) {
                TriggerType.BATTERY_LOW -> Logic.batteryCrossed(previous, level, threshold ?: 20)
                TriggerType.BATTERY_RISES -> {
                    val line = threshold ?: 80
                    if (line >= 100) announceFull else Logic.batteryRisen(previous, level, line)
                }
                else -> false
            }
            if (crossed) MacroRunWorker.enqueue(context, macro)
        }
    }

    fun resetUsageObservation(context: Context) {
        val state = StateStore(context)
        state.lastUsageCheck = System.currentTimeMillis()
        state.lastFgPkg = ""
        SettingUndo(context).finishReading()
    }

    fun checkAppEvents(context: Context) {
        val state = StateStore(context)
        val targets = MacroStore(context).load().filter {
            it.enabled && it.triggerParam.isNotBlank() && (it.trigger == TriggerType.APP_LAUNCH || it.trigger == TriggerType.APP_CLOSED)
        }
        if (targets.isEmpty() || !hasUsageAccess(context)) {
            resetUsageObservation(context)
            return
        }
        val end = System.currentTimeMillis() - 1_000L
        val from = state.lastUsageCheck
        if (from <= 0 || from > end + 5_000L) {
            resetUsageObservation(context)
            return
        }
        if (from >= end) return
        try {
            val usage = context.getSystemService(UsageStatsManager::class.java)
            val events = usage.queryEvents(from, end) ?: return
            val event = android.app.usage.UsageEvents.Event()
            var foreground = state.lastFgPkg
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                // 画面を消しただけでは「閉じた」にしない。別のアプリが前面に出たときだけ移す
                val resumed = if (Build.VERSION.SDK_INT >= 29) android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED
                    else android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND
                val next = when (event.eventType) {
                    resumed -> event.packageName.orEmpty()
                    else -> continue
                }
                if (next == foreground) continue
                val closed = foreground
                foreground = next
                state.lastFgPkg = next
                SettingUndo(context).finishReading(next)
                if (closed.isNotBlank()) targets.filter { it.trigger == TriggerType.APP_CLOSED && it.triggerParam == closed }
                    .forEach { MacroRunWorker.enqueue(context, it) }
                if (next.isNotBlank()) targets.filter { it.trigger == TriggerType.APP_LAUNCH && it.triggerParam == next }
                    .forEach { MacroRunWorker.enqueue(context, it) }
            }
            state.lastFgPkg = foreground
            state.lastUsageCheck = end
        } catch (_: RuntimeException) {
            // 権限取り消し時は次の監視で再評価する
        }
    }
}
