package com.taigashinohara.kikkake

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

// 許可の求め方と設定画面への導線（v2.17.x 権限まわりの見直し）。
// ・設定画面は端末によって無い（Android Go 等）ので、開けなければアプリ情報→端末の設定の順に下がり、
//   それも無理なら利用者に伝える。startActivity を素で呼ぶと ActivityNotFoundException で落ちる。
// ・実行時の許可（位置・カレンダー・Bluetooth・通知）は、まず許可の窓で求める。
//   恒久的に断られている（窓が出ない）ときだけ設定画面へ送る。
object PermNav {

    const val OPEN_FAILED_MESSAGE = "設定画面を開けませんでした。端末の「設定」→「アプリ」から『きっかけ』を開いて許可してね"
    const val DENIED_MESSAGE = "許可されませんでした。もう一度押すと、設定画面から許可できます"

    // 新しい API の定数は文字列で持つ（どれも sdk 判定の内側でしか使わない。lint InlinedApi 対策）
    private const val ACTION_REQUEST_SCHEDULE_EXACT_ALARM = "android.settings.REQUEST_SCHEDULE_EXACT_ALARM" // API 31
    const val PERMISSION_POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS" // API 33
    const val PERMISSION_BLUETOOTH_CONNECT = "android.permission.BLUETOOTH_CONNECT" // API 31

    private const val PREFS = "perm_nav"
    private const val KEY_BLOCKED = "blocked"

    // 候補を順に開き、開けた位置を返す。どれも開けなければ -1（端末差で画面が無いときの下がり先）
    fun openFirst(candidates: List<Intent>, start: (Intent) -> Unit): Int {
        candidates.forEachIndexed { index, intent ->
            try {
                start(intent)
                return index
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        return -1
    }

    fun appDetailsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(Uri.parse("package:" + context.packageName))

    // 許可キー（missingPermKeys の値）ごとの、最初に開く設定画面
    fun settingsIntentFor(key: String, context: Context, sdk: Int = Build.VERSION.SDK_INT): Intent = when (key) {
        "notif" -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        "dnd" -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        "write" -> Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).setData(Uri.parse("package:" + context.packageName))
        "exact" -> if (sdk >= 31) Intent(ACTION_REQUEST_SCHEDULE_EXACT_ALARM).setData(Uri.parse("package:" + context.packageName)) else appDetailsIntent(context)
        "usage" -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        "notiflisten" -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        "location_service" -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        else -> appDetailsIntent(context)
    }

    // 許可キーごとの、許可の窓で求められる実行時の許可。空なら設定画面でしか変えられない
    fun runtimePermissionsFor(key: String, sdk: Int = Build.VERSION.SDK_INT): List<String> = when (key) {
        "notif" -> if (sdk >= 33) listOf(PERMISSION_POST_NOTIFICATIONS) else emptyList()
        "location" -> listOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)
        "calendar" -> listOf(android.Manifest.permission.READ_CALENDAR, android.Manifest.permission.WRITE_CALENDAR)
        "calendar_read" -> listOf(android.Manifest.permission.READ_CALENDAR)
        "bt" -> if (sdk >= 31) listOf(PERMISSION_BLUETOOTH_CONNECT) else emptyList()
        else -> emptyList()
    }

    enum class Step { REQUEST, OPEN_SETTINGS }

    // 押したときに何をするか。足りない実行時の許可が無い（＝設定画面でしか直せない）か、
    // 前回の結果で恒久拒否と分かっていて、理由の説明も出せない状態なら設定画面へ
    fun nextStep(missingRuntime: List<String>, blockedBefore: Boolean, anyRationale: Boolean): Step = when {
        missingRuntime.isEmpty() -> Step.OPEN_SETTINGS
        blockedBefore && !anyRationale -> Step.OPEN_SETTINGS
        else -> Step.REQUEST
    }

    // 許可の窓の結果から、恒久拒否（次からは窓が出ない）かを判定する
    fun isBlockedAfterResult(granted: Boolean, anyRationale: Boolean): Boolean = !granted && !anyRationale

    fun findActivity(context: Context): Activity? {
        var c: Context? = context
        while (c != null) {
            if (c is Activity) return c
            c = (c as? ContextWrapper)?.baseContext
        }
        return null
    }

    fun isGranted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun isBlocked(context: Context, key: String): Boolean =
        key in (context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KEY_BLOCKED, emptySet()) ?: emptySet())

    fun setBlocked(context: Context, key: String, blocked: Boolean) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = prefs.getStringSet(KEY_BLOCKED, emptySet()).orEmpty()
        val next = if (blocked) now + key else now - key
        if (next != now) prefs.edit().putStringSet(KEY_BLOCKED, next).apply()
    }

    // 設定画面を開く。主の画面→アプリ情報→端末の設定の順に試し、どれも無ければ一言で伝える
    fun openSettings(context: Context, primary: Intent?): Boolean {
        val inActivity = findActivity(context) != null
        val candidates = listOfNotNull(primary, appDetailsIntent(context), Intent(Settings.ACTION_SETTINGS))
            .map { if (inActivity) it else Intent(it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        val opened = openFirst(candidates) { context.startActivity(it) } >= 0
        if (!opened) Toast.makeText(context, OPEN_FAILED_MESSAGE, Toast.LENGTH_LONG).show()
        return opened
    }

    fun openSettingsFor(context: Context, key: String): Boolean = openSettings(context, settingsIntentFor(key, context))
}

// 許可キーの「許可する」を押したときの動き。実行時の許可は窓で求め、恒久拒否なら設定画面へ。
// onResult は許可の窓の結果（全部許可されたら true）。設定画面へ行ったときは戻ってきた時の再読込に任せる。
@Composable
fun rememberPermissionRequester(key: String, onResult: (Boolean) -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val result by rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val perms = PermNav.runtimePermissionsFor(key)
        val granted = perms.all { grants[it] == true || PermNav.isGranted(context, it) }
        val activity = PermNav.findActivity(context)
        val rationale = activity != null && perms.any { activity.shouldShowRequestPermissionRationale(it) }
        val blocked = PermNav.isBlockedAfterResult(granted, rationale)
        PermNav.setBlocked(context, key, blocked)
        if (blocked) Toast.makeText(context, PermNav.DENIED_MESSAGE, Toast.LENGTH_LONG).show()
        result(granted)
    }
    return {
        val missing = PermNav.runtimePermissionsFor(key).filterNot { PermNav.isGranted(context, it) }
        val activity = PermNav.findActivity(context)
        val rationale = activity != null && missing.any { activity.shouldShowRequestPermissionRationale(it) }
        when (PermNav.nextStep(missing, PermNav.isBlocked(context, key), rationale)) {
            PermNav.Step.REQUEST -> launcher.launch(missing.toTypedArray())
            PermNav.Step.OPEN_SETTINGS -> PermNav.openSettingsFor(context, key)
        }
    }
}
