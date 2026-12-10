package com.taigashinohara.kikkake

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices

// 場所きっかけ（着いたら／離れたら）の見張りを、端末側のジオフェンスに任せる。
// 位置更新を15分おきに待つと到着・出発が最大15分遅れ、短い立ち寄りを取りこぼす。
// ジオフェンスは端末が低電力で出入りを見張り、出入りの時だけアプリを起こす。
// 監視サービスの位置更新は、取りこぼしの確認用として残す（同じ内外の記録を共有するので二重には動かない）。
object PlaceFences {
    // 端末の再起動・位置オフ・開発者サービスの更新で黙って消えることがあるため、時々登録し直す
    private const val REFRESH_MS = 6 * 60 * 60_000L
    // 出入りを知らせるまでの最大の遅れ。0 に近いほど電池を使う
    private const val RESPONSIVENESS_MS = 60_000

    fun available(context: Context): Boolean = runCatching {
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    }.getOrDefault(false)

    // 見張るべき場所（鍵→地点）。監視がオフ、または「常に許可」が無い時は空にする
    internal fun desired(context: Context): Map<String, Pair<Double, Double>> {
        if (!StateStore(context).deviceMonitoringEnabled) return emptyMap()
        if (!hasFine(context) || !Engine.hasBackgroundLocation(context)) return emptyMap()
        return MacroStore(context).load()
            .filter { it.enabled && it.trigger == TriggerType.LOCATION }
            .mapNotNull { macro -> Logic.placePoint(macro.triggerParam)?.let { Logic.placeKey(macro.id, macro.triggerParam) to it } }
            .toMap()
    }

    // 自動化の保存・監視の切替・起動時に呼ぶ。内容が同じで最近登録済みなら何もしない
    fun sync(context: Context, force: Boolean = false) {
        if (!available(context)) return
        val state = StateStore(context)
        val places = desired(context)
        val signature = places.keys.sorted().joinToString(",")
        val fresh = System.currentTimeMillis() - state.fenceRegisteredAt in 0 until REFRESH_MS
        if (!force && signature == state.fenceSignature && (signature.isEmpty() || fresh)) return
        try {
            register(context, places, signature)
        } catch (_: RuntimeException) {
            state.fenceSignature = ""
        }
    }

    @SuppressLint("MissingPermission")
    private fun register(context: Context, places: Map<String, Pair<Double, Double>>, signature: String) {
        val app = context.applicationContext
        val state = StateStore(app)
        val client = LocationServices.getGeofencingClient(app)
        val pending = pendingIntent(app)
        client.removeGeofences(pending).addOnCompleteListener {
            if (places.isEmpty()) {
                state.fenceSignature = ""
                state.fenceRegisteredAt = 0L
                return@addOnCompleteListener
            }
            val fences = places.map { (key, point) ->
                Geofence.Builder()
                    .setRequestId(key)
                    .setCircularRegion(point.first, point.second, Logic.PLACE_RADIUS_M)
                    .setExpirationDuration(Geofence.NEVER_EXPIRE)
                    .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT)
                    .setNotificationResponsiveness(RESPONSIVENESS_MS)
                    .build()
            }
            // 登録した時点でそこにいただけでは動かさない（位置更新側の「最初の観測では動かさない」と同じ）
            val request = GeofencingRequest.Builder().setInitialTrigger(0).addGeofences(fences).build()
            try {
                client.addGeofences(request, pending)
                    .addOnSuccessListener {
                        state.fenceSignature = signature
                        state.fenceRegisteredAt = System.currentTimeMillis()
                    }
                    .addOnFailureListener { state.fenceSignature = "" }
            } catch (_: SecurityException) {
                state.fenceSignature = ""
            }
        }
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, GeofenceReceiver::class.java)
        // ジオフェンスの結果は開発者サービスが intent に書き込むため、変更可能にする必要がある
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
    }

    private fun hasFine(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    internal fun handle(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) {
            // 位置がオフになると登録が消える。次の見直しで登録し直す
            if (event.errorCode == GeofenceStatusCodes.GEOFENCE_NOT_AVAILABLE) StateStore(context).fenceSignature = ""
            return
        }
        val inside = when (event.geofenceTransition) {
            Geofence.GEOFENCE_TRANSITION_ENTER -> true
            Geofence.GEOFENCE_TRANSITION_EXIT -> false
            else -> return
        }
        val keys = event.triggeringGeofences.orEmpty().map { it.requestId }
        if (keys.isNotEmpty()) Engine.onPlaceTransition(context, keys, inside)
    }
}

class GeofenceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        Thread {
            try { PlaceFences.handle(app, intent) } finally { pending.finish() }
        }.start()
    }
}
