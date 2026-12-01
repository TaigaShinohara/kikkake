package com.taigashinohara.kikkake

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.HandlerThread
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal val TriggerType.needsDeviceMonitor: Boolean
    get() = when (this) {
        TriggerType.CHARGING_START, TriggerType.CHARGING_DONE, TriggerType.HEADSET,
        TriggerType.BATTERY_LOW, TriggerType.BATTERY_RISES, TriggerType.WIFI_CONNECTED,
        TriggerType.APP_LAUNCH, TriggerType.APP_CLOSED, TriggerType.LOCATION,
        // 省電力はマニフェストの受信には届かない。機内モードも対象SDKでは届かない。
        // 集中モードは監視サービスが動いているときだけ即時に届く。いずれもここで常駐する
        TriggerType.POWER_SAVE, TriggerType.AIRPLANE, TriggerType.DND_STATE -> true
        else -> false
    }

class DeviceMonitorService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val connectivity by lazy { getSystemService(ConnectivityManager::class.java) }
    private val locations by lazy { getSystemService(LocationManager::class.java) }
    private var registered = false
    private var locationRegistered = false
    private var lastLocationNanos = -1L
    private var previousPower: Boolean? = null
    private var previousHeadset: Boolean? = null
    private var previousBattery: Int? = null
    private var previousWifi: Boolean? = null
    private var defaultNetwork: Network? = null
    private var usageThread: HandlerThread? = null
    private var usageHandler: Handler? = null

    private val signals = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> onBatteryLevel(intent)
                Intent.ACTION_POWER_CONNECTED -> onPower(true)
                Intent.ACTION_POWER_DISCONNECTED -> onPower(false)
                AudioManager.ACTION_HEADSET_PLUG -> {
                    val state = intent.getIntExtra("state", -1)
                    if (state !in 0..1) return
                    val connected = state == 1
                    val previous = previousHeadset
                    previousHeadset = connected
                    if (previous == false && connected) Engine.enqueueTriggered(context, TriggerType.HEADSET)
                }
                Intent.ACTION_AIRPLANE_MODE_CHANGED, android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED,
                NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> Engine.checkStateEdges(context)
            }
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            defaultNetwork = network
            onWifi(capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
        }

        override fun onLost(network: Network) {
            if (defaultNetwork != network) return
            defaultNetwork = null
            onWifi(false)
        }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (location.elapsedRealtimeNanos <= lastLocationNanos) return
            lastLocationNanos = location.elapsedRealtimeNanos
            Engine.checkLocations(this@DeviceMonitorService, location)
        }
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
        @Deprecated("Android 10 以降では呼ばれません")
        override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit
    }

    private val pollUsage = object : Runnable {
        override fun run() {
            Engine.checkAppEvents(this@DeviceMonitorService)
            usageHandler?.takeIf { it.looper == Looper.myLooper() }?.postDelayed(this, 5_000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            StateStore(this).deviceMonitoringEnabled = false
            stopSelf()
            return START_NOT_STICKY
        }
        val active = MacroStore(this).load().filter { it.enabled && it.trigger.needsDeviceMonitor }
        if (!StateStore(this).deviceMonitoringEnabled || active.isEmpty()) {
            startMonitoringNotification(withLocation = false)
            stopSelf()
            return START_NOT_STICKY
        }
        val foreground = intent?.getBooleanExtra(FROM_FOREGROUND, false) == true
        val tryLocation = active.any { it.trigger == TriggerType.LOCATION } &&
            Engine.hasLocationPermission(this) && (foreground || locationRegistered || hasBackgroundLocation())
        val locationAllowed = startMonitoringNotification(tryLocation)
        if (!registered) startSignals()
        if (locationAllowed && !locationRegistered && Engine.hasLocationPermission(this)) {
            Engine.resetLocationObservation(this)
            lastLocationNanos = -1L
            startLocationUpdates()
        } else if (!locationAllowed && locationRegistered) {
            locations.removeUpdates(locationListener)
            locationRegistered = false
        }
        val needsUsage = active.any { it.trigger == TriggerType.APP_LAUNCH || it.trigger == TriggerType.APP_CLOSED }
        if (needsUsage && usageThread == null) {
            val worker = HandlerThread("kikkake-usage").apply { start() }
            usageThread = worker
            usageHandler = Handler(worker.looper).also { usage ->
                usage.post {
                    Engine.resetUsageObservation(this)
                    pollUsage.run()
                }
            }
        } else if (!needsUsage) {
            stopUsagePolling()
        }
        mutableRunning.value = true
        return START_STICKY
    }

    // 権限は呼び出し側で確認済み。確認直後に取り消された場合も処理を継続できるようにする。
    @android.annotation.SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        for (provider in locations.getProviders(true)) {
            if (provider == LocationManager.PASSIVE_PROVIDER) continue
            if (runCatching { locations.requestLocationUpdates(provider, 5_000, 15f, locationListener, mainLooper) }.isSuccess) {
                locationRegistered = true
            }
        }
    }

    private fun stopUsagePolling() {
        usageHandler?.removeCallbacksAndMessages(null)
        usageHandler = null
        usageThread?.quitSafely()
        usageThread = null
    }

    private fun startMonitoringNotification(withLocation: Boolean): Boolean {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "端末の変化を監視", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 0, Intent(this, DeviceMonitorService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("きっかけが端末の変化を監視しています")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(0, "監視を停止", stop)
            .build()
        val baseType = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        if (withLocation && Build.VERSION.SDK_INT >= 29) {
            try {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, baseType or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
                return true
            } catch (_: SecurityException) {
                // バックグラウンドからは位置情報の許可が不足することがある
            }
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, baseType)
        return withLocation && Build.VERSION.SDK_INT < 29
    }

    private fun startSignals() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(AudioManager.ACTION_HEADSET_PLUG)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
        }
        previousPower = Engine.isCharging(this)
        ContextCompat.registerReceiver(this, signals, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        previousWifi = Engine.isWifiConnected(this)
        connectivity.registerDefaultNetworkCallback(networkCallback, handler)
        registered = true
        // 今の状態だけ覚えて、開始直後には発火させない。このあとの変化は受信で即時に動く
        Engine.checkStateEdges(this)
    }

    private fun onWifi(connected: Boolean) {
        val previous = previousWifi
        previousWifi = connected
        if (previous == false && connected) Engine.enqueueTriggered(this, TriggerType.WIFI_CONNECTED)
    }

    private fun onPower(power: Boolean) {
        val oldPower = previousPower
        previousPower = power
        if (oldPower != null && oldPower != power) {
            Engine.enqueueTriggered(this, if (power) TriggerType.CHARGING_START else TriggerType.CHARGING_DONE)
        }
    }

    private fun onBatteryLevel(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level >= 0 && scale > 0) {
            val charge = level * 100 / scale
            val oldBattery = previousBattery
            previousBattery = charge
            if (oldBattery != null && oldBattery != charge) Engine.checkBattery(this, oldBattery, charge)
        }
    }

    private fun hasBackgroundLocation() = Build.VERSION.SDK_INT < 29 ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun onDestroy() {
        if (registered) {
            unregisterReceiver(signals)
            connectivity.unregisterNetworkCallback(networkCallback)
        }
        if (locationRegistered) locations.removeUpdates(locationListener)
        stopUsagePolling()
        mutableRunning.value = false
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "kikkake-device-monitor"
        private const val NOTIFICATION_ID = 31019
        private const val STOP = "com.taigashinohara.kikkake.STOP_MONITOR"
        private const val FROM_FOREGROUND = "fromForeground"
        private val mutableRunning = MutableStateFlow(false)
        val running = mutableRunning.asStateFlow()

        fun refresh(context: Context, fromForeground: Boolean = true) {
            val intent = Intent(context, DeviceMonitorService::class.java).putExtra(FROM_FOREGROUND, fromForeground)
            val enabled = StateStore(context).deviceMonitoringEnabled &&
                MacroStore(context).load().any { it.enabled && it.trigger.needsDeviceMonitor }
            if (enabled) {
                // Android がバックグラウンドからの開始を拒否した場合は、次に画面を開いたときに再開する
                try { ContextCompat.startForegroundService(context, intent) } catch (_: IllegalStateException) { }
            } else {
                context.stopService(intent)
            }
        }
    }
}
